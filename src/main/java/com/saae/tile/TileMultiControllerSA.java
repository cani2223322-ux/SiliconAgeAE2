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
import com.sc.util.Material;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

public class TileMultiControllerSA extends TileFactoryGatewaySA {
    private static final Material[] PRODUCTS = {Material.MAGNESIUM, Material.ALUMINIUM, Material.STEEL, Material.TITANIUM};
    private int advertised = -1;
    public ItemStack product(int line) {
        return ModItems.ingot.stackOf(PRODUCTS[line]);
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
        return advertised > 0 && active();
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
        if (t == null || !t.online() || t.getActionableNode().getGrid() != grid() || !m.key.equals(t.gatewayId())
            || !(t.plant() instanceof TileEntityFactoryAdvSC))
            return null;
        FactoryMEJobsSC jobs = jobs(t);
        return m.plant.equals(jobs.identity()) && m.key.equals(jobs.member()) ? t : null;
    }
    private static boolean hasJobApi() {
        try {
            Class.forName("com.sc.tileentity.FactoryMEJobsSC");
            return true;
        } catch (ClassNotFoundException olderCore) {
            return false;
        }
    }
    private static FactoryMEJobsSC jobs(TileFactoryGatewaySA g) {
        return FactoryMEJobsSC.of((TileEntityFactoryAdvSC) g.plant());
    }
    public String bind(TileFactoryGatewaySA t, EntityPlayer p) {
        if (!canConfigure(this, p) || !canConfigure(t, p))
            return "permission";
        if (!online() || !t.online() || grid() != t.getActionableNode().getGrid())
            return "network";
        if (!active())
            return "passive";
        if (!(t.plant() instanceof TileEntityFactoryAdvSC))
            return "unsupported";
        if (!hasJobApi())
            return "upgrade";
        if (t.hasLocalOrders())
            return "busy";
        FactoryGroupsSA d = FactoryGroupsSA.get();
        if (d.forMember(t.gatewayId()) != null || !jobs(t).bind(t.gatewayId()))
            return "bound";
        Member m = new Member();
        m.key = t.gatewayId();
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
                for (int l = 0; l < 4; l++)
                    if (jobs(t).missingMachine(l) < 0)
                        result |= 1 << l;
        }
        return result;
    }
    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        if (!online() || !active())
            return;
        int available = mask(group());
        for (int l = 0; l < 4; l++)
            if ((available & 1 << l) != 0)
                helper.addCraftingOption(this, itemOption(product(l)));
    }
    @Override
    public boolean pushPattern(ICraftingPatternDetails pattern, InventoryCrafting table) {
        if (!(pattern instanceof FluidPatternDetails) || !active())
            return false;
        FluidPatternData data = ((FluidPatternDetails) pattern).data;
        if (!data.isFactoryItem() || data.outputs.size() != 1)
            return false;
        Group g = group();
        for (int l = 0; l < 4; l++)
            if (product(l).isItemEqual(data.outputs.get(0)) && (mask(g) & 1 << l) != 0 && g.orders[l] < 1000000) {
                g.orders[l]++;
                FactoryGroupsSA.get().markDirty();
                return true;
            }
        return false;
    }
    @Override
    protected void networkTick() {
        if (grid() == null || !online())
            return;
        Group g = group();
        boolean run = active();
        int flags = run ? mask(g) : 0;
        if (flags != advertised || patternsChanged) {
            advertised = flags;
            patternsChanged = false;
            grid().postEvent(new MENetworkCraftingPatternChange(this, getActionableNode()));
            grid().postEvent(new MENetworkCellArrayUpdate());
        }
        if (!run)
            return;
        IStorageGrid storage = grid().getCache(IStorageGrid.class);
        for (Member m : new ArrayList<Member>(g.members)) {
            TileFactoryGatewaySA t = reachable(m);
            if (t == null)
                continue;
            for (int l = 0; l < 4; l++)
                if (m.lots[l] != null)
                    settle(g, m, t, l, storage);
            if (m.detach && m.idle() && jobs(t).release(m.key)) {
                t.grouped(false);
                g.members.remove(m);
                FactoryGroupsSA.get().markDirty();
            }
        }
        for (int l = 0; l < 4; l++) {
            IAEItemStack item = storage.getItemInventory().getStorageList().findPrecise(
                AEApi.instance().storage().createItemStack(product(l)));
            meHas[l] = item == null ? 0 : (int) Math.min(Integer.MAX_VALUE, item.getStackSize());
            if ((flags & 1 << l) == 0)
                continue;
            allocate(g, l, g.orders[l] - g.assigned(l, true), true);
            allocate(g, l, g.keep[l] - meHas[l] - g.assigned(l, false), false);
        }
    }
    private void settle(Group g, Member m, TileFactoryGatewaySA t, int l, IStorageGrid storage) {
        Lot lot = m.lots[l];
        FactoryMEJobsSC j = jobs(t);
        if (!lot.id.equals(j.ticket(l))) {
            if (j.closedAmount(l, lot.id) == lot.goal) {
                if (lot.cpu)
                    g.orders[l] = Math.max(0, g.orders[l] - (lot.goal - lot.sent));
                m.lots[l] = null;
                FactoryGroupsSA.get().markDirty();
            } else if (lot.sent == 0 && j.ticket(l).isEmpty()) {
                j.begin(m.key, l, lot.id, lot.goal);
            }
            return;
        }
        if (lot.sent > j.delivered(l) && !j.acknowledge(l, lot.id, lot.sent))
            return;
        int old = lot.sent;
        lot.sent = j.delivered(l);
        t.feedLot(l, lot.goal - j.produced(l), storage);
        {
            int accepted =
                putItems(storage.getItemInventory(), product(l), j.produced(l) - lot.sent, new MachineSource(this));
            if (accepted > 0) {
                lot.sent += accepted;
                j.acknowledge(l, lot.id, lot.sent);
            }
        }
        if (lot.cpu)
            g.orders[l] = Math.max(0, g.orders[l] - (lot.sent - old));
        if (lot.sent == lot.goal && j.close(l, lot.id))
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
                if (m.detach || m.lots[l] != null)
                    continue;
                TileFactoryGatewaySA t = reachable(m);
                if (t == null || jobs(t).missingMachine(l) >= 0)
                    continue;
                int state = jobs(t).state(l);
                boolean waiting = state >= TileEntityFactoryAdvSC.L_STOPPED && state <= TileEntityFactoryAdvSC.L_LYE;
                if (waiting != (pass == 1))
                    continue;
                Lot lot = new Lot(FactoryGroupsSA.id(), Math.min(10, needed), cpu);
                if (jobs(t).begin(m.key, l, lot.id, lot.goal)) {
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
        Group g = group();
        NBTTagCompound n = new NBTTagCompound();
        n.setBoolean("leader", g.leader);
        n.setBoolean("online", online());
        n.setBoolean("conflict", leaders().size() > 1);
        n.setIntArray("stock", java.util.Arrays.copyOf(meHas, 4));
        n.setIntArray("keep", g.keep.clone());
        n.setIntArray("orders", g.orders.clone());
        int[] assigned = new int[4], available = new int[4];
        for (Member m : g.members) {
            TileFactoryGatewaySA t = reachable(m);
            for (int l = 0; l < 4; l++)
                if (t != null && !m.detach && jobs(t).missingMachine(l) < 0)
                    available[l]++;
        }
        for (int l = 0; l < 4; l++) assigned[l] = g.assigned(l, true) + g.assigned(l, false);
        n.setIntArray("assigned", assigned);
        n.setIntArray("available", available);
        for (Group rival : mergeCandidates(g)) {
            n.setString("other", rival.id);
            n.setString("otherPos", rival.x + ", " + rival.y + ", " + rival.z);
            n.setIntArray("otherKeep", rival.keep.clone());
            break;
        }
        n.setInteger("count", g.members.size());
        for (int i = 0; i < 4 && page * 4 + i < g.members.size(); i++) {
            Member m = g.members.get(page * 4 + i);
            TileFactoryGatewaySA t = reachable(m);
            NBTTagCompound row = new NBTTagCompound();
            row.setString("id", m.key);
            row.setBoolean("online", t != null);
            row.setString("pos", m.dim + " / " + m.x + ", " + m.y + ", " + m.z);
            row.setBoolean("detach", m.detach);
            for (int l = 0; l < 4; l++) {
                row.setInteger("missing" + l, t == null ? -1 : jobs(t).missingMachine(l));
                row.setInteger("state" + l, t == null ? -1 : jobs(t).state(l));
            }
            n.setTag("row" + i, row);
        }
        return n;
    }
    public void adjust(int l, int step) {
        if (active() && l >= 0 && l < 4) {
            Group g = group();
            g.keep[l] = Math.max(0, Math.min(MAX_KEEP, g.keep[l] + step));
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
                    for (Member m : owner.members)
                        if (reachable(m) != null) {
                            result.add(owner);
                            break;
                        }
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
        for (int l = 0; l < 4; l++) {
            if ((mask & 1 << l) != 0)
                g.keep[l] = source.keep[l];
            g.orders[l] += source.orders[l];
            source.orders[l] = source.keep[l] = 0;
        }
        g.members.addAll(source.members);
        source.members.clear();
        g.leader = true;
        source.leader = false;
        FactoryGroupsSA.get().markDirty();
        patternsChanged = true;
        return true;
    }
    public void detach(String id) {
        if (active())
            for (Member m : group().members)
                if (m.key.equals(id)) {
                    m.detach = true;
                    FactoryGroupsSA.get().markDirty();
                }
    }
}
