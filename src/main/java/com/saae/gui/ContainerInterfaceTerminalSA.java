package com.saae.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saae.gui.InterfaceTerminalNetSA.IfaceRow;
import com.saae.gui.InterfaceTerminalNetSA.MsgAction;
import com.saae.gui.InterfaceTerminalNetSA.MsgSync;
import com.saae.init.ModSAAE;
import com.saae.part.PartInterfaceTerminalSA;
import com.saae.part.PartPatternInterfaceSA;
import com.saae.pattern.ItemFluidPatternSA;
import com.saae.tile.TilePatternInterfaceSA;

import appeng.api.AEApi;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.implementations.tiles.ICraftingMachine;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEItemStack;
import appeng.helpers.DualityInterface;
import appeng.helpers.ICustomNameObject;
import appeng.helpers.IInterfaceHost;
import appeng.parts.misc.PartInterface;
import appeng.tile.misc.TileInterface;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * Container for the ME Improved Interface Terminal.
 * Hosts up to 36 live pattern slots proxied directly to whichever interface the player selects:
 * - SiliconAge Improved ME Pattern Interfaces (blocks & flat panels): all 36 slots, Fluid Patterns.
 * - Vanilla AE2 ME Interfaces (blocks & flat panels): first 9 slots, standard AE2 Encoded Patterns.
 */
public class ContainerInterfaceTerminalSA extends Container {

    // Layout constants shared with GuiInterfaceTerminalSA
    public static final int W = 326, H = 234;
    public static final int LIST_X = 8, LIST_Y = 38, LIST_W = 142, LIST_H = 100;
    public static final int PAT_X = 156, PAT_Y = 24;
    public static final int STAT_X = 156, STAT_Y = 99, STAT_W = 162, STAT_H = 39;
    public static final int INV_X = 8, INV_Y = 152, HOTBAR_Y = 210;
    public static final int INFO_X = 176, INFO_Y = 152, INFO_W = 142, INFO_H = 74;

    public final PartInterfaceTerminalSA part;
    private final EntityPlayer player;
    private final ProxyIfaceInv proxy;

    // Server-side live map of interfaces on the grid
    private final Map<String, LiveTarget> liveMap = new LinkedHashMap<String, LiveTarget>();
    private String selectedKey = "";
    private int syncTicks;
    private int lastDigest = -1;

    // Client-side mirror
    public boolean clientOnline;
    public String clientSelectedKey = "";
    public List<IfaceRow> clientRows = new ArrayList<IfaceRow>();

    public ContainerInterfaceTerminalSA(InventoryPlayer inv, PartInterfaceTerminalSA part) {
        this.part = part;
        this.player = inv.player;
        this.proxy = new ProxyIfaceInv(isRemote());

        // 36 live pattern slots (9x4): all 36 active for SA Improved interfaces, first 9 active for AE2 interfaces
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            final int slotIdx = i;
            addSlotToContainer(new Slot(proxy, i, PAT_X + (i % 9) * 18, PAT_Y + (i / 9) * 18) {
                @Override
                public boolean isItemValid(ItemStack s) {
                    if (s == null) {
                        return false;
                    }
                    if (isRemote()) {
                        IfaceRow sel = clientSelectedRow();
                        if (!clientOnline || sel == null || slotIdx >= sel.slotCap) {
                            return false;
                        }
                        return sel.ae2 ? isAe2Pattern(s) : (s.getItem() instanceof ItemFluidPatternSA);
                    }
                    return proxy.hasTarget() && slotIdx < proxy.slotCap() && proxy.isItemValidForSlot(slotIdx, s);
                }

                @Override
                public boolean canTakeStack(EntityPlayer p) {
                    if (isRemote()) {
                        IfaceRow sel = clientSelectedRow();
                        return clientOnline && sel != null && slotIdx < sel.slotCap;
                    }
                    return proxy.hasTarget() && slotIdx < proxy.slotCap();
                }

                @Override
                public int getSlotStackLimit() {
                    return 1;
                }
            });
        }

