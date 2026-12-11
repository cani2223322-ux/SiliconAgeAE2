package com.saae.block;

import java.util.List;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.tile.TilePatternInterfaceSA;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/** The Improved ME Pattern Interface's block (see TilePatternInterfaceSA). */
public class BlockPatternInterfaceSA extends BlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon side, bottom;

    public BlockPatternInterfaceSA() {
        super(Material.iron);
        setHardness(2.2F);
        setResistance(10F);
        setStepSound(soundTypeMetal);
        setBlockName(ReferenceSAAE.ASSETS + ".patternInterface");
        setCreativeTab(ModSAAE.TAB);
    }

    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        return new TilePatternInterfaceSA();
    }

    @Override
    public boolean onBlockActivated(World w, int x, int y, int z, EntityPlayer p, int side, float hx, float hy, float hz) {
        if (p.isSneaking()) {
            return false;
        }
        if (!w.isRemote) {
            p.openGui(SAAEMod.instance, ModSAAE.GUI_INTERFACE, w, x, y, z);
        }
        return true;
    }

    @Override
    public void onBlockPlacedBy(World w, int x, int y, int z, EntityLivingBase who, ItemStack stack) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (!w.isRemote && te instanceof TilePatternInterfaceSA && who instanceof EntityPlayer) {
            ((TilePatternInterfaceSA) te).setOwner((EntityPlayer) who);
        }
    }

    @Override
    public void breakBlock(World w, int x, int y, int z, Block b, int meta) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (!w.isRemote && te instanceof TilePatternInterfaceSA) {
            List<ItemStack> drops = ((TilePatternInterfaceSA) te).dropsOnBreak();
            for (ItemStack s : drops) {
                dropWhole(w, x, y, z, s);
            }
        }
        super.breakBlock(w, x, y, z, b, meta);
    }

    /** Drops a stack whose size may pass its max (the send buffer keeps AE2's counts). */
    static void dropWhole(World w, int x, int y, int z, ItemStack s) {
        while (s.stackSize > 0) {
            ItemStack part = s.copy();
            part.stackSize = Math.min(s.stackSize, s.getMaxStackSize());
            s.stackSize -= part.stackSize;
            EntityItem e = new EntityItem(w, x + 0.5, y + 0.5, z + 0.5, part);
            w.spawnEntityInWorld(e);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        blockIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface");
        side = reg.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_side");
        bottom = reg.registerIcon(ReferenceSAAE.ASSETS + ":pattern_interface_bottom");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int s, int meta) {
        if (s == 1) {
            return blockIcon;
        }
        if (s == 0) {
            return bottom;
        }
        return side;
    }
}
