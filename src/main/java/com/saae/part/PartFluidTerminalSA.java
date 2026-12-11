package com.saae.part;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;

import appeng.api.AEApi;
import appeng.api.implementations.IPowerChannelState;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkBootingStatusChange;
import appeng.api.networking.events.MENetworkChannelsChanged;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.networking.events.MENetworkPowerStatusChange;
import appeng.api.networking.security.IActionHost;
import appeng.api.parts.BusSupport;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartRenderHelper;
import appeng.api.parts.PartItemStack;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Cable-mounted ME Fluid Terminal (IPart) in a blended AE2 + SiliconAge style.
 * Supports viewing/sorting/filtering fluids & gases, bucket and SiliconAge portable tank I/O,
 * and ordering fluid/gas autocrafting through AE2 CPUs via ItemFluidDropSA.
 */
public class PartFluidTerminalSA implements IPart, IGridBlock, IGridHost, IActionHost, IPowerChannelState {

    public static final int SORT_AMOUNT = 0, SORT_NAME = 1;
    public static final int VIEW_ALL = 0, VIEW_STORED = 1, VIEW_CRAFTABLE = 2;
    public static final int TYPE_ALL = 0, TYPE_LIQUID = 1, TYPE_GAS = 2;

    @SideOnly(Side.CLIENT)
    private static IIcon iconOn, iconOff, iconSide, iconBack;

    private final ItemStack partStack;
    private ForgeDirection side = ForgeDirection.UNKNOWN;
    private IPartHost host;
    private TileEntity tile;

    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;

    private boolean powered;
    private boolean active;
    private byte spin;

    // Persistent terminal UI settings
    public int sortBy = SORT_AMOUNT;
    public boolean sortAsc = false;
    public int viewMode = VIEW_ALL;
    public int typeMode = TYPE_ALL;
    public boolean showBuckets = false;
    public boolean fillMode = true;
    public boolean compactGrid = false;

    public PartFluidTerminalSA(ItemStack stack) {
        this.partStack = stack == null ? new ItemStack(ModSAAE.fluidTerminal) : stack.copy();
        this.partStack.stackSize = 1;
    }

