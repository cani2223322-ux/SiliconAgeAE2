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

/** C2S actions for the Disposal section of the ME Factory Multicontroller. */
public class DisposalActionSA implements IMessage, IMessageHandler<DisposalActionSA, IMessage> {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.disposal");
    private static boolean registered;

    public static final int ACT_TOGGLE = 0;
    public static final int ACT_ADD = 1;
    public static final int ACT_REMOVE = 2;
    public static final int ACT_ADJUST_MAX = 3;
    public static final int ACT_DRAIN = 4;
    public static final int ACT_DRAIN_ZERO = 5;
    public static final int ACT_STOP_DRAIN = 6;
    public static final int ACT_SET_MAX = 7;
    public static final int ACT_TOGGLE_AUTO = 8;
    public static final int ACT_STOP_AUTO = 9;
    public static final int ACT_TOGGLE_MODE = 10;

    int window;
    int action;
    long amount;
    String fluid = "";

    public DisposalActionSA() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(DisposalActionSA.class, DisposalActionSA.class, 0, Side.SERVER);
    }

    public static void send(int window, int action, String fluid, long amount) {
        DisposalActionSA msg = new DisposalActionSA();
        msg.window = window;
        msg.action = action;
        msg.fluid = fluid == null ? "" : fluid;
        msg.amount = amount;
        CHANNEL.sendToServer(msg);
    }

    @Override
    public void toBytes(ByteBuf out) {
        out.writeInt(window);
        out.writeByte(action);
        out.writeLong(amount);
        ByteBufUtils.writeUTF8String(out, fluid == null ? "" : fluid);
    }

    @Override
    public void fromBytes(ByteBuf in) {
        if (in.readableBytes() < 13 || in.readableBytes() > 256) {
            return;
        }
        window = in.readInt();
        action = in.readByte();
        amount = in.readLong();
        fluid = ByteBufUtils.readUTF8String(in);
    }

    @Override
    public IMessage onMessage(DisposalActionSA msg, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player.openContainer instanceof ContainerMultiControllerSA
                && player.openContainer.windowId == msg.window) {
            ((ContainerMultiControllerSA) player.openContainer).handleDisposalAction(player, msg);
        }
        return null;
    }
}
