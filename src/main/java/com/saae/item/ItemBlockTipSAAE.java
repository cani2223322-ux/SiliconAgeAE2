package com.saae.item;

import java.util.List;

import com.saae.util.LangSAAE;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * The addon's blocks as items, with the core's tooltip scheme: a one-line summary, the details on Shift
 * (keys "<unlocalized name>.tip" and ".tip.more", lines split by "\n").
 */
public class ItemBlockTipSAAE extends ItemBlock {

    public ItemBlockTipSAAE(Block b) {
        super(b);
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        String base = getUnlocalizedName(stack);
        list.add("§7" + LangSAAE.tr(base + ".tip"));
        if (LangSAAE.shift()) {
            for (String l : LangSAAE.tr(base + ".tip.more").split("\\\\n")) {
                list.add("§7" + l);
            }
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }
}
