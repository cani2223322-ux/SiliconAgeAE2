package com.saae.storage;

import appeng.api.config.Actionable;
import appeng.api.config.AccessRestriction;
import com.sc.tileentity.TileEntityTankSC;
import appeng.api.storage.data.IAEFluidStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

public final class TankBusTransfer {
    private TankBusTransfer() {}

    public static boolean alreadyVisited(IFluidHandler tank, AccessRestriction access, int pass) {
        return pass == 2 && access == AccessRestriction.READ_WRITE && tank instanceof TileEntityTankSC
                && ((TileEntityTankSC)tank).getTank().getFluidAmount() > 0;
    }

    private static FluidStack request(IAEFluidStack stack) {
        FluidStack fluid = stack.getFluidStack().copy();
        fluid.amount = (int)Math.min(stack.getStackSize(), Integer.MAX_VALUE);
        return fluid;
    }

    public static IAEFluidStack injectItems(IFluidHandler tank, ForgeDirection side, IAEFluidStack input, Actionable mode) {
        if (input.getStackSize() <= 0) return input;
        int accepted = tank.fill(side, request(input), mode == Actionable.MODULATE);
        if (accepted == 0) return input;
        long remaining = input.getStackSize() - accepted;
        return remaining == 0 ? null : input.copy().setStackSize(remaining);
    }

    public static IAEFluidStack extractItems(IFluidHandler tank, ForgeDirection side, IAEFluidStack wanted, Actionable mode) {
        if (wanted.getStackSize() <= 0) return null;
        FluidStack taken = tank.drain(side, request(wanted), mode == Actionable.MODULATE);
        return taken == null || taken.amount == 0 ? null : wanted.copy().setStackSize(taken.amount);
    }
}
