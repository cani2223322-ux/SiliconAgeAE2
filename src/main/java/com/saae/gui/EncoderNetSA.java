package com.saae.gui;

import java.util.LinkedHashMap;
import java.util.Map;

import com.saae.tile.TileEncoderSA;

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
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/** Network channel for the Fluid Pattern Encoder's custom manual pattern mode. */
public final class EncoderNetSA {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("saae.enc");
    private static boolean registered;

    public static final int ACT_SET_MODE = 0;
    public static final int ACT_SET_IN = 1;
    public static final int ACT_SET_OUT = 2;
    public static final int ACT_SET_FLUID = 3;
    public static final int ACT_CLEAR = 4;
    public static final int ACT_LOAD = 5;
    public static final int ACT_SET_ORE_PREF = 6;

    private EncoderNetSA() {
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

    // ---------- C2S ----------

    public static final class MsgAction implements IMessage {
        public int windowId;
        public int action;
        public int slot;
        public int amount;
        public ItemStack stack;
        public String fluidName = "";

        public MsgAction() {
        }

        public static MsgAction mode(int win, boolean custom) {
            MsgAction m = new MsgAction();
            m.windowId = win;
            m.action = ACT_SET_MODE;
            m.slot = custom ? 1 : 0;
            return m;
        }

        public static MsgAction item(int win, boolean output, int slot, ItemStack stack, int count) {
            MsgAction m = new MsgAction();
            m.windowId = win;
            m.action = output ? ACT_SET_OUT : ACT_SET_IN;
            m.slot = slot;
            m.amount = count;
            if (stack != null && count > 0) {
                ItemStack c = stack.copy();
                c.stackSize = 1;
                m.stack = c;
            }
            return m;
        }

        public static MsgAction fluid(int win, int slot, String fluidName, int mb) {
            MsgAction m = new MsgAction();
            m.windowId = win;
            m.action = ACT_SET_FLUID;
            m.slot = slot;
            m.fluidName = fluidName == null ? "" : fluidName;
            m.amount = mb;
            return m;
        }

        public static MsgAction simple(int win, int action) {
            MsgAction m = new MsgAction();
            m.windowId = win;
            m.action = action;
            return m;
        }

        public static MsgAction orePref(int win, String oreKey, ItemStack stack) {
            MsgAction m = new MsgAction();
            m.windowId = win;
            m.action = ACT_SET_ORE_PREF;
            m.fluidName = oreKey == null ? "" : oreKey;
            if (stack != null && stack.getItem() != null) {
                ItemStack c = stack.copy();
                c.stackSize = 1;
                m.stack = c;
            }
            return m;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeByte(action);
            buf.writeByte(slot);
            buf.writeInt(amount);
            ByteBufUtils.writeItemStack(buf, stack);
            ByteBufUtils.writeUTF8String(buf, fluidName == null ? "" : fluidName);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 10) {
                return;
            }
            windowId = buf.readInt();
            action = buf.readByte();
            slot = buf.readByte();
            amount = buf.readInt();
            stack = ByteBufUtils.readItemStack(buf);
            fluidName = ByteBufUtils.readUTF8String(buf);
        }
    }

