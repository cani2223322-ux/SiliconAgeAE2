package com.saae.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import com.sc.tileentity.TileEntityEnergyStorageSC;
import com.sc.tileentity.TileEntityFieldGeneratorSC;
import com.sc.tileentity.TileEntityGeneratorSC;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityTankSC;
import com.sc.tileentity.TileEntityTransformerSC;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.parts.IPartHost;
import appeng.api.util.DimensionalCoord;
import appeng.items.contents.NetworkToolViewer;
import appeng.items.tools.ToolNetworkTool;
import appeng.util.Platform;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * ME Quantum Multitool: combines AE2's Network Tool (native 3x3 upgrade card toolbox inside all
 * AE2 upgradeable GUIs, facade hiding, ME network status diagnostics, IAEWrench + IToolWrench)
 * with Silicon Age's Quantum Wrench (rotate, dismantle + 8-block remote dismantle, settings copy/paste,
 * SA cable network overview, energy storage extra-output face toggle, HV EU battery).
 */
@Optional.Interface(iface = "ic2.api.item.ISpecialElectricItem", modid = "IC2")
public class ItemMeMultitoolSA extends ItemMeWrenchBaseSA implements ic2.api.item.ISpecialElectricItem {

    public static final int MODE_ROTATE = 0;
    public static final int MODE_DISMANTLE = 1;
    public static final int MODE_COPY = 2;
    public static final int MODE_AE2_NET = 3;
    public static final int MODE_COUNT = 4;

    public static final int MAX_CHARGE = 100000;
    public static final int DISMANTLE_COST = 250;
    public static final int REMOTE_RANGE = 8;
    public static final com.sc.energy.Tier CHARGE_TIER = com.sc.energy.Tier.HV;

    private static final String TAG_CHARGE = "ChargeSC";
    private static final String TAG_MODE = "MultitoolMode";
    private static final String TAG_COPY = "WrenchCopy";
    private static final String TAG_HIDE_FACADES = "hideFacades";
    private static final String PLAYER_CLICK_KEY = "saaeMtoolAt";

    @SideOnly(Side.CLIENT)
    private IIcon[] modeIcons;
    private Object ic2Manager;

