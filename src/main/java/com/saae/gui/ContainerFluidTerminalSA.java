package com.saae.gui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

import com.saae.gui.FluidTerminalNetSA.CpuRow;
import com.saae.gui.FluidTerminalNetSA.FluidRow;
import com.saae.gui.FluidTerminalNetSA.MsgAction;
import com.saae.gui.FluidTerminalNetSA.MsgCpus;
import com.saae.gui.FluidTerminalNetSA.MsgPlan;
import com.saae.gui.FluidTerminalNetSA.MsgSync;
import com.saae.gui.FluidTerminalNetSA.PlanRow;
import com.saae.item.ItemFluidDropSA;
import com.saae.part.FluidContainerHelperSA;
import com.saae.part.FluidContainerHelperSA.TransferResult;
import com.saae.part.PartFluidTerminalSA;
import com.saae.util.LangSAAE;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CraftingItemList;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Container for the ME Fluid Terminal: manages the container I/O slots, syncs ME fluids/gases + craftables,
 * handles grid clicks with buckets & SiliconAge portable tanks, and drives AE2 fluid autocrafting plans.
 */
public class ContainerFluidTerminalSA extends Container {

    public static final int SLOT_IN_X = 306, SLOT_IN_Y = 55;
    public static final int SLOT_OUT_X = 306, SLOT_OUT_Y = 110;
    public static final int INV_X = 8, INV_Y = 164, HOTBAR_Y = 222;

    private final PartFluidTerminalSA part;
    private final EntityPlayer player;
    private final InventoryBasic ioInv = new InventoryBasic("fluidTerminalIO", false, 2);

    // Server-side tracking
    private String selectedFluid = "";
    private String statusMsg = "";
    private int syncTicks;
    private long lastDigest = Long.MIN_VALUE;
    private boolean forceSync = true;

    // Pending autocraft job state (server)
    private Future<ICraftingJob> pendingFuture;
    private ICraftingJob pendingJob;
    private String pendingFluidName = "";
    private long pendingAmountMb;
    private List<ICraftingCPU> pendingCpuList = new ArrayList<ICraftingCPU>();

    // Client-side synced view
    public boolean clientActive;
    public int clientSortBy;
    public boolean clientSortAsc;
    public int clientViewMode;
    public int clientTypeMode;
    public boolean clientShowBuckets;
    public boolean clientFillMode = true;
    public boolean clientCompactGrid;
    public int clientFreeCpus;
    public int clientTotalCpus;
    public String clientSelected = "";
    public String clientStatusMsg = "";
    public List<FluidRow> clientRows = new ArrayList<FluidRow>();
    public MsgPlan clientPlan;
    public boolean clientPlanning;
    public List<CpuRow> clientCpus = new ArrayList<CpuRow>();
    public int clientPlanVersion;
    public int clientCpuVersion;

