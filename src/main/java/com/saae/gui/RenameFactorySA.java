package com.saae.gui;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.*;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatAllowedCharacters;

public class RenameFactorySA implements IMessage, IMessageHandler<RenameFactorySA,IMessage> {
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.factory");
    static final int MAX_NAME = 32;
    private int window;
    String id, name;
    public RenameFactorySA() {}
    public static void register() {
        CHANNEL.registerMessage(RenameFactorySA.class, RenameFactorySA.class, 0, Side.SERVER);
    }
    static void send(int window, String id, String name) {
        RenameFactorySA msg = new RenameFactorySA();
        msg.window=window; msg.id=id; msg.name=name;
        CHANNEL.sendToServer(msg);
    }
    public void toBytes(ByteBuf out) {
        out.writeInt(window); ByteBufUtils.writeUTF8String(out,id); ByteBufUtils.writeUTF8String(out,name);
    }
    public void fromBytes(ByteBuf in) {
        if (in.readableBytes()<6 || in.readableBytes()>200) return;
        window=in.readInt(); id=ByteBufUtils.readUTF8String(in);
        name=ChatAllowedCharacters.filerAllowedCharacters(ByteBufUtils.readUTF8String(in)).trim();
    }
    public IMessage onMessage(RenameFactorySA msg, MessageContext ctx) {
        EntityPlayerMP player=ctx.getServerHandler().playerEntity;
        if (msg.name!=null && msg.name.length()<=MAX_NAME && player.openContainer instanceof ContainerMultiControllerSA
            && player.openContainer.windowId==msg.window)
            ((ContainerMultiControllerSA)player.openContainer).queueRename(player,msg);
        return null;
    }
}
