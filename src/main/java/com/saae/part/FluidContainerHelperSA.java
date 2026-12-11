package com.saae.part;

import com.sc.block.ItemBlockTankSC;
import com.sc.tileentity.TileEntityTankSC;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

/**
 * Fills and drains fluid containers directly against an AE2 fluid IMEMonitor.
 * Supports SiliconAge portable tanks (up to 2048 buckets), IFluidContainerItem, and FluidContainerRegistry buckets.
 */
public final class FluidContainerHelperSA {

    private FluidContainerHelperSA() {
    }

    public static final class TransferResult {
        public final ItemStack result;
        public final ItemStack remainder;
        public final int moved;

        public TransferResult(ItemStack result, ItemStack remainder, int moved) {
            this.result = result;
            this.remainder = remainder;
            this.moved = moved;
        }
    }

    public static boolean isContainer(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (stack.getItem() instanceof ItemBlockTankSC) {
            return true;
        }
        if (stack.getItem() instanceof IFluidContainerItem) {
            return true;
        }
        return FluidContainerRegistry.isContainer(stack);
    }

    public static FluidStack containedFluid(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        if (stack.getItem() instanceof ItemBlockTankSC) {
            return ItemBlockTankSC.contents(stack);
        }
        if (stack.getItem() instanceof IFluidContainerItem) {
            return ((IFluidContainerItem) stack.getItem()).getFluid(stack);
        }
        return FluidContainerRegistry.getFluidForFilledItem(stack);
    }

