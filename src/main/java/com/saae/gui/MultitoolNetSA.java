package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import appeng.core.CommonHelper;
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

/** Network channel for the ME Quantum Multitool GUI (mode switch, facade toggle, copy clear, ME status sync). */
public final class MultitoolNetSA {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.mtool");
    private static boolean registered;

    public static final int ACT_SET_MODE = 0;
    public static final int ACT_TOGGLE_FACADES = 1;
    public static final int ACT_CLEAR_COPY = 2;

    private MultitoolNetSA() {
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

    public static final class DeviceEntry {
        public final ItemStack icon;
        public final int count;
        public final long idleUsageHundredths;

        public DeviceEntry(ItemStack icon, int count, long idleUsageHundredths) {
            this.icon = icon;
            this.count = count;
            this.idleUsageHundredths = idleUsageHundredths;
        }
    }

    // ---------- C2S ----------

    public static final class MsgAction implements IMessage {
        public int windowId;
        public int action;
        public int arg;

        public MsgAction() {
        }

        public MsgAction(int windowId, int action, int arg) {
            this.windowId = windowId;
            this.action = action;
            this.arg = arg;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            buf.writeInt(arg);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            action = buf.readByte();
            arg = buf.readInt();
        }
    }

    public static final class ActionHandler implements IMessageHandler<MsgAction, IMessage> {
        @Override
        public IMessage onMessage(MsgAction m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().playerEntity;
            if (p != null && p.openContainer instanceof ContainerMeMultitoolSA
                    && p.openContainer.windowId == m.windowId) {
                ((ContainerMeMultitoolSA) p.openContainer).handleAction(m.action, m.arg);
            }
            return null;
        }
    }

    // ---------- S2C ----------

    public static final class MsgSync implements IMessage {
        public int windowId;
        public int mode;
        public boolean hideFacades;
        public int charge;
        public int maxCharge;
        public String copyKind = "";
        public String copyDetail = "";
        public boolean hasGrid;
        public boolean gridPowered;
        public long avgUsage;
        public long avgInject;
        public long storedPower;
        public long maxPower;
        public int usedChannels;
        public int maxChannels;
        public int totalNodes;
        public List<DeviceEntry> devices = new ArrayList<DeviceEntry>();

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(mode);
            buf.writeBoolean(hideFacades);
            buf.writeInt(charge);
            buf.writeInt(maxCharge);
            ByteBufUtils.writeUTF8String(buf, copyKind == null ? "" : copyKind);
            ByteBufUtils.writeUTF8String(buf, copyDetail == null ? "" : copyDetail);
            buf.writeBoolean(hasGrid);
            buf.writeBoolean(gridPowered);
            buf.writeLong(avgUsage);
            buf.writeLong(avgInject);
            buf.writeLong(storedPower);
            buf.writeLong(maxPower);
            buf.writeInt(usedChannels);
            buf.writeInt(maxChannels);
            buf.writeInt(totalNodes);
            int n = Math.min(devices.size(), 128);
            buf.writeShort(n);
            for (int i = 0; i < n; i++) {
                DeviceEntry d = devices.get(i);
                ByteBufUtils.writeItemStack(buf, d.icon);
                buf.writeInt(d.count);
                buf.writeLong(d.idleUsageHundredths);
            }
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            mode = buf.readByte();
            hideFacades = buf.readBoolean();
            charge = buf.readInt();
            maxCharge = buf.readInt();
            copyKind = ByteBufUtils.readUTF8String(buf);
            copyDetail = ByteBufUtils.readUTF8String(buf);
            hasGrid = buf.readBoolean();
            gridPowered = buf.readBoolean();
            avgUsage = buf.readLong();
            avgInject = buf.readLong();
            storedPower = buf.readLong();
            maxPower = buf.readLong();
            usedChannels = buf.readInt();
            maxChannels = buf.readInt();
            totalNodes = buf.readInt();
            int n = buf.readUnsignedShort();
            devices = new ArrayList<DeviceEntry>(n);
            for (int i = 0; i < n; i++) {
                ItemStack icon = ByteBufUtils.readItemStack(buf);
                int count = buf.readInt();
                long idle = buf.readLong();
                devices.add(new DeviceEntry(icon, count, idle));
            }
        }
    }

    public static final class SyncHandler implements IMessageHandler<MsgSync, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgSync m, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.currentScreen instanceof GuiMeMultitoolSA) {
                GuiMeMultitoolSA g = (GuiMeMultitoolSA) mc.currentScreen;
                if (g.inventorySlots != null && g.inventorySlots.windowId == m.windowId) {
                    boolean prevHide = g.hideFacades;
                    g.applySync(m);
                    if (prevHide != m.hideFacades && mc.thePlayer != null) {
                        ItemStack held = mc.thePlayer.getCurrentEquippedItem();
                        if (held != null && held.getItem() instanceof com.saae.item.ItemMeMultitoolSA) {
                            com.saae.item.ItemMeMultitoolSA.setHideFacades(held, m.hideFacades);
                        }
                        try {
                            CommonHelper.proxy.updateRenderMode(mc.thePlayer);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            return null;
        }
    }
}
