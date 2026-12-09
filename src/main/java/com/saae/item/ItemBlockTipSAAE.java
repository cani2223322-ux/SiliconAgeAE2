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
        wrap(list, "§7", LangSAAE.tr(base + ".tip"));
        if (LangSAAE.shift()) {
            for (String l : LangSAAE.tr(base + ".tip.more").split("\\\\n")) {
                wrap(list, "§7", l);
            }
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }

    /** Tooltip width, px: a long line is wrapped so the tooltip never runs off the screen. */
    public static final int TIP_WIDTH = 240;

    /** Adds `text` wrapped to TIP_WIDTH, each line with `prefix` (a colour). */
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void wrap(List list, String prefix, String text) {
        net.minecraft.client.gui.FontRenderer fr = net.minecraft.client.Minecraft.getMinecraft().fontRenderer;
        if (fr == null) {
            list.add(prefix + text);
            return;
        }
        for (Object o : fr.listFormattedStringToWidth(text, TIP_WIDTH)) {
            list.add(prefix + o);
        }
    }
}
