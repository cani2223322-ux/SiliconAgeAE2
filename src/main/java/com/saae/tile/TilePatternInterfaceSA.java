package com.saae.tile;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.item.ItemFluidDropSA;
import com.saae.pattern.FluidPatternData;
import com.saae.pattern.FluidPatternDetails;
import com.saae.pattern.ItemFluidPatternSA;

import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.ICellContainer;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

/**
 * The Improved ME Pattern Interface: an AE2 crafting provider for Fluid Patterns. When AE2 pushes a job it
 * takes the pattern's fluids (exact mB) out of the ME fluid storage - or refuses the job while any is short,
 * and AE2 tries again later - and puts the items AE2 handed over and the fluids in its send buffer. The buffer
 * goes out into the blocks around it that are not part of the ME network: items into inventories, fluids into
 * fluid handlers (a factory's item hatch and fluid hatch may be two different neighbours). The next job is
 * taken once the buffer is empty.
 */
public class TilePatternInterfaceSA extends TileEntity implements IInventory, IGridBlock, IActionHost, ICraftingProvider, ICellContainer {

    public static final int PATTERN_SLOTS = 36;
    /** Ticks between pushes into the neighbours. */
    static final int PUSH_EVERY = 5;
    static final double IDLE_POWER = 2.0;

    private final ItemStack[] patterns = new ItemStack[PATTERN_SLOTS];
    /** What is still to go out to the machine. */
    private final List<ItemStack> sendItems = new ArrayList<ItemStack>();
    private final List<FluidStack> sendFluids = new ArrayList<FluidStack>();
    /** The neighbour the buffered job goes to (a ForgeDirection ordinal), -1 none. */
    private int sendTo = -1;
    /** The last push found no machine next to it that takes the job (shown in the screen). */
    public boolean noMachine;
    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;
    /** The last job refused for a short fluid (shown in the screen): the fluid and the mB that were missing. */
    public String shortFluid;
    /** The mB the job in the buffer started with (the screen's fluid gauge). */
    public int jobMb;
    public int shortAmount;
    private boolean patternsChanged;
    private boolean tokensDirty;
    private boolean wasFluidOnly;
    private boolean wasOnline;

    // Optional embedded host when running inside PartPatternInterfaceSA (cable bus panel)
    private ForgeDirection lockedSide;
    private appeng.api.parts.IPartHost partHost;
    private appeng.api.parts.IPart partDelegate;
    private appeng.api.networking.crafting.ICraftingProvider partProvider;
    private IActionHost partActionHost;
    private IGridNode externalNode;
    private int partTickAccum;

    /** Binds this logic instance to a cable-mounted PartPatternInterfaceSA facing one side. */
    public void attachToPart(appeng.api.parts.IPart part, appeng.api.parts.IPartHost host,
            TileEntity hostTile, ForgeDirection side, IGridNode gridNode) {
        this.partDelegate = part;
        this.partHost = host;
        this.lockedSide = side;
        this.externalNode = gridNode;
        this.partProvider = part instanceof ICraftingProvider ? (ICraftingProvider) part : null;
        this.partActionHost = part instanceof IActionHost ? (IActionHost) part : null;
        if (hostTile != null) {
            this.worldObj = hostTile.getWorldObj();
            this.xCoord = hostTile.xCoord;
            this.yCoord = hostTile.yCoord;
            this.zCoord = hostTile.zCoord;
        }
    }

    /** Periodic server tick driven by PartPatternInterfaceSA via IGridTickable. */
    public void tickFromPart(IGridNode gridNode, int ticksSinceLastCall) {
        this.externalNode = gridNode;
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        boolean nowOnline = online();
        if (nowOnline != wasOnline) {
            wasOnline = nowOnline;
            if (nowOnline) {
                patternsChanged = true;
            }
        }
        if (patternsChanged && gridNode != null) {
            patternsChanged = false;
            IGrid g = gridNode.getGrid();
            if (g != null) {
                g.postEvent(new MENetworkCraftingPatternChange(partProvider != null ? partProvider : this, gridNode));
            }
        }
        refreshTokens(gridNode == null ? null : gridNode.getGrid(), false);
        if (!(sendItems.isEmpty() && sendFluids.isEmpty())) {
            pushOut();
        }
        if (online()) {
            pollRepeatJob(gridNode == null ? null : gridNode.getGrid());
            if (hasActiveTools()) {
                checkTools();
            }
        }
        partTickAccum += Math.max(1, ticksSinceLastCall);
        if (partTickAccum >= WATCH_EVERY) {
            partTickAccum = 0;
            if (!watches.isEmpty() || !repeats.isEmpty()) {
                checkDefects();
            }
            if (online()) {
                refreshTokens(gridNode == null ? null : gridNode.getGrid(), true);
                if (!hasActiveTools()) {
                    checkTools();
                }
                collect();
            }
        }
    }

    private IGridNode activeNode() {
        return partDelegate != null ? externalNode : node;
    }

    private MachineSource actionSource() {
        return new MachineSource(partActionHost != null ? partActionHost : this);
    }

    @Override
    public void markDirty() {
        if (partHost != null) {
            partHost.markForSave();
        } else {
            super.markDirty();
        }
    }

    public ForgeDirection lockedSide() {
        return lockedSide;
    }