    public ContainerFluidTerminalSA(InventoryPlayer inv, PartFluidTerminalSA part) {
        this.part = part;
        this.player = inv.player;
        this.clientSortBy = part.sortBy;
        this.clientSortAsc = part.sortAsc;
        this.clientViewMode = part.viewMode;
        this.clientTypeMode = part.typeMode;
        this.clientShowBuckets = part.showBuckets;
        this.clientFillMode = part.fillMode;
        this.clientCompactGrid = part.compactGrid;

        // Slot 0: container input
        addSlotToContainer(new Slot(ioInv, 0, SLOT_IN_X, SLOT_IN_Y) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return FluidContainerHelperSA.isContainer(stack);
            }
        });
        // Slot 1: container output
        addSlotToContainer(new Slot(ioInv, 1, SLOT_OUT_X, SLOT_OUT_Y) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });

        // Player inventory (slots 2..28)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        // Hotbar (slots 29..37)
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inv, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    public PartFluidTerminalSA getPart() {
        return part;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        TileEntity te = part.getTile();
        if (te == null || te.isInvalid() || part.getHost() == null || part.getHost().getPart(part.getSide()) != part) {
            return false;
        }
        return p.getDistanceSq(te.xCoord + 0.5, te.yCoord + 0.5, te.zCoord + 0.5) <= 64.0;
    }

    @Override
    public void onContainerClosed(EntityPlayer p) {
        super.onContainerClosed(p);
        if (pendingFuture != null) {
            pendingFuture.cancel(true);
            pendingFuture = null;
        }
        pendingJob = null;
        if (p != null && !p.worldObj.isRemote) {
            for (int i = 0; i < ioInv.getSizeInventory(); i++) {
                ItemStack s = ioInv.getStackInSlotOnClosing(i);
                if (s != null) {
                    if (!p.inventory.addItemStackToInventory(s)) {
                        p.dropPlayerItemWithRandomChoice(s, false);
                    }
                }
            }
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index < 2) {
            if (!mergeItemStack(stack, 2, 38, true)) {
                return null;
            }
        } else {
            if (!FluidContainerHelperSA.isContainer(stack)) {
                return null;
            }
            if (!mergeItemStack(stack, 0, 1, false)) {
                return null;
            }
        }
        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    // ---------- Server tick ----------

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) player;

        // 1. Process container I/O slot if active
        processContainerSlot(mp);

        // 2. Check pending autocraft job calculation
        if (pendingFuture != null && pendingFuture.isDone()) {
            finishPlan(mp);
        }

        // 3. Periodically sync fluid list & settings
        syncTicks++;
        if (forceSync || syncTicks >= 4) {
            syncTicks = 0;
            sendSyncIfNeeded(mp, forceSync);
            forceSync = false;
        }
    }

    private boolean hasPerm(EntityPlayer p, SecurityPermissions perm) {
        IGrid grid = part.getGrid();
        if (grid == null) {
            return false;
        }
        ISecurityGrid sec = grid.getCache(ISecurityGrid.class);
        return sec == null || !sec.isAvailable() || sec.hasPermission(p, perm);
    }

    private void processContainerSlot(EntityPlayerMP mp) {
        ItemStack in = ioInv.getStackInSlot(0);
        if (in == null || !part.isActive()) {
            return;
        }
        IGrid grid = part.getGrid();
        if (grid == null) {
            return;
        }
        IStorageGrid sg = grid.getCache(IStorageGrid.class);
        if (sg == null) {
            return;
        }
        IMEMonitor<IAEFluidStack> fluidInv = sg.getFluidInventory();
        if (fluidInv == null) {
            return;
        }
        BaseActionSource src = new PlayerSource(mp, part);
        TransferResult res = null;

        if (part.fillMode) {
            if (!hasPerm(mp, SecurityPermissions.EXTRACT)) {
                return;
            }
            Fluid target = (selectedFluid == null || selectedFluid.isEmpty()) ? null : FluidRegistry.getFluid(selectedFluid);
            if (target == null) {
                return;
            }
            // Pre-check that output slot can receive a single filled item (or is empty)
            ItemStack out = ioInv.getStackInSlot(1);
            if (out != null && out.stackSize >= out.getMaxStackSize()) {
                return;
            }
            res = FluidContainerHelperSA.fillFromNetwork(in, target, 0, fluidInv, src);
        } else {
            if (!hasPerm(mp, SecurityPermissions.INJECT)) {
                return;
            }
            ItemStack out = ioInv.getStackInSlot(1);
            if (out != null && out.stackSize >= out.getMaxStackSize()) {
                return;
            }
            res = FluidContainerHelperSA.drainToNetwork(in, 0, fluidInv, src);
        }

        if (res != null && res.result != null) {
            ItemStack out = ioInv.getStackInSlot(1);
            if (out == null) {
                ioInv.setInventorySlotContents(1, res.result);
                ioInv.setInventorySlotContents(0, res.remainder);
                forceSync = true;
            } else if (canStack(out, res.result)) {
                out.stackSize += res.result.stackSize;
                ioInv.setInventorySlotContents(1, out);
                ioInv.setInventorySlotContents(0, res.remainder);
                forceSync = true;
            } else {
                // Output slot holds a different item — roll back fluid transfer
                if (part.fillMode) {
                    Fluid target = FluidRegistry.getFluid(selectedFluid);
                    if (target != null && res.moved > 0) {
                        fluidInv.injectItems(
                                AEApi.instance().storage().createFluidStack(new FluidStack(target, res.moved)),
                                Actionable.MODULATE, src);
                    }
                } else {
                    FluidStack cf = FluidContainerHelperSA.containedFluid(in);
                    if (cf != null && cf.getFluid() != null && res.moved > 0) {
                        fluidInv.extractItems(
                                AEApi.instance().storage().createFluidStack(new FluidStack(cf.getFluid(), res.moved)),
                                Actionable.MODULATE, src);
                    }
                }
            }
        }
    }

    private static boolean canStack(ItemStack existing, ItemStack addition) {
        if (existing == null || addition == null) {
            return false;
        }
        if (existing.getItem() != addition.getItem() || existing.getItemDamage() != addition.getItemDamage()) {
            return false;
        }
        if (!ItemStack.areItemStackTagsEqual(existing, addition)) {
            return false;
        }
        int limit = Math.min(existing.getMaxStackSize(), addition.getMaxStackSize());
        return existing.stackSize + addition.stackSize <= limit;
    }

    // ---------- Sync builder ----------

    private void sendSyncIfNeeded(EntityPlayerMP mp, boolean force) {
        boolean active = part.isActive();
        List<FluidRow> rows = active ? collectFluids() : Collections.<FluidRow>emptyList();
        int freeCpus = 0, totalCpus = 0;
        if (active && part.getGrid() != null) {
            ICraftingGrid cg = (ICraftingGrid) part.getGrid().getCache(ICraftingGrid.class);
            if (cg != null) {
                for (ICraftingCPU cpu : cg.getCpus()) {
                    if (cpu != null) {
                        totalCpus++;
                        if (!cpu.isBusy()) {
                            freeCpus++;
                        }
                    }
                }
            }
        }

        long digest = active ? 17L : 31L;
        digest = digest * 31L + part.sortBy;
        digest = digest * 31L + (part.sortAsc ? 1 : 0);
        digest = digest * 31L + part.viewMode;
        digest = digest * 31L + part.typeMode;
        digest = digest * 31L + (part.showBuckets ? 1 : 0);
        digest = digest * 31L + (part.fillMode ? 1 : 0);
        digest = digest * 31L + (part.compactGrid ? 1 : 0);
        digest = digest * 31L + freeCpus * 1009 + totalCpus;
        digest = digest * 31L + (selectedFluid == null ? 0 : selectedFluid.hashCode());
        digest = digest * 31L + (statusMsg == null ? 0 : statusMsg.hashCode());
        digest = digest * 31L + rows.size();
        for (FluidRow r : rows) {
            digest = digest * 31L + r.fluidName.hashCode();
            digest = digest * 31L + r.amount;
            digest = digest * 31L + (r.craftable ? 1231 : 1237);
            digest = digest * 31L + r.crafting;
        }

        if (!force && digest == lastDigest) {
            return;
        }
        lastDigest = digest;

        MsgSync msg = new MsgSync();
        msg.window = windowId;
        msg.active = active;
        msg.sortBy = part.sortBy;
        msg.sortAsc = part.sortAsc;
        msg.viewMode = part.viewMode;
        msg.typeMode = part.typeMode;
        msg.showBuckets = part.showBuckets;
        msg.fillMode = part.fillMode;
        msg.compactGrid = part.compactGrid;
        msg.freeCpus = freeCpus;
        msg.totalCpus = totalCpus;
        msg.selected = selectedFluid;
        msg.statusMsg = statusMsg;
        msg.rows = rows;
        FluidTerminalNetSA.sendToPlayer(msg, mp);
    }

    private List<FluidRow> collectFluids() {
        IGrid grid = part.getGrid();
        if (grid == null) {
            return Collections.emptyList();
        }
        IStorageGrid sg = grid.getCache(IStorageGrid.class);
        ICraftingGrid cg = grid.getCache(ICraftingGrid.class);
        if (sg == null) {
            return Collections.emptyList();
        }

        Map<String, Long> amounts = new HashMap<String, Long>();
        Map<String, Boolean> craftables = new HashMap<String, Boolean>();
        Map<String, Long> craftingNow = new HashMap<String, Long>();

        // 1. Stored fluids in AE2 fluid inventory
        IMEMonitor<IAEFluidStack> fluidInv = sg.getFluidInventory();
        if (fluidInv != null) {
            for (IAEFluidStack fs : fluidInv.getStorageList()) {
                if (fs == null || fs.getFluid() == null || fs.getStackSize() <= 0) {
                    continue;
                }
                String name = fs.getFluid().getName();
                Long prev = amounts.get(name);
                amounts.put(name, (prev == null ? 0L : prev.longValue()) + fs.getStackSize());
            }
        }

        // 2. Craftable fluids represented via ItemFluidDropSA in AE2 item storage
        IMEMonitor<IAEItemStack> itemInv = sg.getItemInventory();
        if (itemInv != null) {
            for (IAEItemStack is : itemInv.getStorageList()) {
                if (is == null || !is.isCraftable()) {
                    continue;
                }
                Fluid f = ItemFluidDropSA.fluidOf(is.getItemStack());
                if (f != null) {
                    craftables.put(f.getName(), Boolean.TRUE);
                    if (!amounts.containsKey(f.getName())) {
                        amounts.put(f.getName(), 0L);
                    }
                }
            }
        }

        // 3. Active crafting fluid amounts from AE2 CPUs
        if (cg != null) {
            collectActiveFluidCrafts(cg, craftingNow);
            for (String fn : craftingNow.keySet()) {
                if (!amounts.containsKey(fn)) {
                    amounts.put(fn, 0L);
                }
            }
        }

        List<FluidRow> out = new ArrayList<FluidRow>(amounts.size());
        for (Map.Entry<String, Long> e : amounts.entrySet()) {
            String fn = e.getKey();
            long amt = e.getValue().longValue();
            boolean cr = Boolean.TRUE.equals(craftables.get(fn));
            Long ing = craftingNow.get(fn);
            out.add(new FluidRow(fn, amt, cr, ing == null ? 0L : ing.longValue()));
        }
        return out;
    }

    private static void collectActiveFluidCrafts(ICraftingGrid cg, Map<String, Long> out) {
        for (ICraftingCPU cpu : cg.getCpus()) {
            if (cpu == null || !cpu.isBusy()) {
                continue;
            }
            IItemList<IAEItemStack> activeList = queryCpuActiveItems(cpu);
            if (activeList == null) {
                continue;
            }
            for (IAEItemStack is : activeList) {
                if (is == null || is.getStackSize() <= 0) {
                    continue;
                }
                Fluid f = ItemFluidDropSA.fluidOf(is.getItemStack());
                if (f != null) {
                    String fn = f.getName();
                    Long prev = out.get(fn);
                    out.put(fn, (prev == null ? 0L : prev.longValue()) + is.getStackSize());
                }
            }
        }
    }

    private static IItemList<IAEItemStack> queryCpuActiveItems(ICraftingCPU cpu) {
        try {
            Method m = cpu.getClass().getMethod("getListOfItem", IItemList.class, CraftingItemList.class);
            IItemList<IAEItemStack> list = AEApi.instance().storage().createItemList();
            m.invoke(cpu, list, CraftingItemList.ACTIVE);
            return list;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String describeCpuTask(ICraftingCPU cpu) {
        if (!cpu.isBusy()) {
            return "";
        }
        IItemList<IAEItemStack> active = queryCpuActiveItems(cpu);
        if (active != null) {
            for (IAEItemStack is : active) {
                if (is != null && is.getStackSize() > 0) {
                    Fluid f = ItemFluidDropSA.fluidOf(is.getItemStack());
                    if (f != null) {
                        return f.getLocalizedName(new FluidStack(f, 1)) + " (" + formatCompactMb(is.getStackSize()) + ")";
                    }
                    ItemStack st = is.getItemStack();
                    if (st != null) {
                        return st.getDisplayName() + " x" + is.getStackSize();
                    }
                }
            }
        }
        return LangSAAE.tr("saae.fterm.cpu.busy");
    }

    public static String formatCompactMb(long mb) {
        if (mb >= 1000000L) {
            return String.format("%.1fM mB", mb / 1000000.0);
        }
        if (mb >= 10000L) {
            return String.format("%.1fk mB", mb / 1000.0);
        }
        return mb + " mB";
    }

    // ---------- C2S action handler ----------

    public void handleAction(EntityPlayerMP mp, MsgAction msg) {
        switch (msg.action) {
            case FluidTerminalNetSA.ACT_SELECT:
                selectedFluid = msg.text == null ? "" : msg.text;
                statusMsg = "";
                forceSync = true;
                break;

            case FluidTerminalNetSA.ACT_SETTING:
                applySetting(msg.a, (int) msg.b);
                forceSync = true;
                break;

            case FluidTerminalNetSA.ACT_CLICK_GRID:
                handleGridClick(mp, msg.text, msg.a);
                forceSync = true;
                break;

            case FluidTerminalNetSA.ACT_PLAN:
                startPlan(mp, msg.text, msg.b);
                break;

            case FluidTerminalNetSA.ACT_SUBMIT:
                submitPendingPlan(mp, msg.a);
                forceSync = true;
                break;

            case FluidTerminalNetSA.ACT_CANCEL_PLAN:
                if (pendingFuture != null) {
                    pendingFuture.cancel(true);
                    pendingFuture = null;
                }
                pendingJob = null;
                break;

            case FluidTerminalNetSA.ACT_REQUEST_CPUS:
                sendCpuList(mp);
                break;

            default:
                break;
        }
    }

    private void applySetting(int id, int val) {
        switch (id) {
            case FluidTerminalNetSA.SET_SORT_BY:
                part.sortBy = val & 1;
                break;
            case FluidTerminalNetSA.SET_SORT_ASC:
                part.sortAsc = val != 0;
                break;
            case FluidTerminalNetSA.SET_VIEW_MODE:
                part.viewMode = Math.max(0, Math.min(2, val));
                break;
            case FluidTerminalNetSA.SET_TYPE_MODE:
                part.typeMode = Math.max(0, Math.min(2, val));
                break;
            case FluidTerminalNetSA.SET_SHOW_BUCKETS:
                part.showBuckets = val != 0;
                break;
            case FluidTerminalNetSA.SET_FILL_MODE:
                part.fillMode = val != 0;
                break;
            case FluidTerminalNetSA.SET_COMPACT_GRID:
                part.compactGrid = val != 0;
                break;
            default:
                return;
        }
        part.markDirty();
    }

    /**
     * Direct cursor click on the fluid grid with a bucket, IFluidContainerItem, or SiliconAge portable tank.
     * mouseButton: 0 = left click (full transfer), 1 = right click (up to 1 bucket = 1000 mB).
     */
    private void handleGridClick(EntityPlayerMP mp, String fluidName, int mouseButton) {
        if (!part.isActive()) {
            return;
        }
        IGrid grid = part.getGrid();
        if (grid == null) {
            return;
        }
        IStorageGrid sg = grid.getCache(IStorageGrid.class);
        if (sg == null || sg.getFluidInventory() == null) {
            return;
        }
        ItemStack held = mp.inventory.getItemStack();
        if (held == null || !FluidContainerHelperSA.isContainer(held)) {
            if (fluidName != null && !fluidName.isEmpty()) {
                selectedFluid = fluidName;
            }
            return;
        }

        IMEMonitor<IAEFluidStack> fluidInv = sg.getFluidInventory();
        BaseActionSource src = new PlayerSource(mp, part);
        Fluid clicked = (fluidName == null || fluidName.isEmpty()) ? null : FluidRegistry.getFluid(fluidName);
        FluidStack inside = FluidContainerHelperSA.containedFluid(held);
        int limit = mouseButton == 1 ? 1000 : 0;

        TransferResult res = null;
        if (inside == null || inside.amount <= 0) {
            // Empty container -> fill with clicked fluid
            if (clicked != null && hasPerm(mp, SecurityPermissions.EXTRACT)) {
                res = FluidContainerHelperSA.fillFromNetwork(held, clicked, limit, fluidInv, src);
            }
        } else if (mouseButton == 1 && clicked != null && inside.getFluid() == clicked) {
            // Right click with a partially filled container of the same fluid -> top up by 1 bucket
            if (hasPerm(mp, SecurityPermissions.EXTRACT)) {
                res = FluidContainerHelperSA.fillFromNetwork(held, clicked, 1000, fluidInv, src);
            }
        } else {
            // Filled container -> drain into ME network
            if (hasPerm(mp, SecurityPermissions.INJECT)) {
                res = FluidContainerHelperSA.drainToNetwork(held, limit, fluidInv, src);
            }
        }

        if (res != null && res.result != null) {
            if (res.remainder == null) {
                mp.inventory.setItemStack(res.result);
            } else {
                mp.inventory.setItemStack(res.remainder);
                if (!mp.inventory.addItemStackToInventory(res.result)) {
                    mp.dropPlayerItemWithRandomChoice(res.result, false);
                }
            }
            mp.updateHeldItem();
            detectAndSendChanges();
        }
    }

    // ---------- Autocrafting plan & submit ----------

    private void startPlan(EntityPlayerMP mp, String fluidName, long amountMb) {
        if (pendingFuture != null) {
            pendingFuture.cancel(true);
            pendingFuture = null;
        }
        pendingJob = null;
        pendingFluidName = fluidName == null ? "" : fluidName;
        pendingAmountMb = amountMb;

        if (!part.isActive()) {
            sendPlanError(mp, LangSAAE.tr("saae.gui.offline"));
            return;
        }
        if (!hasPerm(mp, SecurityPermissions.CRAFT)) {
            sendPlanError(mp, LangSAAE.tr("saae.fterm.err.perm"));
            return;
        }
        Fluid f = FluidRegistry.getFluid(pendingFluidName);
        if (f == null || amountMb <= 0 || amountMb > 100000000L) {
            sendPlanError(mp, LangSAAE.tr("saae.fterm.err.amount"));
            return;
        }
        IGrid grid = part.getGrid();
        ICraftingGrid cg = grid == null ? null : (ICraftingGrid) grid.getCache(ICraftingGrid.class);
        if (cg == null) {
            sendPlanError(mp, LangSAAE.tr("saae.gui.offline"));
            return;
        }
        IAEItemStack target = AEApi.instance().storage().createItemStack(ItemFluidDropSA.of(f, 1));
        if (target == null) {
            sendPlanError(mp, LangSAAE.tr("saae.fterm.err.nocraft"));
            return;
        }
        target.setStackSize(amountMb);
        BaseActionSource src = new PlayerSource(mp, part);
        pendingFuture = cg.beginCraftingJob(mp.worldObj, grid, src, target, null);
    }

    private void finishPlan(EntityPlayerMP mp) {
        Future<ICraftingJob> fut = pendingFuture;
        pendingFuture = null;
        ICraftingJob job;
        try {
            job = fut.get();
        } catch (Throwable t) {
            sendPlanError(mp, LangSAAE.tr("saae.fterm.err.nocraft"));
            return;
        }
        if (job == null) {
            sendPlanError(mp, LangSAAE.tr("saae.fterm.err.nocraft"));
            return;
        }
        pendingJob = job;

        IGrid grid = part.getGrid();
        IStorageGrid sg = grid == null ? null : (IStorageGrid) grid.getCache(IStorageGrid.class);
        ICraftingGrid cg = grid == null ? null : (ICraftingGrid) grid.getCache(ICraftingGrid.class);
        IMEMonitor<IAEItemStack> itemInv = sg == null ? null : sg.getItemInventory();
        BaseActionSource src = new PlayerSource(mp, part);

        IItemList<IAEItemStack> plan = AEApi.instance().storage().createItemList();
        job.populatePlan(plan);

        MsgPlan msg = new MsgPlan();
        msg.window = windowId;
        msg.fluidName = pendingFluidName;
        msg.amountMb = pendingAmountMb;
        msg.ok = true;
        msg.simulation = job.isSimulation();
        msg.bytes = job.getByteTotal();

        for (IAEItemStack out : plan) {
            if (out == null) {
                continue;
            }
            ItemStack st = out.getItemStack();
            long need = out.getStackSize();
            long toCraft = out.getCountRequestable();
            long present = need;
            long missing = 0;
            if (job.isSimulation() && itemInv != null && need > 0) {
                IAEItemStack sim = itemInv.extractItems(out.copy().setStackSize(need), Actionable.SIMULATE, src);
                present = sim == null ? 0 : sim.getStackSize();
                missing = Math.max(0L, need - present);
            }
            // Hide internal gateway order tokens unless somehow missing
            if (ItemFluidDropSA.isToken(st) && missing == 0) {
                continue;
            }
            Fluid dropFluid = ItemFluidDropSA.fluidOf(st);
            if (dropFluid != null) {
                String lbl = dropFluid.getLocalizedName(new FluidStack(dropFluid, 1));
                msg.items.add(new PlanRow(lbl, true, dropFluid.getName(), null, present, toCraft, missing));
            } else {
                ItemStack icon = st == null ? null : st.copy();
                if (icon != null) {
                    icon.stackSize = 1;
                }
                String lbl = st == null ? "?" : st.getDisplayName();
                msg.items.add(new PlanRow(lbl, false, "", icon, present, toCraft, missing));
            }
        }

        // Put missing items first so the player immediately sees what is short
        Collections.sort(msg.items, new Comparator<PlanRow>() {
            @Override
            public int compare(PlanRow a, PlanRow b) {
                if (a.missing > 0 != b.missing > 0) {
                    return a.missing > 0 ? -1 : 1;
                }
                if (a.toCraft > 0 != b.toCraft > 0) {
                    return a.toCraft > 0 ? -1 : 1;
                }
                return a.label.compareToIgnoreCase(b.label);
            }
        });

        pendingCpuList = collectCpus(cg, msg.cpus);
        FluidTerminalNetSA.sendToPlayer(msg, mp);
    }

    private void submitPendingPlan(EntityPlayerMP mp, int cpuIndex) {
        if (pendingJob == null || pendingJob.isSimulation()) {
            statusMsg = LangSAAE.tr("saae.fterm.err.missing");
            return;
        }
        if (!part.isActive() || !hasPerm(mp, SecurityPermissions.CRAFT)) {
            statusMsg = LangSAAE.tr("saae.fterm.err.perm");
            return;
        }
        IGrid grid = part.getGrid();
        ICraftingGrid cg = grid == null ? null : (ICraftingGrid) grid.getCache(ICraftingGrid.class);
        if (cg == null) {
            statusMsg = LangSAAE.tr("saae.gui.offline");
            return;
        }
        ICraftingCPU targetCpu = null;
        if (cpuIndex >= 0 && cpuIndex < pendingCpuList.size()) {
            targetCpu = pendingCpuList.get(cpuIndex);
        }
        BaseActionSource src = new PlayerSource(mp, part);
        ICraftingLink link = cg.submitJob(pendingJob, null, targetCpu, false, src);
        pendingJob = null;
        if (link != null) {
            Fluid f = FluidRegistry.getFluid(pendingFluidName);
            String name = f != null ? f.getLocalizedName(new FluidStack(f, 1)) : pendingFluidName;
            statusMsg = LangSAAE.tr("saae.fterm.ordered", name, formatCompactMb(pendingAmountMb));
        } else {
            statusMsg = LangSAAE.tr("saae.fterm.err.nocpu");
        }
    }

    private void sendPlanError(EntityPlayerMP mp, String err) {
        MsgPlan msg = new MsgPlan();
        msg.window = windowId;
        msg.fluidName = pendingFluidName;
        msg.amountMb = pendingAmountMb;
        msg.ok = false;
        msg.error = err;
        FluidTerminalNetSA.sendToPlayer(msg, mp);
    }

    private void sendCpuList(EntityPlayerMP mp) {
        IGrid grid = part.getGrid();
        ICraftingGrid cg = grid == null ? null : (ICraftingGrid) grid.getCache(ICraftingGrid.class);
        MsgCpus msg = new MsgCpus();
        msg.window = windowId;
        collectCpus(cg, msg.cpus);
        FluidTerminalNetSA.sendToPlayer(msg, mp);
    }

    private List<ICraftingCPU> collectCpus(ICraftingGrid cg, List<CpuRow> out) {
        List<ICraftingCPU> list = new ArrayList<ICraftingCPU>();
        if (cg == null) {
            return list;
        }
        List<ICraftingCPU> all = new ArrayList<ICraftingCPU>(cg.getCpus());
        Collections.sort(all, new Comparator<ICraftingCPU>() {
            @Override
            public int compare(ICraftingCPU a, ICraftingCPU b) {
                if (a.isBusy() != b.isBusy()) {
                    return a.isBusy() ? 1 : -1;
                }
                int cmp = Long.valueOf(a.getAvailableStorage()).compareTo(Long.valueOf(b.getAvailableStorage()));
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.valueOf(b.getCoProcessors()).compareTo(Integer.valueOf(a.getCoProcessors()));
            }
        });
        int idx = 1;
        for (ICraftingCPU cpu : all) {
            list.add(cpu);
            String name = cpu.getName();
            if (name == null || name.trim().isEmpty()) {
                name = "CPU #" + idx;
            }
            out.add(new CpuRow(name, cpu.getAvailableStorage(), cpu.getCoProcessors(), cpu.isBusy(), describeCpuTask(cpu)));
            idx++;
        }
        return list;
    }

    // ---------- Client sync receivers ----------

    public void applySync(MsgSync msg) {
        this.clientActive = msg.active;
        this.clientSortBy = msg.sortBy;
        this.clientSortAsc = msg.sortAsc;
        this.clientViewMode = msg.viewMode;
        this.clientTypeMode = msg.typeMode;
        this.clientShowBuckets = msg.showBuckets;
        this.clientFillMode = msg.fillMode;
        this.clientCompactGrid = msg.compactGrid;
        this.clientFreeCpus = msg.freeCpus;
        this.clientTotalCpus = msg.totalCpus;
        this.clientSelected = msg.selected == null ? "" : msg.selected;
        this.clientStatusMsg = msg.statusMsg == null ? "" : msg.statusMsg;
        this.clientRows = msg.rows;
    }

    public void applyPlan(MsgPlan msg) {
        this.clientPlan = msg;
        this.clientPlanning = false;
        this.clientPlanVersion++;
    }

    public void applyCpus(MsgCpus msg) {
        this.clientCpus = msg.cpus;
        this.clientCpuVersion++;
    }
}
