package com.saae.cell;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;

import appeng.api.config.FuzzyMode;
import appeng.api.storage.ICellWorkbenchItem;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Six Silicon Age ME Fluid Storage Cells (meta 0..5):
 * 0 = 256K (16 types, 1 024 B), 1 = 1M (32 types, 4 096 B), 2 = 4M (48 types, 16 384 B),
 * 3 = 16M (63 types, 131 072 B), 4 = MONO 16K (1 type, 16 384 B), 5 = MONO 1M (1 type, 1 000 000 B).
 *
 * Implements AE2 ICellWorkbenchItem (whitelist/blacklist via Inverter Card) and AE2-style
 * Shift + Right-Click disassembly when empty.
 */
public class ItemFluidCellSA extends Item implements ICellWorkbenchItem {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    public ItemFluidCellSA() {
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".fluidCell");
        setCreativeTab(ModSAAE.TAB);
        setHasSubtypes(true);
        setMaxDamage(0);
        setMaxStackSize(1);
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        FluidCellTierSA tier = FluidCellTierSA.byMeta(stack == null ? 0 : stack.getItemDamage());
        return "item." + ReferenceSAAE.ASSETS + ".fluidCell." + tier.key;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        for (int i = 0; i < FluidCellTierSA.VALUES.length; i++) {
            list.add(new ItemStack(item, 1, i));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister reg) {
        icons = new IIcon[FluidCellTierSA.VALUES.length];
        for (int i = 0; i < icons.length; i++) {
            icons[i] = reg.registerIcon(ReferenceSAAE.ASSETS + ":fluid_cell_" + i);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int meta) {
        if (icons == null || icons.length == 0) {
            return null;
        }
        int idx = meta < 0 || meta >= icons.length ? 0 : meta;
        return icons[idx];
    }

    /**
     * Disassemble an empty cell back into Housing + Component (+ any installed upgrade card) on Shift + Right-Click.
     */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack == null || player == null || !player.isSneaking()) {
            return stack;
        }
        FluidCellInventorySA inv = new FluidCellInventorySA(stack, null);
        if (!inv.isEmpty()) {
            return stack;
        }
        if (world != null && !world.isRemote) {
            FluidCellTierSA tier = FluidCellTierSA.byMeta(stack.getItemDamage());
            IInventory upg = getUpgradesInventory(stack);
            for (int i = 0; i < upg.getSizeInventory(); i++) {
                ItemStack card = upg.getStackInSlot(i);
                if (card != null && card.stackSize > 0) {
                    giveOrDrop(player, card.copy());
                }
            }
            giveOrDrop(player, new ItemStack(ModSAAE.fluidCellComponent, 1, tier.meta));
            if (player.inventoryContainer != null) {
                player.inventoryContainer.detectAndSendChanges();
            }
        }
        return new ItemStack(ModSAAE.fluidCellHousing, 1);
    }

    private static void giveOrDrop(EntityPlayer player, ItemStack item) {
        if (item == null || item.stackSize <= 0) {
            return;
        }
        if (!player.inventory.addItemStackToInventory(item)) {
            player.dropPlayerItemWithRandomChoice(item, false);
        }
    }

    @Override
    public boolean isEditable(ItemStack is) {
        return is != null && is.getItem() == this;
    }

    @Override
    public IInventory getUpgradesInventory(ItemStack is) {
        return new CellNbtInventorySA(is, CellNbtInventorySA.NBT_UPGRADES, 1, 1, true);
    }

    @Override
    public IInventory getConfigInventory(ItemStack is) {
        return new CellNbtInventorySA(is, CellNbtInventorySA.NBT_CONFIG, 63, 1, false);
    }

    @Override
    public FuzzyMode getFuzzyMode(ItemStack is) {
        return FuzzyMode.IGNORE_ALL;
    }

    @Override
    public void setFuzzyMode(ItemStack is, FuzzyMode fzMode) {
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        FluidCellInventorySA inv = new FluidCellInventorySA(stack, null);
        FluidCellTierSA tier = inv.getTier();
        boolean shift = LangSAAE.shift();

        list.add(LangSAAE.tr("saae.fcell.tip.volume",
                formatBuckets(inv.getUsedMb()),
                formatWhole(tier.capacityBuckets())));

        if (tier.mono) {
            list.add(LangSAAE.tr("saae.fcell.tip.types.mono",
                    Integer.valueOf(inv.getUsedTypes()),
                    Integer.valueOf(tier.maxTypes)));
        } else {
            list.add(LangSAAE.tr("saae.fcell.tip.types",
                    Integer.valueOf(inv.getUsedTypes()),
                    Integer.valueOf(tier.maxTypes)));
        }

        if (inv.isFormatted()) {
            Set<String> flt = inv.getFilterFluids();
            String key = inv.isInverted() ? "saae.fcell.tip.blacklist" : "saae.fcell.tip.whitelist";
            list.add(LangSAAE.tr(key, Integer.valueOf(flt.size())));
            if (shift) {
                int shown = 0;
                for (String fname : flt) {
                    if (shown >= 5) {
                        list.add(LangSAAE.tr("saae.fcell.tip.more", Integer.valueOf(flt.size() - shown)));
                        break;
                    }
                    list.add("  \u00a77- " + fluidDisplayName(fname));
                    shown++;
                }
            }
        }

        Map<String, Long> contents = inv.getStoredSnapshot();
        if (!contents.isEmpty()) {
            int maxShow = shift ? 10 : 5;
            int shown = 0;
            for (Map.Entry<String, Long> e : contents.entrySet()) {
                if (shown >= maxShow) {
                    list.add(LangSAAE.tr("saae.fcell.tip.more", Integer.valueOf(contents.size() - shown)));
                    break;
                }
                long amount = e.getValue() == null ? 0L : e.getValue().longValue();
                list.add("  \u00a7b" + fluidDisplayName(e.getKey()) + "\u00a77: \u00a7f" + formatVolume(amount));
                shown++;
            }
        } else {
            list.add(LangSAAE.tr("saae.fcell.tip.disassemble"));
        }

        if (shift) {
            list.add(LangSAAE.tr("saae.fcell.tip.drain", formatDrain(tier.idleDrain)));
            list.add(LangSAAE.tr("saae.fcell.tip.workbench"));
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }

    private static String fluidDisplayName(String fluidName) {
        Fluid f = FluidRegistry.getFluid(fluidName);
        if (f == null) {
            return fluidName;
        }
        return f.getLocalizedName(new FluidStack(f, 1));
    }

    public static String formatWhole(long value) {
        String s = Long.toString(value);
        int len = s.length();
        if (len <= 3) {
            return s;
        }
        StringBuilder sb = new StringBuilder(len + len / 3);
        int rem = len % 3;
        if (rem > 0) {
            sb.append(s, 0, rem);
            if (rem < len) {
                sb.append(' ');
            }
        }
        for (int i = rem; i < len; i += 3) {
            sb.append(s, i, i + 3);
            if (i + 3 < len) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    public static String formatBuckets(long mb) {
        if (mb <= 0L) {
            return "0";
        }
        long whole = mb / 1000L;
        long frac = mb % 1000L;
        if (frac == 0L) {
            return formatWhole(whole);
        }
        long hundredths = frac / 10L;
        if (hundredths == 0L) {
            return formatWhole(whole) + ".01";
        }
        if (hundredths % 10L == 0L) {
            return formatWhole(whole) + "." + (hundredths / 10L);
        }
        return formatWhole(whole) + "." + (hundredths < 10L ? "0" : "") + hundredths;
    }

    public static String formatVolume(long mb) {
        if (mb <= 0L) {
            return "0 mB";
        }
        if (mb < 1000L) {
            return formatWhole(mb) + " mB";
        }
        return formatBuckets(mb) + " B";
    }

    private static String formatDrain(double drain) {
        if (drain == (long) drain) {
            return Long.toString((long) drain);
        }
        return Double.toString(drain);
    }
}
