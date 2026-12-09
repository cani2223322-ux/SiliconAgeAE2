package com.saae.gui;

import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.tile.TileEncoderSA;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * The Fluid Pattern Encoder's screen: a list of machines on the left, the chosen machine's recipes in the middle
 * (both searched and scrolled on the client), the pattern slots, the multiplier and Encode on the right. The choice
 * lives here on the server. Buttons come as enchantItem ids - one byte, so a machine or recipe number is sent as two
 * latch packets (high 5 bits, low 6 bits) and then the command; the state goes back as progress-bar ints.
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

    public ContainerEncoderSA(InventoryPlayer inv, TileEncoderSA tile) {
        this.tile = tile;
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

    /** One blank pattern in, the chosen recipe's Fluid Pattern out (the output slot must be empty). */
    boolean encode() {
        MachineRecipe r = chosen();
        ItemStack blank = tile.getStackInSlot(TileEncoderSA.SLOT_BLANK);
        if (r == null || blank == null || tile.getStackInSlot(TileEncoderSA.SLOT_OUT) != null) {
            return false;
        }
        FluidPatternData d = CoreRecipesSA.pattern(r, mult);
        if (!d.valid()) {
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
