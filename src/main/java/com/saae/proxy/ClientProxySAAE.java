package com.saae.proxy;

import com.saae.gui.GuiEncoderSA;
import com.saae.gui.GuiPatternInterfaceSA;
import com.saae.init.ModSAAE;
import com.saae.tile.TileEncoderSA;
import com.saae.tile.TilePatternInterfaceSA;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class ClientProxySAAE extends CommonProxySAAE {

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
        return null;
    }
}
