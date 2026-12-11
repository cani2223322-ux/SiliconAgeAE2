package com.saae.tile;

import java.util.EnumSet;

import com.saae.init.ModSAAE;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/**
 * ME Disposal Tank tile entity: connects to an AE2 grid (1 channel), links to the ME Factory Multicontroller
 * via an AE2 memory card, and voids excess or ordered fluids/gases at up to 50,000 mB/s per tank.
 */
public class TileDisposalTankSA extends TileEntity implements IGridBlock, IGridHost, IActionHost {

    /** Maximum disposal rate per active tank: 50,000 mB/s (2,500 mB/tick). */
    public static final int RATE_PER_SECOND = 50000;
    public static final int RATE_PER_4_TICKS = 10000;
    private static final double IDLE_POWER = 2.0;
    private static final double ACTIVE_POWER_PER_10K = 16.0;

    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;
    private String disposalId = "";

    private int tickCounter;
    private int drainedThisSecond;
    private int lastRatePerSecond;
    private String lastFluid = "";
    private int idleSeconds;

    public String disposalId() {
        if (disposalId.isEmpty()) {
            disposalId = FactoryGroupsSA.id();
            markDirty();
        }
        return disposalId;
    }

    public void setOwner(EntityPlayer player) {
        if (player != null) {
            ownerId = AEApi.instance().registries().players().getID(player);
            if (node != null && ownerId >= 0) {
                node.setPlayerID(ownerId);
            }
            markDirty();
        }
    }

    public boolean online() {
        return node != null && node.isActive();
    }

    public IGrid grid() {
        return node == null ? null : node.getGrid();
    }

    public int lastRatePerSecond() {
        return lastRatePerSecond;
    }

    public String lastFluid() {
        return lastFluid;
    }

    public static boolean canConfigure(TileDisposalTankSA tile, EntityPlayer player) {
        if (tile == null || player == null) {
            return false;
        }
        IGrid g = tile.grid();
        if (g == null) {
            return true;
        }
        ISecurityGrid sec = g.getCache(ISecurityGrid.class);
        return sec == null || !sec.isAvailable() || sec.hasPermission(player, SecurityPermissions.BUILD);
    }

    /**
     * Voids up to `maxMb` mB of `fluid` from the ME fluid storage using AE energy.
     * Returns the actual number of mB voided.
     */
    public int voidFluid(IStorageGrid storage, Fluid fluid, int maxMb) {
        if (!online() || storage == null || fluid == null || maxMb <= 0) {
            return 0;
        }
        IMEMonitor<IAEFluidStack> inv = storage.getFluidInventory();
        IGrid g = grid();
        if (inv == null || g == null) {
            return 0;
        }
        IEnergyGrid eg = g.getCache(IEnergyGrid.class);
        double neededPower = Math.max(0.5, ACTIVE_POWER_PER_10K * (maxMb / 10000.0));
        if (eg != null) {
            double avail = eg.extractAEPower(neededPower, Actionable.SIMULATE, PowerMultiplier.CONFIG);
            if (avail < 0.25) {
                return 0;
            }
            if (avail < neededPower) {
                maxMb = (int) Math.max(1L, Math.floor(maxMb * (avail / neededPower)));
            }
        }

        IAEFluidStack req = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, maxMb));
        if (req == null) {
            return 0;
        }
        IAEFluidStack extracted = inv.extractItems(req, Actionable.MODULATE, new MachineSource(this));
        if (extracted == null || extracted.getStackSize() <= 0) {
            return 0;
        }
        int moved = (int) Math.min(Integer.MAX_VALUE, extracted.getStackSize());
        if (eg != null) {
            double actualPower = Math.max(0.25, ACTIVE_POWER_PER_10K * (moved / 10000.0));
            eg.extractAEPower(actualPower, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }
        drainedThisSecond += moved;
        lastFluid = fluid.getName();
        idleSeconds = 0;
        return moved;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (node == null) {
            node = AEApi.instance().createGridNode(this);
            if (nodeTag != null) {
                node.loadFromNBT("node", nodeTag);
                nodeTag = null;
            }
            if (ownerId >= 0) {
                node.setPlayerID(ownerId);
            }
            node.updateState();
        }
        tickCounter++;
        if (tickCounter >= 20) {
            tickCounter = 0;
            lastRatePerSecond = drainedThisSecond;
            drainedThisSecond = 0;
            if (lastRatePerSecond == 0) {
                idleSeconds++;
                if (idleSeconds >= 3) {
                    lastFluid = "";
                }
            }
        }
    }

    public void onBreak() {
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (node != null) {
            NBTTagCompound nt = new NBTTagCompound();
            node.saveToNBT("node", nt);
            tag.setTag("aeNode", nt);
        } else if (nodeTag != null) {
            tag.setTag("aeNode", nodeTag);
        }
        if (ownerId >= 0) {
            tag.setInteger("owner", ownerId);
        }
        if (!disposalId.isEmpty()) {
            tag.setString("disposalId", disposalId);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        nodeTag = tag.hasKey("aeNode") ? tag.getCompoundTag("aeNode") : null;
        ownerId = tag.hasKey("owner") ? tag.getInteger("owner") : -1;
        disposalId = tag.getString("disposalId");
    }

    // ---------- IGridBlock ----------

    @Override
    public double getIdlePowerUsage() {
        return IDLE_POWER;
    }

    @Override
    public EnumSet<GridFlags> getFlags() {
        return EnumSet.of(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public boolean isWorldAccessible() {
        return true;
    }

    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Override
    public AEColor getGridColor() {
        return AEColor.Transparent;
    }

    @Override
    public void onGridNotification(GridNotification notification) {
    }

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {
    }

    @Override
    public EnumSet<ForgeDirection> getConnectableSides() {
        return EnumSet.allOf(ForgeDirection.class);
    }

    @Override
    public IGridHost getMachine() {
        return this;
    }

    @Override
    public void gridChanged() {
    }

    @Override
    public ItemStack getMachineRepresentation() {
        return new ItemStack(ModSAAE.disposalTank);
    }

    // ---------- IGridHost / IActionHost ----------

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {
        return node;
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {
        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.func_147480_a(xCoord, yCoord, zCoord, true);
        }
    }

    @Override
    public IGridNode getActionableNode() {
        return node;
    }
}
