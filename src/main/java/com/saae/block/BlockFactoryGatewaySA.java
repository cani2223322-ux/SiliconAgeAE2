package com.saae.block;

import com.saae.ReferenceSAAE;
import com.saae.SAAEMod;
import com.saae.init.ModSAAE;
import com.saae.tile.TileFactoryGatewaySA;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

/** The ME Factory Gateway's block (see TileFactoryGatewaySA). */
public class BlockFactoryGatewaySA extends BlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon side;

    public BlockFactoryGatewaySA() {
        super(Material.iron);
        setHardness(2.2F);
        setResistance(10F);
        setStepSound(soundTypeMetal);
        setBlockName(ReferenceSAAE.ASSETS + ".gateway");
        setCreativeTab(ModSAAE.TAB);
    }

    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        return new TileFactoryGatewaySA();
    }

    @Override
    public boolean onBlockActivated(World w, int x, int y, int z, EntityPlayer p, int s, float hx, float hy, float hz) {
        ItemStack held = p.getCurrentEquippedItem();
        if (!p.isSneaking() && held != null && held.getItem() instanceof appeng.api.implementations.items.IMemoryCard) {
            appeng.api.implementations.items.IMemoryCard card = (appeng.api.implementations.items.IMemoryCard) held.getItem();
            if (BlockMultiControllerSA.CARD.equals(card.getSettingsName(held))) {
                if (!w.isRemote) {
                    com.saae.tile.TileMultiControllerSA controller = com.saae.tile.TileMultiControllerSA.fromCard(card.getData(held));
                    String message = controller == null ? "network" : controller.bind((TileFactoryGatewaySA)w.getTileEntity(x,y,z),p);
                    p.addChatMessage(new net.minecraft.util.ChatComponentTranslation("saae.multi."+message));
                }
                return true;
            }
        }
        if (p.isSneaking()) {
            return false;
        }
        if (!w.isRemote) {
            TileEntity tile = w.getTileEntity(x, y, z);
            if (tile instanceof TileFactoryGatewaySA) {
                TileFactoryGatewaySA gw = (TileFactoryGatewaySA) tile;
                int gui = gw.hasOreFilterTarget() ? ModSAAE.GUI_GATEWAY_ORES
                        : gw.hasBridgeTarget() ? ModSAAE.GUI_GATEWAY_BRIDGE : ModSAAE.GUI_GATEWAY;
                p.openGui(SAAEMod.instance, gui, w, x, y, z);
            }
        }
        return true;
    }

    @Override
    public void onBlockPlacedBy(World w, int x, int y, int z, EntityLivingBase who, ItemStack stack) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (!w.isRemote && te instanceof TileFactoryGatewaySA && who instanceof EntityPlayer) {
            ((TileFactoryGatewaySA) te).setOwner((EntityPlayer) who);
        }
    }

    @Override
    public void breakBlock(World w, int x, int y, int z, Block b, int meta) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (!w.isRemote && te instanceof TileFactoryGatewaySA) {
            ((TileFactoryGatewaySA) te).onBreak();
        }
        super.breakBlock(w, x, y, z, b, meta);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        blockIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":gateway");
        side = reg.registerIcon(ReferenceSAAE.ASSETS + ":gateway_side");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int s, int meta) {
        return s < 2 ? side : blockIcon;
    }
}
