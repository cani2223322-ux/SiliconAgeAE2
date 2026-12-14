package com.saae.tile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.common.DimensionManager;

/** Shared between dimensions; unloading a tile never releases its outstanding assignments. */
public class FactoryGroupsSA extends WorldSavedData {
    static final String KEY = "saaeFactoryGroups";
    public static final int LINES = 32;
    final Map<String, Group> groups = new LinkedHashMap<String, Group>();

    public FactoryGroupsSA(String key) {
        super(key);
    }
    static String id() {
        return UUID.randomUUID().toString();
    }
    static FactoryGroupsSA get() {
        World w = DimensionManager.getWorld(0);
        FactoryGroupsSA data = (FactoryGroupsSA) w.mapStorage.loadData(FactoryGroupsSA.class, KEY);
        if (data == null) {
            data = new FactoryGroupsSA(KEY);
            w.mapStorage.setData(KEY, data);
            data.markDirty();
        }
        return data;
    }
    static final class Lot {
        String id;
        int goal, sent;
        boolean cpu;
        Lot(String id, int goal, boolean cpu) {
            this.id = id;
            this.goal = goal;
            this.cpu = cpu;
        }
        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("id", id);
            n.setInteger("goal", goal);
            n.setInteger("sent", sent);
            n.setBoolean("cpu", cpu);
            return n;
        }
    }
    static final class Member {
        String key, plant, name = "";
        int dim, x, y, z, offset, lines = 4;
        boolean detach;
        final Lot[] lots = new Lot[LINES];
        boolean idle() {
            for (Lot lot : lots)
                if (lot != null)
                    return false;
            return true;
        }
        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("key", key);
            n.setString("name", name);
            n.setString("plant", plant); n.setInteger("offset",offset); n.setInteger("lines",lines);
            n.setInteger("dim", dim);
            n.setInteger("x", x);
            n.setInteger("y", y);
            n.setInteger("z", z);
            n.setBoolean("detach", detach);
            for (int l = 0; l < LINES; l++)
                if (lots[l] != null)
                    n.setTag("lot" + l, lots[l].save());
            return n;
        }
        static Member load(NBTTagCompound n) {
            Member m = new Member();
            m.key = n.getString("key");
            m.name = n.getString("name");
            m.plant = n.getString("plant"); m.offset=n.getInteger("offset"); m.lines=n.hasKey("lines") ? n.getInteger("lines") : 4;
            m.dim = n.getInteger("dim");
            m.x = n.getInteger("x");
            m.y = n.getInteger("y");
            m.z = n.getInteger("z");
            m.detach = n.getBoolean("detach");
            for (int l = 0; l < LINES; l++)
                if (n.hasKey("lot" + l)) {
                    NBTTagCompound t = n.getCompoundTag("lot" + l);
                    Lot lot = new Lot(t.getString("id"), t.getInteger("goal"), t.getBoolean("cpu"));
                    lot.sent = t.getInteger("sent");
                    m.lots[l] = lot;
                }
            return m;
        }
    }
    static final class DisposalTank {
        String key, name = "";
        int dim, x, y, z;
        boolean detach;

        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("key", key);
            n.setString("name", name);
            n.setInteger("dim", dim);
            n.setInteger("x", x);
            n.setInteger("y", y);
            n.setInteger("z", z);
            n.setBoolean("detach", detach);
            return n;
        }

        static DisposalTank load(NBTTagCompound n) {
            DisposalTank d = new DisposalTank();
            d.key = n.getString("key");
            d.name = n.getString("name");
            d.dim = n.getInteger("dim");
            d.x = n.getInteger("x");
            d.y = n.getInteger("y");
            d.z = n.getInteger("z");
            d.detach = n.getBoolean("detach");
            return d;
        }
    }

    static final class BridgeMember {
        String key, name = "";
        int dim, x, y, z;

        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("key", key);
            n.setString("name", name);
            n.setInteger("dim", dim);
            n.setInteger("x", x);
            n.setInteger("y", y);
            n.setInteger("z", z);
            return n;
        }

        static BridgeMember load(NBTTagCompound n) {
            BridgeMember b = new BridgeMember();
            b.key = n.getString("key");
            b.name = n.getString("name");
            b.dim = n.getInteger("dim");
            b.x = n.getInteger("x");
            b.y = n.getInteger("y");
            b.z = n.getInteger("z");
            return b;
        }
    }

    static final class DisposalRule {
        String fluid = "";
        int maxBuckets;
        boolean autoEnabled;
        long drainOrder;
        boolean drainToZero;

        DisposalRule(String fluid) {
            this.fluid = fluid == null ? "" : fluid;
        }

        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("fluid", fluid);
            n.setInteger("max", maxBuckets);
            n.setBoolean("auto", autoEnabled);
            n.setLong("drain", drainOrder);
            n.setBoolean("zero", drainToZero);
            return n;
        }

        static DisposalRule load(NBTTagCompound n) {
            DisposalRule r = new DisposalRule(n.getString("fluid"));
            r.maxBuckets = Math.max(0, Math.min(1000000, n.getInteger("max")));
            r.autoEnabled = n.hasKey("auto") ? n.getBoolean("auto") : (r.maxBuckets > 0);
            r.drainOrder = Math.max(0L, n.getLong("drain"));
            r.drainToZero = n.getBoolean("zero");
            return r;
        }
    }

    static final class Group {
        String id;
        boolean leader, broken;
        int dim, x, y, z, cursor;
        final int[] keep = new int[LINES], orders = new int[LINES];
        final List<Member> members = new ArrayList<Member>();
        boolean disposalEnabled = true;
        boolean disposalEven = true;
        final List<DisposalTank> disposals = new ArrayList<DisposalTank>();
        final List<DisposalRule> disposalRules = new ArrayList<DisposalRule>();
        final List<BridgeMember> bridges = new ArrayList<BridgeMember>();

        DisposalRule ruleFor(String fluid) {
            if (fluid == null || fluid.isEmpty()) {
                return null;
            }
            for (DisposalRule r : disposalRules) {
                if (fluid.equals(r.fluid)) {
                    return r;
                }
            }
            return null;
        }
        int assigned(int l, boolean cpu) {
            int n = 0;
            for (Member m : members) {
                Lot lot = m.lots[l];
                if (lot != null && lot.cpu == cpu)
                    n += lot.goal - lot.sent;
            }
            return n;
        }
        NBTTagCompound save() {
            NBTTagCompound n = new NBTTagCompound();
            n.setString("id", id);
            n.setBoolean("leader", leader);
            n.setBoolean("broken", broken);
            n.setInteger("d", dim);
            n.setInteger("x", x);
            n.setInteger("y", y);
            n.setInteger("z", z);
            n.setIntArray("keep", keep.clone());
            n.setIntArray("orders", orders.clone());
            NBTTagList list = new NBTTagList();
            for (Member m : members) list.appendTag(m.save());
            n.setTag("members", list);
            n.setBoolean("disposalEnabled", disposalEnabled);
            n.setBoolean("disposalEven", disposalEven);
            NBTTagList dList = new NBTTagList();
            for (DisposalTank d : disposals) dList.appendTag(d.save());
            n.setTag("disposals", dList);
            NBTTagList rList = new NBTTagList();
            for (DisposalRule r : disposalRules) rList.appendTag(r.save());
            n.setTag("dRules", rList);
            NBTTagList bList = new NBTTagList();
            for (BridgeMember b : bridges) bList.appendTag(b.save());
            n.setTag("bridges", bList);
            return n;
        }
        static Group load(NBTTagCompound n) {
            Group g = new Group();
            g.id = n.getString("id");
            g.leader = n.getBoolean("leader");
            g.broken = n.getBoolean("broken");
            g.dim = n.getInteger("d");
            g.x = n.getInteger("x");
            g.y = n.getInteger("y");
            g.z = n.getInteger("z");
            int[] k = n.getIntArray("keep"), o = n.getIntArray("orders");
            System.arraycopy(k, 0, g.keep, 0, Math.min(LINES, k.length));
            System.arraycopy(o, 0, g.orders, 0, Math.min(LINES, o.length));
            NBTTagList list = n.getTagList("members", 10);
            for (int i = 0; i < list.tagCount(); i++) g.members.add(Member.load(list.getCompoundTagAt(i)));
            g.disposalEnabled = !n.hasKey("disposalEnabled") || n.getBoolean("disposalEnabled");
            g.disposalEven = !n.hasKey("disposalEven") || n.getBoolean("disposalEven");
            if (n.hasKey("disposals")) {
                NBTTagList dList = n.getTagList("disposals", 10);
                for (int i = 0; i < dList.tagCount(); i++) g.disposals.add(DisposalTank.load(dList.getCompoundTagAt(i)));
            }
            if (n.hasKey("dRules")) {
                NBTTagList rList = n.getTagList("dRules", 10);
                for (int i = 0; i < rList.tagCount(); i++) g.disposalRules.add(DisposalRule.load(rList.getCompoundTagAt(i)));
            }
            if (n.hasKey("bridges")) {
                NBTTagList bList = n.getTagList("bridges", 10);
                for (int i = 0; i < bList.tagCount(); i++) g.bridges.add(BridgeMember.load(bList.getCompoundTagAt(i)));
            }
            return g;
        }
    }
    Group forMember(String key) {
        if (!key.isEmpty())
            for (Group g : groups.values())
                for (Member m : g.members)
                    if (m.key.equals(key))
                        return g;
        return null;
    }
    Group forDisposal(String key) {
        if (key != null && !key.isEmpty())
            for (Group g : groups.values())
                for (DisposalTank d : g.disposals)
                    if (key.equals(d.key))
                        return g;
        return null;
    }
    Group forBridge(String key) {
        if (key != null && !key.isEmpty())
            for (Group g : groups.values())
                for (BridgeMember b : g.bridges)
                    if (key.equals(b.key))
                        return g;
        return null;
    }
    @Override
    public void readFromNBT(NBTTagCompound n) {
        groups.clear();
        NBTTagList l = n.getTagList("groups", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            Group g = Group.load(l.getCompoundTagAt(i));
            groups.put(g.id, g);
        }
    }
    @Override
    public void writeToNBT(NBTTagCompound n) {
        NBTTagList l = new NBTTagList();
        for (Group g : groups.values()) l.appendTag(g.save());
        n.setTag("groups", l);
    }
}
