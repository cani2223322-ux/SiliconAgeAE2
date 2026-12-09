package com.saae.gui;

import com.saae.tile.TileFactoryGatewaySA;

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
 */
public class ContainerFactoryGatewaySA extends Container {

    public static final int W = 340, H = 240;
    public static final int BTN_MODE = 0, BTN_FEED = 1, BTN_LINE = 2, BTN_LINE10 = 70, BTN_BYPRODUCTS = 60, LINES_UI = 28;
    /** The ints: online, the plant's block id and meta, mode, feed, lines; then per line PER of them. */
    static final int HEAD = 7, PER = 7;
    static final int L_FLUID = 0, L_PLANT = 1, L_ORDER = 2, L_ME = 3, L_KEEP = 4, L_ITEM = 5, L_META = 6;

    static final int ORE_X = 89, ORE_Y = 102, INV_X = 89, INV_Y = 151;
    private static final int ORES = TileFactoryGatewaySA.ORE_FILTER_SLOTS;
    private final InventoryBasic oreView = new InventoryBasic("oreFilter", false, ORES);

    public final TileFactoryGatewaySA tile;
    private final int[] sent = new int[HEAD + LINES_UI * PER];
    /** Client copies. */
    public final int[] got = new int[HEAD + LINES_UI * PER];
    private final int[] half = new int[(HEAD + LINES_UI * PER) * 2];

    public ContainerFactoryGatewaySA(InventoryPlayer inv, TileFactoryGatewaySA tile) {
        this.tile = tile;
        for (int i = 0; i < ORES; i++) {
            addSlotToContainer(new Slot(oreView, i, ORE_X + i * 18, ORE_Y) {
                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean canTakeStack(EntityPlayer player) {
                    return false;
                }

                @Override
                public boolean func_111238_b() {
                    return oreControls();
                }
            });
        }
        for (int i = 0; i < 27; i++) {
            addSlotToContainer(playerSlot(inv, i + 9, INV_X + i % 9 * 18, INV_Y + i / 9 * 18));
        }
        for (int i = 0; i < 9; i++) {
            addSlotToContainer(playerSlot(inv, i, INV_X + i * 18, INV_Y + 58));
        }
        java.util.Arrays.fill(sent, Integer.MIN_VALUE);
    }

    private Slot playerSlot(InventoryPlayer inv, int index, int x, int y) {
        return new Slot(inv, index, x, y) {
            @Override
            public boolean func_111238_b() {
                return oreControls();
            }
        };
    }

    private boolean oreControls() {
        return tile.getWorldObj().isRemote ? oreMode() : tile.oreMode();
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        return tile.getWorldObj().getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile
                && p.getDistanceSq(tile.xCoord + 0.5, tile.yCoord + 0.5, tile.zCoord + 0.5) <= 64;
    }

    private int[] now() {
        int[] v = new int[sent.length];
        v[0] = tile.online() ? 1 : 0;
        TileEntity pt = tile.plant() instanceof TileEntity ? (TileEntity) tile.plant() : null;
        v[1] = pt == null ? 0 : Block.getIdFromBlock(pt.getBlockType());
        v[2] = pt == null ? 0 : pt.getBlockMetadata();
        v[3] = tile.mode;
        v[4] = (!tile.feed ? 0 : tile.feedOre ? 2 : 1) | (tile.byproducts ? 4 : 0);
        int n = Math.min(LINES_UI, tile.lines());
        v[5] = n;
        v[6] = tile.oreMode() ? 1 : tile.itemLines() ? 2 : 0;
        for (int l = 0; l < n; l++) {
            int b = HEAD + l * PER;
            v[b + L_FLUID] = tile.plant().meLineFluid(l) == null ? -1 : FluidRegistry.getFluidID(tile.plant().meLineFluid(l));
            v[b + L_PLANT] = tile.plant().meStock(l);
            v[b + L_ORDER] = tile.order(l);
            v[b + L_ME] = tile.meHas[l];
            ItemStack item = tile.lineItem(l);
            v[b + L_ITEM] = item == null ? 0 : net.minecraft.item.Item.getIdFromItem(item.getItem());
            v[b + L_META] = item == null ? 0 : item.getItemDamage();
            v[b + L_KEEP] = tile.keep(l);
        }
        return v;
    }

    @Override
    public void detectAndSendChanges() {
        for (int i = 0; i < ORES; i++) {
            ItemStack example = tile.oreExample(i);
            if (!ItemStack.areItemStacksEqual(example, oreView.getStackInSlot(i))) {
                oreView.setInventorySlotContents(i, example);
            }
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
        return got[6] == 1;
    }

    public boolean itemLines() {
        return got[6] == 2;
    }

    public boolean online() {
        return got[0] != 0;
    }

    public String plantName() {
        Block b = Block.getBlockById(got[1]);
        return got[1] == 0 || b == null ? null : new ItemStack(b, 1, got[2]).getDisplayName();
    }

    public int mode() {
        return got[3];
    }

    /** 0 off, 1 the dust first, 2 the crushed ore first. */
    public int feedMode() {
        return got[4] & 3;
    }

    public boolean byproducts() {
        return (got[4] & 4) != 0;
    }

    public boolean feed() {
        return (got[4] & 3) != 0;
    }

    @Override
    public boolean enchantItem(EntityPlayer p, int id) {
        if (tile.oreMode() && id != BTN_FEED) {
            return false;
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
        if (slot >= 0 && !oreControls()) {
            return null;
        }
        if (slot >= 0 && slot < ORES) {
            if (mode == 0 && !tile.getWorldObj().isRemote) {
                tile.setOreExample(slot, button == 1 ? null : player.inventory.getItemStack());
            }
            return null;
        }
        return super.slotClick(slot, button, mode, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer p, int index) {
        if (oreControls() && !tile.getWorldObj().isRemote && index >= ORES && index < inventorySlots.size()) {
            ItemStack stack = ((Slot) inventorySlots.get(index)).getStack();
            if (stack != null) {
                for (int i = 0; i < ORES; i++) {
                    if (tile.oreExample(i) == null) {
                        tile.setOreExample(i, stack);
                        break;
                    }
                }
            }
        }
        return null;
    }
}
