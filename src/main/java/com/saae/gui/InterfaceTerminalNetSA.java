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

/** Network channel for the ME Improved Interface Terminal (shows both SiliconAge Improved and vanilla AE2 Interfaces). */
public final class InterfaceTerminalNetSA {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.iterm");
    private static boolean registered;

    public static final int ACT_SELECT = 0;
    public static final int ACT_TOGGLE_BYPRODUCTS = 1;

    public static final int STATUS_IDLE = 0;
    public static final int STATUS_WORKING = 1;
    public static final int STATUS_WARNING = 2;
    public static final int STATUS_ERROR = 3;

    private InterfaceTerminalNetSA() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(ActionHandler.class, MsgAction.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SyncHandler.class, MsgSync.class, 1, Side.CLIENT);
    }

    public static void sendToServer(IMessage msg) {
        CHANNEL.sendToServer(msg);
    }

    public static void sendToPlayer(IMessage msg, EntityPlayerMP player) {
        CHANNEL.sendTo(msg, player);
    }

    public static final class IfaceRow {
        public final String key;
        public final ItemStack icon;
        public final boolean ae2;
        public final boolean flat;
        public final int slotCap;
        public final String customName;
        public final int machineCount;
        public final int dim, x, y, z;
        public final int usedSlots;
        public final int statusKind;
        public final int pendingItems, pendingMb;
        public final String shortFluid;
        public final int shortAmount;
        public final boolean noMachine;
        public final boolean byproducts;
        public final String searchBlob;

        public IfaceRow(String key, ItemStack icon, boolean ae2, boolean flat, int slotCap, String customName,
                int machineCount, int dim, int x, int y, int z, int usedSlots, int statusKind,
                int pendingItems, int pendingMb, String shortFluid, int shortAmount,
                boolean noMachine, boolean byproducts, String searchBlob) {
            this.key = key == null ? "" : key;
            this.icon = icon;
            this.ae2 = ae2;
            this.flat = flat;
            this.slotCap = Math.max(1, slotCap);
            this.customName = customName == null ? "" : customName;
            this.machineCount = machineCount;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.usedSlots = usedSlots;
            this.statusKind = statusKind;
            this.pendingItems = pendingItems;
            this.pendingMb = pendingMb;
            this.shortFluid = shortFluid == null ? "" : shortFluid;
            this.shortAmount = shortAmount;
            this.noMachine = noMachine;
            this.byproducts = byproducts;
            this.searchBlob = searchBlob == null ? "" : searchBlob;
        }
    }

    // ---------- C2S ----------

    public static final class MsgAction implements IMessage {
        public int windowId;
        public int action;
        public String key = "";

        public MsgAction() {
        }

        public MsgAction(int windowId, int action, String key) {
            this.windowId = windowId;
            this.action = action;
            this.key = key == null ? "" : key;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            ByteBufUtils.writeUTF8String(buf, key);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 5) {
                return;
            }
            windowId = buf.readInt();
            action = buf.readByte();
            key = ByteBufUtils.readUTF8String(buf);
        }
    }

    public static final class ActionHandler implements IMessageHandler<MsgAction, IMessage> {
        @Override
        public IMessage onMessage(MsgAction msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player.openContainer instanceof ContainerInterfaceTerminalSA
                    && player.openContainer.windowId == msg.windowId) {
                ((ContainerInterfaceTerminalSA) player.openContainer).handleAction(player, msg);
            }
            return null;
        }
    }

    // ---------- S2C ----------

    public static final class MsgSync implements IMessage {
        public int windowId;
        public boolean online;
        public String selectedKey = "";
        public List<IfaceRow> rows = new ArrayList<IfaceRow>();

        public MsgSync() {
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeBoolean(online);
            ByteBufUtils.writeUTF8String(buf, selectedKey == null ? "" : selectedKey);
            buf.writeShort(rows.size());
            for (IfaceRow r : rows) {
                ByteBufUtils.writeUTF8String(buf, r.key);
                ByteBufUtils.writeItemStack(buf, r.icon);
                buf.writeBoolean(r.ae2);
                buf.writeBoolean(r.flat);
                buf.writeByte(Math.min(127, r.slotCap));
                ByteBufUtils.writeUTF8String(buf, r.customName);
                buf.writeByte(Math.min(127, r.machineCount));
                buf.writeInt(r.dim);
                buf.writeInt(r.x);
                buf.writeInt(r.y);
                buf.writeInt(r.z);
                buf.writeByte(r.usedSlots);
                buf.writeByte(r.statusKind);
                buf.writeInt(r.pendingItems);
                buf.writeInt(r.pendingMb);
                ByteBufUtils.writeUTF8String(buf, r.shortFluid);
                buf.writeInt(r.shortAmount);
                buf.writeBoolean(r.noMachine);
                buf.writeBoolean(r.byproducts);
                ByteBufUtils.writeUTF8String(buf, r.searchBlob);
            }
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 7) {
                return;
            }
            windowId = buf.readInt();
            online = buf.readBoolean();
            selectedKey = ByteBufUtils.readUTF8String(buf);
            int count = buf.readUnsignedShort();
            rows = new ArrayList<IfaceRow>(Math.min(count, 512));
            for (int i = 0; i < count; i++) {
                String key = ByteBufUtils.readUTF8String(buf);
                ItemStack icon = ByteBufUtils.readItemStack(buf);
                boolean ae2 = buf.readBoolean();
                boolean flat = buf.readBoolean();
                int cap = buf.readByte() & 0xFF;
                String cname = ByteBufUtils.readUTF8String(buf);
                int mc = buf.readByte() & 0xFF;
                int dim = buf.readInt();
                int x = buf.readInt();
                int y = buf.readInt();
                int z = buf.readInt();
                int used = buf.readByte() & 0xFF;
                int stKind = buf.readByte() & 0xFF;
                int pItems = buf.readInt();
                int pMb = buf.readInt();
                String sFl = ByteBufUtils.readUTF8String(buf);
                int sAmt = buf.readInt();
                boolean noM = buf.readBoolean();
                boolean byp = buf.readBoolean();
                String blob = ByteBufUtils.readUTF8String(buf);
                rows.add(new IfaceRow(key, icon, ae2, flat, cap, cname, mc, dim, x, y, z, used, stKind,
                        pItems, pMb, sFl, sAmt, noM, byp, blob));
            }
        }
    }

    public static final class SyncHandler implements IMessageHandler<MsgSync, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgSync msg, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer != null && mc.thePlayer.openContainer instanceof ContainerInterfaceTerminalSA
                    && mc.thePlayer.openContainer.windowId == msg.windowId) {
                ((ContainerInterfaceTerminalSA) mc.thePlayer.openContainer).applySync(msg);
            }
            return null;
        }
    }
}
