package com.saae.block;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.tile.TileDisposalTankSA;
import com.saae.tile.TileMultiControllerSA;

import appeng.api.implementations.items.IMemoryCard;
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
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/** ME Disposal Tank block: links to an ME Factory Multicontroller via AE2 Memory Card. */
public class BlockDisposalTankSA extends BlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon topIcon, bottomIcon;

    public BlockDisposalTankSA() {
        super(Material.iron);
        setHardness(2.4F);
        setResistance(10F);
        setStepSound(soundTypeMetal);
        setBlockName(ReferenceSAAE.ASSETS + ".disposalTank");
        setCreativeTab(ModSAAE.TAB);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileDisposalTankSA();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player,
            int side, float hx, float hy, float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (!player.isSneaking() && held != null && held.getItem() instanceof IMemoryCard) {
            IMemoryCard card = (IMemoryCard) held.getItem();
            if (BlockMultiControllerSA.CARD.equals(card.getSettingsName(held))) {
                if (!world.isRemote) {
                    TileEntity te = world.getTileEntity(x, y, z);
                    TileMultiControllerSA ctrl = TileMultiControllerSA.fromCard(card.getData(held));
                    String msg = (ctrl == null || !(te instanceof TileDisposalTankSA))
                            ? "network"
                            : ctrl.bindDisposal((TileDisposalTankSA) te, player);
                    player.addChatMessage(new ChatComponentTranslation("saae.multi." + msg));
                }
                return true;
            }
        }
        if (player.isSneaking()) {
            return false;
        }
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TileDisposalTankSA) {
                TileDisposalTankSA tank = (TileDisposalTankSA) te;
                boolean bound = TileMultiControllerSA.isDisposalBound(tank.disposalId());
                if (!tank.online()) {
                    player.addChatMessage(new ChatComponentTranslation("saae.disposal.chat.offline"));
                } else if (!bound) {
                    player.addChatMessage(new ChatComponentTranslation("saae.disposal.chat.unbound"));
                } else if (tank.lastRatePerSecond() > 0 && !tank.lastFluid().isEmpty()) {
                    Fluid f = FluidRegistry.getFluid(tank.lastFluid());
                    String fn = f == null ? tank.lastFluid() : f.getLocalizedName(new FluidStack(f, 1));
                    player.addChatMessage(new ChatComponentTranslation("saae.disposal.chat.working",
                            fn, Integer.valueOf(tank.lastRatePerSecond())));
                } else {
                    player.addChatMessage(new ChatComponentTranslation("saae.disposal.chat.idle",
                            Integer.valueOf(TileDisposalTankSA.RATE_PER_SECOND)));
                }
            }
        }
        return true;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase who, ItemStack stack) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof TileDisposalTankSA && who instanceof EntityPlayer) {
            ((TileDisposalTankSA) te).setOwner((EntityPlayer) who);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof TileDisposalTankSA) {
            ((TileDisposalTankSA) te).onBreak();
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister reg) {
        blockIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":disposal_side");
        topIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":disposal_top");
        bottomIcon = reg.registerIcon(ReferenceSAAE.ASSETS + ":disposal_bottom");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        if (side == 1) {
            return topIcon;
        }
        if (side == 0) {
            return bottomIcon;
        }
        return blockIcon;
    }
}
