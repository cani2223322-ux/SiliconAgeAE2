package com.saae.cell;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.item.ItemBlockTipSAAE;
import com.saae.util.LangSAAE;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/**
 * Six Fluid Storage Components (meta 0..5) used to craft ME Fluid Storage Cells.
 */
public class ItemFluidCellComponentSA extends Item {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    public ItemFluidCellComponentSA() {
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".fluidCellComponent");
        setCreativeTab(ModSAAE.TAB);
        setHasSubtypes(true);
        setMaxDamage(0);
        setMaxStackSize(64);
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        FluidCellTierSA tier = FluidCellTierSA.byMeta(stack == null ? 0 : stack.getItemDamage());
        return "item." + ReferenceSAAE.ASSETS + ".fluidCellComponent." + tier.key;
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
            icons[i] = reg.registerIcon(ReferenceSAAE.ASSETS + ":fluid_comp_" + i);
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

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        FluidCellTierSA tier = FluidCellTierSA.byMeta(stack == null ? 0 : stack.getItemDamage());
        String cap = ItemFluidCellSA.formatWhole(tier.capacityBuckets());
        if (tier.mono) {
            list.add(LangSAAE.tr("saae.fcell.comp.spec.mono", cap));
        } else {
            list.add(LangSAAE.tr("saae.fcell.comp.spec", cap, Integer.valueOf(tier.maxTypes)));
        }
        ItemBlockTipSAAE.wrap(list, "\u00a78", LangSAAE.tr("saae.fcell.comp.tip"));
    }
}
