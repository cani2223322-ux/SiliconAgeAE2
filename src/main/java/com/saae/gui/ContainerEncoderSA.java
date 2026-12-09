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
 * The Fluid Pattern Encoder's screen: the machine (the core's machine types that have recipes for it), its
 * recipes (a scrolled list), how many times over, and Encode. The choice lives here on the server; buttons
 * come as enchantItem ids, the state goes back as progress-bar ints.
 */
public class ContainerEncoderSA extends Container {

    public static final int W = 232, H = 230;
    public static final int BLANK_X = 12, BLANK_Y = 30, OUT_X = 12, OUT_Y = 82;
    public static final int LIST_X = 40, LIST_Y = 40, LIST_W = 166, ROW_H = 18, ROWS = 4;
    public static final int INV_X = 36, INV_Y = 148, HOTBAR_Y = 206;

    public static final int BTN_PREV = 0, BTN_NEXT = 1, BTN_UP = 2, BTN_DOWN = 3, BTN_LESS = 4, BTN_MORE = 5, BTN_ENCODE = 6;
    /** Picking the visible row k: BTN_ROW + k. */
    public static final int BTN_ROW = 10;

    public final TileEncoderSA tile;
    public int machine, scroll, selected = -1, mult = 1;
    private final int[] sent = {-2, -2, -2, -2};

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
        int types = CoreRecipesSA.types().size();
        int n = recipes().size();
        if (id == BTN_PREV || id == BTN_NEXT) {
            if (types > 0) {
                machine = (machine + (id == BTN_NEXT ? 1 : types - 1)) % types;
            }
            scroll = 0;
            selected = -1;
        } else if (id == BTN_UP) {
            scroll = Math.max(0, scroll - 1);
        } else if (id == BTN_DOWN) {
            scroll = Math.max(0, Math.min(n - ROWS, scroll + 1));
        } else if (id == BTN_LESS) {
            mult = Math.max(1, mult - 1);
        } else if (id == BTN_MORE) {
            mult = Math.min(CoreRecipesSA.MAX_MULT, mult + 1);
        } else if (id >= BTN_ROW && id < BTN_ROW + ROWS) {
            int r = scroll + id - BTN_ROW;
            if (r < n) {
                selected = r;
            }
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
        int[] now = {machine, scroll, selected, mult};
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
            case 1: scroll = v; break;
            case 2: selected = v; break;
            case 3: mult = v; break;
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