    public int usedPatternSlots() {
        int n = 0;
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            if (patterns[i] != null) {
                n++;
            }
        }
        return n;
    }

    /** First non-ME machine/inventory/fluid-handler neighbour icon (null if none). */
    public ItemStack connectedMachineIcon() {
        if (worldObj == null) {
            return null;
        }
        ForgeDirection[] dirs = lockedSide != null
                ? new ForgeDirection[]{lockedSide} : ForgeDirection.VALID_DIRECTIONS;
        for (ForgeDirection d : dirs) {
            TileEntity te = neighbour(d);
            if (te == null || !(te instanceof IInventory || te instanceof IFluidHandler)) {
                continue;
            }
            if (te instanceof com.sc.tileentity.TileEntityMachineSC) {
                com.sc.machine.MachineType mt = ((com.sc.tileentity.TileEntityMachineSC) te).getMachineType();
                if (mt != null) {
                    net.minecraft.block.Block mb = com.sc.block.BlockMachineSC.blockFor(mt);
                    if (mb != null) {
                        return new ItemStack(mb, 1, com.sc.block.BlockMachineSC.metaFor(mt));
                    }
                }
            }
            int nx = xCoord + d.offsetX, ny = yCoord + d.offsetY, nz = zCoord + d.offsetZ;
            net.minecraft.block.Block b = worldObj.getBlock(nx, ny, nz);
            if (b != null && net.minecraft.item.Item.getItemFromBlock(b) != null) {
                int dmg;
                try {
                    dmg = b.getDamageValue(worldObj, nx, ny, nz);
                } catch (Throwable ignored) {
                    dmg = b.damageDropped(worldObj.getBlockMetadata(nx, ny, nz));
                }
                return new ItemStack(b, 1, dmg);
            }
        }
        return null;
    }

    /** Number of connected non-ME machine/inventory/fluid-handler neighbours. */
    public int connectedMachineCount() {
        if (worldObj == null) {
            return 0;
        }
        int count = 0;
        ForgeDirection[] dirs = lockedSide != null
                ? new ForgeDirection[]{lockedSide} : ForgeDirection.VALID_DIRECTIONS;
        for (ForgeDirection d : dirs) {
            TileEntity te = neighbour(d);
            if (te != null && (te instanceof IInventory || te instanceof IFluidHandler)) {
                count++;
            }
        }
        return count;
    }

    /** Lowercase newline-separated output names of stored patterns for fast terminal search. */
    public String patternSearchBlob() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            ItemStack p = patterns[i];
            if (p == null) {
                continue;
            }
            FluidPatternData data = FluidPatternData.read(p);
            if (data == null) {
                continue;
            }
            for (ItemStack out : data.outputs) {
                if (out != null) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(out.getDisplayName());
                }
            }
            for (FluidStack fl : data.fluids) {
                if (fl != null && fl.getFluid() != null) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(fl.getFluid().getLocalizedName(fl));
                }
            }
            if (sb.length() > 600) {
                break;
            }
        }
        return sb.toString();
    }

    // ---- the grid ----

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
        boolean nowOnline = online();
        if (nowOnline != wasOnline) {
            wasOnline = nowOnline;
            if (nowOnline) {
                patternsChanged = true;
                tokensDirty = true;
            }
        }
        if (patternsChanged) {
            patternsChanged = false;
            IGrid g = node.getGrid();
            if (g != null) {
                g.postEvent(new MENetworkCraftingPatternChange(this, node));
            }
        }
        refreshTokens(node.getGrid(), worldObj.getTotalWorldTime() % WATCH_EVERY == 0);
        if (worldObj.getTotalWorldTime() % PUSH_EVERY == 0 && !(sendItems.isEmpty() && sendFluids.isEmpty())) {
            pushOut();
        }
        if (online()) {
            pollRepeatJob(node.getGrid());
            if (hasActiveTools()) {
                checkTools();
            } else if (worldObj.getTotalWorldTime() % WATCH_EVERY == 10) {
                checkTools();
            }
        }
        if (worldObj.getTotalWorldTime() % WATCH_EVERY == 0 && (!watches.isEmpty() || !repeats.isEmpty())) {
            checkDefects();
        }
        if (worldObj.getTotalWorldTime() % COLLECT_EVERY == 3 && online()) {
            collect();
        }
    }

    public void setOwner(EntityPlayer p) {
        ownerId = AEApi.instance().registries().players().getID(p);
        if (node != null) {
            node.setPlayerID(ownerId);
        }
    }

    private void destroyNode() {
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        destroyNode();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        destroyNode();
    }

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {
        return activeNode();
    }

    @Override
    public IGridNode getActionableNode() {
        return activeNode();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {
        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {
        worldObj.func_147480_a(xCoord, yCoord, zCoord, true);    // destroyBlock, with drops
    }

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
    public void onGridNotification(GridNotification n) {
        if (online()) {
            patternsChanged = true;
        }
    }

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {
        if (online()) {
            patternsChanged = true;
        }
    }

    @Override
    public EnumSet<ForgeDirection> getConnectableSides() {
        return EnumSet.complementOf(EnumSet.of(ForgeDirection.UNKNOWN));
    }

    @Override
    public IGridHost getMachine() {
        return this;
    }

    @Override
    public void gridChanged() {
        patternsChanged = true;
    }

    @Override
    public ItemStack getMachineRepresentation() {
        return new ItemStack(ModSAAE.patternInterface);
    }

    /** The network is there and powered, with a channel. */
    public boolean online() {
        IGridNode n = activeNode();
        return n != null && n.isActive();
    }

    // ---- crafting ----

    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        if (!online()) {
            return;
        }
        appeng.api.networking.crafting.ICraftingMedium medium = partProvider != null ? partProvider : this;
        for (ItemStack p : patterns) {
            FluidPatternDetails d = details(p);
            if (d != null) {
                helper.addCraftingOption(medium, d);
            }
        }
    }

    static FluidPatternDetails details(ItemStack p) {
        if (p == null || !(p.getItem() instanceof ItemFluidPatternSA)) {
            return null;
        }
        FluidPatternData d = FluidPatternData.read(p);
        return d == null ? null : new FluidPatternDetails(p, d);
    }

    @Override
    public boolean isBusy() {
        return !sendItems.isEmpty() || !sendFluids.isEmpty();
    }

    @Override
    public boolean pushPattern(ICraftingPatternDetails pattern, InventoryCrafting table) {
        if (!(pattern instanceof FluidPatternDetails) || isBusy() || !online()) {
            return false;
        }
        FluidPatternData data = ((FluidPatternDetails) pattern).data;
        List<FluidStack> fluids = ((FluidPatternDetails) pattern).fluids();
        List<ItemStack> reqTools = data == null ? java.util.Collections.<ItemStack>emptyList()
                : com.saae.pattern.CoreRecipesSA.toolsFor(data);
        int runs = data == null ? 1 : Math.max(1, data.runs);
        int wantCompLiquid = compressorLiquidNeed(pattern);   // +1 liquid matter mode, -1 capsule mode, 0 either
        int target = target(fluids, table, reqTools, runs, data, wantCompLiquid);
        if (noMachine != (target < 0)) {
            noMachine = target < 0;
            markDirty();
        }
        if (target < 0) {
            return false;
        }
        IMEMonitor<IAEFluidStack> store = fluidStore();
        if (!fluids.isEmpty() && store == null) {
            return false;
        }
        MachineSource src = actionSource();
        for (FluidStack f : fluids) {                         // all there, or the job waits
            IAEFluidStack got = store.extractItems(AEApi.instance().storage().createFluidStack(f), Actionable.SIMULATE, src);
            long have = got == null ? 0 : got.getStackSize();
            if (have < f.amount) {
                shortFluid = FluidRegistry.getFluidName(f.getFluid());
                shortAmount = (int) (f.amount - have);
                markDirty();
                return false;
            }
        }
        for (FluidStack f : fluids) {
            IAEFluidStack got = store.extractItems(AEApi.instance().storage().createFluidStack(f), Actionable.MODULATE, src);
            if (got != null && got.getStackSize() > 0) {
                FluidStack fs = f.copy();
                fs.amount = (int) got.getStackSize();
                sendFluids.add(fs);
            }
        }
        for (int i = 0; i < table.getSizeInventory(); i++) {
            ItemStack s = table.getStackInSlot(i);
            if (s != null && s.stackSize > 0 && !ItemFluidDropSA.isToken(s)) {
                sendItems.add(s.copy());
            }
        }
        shortFluid = null;
        shortAmount = 0;
        jobMb = mbOf(sendFluids);
        sendTo = target;
        watch(target, ((FluidPatternDetails) pattern).data);
        keepTools(target, ((FluidPatternDetails) pattern).data);
        expect(target, ((FluidPatternDetails) pattern).data);
        markDirty();
        pushOut();                                            // right away, no need to wait for the tick
        return true;
    }

    // ---- defects: a run that came out as scrap is sent again ----

    /** Runs sent to one of our machines and not finished yet, oldest first; each knows what one of its runs takes. */
    private final List<Watch> watches = new ArrayList<Watch>();
    /** Runs to send again (one run each), oldest first. */
    private final List<Watch> repeats = new ArrayList<Watch>();
    /** The machine's run / defect counters as last read, per side; -1 - not watched. */
    private final int[] seenRuns = {-1, -1, -1, -1, -1, -1}, seenDefects = new int[6];
    /** Runs re-sent so far (shown in the screen) and whether the next one waits for its ingredients. */
    public int repeatsDone;
    public boolean repeatWaiting;
    static final int WATCH_EVERY = 20;

    static final class Watch {
        final int dir;
        final List<ItemStack> items;
        final List<FluidStack> fluids;
        int left;

        Watch(int dir, List<ItemStack> items, List<FluidStack> fluids, int left) {
            this.dir = dir;
            this.items = items;
            this.fluids = fluids;
            this.left = left;
        }
    }

    /** The core counts its machines' runs (0.2.7.1k on); an older core - no defect repeats, the rest works. */
    static final boolean CORE_COUNTS = coreCounts();

    private static boolean coreCounts() {
        try {
            com.sc.tileentity.TileEntityMachineSC.class.getMethod("getDefectsDone");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private com.sc.tileentity.TileEntityMachineSC machineAt(int dir) {
        if (!CORE_COUNTS) {
            return null;
        }
        TileEntity te = dir < 0 ? null : neighbour(ForgeDirection.getOrientation(dir));
        return te instanceof com.sc.tileentity.TileEntityMachineSC ? (com.sc.tileentity.TileEntityMachineSC) te : null;
    }

    /** A job went to the machine on side `dir`: its runs are watched (only the core's machines count them). */
    void watch(int dir, FluidPatternData d) {
        com.sc.tileentity.TileEntityMachineSC m = machineAt(dir);
        if (m == null || d == null || m.getMachineType() == com.sc.machine.MachineType.MATTER_COMPRESSOR) {
            return;
        }
        if (seenRuns[dir] < 0) {
            seenRuns[dir] = m.getRunsDone();
            seenDefects[dir] = m.getDefectsDone();
        }
        watches.add(new Watch(dir, d.runInputs(), d.runFluids(), d.runs));
    }

    /**
     * Reads the watched machines' counters: each new run finishes one of the oldest job's runs - or, if it was a
     * defect, puts that run on the repeat list. Then sends the next repeat once the buffer is free.
     */
    void checkDefects() {
        for (int dir = 0; dir < 6; dir++) {
            if (seenRuns[dir] < 0) {
                continue;
            }
            com.sc.tileentity.TileEntityMachineSC m = machineAt(dir);
            if (m == null) {                                  // the machine is gone: forget its runs
                forget(dir);
                continue;
            }
            int runs = m.getRunsDone() - seenRuns[dir], defects = m.getDefectsDone() - seenDefects[dir];
            seenRuns[dir] = m.getRunsDone();
            seenDefects[dir] = m.getDefectsDone();
            for (int i = 0; i < runs; i++) {
                Watch w = oldest(dir);
                if (w == null) {
                    break;                                    // runs that were not ours
                }
                if (i < defects) {
                    repeats.add(new Watch(dir, w.items, w.fluids, 1));
                    scrapOwed[dir]++;                         // its scrap is ours to take out too
                } else if (--w.left <= 0) {
                    watches.remove(w);
                }
            }
            if (runs != 0) {
                markDirty();
            }
            if (oldest(dir) == null && !hasRepeat(dir)) {
                seenRuns[dir] = -1;
                tools[dir] = null;                            // its jobs are done: its tools are the player's again
            }
        }
        if (!repeats.isEmpty() && !isBusy() && online()) {
            sendRepeat(repeats.get(0));
        }
    }

    private Watch oldest(int dir) {
        for (Watch w : watches) {
            if (w.dir == dir) {
                return w;
            }
        }
        return null;
    }

    private boolean hasRepeat(int dir) {
        for (Watch w : repeats) {
            if (w.dir == dir) {
                return true;
            }
        }
        return false;
    }

    private void forget(int dir) {
        seenRuns[dir] = -1;
        tools[dir] = null;
        expected.get(dir).clear();
        expectedFluids.get(dir).clear();
        scrapOwed[dir] = 0;
        for (int i = watches.size() - 1; i >= 0; i--) {
            if (watches.get(i).dir == dir) {
                watches.remove(i);
            }
        }
        for (int i = repeats.size() - 1; i >= 0; i--) {
            if (repeats.get(i).dir == dir) {
                repeats.remove(i);
            }
        }
        markDirty();
    }

    /** Takes one run's items and fluids out of the network and sends them - all of it, or it waits. */
    private void sendRepeat(Watch r) {
        IGridNode n = activeNode();
        IGrid g = n == null ? null : n.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        if (sg == null) {
            return;
        }
        pollRepeatJob(g);
        // Do not push repeat ingredients into a machine that is switched off or missing its tool.
        com.sc.tileentity.TileEntityMachineSC m = machineAt(r.dir);
        if (m != null) {
            if (!m.isPowerOn()) {
                return;
            }
            if (tools[r.dir] != null) {
                for (ItemStack t : tools[r.dir]) {
                    if (toolIn(m, t) == null) {
                        checkTools();
                        if (toolIn(m, t) == null) {
                            return;
                        }
                    }
                }
            }
        }
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        IMEMonitor<IAEFluidStack> fluids = sg.getFluidInventory();
        MachineSource src = actionSource();
        boolean all = true;
        for (ItemStack s : r.items) {
            IAEItemStack got = items.extractItems(AEApi.instance().storage().createItemStack(s), Actionable.SIMULATE, src);
            all &= got != null && got.getStackSize() >= s.stackSize;
        }
        for (FluidStack f : r.fluids) {
            IAEFluidStack got = fluids == null ? null : fluids.extractItems(AEApi.instance().storage().createFluidStack(f), Actionable.SIMULATE, src);
            all &= got != null && got.getStackSize() >= f.amount;
        }
        if (repeatWaiting != !all) {
            repeatWaiting = !all;
            markDirty();
        }
        if (!all) {
            requestMissingForRepeats(g, items, fluids, src);
            return;
        }
        for (ItemStack s : r.items) {
            IAEItemStack got = items.extractItems(AEApi.instance().storage().createItemStack(s), Actionable.MODULATE, src);
            if (got != null && got.getStackSize() > 0) {
                ItemStack c = s.copy();
                c.stackSize = (int) got.getStackSize();
                sendItems.add(c);
            }
        }
        for (FluidStack f : r.fluids) {
            IAEFluidStack got = fluids.extractItems(AEApi.instance().storage().createFluidStack(f), Actionable.MODULATE, src);
            if (got != null && got.getStackSize() > 0) {
                FluidStack c = f.copy();
                c.amount = (int) got.getStackSize();
                sendFluids.add(c);
            }
        }
        repeats.remove(r);
        watches.add(new Watch(r.dir, r.items, r.fluids, 1));   // the repeat is watched too: it may come out as scrap again
        repeatsDone = Math.min(repeatsDone + 1, 32767);
        jobMb = mbOf(sendFluids);
        sendTo = r.dir;
        markDirty();
        pushOut();
    }

    static final int REPEAT_CRAFT_OK_COOLDOWN = 40;
    static final int REPEAT_CRAFT_FAIL_COOLDOWN = 200;
    private java.util.concurrent.Future<appeng.api.networking.crafting.ICraftingJob> repeatJob;
    private String repeatJobKey;
    private final java.util.Map<String, Long> repeatCraftCooldown = new java.util.HashMap<String, Long>();
    private final java.util.Map<String, appeng.api.networking.crafting.ICraftingLink> repeatLinks =
            new java.util.HashMap<String, appeng.api.networking.crafting.ICraftingLink>();
    private final java.util.Map<String, appeng.api.networking.crafting.ICraftingLink> toolLinks =
            new java.util.HashMap<String, appeng.api.networking.crafting.ICraftingLink>();

    private boolean isOwnOutput(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            FluidPatternData d = patterns[i] == null ? null : FluidPatternData.read(patterns[i]);
            if (d == null) {
                continue;
            }
            for (ItemStack out : d.outputs) {
                if (out != null && out.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(out, stack)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void pollRepeatJob(IGrid g) {
        if (repeatJob == null || !repeatJob.isDone()) {
            return;
        }
        long now = worldObj == null ? 0L : worldObj.getTotalWorldTime();
        String key = repeatJobKey;
        try {
            appeng.api.networking.crafting.ICraftingJob job = repeatJob.get();
            if (job != null && !job.isSimulation() && g != null) {
                appeng.api.networking.crafting.ICraftingGrid cg = (appeng.api.networking.crafting.ICraftingGrid) g.getCache(
                        appeng.api.networking.crafting.ICraftingGrid.class);
                appeng.api.networking.crafting.ICraftingLink link = cg.submitJob(job, null, null, false, actionSource());
                if (key != null) {
                    com.saae.util.CraftCheckSA.trackLink(repeatLinks, key, link);
                    repeatCraftCooldown.put(key, Long.valueOf(now + REPEAT_CRAFT_OK_COOLDOWN));
                }
            } else if (key != null) {
                repeatCraftCooldown.put(key, Long.valueOf(now + REPEAT_CRAFT_FAIL_COOLDOWN));
            }
        } catch (Exception e) {
            if (key != null) {
                repeatCraftCooldown.put(key, Long.valueOf(now + REPEAT_CRAFT_FAIL_COOLDOWN));
            }
        }
        repeatJob = null;
        repeatJobKey = null;
    }

    /**
     * When defect repeats are waiting for missing ingredients, asks AE2 autocrafting to craft the total
     * shortfall (items or fluids via ItemFluidDropSA) if a recipe exists in the network.
     */
    private void requestMissingForRepeats(IGrid g, IMEMonitor<IAEItemStack> items, IMEMonitor<IAEFluidStack> fluids,
            MachineSource src) {
        if (g == null || worldObj == null || repeatJob != null || repeats.isEmpty()) {
            return;
        }
        appeng.api.networking.crafting.ICraftingGrid cg = (appeng.api.networking.crafting.ICraftingGrid) g.getCache(
                appeng.api.networking.crafting.ICraftingGrid.class);
        if (cg == null) {
            return;
        }
        long now = worldObj.getTotalWorldTime();

        // Aggregate total items & fluids needed across all pending defect repeats
        List<ItemStack> needItems = new ArrayList<ItemStack>();
        List<FluidStack> needFluids = new ArrayList<FluidStack>();
        for (Watch w : repeats) {
            for (ItemStack s : w.items) {
                if (s == null || s.stackSize <= 0) {
                    continue;
                }
                boolean merged = false;
                for (ItemStack e : needItems) {
                    if (e.isItemEqual(s) && ItemStack.areItemStackTagsEqual(e, s)) {
                        e.stackSize += s.stackSize;
                        merged = true;
                        break;
                    }
                }
                if (!merged) {
                    needItems.add(s.copy());
                }
            }
            for (FluidStack f : w.fluids) {
                if (f == null || f.getFluid() == null || f.amount <= 0) {
                    continue;
                }
                boolean merged = false;
                for (FluidStack e : needFluids) {
                    if (e.isFluidEqual(f)) {
                        e.amount += f.amount;
                        merged = true;
                        break;
                    }
                }
                if (!merged) {
                    needFluids.add(f.copy());
                }
            }
        }

        for (ItemStack need : needItems) {
            if (isOwnOutput(need)) {
                continue;
            }
            IAEItemStack probe = AEApi.instance().storage().createItemStack(need);
            if (probe == null) {
                continue;
            }
            IAEItemStack sim = items.extractItems(probe.copy(), Actionable.SIMULATE, src);
            long have = sim == null ? 0L : sim.getStackSize();
            long miss = need.stackSize - have;
            if (miss <= 0L) {
                continue;
            }
            String key = "I:" + net.minecraft.item.Item.getIdFromItem(need.getItem()) + ":" + need.getItemDamage();
            if (com.saae.util.CraftCheckSA.isLinkActive(cg, repeatLinks, key)) {
                continue;
            }
            Long until = repeatCraftCooldown.get(key);
            if (until != null && now < until.longValue()) {
                continue;
            }
            IAEItemStack req = probe.copy().setStackSize(miss);
            if (com.saae.util.CraftCheckSA.isInAnyCpu(cg, req) || cg.getCraftingFor(req, null, 0, worldObj).isEmpty()) {
                continue;
            }
            repeatJobKey = key;
            repeatJob = cg.beginCraftingJob(worldObj, g, src, req,
                    new appeng.api.networking.crafting.ICraftingCallback() {
                        @Override
                        public void calculationComplete(appeng.api.networking.crafting.ICraftingJob job) {
                        }
                    });
            return;
        }

        if (fluids == null) {
            return;
        }
        for (FluidStack need : needFluids) {
            IAEFluidStack probe = AEApi.instance().storage().createFluidStack(need);
            if (probe == null) {
                continue;
            }
            IAEFluidStack sim = fluids.extractItems(probe.copy(), Actionable.SIMULATE, src);
            long have = sim == null ? 0L : sim.getStackSize();
            long miss = need.amount - have;
            if (miss <= 0L) {
                continue;
            }
            String key = "F:" + need.getFluid().getName();
            if (com.saae.util.CraftCheckSA.isLinkActive(cg, repeatLinks, key)) {
                continue;
            }
            Long until = repeatCraftCooldown.get(key);
            if (until != null && now < until.longValue()) {
                continue;
            }
            long bucketsMb = ((miss + 999L) / 1000L) * 1000L;
            ItemStack drop = ItemFluidDropSA.of(need.getFluid(), 1);
            IAEItemStack req = AEApi.instance().storage().createItemStack(drop);
            if (req == null) {
                continue;
            }
            req.setStackSize(bucketsMb);
            if (com.saae.util.CraftCheckSA.isInAnyCpu(cg, req) || cg.getCraftingFor(req, null, 0, worldObj).isEmpty()) {
                continue;
            }
            repeatJobKey = key;
            repeatJob = cg.beginCraftingJob(worldObj, g, src, req,
                    new appeng.api.networking.crafting.ICraftingCallback() {
                        @Override
                        public void calculationComplete(appeng.api.networking.crafting.ICraftingJob job) {
                        }
                    });
            return;
        }
    }

    // ---- collecting: what was ordered (and its defects' scrap) comes out of the machine into the network ----

    static final int COLLECT_EVERY = 10;
    /** Per side: the items still to take out of the machine for the jobs sent there. */
    private final List<List<ItemStack>> expected = new ArrayList<List<ItemStack>>();
    /** Per side: the defects' scrap still to take out. */
    private final int[] scrapOwed = new int[6];
    /** Per side: the mB of the recipe's fluid outputs still to drain out of the machine's output tanks. */
    private final List<List<FluidStack>> expectedFluids = new ArrayList<List<FluidStack>>();
    /** The sides whose machines got jobs (the by-products are taken from them while the machine stands there). */
    private final boolean[] served = new boolean[6];
    /** Per side: consecutive empty collect polls for foreign ISidedInventory machines (clears stale want after ~5 min). */
    private final int[] foreignIdle = new int[6];
    /** Items taken out of machines so far, mB of fluids (the screen). */
    public int collected, collectedMb;
    /** «Забирать побочные продукты»: everything in the served machines' output slots and output tanks, not only what was ordered. */
    public boolean byproducts;

    {
        for (int i = 0; i < 6; i++) {
            expected.add(new ArrayList<ItemStack>());
            expectedFluids.add(new ArrayList<FluidStack>());
        }
    }

    public void toggleByproducts() {
        byproducts = !byproducts;
        markDirty();
    }

    /** A job went to the machine on side `dir`: its outputs are taken out as they come (SA machines & foreign ISidedInventory). */
    void expect(int dir, FluidPatternData d) {
        if (d == null) {
            return;
        }
        com.sc.tileentity.TileEntityMachineSC saMachine = machineAt(dir);
        TileEntity te = saMachine != null ? saMachine : neighbour(ForgeDirection.getOrientation(dir));
        if (saMachine == null && !(te instanceof ISidedInventory)) {
            return;
        }
        foreignIdle[dir] = 0;
        if (saMachine != null) {
            served[dir] = true;
            for (FluidStack f : com.saae.pattern.CoreRecipesSA.fluidOutputsFor(d)) {
                boolean merged = false;
                for (FluidStack e : expectedFluids.get(dir)) {
                    if (!merged && e.isFluidEqual(f)) {
                        e.amount += f.amount;
                        merged = true;
                    }
                }
                if (!merged) {
                    expectedFluids.get(dir).add(f.copy());
                }
            }
        }
        for (ItemStack o : d.outputs) {
            boolean merged = false;
            for (ItemStack e : expected.get(dir)) {
                if (!merged && e.isItemEqual(o) && ItemStack.areItemStackTagsEqual(e, o)) {
                    e.stackSize += o.stackSize;
                    merged = true;
                }
            }
            if (!merged) {
                expected.get(dir).add(o.copy());
            }
        }
    }

    /** The items still expected from side `dir` (the self-test). */
    public int expectedMb(int dir) {
        int n = 0;
        for (FluidStack f : expectedFluids.get(dir)) {
            n += f.amount;
        }
        return n;
    }

    public int expectedCount(int dir) {
        int n = 0;
        for (ItemStack e : expected.get(dir)) {
            n += e.stackSize;
        }
        return n;
    }

    /**
     * Takes out of the watched machines' output slots what was ordered (no more than that - what a player made there stays) and the
     * scrap of their defects, into the network: AE2 sees the job's result come in, the machine never jams on full outputs.
     */
    void collect() {
        IGridNode gn = activeNode();
        IGrid g = gn == null ? null : gn.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        if (sg == null) {
            return;
        }
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        MachineSource src = actionSource();
        IMEMonitor<IAEFluidStack> fluidStore = sg.getFluidInventory();
        ItemStack scrap = scrapStack();
        for (int dir = 0; dir < 6; dir++) {
            List<ItemStack> want = expected.get(dir);
            List<FluidStack> wantFl = expectedFluids.get(dir);
            boolean all = byproducts && served[dir];
            if (want.isEmpty() && wantFl.isEmpty() && scrapOwed[dir] <= 0 && !all) {
                continue;
            }
            com.sc.tileentity.TileEntityMachineSC m = machineAt(dir);
            if (m == null) {
                TileEntity foreign = neighbour(ForgeDirection.getOrientation(dir));
                if (foreign instanceof ISidedInventory && !want.isEmpty()) {
                    if (collectForeign((ISidedInventory) foreign, dir, want, items, src)) {
                        foreignIdle[dir] = 0;
                        markDirty();
                    } else if (++foreignIdle[dir] > 600) {
                        want.clear();
                        foreignIdle[dir] = 0;
                    }
                    continue;
                }
                want.clear();
                wantFl.clear();
                scrapOwed[dir] = 0;
                served[dir] = false;
                foreignIdle[dir] = 0;
                continue;
            }
            boolean took = collectFluidDrops(m, want, items, src);
            took |= collectFluids(m, wantFl, all, fluidStore, src);
            for (int slot = com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS;
                 slot < com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS + com.sc.tileentity.TileEntityMachineSC.OUTPUT_SLOTS; slot++) {
                ItemStack s = m.getStackInSlot(slot);
                if (s == null) {
                    continue;
                }
                ItemStack e = null;
                for (ItemStack w : want) {
                    e = e == null && w.isItemEqual(s) && ItemStack.areItemStackTagsEqual(w, s) ? w : e;
                }
                boolean isScrap = e == null && scrap != null && scrapOwed[dir] > 0 && scrap.isItemEqual(s);
                int n = e != null ? Math.min(s.stackSize, e.stackSize) : isScrap ? Math.min(s.stackSize, scrapOwed[dir]) : all ? s.stackSize : 0;
                if (n <= 0) {
                    continue;
                }
                ItemStack out = s.copy();
                out.stackSize = n;
                IAEItemStack left = items.injectItems(AEApi.instance().storage().createItemStack(out), Actionable.MODULATE, src);
                int moved = n - (left == null ? 0 : (int) left.getStackSize());
                if (moved <= 0) {
                    continue;                                 // the network is full
                }
                m.decrStackSize(slot, moved);
                if (e != null) {
                    e.stackSize -= moved;
                    if (e.stackSize <= 0) {
                        want.remove(e);
                    }
                } else if (isScrap) {
                    scrapOwed[dir] -= moved;
                }
                collected = Math.min(collected + moved, 32767);
                took = true;
            }
            boolean compBusy = m.getMachineType() == com.sc.machine.MachineType.MATTER_COMPRESSOR
                    && (m.getMatter() > 0 || hasInputItems(m)
                        || (m.getOutputTankB() != null && m.getOutputTankB().getFluidAmount() > 0));
            if (!took && !compBusy && oldest(dir) == null && !hasRepeat(dir) && (sendTo != dir || !isBusy())) {
                want.clear();                                 // its runs are all done and nothing more came: taken by hand
                wantFl.clear();
                scrapOwed[dir] = 0;
            }
            if (took) {
                markDirty();
            }
        }
    }

    /** Collects strictly expected pattern outputs from a foreign mod's ISidedInventory (IC2, Thermal, EnderIO, vanilla furnace). */
    private boolean collectForeign(ISidedInventory sided, int dir, List<ItemStack> want,
                                   IMEMonitor<IAEItemStack> items, MachineSource src) {
        int face = ForgeDirection.getOrientation(dir).getOpposite().ordinal();
        int[] sides = face == 0 ? new int[]{0} : new int[]{face, 0};
        boolean took = false;
        for (int side : sides) {
            int[] slots = sided.getAccessibleSlotsFromSide(side);
            if (slots == null) {
                continue;
            }
            for (int slot : slots) {
                ItemStack s = sided.getStackInSlot(slot);
                if (s == null || s.stackSize <= 0 || !sided.canExtractItem(slot, s, side)) {
                    continue;
                }
                ItemStack e = null;
                for (ItemStack w : want) {
                    if (w.isItemEqual(s) && ItemStack.areItemStackTagsEqual(w, s)) {
                        e = w;
                        break;
                    }
                }
                if (e == null) {
                    continue;
                }
                int n = Math.min(s.stackSize, e.stackSize);
                if (n <= 0) {
                    continue;
                }
                ItemStack out = s.copy();
                out.stackSize = n;
                IAEItemStack left = items.injectItems(AEApi.instance().storage().createItemStack(out), Actionable.MODULATE, src);
                int moved = n - (left == null ? 0 : (int) left.getStackSize());
                if (moved <= 0) {
                    continue;
                }
                sided.decrStackSize(slot, moved);
                e.stackSize -= moved;
                if (e.stackSize <= 0) {
                    want.remove(e);
                }
                collected = Math.min(collected + moved, 32767);
                took = true;
            }
        }
        return took;
    }

    private static boolean hasInputItems(com.sc.tileentity.TileEntityMachineSC m) {
        for (int s = 0; s < com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS; s++) {
            ItemStack st = m.getStackInSlot(s);
            if (st != null && st.stackSize > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Collects fluids from a machine's output tanks as ItemFluidDropSA items into the ME item network
     * when a crafting pattern explicitly outputs a fluid drop (e.g., Matter Compressor -> liquid Singular Matter).
     */
    private boolean collectFluidDrops(com.sc.tileentity.TileEntityMachineSC m, List<ItemStack> want,
                                      IMEMonitor<IAEItemStack> items, MachineSource src) {
        if (want.isEmpty()) {
            return false;
        }
        boolean took = false;
        for (net.minecraftforge.fluids.FluidTank tank : new net.minecraftforge.fluids.FluidTank[]{m.getOutputTankA(), m.getOutputTankB()}) {
            FluidStack in = tank.getFluid();
            if (in == null || in.amount <= 0) {
                continue;
            }
            ItemStack dropWant = null;
            for (ItemStack w : want) {
                net.minecraftforge.fluids.Fluid wf = ItemFluidDropSA.fluidOf(w);
                if (wf != null && wf == in.getFluid()) {
                    dropWant = w;
                    break;
                }
            }
            if (dropWant == null) {
                continue;
            }
            int n = Math.min(in.amount, dropWant.stackSize);
            if (n <= 0) {
                continue;
            }
            IAEItemStack dropStack = AEApi.instance().storage().createItemStack(ItemFluidDropSA.of(in.getFluid(), 1));
            if (dropStack == null) {
                continue;
            }
            dropStack.setStackSize(n);
            IAEItemStack left = items.injectItems(dropStack, Actionable.MODULATE, src);
            int moved = n - (left == null ? 0 : (int) left.getStackSize());
            if (moved <= 0) {
                continue;
            }
            tank.drain(moved, true);
            dropWant.stackSize -= moved;
            if (dropWant.stackSize <= 0) {
                want.remove(dropWant);
            }
            collectedMb = (int) Math.min((long) collectedMb + moved, Integer.MAX_VALUE);
            took = true;
        }
        if (took) {
            m.markDirty();
        }
        return took;
    }

    /** The machine's output tanks into the ME fluid storage: the recipe's fluids as far as they are owed, with `all` - whatever is there. */
    private boolean collectFluids(com.sc.tileentity.TileEntityMachineSC m, List<FluidStack> want, boolean all,
                                  IMEMonitor<IAEFluidStack> store, MachineSource src) {
        if (store == null) {
            return false;
        }
        boolean took = false;
        for (net.minecraftforge.fluids.FluidTank tank : new net.minecraftforge.fluids.FluidTank[]{m.getOutputTankA(), m.getOutputTankB()}) {
            FluidStack in = tank.getFluid();
            if (in == null || in.amount <= 0) {
                continue;
            }
            FluidStack e = null;
            for (FluidStack w : want) {
                e = e == null && w.isFluidEqual(in) ? w : e;
            }
            int n = e != null ? Math.min(in.amount, e.amount) : all ? in.amount : 0;
            if (n <= 0) {
                continue;
            }
            FluidStack out = in.copy();
            out.amount = n;
            IAEFluidStack left = store.injectItems(AEApi.instance().storage().createFluidStack(out), Actionable.MODULATE, src);
            int moved = n - (left == null ? 0 : (int) left.getStackSize());
            if (moved <= 0) {
                continue;                                     // the fluid storage is full
            }
            tank.drain(moved, true);
            if (e != null) {
                e.amount -= moved;
                if (e.amount <= 0) {
                    want.remove(e);
                }
            }
            collectedMb = (int) Math.min((long) collectedMb + moved, Integer.MAX_VALUE);
            took = true;
        }
        if (took) {
            m.markDirty();
        }
        return took;
    }

    private static ItemStack scrapStack() {
        try {
            return com.sc.init.ModItems.dust.stackOf(com.sc.util.Material.SCRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- tools: a worn-out tool in a machine is replaced from the network, or crafted ----

    /** Per side: the tools its jobs' recipes keep in the machine (null - none watched). */
    private final ItemStack[][] tools = new ItemStack[6][];
    /** A tool worn this far (of its uses) gets a fresh one ready in the network. */
    static final float SPARE_AT = 0.95F;
    /** A crafting job for a tool is not asked again sooner than this (ticks). */
    static final int CRAFT_AGAIN = 1200;
    /** The screen: the tool waited for (item id, -1 none) and why - TOOL_NONE (none in the network, no crafting), TOOL_CRAFTING. */
    public int toolWaitId = -1, toolState;
    public static final int TOOL_OK = 0, TOOL_NONE = 1, TOOL_CRAFTING = 2;
    private java.util.concurrent.Future<appeng.api.networking.crafting.ICraftingJob> toolJob;
    private ItemStack toolAsked;
    private long toolAskedAt = -CRAFT_AGAIN;
    private boolean toolFailed;

    /** A job went to the machine on side `dir`: the tools its recipe keeps there are looked after. */
    void keepTools(int dir, FluidPatternData d) {
        if (machineAt(dir) == null) {
            return;
        }
        List<ItemStack> l = com.saae.pattern.CoreRecipesSA.toolsFor(d);
        if (l.isEmpty()) {
            return;
        }
        List<ItemStack> all = new ArrayList<ItemStack>();
        if (tools[dir] != null) {
            java.util.Collections.addAll(all, tools[dir]);
        }
        for (ItemStack t : l) {
            boolean have = false;
            for (ItemStack a : all) {
                have |= a.getItem() == t.getItem();
            }
            if (!have) {
                ItemStack fresh = t.copy();
                fresh.stackSize = 1;
                if (fresh.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                    fresh.setItemDamage(0);
                }
                all.add(fresh);
            }
        }
        tools[dir] = all.toArray(new ItemStack[all.size()]);
        checkTools();
    }

    /** Each watched machine has each of its tools: one gone (worn out) - a fresh one from the network, or crafted; nearly worn - one crafted ahead. */
    void checkTools() {
        IGridNode n = activeNode();
        IGrid g = n == null ? null : n.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        if (sg == null) {
            return;
        }
        pollToolJob(g);
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        MachineSource src = actionSource();
        int waitId = -1, state = TOOL_OK;
        for (int dir = 0; dir < 6; dir++) {
            com.sc.tileentity.TileEntityMachineSC m = tools[dir] == null ? null : machineAt(dir);
            if (m == null) {
                tools[dir] = null;
                continue;
            }
            for (ItemStack t : tools[dir]) {
                ItemStack in = toolIn(m, t);
                if (in != null) {
                    int max = in.getMaxDamage();
                    if (max > 0 && in.getItemDamage() >= max * SPARE_AT && inNetwork(items, t) <= 0) {
                        askCraft(g, t, src);                 // nearly worn: have the next one ready
                    }
                    continue;
                }
                IAEItemStack got = items.extractItems(AEApi.instance().storage().createItemStack(t), Actionable.MODULATE, src);
                if (got != null && got.getStackSize() > 0) {
                    ItemStack s = got.getItemStack();
                    s.stackSize = (int) got.getStackSize();
                    insert(m, ForgeDirection.getOrientation(dir).getOpposite(), s);
                    if (s.stackSize > 0) {                    // no room in the machine: back
                        items.injectItems(AEApi.instance().storage().createItemStack(s), Actionable.MODULATE, src);
                        waitId = net.minecraft.item.Item.getIdFromItem(t.getItem());
                        state = TOOL_NONE;
                    }
                    continue;
                }
                waitId = net.minecraft.item.Item.getIdFromItem(t.getItem());
                state = askCraft(g, t, src) ? TOOL_CRAFTING : TOOL_NONE;
            }
        }
        if (waitId != toolWaitId || state != toolState) {
            toolWaitId = waitId;
            toolState = state;
            markDirty();
        }
    }

    /** True when any watched machine has active tool monitoring or a tool crafting job is in flight. */
    public boolean hasActiveTools() {
        if (toolJob != null) {
            return true;
        }
        if (watches.isEmpty()) {
            return false;
        }
        for (int dir = 0; dir < 6; dir++) {
            if (tools[dir] != null && tools[dir].length > 0) {
                return true;
            }
        }
        return false;
    }

    private int queuedRunsOn(int dir) {
        int n = 0;
        for (Watch w : watches) {
            if (w.dir == dir) {
                n += w.left;
            }
        }
        for (Watch w : repeats) {
            if (w.dir == dir) {
                n++;
            }
        }
        return n;
    }

    private static ItemStack freshToolCopy(ItemStack t) {
        ItemStack fresh = t.copy();
        fresh.stackSize = 1;
        if (fresh.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
            fresh.setItemDamage(0);
        }
        return fresh;
    }

    /**
     * Ensures that machine `m` on side `dir` currently holds every required tool from `reqTools` before
     * accepting a job (prevents e.g. the Rolling Machine from pressing ingots into blocks when a plate mold
     * breaks). If a tool is missing, tries to pull a fresh one from ME immediately; if none is in ME, requests
     * autocrafting and refuses this side. Also caps queued runs to remaining tool durability when no spare
     * tool is in ME yet.
     */
    private boolean ensureToolsForJob(int dir, com.sc.tileentity.TileEntityMachineSC m, List<ItemStack> reqTools, int runs) {
        if (reqTools == null || reqTools.isEmpty()) {
            return true;
        }
        IGridNode n = activeNode();
        IGrid g = n == null ? null : n.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        IMEMonitor<IAEItemStack> items = sg == null ? null : sg.getItemInventory();
        MachineSource src = actionSource();
        int queued = queuedRunsOn(dir);
        for (ItemStack raw : reqTools) {
            if (raw == null) {
                continue;
            }
            ItemStack fresh = freshToolCopy(raw);
            ItemStack in = toolIn(m, fresh);
            if (in == null) {
                if (items != null) {
                    IAEItemStack got = items.extractItems(AEApi.instance().storage().createItemStack(fresh), Actionable.MODULATE, src);
                    if (got != null && got.getStackSize() > 0) {
                        ItemStack s = got.getItemStack();
                        s.stackSize = (int) got.getStackSize();
                        insert(m, ForgeDirection.getOrientation(dir).getOpposite(), s);
                        if (s.stackSize > 0) {
                            items.injectItems(AEApi.instance().storage().createItemStack(s), Actionable.MODULATE, src);
                        }
                        in = toolIn(m, fresh);
                    }
                }
                if (in == null) {
                    if (g != null) {
                        int st = askCraft(g, fresh, src) ? TOOL_CRAFTING : TOOL_NONE;
                        int wid = net.minecraft.item.Item.getIdFromItem(fresh.getItem());
                        if (wid != toolWaitId || st != toolState) {
                            toolWaitId = wid;
                            toolState = st;
                            markDirty();
                        }
                    }
                    return false;
                }
            }
            int max = in.getMaxDamage();
            if (max > 0) {
                int rem = Math.max(0, max - in.getItemDamage());
                if (queued + runs > rem && !(queued == 0 && in.getItemDamage() == 0)) {
                    long spareInMe = items == null ? 0L : inNetwork(items, fresh);
                    if (spareInMe <= 0L) {
                        if (g != null) {
                            askCraft(g, fresh, src);
                        }
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** The machine's tool of this kind (any wear), null - none. */
    private static ItemStack toolIn(IInventory m, ItemStack t) {
        for (int i = 0; i < m.getSizeInventory(); i++) {
            ItemStack s = m.getStackInSlot(i);
            if (s != null && s.getItem() == t.getItem()) {
                return s;
            }
        }
        return null;
    }

    private static long inNetwork(IMEMonitor<IAEItemStack> items, ItemStack t) {
        IAEItemStack a = items.getStorageList().findPrecise(AEApi.instance().storage().createItemStack(t));
        return a == null ? 0 : a.getStackSize();
    }

    /** One tool asked of AE2's autocrafting (the result goes into the network); @return it is (being) crafted. */
    private boolean askCraft(IGrid g, ItemStack t, MachineSource src) {
        appeng.api.networking.crafting.ICraftingGrid cg = (appeng.api.networking.crafting.ICraftingGrid) g.getCache(
                appeng.api.networking.crafting.ICraftingGrid.class);
        IAEItemStack a = AEApi.instance().storage().createItemStack(t);
        a.setStackSize(1);
        String tKey = net.minecraft.item.Item.getIdFromItem(t.getItem()) + ":" + t.getItemDamage();
        boolean same = toolAsked != null && toolAsked.isItemEqual(t);
        if (com.saae.util.CraftCheckSA.isLinkActive(cg, toolLinks, tKey)
                || com.saae.util.CraftCheckSA.isInAnyCpu(cg, a)
                || same && toolJob != null) {
            return true;
        }
        if (same && worldObj.getTotalWorldTime() - toolAskedAt < CRAFT_AGAIN) {
            return !toolFailed;                               // asked a minute ago: crafting, or its ingredients were short
        }
        if (toolJob != null || cg.getCraftingFor(a, null, 0, worldObj).isEmpty()) {
            return false;                                     // no pattern for it (or another tool's plan is being made)
        }
        toolAsked = t.copy();
        toolAskedAt = worldObj.getTotalWorldTime();
        toolFailed = false;
        toolJob = cg.beginCraftingJob(worldObj, g, src, a, new appeng.api.networking.crafting.ICraftingCallback() {
            @Override
            public void calculationComplete(appeng.api.networking.crafting.ICraftingJob job) {
            }
        });
        return true;
    }

    /** The tool's crafting plan is ready: started if all its ingredients are there (a plan with some missing is dropped). */
    private void pollToolJob(IGrid g) {
        if (toolJob == null || !toolJob.isDone()) {
            return;
        }
        try {
            appeng.api.networking.crafting.ICraftingJob job = toolJob.get();
            if (job != null && !job.isSimulation()) {
                appeng.api.networking.crafting.ICraftingLink link =
                        ((appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class))
                                .submitJob(job, null, null, false, actionSource());
                if (toolAsked != null) {
                    com.saae.util.CraftCheckSA.trackLink(toolLinks,
                            net.minecraft.item.Item.getIdFromItem(toolAsked.getItem()) + ":" + toolAsked.getItemDamage(), link);
                }
            } else {
                toolAskedAt = worldObj.getTotalWorldTime();    // can't be made now: asked again later
                toolFailed = true;
            }
        } catch (Exception e) {
            toolFailed = true;                                // the plan failed: asked again later
        }
        toolJob = null;
    }

    private static NBTTagList writeWatches(List<Watch> l) {
        NBTTagList out = new NBTTagList();
        for (Watch w : l) {
            NBTTagCompound c = new NBTTagCompound();
            c.setInteger("Dir", w.dir);
            c.setInteger("Left", w.left);
            NBTTagList il = new NBTTagList();
            for (ItemStack s : w.items) {
                NBTTagCompound ic = new NBTTagCompound();
                s.writeToNBT(ic);
                ic.setInteger("Cnt", s.stackSize);
                il.appendTag(ic);
            }
            c.setTag("Items", il);
            NBTTagList fl = new NBTTagList();
            for (FluidStack f : w.fluids) {
                fl.appendTag(f.writeToNBT(new NBTTagCompound()));
            }
            c.setTag("Fluids", fl);
            out.appendTag(c);
        }
        return out;
    }

    private static void readWatches(NBTTagList l, List<Watch> into) {
        into.clear();
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            List<ItemStack> items = new ArrayList<ItemStack>();
            NBTTagList il = c.getTagList("Items", 10);
            for (int j = 0; j < il.tagCount(); j++) {
                ItemStack s = ItemStack.loadItemStackFromNBT(il.getCompoundTagAt(j));
                if (s != null) {
                    s.stackSize = il.getCompoundTagAt(j).getInteger("Cnt");
                    items.add(s);
                }
            }
            List<FluidStack> fluids = new ArrayList<FluidStack>();
            NBTTagList fl = c.getTagList("Fluids", 10);
            for (int j = 0; j < fl.tagCount(); j++) {
                FluidStack f = FluidStack.loadFluidStackFromNBT(fl.getCompoundTagAt(j));
                if (f != null) {
                    fluids.add(f);
                }
            }
            int dir = c.getInteger("Dir");
            if (dir >= 0 && dir < 6) {
                into.add(new Watch(dir, items, fluids, Math.max(1, c.getInteger("Left"))));
            }
        }
    }

    private IMEMonitor<IAEFluidStack> fluidStore() {
        IGridNode n = activeNode();
        IGrid g = n == null ? null : n.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        return sg == null ? null : sg.getFluidInventory();
    }

    // ---- the send buffer ----

    /**
     * The neighbour that takes the whole job: not part of the ME network, takes every fluid of the pattern
     * (a simulated fill) and has a slot for every item. -1 if there is none.
     */
    int target(List<FluidStack> fluids, InventoryCrafting table) {
        return target(fluids, table, java.util.Collections.<ItemStack>emptyList(), 1);
    }

    int target(List<FluidStack> fluids, InventoryCrafting table, List<ItemStack> reqTools, int runs) {
        return target(fluids, table, reqTools, runs, null);
    }

    int target(List<FluidStack> fluids, InventoryCrafting table, List<ItemStack> reqTools, int runs, FluidPatternData data) {
        return target(fluids, table, reqTools, runs, data, compressorLiquidNeed(data));
    }

    /**
     * The neighbour the whole job goes to, -1 if there is none now.
     *
     * Pass 1: the least loaded neighbour that already takes the job (takes == true) - and a Matter Compressor
     * only in the mode the pattern needs ((wantCompLiquid > 0) == isMatterLiquid()).
     *
     * Pass 2 (pass 1 found nothing and the pattern needs a Matter Compressor mode): an idle neighbour Matter
     * Compressor in the opposite mode is flipped to the needed one. Whether it would then take the job is
     * checked with the mode flipped and the old mode is ALWAYS put back before the candidate is weighed - the
     * machine is only really switched once the final choice is made.
     *
     * @param wantCompLiquid compressorLiquidNeed(...): +1 liquid matter mode, -1 capsule mode, 0 either/any.
     */
    int target(List<FluidStack> fluids, InventoryCrafting table, List<ItemStack> reqTools, int runs,
            FluidPatternData data, int wantCompLiquid) {
        int best = -1, bestLoad = Integer.MAX_VALUE;
        for (int k = 0; k < 6; k++) {                         // pass 1: the least loaded of those that take it; ties - in turn
            int dir = (lastSide + 1 + k) % 6;
            ForgeDirection fd = ForgeDirection.getOrientation(dir);
            if (takes(fd, fluids, table)) {
                com.sc.tileentity.TileEntityMachineSC m = machineAt(dir);
                if (m != null && m.getMachineType() == com.sc.machine.MachineType.MATTER_COMPRESSOR && wantCompLiquid != 0) {
                    if ((wantCompLiquid > 0) != m.isMatterLiquid()) {
                        continue;                             // liquid vs capsule mode mismatch: pass 2 may switch it
                    }
                }
                if (m != null && !reqTools.isEmpty() && !ensureToolsForJob(dir, m, reqTools, runs)) {
                    continue;
                }
                int load = load(dir);
                if (m != null && !reqTools.isEmpty()) {
                    int queued = queuedRunsOn(dir);
                    for (ItemStack raw : reqTools) {
                        ItemStack in = raw == null ? null : toolIn(m, raw);
                        if (in != null && in.getMaxDamage() > 0 && queued + runs > Math.max(0, in.getMaxDamage() - in.getItemDamage())) {
                            load += 50;                       // prefer machines whose current tool won't break mid-batch
                        }
                    }
                }
                if (load < bestLoad) {
                    best = dir;
                    bestLoad = load;
                }
            }
        }
        if (best < 0 && wantCompLiquid != 0) {                // pass 2: flip an idle Matter Compressor to the mode
            int switched = -1, switchLoad = Integer.MAX_VALUE;
            boolean needLiquid = wantCompLiquid > 0;
            for (int k = 0; k < 6; k++) {
                int dir = (lastSide + 1 + k) % 6;
                ForgeDirection fd = ForgeDirection.getOrientation(dir);
                com.sc.tileentity.TileEntityMachineSC m = machineAt(dir);
                if (m == null || m.getMachineType() != com.sc.machine.MachineType.MATTER_COMPRESSOR
                        || m.isMatterLiquid() == needLiquid) {
                    continue;                                 // not a compressor, or already in the mode the pattern needs
                }
                if (!canSwitchCompressor(m, sideBusy(dir))) {
                    continue;                                 // mid-run, fed, full or still owing something on this side
                }
                boolean was = m.isMatterLiquid();
                boolean wouldTake;
                m.setMatterLiquid(needLiquid);                // try the needed mode on: the machine refuses e.g.
                try {                                         // ItemSingularClotSC in capsule mode, so takes() is only
                    wouldTake = takes(fd, fluids, table);     // truthful in the mode it would actually run in
                } catch (Throwable t) {
                    wouldTake = false;
                } finally {
                    m.setMatterLiquid(was);                   // always back: this candidate may still lose the tie
                }
                if (!wouldTake) {
                    continue;
                }
                if (!reqTools.isEmpty() && !ensureToolsForJob(dir, m, reqTools, runs)) {
                    continue;
                }
                int load = load(dir);
                if (load < switchLoad) {
                    switched = dir;
                    switchLoad = load;
                }
            }
            if (switched >= 0) {
                com.sc.tileentity.TileEntityMachineSC m = machineAt(switched);
                if (m != null && m.getMachineType() == com.sc.machine.MachineType.MATTER_COMPRESSOR
                        && m.isMatterLiquid() != needLiquid && canSwitchCompressor(m, sideBusy(switched))) {
                    m.setMatterLiquid(needLiquid);            // the winner is switched for real
                    m.markDirty();
                    if (worldObj != null && !worldObj.isRemote) {
                        worldObj.markBlockForUpdate(m.xCoord, m.yCoord, m.zCoord);
                    }
                    best = switched;
                }
            }
        }
        if (best >= 0) {
            lastSide = best;
        }
        return best;
    }

    /**
     * True when the side may not be re-moded right now: its job is still in the buffer, runs/repeats are owed to
     * the machine there, or outputs / fluids / scrap of earlier jobs are still expected from it.
     */
    private boolean sideBusy(int dir) {
        if (sendTo == dir && isBusy()) {
            return true;
        }
        if (load(dir) > 0) {
            return true;
        }
        return !expected.get(dir).isEmpty() || !expectedFluids.get(dir).isEmpty() || scrapOwed[dir] > 0;
    }

    /**
     * True when the Matter Compressor on this side may be flipped between liquid and capsule mode right now:
     * powered, idle (no matter in process), nothing in its input or output slots, its liquid output tank empty
     * and nothing else going on with that side of the interface.
     */
    public static boolean canSwitchCompressor(com.sc.tileentity.TileEntityMachineSC m, boolean sideBusy) {
        return m != null
                && m.getMachineType() == com.sc.machine.MachineType.MATTER_COMPRESSOR
                && m.isPowerOn()
                && !sideBusy
                && m.getMatter() == 0
                && !hasInputItems(m)
                && !hasOutputItems(m)
                && (m.getOutputTankB() == null || m.getOutputTankB().getFluidAmount() == 0);
    }

    /** Anything in the machine's output slots (INPUT_SLOTS .. INPUT_SLOTS + OUTPUT_SLOTS - 1, never the upgrade slots). */
    public static boolean hasOutputItems(com.sc.tileentity.TileEntityMachineSC m) {
        if (m == null) {
            return false;
        }
        int from = com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS;
        int to = from + com.sc.tileentity.TileEntityMachineSC.OUTPUT_SLOTS;
        int size = m.getSizeInventory();
        for (int s = from; s < to && s < size; s++) {
            ItemStack st = m.getStackInSlot(s);
            if (st != null && st.stackSize > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * +1 if the pattern outputs a fluid drop (Matter Compressor in liquid matter mode), -1 if it outputs a
     * compressed matter capsule (capsule mode), 0 otherwise (any machine / either mode). Works for our own
     * Fluid Patterns (through their FluidPatternData) and for plain AE2 patterns (through the condensed outputs).
     */
    public static int compressorLiquidNeed(ICraftingPatternDetails details) {
        if (details == null) {
            return 0;
        }
        if (details instanceof FluidPatternDetails) {
            return compressorLiquidNeed(((FluidPatternDetails) details).data);
        }
        IAEItemStack[] outs;
        try {
            outs = details.getCondensedOutputs();
        } catch (Throwable t) {
            return 0;
        }
        if (outs == null) {
            return 0;
        }
        ItemStack cap = capsuleStack();
        for (IAEItemStack a : outs) {
            int need = compressorLiquidNeedOf(a == null ? null : a.getItemStack(), cap);
            if (need != 0) {
                return need;
            }
        }
        return 0;
    }

    /** +1 if the pattern outputs fluid drop (needs liquid mode), -1 if it outputs matter capsule (needs capsule mode), 0 otherwise. */
    public static int compressorLiquidNeed(FluidPatternData data) {
        if (data == null || data.outputs == null) {
            return 0;
        }
        ItemStack cap = capsuleStack();
        for (ItemStack o : data.outputs) {
            int need = compressorLiquidNeedOf(o, cap);
            if (need != 0) {
                return need;
            }
        }
        return 0;
    }

    /** One output stack: +1 a fluid drop, -1 a compressed matter capsule, 0 anything else. */
    private static int compressorLiquidNeedOf(ItemStack o, ItemStack cap) {
        if (o == null) {
            return 0;
        }
        if (ItemFluidDropSA.fluidOf(o) != null) {
            return 1;
        }
        return cap != null && cap.isItemEqual(o) ? -1 : 0;
    }

    /** The core's capsule stack, null when the core is not there (or has none). */
    private static ItemStack capsuleStack() {
        try {
            return com.sc.tileentity.TileEntityMachineSC.capsuleStack();
        } catch (Throwable t) {
            return null;
        }
    }

    /** The side the last job went to (the next tie goes past it). */
    private int lastSide = 5;

    /** Runs sent to the machine on side `dir` and not finished yet (watched core machines; others - 0). */
    public int load(int dir) {
        int n = 0;
        for (Watch w : watches) {
            n += w.dir == dir ? w.left : 0;
        }
        for (Watch w : repeats) {
            n += w.dir == dir ? 1 : 0;
        }
        com.sc.tileentity.TileEntityMachineSC m = tools[dir] == null ? null : machineAt(dir);
        for (int i = 0; m != null && i < tools[dir].length; i++) {
            n += toolIn(m, tools[dir][i]) == null ? 1000 : 0;    // it waits for a tool: the others go first
        }
        return n;
    }

    /** The neighbour on `d` takes the whole job: every fluid (a simulated fill) and a slot for every item. */
    private boolean takes(ForgeDirection d, List<FluidStack> fluids, InventoryCrafting table) {
        TileEntity te = neighbour(d);
        if (te == null) {
            return false;
        }
        if (te instanceof com.sc.tileentity.TileEntityMachineSC
                && !((com.sc.tileentity.TileEntityMachineSC) te).isPowerOn()) {
            return false;                                     // never push jobs into a switched-off machine
        }
        ForgeDirection face = d.getOpposite();
        boolean ok = true;
        for (FluidStack f : fluids) {
            ok &= te instanceof IFluidHandler && ((IFluidHandler) te).fill(face, f.copy(), false) > 0;
        }
        for (int i = 0; i < table.getSizeInventory() && ok; i++) {
            ItemStack s = table.getStackInSlot(i);
            ok = s == null || ItemFluidDropSA.isToken(s) || te instanceof IInventory && hasSlotFor((IInventory) te, face, s);
        }
        return ok && (te instanceof IInventory || te instanceof IFluidHandler);
    }

    /**
     * True for ME network infrastructure blocks (cables, interfaces, drives, controllers, CPUs) that are NOT
     * crafting/processing target machines. Allows AE2-powered machines like AE2 Stuff Advanced Inscriber / Crystal
     * Growth Chamber, AE2 Inscriber / Charger / Molecular Assembler, etc. that implement IGridHost for ME power.
     */
    public static boolean isMeNetworkInfra(TileEntity te) {
        if (te == null) {
            return true;
        }
        return te instanceof appeng.api.parts.IPartHost
                || te instanceof com.sc.tileentity.TileEntityConduitBundleSC
                || te instanceof appeng.helpers.IInterfaceHost
                || te instanceof TilePatternInterfaceSA
                || te instanceof TileFactoryGatewaySA
                || te instanceof TileMultiControllerSA
                || te instanceof TileDisposalTankSA
                || te instanceof appeng.tile.storage.TileDrive
                || te instanceof appeng.tile.storage.TileChest
                || te instanceof appeng.tile.misc.TileSecurity
                || te instanceof appeng.tile.storage.TileIOPort
                || te instanceof appeng.tile.spatial.TileSpatialIOPort
                || te instanceof appeng.tile.networking.TileController
                || te instanceof appeng.tile.networking.TileEnergyCell
                || te instanceof appeng.tile.crafting.TileCraftingTile;
    }

    private TileEntity neighbour(ForgeDirection d) {
        if (worldObj == null || (lockedSide != null && d != lockedSide)) {
            return null;
        }
        TileEntity te = worldObj.getTileEntity(xCoord + d.offsetX, yCoord + d.offsetY, zCoord + d.offsetZ);
        return isMeNetworkInfra(te) ? null : te;
    }

    public static boolean hasSlotFor(IInventory inv, ForgeDirection face, ItemStack s) {
        ItemStack probe = s.copy();
        probe.stackSize = 1;
        for (int slot : slotsOf(inv, face)) {
            ItemStack in = inv.getStackInSlot(slot);
            if (inv.isItemValidForSlot(slot, probe)
                    && !(inv instanceof ISidedInventory && !((ISidedInventory) inv).canInsertItem(slot, probe, face.ordinal()))
                    && (in == null || in.isItemEqual(probe) && ItemStack.areItemStackTagsEqual(in, probe) && in.stackSize < in.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private static int[] slotsOf(IInventory inv, ForgeDirection face) {
        if (inv instanceof ISidedInventory) {
            int[] s = ((ISidedInventory) inv).getAccessibleSlotsFromSide(face.ordinal());
            return s == null ? new int[0] : s;
        }
        int[] s = new int[inv.getSizeInventory()];
        for (int i = 0; i < s.length; i++) {
            s[i] = i;
        }
        return s;
    }

    /** Items and fluids out into the job's machine. */
    void pushOut() {
        boolean moved = false;
        ForgeDirection[] dirs = sendTo < 0 ? ForgeDirection.VALID_DIRECTIONS       // no target kept: any that takes it
                : new ForgeDirection[]{ForgeDirection.getOrientation(sendTo)};
        for (ForgeDirection d : dirs) {
            TileEntity te = neighbour(d);
            if (te == null) {
                continue;
            }
            ForgeDirection face = d.getOpposite();
            if (te instanceof IInventory) {
                for (int i = sendItems.size() - 1; i >= 0; i--) {
                    ItemStack s = sendItems.get(i);
                    int before = s.stackSize;
                    insert((IInventory) te, face, s);
                    moved |= s.stackSize != before;
                    if (s.stackSize <= 0) {
                        sendItems.remove(i);
                    }
                }
            }
            if (te instanceof IFluidHandler) {
                for (int i = sendFluids.size() - 1; i >= 0; i--) {
                    FluidStack f = sendFluids.get(i);
                    int took = Math.min(f.amount, ((IFluidHandler) te).fill(face, f.copy(), true));
                    if (took > 0) {
                        f.amount -= took;
                        moved = true;
                    }
                    if (f.amount <= 0) {
                        sendFluids.remove(i);
                    }
                }
            }
        }
        if (sendItems.isEmpty() && sendFluids.isEmpty()) {
            sendTo = -1;
            moved = true;
        }
        if (moved) {
            markDirty();
        }
    }

    /** Puts what it can of `s` into `inv` through its face `face` (s.stackSize goes down by what went in). */
    public static void insert(IInventory inv, ForgeDirection face, ItemStack s) {
        int[] slots = slotsOf(inv, face);
        for (int pass = 0; pass < 2 && s.stackSize > 0; pass++) {   // first top up stacks already there, then empty slots
            for (int slot : slots) {
                if (s.stackSize <= 0) {
                    break;
                }
                if (!inv.isItemValidForSlot(slot, s)
                        || inv instanceof ISidedInventory && !((ISidedInventory) inv).canInsertItem(slot, s, face.ordinal())) {
                    continue;
                }
                ItemStack in = inv.getStackInSlot(slot);
                int limit = Math.min(inv.getInventoryStackLimit(), s.getMaxStackSize());
                if (pass == 0 && in != null && in.isItemEqual(s) && ItemStack.areItemStackTagsEqual(in, s) && in.stackSize < limit) {
                    int n = Math.min(s.stackSize, limit - in.stackSize);
                    in.stackSize += n;
                    s.stackSize -= n;
                    inv.setInventorySlotContents(slot, in);
                } else if (pass == 1 && in == null) {
                    ItemStack put = s.copy();
                    put.stackSize = Math.min(s.stackSize, limit);
                    s.stackSize -= put.stackSize;
                    inv.setInventorySlotContents(slot, put);
                }
            }
        }
    }

    static int mbOf(List<FluidStack> l) {
        int mb = 0;
        for (FluidStack f : l) {
            mb += f.amount;
        }
        return mb;
    }

    public List<ItemStack> pendingItems() {
        return sendItems;
    }

    public List<FluidStack> pendingFluids() {
        return sendFluids;
    }

    /** On breaking: the buffer's fluids back into the network if it is there; the items are dropped by the block. */
    public List<ItemStack> dropsOnBreak() {
        IMEMonitor<IAEFluidStack> store = online() ? fluidStore() : null;
        if (store != null) {
            for (FluidStack f : sendFluids) {
                store.injectItems(AEApi.instance().storage().createFluidStack(f), Actionable.MODULATE, actionSource());
            }
        }
        sendFluids.clear();
        List<ItemStack> out = new ArrayList<ItemStack>(sendItems);
        sendItems.clear();
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            if (patterns[i] != null) {
                out.add(patterns[i]);
                patterns[i] = null;
            }
        }
        return out;
    }

    // ---- the pattern slots (IInventory) ----

    @Override
    public int getSizeInventory() {
        return PATTERN_SLOTS;
    }

    @Override
    public ItemStack getStackInSlot(int i) {
        return patterns[i];
    }

    @Override
    public ItemStack decrStackSize(int i, int n) {
        ItemStack s = patterns[i];
        if (s == null) {
            return null;
        }
        patterns[i] = null;
        changed();
        return s;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int i) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int i, ItemStack s) {
        patterns[i] = s;
        changed();
    }

    private void changed() {
        patternsChanged = true;
        tokensDirty = true;
        if (partDelegate != null && externalNode != null && externalNode.getGrid() != null) {
            patternsChanged = false;
            IGrid g = externalNode.getGrid();
            g.postEvent(new MENetworkCraftingPatternChange(
                    partProvider != null ? partProvider : this, externalNode));
            refreshTokens(g, false);
        }
        markDirty();
    }

    // ---- virtual tokens for fluid-only patterns (ICellContainer) ----

    static final long TOKENS = 1L << 30;

    private static IAEItemStack tokens() {
        IAEItemStack t = AEApi.instance().storage().createItemStack(ItemFluidDropSA.token(1));
        t.setStackSize(TOKENS);
        return t;
    }

    /** True when at least one stored pattern has fluid inputs only (no item inputs) and needs AE2's virtual token. */
    public boolean hasFluidOnlyPatterns() {
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            ItemStack p = patterns[i];
            if (p == null) {
                continue;
            }
            FluidPatternData d = FluidPatternData.read(p);
            if (d != null && d.inputs.isEmpty() && !d.fluids.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void refreshTokens(IGrid g, boolean checkStock) {
        if (g == null) {
            return;
        }
        boolean has = online() && hasFluidOnlyPatterns();
        if (has != wasFluidOnly || (tokensDirty && has)) {
            wasFluidOnly = has;
            tokensDirty = false;
            g.postEvent(new MENetworkCellArrayUpdate());
            return;
        }
        tokensDirty = false;
        if (checkStock && has && ModSAAE.drop != null) {
            IStorageGrid sg = (IStorageGrid) g.getCache(IStorageGrid.class);
            IMEMonitor<IAEItemStack> items = sg == null ? null : sg.getItemInventory();
            if (items != null) {
                IAEItemStack cached = items.getStorageList().findPrecise(tokens());
                if (cached == null || cached.getStackSize() < TOKENS / 2) {
                    g.postEvent(new MENetworkCellArrayUpdate());
                }
            }
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List<IMEInventoryHandler> getCellArray(StorageChannel channel) {
        List<IMEInventoryHandler> l = new ArrayList<IMEInventoryHandler>();
        if (channel == StorageChannel.ITEMS) {
            l.add(tokenHandler);
        }
        return l;
    }

    @Override
    public int getPriority() {
        return Integer.MAX_VALUE - 2;
    }

    @Override
    public void blinkCell(int slot) {
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void saveChanges(IMEInventory inv) {
    }

    private final IMEInventoryHandler<IAEItemStack> tokenHandler = new IMEInventoryHandler<IAEItemStack>() {
        @Override
        public IAEItemStack injectItems(IAEItemStack in, Actionable mode, BaseActionSource src) {
            if (in == null) {
                return null;
            }
            if (ItemFluidDropSA.isToken(in.getItemStack())) {
                return null;
            }
            net.minecraftforge.fluids.Fluid f = ItemFluidDropSA.fluidOf(in.getItemStack());
            if (f != null) {
                IMEMonitor<IAEFluidStack> fs = fluidStore();
                if (fs == null) {
                    return in;
                }
                IAEFluidStack fl = AEApi.instance().storage().createFluidStack(new FluidStack(f, 1));
                if (fl == null) {
                    return in;
                }
                fl.setStackSize(in.getStackSize());
                IAEFluidStack left = fs.injectItems(fl, mode, src);
                if (left == null || left.getStackSize() <= 0) {
                    return null;
                }
                IAEItemStack rem = in.copy();
                rem.setStackSize(left.getStackSize());
                return rem;
            }
            return in;
        }

        @Override
        public IAEItemStack extractItems(IAEItemStack request, Actionable mode, BaseActionSource src) {
            return request != null && online() && hasFluidOnlyPatterns()
                    && ItemFluidDropSA.isToken(request.getItemStack()) ? request.copy() : null;
        }

        @Override
        public IItemList<IAEItemStack> getAvailableItems(IItemList<IAEItemStack> out) {
            if (online() && hasFluidOnlyPatterns() && ModSAAE.drop != null) {
                out.add(tokens());
            }
            return out;
        }

        @Override
        public StorageChannel getChannel() {
            return StorageChannel.ITEMS;
        }

        @Override
        public AccessRestriction getAccess() {
            return AccessRestriction.READ_WRITE;
        }

        @Override
        public boolean isPrioritized(IAEItemStack s) {
            return canAccept(s);
        }

        @Override
        public boolean canAccept(IAEItemStack s) {
            return s != null && (ItemFluidDropSA.isToken(s.getItemStack()) || ItemFluidDropSA.fluidOf(s.getItemStack()) != null);
        }

        @Override
        public int getPriority() {
            return Integer.MAX_VALUE - 2;
        }

        @Override
        public int getSlot() {
            return 0;
        }

        @Override
        public boolean validForPass(int pass) {
            return true;
        }
    };

    @Override
    public String getInventoryName() {
        return "container.saae.patternInterface";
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
    public boolean isUseableByPlayer(EntityPlayer p) {
        if (partHost != null && lockedSide != null) {
            return partHost.getPart(lockedSide) == partDelegate
                    && p.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
        }
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this && p.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int i, ItemStack s) {
        return s != null && s.getItem() instanceof ItemFluidPatternSA;
    }

    // ---- NBT ----

    @Override
    public void writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        NBTTagList pl = new NBTTagList();
        for (int i = 0; i < PATTERN_SLOTS; i++) {
            if (patterns[i] != null) {
                NBTTagCompound c = new NBTTagCompound();
                c.setByte("Slot", (byte) i);
                patterns[i].writeToNBT(c);
                pl.appendTag(c);
            }
        }
        t.setTag("Patterns", pl);
        NBTTagList il = new NBTTagList();
        for (ItemStack s : sendItems) {
            NBTTagCompound c = new NBTTagCompound();
            s.writeToNBT(c);
            c.setInteger("Cnt", s.stackSize);
            il.appendTag(c);
        }
        t.setTag("SendItems", il);
        NBTTagList fl = new NBTTagList();
        for (FluidStack f : sendFluids) {
            fl.appendTag(f.writeToNBT(new NBTTagCompound()));
        }
        t.setTag("SendFluids", fl);
        t.setInteger("Owner", ownerId);
        t.setInteger("SendTo", sendTo);
        t.setTag("Watches", writeWatches(watches));
        t.setTag("Repeats", writeWatches(repeats));
        t.setIntArray("SeenRuns", seenRuns);
        t.setIntArray("SeenDefects", seenDefects);
        t.setInteger("RepeatsDone", repeatsDone);
        t.setInteger("LastSide", lastSide);
        NBTTagList tl = new NBTTagList();
        for (int d = 0; d < 6; d++) {
            for (int i = 0; tools[d] != null && i < tools[d].length; i++) {
                NBTTagCompound c = tools[d][i].writeToNBT(new NBTTagCompound());
                c.setInteger("Dir", d);
                tl.appendTag(c);
            }
        }
        t.setTag("Tools", tl);
        NBTTagList el = new NBTTagList();
        for (int d = 0; d < 6; d++) {
            for (ItemStack e : expected.get(d)) {
                NBTTagCompound c = e.writeToNBT(new NBTTagCompound());
                c.setInteger("Cnt", e.stackSize);
                c.setInteger("Dir", d);
                el.appendTag(c);
            }
        }
        t.setTag("Expected", el);
        NBTTagList efl = new NBTTagList();
        for (int d = 0; d < 6; d++) {
            for (FluidStack f : expectedFluids.get(d)) {
                NBTTagCompound c = f.writeToNBT(new NBTTagCompound());
                c.setInteger("Dir", d);
                efl.appendTag(c);
            }
        }
        t.setTag("ExpectedFluids", efl);
        int servedBits = 0;
        for (int d = 0; d < 6; d++) {
            servedBits |= served[d] ? 1 << d : 0;
        }
        t.setInteger("Served", servedBits);
        t.setBoolean("Byproducts", byproducts);
        t.setIntArray("ScrapOwed", scrapOwed.clone());
        t.setInteger("Collected", collected);
        t.setInteger("CollectedMb", collectedMb);
        if (partDelegate == null) {
            if (node != null) {
                node.saveToNBT("node", t);
            } else if (nodeTag != null) {
                t.setTag("node", nodeTag.getTag("node"));
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        java.util.Arrays.fill(patterns, null);
        NBTTagList pl = t.getTagList("Patterns", 10);
        for (int i = 0; i < pl.tagCount(); i++) {
            NBTTagCompound c = pl.getCompoundTagAt(i);
            int slot = c.getByte("Slot") & 255;
            if (slot < PATTERN_SLOTS) {
                patterns[slot] = ItemStack.loadItemStackFromNBT(c);
            }
        }
        sendItems.clear();
        NBTTagList il = t.getTagList("SendItems", 10);
        for (int i = 0; i < il.tagCount(); i++) {
            ItemStack s = ItemStack.loadItemStackFromNBT(il.getCompoundTagAt(i));
            if (s != null) {
                s.stackSize = il.getCompoundTagAt(i).getInteger("Cnt");
                sendItems.add(s);
            }
        }
        sendFluids.clear();
        NBTTagList fl = t.getTagList("SendFluids", 10);
        for (int i = 0; i < fl.tagCount(); i++) {
            FluidStack f = FluidStack.loadFluidStackFromNBT(fl.getCompoundTagAt(i));
            if (f != null) {
                sendFluids.add(f);
            }
        }
        ownerId = t.hasKey("Owner") ? t.getInteger("Owner") : -1;
        sendTo = t.hasKey("SendTo") ? t.getInteger("SendTo") : -1;
        readWatches(t.getTagList("Watches", 10), watches);
        readWatches(t.getTagList("Repeats", 10), repeats);
        int[] sr = t.getIntArray("SeenRuns"), sd = t.getIntArray("SeenDefects");
        for (int i = 0; i < 6; i++) {
            seenRuns[i] = sr.length == 6 ? sr[i] : -1;
            seenDefects[i] = sd.length == 6 ? sd[i] : 0;
        }
        repeatsDone = t.getInteger("RepeatsDone");
        NBTTagList el = t.getTagList("Expected", 10);
        for (int d = 0; d < 6; d++) {
            expected.get(d).clear();
        }
        for (int i = 0; i < el.tagCount(); i++) {
            NBTTagCompound c = el.getCompoundTagAt(i);
            ItemStack s = ItemStack.loadItemStackFromNBT(c);
            int d = c.getInteger("Dir");
            if (s != null && d >= 0 && d < 6) {
                s.stackSize = Math.max(1, c.getInteger("Cnt"));
                expected.get(d).add(s);
            }
        }
        int[] so = t.getIntArray("ScrapOwed");
        for (int d = 0; d < 6; d++) {
            scrapOwed[d] = so.length == 6 ? Math.max(0, so[d]) : 0;
        }
        collected = t.getInteger("Collected");
        collectedMb = t.getInteger("CollectedMb");
        byproducts = t.getBoolean("Byproducts");
        int servedBits = t.getInteger("Served");
        for (int d = 0; d < 6; d++) {
            served[d] = (servedBits >> d & 1) != 0;
            expectedFluids.get(d).clear();
        }
        NBTTagList efl = t.getTagList("ExpectedFluids", 10);
        for (int i = 0; i < efl.tagCount(); i++) {
            NBTTagCompound c = efl.getCompoundTagAt(i);
            FluidStack f = FluidStack.loadFluidStackFromNBT(c);
            int d = c.getInteger("Dir");
            if (f != null && f.amount > 0 && d >= 0 && d < 6) {
                expectedFluids.get(d).add(f);
            }
        }
        lastSide = t.hasKey("LastSide") ? Math.max(0, Math.min(5, t.getInteger("LastSide"))) : 5;
        java.util.Arrays.fill(tools, null);
        NBTTagList tl = t.getTagList("Tools", 10);
        for (int i = 0; i < tl.tagCount(); i++) {
            NBTTagCompound c = tl.getCompoundTagAt(i);
            ItemStack s = ItemStack.loadItemStackFromNBT(c);
            int d = c.getInteger("Dir");
            if (s != null && d >= 0 && d < 6) {
                ItemStack[] old = tools[d] == null ? new ItemStack[0] : tools[d];
                ItemStack[] grown = java.util.Arrays.copyOf(old, old.length + 1);
                grown[old.length] = s;
                tools[d] = grown;
            }
        }
        if (t.hasKey("node")) {
            nodeTag = new NBTTagCompound();
            nodeTag.setTag("node", t.getTag("node"));
        }
        patternsChanged = true;
    }
}
