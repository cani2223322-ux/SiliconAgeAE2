package com.saae.conduit;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.item.ItemBlockTipSAAE;
import com.saae.util.LangSAAE;
import com.sc.block.BlockConduitSC;
import com.sc.conduit.ConduitKind;
import com.sc.conduit.MeConduitBridgeSC;
import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityConduitBundleSC;

import appeng.api.AEApi;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Improved ME Smart Cable (32 channels, 17 AE2 colours) that shares SiliconAge's conduit bundle
 * with power cables, fluid pipes and item tubes in one block.
 * Damage 0..15 = AEColor dye colours, 16 = Fluix (default, connects to all colours).
 */
public class ItemMeSmartCableSA extends Item {

    public ItemMeSmartCableSA() {
        setCreativeTab(ModSAAE.TAB);
        setUnlocalizedName(ReferenceSAAE.ASSETS + ".meSmartCable");
        setHasSubtypes(true);
        setMaxStackSize(64);
    }

    public static int colorOf(ItemStack stack) {
        if (stack == null) {
            return MeConduitBridgeSC.COLOR_FLUIX;
        }
        int d = stack.getItemDamage();
        return (d >= 0 && d <= MeConduitBridgeSC.COLOR_FLUIX) ? d : MeConduitBridgeSC.COLOR_FLUIX;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getSpriteNumber() {
        return 0;
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    @SideOnly(Side.CLIENT)
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        list.add(new ItemStack(item, 1, MeConduitBridgeSC.COLOR_FLUIX));
        for (int c = 0; c < 16; c++) {
            list.add(new ItemStack(item, 1, c));
        }
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        int c = colorOf(stack);
        MeConduitBridgeSC bridge = MeConduitBridgeSC.get();
        String colorName = bridge == null ? "Fluix" : bridge.colorLabel(c);
        return LangSAAE.tr("item.siliconageae2.meSmartCable.name", colorName);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
            int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (stack == null || stack.stackSize <= 0) {
            return false;
        }
        int color = colorOf(stack);
        if (addTo(stack, player, world, x, y, z, side, color)) {
            return true;
        }
        Block clicked = world.getBlock(x, y, z);
        if (clicked == Blocks.snow_layer && (world.getBlockMetadata(x, y, z) & 7) < 1) {
            side = 1;
        } else if (!clicked.isReplaceable(world, x, y, z)) {
            ForgeDirection d = ForgeDirection.getOrientation(side);
            x += d.offsetX;
            y += d.offsetY;
            z += d.offsetZ;
        }
        if (addTo(stack, player, world, x, y, z, side, color)) {
            return true;
        }
        if (y < 0 || y >= 255 || !player.canPlayerEdit(x, y, z, side, stack)
                || !world.getBlock(x, y, z).isReplaceable(world, x, y, z)) {
            return false;
        }
        ConduitKind k = ConduitKind.ME;
        if (!world.checkNoEntityCollision(AxisAlignedBB.getBoundingBox(
                x + k.lo(0), y + k.lo(1), z + k.lo(2),
                x + k.hi(0), y + k.hi(1), z + k.hi(2)))) {
            return false;
        }
        if (!world.setBlock(x, y, z, ModBlocks.conduitBundle, 0, 3)) {
            return false;
        }
        TileEntityConduitBundleSC te = BlockConduitSC.bundle(world, x, y, z);
        if (te != null) {
            if (!world.isRemote && player != null) {
                te.setMeOwnerId(AEApi.instance().registries().players().getID(player));
            }
            te.addPart(ConduitKind.ME, color);
        }
        placed(stack, player, world, x, y, z);
        return true;
    }

    private boolean addTo(ItemStack stack, EntityPlayer player, World world,
            int x, int y, int z, int side, int color) {
        TileEntityConduitBundleSC te = BlockConduitSC.bundle(world, x, y, z);
        if (te == null || te.has(ConduitKind.ME) || !player.canPlayerEdit(x, y, z, side, stack)
                || com.sc.ShieldEventHandler.privateFor(world, player, x, y, z)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (net.minecraftforge.event.ForgeEventFactory.onPlayerBlockPlace(player,
                net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(world, x, y, z),
                ForgeDirection.getOrientation(side)).isCanceled()) {
            return false;
        }
        if (player != null) {
            te.setMeOwnerId(AEApi.instance().registries().players().getID(player));
        }
        te.addPart(ConduitKind.ME, color);
        placed(stack, player, world, x, y, z);
        return true;
    }

    private void placed(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        Block block = ModBlocks.conduitBundle;
        world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, block.stepSound.func_150496_b(),
                (block.stepSound.getVolume() + 1.0F) / 2.0F, block.stepSound.getPitch() * 0.8F);
        if (player == null || !player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean adv) {
        ItemBlockTipSAAE.wrap(list, "\u00a7b", LangSAAE.tr("item.siliconageae2.meSmartCable.tip"));
        if (GuiScreen.isShiftKeyDown()) {
            for (String para : LangSAAE.tr("item.siliconageae2.meSmartCable.tip.more").split("\n")) {
                ItemBlockTipSAAE.wrap(list, "\u00a77", para);
            }
        } else {
            list.add(LangSAAE.tr("saae.tip.shift"));
        }
    }
}
