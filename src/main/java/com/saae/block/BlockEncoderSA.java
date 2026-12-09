package com.saae.block;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.tile.TileEncoderSA;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/** The Fluid Pattern Encoder's block (see TileEncoderSA). Not part of the ME network: it only writes patterns. */
public class BlockEncoderSA extends BlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon top;

    public BlockEncoderSA() {
        super(Material.iron);
        setHardness(2.2F);
        setResistance(10F);
        setStepSound(soundTypeMetal);
        setBlockName(ReferenceSAAE.ASSETS + ".encoder");
        setCreativeTab(ModSAAE.TAB);
    }

    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        return new TileEncoderSA();
    }

    @Override
    public boolean onBlockActivated(World w, int x, int y, int z, EntityPlayer p, int side, float hx, float hy, float hz) {
        if (p.isSneaking()) {
            return false;
        }
        if (!w.isRemote) {
            p.openGui(SAAEMod.instance, ModSAAE.GUI_ENCODER, w, x, y, z);
        }
        return true;
    }

    @Override
    public void breakBlock(World w, int x, int y, int z, Block b, int meta) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (!w.isRemote && te instanceof TileEncoderSA) {
            for (int i = 0; i < ((TileEncoderSA) te).getSizeInventory(); i++) {
                ItemStack s = ((TileEncoderSA) te).getStackInSlot(i);
                if (s != null) {
                    BlockPatternInterfaceSA.dropWhole(w, x, y, z, s);
                }
            }
        }
        super.breakBlock(w, x, y, z, b, meta);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        blockIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":encoder_side");
        top = reg.registerIcon(ReferenceSAAE.ASSETS + ":encoder_top");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int s, int meta) {
        return s == 1 ? top : blockIcon;
    }
}
