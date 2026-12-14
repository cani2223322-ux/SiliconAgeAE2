package com.saae.tile;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.item.ItemFluidDropSA;
import com.saae.pattern.FluidPatternData;
import com.saae.pattern.FluidPatternDetails;
import com.sc.tileentity.FactoryLinkSC;
import com.sc.tileentity.FactoryMEJobsSC;
import com.sc.tileentity.FactoryMeSC;
import com.sc.tileentity.TileEntityFactoryElecSC;
import com.sc.tileentity.TileEntityFactorySC;
import com.sc.tileentity.TileEntityFactoryAdvSC;

import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridNotification;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridBlock;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.ICellContainer;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.api.util.DimensionalCoord;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Links a Silicon Age plant to AE2. Fixed lines advertise orders and keep a stock of items or fluids in ME.
 * Fluid orders use drops which become fluid again in storage. The ordinary ore plant takes selected ores
 * and exports its actual outputs. The gateway restores line switches when it is disconnected.
 */
public class TileFactoryGatewaySA extends TileEntity implements IGridBlock, ICraftingProvider, ICellContainer {

    public static final int MODE_NORMAL = 0, MODE_ME_ONLY = 1;
    /** A drop crafting option: one bucket. */
    public static final int BUCKET = 1000;
    /** Orders waiting per line at most (mB); AE2 waits past that. */
    static final int MAX_ORDER = 64 * BUCKET;
    /** The most of a stock to keep (buckets). */
    public static final int MAX_KEEP = 1000;
    /** A material is topped up to this many. */
    static final int MATERIAL_KEEP = 64;
    static final int EVERY = 20;
    static final double IDLE_POWER = 4.0;
    public static final int LINES_MAX = 32;

    public static final int ORE_FILTER_SLOTS = 27;
    private static final int ORE_BUFFER = 16, MAX_ITEM_ORDER = 4096;
    private final ItemStack[] oreFilter = new ItemStack[ORE_FILTER_SLOTS];
    private int nextOre;

    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;
    private FactoryMeSC plant;
    private String gatewayId = "";
    private boolean grouped;

    String gatewayId() {
        if (gatewayId.isEmpty()) { gatewayId = FactoryGroupsSA.id(); markDirty(); }
        return gatewayId;
    }
    boolean hasLocalOrders() {
        for (int n : order) if (n > 0) return true;
        return false;
    }
    void grouped(boolean value) {
        if (value != grouped) {
            giveBack();
            grouped = value;
            patternsChanged = true;
            markDirty();
        }
    }
    public boolean grouped() { return grouped; }
    boolean tokensAvailable() { return plant != null && !grouped; }
    protected boolean patternsChanged = true;
    private long previousMissingMachines;
    private long previousOfferMask = -1L;
    private int previousBlockerSig = Integer.MIN_VALUE;
    private String plantKey = "";

    /** Sputter target variant chosen by the player for electronics plants: 0=Cu, 1=Al, 2=W. */
    public int sputterTarget;
    /** Auto-craft missing raw materials (1 stack), feed fluids (4 buckets), and tools via AE2 when empty in ME. */
    public boolean autoCraft;
    /** Bridge mode: drain gases from the attached bridge back into ME instead of feeding. */
    public boolean bridgeDrain;
    /** Bridge mode: bitmask of enabled gases (bits 0..5 = He, Ar, Kr, D, D2O, SM). */
    public int bridgeGasMask = 0x3F;
    /** Bridge mode: cached ME fluid stock for the 6 bridge gases (mB). */
    public final long[] bridgeMeHas = new long[6];
    private com.sc.tileentity.TileEntityBridgeControllerSC bridge;
    static final int SUPPLY_ITEM_BATCH = MATERIAL_KEEP;
    static final int SUPPLY_LOW_THRESHOLD = 16;
    static final int SUPPLY_FLUID_BATCH = 4 * BUCKET;
    private static final int SUPPLY_COOLDOWN_OK = 40;
    private static final int SUPPLY_COOLDOWN_FAIL = 200;
    private static final int TOOL_CRAFT_AGAIN = 100;
    private java.util.concurrent.Future<appeng.api.networking.crafting.ICraftingJob> toolJob;
    private ItemStack toolAsked;
    private long toolAskedAt = -TOOL_CRAFT_AGAIN;
    private long toolSubmittedAt = -100;
    private boolean toolFailed;
    private int toolCraftingMask;
    private int cachedToolMeMask;
    private java.util.concurrent.Future<appeng.api.networking.crafting.ICraftingJob> supplyJob;
    private String supplyAskedKey;
    private ItemStack supplyAskedSample;
    private int supplyAskedAmount;
    private final java.util.Map<String, Long> supplyCooldownUntil = new java.util.HashMap<String, Long>();

    /** Pending result and requested stock: pieces for items, mB and buckets respectively for fluids. */
    final int[] order = new int[LINES_MAX], keep = new int[LINES_MAX];
    /** The plant's switches before «Только задания МЭ» (bit per line), -1: not taken over. */
    private long saved = -1;
    /** Normal mode: the lines the gateway itself switched on for an order or the stock - switched off again when done. */
    private long forced;
    public int mode = MODE_NORMAL;
    public boolean feed = true;
    /** Feeding: the crushed ore first (else the dust - the plant's main material); the other one when the network has none of it. */
    public boolean feedOre;
    /** «Побочные»: what the plant holds of the lines that are off (made on the way by the lines that run) goes into the ME fluid storage. */
    public boolean byproducts;

    public void toggleByproducts() {
        byproducts = !byproducts;
        markDirty();
    }
    /** Client: what the screen shows (set by the container). */
    public final int[] meHas = new int[LINES_MAX];

    // ---- the plant ----

    /** The plant this stands against (null - none). */
    public FactoryMeSC plant() {
        return plant;
    }

