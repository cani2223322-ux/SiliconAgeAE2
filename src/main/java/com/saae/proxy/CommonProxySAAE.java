package com.saae.proxy;

import com.saae.SAAEMod;
import com.saae.gui.ContainerEncoderSA;
import com.saae.gui.ContainerPatternInterfaceSA;
import com.saae.init.ModSAAE;
import com.saae.tile.TileEncoderSA;
import com.saae.tile.TilePatternInterfaceSA;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class CommonProxySAAE implements IGuiHandler {

    public void preInit(FMLPreInitializationEvent e) {
        ModSAAE.register();
    }

    public void init(FMLInitializationEvent e) {
        com.saae.gui.RenameFactorySA.register();
        com.saae.gui.DisposalActionSA.register();
        com.saae.gui.BridgeActionSA.register();
        com.saae.gui.FluidTerminalNetSA.register();
        com.saae.gui.InterfaceTerminalNetSA.register();
        com.saae.gui.EncoderNetSA.register();
        com.saae.gui.MultitoolNetSA.register();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.saae.item.ItemMeMultitoolSA.StorageFaceClickHandler());
        NetworkRegistry.INSTANCE.registerGuiHandler(SAAEMod.instance, this);
        appeng.api.AEApi.instance().registries().cell().addCellHandler(new com.saae.cell.FluidCellHandlerSA());
        ModSAAE.recipes();
    }

    public net.minecraft.util.IIcon chestTopIcon(int layer) {
        return null;
    }

    public void postInit(FMLPostInitializationEvent e) {
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (id == ModSAAE.GUI_INTERFACE && te instanceof TilePatternInterfaceSA) {
            return new ContainerPatternInterfaceSA(p.inventory, (TilePatternInterfaceSA) te);
        }
        if (id == ModSAAE.GUI_ENCODER && te instanceof TileEncoderSA) {
            return new ContainerEncoderSA(p.inventory, (TileEncoderSA) te);
        }
        if (id == ModSAAE.GUI_MULTI && te instanceof com.saae.tile.TileMultiControllerSA) return new com.saae.gui.ContainerMultiControllerSA((com.saae.tile.TileMultiControllerSA)te);
        if ((id == ModSAAE.GUI_GATEWAY || id == ModSAAE.GUI_GATEWAY_ORES) && te instanceof com.saae.tile.TileFactoryGatewaySA) {
            return new com.saae.gui.ContainerFactoryGatewaySA(p.inventory, (com.saae.tile.TileFactoryGatewaySA) te,
                    id == ModSAAE.GUI_GATEWAY_ORES);
        }
        if (id == ModSAAE.GUI_GATEWAY_BRIDGE && te instanceof com.saae.tile.TileFactoryGatewaySA) {
            return new com.saae.gui.ContainerBridgeGatewaySA((com.saae.tile.TileFactoryGatewaySA) te);
        }
        if (id >= ModSAAE.GUI_FLUID_TERMINAL && id < ModSAAE.GUI_FLUID_TERMINAL + 6
                && te instanceof appeng.api.parts.IPartHost) {
            appeng.api.parts.IPart part = ((appeng.api.parts.IPartHost) te).getPart(
                    net.minecraftforge.common.util.ForgeDirection.getOrientation(id - ModSAAE.GUI_FLUID_TERMINAL));
            if (part instanceof com.saae.part.PartFluidTerminalSA) {
                return new com.saae.gui.ContainerFluidTerminalSA(p.inventory, (com.saae.part.PartFluidTerminalSA) part);
            }
        }
        if (id >= ModSAAE.GUI_INTERFACE_PART && id < ModSAAE.GUI_INTERFACE_PART + 6
                && te instanceof appeng.api.parts.IPartHost) {
            appeng.api.parts.IPart part = ((appeng.api.parts.IPartHost) te).getPart(
                    net.minecraftforge.common.util.ForgeDirection.getOrientation(id - ModSAAE.GUI_INTERFACE_PART));
            if (part instanceof com.saae.part.PartPatternInterfaceSA) {
                return new ContainerPatternInterfaceSA(p.inventory, ((com.saae.part.PartPatternInterfaceSA) part).logic());
            }
        }
        if (id >= ModSAAE.GUI_IFACE_TERMINAL && id < ModSAAE.GUI_IFACE_TERMINAL + 6
                && te instanceof appeng.api.parts.IPartHost) {
            appeng.api.parts.IPart part = ((appeng.api.parts.IPartHost) te).getPart(
                    net.minecraftforge.common.util.ForgeDirection.getOrientation(id - ModSAAE.GUI_IFACE_TERMINAL));
            if (part instanceof com.saae.part.PartInterfaceTerminalSA) {
                return new com.saae.gui.ContainerInterfaceTerminalSA(p.inventory, (com.saae.part.PartInterfaceTerminalSA) part);
            }
        }
        if (id == ModSAAE.GUI_MULTITOOL_AIR || id == ModSAAE.GUI_MULTITOOL_NET) {
            if (p.getCurrentEquippedItem() != null
                    && p.getCurrentEquippedItem().getItem() instanceof com.saae.item.ItemMeMultitoolSA) {
                return new com.saae.gui.ContainerMeMultitoolSA(p.inventory, w, id == ModSAAE.GUI_MULTITOOL_NET, x, y, z);
            }
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        return null;
    }
}