        // Player inventory (3x9 + 9 hotbar)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlotToContainer(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlotToContainer(new Slot(inv, c, INV_X + c * 18, HOTBAR_Y));
        }

        if (!isRemote()) {
            rebuildLiveMap();
        }
    }

    public static boolean isAe2Pattern(ItemStack s) {
        return s != null && s.getItem() instanceof ICraftingPatternItem && !(s.getItem() instanceof ItemFluidPatternSA);
    }

    public IfaceRow clientSelectedRow() {
        if (clientSelectedKey == null || clientSelectedKey.isEmpty()) {
            return null;
        }
        for (IfaceRow r : clientRows) {
            if (r.key.equals(clientSelectedKey)) {
                return r;
            }
        }
        return null;
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);
        if (!isRemote()) {
            lastDigest = -1;
            refreshAndSync(true);
        }
    }

    public int liveInterfaceCount() {
        return liveMap.size();
    }

    public String selectedKey() {
        return selectedKey;
    }

    private boolean isRemote() {
        return part.getTile() == null || part.getTile().getWorldObj() == null || part.getTile().getWorldObj().isRemote;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        TileEntity te = part.getTile();
        if (te == null || te.isInvalid() || te.getWorldObj() == null || part.getHost() == null) {
            return false;
        }
        return part.getHost().getPart(part.getSide()) == part
                && p.getDistanceSq(te.xCoord + 0.5, te.yCoord + 0.5, te.zCoord + 0.5) <= 64.0;
    }

    @Override
    public void detectAndSendChanges() {
        if (!isRemote()) {
            if (++syncTicks >= 10) {
                syncTicks = 0;
                refreshAndSync(false);
            }
        }
        super.detectAndSendChanges();
    }

    public void handleAction(EntityPlayerMP p, MsgAction msg) {
        if (!canInteractWith(p)) {
            return;
        }
        if (msg.action == InterfaceTerminalNetSA.ACT_SELECT) {
            if (msg.key != null && liveMap.containsKey(msg.key)) {
                selectedKey = msg.key;
                proxy.setTarget(liveMap.get(selectedKey));
                refreshAndSync(true);
                super.detectAndSendChanges();
            }
        } else if (msg.action == InterfaceTerminalNetSA.ACT_TOGGLE_BYPRODUCTS) {
            LiveTarget t = proxy.getTarget();
            if (t != null && t.sa != null) {
                t.sa.toggleByproducts();
                refreshAndSync(true);
            }
        }
    }

    public void applySync(MsgSync msg) {
        this.clientOnline = msg.online;
        this.clientSelectedKey = msg.selectedKey == null ? "" : msg.selectedKey;
        this.clientRows = msg.rows == null ? new ArrayList<IfaceRow>() : msg.rows;
    }

    private List<IfaceRow> rebuildLiveMap() {
        boolean online = part.isActive() && part.isPowered();
        IGrid grid = online ? part.getGrid() : null;
        liveMap.clear();
        List<IfaceRow> rows = new ArrayList<IfaceRow>();

        if (grid != null) {
            // 1. SiliconAge Improved ME Pattern Interfaces (blocks)
            for (IGridNode n : grid.getMachines(TilePatternInterfaceSA.class)) {
                if (n == null || !n.isActive()) continue;
                IGridHost m = n.getMachine();
                if (m instanceof TilePatternInterfaceSA) {
                    TilePatternInterfaceSA t = (TilePatternInterfaceSA) m;
                    if (!t.isInvalid() && t.getWorldObj() != null) {
                        addSaRow(rows, t, false);
                    }
                }
            }
            // 2. SiliconAge Improved ME Pattern Interfaces (flat cable panels)
            for (IGridNode n : grid.getMachines(PartPatternInterfaceSA.class)) {
                if (n == null || !n.isActive()) continue;
                IGridHost m = n.getMachine();
                if (m instanceof PartPatternInterfaceSA) {
                    PartPatternInterfaceSA p = (PartPatternInterfaceSA) m;
                    TilePatternInterfaceSA logic = p.logic();
                    if (logic != null && logic.getWorldObj() != null) {
                        addSaRow(rows, logic, true);
                    }
                }
            }
            // 3. Vanilla AE2 ME Interfaces (blocks)
            for (IGridNode n : grid.getMachines(TileInterface.class)) {
                if (n == null || !n.isActive()) continue;
                IGridHost m = n.getMachine();
                if (m instanceof TileInterface) {
                    TileInterface ti = (TileInterface) m;
                    if (!ti.isInvalid() && ti.getWorldObj() != null) {
                        addAe2Row(rows, ti, ti, null, false);
                    }
                }
            }
            // 4. Vanilla AE2 ME Interfaces (flat cable panels)
            for (IGridNode n : grid.getMachines(PartInterface.class)) {
                if (n == null || !n.isActive()) continue;
                IGridHost m = n.getMachine();
                if (m instanceof PartInterface) {
                    PartInterface pi = (PartInterface) m;
                    TileEntity te = pi.getTile();
                    if (te != null && !te.isInvalid() && te.getWorldObj() != null) {
                        addAe2Row(rows, pi, te, pi.getSide(), true);
                    }
                }
            }
        }

        Collections.sort(rows, new Comparator<IfaceRow>() {
            @Override
            public int compare(IfaceRow a, IfaceRow b) {
                // Group Improved SA interfaces before AE2 or strictly alphabetical by name?
                // Alphabetical by display name keeps related machines together; tie-break by SA first then key.
                String na = !a.customName.isEmpty() ? a.customName : (a.icon != null ? a.icon.getDisplayName() : "");
                String nb = !b.customName.isEmpty() ? b.customName : (b.icon != null ? b.icon.getDisplayName() : "");
                int c = na.compareToIgnoreCase(nb);
                if (c != 0) return c;
                if (a.ae2 != b.ae2) return a.ae2 ? 1 : -1;
                return a.key.compareTo(b.key);
            }
        });

        if (selectedKey.isEmpty() || !liveMap.containsKey(selectedKey)) {
            selectedKey = rows.isEmpty() ? "" : rows.get(0).key;
        }
        proxy.setTarget(selectedKey.isEmpty() ? null : liveMap.get(selectedKey));
        return rows;
    }

    public void refreshAndSync(boolean force) {
        if (isRemote()) {
            return;
        }
        boolean online = part.isActive() && part.isPowered();
        List<IfaceRow> rows = rebuildLiveMap();

        int digest = computeDigest(online, selectedKey, rows);
        if (!force && digest == lastDigest) {
            return;
        }
        lastDigest = digest;

        if (player instanceof EntityPlayerMP && windowId != 0) {
            MsgSync pkt = new MsgSync();
            pkt.windowId = windowId;
            pkt.online = online;
            pkt.selectedKey = selectedKey;
            pkt.rows = rows;
            InterfaceTerminalNetSA.sendToPlayer(pkt, (EntityPlayerMP) player);
        }
    }

    private void addSaRow(List<IfaceRow> rows, TilePatternInterfaceSA t, boolean flat) {
        int dim = t.getWorldObj().provider.dimensionId;
        ForgeDirection ls = t.lockedSide();
        int sideOrd = ls == null ? -1 : ls.ordinal();
        String key = "sa:" + dim + ":" + t.xCoord + ":" + t.yCoord + ":" + t.zCoord + ":" + sideOrd;
        if (liveMap.containsKey(key)) {
            return;
        }
        liveMap.put(key, new LiveTarget(t, t, t, false, TilePatternInterfaceSA.PATTERN_SLOTS));

        ItemStack icon = t.connectedMachineIcon();
        int mc = t.connectedMachineCount();
        int used = t.usedPatternSlots();

        int pItems = 0, pMb = 0;
        for (ItemStack s : t.pendingItems()) pItems += s.stackSize;
        for (FluidStack f : t.pendingFluids()) pMb += f.amount;

        String sFl = t.shortFluid == null ? "" : t.shortFluid;
        int sAmt = t.shortAmount;
        boolean noM = t.noMachine || mc == 0;

        int stKind;
        if (noM) {
            stKind = InterfaceTerminalNetSA.STATUS_ERROR;
        } else if (!sFl.isEmpty() && sAmt > 0 || t.repeatWaiting || t.toolState > 0) {
            stKind = InterfaceTerminalNetSA.STATUS_WARNING;
        } else if (pItems > 0 || pMb > 0) {
            stKind = InterfaceTerminalNetSA.STATUS_WORKING;
        } else {
            stKind = InterfaceTerminalNetSA.STATUS_IDLE;
        }

        if (icon == null) {
            icon = new ItemStack(flat ? ModSAAE.patternInterfacePart : Item.getItemFromBlock(ModSAAE.patternInterface));
        }

        rows.add(new IfaceRow(key, icon, false, flat, TilePatternInterfaceSA.PATTERN_SLOTS, "",
                mc, dim, t.xCoord, t.yCoord, t.zCoord, used, stKind,
                pItems, pMb, sFl, sAmt, noM, t.byproducts, t.patternSearchBlob()));
    }

    private void addAe2Row(List<IfaceRow> rows, IInterfaceHost host, TileEntity te, ForgeDirection lockedSide, boolean flat) {
        DualityInterface duality = host.getInterfaceDuality();
        if (duality == null) {
            return;
        }
        try {
            if (duality.getConfigManager().getSetting(Settings.INTERFACE_TERMINAL) == YesNo.NO) {
                return;
            }
        } catch (Throwable ignored) {
        }
        IInventory patInv = duality.getPatterns();
        if (patInv == null) {
            return;
        }
        int cap = Math.min(TilePatternInterfaceSA.PATTERN_SLOTS, Math.max(1, patInv.getSizeInventory()));
        World w = te.getWorldObj();
        int dim = w.provider.dimensionId;
        int sideOrd = lockedSide == null ? -1 : lockedSide.ordinal();
        String key = "ae2:" + dim + ":" + te.xCoord + ":" + te.yCoord + ":" + te.zCoord + ":" + sideOrd;
        if (liveMap.containsKey(key)) {
            return;
        }
        liveMap.put(key, new LiveTarget(null, patInv, te, true, cap));

        // Find connected machine icon & count (supports AE2 Stuff Inscriber/Grower, AE2 Inscriber/Assembler, and all other mod machines)
        ItemStack icon = null;
        int mc = 0;
        java.util.Collection<ForgeDirection> dirs = lockedSide != null
                ? java.util.Collections.singletonList(lockedSide)
                : host.getTargets();
        if (dirs == null || dirs.isEmpty()) {
            dirs = java.util.Arrays.asList(ForgeDirection.VALID_DIRECTIONS);
        }
        for (ForgeDirection d : dirs) {
            int nx = te.xCoord + d.offsetX, ny = te.yCoord + d.offsetY, nz = te.zCoord + d.offsetZ;
            TileEntity nte = w.getTileEntity(nx, ny, nz);
            if (TilePatternInterfaceSA.isMeNetworkInfra(nte)) {
                continue;
            }
            boolean isMachine = nte instanceof ICraftingMachine
                    || nte instanceof IFluidHandler
                    || (nte instanceof IInventory && ((IInventory) nte).getSizeInventory() > 0);
            if (!isMachine) {
                continue;
            }
            if (lockedSide == null && !(nte instanceof ICraftingMachine) && nte instanceof net.minecraft.inventory.ISidedInventory) {
                int[] acc = ((net.minecraft.inventory.ISidedInventory) nte).getAccessibleSlotsFromSide(d.getOpposite().ordinal());
                if ((acc == null || acc.length == 0) && !(nte instanceof IFluidHandler)) {
                    continue;
                }
            }
            mc++;
            if (icon == null) {
                icon = iconOfTile(w, nx, ny, nz, nte);
            }
        }

        String customName = "";
        if (host instanceof ICustomNameObject && ((ICustomNameObject) host).hasCustomName()) {
            customName = ((ICustomNameObject) host).getCustomName();
        }

        boolean noM = mc == 0 && customName.isEmpty();
        if (icon == null) {
            icon = flat
                    ? AEApi.instance().definitions().parts().iface().maybeStack(1).orNull()
                    : AEApi.instance().definitions().blocks().iface().maybeStack(1).orNull();
        }

        int used = 0;
        StringBuilder blob = new StringBuilder();
        for (int i = 0; i < cap; i++) {
            ItemStack st = patInv.getStackInSlot(i);
            if (st == null) {
                continue;
            }
            used++;
            appendAe2PatternSearch(blob, st, w);
        }

        int stKind = noM ? InterfaceTerminalNetSA.STATUS_ERROR : InterfaceTerminalNetSA.STATUS_IDLE;
        rows.add(new IfaceRow(key, icon, true, flat, cap, customName, mc, dim, te.xCoord, te.yCoord, te.zCoord,
                used, stKind, 0, 0, "", 0, noM, false, blob.toString()));
    }

    private static ItemStack iconOfTile(World w, int x, int y, int z, TileEntity te) {
        if (te instanceof com.sc.tileentity.TileEntityMachineSC) {
            com.sc.machine.MachineType mt = ((com.sc.tileentity.TileEntityMachineSC) te).getMachineType();
            if (mt != null) {
                Block mb = com.sc.block.BlockMachineSC.blockFor(mt);
                if (mb != null) {
                    return new ItemStack(mb, 1, com.sc.block.BlockMachineSC.metaFor(mt));
                }
            }
        }
        Block b = w.getBlock(x, y, z);
        if (b != null && Item.getItemFromBlock(b) != null) {
            int dmg;
            try {
                dmg = b.getDamageValue(w, x, y, z);
            } catch (Throwable ignored) {
                dmg = b.damageDropped(w.getBlockMetadata(x, y, z));
            }
            return new ItemStack(b, 1, dmg);
        }
        return null;
    }

    private static void appendAe2PatternSearch(StringBuilder sb, ItemStack pat, World w) {
        if (pat == null || !(pat.getItem() instanceof ICraftingPatternItem)) {
            return;
        }
        try {
            ICraftingPatternDetails det = ((ICraftingPatternItem) pat.getItem()).getPatternForItem(pat, w);
            if (det == null) {
                return;
            }
            for (IAEItemStack s : det.getCondensedOutputs()) {
                if (s != null && s.getItemStack() != null) {
                    sb.append(s.getItemStack().getDisplayName()).append(' ');
                }
            }
            for (IAEItemStack s : det.getCondensedInputs()) {
                if (s != null && s.getItemStack() != null) {
                    sb.append(s.getItemStack().getDisplayName()).append(' ');
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static int computeDigest(boolean online, String sel, List<IfaceRow> rows) {
        int h = online ? 1 : 0;
        h = h * 31 + (sel == null ? 0 : sel.hashCode());
        for (IfaceRow r : rows) {
            h = h * 31 + r.key.hashCode();
            h = h * 31 + (r.ae2 ? 1 : 0);
            h = h * 31 + r.usedSlots;
            h = h * 31 + r.statusKind;
            h = h * 31 + r.pendingItems;
            h = h * 31 + r.pendingMb;
            h = h * 31 + r.shortAmount;
            h = h * 31 + (r.byproducts ? 1 : 0);
            h = h * 31 + r.customName.hashCode();
            h = h * 31 + r.searchBlob.hashCode();
        }
        return h;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack s = slot.getStack();
        ItemStack copy = s.copy();
        int n = TilePatternInterfaceSA.PATTERN_SLOTS;
        if (index < n) {
            if (!mergeItemStack(s, n, inventorySlots.size(), true)) {
                return null;
            }
        } else {
            int cap;
            boolean allowed;
            if (isRemote()) {
                IfaceRow sel = clientSelectedRow();
                if (!clientOnline || sel == null) {
                    return null;
                }
                cap = sel.slotCap;
                allowed = sel.ae2 ? isAe2Pattern(s) : (s.getItem() instanceof ItemFluidPatternSA);
            } else {
                if (!proxy.hasTarget()) {
                    return null;
                }
                cap = proxy.slotCap();
                allowed = proxy.isItemValidForSlot(0, s);
            }
            if (!allowed) {
                return null;
            }
            boolean put = false;
            for (int i = 0; i < cap && !put; i++) {
                Slot ps = (Slot) inventorySlots.get(i);
                if (!ps.getHasStack() && ps.isItemValid(s)) {
                    ps.putStack(s.splitStack(1));
                    put = true;
                }
            }
            if (!put) {
                return null;
            }
        }
        if (s.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    private static final class LiveTarget {
        final TilePatternInterfaceSA sa;
        final IInventory inv;
        final TileEntity hostTile;
        final boolean ae2;
        final int slotCap;

        LiveTarget(TilePatternInterfaceSA sa, IInventory inv, TileEntity hostTile, boolean ae2, int slotCap) {
            this.sa = sa;
            this.inv = inv;
            this.hostTile = hostTile;
            this.ae2 = ae2;
            this.slotCap = slotCap;
        }

        boolean valid() {
            return inv != null && hostTile != null && !hostTile.isInvalid();
        }
    }

    /** 36-slot proxy inventory forwarding live slot operations to the selected SA or AE2 interface (and caching on client). */
    private static final class ProxyIfaceInv implements IInventory {
        private final boolean remote;
        private final ItemStack[] clientSlots;
        private LiveTarget target;

        ProxyIfaceInv(boolean remote) {
            this.remote = remote;
            this.clientSlots = remote ? new ItemStack[TilePatternInterfaceSA.PATTERN_SLOTS] : null;
        }

        void setTarget(LiveTarget t) {
            this.target = t;
        }

        LiveTarget getTarget() {
            return target;
        }

        boolean hasTarget() {
            return !remote && target != null && target.valid();
        }

        int slotCap() {
            return hasTarget() ? target.slotCap : 0;
        }

        @Override
        public int getSizeInventory() {
            return TilePatternInterfaceSA.PATTERN_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int i) {
            if (i < 0 || i >= TilePatternInterfaceSA.PATTERN_SLOTS) {
                return null;
            }
            if (remote) {
                return clientSlots[i];
            }
            return (hasTarget() && i < target.slotCap) ? target.inv.getStackInSlot(i) : null;
        }

        @Override
        public ItemStack decrStackSize(int i, int amt) {
            if (i < 0 || i >= TilePatternInterfaceSA.PATTERN_SLOTS) {
                return null;
            }
            if (remote) {
                ItemStack cur = clientSlots[i];
                if (cur == null) {
                    return null;
                }
                if (cur.stackSize <= amt) {
                    clientSlots[i] = null;
                    return cur;
                }
                ItemStack split = cur.splitStack(amt);
                if (cur.stackSize <= 0) {
                    clientSlots[i] = null;
                }
                return split;
            }
            return (hasTarget() && i < target.slotCap) ? target.inv.decrStackSize(i, amt) : null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int i) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int i, ItemStack s) {
            if (i < 0 || i >= TilePatternInterfaceSA.PATTERN_SLOTS) {
                return;
            }
            if (remote) {
                clientSlots[i] = s;
                return;
            }
            if (hasTarget() && i < target.slotCap) {
                target.inv.setInventorySlotContents(i, s);
            }
        }

        @Override
        public String getInventoryName() {
            return "container.saae.interfaceTerminal";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {
            if (hasTarget()) {
                target.inv.markDirty();
            }
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer p) {
            return true;
        }

        @Override
        public void openInventory() {
        }

        @Override
        public void closeInventory() {
        }

        @Override
        public boolean isItemValidForSlot(int i, ItemStack s) {
            if (s == null || i < 0 || i >= TilePatternInterfaceSA.PATTERN_SLOTS) {
                return false;
            }
            if (remote) {
                return s.getItem() instanceof ICraftingPatternItem;
            }
            if (!hasTarget() || i >= target.slotCap) {
                return false;
            }
            if (target.ae2) {
                return isAe2Pattern(s) && target.inv.isItemValidForSlot(i, s);
            }
            return s.getItem() instanceof ItemFluidPatternSA && target.inv.isItemValidForSlot(i, s);
        }
    }
}
