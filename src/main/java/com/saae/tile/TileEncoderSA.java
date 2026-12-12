package com.saae.tile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saae.pattern.FluidPatternData;
import com.saae.pattern.ItemFluidPatternSA;

import appeng.api.AEApi;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Fluid Pattern Encoder: slot 0 takes blank AE2 patterns (or Fluid Patterns to write over), slot 1 gives
 * the written pattern. Supports two modes: Silicon Age recipe browser (with Electric/Induction furnaces) and
 * manual custom pattern editing (like AE2's Pattern Terminal + optional fluid/gas inputs for any mod's machine).
 */
public class TileEncoderSA extends TileEntity implements IInventory {

    public static final int SLOT_BLANK = 0, SLOT_OUT = 1;
    public static final int CUSTOM_IN = 9, CUSTOM_OUT = 4, CUSTOM_FLUIDS = 2;
    public static final int MAX_CUSTOM_COUNT = 999;
    public static final int MAX_CUSTOM_MB = 1000000;

    private final ItemStack[] slots = new ItemStack[2];

    /** 0 = Silicon Age recipe list, 1 = custom manual pattern mode (any mod). */
    public boolean customMode;
    public final ItemStack[] customIn = new ItemStack[CUSTOM_IN];
    public final ItemStack[] customOut = new ItemStack[CUSTOM_OUT];
    public final FluidStack[] customFluids = new FluidStack[CUSTOM_FLUIDS];
    /** Preferred OreDictionary input items per shared ore key (e.g. "ingotTin" -> Thermal Foundation Tin Ingot). */
    public final Map<String, ItemStack> orePrefs = new LinkedHashMap<String, ItemStack>();

    public void setOrePref(String oreKey, ItemStack sample) {
        if (oreKey == null || oreKey.isEmpty()) {
            return;
        }
        if (sample == null || sample.getItem() == null) {
            if (orePrefs.remove(oreKey) != null) {
                markDirty();
            }
        } else {
            ItemStack copy = sample.copy();
            copy.stackSize = 1;
            orePrefs.put(oreKey, copy);
            markDirty();
        }
    }

    public static boolean isBlank(ItemStack s) {
        return s != null && (AEApi.instance().definitions().materials().blankPattern().isSameAs(s)
                || s.getItem() instanceof ItemFluidPatternSA);
    }

    public void setCustomItem(boolean output, int idx, ItemStack sample, int count) {
        ItemStack[] arr = output ? customOut : customIn;
        if (idx < 0 || idx >= arr.length) {
            return;
        }
        if (sample == null || sample.getItem() == null || count <= 0) {
            arr[idx] = null;
        } else {
            ItemStack copy = sample.copy();
            copy.stackSize = Math.max(1, Math.min(MAX_CUSTOM_COUNT, count));
            arr[idx] = copy;
        }
        markDirty();
    }

    public void setCustomFluid(int idx, FluidStack f) {
        if (idx < 0 || idx >= customFluids.length) {
            return;
        }
        if (f == null || f.getFluid() == null || f.amount <= 0) {
            customFluids[idx] = null;
        } else {
            FluidStack copy = f.copy();
            copy.amount = Math.max(1, Math.min(MAX_CUSTOM_MB, copy.amount));
            customFluids[idx] = copy;
        }
        markDirty();
    }

    public void clearCustom() {
        for (int i = 0; i < customIn.length; i++) customIn[i] = null;
        for (int i = 0; i < customOut.length; i++) customOut[i] = null;
        for (int i = 0; i < customFluids.length; i++) customFluids[i] = null;
        markDirty();
    }

    public boolean loadCustomFrom(FluidPatternData d) {
        if (d == null || !d.valid()) {
            return false;
        }
        clearCustom();
        for (int i = 0; i < d.inputs.size() && i < customIn.length; i++) {
            customIn[i] = d.inputs.get(i).copy();
        }
        for (int i = 0; i < d.outputs.size() && i < customOut.length; i++) {
            customOut[i] = d.outputs.get(i).copy();
        }
        for (int i = 0; i < d.fluids.size() && i < customFluids.length; i++) {
            customFluids[i] = d.fluids.get(i).copy();
        }
        customMode = true;
        markDirty();
        return true;
    }

