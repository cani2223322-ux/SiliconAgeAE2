package com.saae.pattern;

import java.util.ArrayList;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.item.ItemFluidDropSA;

import appeng.api.AEApi;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEItemStack;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

/**
 * A Fluid Pattern as AE2 sees it: a processing pattern (not a crafting-table one) of its item inputs and item
 * outputs. The fluids are not AE2's business - the Improved ME Pattern Interface takes them out of the ME fluid
 * storage itself when AE2 pushes the job (and refuses the push while they are short).
 */
public final class FluidPatternDetails implements ICraftingPatternDetails {

    private final ItemStack pattern;
    public final FluidPatternData data;
    private final IAEItemStack[] inputs;
    private final IAEItemStack[] outputs;
    private int priority;

    public FluidPatternDetails(ItemStack pattern, FluidPatternData data) {
        this.pattern = pattern.copy();
        this.pattern.stackSize = 1;
        this.data = data;
        IAEItemStack[] ins = toAE(data.inputs);
        // AE2's CraftingCPUCluster.executeCrafting skips pushPattern() completely when inputs[] is empty
        // (its local `found` flag stays false). Attach one virtual order token for fluid-only patterns.
        if (ins.length == 0 && !data.fluids.isEmpty() && ModSAAE.drop != null) {
            IAEItemStack tok = AEApi.instance().storage().createItemStack(ItemFluidDropSA.token(1));
            if (tok != null) {
                ins = new IAEItemStack[]{tok};
            }
        }
        this.inputs = ins;
        this.outputs = toAE(data.outputs);
    }

    private static IAEItemStack[] toAE(List<ItemStack> l) {
        List<IAEItemStack> out = new ArrayList<IAEItemStack>();
        for (ItemStack s : l) {
            IAEItemStack a = AEApi.instance().storage().createItemStack(s);
            if (a != null) {
                a.setStackSize(s.stackSize);
                out.add(a);
            }
        }
        return out.toArray(new IAEItemStack[out.size()]);
    }

    public List<FluidStack> fluids() {
        return data.fluids;
    }

    @Override
    public ItemStack getPattern() {
        return pattern;
    }

    @Override
    public boolean isValidItemForSlot(int slot, ItemStack stack, World world) {
        return false;                                         // only for crafting-table patterns
    }

    @Override
    public boolean isCraftable() {
        return false;                                         // a processing pattern
    }

    @Override
    public IAEItemStack[] getInputs() {
        return inputs;
    }

    @Override
    public IAEItemStack[] getCondensedInputs() {
        return inputs;                                        // FluidPatternData keeps one entry per kind
    }

    @Override
    public IAEItemStack[] getCondensedOutputs() {
        return outputs;
    }

    @Override
    public IAEItemStack[] getOutputs() {
        return outputs;
    }

    @Override
    public boolean canSubstitute() {
        return false;
    }

    @Override
    public ItemStack getOutput(InventoryCrafting craft, World world) {
        return null;                                          // processing: AE2 never asks
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public void setPriority(int priority) {
        this.priority = priority;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FluidPatternDetails && ItemStack.areItemStackTagsEqual(pattern, ((FluidPatternDetails) o).pattern)
                && pattern.isItemEqual(((FluidPatternDetails) o).pattern);
    }

    @Override
    public int hashCode() {
        return pattern.getTagCompound() == null ? 0 : pattern.getTagCompound().hashCode();
    }
}
