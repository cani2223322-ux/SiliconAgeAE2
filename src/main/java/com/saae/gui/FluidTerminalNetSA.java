package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

/**
 * Network channel for the ME Fluid Terminal (fluid list sync, settings, container clicks, autocraft planning & CPUs).
 */
public final class FluidTerminalNetSA {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.fterm");
    private static boolean registered;

    public static final int ACT_SELECT = 0;
    public static final int ACT_SETTING = 1;
    public static final int ACT_CLICK_GRID = 2;
    public static final int ACT_PLAN = 3;
    public static final int ACT_SUBMIT = 4;
    public static final int ACT_CANCEL_PLAN = 5;
    public static final int ACT_REQUEST_CPUS = 6;

    public static final int SET_SORT_BY = 0;
    public static final int SET_SORT_ASC = 1;
    public static final int SET_VIEW_MODE = 2;
    public static final int SET_TYPE_MODE = 3;
    public static final int SET_SHOW_BUCKETS = 4;
    public static final int SET_FILL_MODE = 5;
    public static final int SET_COMPACT_GRID = 6;

    private FluidTerminalNetSA() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(ActionHandler.class, MsgAction.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SyncHandler.class, MsgSync.class, 1, Side.CLIENT);
        CHANNEL.registerMessage(PlanHandler.class, MsgPlan.class, 2, Side.CLIENT);
        CHANNEL.registerMessage(CpusHandler.class, MsgCpus.class, 3, Side.CLIENT);
    }

    public static void sendToServer(IMessage msg) {
        CHANNEL.sendToServer(msg);
    }

    public static void sendToPlayer(IMessage msg, EntityPlayerMP player) {
        CHANNEL.sendTo(msg, player);
    }

    // ---------- Data records ----------

    public static final class FluidRow {
        public final String fluidName;
        public final long amount;
        public final boolean craftable;
        public final long crafting;

        public FluidRow(String fluidName, long amount, boolean craftable, long crafting) {
            this.fluidName = fluidName;
            this.amount = amount;
            this.craftable = craftable;
            this.crafting = crafting;
        }
    }

    public static final class PlanRow {
        public final String label;
        public final boolean isFluid;
        public final String fluidName;
        public final ItemStack iconStack;
        public final long present;
        public final long toCraft;
        public final long missing;

        public PlanRow(String label, boolean isFluid, String fluidName, ItemStack iconStack,
                long present, long toCraft, long missing) {
            this.label = label;
            this.isFluid = isFluid;
            this.fluidName = fluidName;
            this.iconStack = iconStack;
            this.present = present;
            this.toCraft = toCraft;
            this.missing = missing;
        }
    }

    public static final class CpuRow {
        public final String name;
        public final long storage;
        public final int coProcessors;
        public final boolean busy;
        public final String taskSummary;

        public CpuRow(String name, long storage, int coProcessors, boolean busy, String taskSummary) {
            this.name = name;
            this.storage = storage;
            this.coProcessors = coProcessors;
            this.busy = busy;
            this.taskSummary = taskSummary;
        }
    }

    // ---------- C2S Action ----------

    public static final class MsgAction implements IMessage {
        public int window;
        public int action;
        public int a;
        public long b;
        public String text = "";

        public MsgAction() {
        }

        public MsgAction(int window, int action, int a, long b, String text) {
            this.window = window;
            this.action = action;
            this.a = a;
            this.b = b;
            this.text = text == null ? "" : text;
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(window);
            out.writeByte(action);
            out.writeInt(a);
            out.writeLong(b);
            ByteBufUtils.writeUTF8String(out, text);
        }

        @Override
        public void fromBytes(ByteBuf in) {
            window = in.readInt();
            action = in.readByte();
            a = in.readInt();
            b = in.readLong();
            text = ByteBufUtils.readUTF8String(in);
        }
    }

    public static final class ActionHandler implements IMessageHandler<MsgAction, IMessage> {
        @Override
        public IMessage onMessage(MsgAction msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player.openContainer instanceof ContainerFluidTerminalSA
                    && player.openContainer.windowId == msg.window) {
                ((ContainerFluidTerminalSA) player.openContainer).handleAction(player, msg);
            }
            return null;
        }
    }

    // ---------- S2C Fluid List & Settings Sync ----------

    public static final class MsgSync implements IMessage {
        public int window;
        public boolean active;
        public int sortBy;
        public boolean sortAsc;
        public int viewMode;
        public int typeMode;
        public boolean showBuckets;
        public boolean fillMode;
        public boolean compactGrid;
        public int freeCpus;
        public int totalCpus;
        public String selected = "";
        public String statusMsg = "";
        public List<FluidRow> rows = new ArrayList<FluidRow>();

        public MsgSync() {
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(window);
            int flags = (active ? 1 : 0) | (sortAsc ? 2 : 0) | (showBuckets ? 4 : 0)
                    | (fillMode ? 8 : 0) | (compactGrid ? 16 : 0);
            out.writeByte(flags);
            out.writeByte(sortBy);
            out.writeByte(viewMode);
            out.writeByte(typeMode);
            out.writeShort(freeCpus);
            out.writeShort(totalCpus);
            ByteBufUtils.writeUTF8String(out, selected == null ? "" : selected);
            ByteBufUtils.writeUTF8String(out, statusMsg == null ? "" : statusMsg);
            out.writeInt(rows.size());
            for (FluidRow r : rows) {
                ByteBufUtils.writeUTF8String(out, r.fluidName);
                out.writeLong(r.amount);
                out.writeBoolean(r.craftable);
                out.writeLong(r.crafting);
            }
        }

        @Override
        public void fromBytes(ByteBuf in) {
            window = in.readInt();
            int flags = in.readByte() & 0xFF;
            active = (flags & 1) != 0;
            sortAsc = (flags & 2) != 0;
            showBuckets = (flags & 4) != 0;
            fillMode = (flags & 8) != 0;
            compactGrid = (flags & 16) != 0;
            sortBy = in.readByte();
            viewMode = in.readByte();
            typeMode = in.readByte();
            freeCpus = in.readShort();
            totalCpus = in.readShort();
            selected = ByteBufUtils.readUTF8String(in);
            statusMsg = ByteBufUtils.readUTF8String(in);
            int n = in.readInt();
            rows = new ArrayList<FluidRow>(Math.max(0, Math.min(n, 4096)));
            for (int i = 0; i < n; i++) {
                String fn = ByteBufUtils.readUTF8String(in);
                long amt = in.readLong();
                boolean cr = in.readBoolean();
                long ing = in.readLong();
                rows.add(new FluidRow(fn, amt, cr, ing));
            }
        }
    }

    public static final class SyncHandler implements IMessageHandler<MsgSync, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgSync msg, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.thePlayer != null
                    && mc.thePlayer.openContainer instanceof ContainerFluidTerminalSA
                    && mc.thePlayer.openContainer.windowId == msg.window) {
                ((ContainerFluidTerminalSA) mc.thePlayer.openContainer).applySync(msg);
            }
            return null;
        }
    }

    // ---------- S2C Autocraft Plan ----------

    public static final class MsgPlan implements IMessage {
        public int window;
        public String fluidName = "";
        public long amountMb;
        public boolean ok;
        public boolean simulation;
        public long bytes;
        public String error = "";
        public List<PlanRow> items = new ArrayList<PlanRow>();
        public List<CpuRow> cpus = new ArrayList<CpuRow>();

        public MsgPlan() {
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(window);
            ByteBufUtils.writeUTF8String(out, fluidName == null ? "" : fluidName);
            out.writeLong(amountMb);
            out.writeBoolean(ok);
            out.writeBoolean(simulation);
            out.writeLong(bytes);
            ByteBufUtils.writeUTF8String(out, error == null ? "" : error);
            out.writeInt(items.size());
            for (PlanRow r : items) {
                ByteBufUtils.writeUTF8String(out, r.label == null ? "" : r.label);
                out.writeBoolean(r.isFluid);
                ByteBufUtils.writeUTF8String(out, r.fluidName == null ? "" : r.fluidName);
                ByteBufUtils.writeItemStack(out, r.iconStack);
                out.writeLong(r.present);
                out.writeLong(r.toCraft);
                out.writeLong(r.missing);
            }
            out.writeInt(cpus.size());
            for (CpuRow c : cpus) {
                ByteBufUtils.writeUTF8String(out, c.name == null ? "" : c.name);
                out.writeLong(c.storage);
                out.writeInt(c.coProcessors);
                out.writeBoolean(c.busy);
                ByteBufUtils.writeUTF8String(out, c.taskSummary == null ? "" : c.taskSummary);
            }
        }

        @Override
        public void fromBytes(ByteBuf in) {
            window = in.readInt();
            fluidName = ByteBufUtils.readUTF8String(in);
            amountMb = in.readLong();
            ok = in.readBoolean();
            simulation = in.readBoolean();
            bytes = in.readLong();
            error = ByteBufUtils.readUTF8String(in);
            int n = in.readInt();
            items = new ArrayList<PlanRow>(Math.max(0, Math.min(n, 512)));
            for (int i = 0; i < n; i++) {
                String lbl = ByteBufUtils.readUTF8String(in);
                boolean isF = in.readBoolean();
                String fn = ByteBufUtils.readUTF8String(in);
                ItemStack icon = ByteBufUtils.readItemStack(in);
                long pres = in.readLong();
                long cr = in.readLong();
                long miss = in.readLong();
                items.add(new PlanRow(lbl, isF, fn, icon, pres, cr, miss));
            }
            int cn = in.readInt();
            cpus = new ArrayList<CpuRow>(Math.max(0, Math.min(cn, 256)));
            for (int i = 0; i < cn; i++) {
                String nm = ByteBufUtils.readUTF8String(in);
                long st = in.readLong();
                int co = in.readInt();
                boolean bs = in.readBoolean();
                String ts = ByteBufUtils.readUTF8String(in);
                cpus.add(new CpuRow(nm, st, co, bs, ts));
            }
        }
    }

    public static final class PlanHandler implements IMessageHandler<MsgPlan, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgPlan msg, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.thePlayer != null
                    && mc.thePlayer.openContainer instanceof ContainerFluidTerminalSA
                    && mc.thePlayer.openContainer.windowId == msg.window) {
                ((ContainerFluidTerminalSA) mc.thePlayer.openContainer).applyPlan(msg);
            }
            return null;
        }
    }

    // ---------- S2C CPU List ----------

    public static final class MsgCpus implements IMessage {
        public int window;
        public List<CpuRow> cpus = new ArrayList<CpuRow>();

        public MsgCpus() {
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(window);
            out.writeInt(cpus.size());
            for (CpuRow c : cpus) {
                ByteBufUtils.writeUTF8String(out, c.name == null ? "" : c.name);
                out.writeLong(c.storage);
                out.writeInt(c.coProcessors);
                out.writeBoolean(c.busy);
                ByteBufUtils.writeUTF8String(out, c.taskSummary == null ? "" : c.taskSummary);
            }
        }

        @Override
        public void fromBytes(ByteBuf in) {
            window = in.readInt();
            int n = in.readInt();
            cpus = new ArrayList<CpuRow>(Math.max(0, Math.min(n, 256)));
            for (int i = 0; i < n; i++) {
                cpus.add(new CpuRow(
                        ByteBufUtils.readUTF8String(in),
                        in.readLong(),
                        in.readInt(),
                        in.readBoolean(),
                        ByteBufUtils.readUTF8String(in)));
            }
        }
    }

    public static final class CpusHandler implements IMessageHandler<MsgCpus, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgCpus msg, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.thePlayer != null
                    && mc.thePlayer.openContainer instanceof ContainerFluidTerminalSA
                    && mc.thePlayer.openContainer.windowId == msg.window) {
                ((ContainerFluidTerminalSA) mc.thePlayer.openContainer).applyCpus(msg);
            }
            return null;
        }
    }
}
