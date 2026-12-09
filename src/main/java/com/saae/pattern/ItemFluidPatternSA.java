package com.saae.pattern;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.util.LangSAAE;

import appeng.api.AEApi;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Fluid Pattern: an AE2 processing pattern that also holds fluids (exact mB). Only the Improved ME Pattern
 * Interface works it - AE2's own ME Interface and Extra Cells' fluid interface are given no pattern for it (they
 * would push the items without the fluids and leave the machine waiting). Sneak + right-click in the air wipes
 * it back to a blank pattern.
 */
public class ItemFluidPatternSA extends Item implements ICraftingPatternItem {

    public ItemFluidPatternSA() {
        setMaxStackSize(1);
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".fluidPattern");
        setTextureName(ReferenceSAAE.ASSETS + ":fluid_pattern");
        setCreativeTab(com.saae.init.ModSAAE.TAB);
    }

    @Override
    public ICraftingPatternDetails getPatternForItem(ItemStack stack, World world) {
        if (askedByForeignInterface()) {
            return null;
        }
        FluidPatternData d = FluidPatternData.read(stack);
        return d == null ? null : new FluidPatternDetails(stack, d);
    }

    /**
     * AE2's ME Interface (DualityInterface) and Extra Cells' interfaces read any ICraftingPatternItem in their
     * pattern slots; they get nothing from this one. Everything else (AE2's crafting CPU restoring its jobs on
     * load, our interface) gets the pattern.
     */
    static boolean askedByForeignInterface() {
        StackTraceElement[] st = Thread.currentThread().getStackTrace();
        for (int i = 2; i < st.length && i < 12; i++) {
            String c = st[i].getClassName();
            if (c.startsWith("appeng.helpers.DualityInterface") || c.startsWith("extracells.")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player.isSneaking() && !world.isRemote) {
            ItemStack blank = blankPattern();
            if (blank != null) {
                return blank;                                 // wiped: a blank AE2 pattern again
            }
        }
        return stack;
    }

    public static ItemStack blankPattern() {
        return AEApi.instance().definitions().materials().blankPattern().maybeStack(1).orNull();
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        FluidPatternData d = FluidPatternData.read(stack);
        if (d == null) {
            com.saae.item.ItemBlockTipSAAE.wrap(list, "", LangSAAE.tr("saae.pattern.tip.empty"));
            return;
        }
        if (d.isFactory()) {
            com.saae.item.ItemBlockTipSAAE.wrap(list, "", LangSAAE.tr("saae.pattern.tip.factory"));
        } else if (d.source != null) {
            list.add(LangSAAE.tr("saae.pattern.tip.machine", LangSAAE.tr(d.source)));
        }
        list.add(LangSAAE.tr("saae.pattern.tip.in"));
        for (ItemStack s : d.inputs) {
            list.add("  §7" + s.stackSize + " x " + s.getDisplayName());
        }
        for (FluidStack f : d.fluids) {
            list.add("  §b" + f.amount + " mB " + f.getLocalizedName());
        }
        list.add(LangSAAE.tr("saae.pattern.tip.out"));
        for (ItemStack s : d.outputs) {
            list.add("  §a" + s.stackSize + " x " + s.getDisplayName());
        }
        if (LangSAAE.shift()) {
            com.saae.item.ItemBlockTipSAAE.wrap(list, "", LangSAAE.tr("saae.pattern.tip.how"));
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister reg) {
        itemIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":fluid_pattern");
    }
}
