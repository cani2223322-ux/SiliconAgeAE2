package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.tile.TilePatternInterfaceSA;
import com.saae.util.LangSAAE;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.opengl.GL11;

/**
 * The Improved ME Pattern Interface's screen, AE2-style: 36 pattern slots (empty ones show a faint pattern), the
 * status on a dark screen sunk into the panel and a gauge of the fluid still to go out to the machine.
 */
public class GuiPatternInterfaceSA extends GuiContainer {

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
        GuiStyleSA.panel(x, y, xSize, ySize);
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            GuiStyleSA.slot(x + ContainerPatternInterfaceSA.PAT_X + (i % 9) * 18, y + ContainerPatternInterfaceSA.PAT_Y + (i / 9) * 18);
        }
        ghosts(x, y);
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                GuiStyleSA.slot(x + ContainerPatternInterfaceSA.INV_X + col * 18, y + ContainerPatternInterfaceSA.INV_Y + r * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiStyleSA.slot(x + ContainerPatternInterfaceSA.INV_X + col * 18, y + ContainerPatternInterfaceSA.HOTBAR_Y);
        }
        GuiStyleSA.field(x + ContainerPatternInterfaceSA.SCR_X, y + ContainerPatternInterfaceSA.SCR_Y,
                ContainerPatternInterfaceSA.SCR_W, ContainerPatternInterfaceSA.SCR_H);
        gauge(x + ContainerPatternInterfaceSA.BAR_X, y + ContainerPatternInterfaceSA.SCR_Y);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /** A faint Fluid Pattern in each empty pattern slot, like AE2's ghost icons. */
    private void ghosts(int x, int y) {
        IIcon icon = ModSAAE.fluidPattern.getIconFromDamage(0);
        if (icon == null) {
            return;
        }
        mc.getTextureManager().bindTexture(TextureMap.locationItemsTexture);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1F, 1F, 1F, 0.25F);
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            Slot s = (Slot) inventorySlots.inventorySlots.get(i);
            if (!s.getHasStack()) {
                drawTexturedModelRectFromIcon(x + s.xDisplayPosition, y + s.yDisplayPosition, icon, 16, 16);
            }
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /** The fluid gauge: what is left of the job's mB, in the fluid's own colour; "mB" under it. */
    private void gauge(int x, int y) {
        int h = ContainerPatternInterfaceSA.SCR_H - 10, w = 14;
        GuiStyleSA.inset(x - 1, y - 1, w + 2, h + 2, 0xFF1E2A34);
        if (c.jobMb > 0 && c.pendingMb > 0) {
            int fh = Math.max(1, h * Math.min(c.pendingMb, c.jobMb) / c.jobMb);
            Fluid f = c.fluidId >= 0 ? FluidRegistry.getFluid(c.fluidId) : null;
            if (f != null && f.getStillIcon() != null) {
                for (int yy = y + h - fh; yy < y + h; yy += 16) {
                    int hh = Math.min(16, y + h - yy);
                    GuiStyleSA.fluid(mc, f, x, yy, w, hh);
                }
            } else {
                Gui.drawRect(x, y + h - fh, x + w, y + h, 0xFF4C8CFF);
            }
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        GuiStyleSA.title(fontRendererObj, LangSAAE.tr("tile.siliconageae2.patternInterface.name"), 8, 6, xSize - 16 - BP_W - 2);
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"), ContainerPatternInterfaceSA.INV_X, ContainerPatternInterfaceSA.INV_Y - 10, GuiStyleSA.LABEL);
        GL11.glPushMatrix();
        GL11.glTranslatef(ContainerPatternInterfaceSA.BAR_X + 1, ContainerPatternInterfaceSA.SCR_Y + ContainerPatternInterfaceSA.SCR_H - 7, 0F);
        GL11.glScalef(0.75F, 0.75F, 1F);
        fontRendererObj.drawString("mB", 0, 0, GuiStyleSA.LABEL);
        GL11.glPopMatrix();
        int tx = ContainerPatternInterfaceSA.SCR_X + 4, ty = ContainerPatternInterfaceSA.SCR_Y + 4;
        int bottom = ContainerPatternInterfaceSA.SCR_Y + ContainerPatternInterfaceSA.SCR_H - 8;
        for (String line : statusLines()) {
            for (Object o : fontRendererObj.listFormattedStringToWidth(line, ContainerPatternInterfaceSA.SCR_W - 8)) {
                if (ty <= bottom) {
                    fontRendererObj.drawString((String) o, tx, ty, 0xE6F0FA);
                }
                ty += 9;
            }
        }
        int ax = mx - guiLeft, ay = my - guiTop;
        if (ax >= ContainerPatternInterfaceSA.BAR_X && ax < ContainerPatternInterfaceSA.BAR_X + 14
                && ay >= ContainerPatternInterfaceSA.SCR_Y && ay < ContainerPatternInterfaceSA.SCR_Y + ContainerPatternInterfaceSA.SCR_H) {
            List<String> tip = new ArrayList<String>();
            Fluid f = c.fluidId >= 0 ? FluidRegistry.getFluid(c.fluidId) : null;
            tip.add(f == null ? "§7" + LangSAAE.tr("saae.gui.gauge.empty")
                    : "§b" + f.getLocalizedName(new FluidStack(f, 1)) + ": " + c.pendingMb + " / " + c.jobMb + " mB");
            drawHoveringText(tip, ax, ay, fontRendererObj);
        }
        drawByproductsButton(ax, ay);                         // last: its tooltip over everything
    }

    /** «Забирать побочные продукты»: a small switch at the title's right. */
    static final int BP_W = 22, BP_H = 11, BP_Y = 4;

    private int bpX() {
        return xSize - 8 - BP_W;
    }

    private boolean overByproducts(int ax, int ay) {
        return ax >= bpX() && ax < bpX() + BP_W && ay >= BP_Y && ay < BP_Y + BP_H;
    }

    private void drawByproductsButton(int ax, int ay) {
        boolean on = c.byproducts == 1, over = overByproducts(ax, ay);
        GuiStyleSA.inset(bpX(), BP_Y, BP_W, BP_H, on ? 0xFF2E7D4A : over ? 0xFF7A7A7A : 0xFF8B8B8B);
        String s = LangSAAE.tr("saae.gui.byproducts.short");
        fontRendererObj.drawString(s, bpX() + (BP_W - fontRendererObj.getStringWidth(s)) / 2, BP_Y + 2, on ? 0xFFFFFF : 0x303030);
    }

    /** The switch's tooltip: in screen coordinates (drawScreen), wrapped so it never runs off the screen. */
    @Override
    public void drawScreen(int mx, int my, float pt) {
        super.drawScreen(mx, my, pt);
        if (overByproducts(mx - guiLeft, my - guiTop)) {
            List<String> tip = new ArrayList<String>();
            tip.add(LangSAAE.tr(c.byproducts == 1 ? "saae.gui.byproducts.on" : "saae.gui.byproducts.off"));
            int w = Math.max(120, Math.min(220, width - mx - 24));
            for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gui.byproducts.how"), w)) {
                tip.add("§7" + o);
            }
            drawHoveringText(tip, mx, my, fontRendererObj);
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int b) {
        if (b == 0 && overByproducts(mx - guiLeft, my - guiTop)) {
            mc.playerController.sendEnchantPacket(c.windowId, ContainerPatternInterfaceSA.BTN_BYPRODUCTS);
            mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(
                    new net.minecraft.util.ResourceLocation("gui.button.press"), 1.0F));
            return;
        }
        super.mouseClicked(mx, my, b);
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
        if (c.collected > 0 || c.collectedMb() > 0) {
            out.add("§7" + LangSAAE.tr("saae.gui.collected", c.collected, c.collectedMb()));
        }
        net.minecraft.item.Item tool = c.toolId < 0 ? null : net.minecraft.item.Item.getItemById(c.toolId);
        if (tool != null && c.toolState != TilePatternInterfaceSA.TOOL_OK) {
            String name = new net.minecraft.item.ItemStack(tool).getDisplayName();
            out.add((c.toolState == TilePatternInterfaceSA.TOOL_CRAFTING ? "§e" : "§c")
                    + LangSAAE.tr(c.toolState == TilePatternInterfaceSA.TOOL_CRAFTING ? "saae.gui.tool.crafting" : "saae.gui.tool.none", name));
        }
        return out;
    }
}