    /** Builds a FluidPatternData from the manual custom slots, scaled by `mult` (1..16). */
    public FluidPatternData customPattern(int mult) {
        int m = Math.max(1, mult);
        List<ItemStack> in = new ArrayList<ItemStack>();
        for (ItemStack s : customIn) {
            if (s != null && s.getItem() != null && s.stackSize > 0) {
                ItemStack c = s.copy();
                c.stackSize = s.stackSize * m;
                mergeItem(in, c);
            }
        }
        List<FluidStack> fl = new ArrayList<FluidStack>();
        for (FluidStack f : customFluids) {
            if (f != null && f.getFluid() != null && f.amount > 0) {
                FluidStack c = f.copy();
                c.amount = f.amount * m;
                mergeFluid(fl, c);
            }
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : customOut) {
            if (s != null && s.getItem() != null && s.stackSize > 0) {
                ItemStack c = s.copy();
                c.stackSize = s.stackSize * m;
                mergeItem(out, c);
            }
        }
        return new FluidPatternData(in, fl, out, "saae.pattern.custom", m);
    }

    private static void mergeItem(List<ItemStack> l, ItemStack s) {
        for (ItemStack e : l) {
            if (e.isItemEqual(s) && ItemStack.areItemStackTagsEqual(e, s)) {
                e.stackSize += s.stackSize;
                return;
            }
        }
        l.add(s);
    }

    private static void mergeFluid(List<FluidStack> l, FluidStack f) {
        for (FluidStack e : l) {
            if (e.isFluidEqual(f)) {
                e.amount += f.amount;
                return;
            }
        }
        l.add(f);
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
        t.setBoolean("CustomMode", customMode);
        t.setTag("CustomIn", writeGhostItems(customIn));
        t.setTag("CustomOut", writeGhostItems(customOut));
        NBTTagList fl = new NBTTagList();
        for (int i = 0; i < customFluids.length; i++) {
            if (customFluids[i] != null && customFluids[i].getFluid() != null && customFluids[i].amount > 0) {
                NBTTagCompound c = new NBTTagCompound();
                c.setByte("Slot", (byte) i);
                c.setString("F", customFluids[i].getFluid().getName());
                c.setInteger("A", customFluids[i].amount);
                fl.appendTag(c);
            }
        }
        t.setTag("CustomFl", fl);
        NBTTagList op = new NBTTagList();
        for (Map.Entry<String, ItemStack> e : orePrefs.entrySet()) {
            if (e.getKey() != null && !e.getKey().isEmpty() && e.getValue() != null && e.getValue().getItem() != null) {
                NBTTagCompound c = new NBTTagCompound();
                c.setString("K", e.getKey());
                ItemStack one = e.getValue().copy();
                one.stackSize = 1;
                one.writeToNBT(c);
                op.appendTag(c);
            }
        }
        t.setTag("OrePrefs", op);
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
        customMode = t.getBoolean("CustomMode");
        readGhostItems(t.getTagList("CustomIn", 10), customIn);
        readGhostItems(t.getTagList("CustomOut", 10), customOut);
        for (int i = 0; i < customFluids.length; i++) customFluids[i] = null;
        NBTTagList fl = t.getTagList("CustomFl", 10);
        for (int i = 0; i < fl.tagCount(); i++) {
            NBTTagCompound c = fl.getCompoundTagAt(i);
            int s = c.getByte("Slot") & 255;
            Fluid f = FluidRegistry.getFluid(c.getString("F"));
            int a = c.getInteger("A");
            if (s < customFluids.length && f != null && a > 0) {
                customFluids[s] = new FluidStack(f, a);
            }
        }
        orePrefs.clear();
        NBTTagList op = t.getTagList("OrePrefs", 10);
        for (int i = 0; i < op.tagCount(); i++) {
            NBTTagCompound c = op.getCompoundTagAt(i);
            String k = c.getString("K");
            ItemStack st = ItemStack.loadItemStackFromNBT(c);
            if (k != null && !k.isEmpty() && st != null && st.getItem() != null) {
                st.stackSize = 1;
                orePrefs.put(k, st);
            }
        }
    }

    private static NBTTagList writeGhostItems(ItemStack[] arr) {
        NBTTagList l = new NBTTagList();
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] != null && arr[i].getItem() != null && arr[i].stackSize > 0) {
                NBTTagCompound c = new NBTTagCompound();
                c.setByte("Slot", (byte) i);
                ItemStack one = arr[i].copy();
                one.stackSize = 1;
                one.writeToNBT(c);
                c.setInteger("Cnt", arr[i].stackSize);
                l.appendTag(c);
            }
        }
        return l;
    }

    private static void readGhostItems(NBTTagList l, ItemStack[] arr) {
        for (int i = 0; i < arr.length; i++) arr[i] = null;
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            int s = c.getByte("Slot") & 255;
            if (s < arr.length) {
                ItemStack st = ItemStack.loadItemStackFromNBT(c);
                if (st != null) {
                    st.stackSize = Math.max(1, c.getInteger("Cnt"));
                    arr[s] = st;
                }
            }
        }
    }
}
