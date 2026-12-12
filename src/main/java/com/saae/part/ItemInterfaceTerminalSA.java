package com.saae.part;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.item.ItemBlockTipSAAE;
import com.saae.util.LangSAAE;

import appeng.api.AEApi;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Item form of the ME Improved Interface Terminal cable panel (IPartItem). */
public class ItemInterfaceTerminalSA extends Item implements IPartItem {

    public ItemInterfaceTerminalSA() {
        setCreativeTab(ModSAAE.TAB);
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".interfaceTerminal");
        setMaxStackSize(64);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getSpriteNumber() {
        return 0;
    }

    @Override
    public IPart createPartFromItemStack(ItemStack is) {
        return new PartInterfaceTerminalSA(is);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
            int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        return AEApi.instance().partHelper().placeBus(stack, x, y, z, side, player, world);
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        ItemBlockTipSAAE.wrap(list, "\u00a77", LangSAAE.tr("item.siliconageae2.interfaceTerminal.tip"));
        if (GuiScreen.isShiftKeyDown()) {
            for (String para : LangSAAE.tr("item.siliconageae2.interfaceTerminal.tip.more").split("\n")) {
                ItemBlockTipSAAE.wrap(list, "\u00a77", para);
            }
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }
}
