package com.saae.conduit;

import java.lang.ref.WeakReference;
import java.util.EnumSet;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;
import com.sc.conduit.ConduitKind;
import com.sc.conduit.MeConduitBridgeSC;
import com.sc.tileentity.TileEntityConduitBundleSC;

import appeng.api.AEApi;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkSecurityChange;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.parts.IPartHost;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Runtime AE2 implementation of SiliconAge's MeConduitBridgeSC.
 * Provides a 32-channel (DENSE_CAPACITY) smart cable inside TileEntityConduitBundleSC with full
 * 17-colour AE2 isolation (Fluix + 16 dyes) and live channel indicator sync.
 */
public final class MeConduitImplSA extends MeConduitBridgeSC {

    @SideOnly(Side.CLIENT)
    private static IIcon[] clientIcons;

    @SideOnly(Side.CLIENT)
    public static final class TextureHooks {
        @SubscribeEvent
        public void onTextureStitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() == 0) {
                IIcon[] arr = new IIcon[12];
                arr[0] = event.map.registerIcon(ReferenceSAAE.ASSETS + ":me_conduit_arm");
                arr[1] = event.map.registerIcon(ReferenceSAAE.ASSETS + ":me_conduit_core");
                arr[2] = event.map.registerIcon(ReferenceSAAE.ASSETS + ":me_conduit_core_glow");
                for (int i = 0; i <= 8; i++) {
                    arr[3 + i] = event.map.registerIcon(ReferenceSAAE.ASSETS + ":me_conduit_arm_" + i);
                }
                clientIcons = arr;
            }
        }
    }

    private static WeakReference<IGrid> lastSecGrid = new WeakReference<IGrid>(null);
    private static long lastSecTick = Long.MIN_VALUE;

    private static final class NodeHandle implements IGridBlock {
        final TileEntityConduitBundleSC bundle;
        int color;
        IGridNode node;
        int tickDiv;
        boolean needsUpdate;
        boolean updating;
        boolean securityRefreshed;

        NodeHandle(TileEntityConduitBundleSC bundle, int color) {
            this.bundle = bundle;
            this.color = color;
        }

        void safeUpdate() {
            if (node == null || updating || bundle.getWorldObj() == null || bundle.getWorldObj().isRemote) {
                return;
            }
            updating = true;
            needsUpdate = false;
            try {
                node.updateState();
                refreshStatus();
                if (!securityRefreshed) {
                    IGrid g = node.getGrid();
                    if (g != null) {
                        securityRefreshed = true;
                        ISecurityGrid sg = (ISecurityGrid) g.getCache(ISecurityGrid.class);
                        long wt = bundle.getWorldObj().getTotalWorldTime();
                        if (sg != null && sg.isAvailable() && (g != lastSecGrid.get() || wt != lastSecTick)) {
                            lastSecGrid = new WeakReference<IGrid>(g);
                            lastSecTick = wt;
                            g.postEvent(new MENetworkSecurityChange());
                        }
                    }
                }
            } finally {
                updating = false;
            }
        }

        void refreshStatus() {
            if (node == null || bundle.getWorldObj() == null || bundle.getWorldObj().isRemote) {
                return;
            }
            IGrid g = node.getGrid();
            boolean powered = false;
            if (g != null) {
                IEnergyGrid eg = (IEnergyGrid) g.getCache(IEnergyGrid.class);
                powered = eg != null && eg.isNetworkPowered();
            }
            int ch = 0;
            if (powered) {
                for (IGridConnection gc : node.getConnections()) {
                    if (gc != null) {
                        int used = gc.getUsedChannels();
                        if (used > ch) {
                            ch = used;
                        }
                    }
                }
            }
            bundle.setMeStatus(ch, powered);
        }

        @Override
        public double getIdlePowerUsage() {
            return 0.0;
        }

        @Override
        public EnumSet<GridFlags> getFlags() {
            return EnumSet.of(GridFlags.DENSE_CAPACITY);
        }

        @Override
        public boolean isWorldAccessible() {
            return true;
        }

        @Override
        public DimensionalCoord getLocation() {
            return new DimensionalCoord(bundle);
        }

        @Override
        public AEColor getGridColor() {
            return aeColorOf(color);
        }

        @Override
        public void onGridNotification(GridNotification notification) {
            refreshStatus();
        }

        @Override
        public void setNetworkStatus(IGrid grid, int channelsInUse) {
            refreshStatus();
        }

        @Override
        public EnumSet<ForgeDirection> getConnectableSides() {
            EnumSet<ForgeDirection> sides = EnumSet.noneOf(ForgeDirection.class);
            if (!bundle.has(ConduitKind.ME)) {
                return sides;
            }
            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (bundle.open(ConduitKind.ME, dir)) {
                    sides.add(dir);
                }
            }
            return sides;
        }

        @Override
        public IGridHost getMachine() {
            return (IGridHost) bundle;
        }

        @Override
        public void gridChanged() {
            refreshStatus();
        }

        @Override
        public ItemStack getMachineRepresentation() {
            return new ItemStack(ModSAAE.meSmartCable, 1, color);
        }
    }

    public static AEColor aeColorOf(int color) {
        if (color >= 0 && color < AEColor.values().length) {
            return AEColor.values()[color];
        }
        return AEColor.Transparent;
    }

    @Override
    public Object createNode(TileEntityConduitBundleSC bundle, int color, NBTTagCompound savedNode, int ownerId) {
        if (bundle == null || bundle.getWorldObj() == null || bundle.getWorldObj().isRemote) {
            return null;
        }
        NodeHandle h = new NodeHandle(bundle, color);
        IGridNode n = AEApi.instance().createGridNode(h);
        if (n == null) {
            return null;
        }
        h.node = n;
        if (savedNode != null && savedNode.hasKey("node")) {
            n.loadFromNBT("node", savedNode);
        }
        if (ownerId >= 0) {
            n.setPlayerID(ownerId);
        }
        // Defer updateState() until after TileEntityConduitBundleSC stores meHandle (tickNode runs right after).
        // Calling updateState() synchronously here would re-enter neighbour.getGridNode() -> createNode()
        // before meHandle is assigned, causing StackOverflowError on chunk load with adjacent ME bundles.
        h.needsUpdate = true;
        return h;
    }

    @Override
    public void destroyNode(Object handle) {
        if (handle instanceof NodeHandle) {
            NodeHandle h = (NodeHandle) handle;
            if (h.node != null) {
                h.node.destroy();
                h.node = null;
            }
        }
    }

    @Override
    public void updateNode(TileEntityConduitBundleSC bundle, Object handle, int color) {
        if (handle instanceof NodeHandle) {
            NodeHandle h = (NodeHandle) handle;
            h.color = color;
            h.needsUpdate = true;
            h.safeUpdate();
        }
    }

    @Override
    public void tickNode(TileEntityConduitBundleSC bundle, Object handle) {
        if (handle instanceof NodeHandle) {
            NodeHandle h = (NodeHandle) handle;
            if (h.needsUpdate && h.node != null) {
                h.safeUpdate();
                return;
            }
            if (++h.tickDiv >= 10) {
                h.tickDiv = 0;
                h.refreshStatus();
            }
        }
    }

    @Override
    public void saveNode(Object handle, NBTTagCompound out) {
        if (handle instanceof NodeHandle) {
            NodeHandle h = (NodeHandle) handle;
            if (h.node != null) {
                h.node.saveToNBT("node", out);
            }
        }
    }

    @Override
    public boolean connectsToBlock(TileEntityConduitBundleSC bundle, TileEntity other, ForgeDirection dir, int color) {
        if (!(other instanceof IGridHost)) {
            return false;
        }
        IGridHost host = (IGridHost) other;
        ForgeDirection opp = dir.getOpposite();
        if (other instanceof IPartHost) {
            IPartHost ph = (IPartHost) other;
            if (!aeColorOf(color).matches(ph.getColor())) {
                return false;
            }
        }
        AECableType type = host.getCableConnectionType(opp);
        return type != null && type != AECableType.NONE;
    }

    @Override
    public Object gridNode(Object handle, ForgeDirection dir) {
        return handle instanceof NodeHandle ? ((NodeHandle) handle).node : null;
    }

    @Override
    public Object cableType(TileEntityConduitBundleSC bundle, ForgeDirection dir) {
        return AECableType.DENSE;
    }

    @Override
    public ItemStack partStack(int color) {
        int c = (color >= 0 && color <= COLOR_FLUIX) ? color : COLOR_FLUIX;
        return new ItemStack(ModSAAE.meSmartCable, 1, c);
    }

    @Override
    public int colorRgb(int color, boolean bright) {
        if (color == COLOR_FLUIX || color < 0 || color >= 16) {
            return bright ? 0xC87CFF : 0x4E336A;
        }
        AEColor c = aeColorOf(color);
        return bright ? c.mediumVariant : c.blackVariant;
    }

    @Override
    public String colorLabel(int color) {
        if (color == COLOR_FLUIX || color < 0 || color >= 16) {
            return LangSAAE.tr("saae.color.fluix");
        }
        AEColor c = aeColorOf(color);
        return LangSAAE.tr("saae.color." + c.name().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon[] icons() {
        return clientIcons;
    }
}