    private FactoryMeSC findPlant() {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int x = xCoord + d.offsetX, y = yCoord + d.offsetY, z = zCoord + d.offsetZ;
            TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
            if (te instanceof FactoryMeSC) {
                return (FactoryMeSC) te;
            }
            if (te instanceof FactoryLinkSC.Part) {
                TileEntityFactorySC c = ((FactoryLinkSC.Part) te).link().controller();
                if (c instanceof FactoryMeSC) {
                    return (FactoryMeSC) c;
                }
            }
        }
        return null;
    }

    /** Adjacent Ground / Space Bridge controller (directly or via any linked bridge part such as a Gas Port). */
    public com.sc.tileentity.TileEntityBridgeControllerSC bridge() {
        return bridge;
    }

    public boolean hasBridgeTarget() {
        return plant == null && findBridge() != null;
    }

    public com.sc.tileentity.TileEntityBridgeControllerSC findBridge() {
        if (worldObj == null) {
            return null;
        }
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int x = xCoord + d.offsetX, y = yCoord + d.offsetY, z = zCoord + d.offsetZ;
            TileEntity te = worldObj.blockExists(x, y, z) ? worldObj.getTileEntity(x, y, z) : null;
            if (te instanceof com.sc.tileentity.TileEntityBridgeControllerSC) {
                return (com.sc.tileentity.TileEntityBridgeControllerSC) te;
            }
            if (te instanceof com.sc.tileentity.IBridgePartSC) {
                int[] pos = ((com.sc.tileentity.IBridgePartSC) te).controllerPos();
                if (pos != null && pos.length == 3 && worldObj.blockExists(pos[0], pos[1], pos[2])) {
                    TileEntity ctrl = worldObj.getTileEntity(pos[0], pos[1], pos[2]);
                    if (ctrl instanceof com.sc.tileentity.TileEntityBridgeControllerSC
                            && ((com.sc.tileentity.TileEntityBridgeControllerSC) ctrl).countsPart(x, y, z)) {
                        return (com.sc.tileentity.TileEntityBridgeControllerSC) ctrl;
                    }
                }
            }
        }
        return null;
    }

    public void toggleBridgeDrain() {
        bridgeDrain = !bridgeDrain;
        markDirty();
    }

    public void toggleBridgeGas(int index) {
        if (index >= 0 && index < com.sc.bridge.BridgeMathSC.GASES.length) {
            bridgeGasMask ^= (1 << index);
            markDirty();
        }
    }

    /** Full live status snapshot of the attached Ground / Space Bridge for the Gateway and Multicontroller GUIs. */
    public NBTTagCompound bridgeSnapshot() {
        NBTTagCompound n = new NBTTagCompound();
        com.sc.tileentity.TileEntityBridgeControllerSC b = bridge != null && !bridge.isInvalid() ? bridge : findBridge();
        n.setBoolean("online", online());
        n.setBoolean("grouped", grouped);
        n.setBoolean("feed", feed);
        n.setBoolean("autoCraft", autoCraft);
        n.setBoolean("drain", bridgeDrain);
        n.setInteger("gasMask", bridgeGasMask);
        n.setBoolean("hasBridge", b != null);
        if (b == null) {
            return n;
        }
        com.sc.bridge.BridgeStructureSC.Scan sc = b.getScan();
        n.setBoolean("valid", sc != null && sc.valid);
        n.setInteger("kind", b.bridgeKind());
        n.setString("bridgeName", b.getBridgeName() == null ? "" : b.getBridgeName());
        n.setString("bridgePos", (b.getWorldObj() == null ? 0 : b.getWorldObj().provider.dimensionId)
                + " / " + b.xCoord + ", " + b.yCoord + ", " + b.zCoord);
        n.setBoolean("powerOn", b.isPowerOn());
        n.setBoolean("open", b.isOpen());
        n.setInteger("lifeLeft", b.getLifeLeft());
        n.setInteger("coolTicks", b.getCoolTicks());
        n.setBoolean("calibrated", b.isCalibrated());
        n.setBoolean("overheat", b.isOverheatLocked());
        n.setBoolean("gasOut", b.isGasOut());
        n.setInteger("stability", b.getStability());
        n.setInteger("wear", b.getWear());
        n.setInteger("heat", b.getHeat());
        n.setLong("eu", b.capacitorEnergy());
        n.setLong("euMax", b.capacitorMax());
        int gasCount = com.sc.bridge.BridgeMathSC.GASES.length;
        int[] tanks = new int[gasCount];
        int[] caps = new int[gasCount];
        for (int i = 0; i < gasCount; i++) {
            tanks[i] = b.tankAmount(i);
            caps[i] = b.tankCapacity(i);
            n.setLong("me" + i, i < bridgeMeHas.length ? bridgeMeHas[i] : 0L);
        }
        n.setIntArray("tanks", tanks);
        n.setIntArray("caps", caps);
        int[] tgt = b.getTarget();
        boolean hasTgt = tgt != null && tgt.length >= 4 && (tgt[0] != 0 || tgt[2] != 0 || tgt[1] != com.sc.tileentity.TileEntityBridgeControllerSC.AUTO_Y);
        n.setBoolean("targetSet", hasTgt);
        if (tgt != null && tgt.length >= 4) {
            n.setInteger("tx", tgt[0]);
            n.setInteger("ty", tgt[1]);
            n.setInteger("tz", tgt[2]);
            n.setInteger("tdim", tgt[3]);
        }
        NBTTagList bmList = new NBTTagList();
        List<NBTTagCompound> bms = b.getBookmarks();
        if (bms != null) {
            for (NBTTagCompound bm : bms) {
                if (bm != null) {
                    bmList.appendTag(bm.copy());
                }
            }
        }
        n.setTag("bookmarks", bmList);
        return n;
    }

    /** Executes a bridge gateway / multicontroller action with ME security + bridge permission checks. */
    public boolean performBridgeAction(EntityPlayer player, int action, int arg) {
        if (player == null || !canConfigure(this, player)) {
            return false;
        }
        switch (action) {
            case com.saae.gui.BridgeActionSA.ACT_TOGGLE_FEED:
                feed = !feed;
                markDirty();
                return true;
            case com.saae.gui.BridgeActionSA.ACT_TOGGLE_AUTOCRAFT:
                autoCraft = !autoCraft;
                supplyCooldownUntil.clear();
                markDirty();
                return true;
            case com.saae.gui.BridgeActionSA.ACT_TOGGLE_DRAIN:
                toggleBridgeDrain();
                return true;
            case com.saae.gui.BridgeActionSA.ACT_TOGGLE_GAS:
                toggleBridgeGas(arg);
                return true;
            default:
                break;
        }
        com.sc.tileentity.TileEntityBridgeControllerSC b = bridge != null && !bridge.isInvalid() ? bridge : findBridge();
        if (b == null) {
            return false;
        }
        if (!b.allowed(player)) {
            player.addChatMessage(new net.minecraft.util.ChatComponentTranslation("sc.bridge.refuse.access", b.getOwner()));
            return false;
        }
        switch (action) {
            case com.saae.gui.BridgeActionSA.ACT_POWER:
                b.setPowerOn(!b.isPowerOn());
                return true;
            case com.saae.gui.BridgeActionSA.ACT_OPEN:
                b.tryOpen(player);
                return true;
            case com.saae.gui.BridgeActionSA.ACT_CLOSE:
                if (b.isOpen()) {
                    b.closePortal("sc.bridge.journal.closed");
                }
                return true;
            case com.saae.gui.BridgeActionSA.ACT_CALIBRATE:
                b.calibrate(player);
                return true;
            case com.saae.gui.BridgeActionSA.ACT_REPAIR:
                b.repair(player);
                return true;
            case com.saae.gui.BridgeActionSA.ACT_SELECT_BOOKMARK: {
                List<NBTTagCompound> bms = b.getBookmarks();
                if (bms != null && arg >= 0 && arg < bms.size()) {
                    int[] p = bms.get(arg).getIntArray("p");
                    if (p != null && p.length >= 4) {
                        b.setTarget(p[0], p[1], p[2], p[3]);
                        return true;
                    }
                }
                return false;
            }
            default:
                return false;
        }
    }

    /** Feeds all 6 gases from ME (with optional AE2 autocraft) or drains them back into ME for an attached Bridge. */
    private void workBridge(IGrid g, IStorageGrid sg) {
        if (bridge == null || bridge.isInvalid() || g == null || sg == null) {
            return;
        }
        IMEMonitor<IAEFluidStack> fluids = sg.getFluidInventory();
        for (int i = 0; i < com.sc.bridge.BridgeMathSC.GASES.length; i++) {
            Fluid f = com.sc.bridge.BridgeMathSC.GASES[i].fluidOf();
            bridgeMeHas[i] = fluids == null || f == null ? 0L : has(fluids, f);
        }
        pollSupplyJob(g);
        if (fluids == null) {
            return;
        }
        MachineSource src = new MachineSource(this);
        if (bridgeDrain) {
            if (!bridge.isGasOut()) {
                return;
            }
            for (int i = 0; i < com.sc.bridge.BridgeMathSC.GASES.length; i++) {
                if ((bridgeGasMask & (1 << i)) == 0) {
                    continue;
                }
                Fluid f = com.sc.bridge.BridgeMathSC.GASES[i].fluidOf();
                if (f == null) {
                    continue;
                }
                int avail = bridge.drainTank(i, BYPRODUCT_STEP, false);
                if (avail <= 0) {
                    continue;
                }
                IAEFluidStack left = fluids.injectItems(
                        AEApi.instance().storage().createFluidStack(new FluidStack(f, avail)),
                        Actionable.MODULATE, src);
                int moved = avail - (left == null ? 0 : (int) left.getStackSize());
                if (moved > 0) {
                    bridge.drainTank(i, moved, true);
                    bridgeMeHas[i] += moved;
                }
            }
            return;
        }
        if (!feed) {
            return;
        }
        for (int i = 0; i < com.sc.bridge.BridgeMathSC.GASES.length; i++) {
            if ((bridgeGasMask & (1 << i)) == 0) {
                continue;
            }
            Fluid f = com.sc.bridge.BridgeMathSC.GASES[i].fluidOf();
            if (f == null) {
                continue;
            }
            int room = bridge.fillTank(i, BYPRODUCT_STEP, false);
            if (room <= 0) {
                continue;
            }
            IAEFluidStack got = fluids.extractItems(
                    AEApi.instance().storage().createFluidStack(new FluidStack(f, room)),
                    Actionable.MODULATE, src);
            if (got != null && got.getStackSize() > 0) {
                int amount = (int) got.getStackSize();
                int used = bridge.fillTank(i, amount, true);
                if (used < amount) {
                    fluids.injectItems(
                            AEApi.instance().storage().createFluidStack(new FluidStack(f, amount - used)),
                            Actionable.MODULATE, src);
                }
                bridgeMeHas[i] = Math.max(0L, bridgeMeHas[i] - used);
            }
        }
        if (autoCraft && supplyJob == null) {
            appeng.api.networking.crafting.ICraftingGrid cg =
                    (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
            if (cg != null) {
                for (int i = 0; i < com.sc.bridge.BridgeMathSC.GASES.length; i++) {
                    if ((bridgeGasMask & (1 << i)) == 0) {
                        continue;
                    }
                    Fluid f = com.sc.bridge.BridgeMathSC.GASES[i].fluidOf();
                    if (f == null) {
                        continue;
                    }
                    int room = bridge.tankCapacity(i) - bridge.tankAmount(i);
                    if (room < BUCKET || has(fluids, f) >= BUCKET) {
                        continue;
                    }
                    int want = Math.min(SUPPLY_FLUID_BATCH, (room / BUCKET) * BUCKET);
                    if (want <= 0) {
                        continue;
                    }
                    ItemStack drop = ItemFluidDropSA.of(f, 1);
                    if (requestSupplyCraft(g, cg, "fluid:" + f.getName(), drop, want, src)) {
                        return;
                    }
                }
            }
        }
    }

    /** The plant's name for the screen ("" - none). */
    public String plantName() {
        if (!(plant instanceof TileEntity)) {
            return "";
        }
        TileEntity te = (TileEntity) plant;
        return new ItemStack(te.getBlockType(), 1, te.getBlockMetadata()).getDisplayName();
    }

    public int lines() {
        return plant == null ? 0 : Math.min(LINES_MAX, plant.meLines());
    }

    public boolean oreMode() {
        return supportsOreFilter(plant);
    }

    /** The server chooses the window before the client creates its container. */
    public boolean hasOreFilterTarget() {
        return supportsOreFilter(findPlant());
    }

    /** The plant has a line for any ore: the ore list (the ordinary plant - only it; the Improved one - a tab beside its ingot lines). */
    public static boolean supportsOreFilter(FactoryMeSC factory) {
        if (factory instanceof com.sc.tileentity.TileEntityFactoryAdvSC) {
            return true;
        }
        if (!(factory instanceof TileEntityFactorySC)) {
            return false;
        }
        return optionalFlag(ORE_LINE, factory, factory.meLines() == 0);
    }

    /** Only the ore list (the ordinary plant), no lines to order. */
    public boolean oreOnly() {
        return oreMode() && lines() == 0;
    }

    public boolean hasOreList() {
        for (ItemStack s : oreFilter) {
            if (s != null) {
                return true;
            }
        }
        return false;
    }

    public boolean hasOreLineSwitch() {
        return plant instanceof com.sc.tileentity.TileEntityFactoryAdvSC;
    }

    /** The plant's ores' line switch (the Improved plant; the ordinary one has the plant's own switch). */
    public boolean oreLineOn() {
        if (hasOreLineSwitch()) {
            com.sc.tileentity.TileEntityFactoryAdvSC factory = (com.sc.tileentity.TileEntityFactoryAdvSC) plant;
            return factory.info(factory.ORES, factory.INFO_ON) != 0;
        }
        if (!oreMode()) {
            return false;
        }
        TileEntityFactorySC factory = (TileEntityFactorySC) plant;
        // The ordinary plant uses its main switch, including on the v65 core.
        return lines() == 0 ? !factory.off() : optionalFlag(ORE_ON, factory, false);
    }

    public void toggleOreLine() {
        if (hasOreLineSwitch()) {
            ((com.sc.tileentity.TileEntityFactoryAdvSC) plant).toggleLine(com.sc.tileentity.TileEntityFactoryAdvSC.ORES);
        }
    }

    // Released cores through pack v70 keep the same check private and use factory line numbers (ore = 0).
    private static final Method ORE_LINE = optionalMethod("meOreLine");
    private static final Method ORE_ON = optionalMethod("meOreLineOn");
    private static final Method ORE_PROCESS = optionalMethod("meCanProcessOre", ItemStack.class);
    private static final Method MATERIAL_WANTED = optionalMethod("meMaterialWanted", Integer.TYPE);

    private static Method optionalMethod(String name, Class<?>... types) {
        try { return TileEntityFactorySC.class.getMethod(name, types); }
        catch (NoSuchMethodException absent) { return null; }
    }

    private static boolean optionalFlag(Method method, Object target, boolean fallback, Object... args) {
        if (method == null) return fallback;
        try { return Boolean.TRUE.equals(method.invoke(target, args)); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(method.getName(), e); }
    }

    private static Method findMachineCheck() {
        try {
            return TileEntityFactoryAdvSC.class.getMethod("meLineLacks", int.class);
        } catch (NoSuchMethodException oldCore) {
            try {
                Method check = TileEntityFactoryAdvSC.class.getDeclaredMethod("lacks", int.class);
                check.setAccessible(true);
                return check;
            } catch (NoSuchMethodException unavailable) {
                return null;
            }
        }
    }

    private static final Method MACHINE_CHECK = findMachineCheck();

    /** First missing machine, including lines switched off until an ME order arrives. */
    public int lineLacks(int line) {
        if (!(plant instanceof TileEntityFactoryAdvSC) || line < 0 || line >= lines()) {
            return -1;
        }
        if (MACHINE_CHECK != null) {
            int index = "lacks".equals(MACHINE_CHECK.getName()) ? line + 1 : line;
            try {
                return ((Integer) MACHINE_CHECK.invoke(plant, index)).intValue();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read factory line equipment", e);
            }
        }
        int state = ((TileEntityFactoryAdvSC) plant).info(line + 1, TileEntityFactoryAdvSC.INFO_STATE);
        return (state & 255) == TileEntityFactoryAdvSC.L_NO_MACHINE ? state >>> 8 : -1;
    }

    public boolean isElectronicsPlant() {
        return plant instanceof TileEntityFactoryElecSC;
    }

    public void cycleSputterTarget() {
        sputterTarget = (sputterTarget + 1) % 3;
        if (node != null && node.getGrid() != null) {
            IGrid g = node.getGrid();
            refreshToolMeMask(g, (IStorageGrid) g.getCache(IStorageGrid.class));
        } else {
            cachedToolMeMask = 0;
        }
        patternsChanged = true;
        markDirty();
    }

    private void refreshToolMeMask(IGrid g, IStorageGrid sg) {
        if (!(plant instanceof TileEntityFactoryElecSC) || !feed || g == null || sg == null) {
            cachedToolMeMask = 0;
            return;
        }
        TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
        int mask = 0;
        for (int col = 0; col < elec.tools(); col++) {
            ItemStack sample = TileEntityFactoryElecSC.meToolSample(col, sputterTarget);
            if (toolAvailableInME(g, sg, sample)) {
                mask |= 1 << col;
            }
        }
        cachedToolMeMask = mask;
    }

    public int toolCraftingForLine(int line) {
        if (!(plant instanceof TileEntityFactoryElecSC) || toolCraftingMask == 0) {
            return 0;
        }
        TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
        int mask = elec.meToolMask(line) & toolCraftingMask;
        if (mask == 0) {
            return 0;
        }
        for (int c = 0; c < elec.tools(); c++) {
            if ((mask & (1 << c)) != 0) {
                return c + 1;
            }
        }
        return 0;
    }

    public int displayOrder(int line) {
        if (line < 0 || line >= LINES_MAX) {
            return 0;
        }
        if (!grouped) {
            return order[line];
        }
        if (plant instanceof TileEntityFactoryAdvSC) {
            FactoryMEJobsSC j = FactoryMEJobsSC.of((TileEntityFactoryAdvSC) plant);
            return Math.max(0, j.target(line) - j.delivered(line));
        }
        if (plant instanceof TileEntityFactorySC) {
            try {
                FactoryMEJobsSC j = FactoryMEJobsSC.of((TileEntityFactorySC) plant);
                if (j != null) {
                    return Math.max(0, j.target(line) - j.delivered(line));
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    public int lineLackForUi(int line) {
        if (plant instanceof TileEntityFactoryElecSC) {
            try {
                FactoryMEJobsSC j = FactoryMEJobsSC.of((TileEntityFactorySC) plant);
                return j == null ? -1 : j.lack(line);
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    public boolean canOfferLine(int line) {
        if (plant == null || !online() || line < 0 || line >= lines()) {
            return false;
        }
        if (plant instanceof TileEntityFactoryElecSC) {
            if (!((TileEntityFactoryElecSC) plant).meWorking()) {
                return false;
            }
        } else if (plant instanceof TileEntityFactorySC) {
            TileEntityFactorySC sc = (TileEntityFactorySC) plant;
            if (sc.off() || (sc.getWorldObj() != null && !sc.formed())) {
                return false;
            }
        }
        if (lineLacks(line) >= 0) {
            return false;
        }
        if (plant instanceof TileEntityFactorySC && !(plant instanceof TileEntityFactoryAdvSC)) {
            try {
                FactoryMEJobsSC j = FactoryMEJobsSC.of((TileEntityFactorySC) plant);
                if (j != null && j.missingMachine(line) >= 0) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
        }
        if (plant instanceof TileEntityFactoryElecSC) {
            TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
            int mask = elec.meToolMask(line);
            for (int col = 0; col < elec.tools(); col++) {
                if ((mask & (1 << col)) == 0) {
                    continue;
                }
                if (elec.meHasTool(col, false) || elec.meHasTool(col, true)) {
                    continue;
                }
                if (!feed || (cachedToolMeMask & (1 << col)) == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private long offerMask() {
        long mask = 0L;
        int n = lines();
        for (int l = 0; l < n; l++) {
            if (canOfferLine(l)) {
                mask |= 1L << l;
            }
        }
        return mask;
    }

    /**
     * Missing requirements for an electronics line when it cannot be offered as ready.
     * Returns null when the plant is not an online formed electronics plant, or empty list when ready.
     */
    public List<ItemStack> lineBlockers(int line) {
        if (!(plant instanceof TileEntityFactoryElecSC) || !online() || line < 0 || line >= lines()) {
            return null;
        }
        TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
        if (!elec.formed()) {
            return null;
        }
        if (canOfferLine(line)) {
            return Collections.emptyList();
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (elec.off()) {
            out.add(ItemFluidDropSA.blocker("saae.blocker.off", null));
        }
        int missing = -1;
        try {
            FactoryMEJobsSC j = FactoryMEJobsSC.of(elec);
            if (j != null) {
                missing = j.missingMachine(line);
            }
        } catch (Throwable ignored) {
        }
        if (missing >= 0) {
            com.sc.machine.MachineType mt = elec.kind(missing);
            String mKey = mt == null ? "sc.gui.factory.line.kinds." + missing
                    : new ItemStack(com.sc.block.BlockMachineSC.blockFor(mt), 1, com.sc.block.BlockMachineSC.metaFor(mt)).getUnlocalizedName() + ".name";
            out.add(ItemFluidDropSA.blocker("saae.blocker.nomachine", mKey));
        }
        int mask = elec.meToolMask(line);
        for (int col = 0; col < elec.tools(); col++) {
            if ((mask & (1 << col)) == 0) {
                continue;
            }
            if (elec.meHasTool(col, false) || elec.meHasTool(col, true)) {
                continue;
            }
            if (feed) {
                if ((cachedToolMeMask & (1 << col)) == 0) {
                    ItemStack sample = TileEntityFactoryElecSC.meToolSample(col, sputterTarget);
                    if (sample != null) {
                        sample.stackSize = 1;
                        out.add(sample);
                    }
                }
            } else {
                out.add(ItemFluidDropSA.blocker("saae.blocker.nofeed", "sc.gui.factory.elec.tool." + col));
            }
        }
        if (out.isEmpty()) {
            out.add(ItemFluidDropSA.blocker("saae.blocker.generic", null));
        }
        if (out.size() > FluidPatternData.MAX_IN) {
            return new ArrayList<ItemStack>(out.subList(0, FluidPatternData.MAX_IN));
        }
        return out;
    }

    /** Compact change-detection signature for electronics line blockers. */
    public int blockerSignature() {
        if (!(plant instanceof TileEntityFactoryElecSC) || !online()) {
            return 0;
        }
        TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
        if (!elec.formed()) {
            return 0;
        }
        int h = 17;
        h = 31 * h + (elec.off() ? 1 : 0);
        h = 31 * h + (feed ? 1 : 0);
        h = 31 * h + (autoCraft ? 1 : 0);
        h = 31 * h + sputterTarget;
        h = 31 * h + cachedToolMeMask;
        h = 31 * h + (elec instanceof com.sc.tileentity.TileEntityFactoryElecAdvSC
                && ((com.sc.tileentity.TileEntityFactoryElecAdvSC) elec).canMakeProcessorWafers() ? 1 : 0);
        int toolBits = 0;
        for (int col = 0; col < elec.tools(); col++) {
            if (elec.meHasTool(col, false) || elec.meHasTool(col, true)) {
                toolBits |= 1 << col;
            }
        }
        h = 31 * h + toolBits;
        FactoryMEJobsSC j = null;
        try {
            j = FactoryMEJobsSC.of(elec);
        } catch (Throwable ignored) {
        }
        int n = lines();
        for (int l = 0; l < n; l++) {
            h = 31 * h + (j == null ? -1 : j.missingMachine(l));
        }
        return h;
    }

    private boolean toolAvailableInME(IGrid g, IStorageGrid sg, ItemStack sample) {
        if (sample == null || g == null || sg == null) {
            return false;
        }
        IAEItemStack req = AEApi.instance().storage().createItemStack(sample);
        if (req == null) {
            return false;
        }
        req.setStackSize(1);
        IAEItemStack stored = sg.getItemInventory().getStorageList().findPrecise(req);
        if (stored != null && stored.getStackSize() > 0) {
            return true;
        }
        if (!autoCraft) {
            return false;
        }
        appeng.api.networking.crafting.ICraftingGrid cg =
                (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
        if (cg == null) {
            return false;
        }
        return com.saae.util.CraftCheckSA.isInAnyCpu(cg, req) || !cg.getCraftingFor(req, null, 0, worldObj).isEmpty();
    }

    private void pollToolJob(IGrid g) {
        if (toolJob == null || !toolJob.isDone()) {
            return;
        }
        try {
            appeng.api.networking.crafting.ICraftingJob job = toolJob.get();
            if (job != null && !job.isSimulation()) {
                appeng.api.networking.crafting.ICraftingGrid cg =
                        (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
                if (cg != null) {
                    appeng.api.networking.crafting.ICraftingLink link =
                            cg.submitJob(job, null, null, false, new MachineSource(this));
                    if (toolAsked != null) {
                        com.saae.util.CraftCheckSA.trackLink(toolLinks,
                                net.minecraft.item.Item.getIdFromItem(toolAsked.getItem()) + ":" + toolAsked.getItemDamage(), link);
                    }
                    toolSubmittedAt = worldObj.getTotalWorldTime();
                    toolFailed = false;
                }
            } else {
                toolAskedAt = worldObj.getTotalWorldTime();
                toolFailed = true;
            }
        } catch (Exception e) {
            toolAskedAt = worldObj.getTotalWorldTime();
            toolFailed = true;
        }
        toolJob = null;
    }

    private boolean askToolCraft(IGrid g, ItemStack sample, MachineSource src) {
        if (sample == null || g == null) {
            return false;
        }
        appeng.api.networking.crafting.ICraftingGrid cg =
                (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
        if (cg == null) {
            return false;
        }
        IAEItemStack req = AEApi.instance().storage().createItemStack(sample);
        if (req == null) {
            return false;
        }
        req.setStackSize(1);
        String tKey = net.minecraft.item.Item.getIdFromItem(sample.getItem()) + ":" + sample.getItemDamage();
        boolean same = toolAsked != null && toolAsked.isItemEqual(sample);
        if (com.saae.util.CraftCheckSA.isLinkActive(cg, toolLinks, tKey)
                || com.saae.util.CraftCheckSA.isInAnyCpu(cg, req)
                || same && (toolJob != null || worldObj.getTotalWorldTime() - toolSubmittedAt < 40)) {
            return true;
        }
        if (same && toolFailed && worldObj.getTotalWorldTime() - toolAskedAt < TOOL_CRAFT_AGAIN) {
            return false;
        }
        if (toolJob != null || cg.getCraftingFor(req, null, 0, worldObj).isEmpty()) {
            return false;
        }
        toolAsked = sample.copy();
        toolAskedAt = worldObj.getTotalWorldTime();
        toolFailed = false;
        toolJob = cg.beginCraftingJob(worldObj, g, src, req, new appeng.api.networking.crafting.ICraftingCallback() {
            @Override
            public void calculationComplete(appeng.api.networking.crafting.ICraftingJob job) {
            }
        });
        return true;
    }

    /** Keeps active and spare tool slots stocked (from ME or AE2 autocrafting) for active/ordered lines of electronics plants. */
    private void maintainElectronicsTools(IGrid g, IStorageGrid sg) {
        if (!(plant instanceof TileEntityFactoryElecSC) || g == null || sg == null) {
            toolCraftingMask = 0;
            return;
        }
        pollToolJob(g);
        if (!feed) {
            toolCraftingMask = 0;
            return;
        }
        TileEntityFactoryElecSC elec = (TileEntityFactoryElecSC) plant;
        int neededCols = 0;
        int n = lines();
        for (int l = 0; l < n; l++) {
            boolean active = (!grouped && (order[l] > 0 || keep[l] > 0)) || plant.meLineOn(l) || displayOrder(l) > 0;
            if (active) {
                neededCols |= elec.meToolMask(l);
            }
        }
        if (neededCols == 0) {
            toolCraftingMask = 0;
            return;
        }
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        MachineSource src = new MachineSource(this);
        int craftingMask = 0;
        // Pass 0: fill active tool slots first; Pass 1: fill spare tool slots.
        for (int pass = 0; pass < 2; pass++) {
            boolean spare = pass == 1;
            for (int col = 0; col < elec.tools(); col++) {
                if ((neededCols & (1 << col)) == 0 || elec.meHasTool(col, spare)) {
                    continue;
                }
                ItemStack sample = TileEntityFactoryElecSC.meToolSample(col, sputterTarget);
                if (sample == null) {
                    continue;
                }
                IAEItemStack req = AEApi.instance().storage().createItemStack(sample).setStackSize(1);
                IAEItemStack got = items.extractItems(req, Actionable.MODULATE, src);
                if (got != null && got.getStackSize() > 0) {
                    ItemStack toPlant = got.getItemStack();
                    toPlant.stackSize = (int) got.getStackSize();
                    if (!elec.meInsertTool(col, spare, toPlant) || toPlant.stackSize > 0) {
                        if (toPlant.stackSize > 0) {
                            putItems(items, toPlant, toPlant.stackSize, src);
                        }
                    } else if (toolAsked != null && toolAsked.isItemEqual(sample)) {
                        toolAsked = null;
                        toolSubmittedAt = -100;
                        toolFailed = false;
                    }
                    continue;
                }
                if (autoCraft && askToolCraft(g, sample, src)) {
                    craftingMask |= 1 << col;
                }
            }
        }
        toolCraftingMask = craftingMask;
    }

    /** True when the attached plant has any active line, pending order, unmet keep target, or active ore line. */
    private boolean hasActivePlantWork() {
        if (plant == null) {
            return false;
        }
        if (oreOnly()) {
            return hasOreList();
        }
        if (hasOreLineSwitch() && oreLineOn() && hasOreList()) {
            return true;
        }
        int n = lines();
        for (int l = 0; l < n; l++) {
            if (plant.meLineOn(l) || displayOrder(l) > 0) {
                return true;
            }
            if (!grouped && keep[l] > 0) {
                int target = itemLines() ? keep[l] : keep[l] * BUCKET;
                if (meHas[l] < target) {
                    return true;
                }
            }
        }
        return false;
    }

    private final java.util.Map<String, appeng.api.networking.crafting.ICraftingLink> toolLinks =
            new java.util.HashMap<String, appeng.api.networking.crafting.ICraftingLink>();
    private final java.util.Map<String, appeng.api.networking.crafting.ICraftingLink> supplyLinks =
            new java.util.HashMap<String, appeng.api.networking.crafting.ICraftingLink>();

    private void pollSupplyJob(IGrid g) {
        if (supplyJob == null || !supplyJob.isDone()) {
            return;
        }
        long now = worldObj == null ? 0L : worldObj.getTotalWorldTime();
        try {
            appeng.api.networking.crafting.ICraftingJob job = supplyJob.get();
            if (job != null && !job.isSimulation()) {
                appeng.api.networking.crafting.ICraftingGrid cg =
                        (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
                if (cg != null) {
                    appeng.api.networking.crafting.ICraftingLink link =
                            cg.submitJob(job, null, null, false, new MachineSource(this));
                    if (supplyAskedKey != null) {
                        com.saae.util.CraftCheckSA.trackLink(supplyLinks, supplyAskedKey, link);
                        supplyCooldownUntil.put(supplyAskedKey, now + SUPPLY_COOLDOWN_OK);
                    }
                }
            } else if (supplyAskedKey != null) {
                int fallback = supplyAskedKey.startsWith("fluid:")
                        ? (supplyAskedAmount > BUCKET ? BUCKET : 0)
                        : (supplyAskedAmount > 16 ? 16 : 0);
                if (fallback > 0 && supplyAskedSample != null) {
                    appeng.api.networking.crafting.ICraftingGrid cg =
                            (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
                    IAEItemStack req = cg == null ? null : AEApi.instance().storage().createItemStack(supplyAskedSample);
                    if (req != null) {
                        req.setStackSize(fallback);
                        supplyAskedAmount = fallback;
                        supplyJob = cg.beginCraftingJob(worldObj, g, new MachineSource(this), req,
                                new appeng.api.networking.crafting.ICraftingCallback() {
                                    @Override
                                    public void calculationComplete(appeng.api.networking.crafting.ICraftingJob j2) {
                                    }
                                });
                        return;
                    }
                }
                supplyCooldownUntil.put(supplyAskedKey, now + SUPPLY_COOLDOWN_FAIL);
            }
        } catch (Exception e) {
            if (supplyAskedKey != null) {
                supplyCooldownUntil.put(supplyAskedKey, now + SUPPLY_COOLDOWN_FAIL);
            }
        }
        supplyJob = null;
        supplyAskedKey = null;
        supplyAskedSample = null;
        supplyAskedAmount = 0;
    }

    private boolean requestSupplyCraft(IGrid g, appeng.api.networking.crafting.ICraftingGrid cg,
            String key, ItemStack sample, int amount, MachineSource src) {
        if (supplyJob != null || sample == null || amount <= 0) {
            return false;
        }
        if (com.saae.util.CraftCheckSA.isLinkActive(cg, supplyLinks, key)) {
            return false;
        }
        long now = worldObj == null ? 0L : worldObj.getTotalWorldTime();
        Long until = supplyCooldownUntil.get(key);
        if (until != null && now < until.longValue()) {
            return false;
        }
        IAEItemStack probe = AEApi.instance().storage().createItemStack(sample);
        if (probe == null) {
            return false;
        }
        probe.setStackSize(1);
        if (com.saae.util.CraftCheckSA.isInAnyCpu(cg, probe) || cg.getCraftingFor(probe, null, 0, worldObj).isEmpty()) {
            return false;
        }
        IAEItemStack req = probe.copy();
        req.setStackSize(amount);
        supplyAskedKey = key;
        supplyAskedSample = sample.copy();
        supplyAskedAmount = amount;
        supplyJob = cg.beginCraftingJob(worldObj, g, src, req, new appeng.api.networking.crafting.ICraftingCallback() {
            @Override
            public void calculationComplete(appeng.api.networking.crafting.ICraftingJob job) {
            }
        });
        return true;
    }

    /**
     * Universal supply autocrafting for all plants (chemistry, electronics, ore/metallurgy):
     * when enabled alongside feeding and the plant has active work, requests 1 stack (64) of any missing
     * solid raw material or 4 buckets (4000 mB) of any missing feed fluid whose ME stock is depleted.
     */
    private void maintainSupplyAutocraft(IGrid g, IStorageGrid sg) {
        if (g == null || sg == null || plant == null) {
            return;
        }
        pollSupplyJob(g);
        if (!feed || !autoCraft || !plant.meWorking() || supplyJob != null || !hasActivePlantWork()) {
            return;
        }
        appeng.api.networking.crafting.ICraftingGrid cg =
                (appeng.api.networking.crafting.ICraftingGrid) g.getCache(appeng.api.networking.crafting.ICraftingGrid.class);
        if (cg == null) {
            return;
        }
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        IMEMonitor<IAEFluidStack> fluids = sg.getFluidInventory();
        MachineSource src = new MachineSource(this);

        // 1. Solid raw materials (1 stack = 64)
        boolean internalProcWafers = plant instanceof com.sc.tileentity.TileEntityFactoryElecAdvSC
                && ((com.sc.tileentity.TileEntityFactoryElecAdvSC) plant).canMakeProcessorWafers();
        for (int m = 0; m < plant.meMaterials(); m++) {
            if (internalProcWafers && m == com.sc.tileentity.TileEntityFactoryElecAdvSC.M_DIE) {
                continue; // plant has an EUV Lithograph and produces processor wafers internally
            }
            if (!materialWanted(m) || plant.meMaterialStock(m) >= SUPPLY_LOW_THRESHOLD) {
                continue;
            }
            List<ItemStack> vars = variants(m);
            boolean anyInMe = false;
            ItemStack craftable = null;
            for (ItemStack s : vars) {
                if (s == null) {
                    continue;
                }
                if (itemLines() && itemLineOf(s) >= 0) {
                    continue; // never autocraft a product made by this same plant
                }
                IAEItemStack probe = AEApi.instance().storage().createItemStack(s);
                if (probe == null) {
                    continue;
                }
                probe.setStackSize(1);
                IAEItemStack stored = items.getStorageList().findPrecise(probe);
                if (stored != null && stored.getStackSize() > 0) {
                    anyInMe = true;
                    break;
                }
                if (craftable == null && !cg.getCraftingFor(probe, null, 0, worldObj).isEmpty()) {
                    craftable = s;
                }
            }
            if (!anyInMe && craftable != null) {
                String key = "item:" + net.minecraft.item.Item.getIdFromItem(craftable.getItem()) + ":" + craftable.getItemDamage();
                if (requestSupplyCraft(g, cg, key, craftable, SUPPLY_ITEM_BATCH, src)) {
                    return;
                }
            }
        }

        // 2. Feed fluids (4 buckets = 4000 mB via ItemFluidDropSA)
        if (plant instanceof TileEntityFactorySC && fluids != null) {
            TileEntityFactorySC factory = (TileEntityFactorySC) plant;
            Fluid[] raw = itemLines() ? plant.meFeedFluids() : new Fluid[]{FluidRegistry.WATER};
            int limit = plant instanceof TileEntityFactoryElecSC && raw.length > 2 ? raw.length - 2 : raw.length;
            for (int i = 0; i < limit; i++) {
                Fluid fluid = raw[i];
                if (fluid == null || fluid == FluidRegistry.WATER) {
                    continue;
                }
                if (lineOf(fluid.getName()) >= 0) {
                    continue; // never autocraft a fluid made by this same plant
                }
                int room = factory.fillInput(new FluidStack(fluid, 64000), false);
                if (room < SUPPLY_FLUID_BATCH) {
                    continue;
                }
                if (has(fluids, fluid) >= BUCKET) {
                    continue;
                }
                ItemStack drop = ItemFluidDropSA.of(fluid, 1);
                String key = "fluid:" + fluid.getName();
                if (requestSupplyCraft(g, cg, key, drop, SUPPLY_FLUID_BATCH, src)) {
                    return;
                }
            }
        }
    }

    public int lineState(int line) {
        if (plant instanceof TileEntityFactoryElecSC) {
            int tc = toolCraftingForLine(line);
            if (tc > 0) {
                return 200 + tc;
            }
            int lack = lineLackForUi(line);
            if (lack >= 0) {
                return 100 + lack;
            }
            return 0;
        }
        return plant instanceof TileEntityFactoryAdvSC
                ? ((TileEntityFactoryAdvSC) plant).info(line + 1, TileEntityFactoryAdvSC.INFO_STATE) & 255 : 0;
    }

    private long missingMachineMask() {
        long mask = 0;
        for (int l = 0; l < lines(); l++) {
            if (lineLacks(l) >= 0) {
                mask |= 1L << l;
            }
        }
        return mask;
    }
    public ItemStack oreExample(int slot) {
        return oreFilter[slot] == null ? null : oreFilter[slot].copy();
    }

    public void setOreExample(int slot, ItemStack sample) {
        if (slot < 0 || slot >= oreFilter.length || sample != null && !isOreFilterItem(sample)) {
            return;
        }
        oreFilter[slot] = sample == null ? null : sample.copy();
        if (oreFilter[slot] != null) {
            oreFilter[slot].stackSize = 1;
        }
        markDirty();
    }

    /** An item the ore list can hold: an ore of the ore dictionary ("ore*") or a crushed ore of the core ("crushed*"). */
    public static boolean isOreFilterItem(ItemStack sample) {
        return sample != null && (TileEntityFactorySC.hasOrePrefix(sample, "ore") || TileEntityFactorySC.hasOrePrefix(sample, "crushed"));
    }

    /** Adds an ore to the first free cell (nothing if it is already there or the list is full); @return it was added. */
    public boolean addOreExample(ItemStack sample) {
        if (!isOreFilterItem(sample)) {
            return false;
        }
        int free = -1;
        for (int i = 0; i < oreFilter.length; i++) {
            if (oreFilter[i] == null) {
                free = free < 0 ? i : free;
            } else if (oreFilter[i].isItemEqual(sample) && ItemStack.areItemStackTagsEqual(oreFilter[i], sample)) {
                return false;
            }
        }
        if (free < 0) {
            return false;
        }
        setOreExample(free, sample);
        return true;
    }

    /**
     * The ores of the ore dictionary ("ore*") and the crushed ores of the core ("crushed*") the plant's ore line can
     * process - for the gateway's drop-down list, at most `max`. Two passes: the ordinary ores first and only then the
     * crushed ones, so a long ore dictionary never pushes the ordinary ores out of the list.
     */
    public static List<ItemStack> oreCandidates(TileEntityFactorySC factory, int max) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (factory == null || !factory.formed() && !(factory instanceof com.sc.tileentity.TileEntityFactoryAdvSC)) {
            return out;
        }
        String[] prefixes = new String[]{"ore", "crushed"};
        for (int pass = 0; pass < prefixes.length; pass++) {
            for (String name : net.minecraftforge.oredict.OreDictionary.getOreNames()) {
                if (!name.startsWith(prefixes[pass])) {
                    continue;
                }
                for (ItemStack s : net.minecraftforge.oredict.OreDictionary.getOres(name)) {
                    if (s == null || s.getItem() == null) {
                        continue;
                    }
                    ItemStack sample = s.copy();
                    sample.stackSize = 1;
                    if (sample.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                        sample.setItemDamage(0);
                    }
                    boolean seen = false;
                    for (ItemStack o : out) {
                        if (o.isItemEqual(sample)) {
                            seen = true;
                            break;
                        }
                    }
                    if (!seen && canProcess(factory, sample)) {
                        out.add(sample);
                        if (out.size() >= max) {
                            return out;
                        }
                    }
                }
            }
        }
        return out;
    }

    private static boolean canProcess(TileEntityFactorySC factory, ItemStack sample) {
        if (factory instanceof com.sc.tileentity.TileEntityFactoryAdvSC) {
            // The player can prepare the list while the plant is idle or still being assembled.
            if (TileEntityFactorySC.hasOrePrefix(sample, "ore")) {
                com.sc.machine.MachineRecipe recipe = com.sc.machine.RecipeRegistry.findMatch(
                        com.sc.machine.MachineType.CRUSHER, new ItemStack[]{sample}, null, null);
                return recipe != null && recipe.outputs.length > 0;
            }
            if (TileEntityFactorySC.hasOrePrefix(sample, "crushed")) {
                com.sc.machine.MachineRecipe wash = com.sc.machine.RecipeRegistry.findMatch(
                        com.sc.machine.MachineType.ORE_WASHER, new ItemStack[]{sample}, new FluidStack(FluidRegistry.WATER, 1000), null);
                if (wash != null && wash.outputs.length > 0) {
                    return true;
                }
                com.sc.machine.MachineRecipe spin = com.sc.machine.RecipeRegistry.findMatch(
                        com.sc.machine.MachineType.CENTRIFUGE, new ItemStack[]{sample}, null, null);
                if (spin != null && spin.outputs.length > 0) {
                    return true;
                }
                ItemStack smelted = com.sc.tileentity.TileEntityMachineSC.smeltResult(sample);
                return smelted != null && TileEntityFactorySC.hasOrePrefix(smelted, "ingot");
            }
            return false;
        }
        return ORE_PROCESS == null ? factory.meAcceptsOre(sample) : optionalFlag(ORE_PROCESS, factory, false, sample);
    }

    public ItemStack lineItem(int line) {
        try {
            return plant.meLineItem(line);
        } catch (NoSuchMethodError e) {
            return null;  // older Silicon Age exposes only fluid lines
        }
    }

    public boolean itemLines() {
        return lines() > 0 && lineItem(0) != null;
    }

    // ---- the tick ----

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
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
        }
        if (worldObj.getTotalWorldTime() % EVERY != 0) {
            return;
        }
        networkTick();
    }

    protected void networkTick() {
        FactoryMeSC p = findPlant();
        String key = p == null ? "" : p.getClass().getName() + "@" + ((TileEntity) p).xCoord + "," + ((TileEntity) p).yCoord + ","
                + ((TileEntity) p).zCoord;
        if (p != plant || !key.equals(plantKey)) {
            if (!key.isEmpty() && !plantKey.isEmpty() && !key.equals(plantKey)) {
                giveBack();
                Arrays.fill(order, 0);
                Arrays.fill(keep, 0);
            } else if (plant != null && plant != p) {
                giveBack();
            }
            plant = p;
            if (!key.isEmpty()) {
                plantKey = key;
            }
            patternsChanged = true;
            markDirty();
        }
        IGrid g = node.getGrid();
        if (g != null && online()) {
            refreshToolMeMask(g, (IStorageGrid) g.getCache(IStorageGrid.class));
        } else {
            cachedToolMeMask = 0;
        }
        long missing = missingMachineMask();
        if (missing != previousMissingMachines) {
            previousMissingMachines = missing;
            patternsChanged = true;
        }
        if (!grouped && plant != null && online()) {
            long offer = offerMask();
            int bsig = blockerSignature();
            if (offer != previousOfferMask || bsig != previousBlockerSig) {
                previousOfferMask = offer;
                previousBlockerSig = bsig;
                patternsChanged = true;
            }
        }
        if (patternsChanged && g != null) {
            patternsChanged = false;
            g.postEvent(new MENetworkCraftingPatternChange(this, node));
            g.postEvent(new MENetworkCellArrayUpdate());
        }
        if (plant == null) {
            bridge = findBridge();
            if (bridge != null && online() && g != null) {
                workBridge(g, (IStorageGrid) g.getCache(IStorageGrid.class));
            }
            return;
        }
        bridge = null;
        if (!online()) {
            giveBack();                                       // no network: the plant runs on its own
            return;
        }
        IStorageGrid sg = (IStorageGrid) g.getCache(IStorageGrid.class);
        maintainElectronicsTools(g, sg);
        maintainSupplyAutocraft(g, sg);
        if (grouped) {
            if (itemLines()) {
                for (int l = 0; l < lines(); l++) {
                    ItemStack prod = lineItem(l);
                    if (prod != null) {
                        IAEItemStack st = sg.getItemInventory().getStorageList()
                                .findPrecise(AEApi.instance().storage().createItemStack(prod));
                        meHas[l] = st == null ? 0 : (int) Math.min(Integer.MAX_VALUE, st.getStackSize());
                    }
                }
            }
            // Local ore selection remains independent. Assigned metal lots get their supplies from the group.
            if (plant instanceof TileEntityFactorySC
                    && (byproducts || (plant instanceof TileEntityFactoryAdvSC && hasOreList()))) {
                exportItems((TileEntityFactorySC) plant, sg.getItemInventory(), new MachineSource(this), true);
            }
            if (plant instanceof TileEntityFactoryAdvSC && feed && hasOreList() && oreLineOn()) {
                feedOreList((TileEntityFactorySC) plant, sg.getItemInventory(), new MachineSource(this));
            }
            return;
        }
        work(sg);
    }

    private void work(IStorageGrid sg) {
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        IMEMonitor<IAEFluidStack> fluids = sg.getFluidInventory();
        MachineSource src = new MachineSource(this);
        if (oreOnly()) {
            workOre((TileEntityFactorySC) plant, items, fluids, src);
            return;
        }
        IAEItemStack cachedTokens = items.getStorageList().findPrecise(tokens());
        if (cachedTokens == null || cachedTokens.getStackSize() < TOKENS / 2) {
            node.getGrid().postEvent(new MENetworkCellArrayUpdate());     // AE2's cached list counted our tokens down
        }
        int n = lines();
        long want = 0;
        boolean itemLines = itemLines();
        for (int l = 0; l < n; l++) {
            if (itemLines) {
                if (workItemLine(l, items, src)) {
                    want |= 1L << l;
                }
                continue;
            }
            Fluid f = plant.meLineFluid(l);
            if (order[l] > 0) {                               // an order: drops for what the plant has
                int got = plant.meTake(l, order[l], false);
                if (got > 0) {
                    IAEItemStack left = items.injectItems(AEApi.instance().storage().createItemStack(ItemFluidDropSA.of(f, got)),
                            Actionable.MODULATE, src);
                    int took = got - (left == null ? 0 : (int) left.getStackSize());
                    plant.meTake(l, took, true);
                    order[l] -= took;
                    markDirty();
                }
            }
            meHas[l] = fluids == null ? 0 : (int) Math.min(Integer.MAX_VALUE, has(fluids, f));
            int short_ = keep[l] * BUCKET - meHas[l];
            if (short_ > 0 && fluids != null) {               // the stock: straight into the fluid storage
                int got = plant.meTake(l, short_, false);
                if (got > 0) {
                    IAEFluidStack left = fluids.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(f, got)),
                            Actionable.MODULATE, src);
                    plant.meTake(l, got - (left == null ? 0 : (int) left.getStackSize()), true);
                }
            }
            if (order[l] > 0 || short_ > 0) {
                want |= 1L << l;
            }
        }
        if (itemLines) {
            for (int l = 0; l < n; l++) {
                plant.meRequestLine(l, (want & 1L << l) != 0);
            }
        }
        if (mode == MODE_ME_ONLY) {
            releaseForced();
            if (saved < 0) {
                saved = 0;
                for (int l = 0; l < n; l++) {
                    saved |= plant.meLineOn(l) ? 1L << l : 0;
                }
                markDirty();
            }
            for (int l = 0; l < n; l++) {
                plant.meSetLineOn(l, (want >> l & 1) != 0);
            }
        } else {
            restoreSaved();
            for (int l = 0; l < n; l++) {                     // the player's switches stay; a line with work is switched on
                long bit = 1L << l;
                if ((want & bit) != 0) {
                    if (!plant.meLineOn(l)) {
                        plant.meSetLineOn(l, true);
                        forced |= bit;
                        markDirty();
                    }
                } else if ((forced & bit) != 0) {
                    plant.meSetLineOn(l, false);
                    forced &= ~bit;
                    markDirty();
                }
            }
        }
        if (itemLines) {
            boolean oreList = oreMode() && hasOreList();
            if (byproducts || oreList) {                      // the ores' line's products go to ME; the ingot lines' wanted ones stay
                exportItems((TileEntityFactorySC) plant, items, src, true);
            }
            if (oreList && feed && oreLineOn() && ((TileEntityFactorySC) plant).meWorking()) {
                feedOreList((TileEntityFactorySC) plant, items, src);
            }
        } else if (byproducts) {
            if (plant instanceof TileEntityFactorySC) {
                exportItems((TileEntityFactorySC) plant, items, src, false);
            }
            if (fluids != null) {
                for (int l = 0; l < n; l++) {                     // a line that is off yet its product piles up: made on the way
                    if (order[l] > 0 || plant.meLineOn(l)) {
                        continue;
                    }
                    Fluid f = plant.meLineFluid(l);
                    int got = f == null ? 0 : plant.meTake(l, BYPRODUCT_STEP, false);
                    if (got > 0) {
                        IAEFluidStack left = fluids.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(f, got)),
                                Actionable.MODULATE, src);
                        plant.meTake(l, got - (left == null ? 0 : (int) left.getStackSize()), true);
                    }
                }
            }
        }
        if (feed && (!itemLines || mode != MODE_ME_ONLY || want != 0)) {
            feed(items, fluids, src);
        }
    }

    private boolean workItemLine(int line, IMEMonitor<IAEItemStack> items, MachineSource src) {
        ItemStack product = lineItem(line);
        if (order[line] > 0) {
            int sent = putItems(items, product, plant.meTake(line, order[line], false), src);
            if (sent > 0) {
                plant.meTake(line, sent, true);
                order[line] -= sent;
                markDirty();
            }
        }
        IAEItemStack stored = items.getStorageList().findPrecise(AEApi.instance().storage().createItemStack(product));
        meHas[line] = stored == null ? 0 : (int) Math.min(Integer.MAX_VALUE, stored.getStackSize());
        int missing = keep[line] - meHas[line];
        if (order[line] == 0 && missing > 0) {
            int sent = putItems(items, product, plant.meTake(line, missing, false), src);
            plant.meTake(line, sent, true);
            meHas[line] += sent;
        }
        return order[line] > 0 || keep[line] > meHas[line];
    }

    /** Drain the public output only. Assigned lots have a separate receipt in the plant. */
    void exportStoredIngots(IMEMonitor<IAEItemStack> items, boolean[] blocked, int offset) {
        MachineSource source = new MachineSource(this);
        for (int line = 0; line < lines(); line++) {
            int ready = plant.meTake(line, Integer.MAX_VALUE, false);
            if (ready <= 0) continue;
            int accepted = putItems(items, lineItem(line), ready, source);
            if (accepted > 0) plant.meTake(line, accepted, true);
            if (accepted < ready && offset + line >= 0 && offset + line < blocked.length) {
                blocked[offset + line] = true;
            }
        }
    }

    /** Export public tank contents above the plant's reserve. Lot receipts are separate. */
    boolean exportStoredFluid(IMEMonitor<IAEFluidStack> fluids, int line, int limit) {
        Fluid fluid = plant.meLineFluid(line);
        if (fluid == null) return true;
        int ready = plant.meTake(line, limit, false);
        if (ready <= 0) return true;
        if (fluids == null) return false;
        IAEFluidStack stack = AEApi.instance().storage().createFluidStack(new FluidStack(fluid, ready));
        IAEFluidStack left = fluids.injectItems(stack, Actionable.MODULATE, new MachineSource(this));
        int accepted = ready - (left == null ? 0 : (int) left.getStackSize());
        if (accepted > 0) plant.meTake(line, accepted, true);
        return accepted == ready;
    }

    static int putItems(IMEMonitor<IAEItemStack> items, ItemStack sample, int amount, MachineSource src) {
        if (amount <= 0) {
            return 0;
        }
        IAEItemStack stack = AEApi.instance().storage().createItemStack(sample).setStackSize(amount);
        IAEItemStack left = items.injectItems(stack, Actionable.MODULATE, src);
        return amount - (left == null ? 0 : (int) left.getStackSize());
    }

    private void exportItems(TileEntityFactorySC factory, IMEMonitor<IAEItemStack> items, MachineSource src, boolean protectLines) {
        for (ItemStack product : factory.meOutputs()) {
            if (product == null) {
                continue;
            }
            int line = itemLineOf(product);
            if (protectLines && line >= 0 && (grouped || order[line] > 0 || keep[line] > 0 || plant.meLineOn(line))) {
                continue;
            }
            int sent = putItems(items, product, product.stackSize, src);
            factory.meTakeOutput(product, sent, true);
        }
    }

    private void workOre(TileEntityFactorySC factory, IMEMonitor<IAEItemStack> items, IMEMonitor<IAEFluidStack> fluids, MachineSource src) {
        if (!factory.formed()) {
            return;
        }
        exportItems(factory, items, src, false);
        if (!feed || !factory.meWorking()) {
            return;
        }
        feedOreList(factory, items, src);
        feedFluids(factory, factory.meFeedFluids(), fluids, src);
    }

    /** The listed ores the plant takes now, ORE_BUFFER of each in its inputs. */
    private void feedOreList(TileEntityFactorySC factory, IMEMonitor<IAEItemStack> items, MachineSource src) {
        for (int i = 0; i < ORE_FILTER_SLOTS; i++) {
            ItemStack sample = oreExample((nextOre + i) % ORE_FILTER_SLOTS);
            if (sample == null) {
                continue;
            }
            sample.stackSize = sample.getMaxStackSize();
            boolean accepts = hasOreLineSwitch() ? allowedByFactory(factory, sample) : factory.meAcceptsOre(sample);
            if (accepts) {
                feedItem(items, src, sample, Math.min(ORE_BUFFER - factory.meInputStock(sample), factory.meInputRoom(sample)));
            }
        }
        nextOre = (nextOre + 1) % ORE_FILTER_SLOTS;
    }

    private static boolean allowedByFactory(TileEntityFactorySC factory, ItemStack sample) {
        for (int i = TileEntityFactorySC.FIRST_FILTER; i < TileEntityFactorySC.FIRST_UPGRADE; i++) {
            ItemStack excluded = factory.getStackInSlot(i);
            if (excluded != null && excluded.getItem() == sample.getItem()
                    && (excluded.getItemDamage() == sample.getItemDamage()
                    || excluded.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE)) {
                return false;
            }
        }
        return true;
    }

    /** By-products taken in one go, mB. */
    static final int BYPRODUCT_STEP = 64000;

    private static long has(IMEMonitor<IAEFluidStack> fluids, Fluid f) {
        IAEFluidStack a = fluids.getStorageList().findPrecise(AEApi.instance().storage().createFluidStack(new FluidStack(f, 1)));
        return a == null ? 0 : a.getStackSize();
    }

    /** The plant's switches as they were before «Только задания МЭ». */
    private void giveBack() {
        releaseForced();
        restoreSaved();
        if (itemLines()) {
            for (int l = 0; l < lines(); l++) {
                plant.meRequestLine(l, false);
            }
        }
    }

    private void restoreSaved() {
        if (saved >= 0 && plant != null) {
            for (int l = 0; l < lines(); l++) {
                plant.meSetLineOn(l, (saved >> l & 1) != 0);
            }
        }
        if (saved >= 0 && plant != null) {
            saved = -1;
            markDirty();
        }
    }

    /**
     * What goes in for the material, in the order to take it: the plant's main one (the dust) first, with «руда» the others (the crushed
     * ore) first. An older core without the variants: its one sample.
     */
    List<ItemStack> variants(int m) {
        List<ItemStack> base = new ArrayList<ItemStack>();
        try {
            for (ItemStack s : plant.meMaterialVariants(m)) {
                if (s != null) {
                    base.add(s);
                }
            }
        } catch (AbstractMethodError e) {
            ItemStack s = plant.meMaterial(m);
            if (s != null) {
                base.add(s);
            }
        }
        if (feedOre && base.size() > 1) {
            base.add(base.remove(0));
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : base) {
            for (ItemStack alt : com.saae.pattern.CoreRecipesSA.oreVariants(s)) {
                boolean seen = false;
                for (ItemStack e : out) {
                    if (e.isItemEqual(alt) && ItemStack.areItemStackTagsEqual(e, alt)) {
                        seen = true;
                        break;
                    }
                }
                if (!seen) {
                    out.add(alt);
                }
            }
        }
        return out;
    }

    /** The lines the gateway switched on itself go off again. */
    private void releaseForced() {
        if (forced == 0 || plant == null) {
            return;
        }
        for (int l = 0; l < lines(); l++) {
            if ((forced >> l & 1) != 0) {
                plant.meSetLineOn(l, false);
            }
        }
        forced = 0;
        markDirty();
    }

    private static final int[] ELEC_DIES_FOR = {0, 1, 2, 4, 1, 0};

    /** A stack of each material and water from the network. */
    private void feed(IMEMonitor<IAEItemStack> items, IMEMonitor<IAEFluidStack> fluids, MachineSource src) {
        for (int m = 0; m < plant.meMaterials(); m++) {
            int remaining = MATERIAL_KEEP - plant.meMaterialStock(m);
            if (remaining <= 0 || !materialWanted(m)) {
                continue;
            }
            for (ItemStack sample : variants(m)) {
                if (remaining <= 0) {
                    break;
                }
                if (sample == null) {
                    continue;
                }
                int need = remaining;
                if (itemLines()) {
                    int line = itemLineOf(sample);
                    if (line >= 0 && (order[line] > 0 || keep[line] > 0)) {
                        continue;  // don't feed a product back while the network wants it
                    }
                    need = Math.min(need, plant.meInputRoom(sample));
                }
                remaining -= feedItem(items, src, sample, need);
            }
        }
        feedElectronicsDies(items, src);
        if (plant instanceof TileEntityFactorySC) {
            TileEntityFactorySC factory = (TileEntityFactorySC) plant;
            feedFluids(factory, itemLines() ? plant.meFeedFluids() : new Fluid[]{FluidRegistry.WATER}, fluids, src);
        }
    }

    /**
     * Feeds ready Dies from ME into the Improved Electronics Plant for chip orders (transistor/memory/controller/HfO2),
     * avoiding loops: skipped whenever line 0 (Dies) is on or ordered, and never drains ME below the Dies Keep target.
     */
    private void feedElectronicsDies(IMEMonitor<IAEItemStack> items, MachineSource src) {
        if (!(plant instanceof com.sc.tileentity.TileEntityFactoryElecAdvSC) || !feed || plant.meLineOn(0)) {
            return;
        }
        int dieBlocked = grouped ? 0 : order[0];
        int dieFloor = grouped ? 0 : keep[0];
        if (grouped) {
            FactoryGroupsSA.Group g = FactoryGroupsSA.get().forMember(gatewayId());
            if (g == null) {
                return;
            }
            dieBlocked = g.orders[TileMultiControllerSA.ELECTRONICS] + displayOrder(0);
            dieFloor = g.keep[TileMultiControllerSA.ELECTRONICS];
        }
        if (dieBlocked > 0) {
            return;
        }
        int wantedDies = 0;
        for (int l = 1; l <= 4; l++) {
            int ord = displayOrder(l);
            if (!grouped && keep[l] > meHas[l]) {
                ord = Math.max(ord, keep[l] - meHas[l]);
            }
            if (ord > 0) {
                wantedDies += ord * ELEC_DIES_FOR[l];
            } else if (plant.meLineOn(l)) {
                wantedDies += 16 * ELEC_DIES_FOR[l];
            }
        }
        if (wantedDies <= 0) {
            return;
        }
        com.sc.tileentity.TileEntityFactoryElecAdvSC elecAdv = (com.sc.tileentity.TileEntityFactoryElecAdvSC) plant;
        int have = elecAdv.stock(com.sc.tileentity.TileEntityFactoryElecAdvSC.M_DIE);
        int need = Math.min(MATERIAL_KEEP, wantedDies) - have;
        if (need <= 0) {
            return;
        }
        ItemStack dieSample = elecAdv.sample(com.sc.tileentity.TileEntityFactoryElecAdvSC.M_DIE).copy();
        dieSample.stackSize = 1;
        IAEItemStack inMe = items.getStorageList().findPrecise(AEApi.instance().storage().createItemStack(dieSample));
        long stored = inMe == null ? 0L : inMe.getStackSize();
        long spare = stored - Math.max(0, dieFloor);
        if (spare <= 0L) {
            return;
        }
        need = (int) Math.min(need, spare);
        need = Math.min(need, plant.meInputRoom(dieSample));
        if (need > 0) {
            feedItem(items, src, dieSample, need);
        }
    }

    private boolean materialWanted(int m) {
        // Raw ores for dedicated product lines must not spill into the general ore line.
        if (hasOreLineSwitch() && m >= 0 && m <= 2) {
            com.sc.tileentity.TileEntityFactoryAdvSC factory = (com.sc.tileentity.TileEntityFactoryAdvSC) plant;
            int line = m == 0 ? factory.MAGNESIUM : m == 1 ? factory.ALUMINIUM : factory.TITANIUM;
            int state = factory.info(line, factory.INFO_STATE) & 255;
            return state != factory.L_OFF && state != factory.L_DONE && state != factory.L_NO_MACHINE;
        }
        return !(plant instanceof TileEntityFactorySC) || optionalFlag(MATERIAL_WANTED, plant, true, m);
    }

    void feedLot(int line, int remaining, IStorageGrid storage) {
        if (!feed || remaining<=0) return;
        if (!(plant instanceof TileEntityFactoryAdvSC)) {
            feed(storage.getItemInventory(),storage.getFluidInventory(),new MachineSource(this));
            return;
        }
        MachineSource src = new MachineSource(this);
        int[][] material = {{0}, {1}, {3,4}, {2,4,5,6}};
        for (int m : material[line]) {
            int left = remaining - plant.meMaterialStock(m);
            for (ItemStack sample : variants(m)) {
                if (left <= 0) break;
                if (sample == null) continue;
                int need = Math.min(left, plant.meInputRoom(sample));
                left -= feedItem(storage.getItemInventory(), src, sample, need);
            }
        }
        if (line == 3 && storage.getFluidInventory() != null) {
            feedFluids((TileEntityFactorySC)plant, new Fluid[]{FluidRegistry.WATER}, storage.getFluidInventory(), src);
        }
    }
    public static boolean canConfigure(TileFactoryGatewaySA tile, EntityPlayer player) {
        IGridNode n = tile.getGridNode(ForgeDirection.UNKNOWN);
        if (n == null || n.getGrid() == null) return false;
        appeng.api.networking.security.ISecurityGrid security = n.getGrid().getCache(appeng.api.networking.security.ISecurityGrid.class);
        return !security.isAvailable() || security.hasPermission(player, appeng.api.config.SecurityPermissions.BUILD);
    }

    private int feedItem(IMEMonitor<IAEItemStack> items, MachineSource src, ItemStack sample, int need) {
        if (need <= 0) {
            return 0;
        }
        IAEItemStack request = AEApi.instance().storage().createItemStack(sample).setStackSize(need);
        IAEItemStack got = items.extractItems(request, Actionable.MODULATE, src);
        if (got != null && got.getStackSize() > 0) {
            int pulled = (int) got.getStackSize();
            ItemStack toPlant = got.getItemStack();
            toPlant.stackSize = pulled;
            plant.meOffer(toPlant);
            int accepted = pulled - toPlant.stackSize;
            if (toPlant.stackSize > 0) {
                putItems(items, toPlant, toPlant.stackSize, src);
            }
            return Math.max(0, accepted);
        }
        return 0;
    }

    private void feedFluids(TileEntityFactorySC factory, Fluid[] inputs, IMEMonitor<IAEFluidStack> fluids, MachineSource src) {
        if (fluids == null) {
            return;
        }
        for (Fluid fluid : inputs) {
            if (fluid == null) {
                continue;
            }
            int room = factory.fillInput(new FluidStack(fluid, 64000), false);
            if (room <= 0) {
                continue;
            }
            IAEFluidStack got = fluids.extractItems(AEApi.instance().storage().createFluidStack(new FluidStack(fluid, room)),
                    Actionable.MODULATE, src);
            if (got != null && got.getStackSize() > 0) {
                int amount = (int) got.getStackSize();
                int used = factory.fillInput(new FluidStack(fluid, amount), true);
                if (used < amount) {
                    fluids.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(fluid, amount - used)), Actionable.MODULATE, src);
                }
            }
        }
    }

    // ---- the screen ----

    public void toggleMode() {
        mode = mode == MODE_NORMAL ? MODE_ME_ONLY : MODE_NORMAL;
        if (mode == MODE_NORMAL) {
            giveBack();
        }
        markDirty();
    }

    public void toggleFeed() {
        if (oreMode() || itemLines()) {
            feed = !feed;
            feedOre = false;
        } else if (feed && !feedOre) {                        // dust -> crushed ore -> off -> dust
            feedOre = true;
        } else if (feed) {
            feed = false;
        } else {
            feed = true;
            feedOre = false;
        }
        if (node != null && node.getGrid() != null) {
            IGrid g = node.getGrid();
            refreshToolMeMask(g, (IStorageGrid) g.getCache(IStorageGrid.class));
        } else {
            cachedToolMeMask = 0;
        }
        patternsChanged = true;
        markDirty();
    }

    public void toggleAutoCraft() {
        autoCraft = !autoCraft;
        supplyCooldownUntil.clear();
        if (node != null && node.getGrid() != null) {
            IGrid g = node.getGrid();
            refreshToolMeMask(g, (IStorageGrid) g.getCache(IStorageGrid.class));
        } else {
            cachedToolMeMask = 0;
        }
        patternsChanged = true;
        markDirty();
    }

    public void changeKeep(int line, int by) {
        if (line >= 0 && line < LINES_MAX) {
            keep[line] = Math.max(0, Math.min(MAX_KEEP, keep[line] + by));
            markDirty();
        }
    }

    public int order(int line) {
        return order[line];
    }

    public int keep(int line) {
        return keep[line];
    }

    // ---- crafting: a bucket of drops for each line ----

    /** The crafting option of a line (null - none). */
    public static FluidPatternDetails lineOption(Fluid f) {
        if (f == null || ModSAAE.fluidPattern == null) {
            return null;
        }
        FluidPatternData d = new FluidPatternData(Collections.singletonList(ItemFluidDropSA.token(1)), Collections.<FluidStack>emptyList(),
                Collections.singletonList(ItemFluidDropSA.of(f, BUCKET)), FluidPatternData.FACTORY + f.getName());
        ItemStack p = new ItemStack(ModSAAE.fluidPattern);
        d.write(p);
        return new FluidPatternDetails(p, d);
    }

    public static FluidPatternDetails itemOption(ItemStack item) {
        if (item == null || ModSAAE.fluidPattern == null) {
            return null;
        }
        ItemStack result = item.copy();
        result.stackSize = 1;
        FluidPatternData data = new FluidPatternData(Collections.singletonList(ItemFluidDropSA.token(1)),
                Collections.<FluidStack>emptyList(), Collections.singletonList(result), FluidPatternData.FACTORY_ITEM);
        ItemStack pattern = new ItemStack(ModSAAE.fluidPattern);
        data.write(pattern);
        return new FluidPatternDetails(pattern, data);
    }

    public static FluidPatternDetails blockedItemOption(ItemStack item, List<ItemStack> blockers) {
        if (item == null || blockers == null || blockers.isEmpty() || ModSAAE.fluidPattern == null) {
            return null;
        }
        ItemStack result = item.copy();
        result.stackSize = 1;
        FluidPatternData data = new FluidPatternData(blockers, Collections.<FluidStack>emptyList(),
                Collections.singletonList(result), FluidPatternData.FACTORY_BLOCKED);
        if (!data.valid()) {
            return null;
        }
        ItemStack pattern = new ItemStack(ModSAAE.fluidPattern);
        data.write(pattern);
        return new FluidPatternDetails(pattern, data);
    }

    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        if (!online() || plant == null || grouped) {
            return;
        }
        for (int l = 0; l < lines(); l++) {
            ItemStack item = lineItem(l);
            if (!canOfferLine(l)) {
                List<ItemStack> blockers = lineBlockers(l);
                if (item != null && blockers != null && !blockers.isEmpty()) {
                    FluidPatternDetails bd = blockedItemOption(item, blockers);
                    if (bd != null) {
                        helper.addCraftingOption(this, bd);
                    }
                }
                continue;
            }
            FluidPatternDetails d = item == null ? lineOption(plant.meLineFluid(l)) : itemOption(item);
            if (d != null) {
                helper.addCraftingOption(this, d);
            }
        }
    }

    @Override
    public boolean isBusy() {
        return false;
    }

    @Override
    public boolean pushPattern(ICraftingPatternDetails pattern, InventoryCrafting table) {
        if (!(pattern instanceof FluidPatternDetails) || plant == null || grouped || !online()) {
            return false;
        }
        FluidPatternData data = ((FluidPatternDetails) pattern).data;
        if (data.isFactoryBlocked()) {
            return false;
        }
        boolean item = data.isFactoryItem();
        int l = item && data.outputs.size() == 1 ? itemLineOf(data.outputs.get(0)) : lineOf(data.factoryFluid());
        int amount = item ? 1 : BUCKET;
        if (l < 0 || !canOfferLine(l) || order[l] > (item ? MAX_ITEM_ORDER : MAX_ORDER) - amount) {
            return false;
        }
        order[l] += amount;
        markDirty();
        return true;
    }

    private int itemLineOf(ItemStack output) {
        for (int l = 0; l < lines(); l++) {
            ItemStack sample = lineItem(l);
            if (sample != null && output.isItemEqual(sample) && ItemStack.areItemStackTagsEqual(output, sample)) {
                return l;
            }
        }
        return -1;
    }

    private int lineOf(String fluid) {
        for (int l = 0; fluid != null && l < lines(); l++) {
            if (plant.meLineFluid(l) != null && fluid.equals(plant.meLineFluid(l).getName())) {
                return l;
            }
        }
        return -1;
    }

    // ---- storage: drops given to the network turn into the fluid ----

    @Override
    @SuppressWarnings("rawtypes")
    public List<IMEInventoryHandler> getCellArray(StorageChannel channel) {
        List<IMEInventoryHandler> l = new ArrayList<IMEInventoryHandler>();
        if (channel == StorageChannel.ITEMS) {
            l.add(dropHandler);
        }
        return l;
    }

    @Override
    public int getPriority() {
        return Integer.MAX_VALUE - 1;                         // right after AE2's crafting CPUs waiting for the drops
    }

    @Override
    public void blinkCell(int slot) {
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void saveChanges(IMEInventory inv) {
    }

    /** The tokens this gateway's storage shows (never fewer: AE2's cached count is refreshed when it falls to half). */
    static final long TOKENS = 1L << 30;

    private static IAEItemStack tokens() {
        IAEItemStack t = AEApi.instance().storage().createItemStack(ItemFluidDropSA.token(1));
        t.setStackSize(TOKENS);
        return t;
    }

    private IMEMonitor<IAEFluidStack> fluidStore() {
        IGrid g = node == null ? null : node.getGrid();
        IStorageGrid sg = g == null ? null : (IStorageGrid) g.getCache(IStorageGrid.class);
        return sg == null ? null : sg.getFluidInventory();
    }

    private final IMEInventoryHandler<IAEItemStack> dropHandler = new IMEInventoryHandler<IAEItemStack>() {
        @Override
        public IAEItemStack injectItems(IAEItemStack in, Actionable mode, BaseActionSource src) {
            if (in != null && ItemFluidDropSA.isToken(in.getItemStack())) {
                return null;                                  // a token back (a job cancelled, a player's): gone
            }
            Fluid f = in == null ? null : ItemFluidDropSA.fluidOf(in.getItemStack());
            IMEMonitor<IAEFluidStack> store = f == null || !online() ? null : fluidStore();
            if (store == null) {
                return in;
            }
            IAEFluidStack left = store.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(f, 1)).setStackSize(in.getStackSize()),
                    mode, src);
            if (left == null || left.getStackSize() <= 0) {
                return null;
            }
            IAEItemStack rest = in.copy();
            rest.setStackSize(left.getStackSize());
            return rest;
        }

        @Override
        public IAEItemStack extractItems(IAEItemStack request, Actionable mode, BaseActionSource src) {
            return request != null && online() && tokensAvailable() && ItemFluidDropSA.isToken(request.getItemStack()) ? request.copy() : null;
        }

        @Override
        public IItemList<IAEItemStack> getAvailableItems(IItemList<IAEItemStack> out) {
            if (online() && tokensAvailable()) {
                out.add(tokens());
            }
            return out;
        }

        @Override
        public StorageChannel getChannel() {
            return StorageChannel.ITEMS;
        }

        @Override
        public AccessRestriction getAccess() {
            return AccessRestriction.READ_WRITE;
        }

        @Override
        public boolean isPrioritized(IAEItemStack s) {
            return canAccept(s);
        }

        @Override
        public boolean canAccept(IAEItemStack s) {
            return s != null && (ItemFluidDropSA.isToken(s.getItemStack()) || ItemFluidDropSA.fluidOf(s.getItemStack()) != null);
        }

        @Override
        public int getPriority() {
            return Integer.MAX_VALUE - 1;
        }

        @Override
        public int getSlot() {
            return 0;
        }

        @Override
        public boolean validForPass(int pass) {
            return true;
        }
    };

    // ---- the grid ----

    public void setOwner(EntityPlayer p) {
        ownerId = AEApi.instance().registries().players().getID(p);
        if (node != null) {
            node.setPlayerID(ownerId);
        }
    }

    private void destroyNode() {
        if (node != null) {
            node.destroy();
            node = null;
        }
    }

    /** Broken: the plant gets its switches back. */
    public void onBreak() {
        giveBack();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        destroyNode();
    }

    @Override
    public void onChunkUnload() {
        giveBack();
        super.onChunkUnload();
        destroyNode();
    }

    @Override
    public IGridNode getGridNode(ForgeDirection dir) {
        return node;
    }

    @Override
    public IGridNode getActionableNode() {
        return node;
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection dir) {
        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {
        worldObj.func_147480_a(xCoord, yCoord, zCoord, true);
    }

    @Override
    public double getIdlePowerUsage() {
        return IDLE_POWER;
    }

    @Override
    public EnumSet<GridFlags> getFlags() {
        return EnumSet.of(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public boolean isWorldAccessible() {
        return true;
    }

    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Override
    public AEColor getGridColor() {
        return AEColor.Transparent;
    }

    @Override
    public void onGridNotification(GridNotification n) {
    }

    @Override
    public void setNetworkStatus(IGrid grid, int channelsInUse) {
    }

    @Override
    public EnumSet<ForgeDirection> getConnectableSides() {
        return EnumSet.complementOf(EnumSet.of(ForgeDirection.UNKNOWN));
    }

    @Override
    public IGridHost getMachine() {
        return this;
    }

    @Override
    public void gridChanged() {
        patternsChanged = true;
    }

    @Override
    public ItemStack getMachineRepresentation() {
        return new ItemStack(ModSAAE.gateway);
    }

    public boolean online() {
        return node != null && node.isActive();
    }

    // ---- saving ----

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        NBTTagCompound t = nbt.getCompoundTag("saaeGateway");
        gatewayId = t.getString("PersistentId");
        grouped = t.getBoolean("Grouped");
        mode = t.getInteger("Mode");
        feed = !t.getBoolean("NoFeed");
        feedOre = t.getBoolean("FeedOre");
        byproducts = t.getBoolean("Byproducts");
        autoCraft = t.getBoolean("AutoCraft");
        bridgeDrain = t.getBoolean("BridgeDrain");
        bridgeGasMask = t.hasKey("BridgeGasMask") ? (t.getInteger("BridgeGasMask") & 0x3F) : 0x3F;
        sputterTarget = Math.max(0, Math.min(2, t.getInteger("SputterTarget")));
        saved = t.hasKey("Saved") ? t.getLong("Saved") : -1;
        forced = t.getLong("Forced");
        plantKey = t.getString("Plant");
        Arrays.fill(oreFilter, null);
        NBTTagList filter = t.getTagList("OreFilter", 10);
        for (int i = 0; i < filter.tagCount(); i++) {
            NBTTagCompound entry = filter.getCompoundTagAt(i);
            int slot = entry.getByte("Slot");
            if (slot >= 0 && slot < oreFilter.length) {
                oreFilter[slot] = ItemStack.loadItemStackFromNBT(entry);
            }
        }
        int[] o = t.getIntArray("Order"), k = t.getIntArray("Keep");
        for (int i = 0; i < LINES_MAX; i++) {
            order[i] = i < o.length ? Math.max(0, o[i]) : 0;
            keep[i] = i < k.length ? Math.max(0, Math.min(MAX_KEEP, k[i])) : 0;
        }
        ownerId = t.hasKey("Owner") ? t.getInteger("Owner") : -1;
        if (nbt.hasKey("node")) {
            nodeTag = new NBTTagCompound();
            nodeTag.setTag("node", nbt.getTag("node"));
        }
        patternsChanged = true;
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagCompound t = new NBTTagCompound();
        t.setString("PersistentId", gatewayId);
        t.setBoolean("Grouped", grouped);
        t.setInteger("Mode", mode);
        t.setBoolean("NoFeed", !feed);
        t.setBoolean("FeedOre", feedOre);
        t.setBoolean("Byproducts", byproducts);
        t.setBoolean("AutoCraft", autoCraft);
        t.setBoolean("BridgeDrain", bridgeDrain);
        t.setInteger("BridgeGasMask", bridgeGasMask);
        t.setInteger("SputterTarget", sputterTarget);
        if (saved >= 0) {
            t.setLong("Saved", saved);
        }
        t.setLong("Forced", forced);
        t.setString("Plant", plantKey);
        NBTTagList filter = new NBTTagList();
        for (int i = 0; i < oreFilter.length; i++) {
            if (oreFilter[i] != null) {
                NBTTagCompound entry = new NBTTagCompound();
                oreFilter[i].writeToNBT(entry);
                entry.setByte("Slot", (byte) i);
                filter.appendTag(entry);
            }
        }
        t.setTag("OreFilter", filter);
        t.setIntArray("Order", order.clone());
        t.setIntArray("Keep", keep.clone());
        t.setInteger("Owner", ownerId);
        nbt.setTag("saaeGateway", t);
        if (node != null) {
            node.saveToNBT("node", nbt);
        } else if (nodeTag != null) {
            nbt.setTag("node", nodeTag.getTag("node"));
        }
    }
}
