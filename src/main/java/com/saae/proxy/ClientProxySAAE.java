package com.saae.proxy;

import com.saae.gui.GuiEncoderSA;
import com.saae.gui.GuiPatternInterfaceSA;
import com.saae.init.ModSAAE;
import com.saae.tile.TileEncoderSA;
import com.saae.tile.TilePatternInterfaceSA;

import appeng.api.AEApi;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartItem;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;

public class ClientProxySAAE extends CommonProxySAAE {

    @Override
    public void preInit(FMLPreInitializationEvent e) {
        super.preInit(e);
        MinecraftForge.EVENT_BUS.register(new com.saae.part.PartFluidTerminalSA.TextureHooks());
        MinecraftForge.EVENT_BUS.register(new com.saae.part.PartPatternInterfaceSA.TextureHooks());
        MinecraftForge.EVENT_BUS.register(new com.saae.part.PartInterfaceTerminalSA.TextureHooks());
        MinecraftForge.EVENT_BUS.register(new com.saae.conduit.MeConduitImplSA.TextureHooks());
    }

    @Override
    public void init(FMLInitializationEvent e) {
        super.init(e);
        if (ModSAAE.fluidTerminal instanceof IPartItem) {
            AEApi.instance().partHelper().setItemBusRenderer((IPartItem) ModSAAE.fluidTerminal);
        }
        if (ModSAAE.patternInterfacePart instanceof IPartItem) {
            AEApi.instance().partHelper().setItemBusRenderer((IPartItem) ModSAAE.patternInterfacePart);
        }
        if (ModSAAE.interfaceTerminal instanceof IPartItem) {
            AEApi.instance().partHelper().setItemBusRenderer((IPartItem) ModSAAE.interfaceTerminal);
        }
        if (ModSAAE.meSmartCable != null) {
            net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(
                    ModSAAE.meSmartCable, new com.saae.conduit.RenderMeSmartCableItemSA());
        }
    }

    @Override
    public net.minecraft.util.IIcon chestTopIcon(int layer) {
        if (ModSAAE.disposalTank != null) {
            return ModSAAE.disposalTank.getIcon(1, 0);
        }
        return net.minecraft.init.Blocks.lapis_block.getIcon(0, 0);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer p, World w, int x, int y, int z) {
        TileEntity te = w.getTileEntity(x, y, z);
        if (id == ModSAAE.GUI_INTERFACE && te instanceof TilePatternInterfaceSA) {
            return new GuiPatternInterfaceSA(p.inventory, (TilePatternInterfaceSA) te);
        }
        if (id == ModSAAE.GUI_ENCODER && te instanceof TileEncoderSA) {
            return new GuiEncoderSA(p.inventory, (TileEncoderSA) te);
        }
        if (id == ModSAAE.GUI_MULTI && te instanceof com.saae.tile.TileMultiControllerSA) return new com.saae.gui.GuiMultiControllerSA((com.saae.tile.TileMultiControllerSA)te);
        if ((id == ModSAAE.GUI_GATEWAY || id == ModSAAE.GUI_GATEWAY_ORES) && te instanceof com.saae.tile.TileFactoryGatewaySA) {
            return new com.saae.gui.GuiFactoryGatewaySA(p.inventory, (com.saae.tile.TileFactoryGatewaySA) te,
                    id == ModSAAE.GUI_GATEWAY_ORES);
        }
        if (id == ModSAAE.GUI_GATEWAY_BRIDGE && te instanceof com.saae.tile.TileFactoryGatewaySA) {
            return new com.saae.gui.GuiBridgeGatewaySA((com.saae.tile.TileFactoryGatewaySA) te);
        }
        if (id >= ModSAAE.GUI_FLUID_TERMINAL && id < ModSAAE.GUI_FLUID_TERMINAL + 6 && te instanceof IPartHost) {
            IPart part = ((IPartHost) te).getPart(ForgeDirection.getOrientation(id - ModSAAE.GUI_FLUID_TERMINAL));
            if (part instanceof com.saae.part.PartFluidTerminalSA) {
                return new com.saae.gui.GuiFluidTerminalSA(p.inventory, (com.saae.part.PartFluidTerminalSA) part);
            }
        }
        if (id >= ModSAAE.GUI_INTERFACE_PART && id < ModSAAE.GUI_INTERFACE_PART + 6 && te instanceof IPartHost) {
            IPart part = ((IPartHost) te).getPart(ForgeDirection.getOrientation(id - ModSAAE.GUI_INTERFACE_PART));
            if (part instanceof com.saae.part.PartPatternInterfaceSA) {
                return new GuiPatternInterfaceSA(p.inventory, ((com.saae.part.PartPatternInterfaceSA) part).logic());
            }
        }
        if (id >= ModSAAE.GUI_IFACE_TERMINAL && id < ModSAAE.GUI_IFACE_TERMINAL + 6 && te instanceof IPartHost) {
            IPart part = ((IPartHost) te).getPart(ForgeDirection.getOrientation(id - ModSAAE.GUI_IFACE_TERMINAL));
            if (part instanceof com.saae.part.PartInterfaceTerminalSA) {
                return new com.saae.gui.GuiInterfaceTerminalSA(p.inventory, (com.saae.part.PartInterfaceTerminalSA) part);
            }
        }
        if (id == ModSAAE.GUI_MULTITOOL_AIR || id == ModSAAE.GUI_MULTITOOL_NET) {
            if (p.getCurrentEquippedItem() != null
                    && p.getCurrentEquippedItem().getItem() instanceof com.saae.item.ItemMeMultitoolSA) {
                return new com.saae.gui.GuiMeMultitoolSA(p.inventory, w, id == ModSAAE.GUI_MULTITOOL_NET, x, y, z);
            }
        }
        return null;
    }
}
