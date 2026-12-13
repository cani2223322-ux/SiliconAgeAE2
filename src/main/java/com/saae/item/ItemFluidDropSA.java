package com.saae.item;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.util.LangSAAE;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * A drop: 1 mB of a fluid as an item, so AE2's autocrafting can order and count fluids (AE2 waits only for items). The Factory Gateway gives
 * drops for what a plant made; a drop that lands in the network's storage is turned back into the fluid itself in the ME fluid storage.
 * NBT {"F": the fluid's name}; not in the creative tab.
 */
public class ItemFluidDropSA extends Item {

    public static final String FLUID = "F";
    /** Damage 1: a gateway's order token - a line's crafting option takes one (AE2 runs no job with nothing in), the gateway's storage
     *  always has them and swallows them back. */
    public static final int TOKEN = 1;
    /** Damage 2: a non-craftable blocker indicator shown in AE2's crafting plan when a plant line is not ready. */
    public static final int BLOCKER = 2;
    public static final String BLOCKER_KEY = "K", BLOCKER_ARG = "A";

    public ItemFluidDropSA() {
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".drop");
        setTextureName(ReferenceSAAE.ASSETS + ":drop");
        setMaxStackSize(64);
        setHasSubtypes(true);
    }

    public static ItemStack token(int n) {
        return new ItemStack(ModSAAE.drop, n, TOKEN);
    }

    public static boolean isToken(ItemStack s) {
        return s != null && s.getItem() == ModSAAE.drop && s.getItemDamage() == TOKEN;
    }

    public static ItemStack blocker(String key, String argKey) {
        ItemStack s = new ItemStack(ModSAAE.drop, 1, BLOCKER);
        NBTTagCompound t = new NBTTagCompound();
        t.setString(BLOCKER_KEY, key == null ? "" : key);
        if (argKey != null && !argKey.isEmpty()) {
            t.setString(BLOCKER_ARG, argKey);
        }
        s.setTagCompound(t);
        return s;
    }

    public static boolean isBlocker(ItemStack s) {
        return s != null && s.getItem() == ModSAAE.drop && s.getItemDamage() == BLOCKER;
    }

    /** `mb` drops of `f` (the stack size may pass 64 - AE2 counts it). */
    public static ItemStack of(Fluid f, int mb) {
        ItemStack s = new ItemStack(ModSAAE.drop, mb);
        NBTTagCompound t = new NBTTagCompound();
        t.setString(FLUID, f.getName());
        s.setTagCompound(t);
        return s;
    }

    /** The fluid of a drop (null - not a drop, or a fluid no longer there). */
    public static Fluid fluidOf(ItemStack s) {
        if (s == null || s.getItem() != ModSAAE.drop || s.getItemDamage() != 0 || !s.hasTagCompound()) {
            return null;
        }
        return FluidRegistry.getFluid(s.getTagCompound().getString(FLUID));
    }

    @Override
    public String getItemStackDisplayName(ItemStack s) {
        if (isToken(s)) {
            return LangSAAE.tr("item.siliconageae2.token.name");
        }
        if (isBlocker(s)) {
            NBTTagCompound t = s.getTagCompound();
            String key = t == null ? "" : t.getString(BLOCKER_KEY);
            String arg = t == null ? "" : t.getString(BLOCKER_ARG);
            if (key.isEmpty()) {
                return LangSAAE.tr("saae.blocker.generic");
            }
            return arg.isEmpty() ? LangSAAE.tr(key) : LangSAAE.tr(key, LangSAAE.tr(arg));
        }
        Fluid f = fluidOf(s);
        return LangSAAE.tr("item.siliconageae2.drop.name", f == null ? "?" : f.getLocalizedName(new FluidStack(f, 1)));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getColorFromItemStack(ItemStack s, int pass) {
        if (isBlocker(s)) {
            return 0xFF4A4A;
        }
        Fluid f = fluidOf(s);
        if (isToken(s)) {
            return 0xFFB028;
        }
        int c = f == null ? 0xFFFFFF : f.getColor();
        return c == 0xFFFFFF && f != null && f.getIcon() != null ? 0x9EE8FF : c;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack s, EntityPlayer p, List list, boolean adv) {
        String key = isBlocker(s) ? "saae.blocker.tip" : isToken(s) ? "saae.token.tip" : "saae.drop.tip";
        ItemBlockTipSAAE.wrap(list, "", LangSAAE.tr(key));
    }
}
