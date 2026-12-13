package com.saae.cell;

import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;

import appeng.api.implementations.tiles.IChestOrDrive;
import appeng.api.storage.ICellHandler;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.ISaveProvider;
import appeng.api.storage.StorageChannel;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IIcon;

/**
 * AE2 ICellHandler for Silicon Age ME Fluid Storage Cells (StorageChannel.FLUIDS).
 */
public class FluidCellHandlerSA implements ICellHandler {

    @Override
    public boolean isCell(ItemStack is) {
        return is != null && is.getItem() == ModSAAE.fluidCell;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public IMEInventoryHandler getCellInventory(ItemStack is, ISaveProvider host, StorageChannel channel) {
        if (channel == StorageChannel.FLUIDS && isCell(is)) {
            return new FluidCellInventorySA(is, host);
        }
        return null;
    }

    @Override
    public IIcon getTopTexture_Light() {
        return SAAEMod.proxy != null ? SAAEMod.proxy.chestTopIcon(0) : null;
    }

    @Override
    public IIcon getTopTexture_Medium() {
        return SAAEMod.proxy != null ? SAAEMod.proxy.chestTopIcon(1) : null;
    }

    @Override
    public IIcon getTopTexture_Dark() {
        return SAAEMod.proxy != null ? SAAEMod.proxy.chestTopIcon(2) : null;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void openChestGui(EntityPlayer player, IChestOrDrive chest, ICellHandler cellHandler,
            IMEInventoryHandler inv, ItemStack is, StorageChannel chan) {
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        FluidCellInventorySA cell = inv instanceof FluidCellInventorySA
                ? (FluidCellInventorySA) inv
                : (isCell(is) ? new FluidCellInventorySA(is, null) : null);
        if (cell == null) {
            return;
        }
        String msg = LangSAAE.tr("saae.fcell.chest.info",
                ItemFluidCellSA.formatBuckets(cell.getUsedMb()),
                ItemFluidCellSA.formatWhole(cell.getTier().capacityBuckets()),
                Integer.valueOf(cell.getUsedTypes()),
                Integer.valueOf(cell.getMaxTypes()));
        player.addChatMessage(new ChatComponentText(msg));
    }

    @Override
    @SuppressWarnings("rawtypes")
    public int getStatusForCell(ItemStack is, IMEInventory handler) {
        if (handler instanceof FluidCellInventorySA) {
            return ((FluidCellInventorySA) handler).getStatus();
        }
        if (isCell(is)) {
            return new FluidCellInventorySA(is, null).getStatus();
        }
        return 0;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public double cellIdleDrain(ItemStack is, IMEInventory handler) {
        if (handler instanceof FluidCellInventorySA) {
            return ((FluidCellInventorySA) handler).getTier().idleDrain;
        }
        if (isCell(is)) {
            return FluidCellTierSA.byMeta(is.getItemDamage()).idleDrain;
        }
        return 0.0D;
    }
}