    public static final class ActionHandler implements IMessageHandler<MsgAction, IMessage> {
        @Override
        public IMessage onMessage(MsgAction msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player.openContainer instanceof ContainerEncoderSA
                    && player.openContainer.windowId == msg.windowId) {
                ((ContainerEncoderSA) player.openContainer).handleCustomAction(player, msg);
            }
            return null;
        }
    }

    // ---------- S2C ----------

    public static final class MsgSync implements IMessage {
        public int windowId;
        public boolean customMode;
        public final ItemStack[] customIn = new ItemStack[TileEncoderSA.CUSTOM_IN];
        public final ItemStack[] customOut = new ItemStack[TileEncoderSA.CUSTOM_OUT];
        public final FluidStack[] customFluids = new FluidStack[TileEncoderSA.CUSTOM_FLUIDS];
        public final Map<String, ItemStack> orePrefs = new LinkedHashMap<String, ItemStack>();

        public MsgSync() {
        }

        public static MsgSync from(int windowId, TileEncoderSA t) {
            MsgSync m = new MsgSync();
            m.windowId = windowId;
            m.customMode = t.customMode;
            for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
                m.customIn[i] = t.customIn[i] == null ? null : t.customIn[i].copy();
            }
            for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
                m.customOut[i] = t.customOut[i] == null ? null : t.customOut[i].copy();
            }
            for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
                m.customFluids[i] = t.customFluids[i] == null ? null : t.customFluids[i].copy();
            }
            for (Map.Entry<String, ItemStack> e : t.orePrefs.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    m.orePrefs.put(e.getKey(), e.getValue().copy());
                }
            }
            return m;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            buf.writeBoolean(customMode);
            writeItems(buf, customIn);
            writeItems(buf, customOut);
            for (int i = 0; i < customFluids.length; i++) {
                FluidStack f = customFluids[i];
                if (f != null && f.getFluid() != null && f.amount > 0) {
                    buf.writeBoolean(true);
                    ByteBufUtils.writeUTF8String(buf, f.getFluid().getName());
                    buf.writeInt(f.amount);
                } else {
                    buf.writeBoolean(false);
                }
            }
            buf.writeShort(Math.min(orePrefs.size(), 256));
            int sent = 0;
            for (Map.Entry<String, ItemStack> e : orePrefs.entrySet()) {
                if (sent >= 256) break;
                ByteBufUtils.writeUTF8String(buf, e.getKey());
                ByteBufUtils.writeItemStack(buf, e.getValue());
                sent++;
            }
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 5) {
                return;
            }
            windowId = buf.readInt();
            customMode = buf.readBoolean();
            readItems(buf, customIn);
            readItems(buf, customOut);
            for (int i = 0; i < customFluids.length; i++) {
                if (buf.readBoolean()) {
                    Fluid f = FluidRegistry.getFluid(ByteBufUtils.readUTF8String(buf));
                    int amt = buf.readInt();
                    customFluids[i] = (f != null && amt > 0) ? new FluidStack(f, amt) : null;
                } else {
                    customFluids[i] = null;
                }
            }
            orePrefs.clear();
            if (buf.readableBytes() >= 2) {
                int n = buf.readUnsignedShort();
                for (int i = 0; i < n; i++) {
                    String k = ByteBufUtils.readUTF8String(buf);
                    ItemStack st = ByteBufUtils.readItemStack(buf);
                    if (k != null && !k.isEmpty() && st != null && st.getItem() != null) {
                        st.stackSize = 1;
                        orePrefs.put(k, st);
                    }
                }
            }
        }

        private static void writeItems(ByteBuf buf, ItemStack[] arr) {
            for (int i = 0; i < arr.length; i++) {
                ItemStack s = arr[i];
                if (s != null && s.getItem() != null && s.stackSize > 0) {
                    buf.writeBoolean(true);
                    ItemStack one = s.copy();
                    one.stackSize = 1;
                    ByteBufUtils.writeItemStack(buf, one);
                    buf.writeInt(s.stackSize);
                } else {
                    buf.writeBoolean(false);
                }
            }
        }

        private static void readItems(ByteBuf buf, ItemStack[] arr) {
            for (int i = 0; i < arr.length; i++) {
                if (buf.readBoolean()) {
                    ItemStack s = ByteBufUtils.readItemStack(buf);
                    int cnt = buf.readInt();
                    if (s != null && cnt > 0) {
                        s.stackSize = cnt;
                        arr[i] = s;
                    } else {
                        arr[i] = null;
                    }
                } else {
                    arr[i] = null;
                }
            }
        }
    }

    public static final class SyncHandler implements IMessageHandler<MsgSync, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(MsgSync msg, MessageContext ctx) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer != null && mc.thePlayer.openContainer instanceof ContainerEncoderSA
                    && mc.thePlayer.openContainer.windowId == msg.windowId) {
                ((ContainerEncoderSA) mc.thePlayer.openContainer).applyCustomSync(msg);
            }
            return null;
        }
    }
}
