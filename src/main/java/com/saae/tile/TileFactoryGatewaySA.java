package com.saae.tile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.item.ItemFluidDropSA;
import com.saae.pattern.FluidPatternData;
import com.saae.pattern.FluidPatternDetails;
import com.sc.tileentity.FactoryLinkSC;
import com.sc.tileentity.FactoryMeSC;
import com.sc.tileentity.TileEntityFactorySC;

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
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The ME Factory Gateway (2026-12-09): stands against any block of a Silicon Age plant (FactoryMeSC - the Chemical Plants for now) and
 * a cable. It gives AE2 a crafting option for each of the plant's lines - a bucket of drops of its product (no patterns to write): an
 * order takes the product out of the plant as it comes and hands AE2 the drops; the drops AE2 gives back to storage turn into the fluid
 * in the ME fluid storage (Extra Cells) - this block is a storage handler for drops. «Запас»: keeps N buckets of a line's product in
 * the ME fluid storage. «Подвоз сырья»: tops the plant's store up from the network (a stack of each material, water). Mode «Обычная
 * работа» leaves the plant's switches alone; «Только задания МЭ» runs only the lines with an order or a stock to make, and gives the
 * switches back once the network is gone or the mode is changed. Without a network the plant works as before.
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

    private IGridNode node;
    private NBTTagCompound nodeTag;
    private int ownerId = -1;
    private FactoryMeSC plant;
    private boolean patternsChanged = true;
    private String plantKey = "";

    /** Per line: mB still to hand AE2, buckets to keep in the ME. */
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
        FactoryMeSC p = findPlant();
        String key = p == null ? "" : p.getClass().getName() + "@" + ((TileEntity) p).xCoord + "," + ((TileEntity) p).yCoord + ","
                + ((TileEntity) p).zCoord;
        if (!key.equals(plantKey)) {
            giveBack();
            plant = p;
            plantKey = key;
            patternsChanged = true;
            markDirty();
        }
        IGrid g = node.getGrid();
        if (patternsChanged && g != null) {
            patternsChanged = false;
            g.postEvent(new MENetworkCraftingPatternChange(this, node));
            g.postEvent(new MENetworkCellArrayUpdate());
        }
        if (plant == null) {
            return;
        }
        if (!online()) {
            giveBack();                                       // no network: the plant runs on its own
            return;
        }
        IStorageGrid sg = (IStorageGrid) g.getCache(IStorageGrid.class);
        work(sg);
    }

    private void work(IStorageGrid sg) {
        IMEMonitor<IAEItemStack> items = sg.getItemInventory();
        IMEMonitor<IAEFluidStack> fluids = sg.getFluidInventory();
        MachineSource src = new MachineSource(this);
        IAEItemStack cachedTokens = items.getStorageList().findPrecise(tokens());
        if (cachedTokens == null || cachedTokens.getStackSize() < TOKENS / 2) {
            node.getGrid().postEvent(new MENetworkCellArrayUpdate());     // AE2's cached list counted our tokens down
        }
        int n = lines();
        long want = 0;
        for (int l = 0; l < n; l++) {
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
            giveBack();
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
        if (byproducts && fluids != null) {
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
        if (feed) {
            feed(items, fluids, src);
        }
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
        if (saved >= 0 && plant != null) {
            for (int l = 0; l < lines(); l++) {
                plant.meSetLineOn(l, (saved >> l & 1) != 0);
            }
        }
        if (saved >= 0) {
            saved = -1;
            markDirty();
        }
    }

    /**
     * What goes in for the material, in the order to take it: the plant's main one (the dust) first, with «руда» the others (the crushed
     * ore) first. An older core without the variants: its one sample.
     */
    List<ItemStack> variants(int m) {
        List<ItemStack> v = new ArrayList<ItemStack>();
        try {
            for (ItemStack s : plant.meMaterialVariants(m)) {
                v.add(s);
            }
        } catch (AbstractMethodError e) {
            v.add(plant.meMaterial(m));
        }
        if (feedOre && v.size() > 1) {
            v.add(v.remove(0));
        }
        return v;
    }

    /** The lines the gateway switched on itself go off again. */
    private void releaseForced() {
        if (forced == 0) {
            return;
        }
        if (plant != null) {
            for (int l = 0; l < lines(); l++) {
                if ((forced >> l & 1) != 0) {
                    plant.meSetLineOn(l, false);
                }
            }
        }
        forced = 0;
        markDirty();
    }

    /** A stack of each material and water from the network. */
    private void feed(IMEMonitor<IAEItemStack> items, IMEMonitor<IAEFluidStack> fluids, MachineSource src) {
        for (int m = 0; m < plant.meMaterials(); m++) {
            for (ItemStack sample : variants(m)) {
                int need = MATERIAL_KEEP - plant.meMaterialStock(m);
                if (need <= 0) {
                    break;
                }
                if (sample == null) {
                    continue;
                }
                sample.stackSize = need;
                IAEItemStack got = items.extractItems(AEApi.instance().storage().createItemStack(sample), Actionable.MODULATE, src);
                if (got != null && got.getStackSize() > 0) {
                    ItemStack s = got.getItemStack();
                    s.stackSize = (int) got.getStackSize();
                    plant.meOffer(s);
                    if (s.stackSize > 0) {
                        items.injectItems(AEApi.instance().storage().createItemStack(s), Actionable.MODULATE, src);
                    }
                }
            }
        }
        if (fluids != null && plant instanceof TileEntityFactorySC) {
            TileEntityFactorySC c = (TileEntityFactorySC) plant;
            int room = c.fillInput(new FluidStack(FluidRegistry.WATER, 64000), false);
            if (room > 0) {
                IAEFluidStack got = fluids.extractItems(AEApi.instance().storage().createFluidStack(new FluidStack(FluidRegistry.WATER, room)),
                        Actionable.MODULATE, src);
                if (got != null && got.getStackSize() > 0) {
                    c.fillInput(new FluidStack(FluidRegistry.WATER, (int) got.getStackSize()), true);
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
        if (feed && !feedOre) {                               // dust -> crushed ore -> off -> dust
            feedOre = true;
        } else if (feed) {
            feed = false;
        } else {
            feed = true;
            feedOre = false;
        }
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

    @Override
    public void provideCrafting(ICraftingProviderHelper helper) {
        if (!online() || plant == null) {
            return;
        }
        for (int l = 0; l < lines(); l++) {
            FluidPatternDetails d = lineOption(plant.meLineFluid(l));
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
        if (!(pattern instanceof FluidPatternDetails) || plant == null || !online()) {
            return false;
        }
        int l = lineOf(((FluidPatternDetails) pattern).data.factoryFluid());
        if (l < 0 || order[l] + BUCKET > MAX_ORDER) {
            return false;
        }
        order[l] += BUCKET;
        markDirty();
        return true;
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
            return request != null && online() && plant != null && ItemFluidDropSA.isToken(request.getItemStack()) ? request.copy() : null;
        }

        @Override
        public IItemList<IAEItemStack> getAvailableItems(IItemList<IAEItemStack> out) {
            if (online() && plant != null) {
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
        mode = t.getInteger("Mode");
        feed = !t.getBoolean("NoFeed");
        feedOre = t.getBoolean("FeedOre");
        byproducts = t.getBoolean("Byproducts");
        saved = t.hasKey("Saved") ? t.getLong("Saved") : -1;
        forced = t.getLong("Forced");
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
        t.setInteger("Mode", mode);
        t.setBoolean("NoFeed", !feed);
        t.setBoolean("FeedOre", feedOre);
        t.setBoolean("Byproducts", byproducts);
        if (saved >= 0) {
            t.setLong("Saved", saved);
        }
        t.setLong("Forced", forced);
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
