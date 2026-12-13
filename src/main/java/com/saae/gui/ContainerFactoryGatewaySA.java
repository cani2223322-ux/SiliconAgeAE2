package com.saae.gui;

import java.util.List;

import com.saae.tile.TileFactoryGatewaySA;
import com.sc.tileentity.TileEntityFactorySC;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.ICrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * The ME Factory Gateway's screen: no slots - the plant's lines with their stock, orders, what the network holds and the stock to keep.
 * The numbers go to the client as progress-bar shorts, each int as two halves. Buttons (enchantItem): 0 the mode, 1 the feeding, then
 * per line «−» / «+» a bucket (2 + 2l, 3 + 2l) and with Shift ten (70 + 2l, 71 + 2l).
 * At the ordinary ore plant (ore mode, 2026-12-10): no player inventory; the chosen ores and the ores the plant takes now go to the
 * client in hidden slots, the screen shows them as a list and a drop-down; buttons: 1 the feeding, 2 + k add the candidate k,
 * 70 + i remove the chosen ore i (2026-12-10: those two became clicks on the hidden slots). The Improved ore plant has both: its
 * lines and the ore list (tabs on the screen), 61 switches its ores' line.
 */
public class ContainerFactoryGatewaySA extends Container {

    public static final int W = 340, H = 240;
    public static final int BTN_MODE = 0, BTN_FEED = 1, BTN_LINE = 2, BTN_LINE10 = 70, BTN_BYPRODUCTS = 60, BTN_ORE_LINE = 61, BTN_TARGET = 62, BTN_AUTOCRAFT = 63, LINES_UI = 28;
    /** The ints: online, the plant's block id and meta, mode, feed, lines; then per line PER of them. */
    static final int HEAD = 7, PER = 9;
    /** L_LACK: the machine kind the line lacks + 1 (0: none). */
    static final int L_FLUID = 0, L_PLANT = 1, L_ORDER = 2, L_ME = 3, L_KEEP = 4, L_ITEM = 5, L_META = 6, L_LACK = 7, L_STATE = 8;

    /** Ore mode: how many candidates travel, where the hidden slots are. Picking and removing are clicks on the hidden slots
     * (slot ids are a short, the button ids only a byte): a click on candidate k adds it, a click on chosen cell i removes it. */
    public static final int CANDIDATES = 256, HIDDEN_XY = -10000;
    public static final int ORES = TileFactoryGatewaySA.ORE_FILTER_SLOTS;
    private final InventoryBasic oreView, candView;
    private int candTimer;

    public final TileFactoryGatewaySA tile;
    private final int[] sent = new int[HEAD + LINES_UI * PER];
    /** Client copies. */
    public final int[] got = new int[HEAD + LINES_UI * PER];
    private final int[] half = new int[(HEAD + LINES_UI * PER) * 2];

    public ContainerFactoryGatewaySA(InventoryPlayer inv, TileFactoryGatewaySA tile, boolean oreMode) {
        this.tile = tile;
        oreView = oreMode ? new InventoryBasic("oreFilter", false, ORES) : null;
        candView = oreMode ? new InventoryBasic("oreCandidates", false, CANDIDATES) : null;
        java.util.Arrays.fill(sent, Integer.MIN_VALUE);
        if (!oreMode) {
            return;
        }
        for (int i = 0; i < ORES; i++) {
            addSlotToContainer(new Hidden(oreView, i));
        }
        for (int i = 0; i < CANDIDATES; i++) {
            addSlotToContainer(new Hidden(candView, i));
        }
    }

    /** A slot only to carry an item to the client: far off the window, nothing goes in or out. */
    static final class Hidden extends Slot {
        Hidden(InventoryBasic inv, int i) {
            super(inv, i, HIDDEN_XY, HIDDEN_XY);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }

        @Override
        public boolean canTakeStack(EntityPlayer player) {
            return false;
        }
    }

    /** Client: the chosen ore in cell i (null - empty). */
    public ItemStack chosenOre(int i) {
        return oreView == null ? null : oreView.getStackInSlot(i);
    }

