package com.saae.gui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saae.init.ModSAAE;
import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.tile.TileEncoderSA;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Fluid Pattern Encoder's screen:
 * - Mode 0 (Recipes): Silicon Age machine list (including Electric/Induction Furnaces) + recipe list.
 * - Mode 1 (Custom): AE2-style manual 3x3 item inputs, 2 optional fluid/gas inputs, 2x2 item outputs for any mod.
 */
public class ContainerEncoderSA extends Container {

    public static final int W = 524, H = 236;
    /** The machine list (left) and the recipe list (middle): a search field above, rows below. */
    public static final int MACH_X = 8, MACH_W = 152, REC_X = 166, REC_W = 180;
    public static final int SEARCH_Y = 18, LIST_Y = 34, ROW_H = 18, ROWS = 11;
    /** The right column. */
    public static final int RIGHT_X = 354;
    public static final int BLANK_X = RIGHT_X + 4, BLANK_Y = 36, OUT_X = RIGHT_X + 58, OUT_Y = 36;
    public static final int PREVIEW_Y = 80;
    public static final int INV_X = RIGHT_X, INV_Y = 154, HOTBAR_Y = 212;

    public static final int BTN_LESS = 4, BTN_MORE = 5, BTN_ENCODE = 6, CMD_MACHINE = 7, CMD_RECIPE = 8;
    /** Latches: BTN_HI + (n >> 6), then BTN_LO + (n & 63). */
    public static final int BTN_HI = 32, BTN_LO = 64;

    public final TileEncoderSA tile;
    public int machine, selected = -1, mult = 1;
    private int latch;
    private final int[] sent = {-2, -2, -2};

    // Client-side synced copy of the manual custom mode
    public boolean clientCustomMode;
    public final ItemStack[] clientCustomIn = new ItemStack[TileEncoderSA.CUSTOM_IN];
    public final ItemStack[] clientCustomOut = new ItemStack[TileEncoderSA.CUSTOM_OUT];
    public final FluidStack[] clientCustomFluids = new FluidStack[TileEncoderSA.CUSTOM_FLUIDS];
    public final Map<String, ItemStack> clientOrePrefs = new LinkedHashMap<String, ItemStack>();

    public ContainerEncoderSA(InventoryPlayer inv, TileEncoderSA tile) {
        this.tile = tile;
        this.clientCustomMode = tile.customMode;
        copyFromTile();
        addSlotToContainer(new Slot(tile, TileEncoderSA.SLOT_BLANK, BLANK_X, BLANK_Y) {
            @Override
            public boolean isItemValid(ItemStack s) {
                return TileEncoderSA.isBlank(s);
            }
        });
        addSlotToContainer(new Slot(tile, TileEncoderSA.SLOT_OUT, OUT_X, OUT_Y) {
            @Override
            public boolean isItemValid(ItemStack s) {
                return false;
            }
        });
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlotToContainer(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlotToContainer(new Slot(inv, c, INV_X + c * 18, HOTBAR_Y));
        }
    }

