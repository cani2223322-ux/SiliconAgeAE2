package com.saae.tile;

import com.saae.pattern.ItemFluidPatternSA;

import appeng.api.AEApi;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/**
 * The Fluid Pattern Encoder: slot 0 takes blank AE2 patterns (or Fluid Patterns to write over), slot 1 gives
 * the written pattern. Which recipe and how many times over is chosen in its screen (ContainerEncoderSA).
 */
public class TileEncoderSA extends TileEntity implements IInventory {

    public static final int SLOT_BLANK = 0, SLOT_OUT = 1;
    private final ItemStack[] slots = new ItemStack[2];

    public static boolean isBlank(ItemStack s) {
        return s != null && (AEApi.instance().definitions().materials().blankPattern().isSameAs(s)
                || s.getItem() instanceof ItemFluidPatternSA);
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int i) {
        return slots[i];
    }

    @Override
    public ItemStack decrStackSize(int i, int n) {
        ItemStack s = slots[i];
        if (s == null) {
            return null;
        }
        if (s.stackSize <= n) {
            slots[i] = null;
            markDirty();
            return s;
        }
        markDirty();
        return s.splitStack(n);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int i) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int i, ItemStack s) {
        slots[i] = s;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "container.saae.encoder";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer p) {
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && p.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        return i == SLOT_BLANK && isBlank(s);
    }

    @Override
    public void writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        NBTTagList l = new NBTTagList();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                NBTTagCompound c = new NBTTagCompound();
                c.setByte("Slot", (byte) i);
                slots[i].writeToNBT(c);
                l.appendTag(c);
            }
        }
        t.setTag("Items", l);
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        slots[0] = slots[1] = null;
        NBTTagList l = t.getTagList("Items", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            int s = c.getByte("Slot") & 255;
            if (s < slots.length) {
                slots[s] = ItemStack.loadItemStackFromNBT(c);
            }
        }
    }
}
