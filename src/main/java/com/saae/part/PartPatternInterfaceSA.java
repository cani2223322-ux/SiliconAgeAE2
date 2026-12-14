package com.saae.part;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.tile.TilePatternInterfaceSA;

import appeng.api.AEApi;
import appeng.api.implementations.IPowerChannelState;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkBootingStatusChange;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkChannelsChanged;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.networking.events.MENetworkPowerStatusChange;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.BusSupport;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartRenderHelper;
import appeng.api.parts.PartItemStack;
import appeng.api.storage.ICellContainer;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.StorageChannel;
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
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Cable-mounted flat panel form of the Improved ME Pattern Interface (like AE2's flat ME Interface).
 * Delegates all 36-pattern fluid/item crafting, tool replacement, defect repeat, and collection logic
 * to an embedded TilePatternInterfaceSA locked strictly to this part's facing side.
 */
public class PartPatternInterfaceSA
        implements IPart, IGridBlock, IGridHost, IActionHost, ICraftingProvider, ICellContainer, IGridTickable, IPowerChannelState {

    @SideOnly(Side.CLIENT)
    private static IIcon iconFront, iconFrontOff, iconSide, iconBack;

    private final ItemStack partStack;
    private final TilePatternInterfaceSA logic = new TilePatternInterfaceSA();

    private ForgeDirection side = ForgeDirection.UNKNOWN;
    private IPartHost host;
    private TileEntity tile;

    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;

    private boolean powered;
    private boolean active;

    public PartPatternInterfaceSA(ItemStack stack) {
        this.partStack = stack == null ? new ItemStack(ModSAAE.patternInterfacePart) : stack.copy();
        this.partStack.stackSize = 1;
    }

    /** Registers the 4 panel textures into the block texture atlas on the client. */
    @SideOnly(Side.CLIENT)
    public static final class TextureHooks {
        @SubscribeEvent
        public void onTextureStitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() == 0) {
                iconFront = event.map.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_part_front");
                iconFrontOff = event.map.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_part_front_off");
                iconSide = event.map.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_part_side");
                iconBack = event.map.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_part_back");
            }
        }
    }

    public TilePatternInterfaceSA logic() {
        syncLogic();
        return logic;
    }

    public ForgeDirection getSide() {
        return side;
    }

    public IGrid getGrid() {
        return node == null ? null : node.getGrid();
    }

    private void syncLogic() {
        logic.attachToPart(this, host, tile, side, node);
    }

    private boolean queryPowered() {
        if (node == null) {
            return false;
        }
        IGrid g = node.getGrid();
        if (g == null) {
            return false;
        }
        IEnergyGrid eg = (IEnergyGrid) g.getCache(IEnergyGrid.class);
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
            if (a && node != null && node.getGrid() != null) {
                node.getGrid().postEvent(new MENetworkCraftingPatternChange(this, node));
                if (logic.hasFluidOnlyPatterns()) {
                    node.getGrid().postEvent(new MENetworkCellArrayUpdate());
                }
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

    // ---------- ICraftingProvider ----------

    @Override
    public void provideCrafting(ICraftingProviderHelper craftingTracker) {
        syncLogic();
        logic.provideCrafting(craftingTracker);
    }

    @Override
    public boolean pushPattern(ICraftingPatternDetails patternDetails, InventoryCrafting table) {
        syncLogic();
        return logic.pushPattern(patternDetails, table);
    }

    @Override
    public boolean isBusy() {
        return logic.isBusy();
    }

    // ---------- ICellContainer ----------

    @Override
    @SuppressWarnings("rawtypes")
    public List<IMEInventoryHandler> getCellArray(StorageChannel channel) {
        syncLogic();
        return logic.getCellArray(channel);
    }

    @Override
    public int getPriority() {
        return logic.getPriority();
    }

    @Override
    public void blinkCell(int slot) {
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void saveChanges(IMEInventory inv) {
    }

    // ---------- IGridTickable ----------

    @Override
    public TickingRequest getTickingRequest(IGridNode gridNode) {
        return new TickingRequest(1, 5, false, true);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode gridNode, int ticksSinceLastCall) {
        syncLogic();
        logic.tickFromPart(gridNode, ticksSinceLastCall);
        return logic.hasActiveTools() ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
    }

    // ---------- IPart ----------

    @Override
    public ItemStack getItemStack(PartItemStack type) {
        return partStack.copy();
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(2.0, 2.0, 14.0, 14.0, 14.0, 16.0);
        bch.addBox(5.0, 5.0, 12.0, 11.0, 11.0, 14.0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderInventory(IPartRenderHelper rh, RenderBlocks renderer) {
        IIcon s = iconSide != null ? iconSide : iconFront;
        IIcon b = iconBack != null ? iconBack : s;
        IIcon f = iconFront != null ? iconFront : s;
        rh.setBounds(2.0F, 2.0F, 14.0F, 14.0F, 14.0F, 16.0F);
        rh.setTexture(s, s, b, f, s, s);
        rh.renderInventoryBox(renderer);
        rh.setBounds(5.0F, 5.0F, 12.0F, 11.0F, 11.0F, 14.0F);
        rh.setTexture(b);
        rh.renderInventoryBox(renderer);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderStatic(int x, int y, int z, IPartRenderHelper rh, RenderBlocks renderer) {
        IIcon s = iconSide != null ? iconSide : iconFront;
        IIcon b = iconBack != null ? iconBack : s;
        IIcon f = (active && iconFront != null) ? iconFront : (iconFrontOff != null ? iconFrontOff : s);

        // Rear cable stub
        rh.setBounds(5.0F, 5.0F, 12.0F, 11.0F, 11.0F, 14.0F);
        rh.setTexture(b);
        rh.renderBlock(x, y, z, renderer);

        // Slim front interface plate
        rh.setBounds(2.0F, 2.0F, 14.0F, 14.0F, 14.0F, 16.0F);
        rh.setTexture(s, s, b, f, s, s);
        if (active && iconFront != null) {
            if (side != null && side != ForgeDirection.UNKNOWN) {
                rh.setFacesToRender(EnumSet.complementOf(EnumSet.of(side)));
            }
            rh.renderBlock(x, y, z, renderer);
            rh.setFacesToRender(EnumSet.allOf(ForgeDirection.class));

            Tessellator.instance.setColorOpaque_I(0xFFFFFF);
            Tessellator.instance.setBrightness(15 << 20 | 15 << 4);
            rh.renderFace(x, y, z, iconFront, ForgeDirection.SOUTH, renderer);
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
        return iconSide != null ? iconSide : iconFront;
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
        NBTTagCompound logicTag = new NBTTagCompound();
        syncLogic();
        logic.writeToNBT(logicTag);
        data.setTag("iface", logicTag);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        nodeTag = data.hasKey("aeNode") ? data.getCompoundTag("aeNode") : null;
        ownerId = data.hasKey("owner") ? data.getInteger("owner") : -1;
        if (data.hasKey("iface")) {
            logic.readFromNBT(data.getCompoundTag("iface"));
        }
    }

    @Override
    public int getLightLevel() {
        return active ? 6 : 0;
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
        int flags = (powered ? 1 : 0) | (active ? 2 : 0);
        data.writeByte(flags);
    }

    @Override
    public boolean readFromStream(ByteBuf data) throws IOException {
        int flags = data.readByte() & 0xFF;
        boolean p = (flags & 1) != 0;
        boolean a = (flags & 2) != 0;
        boolean changed = (p != powered) || (a != active);
        powered = p;
        active = a;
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
        syncLogic();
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
            syncLogic();
            node.updateState();
            refreshState();
            if (node.getGrid() != null) {
                node.getGrid().postEvent(new MENetworkCraftingPatternChange(this, node));
            }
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
        syncLogic();
    }

    @Override
    public boolean onActivate(EntityPlayer player, Vec3 pos) {
        if (tile == null || tile.getWorldObj() == null) {
            return false;
        }
        if (!tile.getWorldObj().isRemote) {
            if (side != null && side != ForgeDirection.UNKNOWN) {
                syncLogic();
                player.openGui(SAAEMod.instance, ModSAAE.GUI_INTERFACE_PART + side.ordinal(),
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
        syncLogic();
        for (ItemStack s : logic.dropsOnBreak()) {
            while (s != null && s.stackSize > 0) {
                ItemStack part = s.copy();
                part.stackSize = Math.min(s.stackSize, Math.max(1, s.getMaxStackSize()));
                s.stackSize -= part.stackSize;
                drops.add(part);
            }
        }
    }

    @Override
    public int cableConnectionRenderTo() {
        return 4;
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random r) {
    }

    @Override
    public void onPlacement(EntityPlayer player, ItemStack held, ForgeDirection side) {
        if (player != null) {
            ownerId = AEApi.instance().registries().players().getID(player);
        }
    }

    @Override
    public boolean canBePlacedOn(BusSupport what) {
        return what == BusSupport.CABLE;
    }

    // ---------- IGridBlock ----------

    @Override
    public double getIdlePowerUsage() {
        return 2.0;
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
        notifyPatternsChanged();
    }

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {
        refreshState();
        notifyPatternsChanged();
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
        notifyPatternsChanged();
    }

    private void notifyPatternsChanged() {
        if (node != null && node.isActive()) {
            IGrid g = node.getGrid();
            if (g != null) {
                g.postEvent(new MENetworkCraftingPatternChange(this, node));
            }
        }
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