    private void copyFromTile() {
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
            clientCustomIn[i] = tile.customIn[i] == null ? null : tile.customIn[i].copy();
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
            clientCustomOut[i] = tile.customOut[i] == null ? null : tile.customOut[i].copy();
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            clientCustomFluids[i] = tile.customFluids[i] == null ? null : tile.customFluids[i].copy();
        }
        clientOrePrefs.clear();
        for (Map.Entry<String, ItemStack> e : tile.orePrefs.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                clientOrePrefs.put(e.getKey(), e.getValue().copy());
            }
        }
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);
        if (crafter instanceof EntityPlayerMP && tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            EncoderNetSA.sendToPlayer(EncoderNetSA.MsgSync.from(windowId, tile), (EntityPlayerMP) crafter);
        }
    }

    public void syncCustomToAll() {
        if (tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
            return;
        }
        EncoderNetSA.MsgSync pkt = EncoderNetSA.MsgSync.from(windowId, tile);
        for (Object o : crafters) {
            if (o instanceof EntityPlayerMP) {
                EncoderNetSA.sendToPlayer(pkt, (EntityPlayerMP) o);
            }
        }
    }

    public void applyCustomSync(EncoderNetSA.MsgSync msg) {
        this.clientCustomMode = msg.customMode;
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
            clientCustomIn[i] = msg.customIn[i];
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
            clientCustomOut[i] = msg.customOut[i];
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            clientCustomFluids[i] = msg.customFluids[i];
        }
        clientOrePrefs.clear();
        clientOrePrefs.putAll(msg.orePrefs);
    }

    public void handleCustomAction(EntityPlayerMP p, EncoderNetSA.MsgAction m) {
        if (!canInteractWith(p)) {
            return;
        }
        if (m.action == EncoderNetSA.ACT_SET_MODE) {
            tile.customMode = m.slot != 0;
            tile.markDirty();
        } else if (m.action == EncoderNetSA.ACT_SET_IN) {
            tile.setCustomItem(false, m.slot, m.stack, m.amount);
        } else if (m.action == EncoderNetSA.ACT_SET_OUT) {
            tile.setCustomItem(true, m.slot, m.stack, m.amount);
        } else if (m.action == EncoderNetSA.ACT_SET_FLUID) {
            Fluid f = m.fluidName == null || m.fluidName.isEmpty() ? null : FluidRegistry.getFluid(m.fluidName);
            tile.setCustomFluid(m.slot, (f != null && m.amount > 0) ? new FluidStack(f, m.amount) : null);
        } else if (m.action == EncoderNetSA.ACT_CLEAR) {
            tile.clearCustom();
        } else if (m.action == EncoderNetSA.ACT_LOAD) {
            FluidPatternData d = FluidPatternData.read(tile.getStackInSlot(TileEncoderSA.SLOT_OUT));
            if (d == null) {
                d = FluidPatternData.read(tile.getStackInSlot(TileEncoderSA.SLOT_BLANK));
            }
            if (d != null) {
                tile.loadCustomFrom(d);
            }
        } else if (m.action == EncoderNetSA.ACT_SET_ORE_PREF) {
            String key = m.fluidName;
            if (key != null && !key.isEmpty()) {
                if (m.stack == null || m.stack.getItem() == null) {
                    tile.setOrePref(key, null);
                } else if (key.equals(CoreRecipesSA.oreKey(m.stack))) {
                    tile.setOrePref(key, m.stack);
                }
            }
        }
        syncCustomToAll();
    }

    /** Client-side preview of the custom pattern at the current multiplier. */
    public FluidPatternData clientCustomPreview() {
        TileEncoderSA tmp = new TileEncoderSA();
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) tmp.customIn[i] = clientCustomIn[i];
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) tmp.customOut[i] = clientCustomOut[i];
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) tmp.customFluids[i] = clientCustomFluids[i];
        return tmp.customPattern(mult);
    }

    public MachineType type() {
        List<MachineType> t = CoreRecipesSA.types();
        return t.isEmpty() ? null : t.get(Math.max(0, Math.min(machine, t.size() - 1)));
    }

    public List<MachineRecipe> recipes() {
        MachineType t = type();
        return t == null ? java.util.Collections.<MachineRecipe>emptyList() : CoreRecipesSA.recipes(t);
    }

    public MachineRecipe chosen() {
        List<MachineRecipe> l = recipes();
        return selected >= 0 && selected < l.size() ? l.get(selected) : null;
    }

    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (id >= BTN_LO && id < BTN_LO + 64) {
            latch = (latch & ~63) | (id - BTN_LO);
        } else if (id >= BTN_HI && id < BTN_HI + 32) {
            latch = (id - BTN_HI) << 6;
        } else if (id == CMD_MACHINE) {
            if (latch < CoreRecipesSA.types().size() && latch != machine) {
                machine = latch;
                selected = -1;
            }
        } else if (id == CMD_RECIPE) {
            if (latch < recipes().size()) {
                selected = latch;
            }
        } else if (id == BTN_LESS) {
            mult = Math.max(1, mult - 1);
        } else if (id == BTN_MORE) {
            mult = Math.min(CoreRecipesSA.MAX_MULT, mult + 1);
        } else if (id == BTN_ENCODE) {
            encode();
        } else {
            return false;
        }
        return true;
    }

    /** One blank pattern in, the chosen recipe's (or custom) Fluid Pattern out (the output slot must be empty). */
    public boolean encode() {
        ItemStack blank = tile.getStackInSlot(TileEncoderSA.SLOT_BLANK);
        if (blank == null || tile.getStackInSlot(TileEncoderSA.SLOT_OUT) != null) {
            return false;
        }
        FluidPatternData d;
        if (tile.customMode) {
            d = tile.customPattern(mult);
        } else {
            MachineRecipe r = chosen();
            if (r == null) {
                return false;
            }
            d = CoreRecipesSA.pattern(r, mult, tile.orePrefs);
        }
        if (d == null || !d.valid()) {
            return false;
        }
        ItemStack out = new ItemStack(ModSAAE.fluidPattern);
        d.write(out);
        tile.decrStackSize(TileEncoderSA.SLOT_BLANK, 1);
        tile.setInventorySlotContents(TileEncoderSA.SLOT_OUT, out);
        return true;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int[] now = {machine, selected, mult};
        for (int i = 0; i < now.length; i++) {
            if (now[i] != sent[i]) {
                for (Object o : crafters) {
                    ((ICrafting) o).sendProgressBarUpdate(this, i, now[i]);
                }
                sent[i] = now[i];
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int v) {
        switch (id) {
            case 0: machine = v; break;
            case 1: selected = v; break;
            case 2: mult = v; break;
            default: break;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return tile.isUseableByPlayer(p);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack s = slot.getStack();
        ItemStack copy = s.copy();
        if (index < 2) {
            if (!mergeItemStack(s, 2, inventorySlots.size(), true)) {
                return null;
            }
        } else if (!TileEncoderSA.isBlank(s) || !mergeItemStack(s, 0, 1, false)) {
            return null;
        }
        if (s.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }
}
