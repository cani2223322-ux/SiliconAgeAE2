package com.saae.cell;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.item.ItemBlockTipSAAE;
import com.saae.util.LangSAAE;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Empty ME Fluid Storage Cell Housing (AE2-style). Combines shapelessly with any Fluid Storage Component.
 */
public class ItemFluidCellHousingSA extends Item {

    public ItemFluidCellHousingSA() {
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".fluidCellHousing");
        setTextureName(ReferenceSAAE.ASSETS + ":fluid_cell_housing");
        setCreativeTab(ModSAAE.TAB);
        setMaxStackSize(64);
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        ItemBlockTipSAAE.wrap(list, "\u00a77", LangSAAE.tr("saae.fcell.housing.tip"));
    }
}