    public ItemMeMultitoolSA() {
        super();
        setMaxStackSize(1);
        setMaxDamage(0);
        setCreativeTab(ModSAAE.TAB);
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".meMultitool");
        setTextureName(ReferenceSAAE.ASSETS + ":me_multitool_0");
    }

    @Override
    public appeng.api.implementations.guiobjects.IGuiItemObject getGuiObject(ItemStack is, World w, int x, int y, int z) {
        TileEntity te = w == null ? null : w.getTileEntity(x, y, z);
        return new NetworkToolViewer(is, te instanceof IGridHost ? (IGridHost) te : null);
    }

    // ------------------------------------------------------------------ NBT helpers

    private static NBTTagCompound tag(ItemStack s) {
        if (!s.hasTagCompound()) {
            s.setTagCompound(new NBTTagCompound());
        }
        return s.getTagCompound();
    }

    public static int modeOf(ItemStack s) {
        if (s == null || !s.hasTagCompound()) {
            return MODE_ROTATE;
        }
        int m = s.getTagCompound().getInteger(TAG_MODE);
        return m >= 0 && m < MODE_COUNT ? m : MODE_ROTATE;
    }

    public static void setMode(ItemStack s, int mode) {
        if (s == null) {
            return;
        }
        int m = mode >= 0 && mode < MODE_COUNT ? mode : MODE_ROTATE;
        tag(s).setInteger(TAG_MODE, m);
    }

    public static boolean isHideFacades(ItemStack s) {
        return s != null && s.hasTagCompound() && s.getTagCompound().getBoolean(TAG_HIDE_FACADES);
    }

    public static void setHideFacades(ItemStack s, boolean hide) {
        if (s != null) {
            tag(s).setBoolean(TAG_HIDE_FACADES, hide);
        }
    }

    public static int chargeOf(ItemStack s) {
        return s != null && s.hasTagCompound() ? Math.max(0, Math.min(MAX_CHARGE, s.getTagCompound().getInteger(TAG_CHARGE))) : 0;
    }

    public static int charge(ItemStack s, int max) {
        if (s == null || !(s.getItem() instanceof ItemMeMultitoolSA) || max <= 0) {
            return 0;
        }
        int cur = chargeOf(s);
        int taken = Math.max(0, Math.min(MAX_CHARGE - cur, max));
        if (taken > 0) {
            tag(s).setInteger(TAG_CHARGE, cur + taken);
        }
        return taken;
    }

    public static int discharge(ItemStack s, int amount) {
        if (s == null || !(s.getItem() instanceof ItemMeMultitoolSA) || amount <= 0) {
            return 0;
        }
        int cur = chargeOf(s);
        int spent = Math.max(0, Math.min(cur, amount));
        if (spent > 0) {
            tag(s).setInteger(TAG_CHARGE, cur - spent);
        }
        return spent;
    }

    private static boolean spend(EntityPlayer p, ItemStack s, int eu) {
        if (p.capabilities.isCreativeMode || eu <= 0) {
            return true;
        }
        if (chargeOf(s) < eu) {
            p.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.nocharge", eu));
            return false;
        }
        tag(s).setInteger(TAG_CHARGE, chargeOf(s) - eu);
        return true;
    }

    public static String copyKindOf(ItemStack s) {
        if (s == null || !s.hasTagCompound() || !s.getTagCompound().hasKey(TAG_COPY)) {
            return "";
        }
        NBTTagCompound data = s.getTagCompound().getCompoundTag(TAG_COPY);
        return data.hasKey("Kind") ? data.getString("Kind") : "";
    }

    public static String copyDetailOf(ItemStack s) {
        if (s == null || !s.hasTagCompound() || !s.getTagCompound().hasKey(TAG_COPY)) {
            return "";
        }
        NBTTagCompound data = s.getTagCompound().getCompoundTag(TAG_COPY);
        String kind = data.getString("Kind");
        if ("machine".equals(kind)) {
            int total = 0;
            for (UpgradeType t : UpgradeType.values()) {
                total += data.getInteger(t.name());
            }
            return total > 0 ? String.valueOf(total) : "0";
        }
        if ("transformer".equals(kind)) {
            return data.getBoolean("StepUp") ? "up" : "down";
        }
        return "";
    }

    public static void clearCopy(ItemStack s) {
        if (s != null && s.hasTagCompound()) {
            s.getTagCompound().removeTag(TAG_COPY);
        }
    }

    public static int cardCountOf(ItemStack s) {
        if (s == null || !(s.getItem() instanceof ItemMeMultitoolSA)) {
            return 0;
        }
        try {
            net.minecraft.inventory.IInventory v = new NetworkToolViewer(s, null);
            int n = 0;
            for (int i = 0; i < v.getSizeInventory(); i++) {
                if (v.getStackInSlot(i) != null) {
                    n++;
                }
            }
            return n;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** Finds the first valid AE2 IGridNode on a TileEntity (supports blocks, cable buses and SA ME conduits). */
    public static IGridNode findGridNode(TileEntity te) {
        if (!(te instanceof IGridHost)) {
            return null;
        }
        IGridHost gh = (IGridHost) te;
        IGridNode n = gh.getGridNode(ForgeDirection.UNKNOWN);
        if (n != null && n.getGrid() != null) {
            return n;
        }
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            n = gh.getGridNode(d);
            if (n != null && n.getGrid() != null) {
                return n;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ durability bar

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0 - (double) chargeOf(stack) / (double) MAX_CHARGE;
    }

    // ------------------------------------------------------------------ right-click in air

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player.isSneaking()) {
            if (com.sc.handler.NetViewNetSC.close(player, world)) {
                return stack;
            }
            if (!world.isRemote) {
                int next = (modeOf(stack) + 1) % MODE_COUNT;
                setMode(stack, next);
                player.addChatComponentMessage(new ChatComponentTranslation("saae.mtool.mode.changed",
                        new ChatComponentTranslation("saae.mtool.mode." + next)));
            }
            return stack;
        }
        long now = world.getTotalWorldTime();
        long at = player.getEntityData().getLong(PLAYER_CLICK_KEY);
        if (now - at <= 3 && now >= at) {
            return stack;
        }
        if (!world.isRemote) {
            if (modeOf(stack) == MODE_DISMANTLE) {
                MovingObjectPosition hit = lookedAt(world, player, REMOTE_RANGE);
                if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                        && dismantlable(world, hit.blockX, hit.blockY, hit.blockZ)) {
                    dismantle(stack, player, world, hit.blockX, hit.blockY, hit.blockZ, 2 * DISMANTLE_COST, hit.subHit);
                    return stack;
                }
            }
            player.openGui(SAAEMod.instance, ModSAAE.GUI_MULTITOOL_AIR, world,
                    (int) Math.floor(player.posX), (int) Math.floor(player.posY), (int) Math.floor(player.posZ));
        }
        return stack;
    }

    private static MovingObjectPosition lookedAt(World world, EntityPlayer p, double range) {
        float yaw = p.rotationYaw * 0.017453292F;
        float pitch = p.rotationPitch * 0.017453292F;
        double lx = -Math.sin(yaw) * Math.cos(pitch);
        double ly = -Math.sin(pitch);
        double lz = Math.cos(yaw) * Math.cos(pitch);
        Vec3 from = Vec3.createVectorHelper(p.posX, p.posY + p.getEyeHeight(), p.posZ);
        Vec3 to = from.addVector(lx * range, ly * range, lz * range);
        return world.rayTraceBlocks(from, to);
    }

    // ------------------------------------------------------------------ block interaction

    @Override
    public boolean doesSneakBypassUse(World world, int x, int y, int z, EntityPlayer player) {
        return true;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
                                  float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return false;
        }
        int mode = modeOf(stack);
        // Sneak + right-click on an SA power cable (not its ME conduit): SA power network overview
        if (player.isSneaking() && cableUnderCursor(world, x, y, z, player)) {
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return com.sc.handler.NetViewNetSC.click(player, world, x, y, z);
        }

        // Mode 3: AE2 Network Diagnostics (plain right-click on any AE2 host / cable / SA ME conduit)
        if (mode == MODE_AE2_NET) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (!player.isSneaking()) {
                IGridNode node = findGridNode(te);
                if (node != null) {
                    if (!Platform.hasPermissions(new DimensionalCoord(world, x, y, z), player)) {
                        return false;
                    }
                    IGrid g = node.getGrid();
                    if (g != null) {
                        ISecurityGrid sg = (ISecurityGrid) g.getCache(ISecurityGrid.class);
                        if (sg != null && sg.isAvailable()
                                && !sg.hasPermission(player, appeng.api.config.SecurityPermissions.BUILD)) {
                            return false;
                        }
                    }
                    player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
                    player.openGui(SAAEMod.instance, ModSAAE.GUI_MULTITOOL_NET, world, x, y, z);
                    return true;
                }
            }
            // Sneaking on AE2 parts/blocks: let AE2 handle wrench dismantle/rotate via IAEWrench
            return false;
        }

        // Mode 1: Dismantle (SA blocks & conduit parts straight to inventory with charge/tanks)
        if (mode == MODE_DISMANTLE) {
            if (!dismantlable(world, x, y, z)) {
                return false;
            }
            dismantle(stack, player, world, x, y, z, DISMANTLE_COST, -1);
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return true;
        }

        // Mode 2: Copy / Paste settings (SA field generator, transformer, machine upgrades, quarry)
        if (mode == MODE_COPY) {
            boolean done = player.isSneaking() ? copy(stack, player, world, x, y, z) : paste(stack, player, world, x, y, z);
            if (done) {
                player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            }
            return done;
        }

        // Mode 0: Rotate (generators, energy storages directly; machines, transformers, conduits and AE2 handle themselves)
        TileEntity te = world.getTileEntity(x, y, z);
        ForgeDirection clicked = ForgeDirection.getOrientation(side);
        if (te instanceof TileEntityGeneratorSC) {
            TileEntityGeneratorSC g = (TileEntityGeneratorSC) te;
            g.setFacing(player.isSneaking() && clicked.offsetY == 0 ? clicked : g.getFacing().getRotation(ForgeDirection.UP));
            g.markDirty();
            world.markBlockForUpdate(x, y, z);
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return true;
        }
        if (te instanceof TileEntityEnergyStorageSC) {
            TileEntityEnergyStorageSC s = (TileEntityEnergyStorageSC) te;
            boolean pad = te instanceof com.sc.tileentity.TileEntityChargePadSC;
            ForgeDirection next = player.isSneaking() ? clicked
                    : s.getFacing().offsetY != 0 ? ForgeDirection.NORTH : s.getFacing().getRotation(ForgeDirection.UP);
            if (pad && next == ForgeDirection.UP) {
                next = ForgeDirection.NORTH;
            }
            s.setFacing(next);
            s.markDirty();
            world.markBlockForUpdate(x, y, z);
            com.sc.energy.CableWarningSC.outputRaised(s, player);
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return true;
        }
        // AE2 parts/blocks: if sneaking on IPartHost, AE2's BlockCableBus dismounts parts via IAEWrench.
        // If not sneaking on AE2 blocks, AEBaseBlock rotates via IAEWrench / rotateBlock.
        return false;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
                             float hitX, float hitY, float hitZ) {
        if (world.isRemote || modeOf(stack) != MODE_ROTATE) {
            return false;
        }
        if (com.sc.ShieldEventHandler.privateFor(world, player, x, y, z)) {
            return true;
        }
        TileEntity rte = world.getTileEntity(x, y, z);
        if (rte instanceof com.sc.tileentity.TileEntityWirelessSC) {
            com.sc.tileentity.TileEntityWirelessSC w = (com.sc.tileentity.TileEntityWirelessSC) rte;
            if (w.allowed(player)) {
                ForgeDirection f = w.getFacing();
                w.setFacing(f == null || f.offsetY != 0 || f == ForgeDirection.UNKNOWN
                        ? ForgeDirection.NORTH : f.getRotation(ForgeDirection.UP));
                world.markBlockForUpdate(x, y, z);
            }
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return true;
        }
        Block block = world.getBlock(x, y, z);
        if (block != null && block.rotateBlock(world, x, y, z, ForgeDirection.getOrientation(side))) {
            player.getEntityData().setLong(PLAYER_CLICK_KEY, world.getTotalWorldTime());
            return true;
        }
        return false;
    }

    private static boolean cableUnderCursor(World world, int x, int y, int z, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof com.sc.tileentity.TileEntityConduitBundleSC)
                || ((com.sc.tileentity.TileEntityConduitBundleSC) te).getCable() == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof com.sc.block.BlockConduitSC)) {
            return true;
        }
        MovingObjectPosition hit = ((com.sc.block.BlockConduitSC) block).partUnderCursor(world, x, y, z, player);
        return hit == null || hit.subHit < 0
                || com.sc.conduit.ConduitKind.values()[hit.subHit / 8] == com.sc.conduit.ConduitKind.CABLE;
    }

    // ------------------------------------------------------------------ storage output faces (Shift + Left-click)

    public static final class StorageFaceClickHandler {
        private static final Map<EntityPlayer, Long> FACE_CLICK_AT = new WeakHashMap<EntityPlayer, Long>();
        private static final int DEBOUNCE = 8;

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK
                    || event.world.isRemote
                    || !isStorageFaceClick(event.entityPlayer, event.world, event.x, event.y, event.z)) {
                return;
            }
            event.setCanceled(true);
            EntityPlayer p = event.entityPlayer;
            World world = event.world;
            long now = world.getTotalWorldTime();
            Long prev = FACE_CLICK_AT.get(p);
            long last = prev == null ? 0L : prev.longValue();
            FACE_CLICK_AT.put(p, Long.valueOf(now));
            if (now - last < DEBOUNCE && now >= last) {
                return;
            }
            if (com.sc.ShieldEventHandler.privateFor(world, p, event.x, event.y, event.z)) {
                return;
            }
            TileEntityEnergyStorageSC s = (TileEntityEnergyStorageSC) world.getTileEntity(event.x, event.y, event.z);
            ForgeDirection face = ForgeDirection.getOrientation(event.face);
            ChatComponentTranslation side = new ChatComponentTranslation("sc.side." + face.name().toLowerCase(Locale.ROOT));
            switch (s.toggleExtraOutput(face)) {
                case TileEntityEnergyStorageSC.OUT_ADDED:
                    p.addChatComponentMessage(new ChatComponentTranslation("sc.storage.out.added", side,
                            s.extraOutputCount(), s.outputSplitters()));
                    break;
                case TileEntityEnergyStorageSC.OUT_REMOVED:
                    p.addChatComponentMessage(new ChatComponentTranslation("sc.storage.out.removed", side));
                    break;
                case TileEntityEnergyStorageSC.OUT_MAIN:
                    p.addChatComponentMessage(new ChatComponentTranslation("sc.storage.out.main"));
                    break;
                case TileEntityEnergyStorageSC.OUT_FULL:
                    p.addChatComponentMessage(new ChatComponentTranslation("sc.storage.out.full", s.outputSplitters()));
                    break;
                default:
                    p.addChatComponentMessage(new ChatComponentTranslation(
                            TileEntityEnergyStorageSC.overdriveWorks() ? "sc.storage.out.nomodule" : "sc.storage.out.noiu"));
            }
            world.markBlockForUpdate(event.x, event.y, event.z);
        }
    }

    static boolean isStorageFaceClick(EntityPlayer p, World world, int x, int y, int z) {
        ItemStack held = p == null ? null : p.getCurrentEquippedItem();
        if (held == null || !(held.getItem() instanceof ItemMeMultitoolSA) || !p.isSneaking()) {
            return false;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof TileEntityEnergyStorageSC && !(te instanceof com.sc.tileentity.TileEntityChargePadSC);
    }

    @Override
    public boolean onBlockStartBreak(ItemStack stack, int x, int y, int z, EntityPlayer player) {
        return player != null && isStorageFaceClick(player, player.worldObj, x, y, z);
    }

    // ------------------------------------------------------------------ dismantle (SA blocks & conduit parts)

    public static boolean dismantlable(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        Block b = world.getBlock(x, y, z);
        return b instanceof com.sc.block.BlockFactorySC
                || te instanceof com.sc.tileentity.TileEntityDisposalSC
                || te instanceof com.sc.tileentity.TileEntityWaterIntakeSC
                || te instanceof TileEntityMachineSC
                || te instanceof TileEntityGeneratorSC
                || te instanceof TileEntityEnergyStorageSC
                || te instanceof TileEntityTransformerSC
                || te instanceof TileEntityTankSC
                || te instanceof TileEntityFieldGeneratorSC
                || te instanceof com.sc.tileentity.TileEntityQuarrySC
                || te instanceof com.sc.tileentity.TileEntityWirelessSC
                || te instanceof com.sc.tileentity.TileEntityConduitBundleSC
                || te instanceof com.sc.tileentity.TileEntityShowerSC
                || te instanceof com.sc.tileentity.TileEntityArmorStationSC
                || te instanceof com.sc.tileentity.TileEntityEnergyConverterSC
                || b == com.sc.init.ModBlocks.bridge
                || b == com.sc.init.IdeaBlocksSC.energyBank;
    }

    private void dismantle(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int cost, int subHit) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.canMineBlock(player, x, y, z)) {
            return;
        }
        if (!player.capabilities.isCreativeMode && block.getBlockHardness(world, x, y, z) < 0) {
            return;
        }
        if (player instanceof EntityPlayerMP && net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(world,
                ((EntityPlayerMP) player).theItemInWorldManager.getGameType(), (EntityPlayerMP) player, x, y, z).isCanceled()) {
            return;
        }
        if (com.sc.block.BlockQuarrySC.refusesBreak(world, player, x, y, z)
                || com.sc.block.BlockWirelessSC.refusesBreak(world, player, x, y, z)
                || com.sc.block.BlockEnergyConverterSC.refusesBreak(world, player, x, y, z)
                || com.sc.block.BlockBridgeSC.refusesBreak(world, player, x, y, z)) {
            TileEntity owned = world.getTileEntity(x, y, z);
            String owner = owned instanceof com.sc.tileentity.TileEntityQuarrySC
                    ? ((com.sc.tileentity.TileEntityQuarrySC) owned).getOwner()
                    : owned instanceof com.sc.tileentity.TileEntityWirelessSC
                    ? ((com.sc.tileentity.TileEntityWirelessSC) owned).getOwner()
                    : ownerViaReflect(owned, world, x, y, z);
            player.addChatComponentMessage(new ChatComponentTranslation("sc.chat.break.owneronly", owner));
            return;
        }
        if (com.sc.block.BlockFieldGeneratorSC.refusesBreak(world, player, x, y, z)) {
            player.addChatComponentMessage(new ChatComponentTranslation("sc.chat.break.fieldaccess",
                    ((TileEntityFieldGeneratorSC) world.getTileEntity(x, y, z)).getOwner()));
            return;
        }
        if (com.sc.block.BlockGeneratorSC.holdsHole(world, x, y, z)) {
            return;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof com.sc.tileentity.TileEntityConduitBundleSC) {
            dismantlePart(stack, player, world, x, y, z, (com.sc.tileentity.TileEntityConduitBundleSC) te, block,
                    cost == 0 ? 0 : Math.max(1, cost / 10), subHit);
            return;
        }
        if (!spend(player, stack, cost)) {
            return;
        }
        ArrayList<ItemStack> drops = block.getDrops(world, x, y, z, meta, 0);
        world.setBlockToAir(x, y, z);
        for (ItemStack d : drops) {
            if (d != null && !player.inventory.addItemStackToInventory(d)) {
                player.dropPlayerItemWithRandomChoice(d, false);
            }
        }
        player.inventoryContainer.detectAndSendChanges();
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.getBreakSound(), 1.0F, 1.2F);
    }

    private static String ownerViaReflect(TileEntity te, World world, int x, int y, int z) {
        if (te != null) {
            try {
                Object r = te.getClass().getMethod("getOwner").invoke(te);
                if (r instanceof String && !((String) r).isEmpty()) {
                    return (String) r;
                }
            } catch (Throwable ignored) {
            }
        }
        return com.sc.block.BlockBridgeSC.ownerFor(world, x, y, z);
    }

    private void dismantlePart(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
                               com.sc.tileentity.TileEntityConduitBundleSC te, Block block, int cost, int subHit) {
        if (subHit < 0 && block instanceof com.sc.block.BlockConduitSC) {
            MovingObjectPosition hit = ((com.sc.block.BlockConduitSC) block).partUnderCursor(world, x, y, z, player);
            subHit = hit != null ? hit.subHit : -1;
        }
        com.sc.conduit.ConduitKind[] kinds = com.sc.conduit.ConduitKind.values();
        com.sc.conduit.ConduitKind kind = subHit >= 0 && subHit / 8 < kinds.length ? kinds[subHit / 8] : null;
        if (kind == null || !te.has(kind)) {
            kind = null;
            for (com.sc.conduit.ConduitKind k : kinds) {
                if (te.has(k)) {
                    kind = k;
                    break;
                }
            }
        }
        if (kind == null || !spend(player, stack, cost)) {
            return;
        }
        ItemStack drop = te.removePart(kind);
        if (te.isEmpty()) {
            world.setBlockToAir(x, y, z);
        }
        if (drop != null && !player.capabilities.isCreativeMode && !player.inventory.addItemStackToInventory(drop)) {
            player.dropPlayerItemWithRandomChoice(drop, false);
        }
        player.inventoryContainer.detectAndSendChanges();
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.getBreakSound(), 1.0F, 1.2F);
    }

    // ------------------------------------------------------------------ copy / paste (Quantum SA)

    private boolean copy(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        NBTTagCompound data = new NBTTagCompound();
        if (te instanceof TileEntityFieldGeneratorSC && ((TileEntityFieldGeneratorSC) te).isMaster()) {
            data.setString("Kind", "field");
            ((TileEntityFieldGeneratorSC) te).exportSettings(data);
        } else if (te instanceof TileEntityTransformerSC) {
            data.setString("Kind", "transformer");
            data.setBoolean("StepUp", ((TileEntityTransformerSC) te).isStepUp());
        } else if (te instanceof TileEntityMachineSC) {
            data.setString("Kind", "machine");
            TileEntityMachineSC m = (TileEntityMachineSC) te;
            for (UpgradeType type : UpgradeType.values()) {
                data.setInteger(type.name(), m.upgradeCount(type));
            }
        } else if (te instanceof com.sc.tileentity.TileEntityQuarrySC) {
            com.sc.tileentity.TileEntityQuarrySC q = (com.sc.tileentity.TileEntityQuarrySC) te;
            if (!q.allowed(player)) {
                player.addChatComponentMessage(new ChatComponentTranslation("sc.chat.break.owneronly", q.getOwner()));
                return true;
            }
            data.setString("Kind", q.isExo() ? "exo" : "quarry");
            q.exportSettings(data);
        } else {
            return false;
        }
        if (!spend(player, stack, DISMANTLE_COST / 5)) {
            return true;
        }
        tag(stack).setTag(TAG_COPY, data);
        player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.copied",
                new ChatComponentTranslation("sc.wrench.kind." + data.getString("Kind"))));
        return true;
    }

    private boolean paste(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TileEntityFieldGeneratorSC || te instanceof TileEntityTransformerSC
                || te instanceof TileEntityMachineSC || te instanceof com.sc.tileentity.TileEntityQuarrySC)) {
            return false;
        }
        NBTTagCompound data = stack.hasTagCompound() ? stack.getTagCompound().getCompoundTag(TAG_COPY) : null;
        if (data == null || !data.hasKey("Kind")) {
            player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.nothing"));
            return true;
        }
        String kind = data.getString("Kind");
        boolean fits = "field".equals(kind) && te instanceof TileEntityFieldGeneratorSC && ((TileEntityFieldGeneratorSC) te).isMaster()
                || "transformer".equals(kind) && te instanceof TileEntityTransformerSC
                || "machine".equals(kind) && te instanceof TileEntityMachineSC
                || "quarry".equals(kind) && te instanceof com.sc.tileentity.TileEntityQuarrySC && !((com.sc.tileentity.TileEntityQuarrySC) te).isExo()
                || "exo".equals(kind) && te instanceof com.sc.tileentity.TileEntityQuarrySC && ((com.sc.tileentity.TileEntityQuarrySC) te).isExo();
        if (!fits) {
            player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.mismatch",
                    new ChatComponentTranslation("sc.wrench.kind." + kind)));
            return true;
        }
        if (te instanceof TileEntityFieldGeneratorSC && !((TileEntityFieldGeneratorSC) te).allowed(player)) {
            player.addChatComponentMessage(new ChatComponentTranslation("sc.field.noaccess",
                    ((TileEntityFieldGeneratorSC) te).getOwner()));
            return true;
        }
        if (te instanceof com.sc.tileentity.TileEntityQuarrySC && !((com.sc.tileentity.TileEntityQuarrySC) te).allowed(player)) {
            player.addChatComponentMessage(new ChatComponentTranslation("sc.chat.break.owneronly",
                    ((com.sc.tileentity.TileEntityQuarrySC) te).getOwner()));
            return true;
        }
        if (!spend(player, stack, DISMANTLE_COST / 5)) {
            return true;
        }
        if (te instanceof TileEntityFieldGeneratorSC) {
            if (!((TileEntityFieldGeneratorSC) te).importSettings(data, player)) {
                if (!player.capabilities.isCreativeMode) {
                    charge(stack, DISMANTLE_COST / 5);
                }
                player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.paste.refused"));
                return true;
            }
        } else if (te instanceof com.sc.tileentity.TileEntityQuarrySC) {
            ((com.sc.tileentity.TileEntityQuarrySC) te).importSettings(data);
        } else if (te instanceof TileEntityTransformerSC) {
            ((TileEntityTransformerSC) te).setStepUp(data.getBoolean("StepUp"));
            te.markDirty();
            com.sc.energy.CableWarningSC.outputRaised((TileEntityTransformerSC) te, player);
        } else {
            int missing = fillUpgrades((TileEntityMachineSC) te, player, data);
            if (missing > 0) {
                player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.missing", missing));
            }
        }
        world.markBlockForUpdate(x, y, z);
        player.addChatComponentMessage(new ChatComponentTranslation("sc.wrench.pasted",
                new ChatComponentTranslation("sc.wrench.kind." + kind)));
        return true;
    }

    private static int fillUpgrades(TileEntityMachineSC m, EntityPlayer p, NBTTagCompound data) {
        int missing = 0;
        for (UpgradeType type : UpgradeType.values()) {
            int want = data.getInteger(type.name()) - m.upgradeCount(type);
            while (want > 0) {
                int slot = upgradeSlotFor(m, type);
                int from = inventorySlotWith(p, type);
                if (slot < 0 || from < 0 || !m.isItemValidForSlot(slot, p.inventory.getStackInSlot(from))) {
                    missing += want;
                    break;
                }
                ItemStack there = m.getStackInSlot(slot);
                if (there == null) {
                    ItemStack one = p.inventory.decrStackSize(from, 1);
                    m.setInventorySlotContents(slot, one);
                } else {
                    p.inventory.decrStackSize(from, 1);
                    there.stackSize++;
                    m.markDirty();
                }
                want--;
            }
        }
        p.inventoryContainer.detectAndSendChanges();
        return missing;
    }

    private static int upgradeSlotFor(TileEntityMachineSC m, UpgradeType type) {
        int empty = -1;
        for (int i = 0; i < TileEntityMachineSC.UPGRADE_SLOTS; i++) {
            int slot = TileEntityMachineSC.FIRST_UPGRADE_SLOT + i;
            ItemStack s = m.getStackInSlot(slot);
            if (s == null) {
                empty = empty < 0 ? slot : empty;
            } else if (s.getItem() instanceof ItemUpgradeSC && ItemUpgradeSC.typeOf(s) == type && s.stackSize < s.getMaxStackSize()) {
                return slot;
            }
        }
        return empty;
    }

    private static int inventorySlotWith(EntityPlayer p, UpgradeType type) {
        for (int i = 0; i < p.inventory.mainInventory.length; i++) {
            ItemStack s = p.inventory.mainInventory[i];
            if (s != null && s.getItem() instanceof ItemUpgradeSC && ItemUpgradeSC.typeOf(s) == type) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ icons, creative & tooltip (AEBaseItem hooks)

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        modeIcons = new IIcon[MODE_COUNT];
        for (int i = 0; i < MODE_COUNT; i++) {
            modeIcons[i] = register.registerIcon(ReferenceSAAE.ASSETS + ":me_multitool_" + i);
        }
        this.itemIcon = modeIcons[0];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconIndex(ItemStack stack) {
        if (modeIcons == null) {
            return super.getIconIndex(stack);
        }
        return modeIcons[modeOf(stack)];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass) {
        return getIconIndex(stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        return modeIcons != null ? modeIcons[0] : super.getIconFromDamage(damage);
    }

    @Override
    protected void getCheckedSubItems(Item item, CreativeTabs tab, List<ItemStack> list) {
        list.add(new ItemStack(item));
        ItemStack full = new ItemStack(item);
        tag(full).setInteger(TAG_CHARGE, MAX_CHARGE);
        list.add(full);
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected void addCheckedInformation(ItemStack stack, EntityPlayer player, List<String> list, boolean advanced) {
        list.add(LangSAAE.tr("saae.mtool.tip.charge", chargeOf(stack), MAX_CHARGE, CHARGE_TIER.name()));
        int m = modeOf(stack);
        String modeColor = m == MODE_ROTATE ? "\u00a7b" : m == MODE_DISMANTLE ? "\u00a76" : m == MODE_COPY ? "\u00a7a" : "\u00a7d";
        list.add(LangSAAE.tr("saae.mtool.tip.mode", modeColor + LangSAAE.tr("saae.mtool.mode." + m)));
        list.add(LangSAAE.tr("saae.mtool.tip.cards", cardCountOf(stack), 9,
                LangSAAE.tr(isHideFacades(stack) ? "saae.mtool.facades.hidden" : "saae.mtool.facades.shown")));
        String ck = copyKindOf(stack);
        if (!ck.isEmpty()) {
            list.add("\u00a7b" + LangSAAE.tr("saae.mtool.tip.holding", LangSAAE.tr("sc.wrench.kind." + ck)));
        }
        boolean sh = com.sc.util.TooltipSC.shift();
        boolean ct = com.sc.util.TooltipSC.ctrl();
        if (sh) {
            list.add("\u00a77" + LangSAAE.tr("saae.mtool.tip.short"));
            list.add("\u00a77" + LangSAAE.tr("saae.mtool.tip.funcs"));
        }
        if (ct) {
            com.sc.util.TooltipSC.wrap(list, LangSAAE.tr("saae.mtool.tip.howto"), "\u00a77");
        }
        if (!sh) {
            com.sc.util.TooltipSC.hintShift(list);
        }
        if (!ct) {
            com.sc.util.TooltipSC.hintCtrl(list);
        }
    }

    // ------------------------------------------------------------------ IC2 / SA EU charging

    @Override
    public boolean canProvideEnergy(ItemStack stack) {
        return false;
    }

    @Override
    public Item getChargedItem(ItemStack stack) {
        return this;
    }

    @Override
    public Item getEmptyItem(ItemStack stack) {
        return this;
    }

    @Override
    public double getMaxCharge(ItemStack stack) {
        return MAX_CHARGE;
    }

    @Override
    public int getTier(ItemStack stack) {
        return CHARGE_TIER.toIc2Tier();
    }

    @Override
    public double getTransferLimit(ItemStack stack) {
        return CHARGE_TIER.getVoltage();
    }

    @Override
    @Optional.Method(modid = "IC2")
    public ic2.api.item.IElectricItemManager getManager(ItemStack stack) {
        if (ic2Manager == null) {
            ic2Manager = new MultitoolElectricManager();
        }
        return (ic2.api.item.IElectricItemManager) ic2Manager;
    }

    @Optional.Interface(iface = "ic2.api.item.IElectricItemManager", modid = "IC2")
    private static final class MultitoolElectricManager implements ic2.api.item.IElectricItemManager {
        @Override
        public double charge(ItemStack stack, double amount, int tier, boolean ignoreTransferLimit, boolean simulate) {
            if (stack == null || !(stack.getItem() instanceof ItemMeMultitoolSA) || amount <= 0) {
                return 0;
            }
            if (tier < CHARGE_TIER.toIc2Tier()) {
                return 0;
            }
            double limit = ignoreTransferLimit ? amount : Math.min(amount, CHARGE_TIER.getVoltage());
            int want = (int) Math.min(Integer.MAX_VALUE, Math.floor(limit));
            int room = MAX_CHARGE - chargeOf(stack);
            int take = Math.max(0, Math.min(want, room));
            if (take > 0 && !simulate) {
                ItemMeMultitoolSA.charge(stack, take);
            }
            return take;
        }

        @Override
        public double discharge(ItemStack stack, double amount, int tier, boolean ignoreTransferLimit, boolean externally, boolean simulate) {
            if (externally || stack == null || !(stack.getItem() instanceof ItemMeMultitoolSA) || amount <= 0) {
                return 0;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, Math.floor(amount));
            int avail = Math.max(0, Math.min(want, chargeOf(stack)));
            if (avail > 0 && !simulate) {
                ItemMeMultitoolSA.discharge(stack, avail);
            }
            return avail;
        }

        @Override
        public double getCharge(ItemStack stack) {
            return chargeOf(stack);
        }

        @Override
        public boolean canUse(ItemStack stack, double amount) {
            return chargeOf(stack) >= amount;
        }

        @Override
        public boolean use(ItemStack stack, double amount, EntityLivingBase entity) {
            int need = (int) Math.ceil(amount);
            if (chargeOf(stack) < need) {
                return false;
            }
            ItemMeMultitoolSA.discharge(stack, need);
            return true;
        }

        @Override
        public void chargeFromArmor(ItemStack stack, EntityLivingBase entity) {
            if (ic2.api.item.ElectricItem.rawManager != null && ic2.api.item.ElectricItem.rawManager != this) {
                ic2.api.item.ElectricItem.rawManager.chargeFromArmor(stack, entity);
            }
        }

        @Override
        public String getToolTip(ItemStack stack) {
            return null;
        }
    }
}
