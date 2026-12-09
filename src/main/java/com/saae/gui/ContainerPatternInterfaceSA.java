package com.saae.gui;

import com.saae.tile.TilePatternInterfaceSA;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Improved ME Pattern Interface's screen: nine pattern slots and the player's inventory. The status
 * (online, the buffer, the last short fluid) goes to the client as progress-bar ints.
 */
public class ContainerPatternInterfaceSA extends Container {

    public static final int W = 176, H = 248;
    public static final int PAT_X = 8, PAT_Y = 18;
    public static final int SCR_X = 8, SCR_Y = 96, SCR_W = 140, SCR_H = 54, BAR_X = 154;
    public static final int INV_X = 8, INV_Y = 166, HOTBAR_Y = 224;
    static final int ID_ONLINE = 0, ID_ITEMS = 1, ID_FLUID_MB = 2, ID_SHORT_ID = 3, ID_SHORT_MB = 4, ID_NO_MACHINE = 5, ID_REPEATS = 6, ID_REPEAT_WAIT = 7, ID_JOB_MB = 8, ID_FLUID = 9, ID_TOOL = 10, ID_TOOL_STATE = 11, ID_COLLECTED = 12, ID_MB_LO = 13, ID_MB_HI = 14, ID_BYPRODUCTS = 15;
    public static final int BTN_BYPRODUCTS = 0;

    public final TilePatternInterfaceSA tile;
    /** Client copies of the status. */
    public int online, pendingItems, pendingMb, shortId = -1, shortMb, noMachine, repeats, repeatWait, jobMb, fluidId = -1, toolId = -1, toolState, collected, mbLo, mbHi, byproducts;
    private final int[] sent = {-2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2, -2};

    public ContainerPatternInterfaceSA(InventoryPlayer inv, TilePatternInterfaceSA tile) {
        this.tile = tile;
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            addSlotToContainer(new Slot(tile, i, PAT_X + (i % 9) * 18, PAT_Y + (i / 9) * 18) {
                @Override
                public boolean isItemValid(ItemStack s) {
                    return inventory.isItemValidForSlot(getSlotIndex(), s);
                }

                @Override
                public int getSlotStackLimit() {
                    return 1;
                }
            });
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlotToContainer(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlotToContainer(new Slot(inv, c, INV_X + c * 18, HOTBAR_Y));
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return tile.isUseableByPlayer(p);
    }

    private int[] status() {
        int items = 0, mb = 0;
        for (ItemStack s : tile.pendingItems()) {
            items += s.stackSize;
        }
        for (FluidStack f : tile.pendingFluids()) {
            mb += f.amount;
        }
        int sid = tile.shortFluid == null || FluidRegistry.getFluid(tile.shortFluid) == null ? -1
                : FluidRegistry.getFluidID(tile.shortFluid);
        return new int[]{tile.online() ? 1 : 0, Math.min(items, 32767), Math.min(mb, 32767), sid, Math.min(tile.shortAmount, 32767), tile.noMachine ? 1 : 0, tile.repeatsDone, tile.repeatWaiting ? 1 : 0, Math.min(tile.jobMb, 32767),
                tile.pendingFluids().isEmpty() ? -1 : FluidRegistry.getFluidID(tile.pendingFluids().get(0).getFluid()), tile.toolWaitId, tile.toolState, tile.collected, tile.collectedMb & 0x7FFF, Math.min(32767, tile.collectedMb >>> 15), tile.byproducts ? 1 : 0};
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int[] now = status();
        for (int i = 0; i < now.length; i++) {
            if (now[i] != sent[i]) {
                for (Object o : crafters) {
                    ((ICrafting) o).sendProgressBarUpdate(this, i, now[i]);   // ints travel as shorts: kept small below
                }
                sent[i] = now[i];
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int v) {
        switch (id) {
            case ID_ONLINE: online = v; break;
            case ID_ITEMS: pendingItems = v; break;
            case ID_FLUID_MB: pendingMb = v; break;
            case ID_SHORT_ID: shortId = v; break;
            case ID_SHORT_MB: shortMb = v; break;
            case ID_NO_MACHINE: noMachine = v; break;
            case ID_REPEATS: repeats = v; break;
            case ID_REPEAT_WAIT: repeatWait = v; break;
            case ID_JOB_MB: jobMb = v; break;
            case ID_FLUID: fluidId = v; break;
            case ID_TOOL: toolId = v; break;
            case ID_TOOL_STATE: toolState = v; break;
            case ID_COLLECTED: collected = v; break;
            case ID_MB_LO: mbLo = v; break;
            case ID_MB_HI: mbHi = v; break;
            case ID_BYPRODUCTS: byproducts = v; break;
            default: break;
        }
    }

    /** mB of fluids taken out of machines (client). */
    public int collectedMb() {
        return mbHi << 15 | mbLo;
    }

    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (id == BTN_BYPRODUCTS) {
            tile.toggleByproducts();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack s = slot.getStack();
        ItemStack copy = s.copy();
        int n = TilePatternInterfaceSA.PATTERN_SLOTS;
        if (index < n) {
            if (!mergeItemStack(s, n, inventorySlots.size(), true)) {
                return null;
            }
        } else {
            if (!tile.isItemValidForSlot(0, s)) {
                return null;
            }
            boolean put = false;
            for (int i = 0; i < n && !put; i++) {
                Slot ps = (Slot) inventorySlots.get(i);
                if (!ps.getHasStack()) {
                    ItemStack one = s.splitStack(1);
                    ps.putStack(one);
                    put = true;
                }
            }
            if (!put) {
                return null;
            }
        }
        if (s.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }
}
