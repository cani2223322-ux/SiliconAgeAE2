package com.saae.tile;

import appeng.api.AEApi;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEItemStack;
import com.saae.init.ModSAAE;
import com.saae.pattern.FluidPatternData;
import com.saae.pattern.FluidPatternDetails;
import com.saae.tile.FactoryGroupsSA.*;
import com.sc.init.ModItems;
import com.sc.tileentity.FactoryMEJobsSC;
import com.sc.tileentity.TileEntityFactoryAdvSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;
import com.sc.util.SiliconMaterial;
import com.saae.item.ItemFluidDropSA;
import appeng.api.config.Actionable;
import appeng.api.storage.data.IAEFluidStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import static com.saae.tile.FactoryGroupsSA.LINES;
import com.sc.util.Material;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fluids.FluidRegistry;

public class TileMultiControllerSA extends TileFactoryGatewaySA {
    private static final Material[] PRODUCTS = {Material.MAGNESIUM, Material.ALUMINIUM, Material.STEEL, Material.TITANIUM};
    private int advertised;
    private int advertisedBlockers;
    /** Consecutive networkTicks (~1s each) where a CPU order has no matching busy AE2 CPU. */
    private final int[] cpuMissingTicks = new int[LINES];
    public ItemStack product(int line) {
        if (line < ELECTRONICS) return ModItems.ingot.stackOf(PRODUCTS[line]);
        if (line >= CHEMISTRY) return ItemFluidDropSA.of(fluid(line),1);
        return line == ELECTRONICS+4 ? new ItemStack(ModItems.component("hfo2Die")) :
            ModItems.siliconMaterial.stackOf(CHIPS[line-ELECTRONICS]);
    }
    public static final int ELECTRONICS=4, CHEMISTRY=10;
    private static final SiliconMaterial[] CHIPS={SiliconMaterial.DIE,SiliconMaterial.TRANSISTOR,
        SiliconMaterial.MEMORY_CHIP,SiliconMaterial.CONTROLLER,null,SiliconMaterial.PROCESSOR};
    private static Fluid fluid(int line) { return TileEntityFactoryChemAdvSC.fluid(line-CHEMISTRY+1); }
    public String productName(int line) {
        return line < CHEMISTRY ? product(line).getDisplayName() : fluid(line).getLocalizedName(new FluidStack(fluid(line),1));
    }
    private static int offset(TileFactoryGatewaySA g) {
        if (g.plant() instanceof TileEntityFactoryChemAdvSC) return CHEMISTRY;
        if (g.plant() instanceof TileEntityFactoryElecSC) return ELECTRONICS;
        return g.plant() instanceof TileEntityFactoryAdvSC ? 0 : -1;
    }
    private IGrid grid() {
        return getActionableNode() == null ? null : getActionableNode().getGrid();
    }
    public String key() {
        return gatewayId();
    }

    private Group group() {
        FactoryGroupsSA data = FactoryGroupsSA.get();
        Group g = data.groups.get(key());
        if (g != null)
            return g;
        g = new Group();
        g.id = key();
        g.x = xCoord;
        g.y = yCoord;
        g.z = zCoord;
        g.dim = worldObj.provider.dimensionId;
        g.leader = leaders().isEmpty();
        if (grid() != null)
            for (IGridNode node : grid().getMachines(TileFactoryGatewaySA.class)) {
                Group owner = data.forMember(((TileFactoryGatewaySA) node.getMachine()).gatewayId());
                if (owner != null && owner.leader)
                    g.leader = false;
            }
        data.groups.put(g.id, g);
        data.markDirty();
        return g;
    }
    private List<Group> leaders() {
        List<Group> result = new ArrayList<Group>();
        if (grid() != null)
            for (IGridNode node : grid().getMachines(TileMultiControllerSA.class)) {
                TileMultiControllerSA t = (TileMultiControllerSA) node.getMachine();
                Group candidate = FactoryGroupsSA.get().groups.get(t.key());
                if (candidate != null && candidate.leader && !candidate.broken)
                    result.add(candidate);
            }
        return result;
    }
    private boolean active() {
        return online() && group().leader && leaders().size() == 1;
    }
    @Override
    boolean tokensAvailable() {
        return advertised != 0 && active();
    }
    @Override
    public ItemStack getMachineRepresentation() {
        return new ItemStack(ModSAAE.multiController);
    }

    static TileFactoryGatewaySA at(int dim, int x, int y, int z) {
        World w = DimensionManager.getWorld(dim);
        if (w == null || !w.blockExists(x, y, z))
            return null;
        TileEntity te = w.getTileEntity(x, y, z);
        return te instanceof TileFactoryGatewaySA ? (TileFactoryGatewaySA) te : null;
    }

    static TileDisposalTankSA disposalAt(int dim, int x, int y, int z) {
        World w = DimensionManager.getWorld(dim);
        if (w == null || !w.blockExists(x, y, z))
            return null;
        TileEntity te = w.getTileEntity(x, y, z);
        return te instanceof TileDisposalTankSA ? (TileDisposalTankSA) te : null;
    }

    public static boolean isDisposalBound(String id) {
        return FactoryGroupsSA.get().forDisposal(id) != null;
    }

    private TileDisposalTankSA reachableDisposal(DisposalTank d) {
        TileDisposalTankSA t = disposalAt(d.dim, d.x, d.y, d.z);
        if (t == null || !t.online() || t.grid() != grid() || !d.key.equals(t.disposalId()))
            return null;
        return t;
    }