    /** Client: the k-th ore the plant takes now (null - the list ended). */
    public ItemStack candidate(int k) {
        return candView == null ? null : candView.getStackInSlot(k);
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return tile.getWorldObj().getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile
                && (tile.getWorldObj().isRemote || oreMode() == tile.hasOreFilterTarget())
                && p.getDistanceSq(tile.xCoord + 0.5, tile.yCoord + 0.5, tile.zCoord + 0.5) <= 64;
    }

    private int[] now() {
        int[] v = new int[sent.length];
        v[0] = tile.online() ? 1 : 0;
        TileEntity pt = tile.plant() instanceof TileEntity ? (TileEntity) tile.plant() : null;
        v[1] = pt == null ? 0 : Block.getIdFromBlock(pt.getBlockType());
        v[2] = pt == null ? 0 : pt.getBlockMetadata();
        v[3] = tile.mode | (tile.grouped() ? 32 : 0);
        v[4] = (!tile.feed ? 0 : tile.feedOre ? 2 : 1) | (tile.byproducts ? 4 : 0)
                | (tile.hasOreLineSwitch() ? 16 | (tile.oreLineOn() ? 8 : 0) : 0)
                | (tile.isElectronicsPlant() ? 32 | ((tile.sputterTarget & 3) << 6) : 0)
                | (tile.autoCraft ? 256 : 0);
        int n = Math.min(LINES_UI, tile.lines());
        v[5] = n;
        v[6] = tile.itemLines() ? 1 : 0;
        for (int l = 0; l < n; l++) {
            int b = HEAD + l * PER;
            v[b + L_FLUID] = tile.plant().meLineFluid(l) == null ? -1 : FluidRegistry.getFluidID(tile.plant().meLineFluid(l));
            v[b + L_PLANT] = tile.plant().meStock(l);
            v[b + L_ORDER] = tile.displayOrder(l);
            v[b + L_ME] = tile.meHas[l];
            ItemStack item = tile.lineItem(l);
            v[b + L_ITEM] = item == null ? 0 : net.minecraft.item.Item.getIdFromItem(item.getItem());
            v[b + L_META] = item == null ? 0 : item.getItemDamage();
            v[b + L_KEEP] = tile.keep(l);
            v[b + L_LACK] = tile.lineLacks(l) + 1;
            v[b + L_STATE] = tile.lineState(l);
        }
        return v;
    }

    /** Server: the chosen ores and (once a second) the ores the plant takes now into the hidden slots. */
    void refreshOres() {
        for (int i = 0; i < ORES; i++) {
            ItemStack example = tile.oreExample(i);
            if (!ItemStack.areItemStacksEqual(example, oreView.getStackInSlot(i))) {
                oreView.setInventorySlotContents(i, example);
            }
        }
        if (candTimer-- > 0) {
            return;
        }
        candTimer = 20;
        TileEntityFactorySC plant = tile.plant() instanceof TileEntityFactorySC ? (TileEntityFactorySC) tile.plant() : null;
        List<ItemStack> list = TileFactoryGatewaySA.oreCandidates(plant, CANDIDATES);
        for (int k = 0; k < CANDIDATES; k++) {
            ItemStack s = k < list.size() ? list.get(k) : null;
            if (!ItemStack.areItemStacksEqual(s, candView.getStackInSlot(k))) {
                candView.setInventorySlotContents(k, s);
            }
        }
    }

