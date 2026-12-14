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
    private int page, productPage, choices, section;
    private String selected = "", other = "";
    private EntityPlayer renamePlayer;
    private RenameFactorySA pendingRename;
    synchronized void queueRename(EntityPlayer player,RenameFactorySA request) {
        renamePlayer=player;
        pendingRename=request;
    }
    private synchronized void applyRename() {
        if (pendingRename==null) return;
        if (renamePlayer.openContainer==this && canInteractWith(renamePlayer) && selected.equals(pendingRename.id)
            && TileFactoryGatewaySA.canConfigure(tile,renamePlayer))
            tile.renameMember(selected,pendingRename.name);
        pendingRename=null;
        renamePlayer=null;
    }

    void handleBridgeAction(EntityPlayer player, BridgeActionSA msg) {
        if (player == null || !canInteractWith(player) || !TileFactoryGatewaySA.canConfigure(tile, player)) {
            return;
        }
        String targetId = (msg.bridgeId == null || msg.bridgeId.isEmpty()) ? selected : msg.bridgeId;
        if (!targetId.isEmpty()) {
            tile.handleBridgeAction(player, targetId, msg.action, msg.arg);
            detectAndSendChanges();
        }
    }

    void handleDisposalAction(EntityPlayer player, DisposalActionSA msg) {
        if (player == null || !canInteractWith(player) || !TileFactoryGatewaySA.canConfigure(tile, player)) {
            return;
        }
        switch (msg.action) {
            case DisposalActionSA.ACT_TOGGLE:
                tile.toggleDisposalEnabled();
                break;
            case DisposalActionSA.ACT_ADD:
                tile.addDisposalRule(msg.fluid);
                break;
            case DisposalActionSA.ACT_REMOVE:
                tile.removeDisposalRule(msg.fluid);
                break;
            case DisposalActionSA.ACT_ADJUST_MAX:
                tile.adjustDisposalMax(msg.fluid, (int) msg.amount);
                break;
            case DisposalActionSA.ACT_DRAIN:
                tile.startDisposalDrain(msg.fluid, msg.amount, false);
                break;
            case DisposalActionSA.ACT_DRAIN_ZERO:
                tile.startDisposalDrain(msg.fluid, 0L, true);
                break;
            case DisposalActionSA.ACT_STOP_DRAIN:
                tile.stopDisposalDrain(msg.fluid);
                break;
            case DisposalActionSA.ACT_SET_MAX:
                tile.setDisposalMax(msg.fluid, (int) msg.amount, msg.amount > 0L);
                break;
            case DisposalActionSA.ACT_TOGGLE_AUTO:
                tile.toggleDisposalAuto(msg.fluid);
                break;
            case DisposalActionSA.ACT_STOP_AUTO:
                tile.setDisposalAuto(msg.fluid, false);
                break;
            case DisposalActionSA.ACT_TOGGLE_MODE:
                tile.toggleDisposalMode();
                break;
            default:
                return;
        }
        detectAndSendChanges();
    }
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
            applyRename();
            NBTTagCompound n = tile.snapshot(page, section);
            section = n.getInteger("section");
            page = n.getInteger("page");
            if (!other.equals(n.getString("other"))) {
                other = n.getString("other");
                choices = 0;
                productPage = 0;
            }
            boolean present = false;
            for (int i = 0; i < 4; i++)
                if (selected.equals(n.getCompoundTag("row"+i).getString("id"))) present = true;
            if (!present || selected.isEmpty()) selected = n.getCompoundTag("row0").getString("id");
            n.setString("selected", selected);
            n.setInteger("choices", choices);
            int length = other.isEmpty() ? n.getInteger("length") : 32;
            int pages = Math.max(1, (length+3)/4);
            productPage = Math.max(0, Math.min(productPage, pages-1));
            n.setInteger("pages", pages);
            n.setInteger("first", (other.isEmpty() ? n.getInteger("start") : 0) + productPage*4);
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
    static final int THOUSAND_BASE = 56;
    static final int CANCEL_BASE = 64;

    @Override
    public boolean enchantItem(EntityPlayer p, int button) {
        if (!canInteractWith(p) || !TileFactoryGatewaySA.canConfigure(tile, p))
            return false;
        NBTTagCompound n = data();
        if (button >= 50 && button <= 54 && other.isEmpty()) {
            int[] counts = n.getIntArray("families");
            if (counts.length <= button - 50 || counts[button - 50] == 0) return false;
            section = button - 50;
            page = productPage = 0;
            selected = "";
        } else if ((button >= 0 && button < 16) || (button >= 40 && button < 48)
                || (button >= THOUSAND_BASE && button < THOUSAND_BASE + 8)) {
            int line = n.getInteger("first") + button%4;
            if (!other.isEmpty() || line >= n.getInteger("start")+n.getInteger("length")) return false;
            int magnitude = button >= THOUSAND_BASE ? 1000 : button >= 40 ? 100 : button >= 8 ? 10 : 1;
            int step = button % 8 < 4 ? -magnitude : magnitude;
            tile.adjust(line, step);
        } else if (button >= CANCEL_BASE && button < CANCEL_BASE + 4) {
            int line = n.getInteger("first") + (button - CANCEL_BASE);
            if (!other.isEmpty() || line >= n.getInteger("start") + n.getInteger("length")) return false;
            tile.cancelOrder(line);
        } else if (button==35 || button==36) productPage=Math.max(0,Math.min(n.getInteger("pages")-1,productPage+(button==35?-1:1)));
        else if (button == 16 || button == 17) {
            page = Math.max(0, Math.min(Math.max(0, (n.getInteger("visible") - 1) / 4), page + (button == 17 ? 1 : -1)));
            selected = "";
        } else if (button >= 20 && button < 24) {
            NBTTagCompound row=n.getCompoundTag("row"+(button-20));
            selected=row.getString("id"); productPage=0;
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