    public String bindDisposal(TileDisposalTankSA t, EntityPlayer p) {
        if (!canConfigure(this, p) || !TileDisposalTankSA.canConfigure(t, p))
            return "permission";
        if (!online() || !t.online() || grid() != t.grid())
            return "network";
        if (!active())
            return "passive";
        FactoryGroupsSA data = FactoryGroupsSA.get();
        if (data.forDisposal(t.disposalId()) != null)
            return "bound";
        DisposalTank d = new DisposalTank();
        d.key = t.disposalId();
        d.dim = t.getWorldObj().provider.dimensionId;
        d.x = t.xCoord;
        d.y = t.yCoord;
        d.z = t.zCoord;
        group().disposals.add(d);
        data.markDirty();
        return "disposal.linked";
    }
    public static TileMultiControllerSA fromCard(NBTTagCompound n) {
        TileFactoryGatewaySA t = at(n.getInteger("dim"), n.getInteger("x"), n.getInteger("y"), n.getInteger("z"));
        return t instanceof TileMultiControllerSA && t.gatewayId().equals(n.getString("id")) ? (TileMultiControllerSA) t
                                                                                             : null;
    }
    public NBTTagCompound card() {
        NBTTagCompound n = new NBTTagCompound();
        n.setString("id", key());
        n.setInteger("dim", worldObj.provider.dimensionId);
        n.setInteger("x", xCoord);
        n.setInteger("y", yCoord);
        n.setInteger("z", zCoord);
        return n;
    }
    private TileFactoryGatewaySA reachable(Member m) {
        TileFactoryGatewaySA t = at(m.dim, m.x, m.y, m.z);
        if (t == null || !hasJobApi(m.offset) || !t.online() || t.getActionableNode().getGrid() != grid() || !m.key.equals(t.gatewayId())
            || offset(t) != m.offset || t.plant() == null || t.plant().meLines() != m.lines)
            return null;
        FactoryMEJobsSC jobs = jobs(t);
        return m.plant.equals(jobs.identity()) && m.key.equals(jobs.member()) ? t : null;
    }
    private static boolean hasJobApi(int offset) {
        try {
            Class<?> api=Class.forName("com.sc.tileentity.FactoryMEJobsSC");
            if(offset!=0) api.getMethod("of",TileEntityFactorySC.class);
            return true;
        } catch (ReflectiveOperationException olderCore) {
            return false;
        }
    }
    private static FactoryMEJobsSC jobs(TileFactoryGatewaySA g) {
        return offset(g)==0 ? FactoryMEJobsSC.of((TileEntityFactoryAdvSC)g.plant()) : FactoryMEJobsSC.of((TileEntityFactorySC)g.plant());
    }
    private TileFactoryGatewaySA reachableBridge(BridgeMember b) {
        TileFactoryGatewaySA t = at(b.dim, b.x, b.y, b.z);
        if (t == null || !t.online() || t.getActionableNode().getGrid() != grid() || !b.key.equals(t.gatewayId())) {
            return null;
        }
        return t;
    }

    public boolean handleBridgeAction(EntityPlayer player, String bridgeId, int action, int arg) {
        if (!active() || player == null || bridgeId == null || bridgeId.isEmpty() || !canConfigure(this, player)) {
            return false;
        }
        Group g = group();
        for (BridgeMember b : g.bridges) {
            if (bridgeId.equals(b.key)) {
                TileFactoryGatewaySA t = reachableBridge(b);
                return t != null && t.performBridgeAction(player, action, arg);
            }
        }
        return false;
    }

    public String bind(TileFactoryGatewaySA t, EntityPlayer p) {
        if (!canConfigure(this, p) || !canConfigure(t, p))
            return "permission";
        if (!online() || !t.online() || grid() != t.getActionableNode().getGrid())
            return "network";
        if (!active())
            return "passive";
        if (t.hasBridgeTarget()) {
            FactoryGroupsSA d = FactoryGroupsSA.get();
            if (d.forBridge(t.gatewayId()) != null)
                return "bound";
            Group g = group();
            com.sc.tileentity.TileEntityBridgeControllerSC ctrl = t.findBridge();
            for (int i = g.bridges.size() - 1; i >= 0; i--) {
                BridgeMember old = g.bridges.get(i);
                TileFactoryGatewaySA oldGw = reachableBridge(old);
                if (oldGw == null && old.dim == t.getWorldObj().provider.dimensionId
                        && old.x == t.xCoord && old.y == t.yCoord && old.z == t.zCoord) {
                    g.bridges.remove(i);
                } else if (oldGw != null && ctrl != null && oldGw.findBridge() == ctrl) {
                    return "bound";
                }
            }
            BridgeMember b = new BridgeMember();
            b.key = t.gatewayId();
            b.dim = t.getWorldObj().provider.dimensionId;
            b.x = t.xCoord;
            b.y = t.yCoord;
            b.z = t.zCoord;
            if (ctrl != null && ctrl.getBridgeName() != null && !ctrl.getBridgeName().isEmpty()) {
                b.name = ctrl.getBridgeName();
            }
            g.bridges.add(b);
            t.grouped(true);
            d.markDirty();
            return "bridge.linked";
        }
        if (offset(t)<0)
            return "unsupported";
        if (!hasJobApi(offset(t)))
            return "upgrade";
        if (t.hasLocalOrders())
            return "busy";
        FactoryGroupsSA d = FactoryGroupsSA.get();
        if (d.forMember(t.gatewayId()) != null)
            return "bound";
        FactoryMEJobsSC j = jobs(t);
        String oldMember = j.member();
        if (!oldMember.isEmpty() && !oldMember.equals(t.gatewayId())) {
            Group oldGroup = d.forMember(oldMember);
            boolean canTakeOver = oldGroup == null;
            if (!canTakeOver && oldGroup == group()) {
                for (int i = oldGroup.members.size() - 1; i >= 0; i--) {
                    Member oldM = oldGroup.members.get(i);
                    if (oldMember.equals(oldM.key) && (oldM.detach || reachable(oldM) == null)) {
                        oldGroup.members.remove(i);
                        canTakeOver = true;
                        break;
                    }
                }
            }
            if (canTakeOver) {
                try {
                    j.forceRelease();
                } catch (NoSuchMethodError ignored) {
                }
            }
        }
        if (!j.bind(t.gatewayId()))
            return "bound";
        Member m = new Member();
        m.key = t.gatewayId(); m.offset=offset(t); m.lines=t.plant().meLines();
        m.plant = jobs(t).identity();
        m.x = t.xCoord;
        m.y = t.yCoord;
        m.z = t.zCoord;
        m.dim = t.getWorldObj().provider.dimensionId;
        group().members.add(m);
        t.grouped(true);
        d.markDirty();
        return "linked";
    }
    private int mask(Group g) {
        int result = 0;
        for (Member m : g.members) {
            TileFactoryGatewaySA t = reachable(m);
            if (t != null && !m.detach)
                for (int l = 0; l < LINES; l++)
                    if (l >= m.offset && l < m.offset+m.lines && t.canOfferLine(l-m.offset)) result |= 1 << l;
        }
        return result;
    }
    private List<ItemStack> bestElectronicsBlockers(Group g, int l) {
        if (l < ELECTRONICS || l >= CHEMISTRY) {
            return null;
        }
        List<ItemStack> best = null;
        for (Member m : g.members) {
            TileFactoryGatewaySA t = reachable(m);
            if (t == null || m.detach || l < m.offset || l >= m.offset + m.lines) {
                continue;
            }
            List<ItemStack> blockers = t.lineBlockers(l - m.offset);
            if (blockers != null && !blockers.isEmpty() && (best == null || blockers.size() < best.size())) {
                best = blockers;
            }
        }
        return best;
    }