    @Override
    public void detectAndSendChanges() {
        if (oreMode()) {
            refreshOres();
        }
        super.detectAndSendChanges();
        int[] v = now();
        for (int i = 0; i < v.length; i++) {
            if (v[i] != sent[i]) {
                for (Object o : crafters) {
                    ((ICrafting) o).sendProgressBarUpdate(this, i * 2, v[i] >>> 16);
                    ((ICrafting) o).sendProgressBarUpdate(this, i * 2 + 1, v[i] & 0xFFFF);
                }
                sent[i] = v[i];
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int v) {
        if (id >= 0 && id < half.length) {
            half[id] = v & 0xFFFF;
            int i = id / 2;
            got[i] = half[i * 2] << 16 | half[i * 2 + 1];
        }
    }

    /** Client: a line's value. */
    public int line(int l, int what) {
        return got[HEAD + l * PER + what];
    }

    public int lines() {
        return Math.min(LINES_UI, got[5]);
    }

    public boolean oreMode() {
        return oreView != null;
    }

    public boolean itemLines() {
        return got[6] != 0;
    }

    public boolean online() {
        return got[0] != 0;
    }

    public String plantName() {
        Block b = Block.getBlockById(got[1]);
        return got[1] == 0 || b == null ? null : new ItemStack(b, 1, got[2]).getDisplayName();
    }

    public boolean grouped() { return (got[3] & 32) != 0; }

    public int mode() {
        return got[3] & 31;
    }

    /** 0 off, 1 the dust first, 2 the crushed ore first. */
    public int feedMode() {
        return got[4] & 3;
    }

    public boolean byproducts() {
        return (got[4] & 4) != 0;
    }

    /** The Improved ore plant's ores' line is on. */
    public boolean hasOreLineSwitch() {
        return (got[4] & 16) != 0;
    }

    public boolean oreLineOn() {
        return (got[4] & 8) != 0;
    }

    public boolean isElectronicsPlant() {
        return (got[4] & 32) != 0;
    }

    public int sputterTarget() {
        int t = (got[4] >>> 6) & 3;
        return t > 2 ? 0 : t;
    }

    public boolean autoCraft() {
        return (got[4] & 256) != 0;
    }

    /** Client: two tabs - the ingot lines and the ore list (the Improved ore plant). */
    public boolean tabs() {
        return oreMode() && lines() > 0;
    }

    public boolean feed() {
        return (got[4] & 3) != 0;
    }

    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (tile.grouped() && (!TileFactoryGatewaySA.canConfigure(tile, p)
                || id != BTN_FEED && id != BTN_ORE_LINE && id != BTN_BYPRODUCTS && id != BTN_TARGET && id != BTN_AUTOCRAFT)) {
            return false;
        }
        if (oreMode() && tile.oreOnly()) {
            if (id == BTN_FEED) {
                tile.toggleFeed();
                return true;
            }
            if (id == BTN_AUTOCRAFT) {
                tile.toggleAutoCraft();
                return true;
            }
            return false;
        }
        if (id == BTN_AUTOCRAFT) {
            tile.toggleAutoCraft();
            return true;
        }
        if (id == BTN_ORE_LINE && tile.hasOreLineSwitch()) {
            tile.toggleOreLine();
            return true;
        }
        if (id == BTN_TARGET && tile.isElectronicsPlant()) {
            tile.cycleSputterTarget();
            return true;
        }
        if (id == BTN_MODE) {
            tile.toggleMode();
        } else if (id == BTN_FEED) {
            tile.toggleFeed();
        } else if (id == BTN_BYPRODUCTS) {
            tile.toggleByproducts();
        } else if (id >= BTN_LINE && id < BTN_LINE + LINES_UI * 2) {
            tile.changeKeep((id - BTN_LINE) / 2, (id - BTN_LINE) % 2 == 0 ? -1 : 1);
        } else if (id >= BTN_LINE10 && id < BTN_LINE10 + LINES_UI * 2) {
            tile.changeKeep((id - BTN_LINE10) / 2, (id - BTN_LINE10) % 2 == 0 ? -10 : 10);
        } else {
            return false;
        }
        return true;
    }

    @Override
    public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        if (slot < 0) {
            return super.slotClick(slot, button, mode, player);
        }
        if (oreMode() && mode == 0 && (player == null || !player.worldObj.isRemote)) {   // no real slots: the screen draws the lists
            if (slot < ORES) {
                tile.setOreExample(slot, null);
            } else if (slot < ORES + CANDIDATES) {
                tile.addOreExample(candView.getStackInSlot(slot - ORES));
            }
            // Vanilla suppresses the normal slot update after acknowledging a predicted click.
            // These slots have no client-side prediction, so publish the server result first.
            if (player != null) {
                detectAndSendChanges();
            }
        }
        return null;
    }

    /** Slot ids for the screen's clicks. */
    public static int chosenSlot(int cell) {
        return cell;
    }

    public static int candidateSlot(int k) {
        return ORES + k;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        return null;
    }
}
