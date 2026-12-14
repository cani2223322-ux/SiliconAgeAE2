package com.saae.gui;

import com.saae.tile.TileFactoryGatewaySA;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Server-client synced container for an ME Factory Gateway attached to a Ground or Space Bridge. */
public class ContainerBridgeGatewaySA extends Container {

    public final TileFactoryGatewaySA tile;
    private final InventoryBasic display = new InventoryBasic("bridgeGw", false, 1);

    public ContainerBridgeGatewaySA(TileFactoryGatewaySA tile) {
        this.tile = tile;
        addSlotToContainer(new Slot(display, 0, -10000, -10000) {
            @Override
            public boolean canTakeStack(EntityPlayer player) {
                return false;
            }

            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });
    }

    public NBTTagCompound data() {
        ItemStack s = display.getStackInSlot(0);
        return s == null || s.stackTagCompound == null ? new NBTTagCompound() : s.stackTagCompound;
    }

    void handleBridgeAction(EntityPlayer player, BridgeActionSA msg) {
        if (player == null || !canInteractWith(player)) {
            return;
        }
        tile.performBridgeAction(player, msg.action, msg.arg);
        detectAndSendChanges();
    }

    @Override
    public void detectAndSendChanges() {
        if (tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            NBTTagCompound snap = tile.bridgeSnapshot();
            if (!snap.equals(data())) {
                ItemStack s = new ItemStack(Items.paper);
                s.stackTagCompound = snap;
                display.setInventorySlotContents(0, s);
            }
        }
        super.detectAndSendChanges();
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return !tile.isInvalid()
                && tile.getWorldObj().getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile
                && (tile.getWorldObj().isRemote || tile.hasBridgeTarget())
                && p.getDistanceSq(tile.xCoord + 0.5, tile.yCoord + 0.5, tile.zCoord + 0.5) <= 64;
    }

    @Override
    public ItemStack slotClick(int slot, int key, int mode, EntityPlayer p) {
        return null;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int slot) {
        return null;
    }
}