    /** Registers the 4 panel textures into the block texture atlas on the client. */
    @SideOnly(Side.CLIENT)
    public static final class TextureHooks {
        @SubscribeEvent
        public void onTextureStitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() == 0) {
                iconOn = event.map.registerIcon(ReferenceSAAE.ASSETS + ":fluid_terminal_on");
                iconOff = event.map.registerIcon(ReferenceSAAE.ASSETS + ":fluid_terminal_off");
                iconSide = event.map.registerIcon(ReferenceSAAE.ASSETS + ":fluid_terminal_side");
                iconBack = event.map.registerIcon(ReferenceSAAE.ASSETS + ":fluid_terminal_back");
            }
        }
    }

    public IPartHost getHost() {
        return host;
    }

    public TileEntity getTile() {
        return tile;
    }

    public ForgeDirection getSide() {
        return side;
    }

    public IGrid getGrid() {
        return node == null ? null : node.getGrid();
    }

    public void markDirty() {
        if (host != null) {
            host.markForSave();
        }
    }

    private boolean queryPowered() {
        if (node == null) {
            return false;
        }
        IGrid g = node.getGrid();
        if (g == null) {
            return false;
        }
        IEnergyGrid eg = g.getCache(IEnergyGrid.class);
        return eg != null && eg.isNetworkPowered();
    }

    private void refreshState() {
        if (tile == null || tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
            return;
        }
        boolean p = queryPowered();
        boolean a = node != null && node.isActive();
        if (p != powered || a != active) {
            powered = p;
            active = a;
            if (host != null) {
                host.markForUpdate();
            }
        }
    }

    @MENetworkEventSubscribe
    public void onPowerChange(MENetworkPowerStatusChange ev) {
        refreshState();
    }

    @MENetworkEventSubscribe
    public void onChannelsChanged(MENetworkChannelsChanged ev) {
        refreshState();
    }

    @MENetworkEventSubscribe
    public void onBootingChange(MENetworkBootingStatusChange ev) {
        refreshState();
    }

    // ---------- IPart ----------

    @Override
    public ItemStack getItemStack(PartItemStack type) {
        return partStack.copy();
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(2.0, 2.0, 14.0, 14.0, 14.0, 16.0);
        bch.addBox(4.0, 4.0, 13.0, 12.0, 12.0, 14.0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderInventory(IPartRenderHelper rh, RenderBlocks renderer) {
        IIcon s = iconSide != null ? iconSide : iconOn;
        IIcon b = iconBack != null ? iconBack : s;
        IIcon f = iconOn != null ? iconOn : s;
        rh.setBounds(2.0F, 2.0F, 14.0F, 14.0F, 14.0F, 16.0F);
        rh.setTexture(s, s, b, f, s, s);
        rh.renderInventoryBox(renderer);
        rh.setBounds(4.0F, 4.0F, 13.0F, 12.0F, 12.0F, 14.0F);
        rh.setTexture(b);
        rh.renderInventoryBox(renderer);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderStatic(int x, int y, int z, IPartRenderHelper rh, RenderBlocks renderer) {
        IIcon s = iconSide != null ? iconSide : iconOn;
        IIcon b = iconBack != null ? iconBack : s;
        IIcon f = (active && iconOn != null) ? iconOn : (iconOff != null ? iconOff : s);

        // Rear cable stub
        rh.setBounds(4.0F, 4.0F, 13.0F, 12.0F, 12.0F, 14.0F);
        rh.setTexture(b);
        rh.renderBlock(x, y, z, renderer);

        // Front slim plate: skip this.side (world-space front face) in renderBlock when active to avoid z-fighting
        rh.setBounds(2.0F, 2.0F, 14.0F, 14.0F, 14.0F, 16.0F);
        rh.setTexture(s, s, b, f, s, s);
        if (active && iconOn != null) {
            if (side != null && side != ForgeDirection.UNKNOWN) {
                rh.setFacesToRender(EnumSet.complementOf(EnumSet.of(side)));
            }
            rh.renderBlock(x, y, z, renderer);
            rh.setFacesToRender(EnumSet.allOf(ForgeDirection.class));

            int rotTop = renderer.uvRotateTop;
            int rotBottom = renderer.uvRotateBottom;
            int rotEast = renderer.uvRotateEast;
            int rotWest = renderer.uvRotateWest;
            int rotNorth = renderer.uvRotateNorth;
            int rotSouth = renderer.uvRotateSouth;
            if (side == ForgeDirection.UP || side == ForgeDirection.DOWN) {
                renderer.uvRotateTop = spin;
                renderer.uvRotateBottom = spin;
            }
            Tessellator.instance.setColorOpaque_I(0xFFFFFF);
            Tessellator.instance.setBrightness(15 << 20 | 15 << 4);
            rh.renderFace(x, y, z, iconOn, ForgeDirection.SOUTH, renderer);
            renderer.uvRotateTop = rotTop;
            renderer.uvRotateBottom = rotBottom;
            renderer.uvRotateEast = rotEast;
            renderer.uvRotateWest = rotWest;
            renderer.uvRotateNorth = rotNorth;
            renderer.uvRotateSouth = rotSouth;
        } else {
            rh.renderBlock(x, y, z, renderer);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderDynamic(double x, double y, double z, IPartRenderHelper rh, RenderBlocks renderer) {
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getBreakingTexture() {
        return iconSide != null ? iconSide : iconOn;
    }

    @Override
    public boolean requireDynamicRender() {
        return false;
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    public boolean canConnectRedstone() {
        return false;
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        if (node != null) {
            NBTTagCompound nt = new NBTTagCompound();
            node.saveToNBT("node", nt);
            data.setTag("aeNode", nt);
        } else if (nodeTag != null) {
            data.setTag("aeNode", nodeTag);
        }
        if (ownerId >= 0) {
            data.setInteger("owner", ownerId);
        }
        data.setByte("spin", spin);
        data.setByte("sortBy", (byte) sortBy);
        data.setBoolean("sortAsc", sortAsc);
        data.setByte("viewMode", (byte) viewMode);
        data.setByte("typeMode", (byte) typeMode);
        data.setBoolean("showBuckets", showBuckets);
        data.setBoolean("fillMode", fillMode);
        data.setBoolean("compactGrid", compactGrid);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        nodeTag = data.hasKey("aeNode") ? data.getCompoundTag("aeNode") : null;
        ownerId = data.hasKey("owner") ? data.getInteger("owner") : -1;
        spin = (byte) (data.getByte("spin") & 3);
        sortBy = data.getByte("sortBy") & 1;
        sortAsc = data.getBoolean("sortAsc");
        viewMode = Math.max(0, Math.min(2, data.getByte("viewMode")));
        typeMode = Math.max(0, Math.min(2, data.getByte("typeMode")));
        showBuckets = data.getBoolean("showBuckets");
        fillMode = !data.hasKey("fillMode") || data.getBoolean("fillMode");
        compactGrid = data.getBoolean("compactGrid");
    }

    @Override
    public int getLightLevel() {
        return active ? 9 : 0;
    }

    @Override
    public boolean isLadder(EntityLivingBase entity) {
        return false;
    }

    @Override
    public void onNeighborChanged() {
    }

    @Override
    public int isProvidingStrongPower() {
        return 0;
    }

    @Override
    public int isProvidingWeakPower() {
        return 0;
    }

    @Override
    public void writeToStream(ByteBuf data) throws IOException {
        refreshState();
        int flags = (powered ? 1 : 0) | (active ? 2 : 0) | ((spin & 3) << 2);
        data.writeByte(flags);
    }

    @Override
    public boolean readFromStream(ByteBuf data) throws IOException {
        int flags = data.readByte() & 0xFF;
        boolean p = (flags & 1) != 0;
        boolean a = (flags & 2) != 0;
        byte sp = (byte) ((flags >> 2) & 3);
        boolean changed = (p != powered) || (a != active) || (sp != spin);
        powered = p;
        active = a;
        spin = sp;
        return changed;
    }

    @Override
    public IGridNode getGridNode() {
        return node;
    }

    @Override
    public void onEntityCollision(Entity entity) {
    }

    @Override
    public void removeFromWorld() {
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    @Override
    public void addToWorld() {
        if (tile == null || tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
            return;
        }
        if (node == null) {
            node = AEApi.instance().createGridNode(this);
            if (nodeTag != null) {
                node.loadFromNBT("node", nodeTag);
                nodeTag = null;
            }
            if (ownerId >= 0) {
                node.setPlayerID(ownerId);
            }
            node.updateState();
            refreshState();
        }
    }

    @Override
    public IGridNode getExternalFacingNode() {
        return null;
    }

    @Override
    public void setPartHostInfo(ForgeDirection side, IPartHost host, TileEntity tile) {
        this.side = side;
        this.host = host;
        this.tile = tile;
    }

    @Override
    public boolean onActivate(EntityPlayer player, Vec3 pos) {
        if (tile == null || tile.getWorldObj() == null) {
            return false;
        }
        if (!tile.getWorldObj().isRemote) {
            if (side != null && side != ForgeDirection.UNKNOWN) {
                player.openGui(SAAEMod.instance, ModSAAE.GUI_FLUID_TERMINAL + side.ordinal(),
                        tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord);
            }
        }
        return true;
    }

    @Override
    public boolean onShiftActivate(EntityPlayer player, Vec3 pos) {
        return false;
    }

    @Override
    public void getDrops(List<ItemStack> drops, boolean wrenched) {
    }

    @Override
    public int cableConnectionRenderTo() {
        return 3;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random r) {
    }

    @Override
    public void onPlacement(EntityPlayer player, ItemStack held, ForgeDirection side) {
        if (player != null) {
            ownerId = AEApi.instance().registries().players().getID(player);
            if (side == ForgeDirection.UP || side == ForgeDirection.DOWN) {
                spin = (byte) (MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 2.5D) & 3);
            }
        }
    }

    @Override
    public boolean canBePlacedOn(BusSupport what) {
        return what == BusSupport.CABLE;
    }

    // ---------- IGridBlock ----------

    @Override
    public double getIdlePowerUsage() {
        return 0.5;
    }

    @Override
    public EnumSet<GridFlags> getFlags() {
        return EnumSet.of(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public boolean isWorldAccessible() {
        return false;
    }

    @Override
    public DimensionalCoord getLocation() {
        if (host != null) {
            return host.getLocation();
        }
        return tile != null ? new DimensionalCoord(tile) : new DimensionalCoord(null, 0, 0, 0);
    }

    @Override
    public AEColor getGridColor() {
        return host != null ? host.getColor() : AEColor.Transparent;
    }

    @Override
    public void onGridNotification(GridNotification notification) {
        refreshState();
    }

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {
        refreshState();
    }

    @Override
    public EnumSet<ForgeDirection> getConnectableSides() {
        return EnumSet.noneOf(ForgeDirection.class);
    }

    @Override
    public IGridHost getMachine() {
        return this;
    }

    @Override
    public void gridChanged() {
        refreshState();
    }

    @Override
    public ItemStack getMachineRepresentation() {
        return partStack.copy();
    }

    // ---------- IGridHost / IActionHost / IPowerChannelState ----------

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {
        return node;
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {
        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {
        if (host != null && tile != null && tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            ItemStack drop = getItemStack(PartItemStack.Break);
            host.removePart(side, false);
            if (drop != null) {
                EntityItem ei = new EntityItem(tile.getWorldObj(),
                        tile.xCoord + 0.5, tile.yCoord + 0.5, tile.zCoord + 0.5, drop);
                tile.getWorldObj().spawnEntityInWorld(ei);
            }
        }
    }

    @Override
    public IGridNode getActionableNode() {
        return node;
    }

    @Override
    public boolean isPowered() {
        if (tile != null && tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            return queryPowered();
        }
        return powered;
    }

    @Override
    public boolean isActive() {
        if (tile != null && tile.getWorldObj() != null && !tile.getWorldObj().isRemote) {
            return node != null && node.isActive();
        }
        return active;
    }
}
