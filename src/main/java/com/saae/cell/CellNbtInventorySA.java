package com.saae.cell;

import com.saae.item.ItemFluidDropSA;
import com.saae.part.FluidContainerHelperSA;

import appeng.api.AEApi;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * NBT-backed IInventory stored directly on an ME Fluid Storage Cell ItemStack.
 * Used by AE2's Cell Workbench for both the 63-slot filter config and the 1-slot upgrade (Inverter Card) inventory.
 */
public class CellNbtInventorySA implements IInventory {

    public static final String NBT_CONFIG = "saaeCellConfig";
    public static final String NBT_UPGRADES = "saaeCellUpgrades";

    private final ItemStack host;
    private final String nbtKey;
    private final ItemStack[] slots;
    private final int stackLimit;
    private final boolean upgradesOnly;

    public CellNbtInventorySA(ItemStack host, String nbtKey, int size, int stackLimit, boolean upgradesOnly) {
        this.host = host;
        this.nbtKey = nbtKey;
        this.slots = new ItemStack[size];
        this.stackLimit = stackLimit;
        this.upgradesOnly = upgradesOnly;
        load();
    }

    private void load() {
        if (host == null || !host.hasTagCompound()) {
            return;
        }
        NBTTagCompound root = host.getTagCompound();
        if (!root.hasKey(nbtKey, Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList list = root.getTagList(nbtKey, Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int idx = entry.getByte("Slot") & 0xFF;
            if (idx >= 0 && idx < slots.length) {
                slots[idx] = ItemStack.loadItemStackFromNBT(entry);
            }
        }
    }

    private void save() {
        if (host == null) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null && slots[i].stackSize > 0) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setByte("Slot", (byte) i);
                slots[i].writeToNBT(entry);
                list.appendTag(entry);
            }
        }
        NBTTagCompound root = host.getTagCompound();
        if (list.tagCount() == 0) {
            if (root != null) {
                root.removeTag(nbtKey);
                if (root.hasNoTags()) {
                    host.setTagCompound(null);
                }
            }
            return;
        }
        if (root == null) {
            root = new NBTTagCompound();
            host.setTagCompound(root);
        }
        root.setTag(nbtKey, list);
    }

    /** Extracts a Fluid from any container, Silicon Age portable tank, fluid drop, or fluid block placed in a config slot. */
    public static Fluid extractFluid(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        Fluid drop = ItemFluidDropSA.fluidOf(stack);
        if (drop != null) {
            return drop;
        }
        FluidStack contained = FluidContainerHelperSA.containedFluid(stack);
        if (contained != null && contained.getFluid() != null) {
            return contained.getFluid();
        }
        Block block = Block.getBlockFromItem(stack.getItem());
        if (block != null && block != Blocks.air) {
            Fluid fromBlock = FluidRegistry.lookupFluidForBlock(block);
            if (fromBlock != null) {
                return fromBlock;
            }
        }
        return null;
    }

    public static boolean isInverterCard(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return AEApi.instance().definitions().materials().cardInverter().isSameAs(stack);
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= slots.length) {
            return null;
        }
        return slots[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        if (slot < 0 || slot >= slots.length || slots[slot] == null || count <= 0) {
            return null;
        }
        ItemStack cur = slots[slot];
        ItemStack out;
        if (cur.stackSize <= count) {
            out = cur;
            slots[slot] = null;
        } else {
            out = cur.splitStack(count);
            if (cur.stackSize <= 0) {
                slots[slot] = null;
            }
        }
        save();
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= slots.length) {
            return;
        }
        if (stack == null || stack.stackSize <= 0) {
            slots[slot] = null;
        } else {
            ItemStack copy = stack.copy();
            if (copy.stackSize > stackLimit) {
                copy.stackSize = stackLimit;
            }
            slots[slot] = copy;
        }
        save();
    }

    @Override
    public String getInventoryName() {
        return nbtKey;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return stackLimit;
    }

    @Override
    public void markDirty() {
        save();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= slots.length || stack == null) {
            return false;
        }
        if (upgradesOnly) {
            return isInverterCard(stack);
        }
        return true;
    }
}
