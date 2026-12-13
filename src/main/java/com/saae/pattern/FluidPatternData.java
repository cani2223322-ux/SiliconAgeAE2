package com.saae.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * What a Fluid Pattern holds, read from / written to its NBT: the item inputs (counts may pass 64), the fluid
 * inputs (Forge fluid name + mB) and the item outputs. A pattern is valid with at least one input (item or
 * fluid) and at least one item output - AE2 can only track items as a job's result.
 *
 * NBT: "In" / "Out" - lists of {item stack NBT, "Cnt" int}; "Fl" - list of {"F" name, "A" mB};
 * "Src" - an optional note of where the pattern came from (the machine's name key), shown in the tooltip.
 */
public final class FluidPatternData {

    public static final String IN = "In";
    public static final String OUT = "Out";
    public static final String FLUIDS = "Fl";
    public static final String SOURCE = "Src";
    public static final String RUNS = "Runs";
    /** The most kinds a pattern holds: items in, fluids in, items out. */
    public static final int MAX_IN = 9;
    public static final int MAX_FLUIDS = 4;
    public static final int MAX_OUT = 4;

    public final List<ItemStack> inputs;
    public final List<FluidStack> fluids;
    public final List<ItemStack> outputs;
    public final String source;
    /** How many machine runs the pattern is (the encoder's multiplier); a run that comes out as scrap is re-sent as 1/runs of it. */
    public final int runs;

    public FluidPatternData(List<ItemStack> inputs, List<FluidStack> fluids, List<ItemStack> outputs, String source) {
        this(inputs, fluids, outputs, source, 1);
    }

    public FluidPatternData(List<ItemStack> inputs, List<FluidStack> fluids, List<ItemStack> outputs, String source, int runs) {
        this.inputs = Collections.unmodifiableList(copyItems(inputs));
        this.fluids = Collections.unmodifiableList(copyFluids(fluids));
        this.outputs = Collections.unmodifiableList(copyItems(outputs));
        this.source = source;
        this.runs = Math.max(1, runs);
    }

    /** The item inputs of one run (the pattern's divided by its runs). */
    public List<ItemStack> runInputs() {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : inputs) {
            ItemStack c = s.copy();
            c.stackSize = Math.max(1, s.stackSize / runs);
            out.add(c);
        }
        return out;
    }

    /** The fluid inputs of one run. */
    public List<FluidStack> runFluids() {
        List<FluidStack> out = new ArrayList<FluidStack>();
        for (FluidStack f : fluids) {
            FluidStack c = f.copy();
            c.amount = Math.max(1, f.amount / runs);
            out.add(c);
        }
        return out;
    }

    /** A Factory Gateway's line ("factory:" + the product's fluid name): no inputs - the plant has its own store; drops out. */
    public static final String FACTORY = "factory:";

    public static final String FACTORY_ITEM = "factory-item";
    public static final String FACTORY_BLOCKED = "factory-blocked";

    public boolean isFactory() {
        return isFactoryItem() || source != null && source.startsWith(FACTORY);
    }

    public boolean isFactoryItem() {
        return FACTORY_ITEM.equals(source);
    }

    public boolean isFactoryBlocked() {
        return FACTORY_BLOCKED.equals(source);
    }

    /** The product's fluid name of a factory line (null - not one). */
    public String factoryFluid() {
        return source != null && source.startsWith(FACTORY) ? source.substring(FACTORY.length()) : null;
    }

    public boolean valid() {
        return (!inputs.isEmpty() || !fluids.isEmpty() || isFactory()) && !outputs.isEmpty()
                && inputs.size() <= MAX_IN && fluids.size() <= MAX_FLUIDS && outputs.size() <= MAX_OUT;
    }

    /** The pattern's data, or null if the stack holds none (or a broken one). */
    public static FluidPatternData read(ItemStack stack) {
        NBTTagCompound t = stack == null ? null : stack.getTagCompound();
        if (t == null || !t.hasKey(OUT)) {
            return null;
        }
        List<ItemStack> in = readItems(t.getTagList(IN, 10));
        List<ItemStack> out = readItems(t.getTagList(OUT, 10));
        List<FluidStack> fl = new ArrayList<FluidStack>();
        NBTTagList fls = t.getTagList(FLUIDS, 10);
        for (int i = 0; i < fls.tagCount(); i++) {
            NBTTagCompound f = fls.getCompoundTagAt(i);
            Fluid fluid = FluidRegistry.getFluid(f.getString("F"));
            int mb = f.getInteger("A");
            if (fluid == null || mb <= 0) {
                return null;                                   // a fluid that no longer exists: the pattern is dead
            }
            fl.add(new FluidStack(fluid, mb));
        }
        if (in == null || out == null) {
            return null;
        }
        FluidPatternData d = new FluidPatternData(in, fl, out, t.hasKey(SOURCE) ? t.getString(SOURCE) : null,
                t.hasKey(RUNS) ? t.getInteger(RUNS) : 1);
        return d.valid() ? d : null;
    }

    /** Writes the data into the stack's NBT (the stack becomes this pattern). */
    public void write(ItemStack stack) {
        NBTTagCompound t = new NBTTagCompound();
        t.setTag(IN, writeItems(inputs));
        t.setTag(OUT, writeItems(outputs));
        NBTTagList fls = new NBTTagList();
        for (FluidStack f : fluids) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("F", FluidRegistry.getFluidName(f.getFluid()));
            c.setInteger("A", f.amount);
            fls.appendTag(c);
        }
        t.setTag(FLUIDS, fls);
        if (source != null) {
            t.setString(SOURCE, source);
        }
        if (runs > 1) {
            t.setInteger(RUNS, runs);
        }
        stack.setTagCompound(t);
    }

    private static List<ItemStack> readItems(NBTTagList l) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            ItemStack s = ItemStack.loadItemStackFromNBT(c);
            if (s == null) {
                return null;                                   // an item that no longer exists
            }
            s.stackSize = Math.max(1, c.getInteger("Cnt"));
            out.add(s);
        }
        return out;
    }

    private static NBTTagList writeItems(List<ItemStack> items) {
        NBTTagList l = new NBTTagList();
        for (ItemStack s : items) {
            NBTTagCompound c = new NBTTagCompound();
            ItemStack one = s.copy();
            one.stackSize = 1;
            one.writeToNBT(c);
            c.setInteger("Cnt", s.stackSize);
            l.appendTag(c);
        }
        return l;
    }

    private static List<ItemStack> copyItems(List<ItemStack> l) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : l) {
            if (s != null && s.stackSize > 0) {
                out.add(s.copy());
            }
        }
        return out;
    }

    private static List<FluidStack> copyFluids(List<FluidStack> l) {
        List<FluidStack> out = new ArrayList<FluidStack>();
        for (FluidStack f : l) {
            if (f != null && f.getFluid() != null && f.amount > 0) {
                out.add(f.copy());
            }
        }
        return out;
    }
}
