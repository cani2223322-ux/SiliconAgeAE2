package com.saae.gui;

import com.saae.tile.TileFactoryGatewaySA;
import com.saae.tile.TileMultiControllerSA;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public class ContainerMultiControllerSA extends Container {
    final TileMultiControllerSA tile;
    private final InventoryBasic display = new InventoryBasic("multi", false, 1);
    private int page, productPage, choices;
    private String selected = "", other = "";
    public ContainerMultiControllerSA(TileMultiControllerSA t) {
        tile = t;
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
    NBTTagCompound data() {
        ItemStack s = display.getStackInSlot(0);
        return s == null || s.stackTagCompound == null ? new NBTTagCompound() : s.stackTagCompound;
    }
    @Override
    public void detectAndSendChanges() {
        if (!tile.getWorldObj().isRemote) {
            NBTTagCompound n = tile.snapshot(page);
            if (!other.equals(n.getString("other"))) {
                other = n.getString("other");
                choices = 0;
            }
            n.setString("selected", selected);
            n.setInteger("choices", choices);
            n.setInteger("page", page); n.setInteger("productPage",productPage);
            if (!n.equals(data())) {
                ItemStack s = new ItemStack(Items.paper);
                s.stackTagCompound = n;
                display.setInventorySlotContents(0, s);
            }
        }
        super.detectAndSendChanges();
    }
    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return !tile.isInvalid() && p.worldObj == tile.getWorldObj()
            && p.getDistanceSq(tile.xCoord + .5, tile.yCoord + .5, tile.zCoord + .5) <= 64;
    }
    @Override
    public ItemStack slotClick(int slot, int key, int mode, EntityPlayer p) {
        return null;
    }
    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int slot) {
        return null;
    }
    @Override
    public boolean enchantItem(EntityPlayer p, int button) {
        if (!canInteractWith(p) || !TileFactoryGatewaySA.canConfigure(tile, p))
            return false;
        NBTTagCompound n = data();
        if (button >= 0 && button < 16)
            tile.adjust(productPage*4 + button % 4, new int[] {-1, 1, -10, 10}[button / 4]);
        else if (button>=40 && button<48) tile.adjust(productPage*4 + button%4, button<44 ? -100 : 100);
        else if (button==35 || button==36) productPage=Math.max(0,Math.min(7,productPage+(button==35?-1:1)));
        else if (button == 16 || button == 17) {
            page = Math.max(0, Math.min(Math.max(0, (n.getInteger("count") - 1) / 4), page + (button == 17 ? 1 : -1)));
            selected = "";
        } else if (button >= 20 && button < 24) {
            NBTTagCompound row=n.getCompoundTag("row"+(button-20));
            selected=row.getString("id"); productPage=row.getInteger("offset")/4;
        }
        else if (button == 24 && !selected.isEmpty()) {
            tile.detach(selected);
            selected = "";
        } else if (button >= 30 && button < 34)
            choices ^= 1 << (productPage*4+button-30);
        else if (button == 34 && !other.isEmpty())
            tile.merge(other, choices, p);
        else
            return false;
        detectAndSendChanges();
        return true;
    }
}