    private int electronicsBlockerSig(Group g) {
        int h = 1;
        for (Member m : g.members) {
            if (m.offset != ELECTRONICS || m.detach) {
                continue;
            }
            TileFactoryGatewaySA t = reachable(m);
            if (t != null) {
                h = 31 * h + t.blockerSignature();
            }
        }
        return h;
    }

    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        if (!online() || !active())
            return;
        Group g = group();
        int available = mask(g);
        for (int l = 0; l < LINES; l++) {
            if ((available & 1 << l) != 0) {
                helper.addCraftingOption(this, l < CHEMISTRY ? itemOption(product(l)) : lineOption(fluid(l)));
            } else if (l >= ELECTRONICS && l < CHEMISTRY) {
                List<ItemStack> blockers = bestElectronicsBlockers(g, l);
                if (blockers != null && !blockers.isEmpty()) {
                    FluidPatternDetails bd = blockedItemOption(product(l), blockers);
                    if (bd != null) {
                        helper.addCraftingOption(this, bd);
                    }
                }
            }
        }
    }
    @Override
    public boolean pushPattern(ICraftingPatternDetails pattern, InventoryCrafting table) {
        if (!(pattern instanceof FluidPatternDetails) || !active())
            return false;
        FluidPatternData data = ((FluidPatternDetails) pattern).data;
        if (data.isFactoryBlocked())
            return false;
        if (data.outputs.size()!=1 || !data.isFactoryItem() && data.factoryFluid()==null)
            return false;
        Group g = group();
        for (int l = 0; l < LINES; l++)
            if ((l<CHEMISTRY ? data.isFactoryItem() && product(l).isItemEqual(data.outputs.get(0)) :
                    fluid(l).getName().equals(data.factoryFluid())) && (mask(g) & 1 << l)!=0 && g.orders[l]<=1000000-unit(l)) {
                g.orders[l]+=unit(l);
                cpuMissingTicks[l] = 0;
                FactoryGroupsSA.get().markDirty();
                return true;
            }
        return false;
    }
    private static int unit(int l) { return l<CHEMISTRY ? 1 : BUCKET; }
    private int stock(IStorageGrid storage,int l) {
        if (l>=CHEMISTRY) {
            if (storage.getFluidInventory()==null) return 0;
            IAEFluidStack item=storage.getFluidInventory().getStorageList().findPrecise(
                AEApi.instance().storage().createFluidStack(new FluidStack(fluid(l),1)));
            return item==null ? 0 : (int)Math.min(Integer.MAX_VALUE,item.getStackSize());
        }
        IAEItemStack item=storage.getItemInventory().getStorageList().findPrecise(AEApi.instance().storage().createItemStack(product(l)));
        return item==null ? 0 : (int)Math.min(Integer.MAX_VALUE,item.getStackSize());
    }
    private int deliver(IStorageGrid storage,int l,int amount,boolean cpu) {
        if (amount<=0) return 0;
        MachineSource src=new MachineSource(this);
        if(l<CHEMISTRY || cpu) return putItems(storage.getItemInventory(),product(l),amount,src);
        if(storage.getFluidInventory()==null) return 0;
        IAEFluidStack left=storage.getFluidInventory().injectItems(AEApi.instance().storage().createFluidStack(
            new FluidStack(fluid(l),amount)),Actionable.MODULATE,src);
        return amount-(left==null ? 0 : (int)left.getStackSize());
    }
    @Override
    protected void networkTick() {
        if (grid() == null || !online())
            return;
        Group g = group();
        boolean run = active();
        int flags = run ? mask(g) : 0;
        int bsig = run ? electronicsBlockerSig(g) : 0;
        if (flags != advertised || bsig != advertisedBlockers || patternsChanged) {
            advertised = flags;
            advertisedBlockers = bsig;
            patternsChanged = false;
            grid().postEvent(new MENetworkCraftingPatternChange(this, getActionableNode()));
            grid().postEvent(new MENetworkCellArrayUpdate());
        }
        if (!run)
            return;
        IStorageGrid storage = grid().getCache(IStorageGrid.class);
        boolean[] outputBlocked = new boolean[LINES];
        for (Member m : new ArrayList<Member>(g.members)) {
            TileFactoryGatewaySA t = reachable(m);
            if (t == null) {
                if (m.detach) {
                    g.members.remove(m);
                    patternsChanged = true;
                    FactoryGroupsSA.get().markDirty();
                }
                continue;
            }
            for (int l = 0; l < LINES; l++)
                if (m.lots[l] != null)
                    settle(g, m, t, l, storage);
            if (!m.detach && (m.offset == 0 || m.offset == ELECTRONICS))
                t.exportStoredIngots(storage.getItemInventory(), outputBlocked, m.offset);
            if (!m.detach && m.offset == CHEMISTRY) {
                for (int local = 0; local < m.lines; local++) {
                    int line = CHEMISTRY + local;
                    if (!t.byproducts && g.keep[line] == 0) continue;
                    int limit = t.byproducts ? Integer.MAX_VALUE : g.keep[line] * BUCKET - stock(storage, line);
                    if (limit > 0 && !t.exportStoredFluid(storage.getFluidInventory(), local, limit))
                        outputBlocked[line] = true;
                }
            }
            if (m.detach && m.idle() && jobs(t).release(m.key)) {
                t.grouped(false);
                g.members.remove(m);
                FactoryGroupsSA.get().markDirty();
            }
        }
        reconcileCpuOrders(g, storage);
        for (int l = 0; l < LINES; l++) {
            meHas[l]=stock(storage,l);
            if ((flags & 1 << l) == 0)
                continue;
            allocate(g, l, g.orders[l] - g.assigned(l, true), true);
            if (outputBlocked[l]) continue;
            int shortage = g.keep[l] * unit(l) - meHas[l];
            if (shortage > 0) allocate(g, l, shortage - g.assigned(l, false), false);
        }
        tickDisposal(g, storage);
    }

    /**
     * Auto-cancels orphaned CPU orders when no AE2 crafting CPU is still requesting the product
     * for 2 consecutive networkTicks (~2s), e.g. after the player cancels the job in an AE2 Crafting Monitor.
     */
    private void reconcileCpuOrders(Group g, IStorageGrid storage) {
        if (grid() == null) {
            return;
        }
        appeng.api.networking.crafting.ICraftingGrid cg =
                (appeng.api.networking.crafting.ICraftingGrid) grid().getCache(appeng.api.networking.crafting.ICraftingGrid.class);
        if (cg == null) {
            return;
        }
        for (int l = 0; l < LINES; l++) {
            boolean hasCpuOrder = g.orders[l] > 0 || g.assigned(l, true) > 0;
            if (!hasCpuOrder) {
                cpuMissingTicks[l] = 0;
                continue;
            }
            ItemStack prod = product(l);
            IAEItemStack probe = prod == null ? null : AEApi.instance().storage().createItemStack(prod);
            if (probe != null) {
                probe.setStackSize(1);
            }
            if (probe != null && com.saae.util.CraftCheckSA.isInAnyCpu(cg, probe)) {
                cpuMissingTicks[l] = 0;
            } else if (++cpuMissingTicks[l] >= 2) {
                cancelOrderInternal(g, storage, l, false);
            }
        }
    }

    /** Cancels a CPU order on line `line` (also canceling any direct AE2 CPU job for that product). */
    public void cancelOrder(int line) {
        if (!active() || line < 0 || line >= LINES) {
            return;
        }
        IStorageGrid storage = grid() == null ? null : (IStorageGrid) grid().getCache(IStorageGrid.class);
        cancelOrderInternal(group(), storage, line, true);
    }

    private void cancelOrderInternal(Group g, IStorageGrid storage, int line, boolean alsoCancelCpu) {
        if (alsoCancelCpu && grid() != null) {
            appeng.api.networking.crafting.ICraftingGrid cg =
                    (appeng.api.networking.crafting.ICraftingGrid) grid().getCache(appeng.api.networking.crafting.ICraftingGrid.class);
            ItemStack prod = product(line);
            IAEItemStack probe = prod == null ? null : AEApi.instance().storage().createItemStack(prod);
            if (probe != null) {
                probe.setStackSize(1);
                com.saae.util.CraftCheckSA.cancelDirectCpuJob(cg, probe);
            }
        }
        g.orders[line] = 0;
        cpuMissingTicks[line] = 0;
        for (Member m : g.members) {
            Lot lot = m.lots[line];
            if (lot != null && lot.cpu) {
                TileFactoryGatewaySA t = reachable(m);
                if (t != null) {
                    int local = line - m.offset;
                    FactoryMEJobsSC j = jobs(t);
                    if (storage != null && lot.id.equals(j.ticket(local))) {
                        int ready = j.produced(local) - lot.sent;
                        if (ready > 0) {
                            deliver(storage, line, ready, false);
                        }
                    }
                    try {
                        j.cancel(m.key, local, lot.id);
                    } catch (NoSuchMethodError ignored) {
                    }
                }
                m.lots[line] = null;
            }
        }
        FactoryGroupsSA.get().markDirty();
    }

    private long fluidStockMb(IStorageGrid storage, String fluidName) {
        if (storage == null || storage.getFluidInventory() == null || fluidName == null || fluidName.isEmpty())
            return 0L;
        Fluid f = FluidRegistry.getFluid(fluidName);
        if (f == null)
            return 0L;
        IAEFluidStack st = storage.getFluidInventory().getStorageList().findPrecise(
                AEApi.instance().storage().createFluidStack(new FluidStack(f, 1)));
        return st == null ? 0L : Math.max(0L, st.getStackSize());
    }

    private int keepFloorBuckets(Group g, String fluidName) {
        if (fluidName == null || fluidName.isEmpty())
            return 0;
        for (int l = CHEMISTRY; l < LINES; l++) {
            Fluid f = fluid(l);
            if (f != null && fluidName.equals(f.getName())) {
                return g.keep[l];
            }
        }
        return 0;
    }

    private long drainAcrossTanks(List<TileDisposalTankSA> tanks, int[] budgets, IStorageGrid storage, Fluid f, long want) {
        long total = 0L;
        for (int i = 0; i < tanks.size() && want > 0L; i++) {
            if (budgets[i] <= 0)
                continue;
            int step = (int) Math.min(want, budgets[i]);
            int moved = tanks.get(i).voidFluid(storage, f, step);
            if (moved > 0) {
                budgets[i] -= moved;
                want -= moved;
                total += moved;
            }
        }
        return total;
    }

    private void tickDisposal(Group g, IStorageGrid storage) {
        boolean dirty = false;
        for (int i = g.disposals.size() - 1; i >= 0; i--) {
            if (g.disposals.get(i).detach) {
                g.disposals.remove(i);
                dirty = true;
            }
        }
        if (!g.disposalEnabled || g.disposalRules.isEmpty() || g.disposals.isEmpty() || storage == null) {
            if (dirty) FactoryGroupsSA.get().markDirty();
            return;
        }
        List<TileDisposalTankSA> activeTanks = new ArrayList<TileDisposalTankSA>();
        for (DisposalTank d : g.disposals) {
            TileDisposalTankSA t = reachableDisposal(d);
            if (t != null) activeTanks.add(t);
        }
        if (activeTanks.isEmpty()) {
            if (dirty) FactoryGroupsSA.get().markDirty();
            return;
        }
        int[] budgets = new int[activeTanks.size()];
        for (int i = 0; i < budgets.length; i++) budgets[i] = TileDisposalTankSA.RATE_PER_SECOND;

        if (g.disposalEven) {
            dirty |= tickDisposalEven(g, storage, activeTanks, budgets);
        } else {
            for (DisposalRule r : g.disposalRules) {
                Fluid f = FluidRegistry.getFluid(r.fluid);
                if (f == null) continue;
                long curStock = fluidStockMb(storage, r.fluid);

                // 1. Ordered / manual drain (to zero or exact mB)
                if (r.drainToZero) {
                    if (curStock <= 0L) {
                        r.drainToZero = false;
                        dirty = true;
                    } else {
                        long moved = drainAcrossTanks(activeTanks, budgets, storage, f, curStock);
                        curStock -= moved;
                        if (curStock <= 0L) {
                            r.drainToZero = false;
                            dirty = true;
                        }
                    }
                } else if (r.drainOrder > 0L) {
                    if (curStock <= 0L) {
                        r.drainOrder = 0L;
                        dirty = true;
                    } else {
                        long want = Math.min(curStock, r.drainOrder);
                        long moved = drainAcrossTanks(activeTanks, budgets, storage, f, want);
                        if (moved > 0L) {
                            curStock -= moved;
                            r.drainOrder = Math.max(0L, r.drainOrder - moved);
                            dirty = true;
                        }
                    }
                }

                // 2. Automatic upper threshold ("Maximum") with anti-loop floor from chemical "Keep"
                if (r.autoEnabled && r.maxBuckets > 0 && curStock > 0L) {
                    long floorMb = (long) keepFloorBuckets(g, r.fluid) * 1000L;
                    long effectiveMaxMb = Math.max((long) r.maxBuckets * 1000L, floorMb);
                    if (curStock > effectiveMaxMb) {
                        drainAcrossTanks(activeTanks, budgets, storage, f, curStock - effectiveMaxMb);
                    }
                }
            }
        }
        if (dirty) {
            FactoryGroupsSA.get().markDirty();
        }
    }

    /**
     * Splits total disposal tank bandwidth evenly across every active rule (manual drain or auto-excess).
     * Unused share from rules needing less than their equal slice is redistributed to the remaining active rules
     * in the same second so no tank throughput is wasted.
     */
    private boolean tickDisposalEven(Group g, IStorageGrid storage, List<TileDisposalTankSA> activeTanks, int[] budgets) {
        int n = g.disposalRules.size();
        Fluid[] fluids = new Fluid[n];
        long[] stock = new long[n];
        long[] manualWant = new long[n];
        long[] totalWant = new long[n];
        boolean dirty = false;

        for (int i = 0; i < n; i++) {
            DisposalRule r = g.disposalRules.get(i);
            Fluid f = FluidRegistry.getFluid(r.fluid);
            fluids[i] = f;
            if (f == null) continue;
            long cur = fluidStockMb(storage, r.fluid);
            stock[i] = cur;
            long mWant = 0L;
            if (r.drainToZero) {
                if (cur <= 0L) {
                    r.drainToZero = false;
                    dirty = true;
                } else {
                    mWant = cur;
                }
            } else if (r.drainOrder > 0L) {
                if (cur <= 0L) {
                    r.drainOrder = 0L;
                    dirty = true;
                } else {
                    mWant = Math.min(cur, r.drainOrder);
                }
            }
            manualWant[i] = mWant;
            long autoWant = 0L;
            if (r.autoEnabled && r.maxBuckets > 0 && cur > 0L) {
                long floorMb = (long) keepFloorBuckets(g, r.fluid) * 1000L;
                long effectiveMaxMb = Math.max((long) r.maxBuckets * 1000L, floorMb);
                if (cur > effectiveMaxMb) {
                    autoWant = cur - effectiveMaxMb;
                }
            }
            totalWant[i] = Math.min(cur, Math.max(mWant, autoWant));
        }

        long totalBudget = 0L;
        for (int b : budgets) totalBudget += b;

        while (totalBudget > 0L) {
            int activeCount = 0;
            for (int i = 0; i < n; i++) {
                if (totalWant[i] > 0L && fluids[i] != null) activeCount++;
            }
            if (activeCount == 0) break;

            long share = Math.max(1L, totalBudget / activeCount);
            long movedRound = 0L;
            for (int i = 0; i < n && totalBudget > 0L; i++) {
                if (totalWant[i] <= 0L || fluids[i] == null) continue;
                long give = Math.min(totalWant[i], Math.min(share, totalBudget));
                long moved = drainAcrossTanks(activeTanks, budgets, storage, fluids[i], give);
                if (moved <= 0L) {
                    totalWant[i] = 0L;
                    continue;
                }
                movedRound += moved;
                totalBudget -= moved;
                totalWant[i] -= moved;
                stock[i] -= moved;

                DisposalRule r = g.disposalRules.get(i);
                if (r.drainToZero) {
                    if (stock[i] <= 0L) {
                        r.drainToZero = false;
                        dirty = true;
                    }
                } else if (r.drainOrder > 0L && manualWant[i] > 0L) {
                    long applied = Math.min(moved, r.drainOrder);
                    r.drainOrder = Math.max(0L, r.drainOrder - applied);
                    manualWant[i] = Math.max(0L, manualWant[i] - applied);
                    dirty = true;
                }
            }
            if (movedRound <= 0L) break;
        }
        return dirty;
    }
    private void settle(Group g, Member m, TileFactoryGatewaySA t, int l, IStorageGrid storage) {
        Lot lot = m.lots[l];
        FactoryMEJobsSC j = jobs(t);
        int local=l-m.offset;
        if (!lot.id.equals(j.ticket(local))) {
            if (j.closedAmount(local, lot.id) == lot.goal) {
                if (lot.cpu)
                    g.orders[l] = Math.max(0, g.orders[l] - (lot.goal - lot.sent));
                m.lots[l] = null;
                FactoryGroupsSA.get().markDirty();
            } else if (lot.sent == 0 && j.ticket(local).isEmpty()) {
                j.begin(m.key, local, lot.id, lot.goal);
            }
            return;
        }
        if (lot.sent > j.delivered(local) && !j.acknowledge(local, lot.id, lot.sent))
            return;
        int old = lot.sent;
        lot.sent = j.delivered(local);
        t.feedLot(local, lot.goal - j.produced(local), storage);
        {
            int accepted =
                deliver(storage,l,j.produced(local)-lot.sent,lot.cpu);
            if (accepted > 0) {
                lot.sent += accepted;
                j.acknowledge(local, lot.id, lot.sent);
            }
        }
        if (lot.cpu)
            g.orders[l] = Math.max(0, g.orders[l] - (lot.sent - old));
        if (lot.sent == lot.goal && j.close(local, lot.id))
            m.lots[l] = null;
        if (old != lot.sent || m.lots[l] == null)
            FactoryGroupsSA.get().markDirty();
    }
    private void allocate(Group g, int l, int needed, boolean cpu) {
        int count = g.members.size();
        if (count == 0 || needed <= 0)
            return;
        int start = g.cursor % count;
        for (int pass = 0; pass < 2 && needed > 0; pass++)
            for (int i = 0; i < count && needed > 0; i++) {
                int index = (start + i) % count;
                Member m = g.members.get(index);
                if (m.detach || m.lots[l] != null || l<m.offset || l>=m.offset+m.lines)
                    continue;
                TileFactoryGatewaySA t = reachable(m);
                int local = l - m.offset;
                if (t == null || !t.canOfferLine(local))
                    continue;
                int state = jobs(t).state(local);
                int lack = jobs(t).lack(local);
                boolean waiting = (state >= TileEntityFactoryAdvSC.L_STOPPED && state <= TileEntityFactoryAdvSC.L_LYE) || lack >= 0;
                if (waiting != (pass == 1))
                    continue;
                Lot lot = new Lot(FactoryGroupsSA.id(), Math.min(10*unit(l), needed), cpu);
                if (jobs(t).begin(m.key, local, lot.id, lot.goal)) {
                    m.lots[l] = lot;
                    needed -= lot.goal;
                    g.cursor = (index + 1) % count;
                    FactoryGroupsSA.get().markDirty();
                }
            }
    }
    @Override
    public void onBreak() {
        Group g = group();
        g.broken = true;
        FactoryGroupsSA.get().markDirty();
        super.onBreak();
    }

    public NBTTagCompound snapshot(int page) {
        return snapshot(page, -1);
    }

    public NBTTagCompound snapshot(int page, int section) {
        Group g = group();
        NBTTagCompound n = new NBTTagCompound();
        n.setBoolean("leader", g.leader);
        n.setBoolean("online", online());
        n.setBoolean("conflict", leaders().size() > 1);
        n.setIntArray("stock", java.util.Arrays.copyOf(meHas, LINES));
        n.setIntArray("keep", g.keep.clone());
        n.setIntArray("orders", g.orders.clone());
        int[] assigned = new int[LINES], available = new int[LINES];
        for (Member m : g.members) {
            TileFactoryGatewaySA t = reachable(m);
            for (int l = 0; l < LINES; l++)
                if (t != null && !m.detach && l>=m.offset && l<m.offset+m.lines && t.canOfferLine(l-m.offset))
                    available[l]++;
        }
        for (int l = 0; l < LINES; l++) assigned[l] = g.assigned(l, true) + g.assigned(l, false);
        n.setIntArray("assigned", assigned);
        n.setIntArray("available", available);
        for (Group rival : mergeCandidates(g)) {
            n.setString("other", rival.id);
            n.setString("otherPos", rival.x + ", " + rival.y + ", " + rival.z);
            n.setIntArray("otherKeep", rival.keep.clone());
            break;
        }
        n.setInteger("count", g.members.size());
        int[] counts = new int[5];
        List<Member> visible = new ArrayList<Member>();
        int[] lengths = new int[5];
        for (Member m : g.members) {
            int family = m.offset == CHEMISTRY ? 1 : m.offset == ELECTRONICS ? 2 : 0;
            counts[family]++;
            lengths[family] = Math.max(lengths[family], m.lines);
        }
        counts[3] = g.disposals.size();
        lengths[3] = g.disposalRules.size();
        counts[4] = g.bridges.size();
        lengths[4] = g.bridges.size();
        if (section >= 0 && (section >= 5 || counts[section] == 0)) {
            section = 0;
            while (section < 4 && counts[section] == 0) section++;
        }
        if (section == 4) {
            n.setIntArray("families", counts);
            n.setInteger("section", 4);
            n.setInteger("start", 0);
            n.setInteger("length", g.bridges.size());
            n.setInteger("count", g.bridges.size());
            n.setInteger("visible", g.bridges.size());
            page = Math.max(0, Math.min(page, Math.max(0, (g.bridges.size() - 1) / 4)));
            n.setInteger("page", page);
            for (int i = 0; i < 4 && page * 4 + i < g.bridges.size(); i++) {
                BridgeMember b = g.bridges.get(page * 4 + i);
                TileFactoryGatewaySA t = reachableBridge(b);
                NBTTagCompound row = t == null ? new NBTTagCompound() : t.bridgeSnapshot();
                row.setString("id", b.key);
                row.setString("name", b.name);
                row.setBoolean("online", t != null && t.online());
                row.setString("pos", b.dim + " / " + b.x + ", " + b.y + ", " + b.z);
                n.setTag("row" + i, row);
            }
            return n;
        }
        if (section == 3) {
            IStorageGrid storage = grid() == null ? null : (IStorageGrid) grid().getCache(IStorageGrid.class);
            int onlineTanks = 0;
            for (DisposalTank d : g.disposals) {
                if (reachableDisposal(d) != null) onlineTanks++;
            }
            n.setIntArray("families", counts);
            n.setInteger("section", 3);
            n.setInteger("start", 0);
            n.setInteger("length", g.disposalRules.size());
            n.setInteger("count", g.disposals.size());
            n.setInteger("visible", g.disposals.size());
            page = Math.max(0, Math.min(page, Math.max(0, (g.disposals.size() - 1) / 4)));
            n.setInteger("page", page);
            n.setBoolean("disposalEnabled", g.disposalEnabled);
            n.setBoolean("disposalEven", g.disposalEven);
            n.setInteger("disposalOnline", onlineTanks);
            n.setInteger("disposalRate", onlineTanks * TileDisposalTankSA.RATE_PER_SECOND);

            NBTTagList ruleTags = new NBTTagList();
            for (DisposalRule r : g.disposalRules) {
                NBTTagCompound rt = new NBTTagCompound();
                rt.setString("fluid", r.fluid);
                rt.setLong("stock", fluidStockMb(storage, r.fluid));
                rt.setInteger("max", r.maxBuckets);
                rt.setBoolean("auto", r.autoEnabled);
                rt.setLong("drain", r.drainOrder);
                rt.setBoolean("zero", r.drainToZero);
                rt.setInteger("keepFloor", keepFloorBuckets(g, r.fluid));
                ruleTags.appendTag(rt);
            }
            n.setTag("dRules", ruleTags);

            NBTTagList meFluidTags = new NBTTagList();
            if (storage != null && storage.getFluidInventory() != null) {
                for (IAEFluidStack fs : storage.getFluidInventory().getStorageList()) {
                    if (fs != null && fs.getFluid() != null && fs.getStackSize() > 0) {
                        NBTTagCompound ft = new NBTTagCompound();
                        ft.setString("f", fs.getFluid().getName());
                        ft.setLong("amt", fs.getStackSize());
                        meFluidTags.appendTag(ft);
                    }
                }
            }
            n.setTag("meFluids", meFluidTags);

            for (int i = 0; i < 4 && page * 4 + i < g.disposals.size(); i++) {
                DisposalTank d = g.disposals.get(page * 4 + i);
                TileDisposalTankSA t = reachableDisposal(d);
                NBTTagCompound row = new NBTTagCompound();
                row.setString("id", d.key);
                row.setString("name", d.name);
                row.setBoolean("online", t != null);
                row.setString("pos", d.dim + " / " + d.x + ", " + d.y + ", " + d.z);
                row.setBoolean("detach", d.detach);
                row.setInteger("rate", t == null ? 0 : t.lastRatePerSecond());
                row.setString("lastFluid", t == null ? "" : t.lastFluid());
                n.setTag("row" + i, row);
            }
            return n;
        }
        int offset = section == 1 ? CHEMISTRY : section == 2 ? ELECTRONICS : 0;
        for (Member m : g.members)
            if (section < 0 || m.offset == offset) visible.add(m);
        page = Math.max(0, Math.min(page, Math.max(0, (visible.size()-1)/4)));
        n.setIntArray("families", counts);
        n.setInteger("section", section);
        n.setInteger("start", offset);
        n.setInteger("length", section < 0 ? LINES : lengths[section]);
        n.setInteger("visible", visible.size());
        n.setInteger("page", page);
        for (int i = 0; i < 4 && page * 4 + i < visible.size(); i++) {
            Member m = visible.get(page * 4 + i);
            TileFactoryGatewaySA t = reachable(m);
            NBTTagCompound row = new NBTTagCompound();
            row.setString("id", m.key);
            row.setString("name", m.name);
            row.setBoolean("online", t != null);
            row.setString("pos", m.dim + " / " + m.x + ", " + m.y + ", " + m.z);
            row.setBoolean("detach", m.detach);
            row.setInteger("offset",m.offset);
            row.setInteger("lines",m.lines);
            for (int iLine=0;iLine<m.lines;iLine++) {
                int l=m.offset+iLine;
                int missing=t==null ? -1 : jobs(t).missingMachine(iLine);
                row.setInteger("missing"+l,missing);
                row.setInteger("state"+l,t==null ? -1 : jobs(t).state(iLine));
                row.setInteger("lack"+l,t==null ? -1 : jobs(t).lack(iLine));
                row.setInteger("tcraft"+l,t==null ? 0 : t.toolCraftingForLine(iLine));
                if (missing>=0 && m.offset!=0) {
                    com.sc.machine.MachineType type=((TileEntityFactorySC)t.plant()).kind(missing);
                    row.setString("machine"+l,new ItemStack(com.sc.block.BlockMachineSC.blockFor(type),1,
                        com.sc.block.BlockMachineSC.metaFor(type)).getUnlocalizedName());
                }
            }
            n.setTag("row" + i, row);
        }
        return n;
    }
    public void adjust(int l, int step) {
        if (active() && l >= 0 && l < LINES) {
            Group g = group();
            g.keep[l] = Math.max(0, Math.min(100000, g.keep[l] + step));
            FactoryGroupsSA.get().markDirty();
        }
    }
    public void renameMember(String id, String name) {
        if (!active()) return;
        Group g = group();
        for (Member m : g.members) {
            if (m.key.equals(id)) {
                m.name = name;
                FactoryGroupsSA.get().markDirty();
                return;
            }
        }
        for (DisposalTank d : g.disposals) {
            if (d.key.equals(id)) {
                d.name = name;
                FactoryGroupsSA.get().markDirty();
                return;
            }
        }
        for (BridgeMember b : g.bridges) {
            if (b.key.equals(id)) {
                b.name = name;
                FactoryGroupsSA.get().markDirty();
                return;
            }
        }
    }

    public void toggleDisposalEnabled() {
        if (!active()) return;
        Group g = group();
        g.disposalEnabled = !g.disposalEnabled;
        FactoryGroupsSA.get().markDirty();
    }

    public void toggleDisposalMode() {
        if (!active()) return;
        Group g = group();
        g.disposalEven = !g.disposalEven;
        FactoryGroupsSA.get().markDirty();
    }

    public void addDisposalRule(String fluidName) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        if (FluidRegistry.getFluid(fluidName) == null) return;
        Group g = group();
        if (g.ruleFor(fluidName) == null) {
            g.disposalRules.add(new DisposalRule(fluidName));
            FactoryGroupsSA.get().markDirty();
        }
    }

    public void removeDisposalRule(String fluidName) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        for (int i = g.disposalRules.size() - 1; i >= 0; i--) {
            if (fluidName.equals(g.disposalRules.get(i).fluid)) {
                g.disposalRules.remove(i);
                FactoryGroupsSA.get().markDirty();
                return;
            }
        }
    }

    public void adjustDisposalMax(String fluidName, int stepBuckets) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r == null) return;
        r.maxBuckets = Math.max(0, Math.min(1000000, r.maxBuckets + stepBuckets));
        if (r.maxBuckets == 0) {
            r.autoEnabled = false;
        }
        FactoryGroupsSA.get().markDirty();
    }

    public void setDisposalMax(String fluidName, int maxBuckets, boolean enableAuto) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r == null) return;
        r.maxBuckets = Math.max(0, Math.min(1000000, maxBuckets));
        r.autoEnabled = r.maxBuckets > 0 && enableAuto;
        FactoryGroupsSA.get().markDirty();
    }

    public void toggleDisposalAuto(String fluidName) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r == null || r.maxBuckets <= 0) return;
        r.autoEnabled = !r.autoEnabled;
        FactoryGroupsSA.get().markDirty();
    }

    public void setDisposalAuto(String fluidName, boolean enabled) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r == null) return;
        r.autoEnabled = r.maxBuckets > 0 && enabled;
        FactoryGroupsSA.get().markDirty();
    }

    public void startDisposalDrain(String fluidName, long amountMb, boolean toZero) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        if (FluidRegistry.getFluid(fluidName) == null) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r == null) {
            r = new DisposalRule(fluidName);
            g.disposalRules.add(r);
        }
        if (toZero) {
            r.drainToZero = true;
            r.drainOrder = 0L;
        } else {
            r.drainToZero = false;
            r.drainOrder = Math.max(0L, Math.min(1000000000L, amountMb));
        }
        FactoryGroupsSA.get().markDirty();
    }

    public void stopDisposalDrain(String fluidName) {
        if (!active() || fluidName == null || fluidName.isEmpty()) return;
        Group g = group();
        DisposalRule r = g.ruleFor(fluidName);
        if (r != null) {
            r.drainToZero = false;
            r.drainOrder = 0L;
            FactoryGroupsSA.get().markDirty();
        }
    }
    private List<Group> mergeCandidates(Group g) {
        List<Group> result = new ArrayList<Group>();
        if (!online())
            return result;
        for (Group rival : leaders())
            if (g.leader && rival != g)
                result.add(rival);
        if (result.isEmpty() && (g.leader || leaders().isEmpty())) {
            for (Group owner : FactoryGroupsSA.get().groups.values())
                if (owner.broken && owner.leader) {
                    boolean found = false;
                    for (Member m : owner.members)
                        if (reachable(m) != null) {
                            found = true;
                            break;
                        }
                    if (!found) {
                        for (DisposalTank d : owner.disposals)
                            if (reachableDisposal(d) != null) {
                                found = true;
                                break;
                            }
                    }
                    if (!found) {
                        for (BridgeMember b : owner.bridges)
                            if (reachableBridge(b) != null) {
                                found = true;
                                break;
                            }
                    }
                    if (found) result.add(owner);
                }
        }
        return result;
    }
    public boolean merge(String other, int mask, EntityPlayer p) {
        Group g = group(), source = FactoryGroupsSA.get().groups.get(other);
        if (!online() || !canConfigure(this, p) || source == null || source == g || !mergeCandidates(g).contains(source))
            return false;
        for (Member m : source.members) {
            TileFactoryGatewaySA t = reachable(m);
            if (t != null && !canConfigure(t, p))
                return false;
        }
        if (!source.broken) {
            TileFactoryGatewaySA remote = at(source.dim, source.x, source.y, source.z);
            if (!leaders().contains(source) || remote == null || !canConfigure(remote, p))
                return false;
        }
        for (int l = 0; l < LINES; l++) {
            if ((mask & 1 << l) != 0)
                g.keep[l] = source.keep[l];
            g.orders[l] += source.orders[l];
            source.orders[l] = source.keep[l] = 0;
        }
        g.members.addAll(source.members);
        source.members.clear();
        for (DisposalTank d : source.disposals) {
            if (FactoryGroupsSA.get().forDisposal(d.key) == source) {
                g.disposals.add(d);
            }
        }
        source.disposals.clear();
        for (BridgeMember b : source.bridges) {
            if (FactoryGroupsSA.get().forBridge(b.key) == source) {
                g.bridges.add(b);
            }
        }
        source.bridges.clear();
        for (DisposalRule r : source.disposalRules) {
            if (g.ruleFor(r.fluid) == null) {
                g.disposalRules.add(r);
            }
        }
        source.disposalRules.clear();
        g.leader = true;
        source.leader = false;
        FactoryGroupsSA.get().markDirty();
        patternsChanged = true;
        return true;
    }
    public void detach(String id) {
        if (active()) {
            Group g = group();
            for (int i = 0; i < g.members.size(); i++) {
                Member m = g.members.get(i);
                if (m.key.equals(id)) {
                    TileFactoryGatewaySA t = reachable(m);
                    if (t == null) {
                        // Offline or broken gateway: remove stale entry immediately so it never gets stuck in "Detaching"
                        g.members.remove(i);
                        patternsChanged = true;
                        FactoryGroupsSA.get().markDirty();
                        return;
                    }
                    if (m.detach) {
                        // Second click on an already-detaching online gateway: force-cancel its active lots and detach now
                        FactoryMEJobsSC j = jobs(t);
                        for (int l = 0; l < LINES; l++) {
                            if (m.lots[l] != null) {
                                try {
                                    j.cancel(m.key, l - m.offset, m.lots[l].id);
                                } catch (NoSuchMethodError ignored) {
                                }
                                m.lots[l] = null;
                            }
                        }
                        if (j.release(m.key)) {
                            t.grouped(false);
                            g.members.remove(i);
                            patternsChanged = true;
                        }
                    } else {
                        m.detach = true;
                    }
                    FactoryGroupsSA.get().markDirty();
                    return;
                }
            }
            for (int i = 0; i < g.disposals.size(); i++) {
                DisposalTank d = g.disposals.get(i);
                if (d.key.equals(id)) {
                    g.disposals.remove(i);
                    FactoryGroupsSA.get().markDirty();
                    return;
                }
            }
            for (int i = 0; i < g.bridges.size(); i++) {
                BridgeMember b = g.bridges.get(i);
                if (b.key.equals(id)) {
                    TileFactoryGatewaySA t = reachableBridge(b);
                    if (t != null) {
                        t.grouped(false);
                    }
                    g.bridges.remove(i);
                    FactoryGroupsSA.get().markDirty();
                    return;
                }
            }
        }
    }
}