    /**
     * Fills one item from `stack` with up to `maxAmount` mB (or full capacity if maxAmount <= 0) of `fluid`.
     * Returns null if nothing could be transferred.
     */
    public static TransferResult fillFromNetwork(ItemStack stack, Fluid fluid, int maxAmount,
            IMEMonitor<IAEFluidStack> inv, BaseActionSource src) {
        if (stack == null || stack.stackSize <= 0 || fluid == null || inv == null) {
            return null;
        }

        // 1. SiliconAge portable tank
        if (stack.getItem() instanceof ItemBlockTankSC) {
            int cap = TileEntityTankSC.capacityOf(stack.getItemDamage());
            FluidStack cur = ItemBlockTankSC.contents(stack);
            if (cur != null && cur.getFluid() != null && cur.getFluid() != fluid) {
                return null;
            }
            int have = cur == null ? 0 : cur.amount;
            int room = cap - have;
            if (room <= 0) {
                return null;
            }
            int want = maxAmount > 0 ? Math.min(room, maxAmount) : room;
            IAEFluidStack req = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, want));
            if (req == null) {
                return null;
            }
            IAEFluidStack sim = inv.extractItems(req.copy(), Actionable.SIMULATE, src);
            if (sim == null || sim.getStackSize() <= 0) {
                return null;
            }
            int take = (int) Math.min(want, sim.getStackSize());
            IAEFluidStack got = inv.extractItems(req.copy().setStackSize(take), Actionable.MODULATE, src);
            if (got == null || got.getStackSize() <= 0) {
                return null;
            }
            int moved = (int) got.getStackSize();
            ItemStack single = stack.copy();
            single.stackSize = 1;
            NBTTagCompound tag = single.hasTagCompound() ? (NBTTagCompound) single.getTagCompound().copy() : new NBTTagCompound();
            FluidStack updated = new FluidStack(fluid, have + moved);
            tag.setTag("Fluid", updated.writeToNBT(new NBTTagCompound()));
            single.setTagCompound(tag);

            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(single, rem, moved);
        }

        // 2. IFluidContainerItem
        if (stack.getItem() instanceof IFluidContainerItem) {
            ItemStack single = stack.copy();
            single.stackSize = 1;
            IFluidContainerItem item = (IFluidContainerItem) single.getItem();
            int cap = item.getCapacity(single);
            FluidStack cur = item.getFluid(single);
            if (cur != null && cur.getFluid() != null && cur.getFluid() != fluid) {
                return null;
            }
            int room = cap - (cur == null ? 0 : cur.amount);
            if (room <= 0) {
                return null;
            }
            int want = maxAmount > 0 ? Math.min(room, maxAmount) : room;
            int acceptedSim = item.fill(single, new FluidStack(fluid, want), false);
            if (acceptedSim <= 0) {
                return null;
            }
            IAEFluidStack req = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, acceptedSim));
            if (req == null) {
                return null;
            }
            IAEFluidStack sim = inv.extractItems(req.copy(), Actionable.SIMULATE, src);
            if (sim == null || sim.getStackSize() <= 0) {
                return null;
            }
            int canTake = item.fill(single, new FluidStack(fluid, (int) Math.min(acceptedSim, sim.getStackSize())), false);
            if (canTake <= 0) {
                return null;
            }
            IAEFluidStack got = inv.extractItems(req.copy().setStackSize(canTake), Actionable.MODULATE, src);
            if (got == null || got.getStackSize() <= 0) {
                return null;
            }
            int filled = item.fill(single, new FluidStack(fluid, (int) got.getStackSize()), true);
            if (filled < (int) got.getStackSize()) {
                // Return any unaccepted remainder back into the ME network
                inv.injectItems(req.copy().setStackSize(got.getStackSize() - filled), Actionable.MODULATE, src);
            }
            if (filled <= 0) {
                return null;
            }
            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(single, rem, filled);
        }

        // 3. FluidContainerRegistry (vanilla / SiliconAge buckets & bottles)
        if (FluidContainerRegistry.isEmptyContainer(stack)) {
            ItemStack single = stack.copy();
            single.stackSize = 1;
            int cap = FluidContainerRegistry.getContainerCapacity(new FluidStack(fluid, FluidContainerRegistry.BUCKET_VOLUME), single);
            if (cap <= 0) {
                cap = FluidContainerRegistry.BUCKET_VOLUME;
            }
            if (maxAmount > 0 && cap > maxAmount) {
                return null;
            }
            ItemStack filled = FluidContainerRegistry.fillFluidContainer(new FluidStack(fluid, cap), single);
            if (filled == null) {
                return null;
            }
            FluidStack exact = FluidContainerRegistry.getFluidForFilledItem(filled);
            int need = exact != null && exact.amount > 0 ? exact.amount : cap;
            IAEFluidStack req = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, need));
            if (req == null) {
                return null;
            }
            IAEFluidStack sim = inv.extractItems(req.copy(), Actionable.SIMULATE, src);
            if (sim == null || sim.getStackSize() < need) {
                return null;
            }
            IAEFluidStack got = inv.extractItems(req.copy(), Actionable.MODULATE, src);
            if (got == null || got.getStackSize() < need) {
                if (got != null && got.getStackSize() > 0) {
                    inv.injectItems(got, Actionable.MODULATE, src);
                }
                return null;
            }
            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(filled, rem, need);
        }

        return null;
    }

    /**
     * Drains one item from `stack` into the ME fluid storage (up to `maxAmount` mB, or all if maxAmount <= 0).
     * Returns null if nothing could be transferred.
     */
    public static TransferResult drainToNetwork(ItemStack stack, int maxAmount,
            IMEMonitor<IAEFluidStack> inv, BaseActionSource src) {
        if (stack == null || stack.stackSize <= 0 || inv == null) {
            return null;
        }

        // 1. SiliconAge portable tank
        if (stack.getItem() instanceof ItemBlockTankSC) {
            FluidStack cur = ItemBlockTankSC.contents(stack);
            if (cur == null || cur.getFluid() == null || cur.amount <= 0) {
                return null;
            }
            int want = maxAmount > 0 ? Math.min(cur.amount, maxAmount) : cur.amount;
            IAEFluidStack push = AEApi.instance().storage().createFluidStack(new FluidStack(cur.getFluid(), want));
            if (push == null) {
                return null;
            }
            IAEFluidStack leftoverSim = inv.injectItems(push.copy(), Actionable.SIMULATE, src);
            long accepted = want - (leftoverSim == null ? 0L : leftoverSim.getStackSize());
            if (accepted <= 0) {
                return null;
            }
            IAEFluidStack leftover = inv.injectItems(push.copy().setStackSize(accepted), Actionable.MODULATE, src);
            int moved = (int) (accepted - (leftover == null ? 0L : leftover.getStackSize()));
            if (moved <= 0) {
                return null;
            }
            ItemStack single = stack.copy();
            single.stackSize = 1;
            NBTTagCompound tag = single.hasTagCompound() ? (NBTTagCompound) single.getTagCompound().copy() : new NBTTagCompound();
            int left = cur.amount - moved;
            if (left > 0) {
                tag.setTag("Fluid", new FluidStack(cur.getFluid(), left).writeToNBT(new NBTTagCompound()));
                single.setTagCompound(tag);
            } else {
                tag.removeTag("Fluid");
                single.setTagCompound(tag.hasNoTags() ? null : tag);
            }
            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(single, rem, moved);
        }

        // 2. IFluidContainerItem
        if (stack.getItem() instanceof IFluidContainerItem) {
            ItemStack single = stack.copy();
            single.stackSize = 1;
            IFluidContainerItem item = (IFluidContainerItem) single.getItem();
            FluidStack cur = item.getFluid(single);
            if (cur == null || cur.getFluid() == null || cur.amount <= 0) {
                return null;
            }
            int want = maxAmount > 0 ? Math.min(cur.amount, maxAmount) : cur.amount;
            FluidStack drainedSim = item.drain(single, want, false);
            if (drainedSim == null || drainedSim.amount <= 0) {
                return null;
            }
            IAEFluidStack push = AEApi.instance().storage().createFluidStack(drainedSim.copy());
            if (push == null) {
                return null;
            }
            IAEFluidStack leftoverSim = inv.injectItems(push.copy(), Actionable.SIMULATE, src);
            int accepted = (int) (drainedSim.amount - (leftoverSim == null ? 0L : leftoverSim.getStackSize()));
            if (accepted <= 0) {
                return null;
            }
            FluidStack drained = item.drain(single, accepted, true);
            if (drained == null || drained.amount <= 0) {
                return null;
            }
            IAEFluidStack leftover = inv.injectItems(
                    AEApi.instance().storage().createFluidStack(drained.copy()), Actionable.MODULATE, src);
            int moved = drained.amount - (leftover == null ? 0 : (int) leftover.getStackSize());
            if (leftover != null && leftover.getStackSize() > 0) {
                item.fill(single, new FluidStack(drained.getFluid(), (int) leftover.getStackSize()), true);
            }
            if (moved <= 0) {
                return null;
            }
            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(single, rem, moved);
        }

        // 3. FluidContainerRegistry (filled buckets / bottles)
        FluidStack cur = FluidContainerRegistry.getFluidForFilledItem(stack);
        if (cur != null && cur.getFluid() != null && cur.amount > 0) {
            if (maxAmount > 0 && cur.amount > maxAmount) {
                return null;
            }
            ItemStack single = stack.copy();
            single.stackSize = 1;
            ItemStack empty = FluidContainerRegistry.drainFluidContainer(single);
            if (empty == null) {
                return null;
            }
            IAEFluidStack push = AEApi.instance().storage().createFluidStack(cur.copy());
            if (push == null) {
                return null;
            }
            IAEFluidStack leftoverSim = inv.injectItems(push.copy(), Actionable.SIMULATE, src);
            if (leftoverSim != null && leftoverSim.getStackSize() > 0) {
                return null;
            }
            IAEFluidStack leftover = inv.injectItems(push.copy(), Actionable.MODULATE, src);
            if (leftover != null && leftover.getStackSize() > 0) {
                return null;
            }
            ItemStack rem = stack.stackSize > 1 ? stack.copy() : null;
            if (rem != null) {
                rem.stackSize = stack.stackSize - 1;
            }
            return new TransferResult(empty, rem, cur.amount);
        }

        return null;
    }
}
