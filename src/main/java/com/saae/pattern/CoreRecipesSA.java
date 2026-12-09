package com.saae.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.sc.item.ItemToolSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * The core's machine recipes as Fluid Patterns. Only recipes AE2 can track are offered: at least one item
 * output (by-products by chance and fluid outputs are not counted - fluid outputs stay in the machine's tanks
 * for the player's pipes). Tools (diamond wire, photomask...) only wear in a run, so they are left out of the
 * pattern - they stay in the machine - unless the recipe uses them up whole.
 */
public final class CoreRecipesSA {

    public static final int MAX_MULT = 16;
    private static List<MachineType> types;

    private CoreRecipesSA() {
    }

    /** The machine types that have at least one such recipe, in the enum's order (the same on both sides). */
    public static synchronized List<MachineType> types() {
        if (types == null) {
            List<MachineType> l = new ArrayList<MachineType>();
            for (MachineType t : MachineType.values()) {
                if (!recipes(t).isEmpty()) {
                    l.add(t);
                }
            }
            types = Collections.unmodifiableList(l);
        }
        return types;
    }

    public static List<MachineRecipe> recipes(MachineType t) {
        List<MachineRecipe> out = new ArrayList<MachineRecipe>();
        List<MachineRecipe> all = RecipeRegistry.recipesFor(t);
        if (all == null) {
            return out;
        }
        for (MachineRecipe r : all) {
            if (usable(r)) {
                out.add(r);
            }
        }
        return out;
    }

    static boolean usable(MachineRecipe r) {
        boolean anyOut = false;
        if (r.outputs != null) {
            for (ItemStack s : r.outputs) {
                anyOut |= s != null && s.stackSize > 0;
            }
        }
        return anyOut && pattern(r, 1).valid();
    }

    public static String sourceKey(MachineType t) {
        return "sc.machine." + t.name().toLowerCase(Locale.ROOT);
    }

    /** The recipe `times` over, as a pattern's data. */
    public static FluidPatternData pattern(MachineRecipe r, int times) {
        List<ItemStack> in = new ArrayList<ItemStack>();
        if (r.inputs != null) {
            for (ItemStack s : r.inputs) {
                if (s == null || s.stackSize <= 0 || s.getItem() instanceof ItemToolSC && !r.consumesToolsWhole()) {
                    continue;
                }
                ItemStack c = s.copy();
                if (c.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    c.setItemDamage(0);                       // AE2 takes a concrete item out of storage
                }
                c.stackSize = s.stackSize * times;
                merge(in, c);
            }
        }
        List<FluidStack> fl = new ArrayList<FluidStack>();
        for (FluidStack f : new FluidStack[]{r.fluidInputA, r.fluidInputB}) {
            if (f != null && f.getFluid() != null && f.amount > 0) {
                FluidStack c = f.copy();
                c.amount = f.amount * times;
                fl.add(c);
            }
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (r.outputs != null) {
            for (ItemStack s : r.outputs) {
                if (s != null && s.stackSize > 0) {
                    ItemStack c = s.copy();
                    c.stackSize = s.stackSize * times;
                    merge(out, c);
                }
            }
        }
        return new FluidPatternData(in, fl, out, sourceKey(r.type), times);
    }

    private static void merge(List<ItemStack> l, ItemStack s) {
        for (ItemStack e : l) {
            if (e.isItemEqual(s) && ItemStack.areItemStackTagsEqual(e, s)) {
                e.stackSize += s.stackSize;
                return;
            }
        }
        l.add(s);
    }

    /** The tools a recipe keeps in the machine (shown in the encoder: put them in the machine yourself). */
    public static List<ItemStack> tools(MachineRecipe r) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (r.inputs != null && !r.consumesToolsWhole()) {
            for (ItemStack s : r.inputs) {
                if (s != null && s.getItem() instanceof ItemToolSC) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
