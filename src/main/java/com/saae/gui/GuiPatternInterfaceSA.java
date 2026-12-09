package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import com.saae.util.LangSAAE;
import com.sc.inventory.GuiBigSC;
import com.sc.inventory.GuiHoloSC;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.opengl.GL11;

import com.saae.tile.TilePatternInterfaceSA;

/** The Improved ME Pattern Interface's screen, drawn in the core's steel-and-holo style. */
public class GuiPatternInterfaceSA extends GuiContainer {

    static final int SCR_X = 74, SCR_Y = 22, SCR_W = 114, SCR_H = 62;
    private final ContainerPatternInterfaceSA c;

    public GuiPatternInterfaceSA(InventoryPlayer inv, TilePatternInterfaceSA tile) {
        super(new ContainerPatternInterfaceSA(inv, tile));
        c = (ContainerPatternInterfaceSA) inventorySlots;
        xSize = ContainerPatternInterfaceSA.W;
        ySize = ContainerPatternInterfaceSA.H;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int x = guiLeft, y = guiTop;
        GuiBigSC.frame(x, y, xSize, ySize);
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            GuiBigSC.pocket(x + ContainerPatternInterfaceSA.PAT_X + (i % 3) * 18, y + ContainerPatternInterfaceSA.PAT_Y + (i / 3) * 18);
        }
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                GuiBigSC.pocket(x + ContainerPatternInterfaceSA.INV_X + col * 18, y + ContainerPatternInterfaceSA.INV_Y + r * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiBigSC.pocket(x + ContainerPatternInterfaceSA.INV_X + col * 18, y + ContainerPatternInterfaceSA.HOTBAR_Y);
        }
        GuiHoloSC.screen(x + SCR_X, y + SCR_Y, SCR_W, SCR_H);
        GuiHoloSC.glint(x + SCR_X, y + SCR_Y, SCR_W, SCR_H);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRendererObj.drawString(LangSAAE.tr("tile.siliconageae2.patternInterface.name"), 8, 6, 0xE6F0FA);
        fontRendererObj.drawString(LangSAAE.tr("saae.gui.patterns"), ContainerPatternInterfaceSA.PAT_X, 84, 0x404040);
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"), ContainerPatternInterfaceSA.INV_X, ContainerPatternInterfaceSA.INV_Y - 10, 0x404040);
        int tx = SCR_X + 4, ty = SCR_Y + 4;
        for (String line : statusLines()) {
            for (Object o : fontRendererObj.listFormattedStringToWidth(line, SCR_W - 8)) {
                fontRendererObj.drawString((String) o, tx, ty, GuiHoloSC.VALUE);
                ty += 9;
            }
        }
    }

    List<String> statusLines() {
        List<String> out = new ArrayList<String>();
        out.add(c.online == 1 ? "§a" + LangSAAE.tr("saae.gui.online") : "§c" + LangSAAE.tr("saae.gui.offline"));
        if (c.pendingItems > 0 || c.pendingMb > 0) {
            out.add("§e" + LangSAAE.tr("saae.gui.sending", c.pendingItems, c.pendingMb));
        } else {
            out.add("§7" + LangSAAE.tr("saae.gui.idle"));
        }
        if (c.shortId >= 0) {
            Fluid f = FluidRegistry.getFluid(c.shortId);
            if (f != null) {
                out.add("§c" + LangSAAE.tr("saae.gui.short", f.getLocalizedName(new FluidStack(f, 1)), c.shortMb));
            }
        }
        if (c.noMachine == 1) {
            out.add("§c" + LangSAAE.tr("saae.gui.nomachine"));
        }
        if (c.repeatWait == 1) {
            out.add("§c" + LangSAAE.tr("saae.gui.repeatwait"));
        } else if (c.repeats > 0) {
            out.add("§6" + LangSAAE.tr("saae.gui.repeats", c.repeats));
        }
        return out;
    }
}
