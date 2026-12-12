package com.saae.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.sc.item.ItemToolSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;
import com.sc.machine.RecipeRegistry;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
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
        if (t != null && t.isSmelter()) {
            return smelterRecipes(t);
        }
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

    private static int cachedSmeltSize = -1;
    private static List<MachineRecipe> cachedElecSmelt, cachedIndSmelt;

    /**
     * Electric Furnace and Induction Furnace smelt vanilla FurnaceRecipes rather than RecipeRegistry entries.
     * Build a deterministically sorted list so server and client agree on recipe indices.
     */
    @SuppressWarnings("unchecked")
    private static synchronized List<MachineRecipe> smelterRecipes(MachineType t) {
        Map<ItemStack, ItemStack> map = FurnaceRecipes.smelting().getSmeltingList();
        if (map == null || map.isEmpty()) {
            return Collections.emptyList();
        }
        int sz = map.size();
        if (sz != cachedSmeltSize) {
            cachedSmeltSize = sz;
            cachedElecSmelt = null;
            cachedIndSmelt = null;
        }
        if (t == MachineType.ELECTRIC_FURNACE && cachedElecSmelt != null) {
            return cachedElecSmelt;
        }
        if (t == MachineType.INDUCTION_FURNACE && cachedIndSmelt != null) {
            return cachedIndSmelt;
        }
        List<MachineRecipe> out = new ArrayList<MachineRecipe>();
        int ticks = t == MachineType.INDUCTION_FURNACE ? 67 : 100;
        for (Map.Entry<ItemStack, ItemStack> e : map.entrySet()) {
            ItemStack in = e.getKey();
            ItemStack res = e.getValue();
            if (in == null || res == null || in.getItem() == null || res.getItem() == null
                    || in.stackSize <= 0 || res.stackSize <= 0) {
                continue;
            }
            ItemStack inCopy = in.copy();
            if (inCopy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                inCopy.setItemDamage(0);
            }
            ItemStack resCopy = res.copy();
            if (resCopy.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                resCopy.setItemDamage(0);
            }
            MachineRecipe mr = new MachineRecipe(t, new ItemStack[]{inCopy}, null, null,
                    new ItemStack[]{resCopy}, null, null, ticks, 0F);
            if (usable(mr)) {
                out.add(mr);
            }
        }
        Collections.sort(out, new Comparator<MachineRecipe>() {
            @Override
            public int compare(MachineRecipe a, MachineRecipe b) {
                ItemStack ao = a.outputs[0], bo = b.outputs[0];
                int c = cmpInt(Item.getIdFromItem(ao.getItem()), Item.getIdFromItem(bo.getItem()));
                if (c != 0) return c;
                c = cmpInt(ao.getItemDamage(), bo.getItemDamage());
                if (c != 0) return c;
                ItemStack ai = a.inputs[0], bi = b.inputs[0];
                c = cmpInt(Item.getIdFromItem(ai.getItem()), Item.getIdFromItem(bi.getItem()));
                if (c != 0) return c;
                return cmpInt(ai.getItemDamage(), bi.getItemDamage());
            }
        });
        List<MachineRecipe> unmod = Collections.unmodifiableList(out);
        if (t == MachineType.ELECTRIC_FURNACE) {
            cachedElecSmelt = unmod;
        } else if (t == MachineType.INDUCTION_FURNACE) {
            cachedIndSmelt = unmod;
        }
        return unmod;
    }

    private static int cmpInt(int a, int b) {
        return a < b ? -1 : (a == b ? 0 : 1);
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

    /** The tools the recipe a pattern was written from keeps in the machine (empty: none, or not one of the core's recipes). */
    public static List<ItemStack> toolsFor(FluidPatternData d) {
        MachineRecipe r = recipeFor(d);
        return r == null ? Collections.<ItemStack>emptyList() : tools(r);
    }

    /** The fluids the pattern's recipe makes, over all its runs (they stay in the machine's output tanks). */
    public static List<FluidStack> fluidOutputsFor(FluidPatternData d) {
        MachineRecipe r = recipeFor(d);
        List<FluidStack> out = new ArrayList<FluidStack>();
        for (FluidStack f : r == null ? new FluidStack[0] : new FluidStack[]{r.fluidOutputA, r.fluidOutputB}) {
            if (f != null && f.getFluid() != null && f.amount > 0) {
                FluidStack c = f.copy();
                c.amount = f.amount * d.runs;
                out.add(c);
            }
        }
        return out;
    }

    /** The core's recipe a pattern was written from (null: none - written by hand, or the recipe is gone). */
    public static MachineRecipe recipeFor(FluidPatternData d) {
        if (d == null || d.source == null || !d.source.startsWith("sc.machine.")) {
            return null;
        }
        MachineType t;
        try {
            t = MachineType.valueOf(d.source.substring("sc.machine.".length()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
        for (MachineRecipe r : recipes(t)) {
            if (same(pattern(r, d.runs), d)) {
                return r;
            }
        }
        return null;
    }

    static boolean same(FluidPatternData a, FluidPatternData b) {
        return sameItems(a.inputs, b.inputs) && sameItems(a.outputs, b.outputs) && sameFluids(a.fluids, b.fluids);
    }

    private static boolean sameItems(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            ItemStack x = a.get(i), y = b.get(i);
            if (!x.isItemEqual(y) || !ItemStack.areItemStackTagsEqual(x, y) || x.stackSize != y.stackSize) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameFluids(List<FluidStack> a, List<FluidStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).isFluidEqual(b.get(i)) || a.get(i).amount != b.get(i).amount) {
                return false;
            }
        }
        return true;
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
