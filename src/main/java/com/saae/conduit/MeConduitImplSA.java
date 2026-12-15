package com.saae.conduit;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;
import com.sc.conduit.ConduitKind;
import com.sc.conduit.MeConduitBridgeSC;
import com.sc.tileentity.TileEntityConduitBundleSC;

import appeng.api.AEApi;
import appeng.api.exceptions.FailedConnection;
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
import appeng.api.parts.IPart;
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
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Runtime AE2 implementation of SiliconAge's MeConduitBridgeSC.
 * Provides a 32-channel (DENSE_CAPACITY) smart cable inside TileEntityConduitBundleSC with full
 * 17-colour AE2 isolation (Fluix + 16 dyes) and live channel indicator sync.
 *
 * Additionally this cable virtually connects itself to single AE2/ExtraCells2 parts (import/export
 * buses, fluid buses, storage buses, terminals, panels, ...) that live inside a "bare" IPartHost
 * (a cable bus block without a central AE2 cable). In that case AE2 has nothing to connect to, so
 * the conduit creates the IGridConnection to every part node itself and keeps it in sync.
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

    /**
     * A cable bus block is "bare" when it carries parts but no central AE2 cable, and the side that
     * faces our conduit is free (no panel/terminal glued onto our cable). Only for such hosts AE2
     * cannot build a connection by itself, so we have to do it.
     */
    public static boolean hasBareParts(IPartHost ph, ForgeDirection opp) {
        if (ph == null || opp == null || opp == ForgeDirection.UNKNOWN) {
            return false;
        }
        try {
            // Slot UNKNOWN (ordinal 6) holds the central AE2 cable: if it exists, AE2 connects normally.
            if (ph.getPart(ForgeDirection.UNKNOWN) != null) {
                return false;
            }
            // Something is mounted on the face pointing at our conduit - it would block/duplicate the link.
            if (ph.getPart(opp) != null) {
                return false;
            }
            for (ForgeDirection s : ForgeDirection.VALID_DIRECTIONS) {
                if (s == opp) {
                    continue;
                }
                if (ph.getPart(s) != null) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Any broken foreign host implementation is simply treated as "not bare".
            return false;
        }
        return false;
    }

    private static final class NodeHandle implements IGridBlock {
        final TileEntityConduitBundleSC bundle;
        int color;
        IGridNode node;
        int tickDiv;
        boolean needsUpdate;
        boolean updating;
        boolean securityRefreshed;
        /** Virtual connections we own: part node -> connection between our node and that part node. */
        final Map<IGridNode, IGridConnection> partLinks = new HashMap<IGridNode, IGridConnection>();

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
                // Only ever sync here (under updating == true, after updateState()) or from tickNode().
                // Calling it from createNode() re-enters neighbour.getGridNode() -> createNode() and
                // causes a StackOverflowError on chunk load with adjacent ME bundles / cable buses.
                syncPartLinks();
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

        /** True when the given connection object is really part of our node's connection set. */
        private boolean inNodeConnections(IGridConnection conn) {
            if (node == null || conn == null) {
                return false;
            }
            try {
                for (IGridConnection c : node.getConnections()) {
                    if (c == conn) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // Cannot inspect the grid: be conservative and keep the link around.
                return true;
            }
            return false;
        }

        /** Returns an already existing direct connection between our node and the given node, or null. */
        private IGridConnection findDirectLink(IGridNode other) {
            if (node == null || other == null) {
                return null;
            }
            try {
                for (IGridConnection c : node.getConnections()) {
                    if (c != null && c.getOtherSide(node) == other) {
                        return c;
                    }
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        /**
         * Keeps the virtual connections to the parts of neighbouring "bare" IPartHost blocks in sync.
         * Never call this from createNode(), only from safeUpdate()/tickNode().
         */
        void syncPartLinks() {
            World w = bundle.getWorldObj();
            if (node == null || w == null || w.isRemote) {
                return;
            }
            boolean changed = false;
            HashSet<IGridNode> wanted = new HashSet<IGridNode>();

            if (bundle.has(ConduitKind.ME)) {
                AEColor myColor = aeColorOf(color);
                for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                    if (!bundle.open(ConduitKind.ME, dir)) {
                        continue;
                    }
                    int nx = bundle.xCoord + dir.offsetX;
                    int ny = bundle.yCoord + dir.offsetY;
                    int nz = bundle.zCoord + dir.offsetZ;
                    if (ny < 0 || ny > 255 || !w.blockExists(nx, ny, nz)) {
                        continue; // never force-load a neighbouring chunk from here
                    }
                    try {
                        TileEntity other = w.getTileEntity(nx, ny, nz);
                        if (!(other instanceof IPartHost)) {
                            continue;
                        }
                        IPartHost ph = (IPartHost) other;
                        ForgeDirection opp = dir.getOpposite();
                        if (!hasBareParts(ph, opp)) {
                            continue;
                        }
                        AEColor hostColor = ph.getColor();
                        if (hostColor == null || !myColor.matches(hostColor)) {
                            continue;
                        }
                        for (ForgeDirection s : ForgeDirection.VALID_DIRECTIONS) {
                            if (s == opp) {
                                continue;
                            }
                            IPart p = ph.getPart(s);
                            if (p == null) {
                                continue;
                            }
                            IGridNode pn = p.getGridNode();
                            if (pn == null || pn == node) {
                                continue;
                            }
                            wanted.add(pn);
                        }
                    } catch (Throwable ignored) {
                        // A broken/alien part must never break the conduit tick.
                    }
                }
            }

            // 1) drop links that are no longer wanted or whose connection vanished from the grid.
            ArrayList<IGridNode> drop = new ArrayList<IGridNode>();
            for (Map.Entry<IGridNode, IGridConnection> e : partLinks.entrySet()) {
                IGridNode pn = e.getKey();
                if (pn == null || !wanted.contains(pn) || !inNodeConnections(e.getValue())) {
                    drop.add(pn);
                }
            }
            for (int i = 0; i < drop.size(); i++) {
                IGridNode pn = drop.get(i);
                IGridConnection conn = partLinks.remove(pn);
                if (conn != null) {
                    try {
                        conn.destroy();
                    } catch (Throwable ignored) {
                    }
                }
                changed = true;
            }

            // 2) create the missing links.
            for (IGridNode pn : wanted) {
                if (pn == null || pn == node || partLinks.containsKey(pn)) {
                    continue;
                }
                if (findDirectLink(pn) != null) {
                    continue; // AE2 (or somebody else) already linked us directly
                }
                try {
                    IGridConnection nc = AEApi.instance().createGridConnection(node, pn);
                    if (nc != null) {
                        partLinks.put(pn, nc);
                        changed = true;
                    }
                } catch (FailedConnection fc) {
                    // The grid refused the link for now - retry on the next sync.
                } catch (Throwable ignored) {
                }
            }

            if (changed) {
                refreshStatus();
                try {
                    w.markBlockForUpdate(bundle.xCoord, bundle.yCoord, bundle.zCoord);
                } catch (Throwable ignored) {
                }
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
            if (!h.partLinks.isEmpty()) {
                ArrayList<IGridConnection> conns = new ArrayList<IGridConnection>(h.partLinks.values());
                h.partLinks.clear();
                for (int i = 0; i < conns.size(); i++) {
                    IGridConnection c = conns.get(i);
                    if (c == null) {
                        continue;
                    }
                    try {
                        c.destroy();
                    } catch (Throwable ignored) {
                    }
                }
            }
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
                if (!h.updating && h.node != null) {
                    h.syncPartLinks();
                }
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
        if (!(other instanceof IGridHost) || dir == null) {
            return false;
        }
        IGridHost host = (IGridHost) other;
        ForgeDirection opp = dir.getOpposite();
        if (other instanceof IPartHost) {
            IPartHost ph = (IPartHost) other;
            AEColor hostColor;
            try {
                hostColor = ph.getColor();
            } catch (Throwable ignored) {
                hostColor = null;
            }
            if (hostColor == null || !aeColorOf(color).matches(hostColor)) {
                return false;
            }
            // A cable bus without a central AE2 cable but with parts: we connect to the parts directly.
            if (hasBareParts(ph, opp)) {
                return true;
            }
        }
        AECableType type = host.getCableConnectionType(opp);
        return type != null && type != AECableType.NONE;
    }

    /**
     * For a "bare" part host (cable bus without a central AE2 cable) we have to draw the connection
     * ourselves. The returned array holds, per side ordinal, how far (in 1/16 block units) the arm has
     * to reach into the neighbour block so that it visually touches the part mounted on that side.
     * Returns null when the neighbour is not a bare host of a matching colour (no custom rendering).
     */
    @Override
    public int[] barePartExtents(TileEntityConduitBundleSC bundle, TileEntity other, ForgeDirection dir, int color) {
        if (!(other instanceof IPartHost) || dir == null) {
            return null;
        }
        IPartHost ph = (IPartHost) other;
        AEColor hostColor;
        try {
            hostColor = ph.getColor();
        } catch (Throwable ignored) {
            hostColor = null;
        }
        if (hostColor == null || !aeColorOf(color).matches(hostColor)) {
            return null;
        }
        ForgeDirection opp = dir.getOpposite();
        if (!hasBareParts(ph, opp)) {
            return null;
        }
        int[] ext = new int[6];
        boolean any = false;
        for (ForgeDirection s : ForgeDirection.VALID_DIRECTIONS) {
            if (s == opp) {
                continue;
            }
            IPart p;
            try {
                p = ph.getPart(s);
            } catch (Throwable ignored) {
                p = null;
            }
            if (p == null) {
                continue;
            }
            int d = 5;
            try {
                d = p.cableConnectionRenderTo();
            } catch (Throwable ignored) {
                d = 5;
            }
            if (d < 1) {
                d = 1;
            }
            if (d > 8) {
                d = 8;
            }
            ext[s.ordinal()] = d;
            any = true;
        }
        return any ? ext : null;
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
