package com.saae.block;

import appeng.api.implementations.items.IMemoryCard;
import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.tile.TileFactoryGatewaySA;
import com.saae.tile.TileMultiControllerSA;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

public class BlockMultiControllerSA extends BlockFactoryGatewaySA {
    static final String CARD = "tile.siliconageae2.multiController";
    public BlockMultiControllerSA() {
        setBlockName(ReferenceSAAE.ASSETS + ".multiController");
    }
    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        return new TileMultiControllerSA();
    }
    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        super.registerBlockIcons(reg);
        blockIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":multiController");
    }
    @Override
    public boolean onBlockActivated(World w, int x, int y, int z, EntityPlayer p, int s, float a, float b, float c) {
        if (w.isRemote)
            return true;
        TileMultiControllerSA t = (TileMultiControllerSA) w.getTileEntity(x, y, z);
        ItemStack held = p.getCurrentEquippedItem();
        if (p.isSneaking() && held != null && held.getItem() instanceof IMemoryCard) {
            if (TileFactoryGatewaySA.canConfigure(t, p)) {
                ((IMemoryCard) held.getItem()).setMemoryCardContents(held, CARD, t.card());
                p.addChatMessage(new ChatComponentTranslation("saae.multi.saved"));
            } else
                p.addChatMessage(new ChatComponentTranslation("saae.multi.permission"));
        } else
            p.openGui(SAAEMod.instance, ModSAAE.GUI_MULTI, w, x, y, z);
        return true;
    }
}
