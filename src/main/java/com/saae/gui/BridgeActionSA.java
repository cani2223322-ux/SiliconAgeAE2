package com.saae.gui;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

/** C2S actions for Ground / Space Bridges (both Gateway screen and Multicontroller Bridges section). */
public class BridgeActionSA implements IMessage, IMessageHandler<BridgeActionSA, IMessage> {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.bridge");
    private static boolean registered;

    public static final int ACT_TOGGLE_FEED = 0;
    public static final int ACT_TOGGLE_AUTOCRAFT = 1;
    public static final int ACT_TOGGLE_DRAIN = 2;
    public static final int ACT_TOGGLE_GAS = 3;
    public static final int ACT_POWER = 4;
    public static final int ACT_OPEN = 5;
    public static final int ACT_CLOSE = 6;
    public static final int ACT_CALIBRATE = 7;
    public static final int ACT_REPAIR = 8;
    public static final int ACT_SELECT_BOOKMARK = 9;

    int window;
    int action;
    int arg;
    String bridgeId = "";

    public BridgeActionSA() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(BridgeActionSA.class, BridgeActionSA.class, 0, Side.SERVER);
    }

    public static void send(int window, String bridgeId, int action, int arg) {
        BridgeActionSA msg = new BridgeActionSA();
        msg.window = window;
        msg.bridgeId = bridgeId == null ? "" : bridgeId;
        msg.action = action;
        msg.arg = arg;
        CHANNEL.sendToServer(msg);
    }

    @Override
    public void toBytes(ByteBuf out) {
        out.writeInt(window);
        out.writeByte(action);
        out.writeInt(arg);
        ByteBufUtils.writeUTF8String(out, bridgeId == null ? "" : bridgeId);
    }

    @Override
    public void fromBytes(ByteBuf in) {
        if (in.readableBytes() < 9 || in.readableBytes() > 256) {
            return;
        }
        window = in.readInt();
        action = in.readByte();
        arg = in.readInt();
        bridgeId = ByteBufUtils.readUTF8String(in);
    }

    @Override
    public IMessage onMessage(BridgeActionSA msg, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player.openContainer instanceof ContainerBridgeGatewaySA
                && player.openContainer.windowId == msg.window) {
            ((ContainerBridgeGatewaySA) player.openContainer).handleBridgeAction(player, msg);
        } else if (player.openContainer instanceof ContainerMultiControllerSA
                && player.openContainer.windowId == msg.window) {
            ((ContainerMultiControllerSA) player.openContainer).handleBridgeAction(player, msg);
        }
        return null;
    }
}
