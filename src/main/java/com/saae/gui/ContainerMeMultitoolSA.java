package com.saae.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saae.gui.MultitoolNetSA.DeviceEntry;
import com.saae.gui.MultitoolNetSA.MsgSync;
import com.saae.item.ItemMeMultitoolSA;

import appeng.api.implementations.items.IUpgradeModule;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.items.contents.NetworkToolViewer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * Container for the ME Quantum Multitool GUI.
 * Exposes the native AE2 NetworkToolViewer (9 upgrade card slots stored in NBT "inv"),
 * locks the held multitool slot against moving/duping, handles mode/facade/copy-buffer actions,
 * and streams live ME grid diagnostics when opened on an AE2 host / cable.
 */
public class ContainerMeMultitoolSA extends Container {

    public static final int CARDS_X = 227, CARDS_Y = 67;
    public static final int INV_X = 77, INV_Y = 158;
    public static final int HOTBAR_Y = 216;

    private final InventoryPlayer playerInv;
    private final EntityPlayer player;
    private final int toolSlot;
    private final NetworkToolViewer viewer;
    private final World world;
    private final boolean hasTarget;
    private final int targetX, targetY, targetZ;

    private int tickDiv;
    private int lastDigest = Integer.MIN_VALUE;

    public ContainerMeMultitoolSA(InventoryPlayer inv, World world, boolean hasTarget, int tx, int ty, int tz) {
        this.playerInv = inv;
        this.player = inv.player;
        this.toolSlot = inv.currentItem;
        this.world = world;
        this.hasTarget = hasTarget;
        this.targetX = tx;
        this.targetY = ty;
        this.targetZ = tz;

        ItemStack held = heldStack();
        IGridHost host = null;
        if (hasTarget && world != null) {
            TileEntity te = world.getTileEntity(tx, ty, tz);
            if (te instanceof IGridHost) {
                host = (IGridHost) te;
            }
        }
        this.viewer = held != null ? new NetworkToolViewer(held, host) : null;

        // 0..8: 3x3 AE2 upgrade cards
        if (viewer != null) {
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    addSlotToContainer(new UpgradeCardSlot(viewer, r * 3 + c, CARDS_X + c * 18, CARDS_Y + r * 18));
                }
            }
        }

        // 9..35: player main inventory
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlotToContainer(new Slot(inv, 9 + r * 9 + c, INV_X + c * 18, INV_Y + r * 18));
            }
        }

        // 36..44: player hotbar (multitool slot is locked)
        for (int c = 0; c < 9; c++) {
            if (c == toolSlot) {
                addSlotToContainer(new LockedSlot(inv, c, INV_X + c * 18, HOTBAR_Y));
            } else {
                addSlotToContainer(new Slot(inv, c, INV_X + c * 18, HOTBAR_Y));
            }
        }
    }

    public int getToolSlot() {
        return toolSlot;
    }

    public ItemStack heldStack() {
        if (toolSlot < 0 || toolSlot >= playerInv.mainInventory.length) {
            return null;
        }
        ItemStack s = playerInv.mainInventory[toolSlot];
        return s != null && s.getItem() instanceof ItemMeMultitoolSA ? s : null;
    }

    public NetworkToolViewer getViewer() {
        return viewer;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return heldStack() != null;
    }

    @Override
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer p) {
        // Prevent hotbar swap (mode 2) or clicking onto the locked multitool slot
        if (mode == 2 && clickedButton == toolSlot) {
            return null;
        }
        if (slotId >= 0 && slotId < inventorySlots.size()) {
            Slot s = (Slot) inventorySlots.get(slotId);
            if (s instanceof LockedSlot) {
                return null;
            }
        }
        ItemStack res = super.slotClick(slotId, clickedButton, mode, p);
        if (viewer != null) {
            ((IInventory) viewer).markDirty();
        }
        return res;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        if (viewer == null || index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack() || slot instanceof LockedSlot) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index < 9) {
            if (!mergeItemStack(stack, 9, inventorySlots.size(), true)) {
                return null;
            }
        } else {
            if (!isUpgradeCard(stack)) {
                return null;
            }
            if (!mergeItemStack(stack, 0, 9, false)) {
                return null;
            }
        }
        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        ((IInventory) viewer).markDirty();
        return copy;
    }

    @Override
    public void onContainerClosed(EntityPlayer p) {
        super.onContainerClosed(p);
        if (viewer != null) {
            ((IInventory) viewer).markDirty();
        }
        playerInv.markDirty();
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote) {
            return;
        }
        if (++tickDiv >= 10 || lastDigest == Integer.MIN_VALUE) {
            tickDiv = 0;
            syncToClient(false);
        }
    }

    public void handleAction(int action, int arg) {
        ItemStack s = heldStack();
        if (s == null) {
            return;
        }
        if (action == MultitoolNetSA.ACT_SET_MODE) {
            ItemMeMultitoolSA.setMode(s, arg);
            playerInv.markDirty();
            syncToClient(true);
        } else if (action == MultitoolNetSA.ACT_TOGGLE_FACADES) {
            ItemMeMultitoolSA.setHideFacades(s, !ItemMeMultitoolSA.isHideFacades(s));
            playerInv.markDirty();
            syncToClient(true);
        } else if (action == MultitoolNetSA.ACT_CLEAR_COPY) {
            ItemMeMultitoolSA.clearCopy(s);
            playerInv.markDirty();
            syncToClient(true);
        }
    }

    public MsgSync buildSyncPacket() {
        MsgSync pkt = new MsgSync();
        pkt.windowId = windowId;
        ItemStack s = heldStack();
        if (s != null) {
            pkt.mode = ItemMeMultitoolSA.modeOf(s);
            pkt.hideFacades = ItemMeMultitoolSA.isHideFacades(s);
            pkt.charge = ItemMeMultitoolSA.chargeOf(s);
            pkt.maxCharge = ItemMeMultitoolSA.MAX_CHARGE;
            pkt.copyKind = ItemMeMultitoolSA.copyKindOf(s);
            pkt.copyDetail = ItemMeMultitoolSA.copyDetailOf(s);
        }
        if (hasTarget && world != null && !world.isRemote) {
            TileEntity te = world.getTileEntity(targetX, targetY, targetZ);
            IGridNode node = ItemMeMultitoolSA.findGridNode(te);
            IGrid grid = node != null ? node.getGrid() : null;
            if (grid != null) {
                pkt.hasGrid = true;
                fillGridStats(pkt, grid, node);
            }
        }
        return pkt;
    }

    private void fillGridStats(MsgSync pkt, IGrid grid, IGridNode clickedNode) {
        IEnergyGrid eg = (IEnergyGrid) grid.getCache(IEnergyGrid.class);
        if (eg != null) {
            pkt.gridPowered = eg.isNetworkPowered();
            pkt.avgUsage = Math.round(eg.getAvgPowerUsage() * 100.0);
            pkt.avgInject = Math.round(eg.getAvgPowerInjection() * 100.0);
            pkt.storedPower = Math.round(eg.getStoredPower());
            pkt.maxPower = Math.round(eg.getMaxStoredPower());
        }

        // Channel info from the clicked node (if it carries channels)
        int usedCh = 0;
        int maxCh = 0;
        if (clickedNode != null && clickedNode.getGridBlock() != null) {
            boolean dense = clickedNode.getGridBlock().getFlags().contains(GridFlags.DENSE_CAPACITY);
            maxCh = dense ? 32 : 8;
            for (appeng.api.networking.IGridConnection c : clickedNode.getConnections()) {
                int ch = c.getUsedChannels();
                if (ch > usedCh) {
                    usedCh = ch;
                }
            }
        }
        pkt.usedChannels = usedCh;
        pkt.maxChannels = maxCh;

        // Aggregate all machines on the grid by representation ItemStack (id + meta)
        Map<String, DeviceAgg> aggMap = new LinkedHashMap<String, DeviceAgg>();
        int nodes = 0;
        for (Class<? extends IGridHost> cls : grid.getMachinesClasses()) {
            for (IGridNode n : grid.getMachines(cls)) {
                if (n == null) {
                    continue;
                }
                nodes++;
                IGridBlock gb = n.getGridBlock();
                if (gb == null) {
                    continue;
                }
                ItemStack rep = gb.getMachineRepresentation();
                if (rep == null || rep.getItem() == null) {
                    continue;
                }
                String key = Item.getIdFromItem(rep.getItem()) + ":" + rep.getItemDamage();
                DeviceAgg agg = aggMap.get(key);
                if (agg == null) {
                    ItemStack one = rep.copy();
                    one.stackSize = 1;
                    agg = new DeviceAgg(one);
                    aggMap.put(key, agg);
                }
                agg.count++;
                double idle = gb.getIdlePowerUsage();
                if (idle > 0) {
                    agg.idleHundredths += Math.round(idle * 100.0);
                }
            }
        }
        pkt.totalNodes = nodes;

        List<DeviceEntry> list = new ArrayList<DeviceEntry>(aggMap.size());
        for (DeviceAgg a : aggMap.values()) {
            list.add(new DeviceEntry(a.icon, a.count, a.idleHundredths));
        }
        Collections.sort(list, new Comparator<DeviceEntry>() {
            @Override
            public int compare(DeviceEntry a, DeviceEntry b) {
                if (a.idleUsageHundredths != b.idleUsageHundredths) {
                    return a.idleUsageHundredths > b.idleUsageHundredths ? -1 : 1;
                }
                if (a.count != b.count) {
                    return a.count > b.count ? -1 : 1;
                }
                String na = a.icon != null ? a.icon.getDisplayName() : "";
                String nb = b.icon != null ? b.icon.getDisplayName() : "";
                return na.compareToIgnoreCase(nb);
            }
        });
        pkt.devices = list;
    }

    public void syncToClient(boolean force) {
        if (!(player instanceof EntityPlayerMP) || windowId == 0) {
            return;
        }
        MsgSync pkt = buildSyncPacket();
        int h = pkt.mode * 31 + (pkt.hideFacades ? 7 : 0) + pkt.charge * 13
                + pkt.copyKind.hashCode() * 17 + pkt.copyDetail.hashCode() * 19
                + (pkt.hasGrid ? 101 : 0) + (pkt.gridPowered ? 3 : 0)
                + (int) (pkt.avgUsage ^ (pkt.avgUsage >>> 32)) * 23
                + (int) (pkt.storedPower / 100L) * 29
                + pkt.usedChannels * 37 + pkt.totalNodes * 41 + pkt.devices.size() * 43;
        for (DeviceEntry d : pkt.devices) {
            h = h * 31 + d.count + (int) d.idleUsageHundredths;
        }
        if (!force && h == lastDigest) {
            return;
        }
        lastDigest = h;
        MultitoolNetSA.sendToPlayer(pkt, (EntityPlayerMP) player);
    }

    public static boolean isUpgradeCard(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (stack.getItem() instanceof IUpgradeModule) {
            return ((IUpgradeModule) stack.getItem()).getType(stack) != null;
        }
        return false;
    }

    private static final class DeviceAgg {
        final ItemStack icon;
        int count;
        long idleHundredths;

        DeviceAgg(ItemStack icon) {
            this.icon = icon;
        }
    }

    private static final class UpgradeCardSlot extends Slot {
        UpgradeCardSlot(IInventory inv, int idx, int x, int y) {
            super(inv, idx, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return isUpgradeCard(stack);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    private static final class LockedSlot extends Slot {
        LockedSlot(IInventory inv, int idx, int x, int y) {
            super(inv, idx, x, y);
        }

        @Override
        public boolean canTakeStack(EntityPlayer p) {
            return false;
        }

        @Override
        public boolean isItemValid(ItemStack s) {
            return false;
        }
    }
}
