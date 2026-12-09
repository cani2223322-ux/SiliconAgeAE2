package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.tile.TileEncoderSA;
import com.saae.util.LangSAAE;
import com.sc.inventory.GuiBigSC;
import com.sc.inventory.GuiHoloSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** The Fluid Pattern Encoder's screen (see ContainerEncoderSA). */
public class GuiEncoderSA extends GuiContainer {

    private final ContainerEncoderSA c;

    public GuiEncoderSA(InventoryPlayer inv, TileEncoderSA tile) {
        super(new ContainerEncoderSA(inv, tile));
        c = (ContainerEncoderSA) inventorySlots;
        xSize = ContainerEncoderSA.W;
        ySize = ContainerEncoderSA.H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        int x = guiLeft, y = guiTop;
        int lx = x + ContainerEncoderSA.LIST_X, ly = y + ContainerEncoderSA.LIST_Y;
        int right = lx + ContainerEncoderSA.LIST_W;
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_PREV, lx, y + 20, 14, 14, "<"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_NEXT, right - 14, y + 20, 14, 14, ">"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_UP, right + 4, ly, 14, 14, "▲"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_DOWN, right + 4, ly + ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H - 14, 14, 14, "▼"));
        int by = ly + ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H + 6;
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_LESS, lx, by, 14, 14, "-"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_MORE, lx + 50, by, 14, 14, "+"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_ENCODE, right - 70, by - 1, 70, 16, LangSAAE.tr("saae.gui.encode")));
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        mc.playerController.sendEnchantPacket(c.windowId, b.id);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        super.mouseClicked(mx, my, button);
        int row = rowAt(mx, my);
        if (row >= 0 && button == 0) {
            mc.playerController.sendEnchantPacket(c.windowId, ContainerEncoderSA.BTN_ROW + row);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int w = Mouse.getEventDWheel();
        if (w != 0) {
            mc.playerController.sendEnchantPacket(c.windowId, w > 0 ? ContainerEncoderSA.BTN_UP : ContainerEncoderSA.BTN_DOWN);
        }
    }

    /** The visible row under the mouse, or -1. */
    private int rowAt(int mx, int my) {
        int lx = guiLeft + ContainerEncoderSA.LIST_X, ly = guiTop + ContainerEncoderSA.LIST_Y;
        if (mx < lx || mx >= lx + ContainerEncoderSA.LIST_W || my < ly || my >= ly + ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H) {
            return -1;
        }
        int row = (my - ly) / ContainerEncoderSA.ROW_H;
        return c.scroll + row < c.recipes().size() ? row : -1;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int x = guiLeft, y = guiTop;
        GuiBigSC.frame(x, y, xSize, ySize);
        GuiBigSC.pocket(x + ContainerEncoderSA.BLANK_X, y + ContainerEncoderSA.BLANK_Y);
        GuiBigSC.pocket(x + ContainerEncoderSA.OUT_X, y + ContainerEncoderSA.OUT_Y);
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                GuiBigSC.pocket(x + ContainerEncoderSA.INV_X + col * 18, y + ContainerEncoderSA.INV_Y + r * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiBigSC.pocket(x + ContainerEncoderSA.INV_X + col * 18, y + ContainerEncoderSA.HOTBAR_Y);
        }
        int lx = x + ContainerEncoderSA.LIST_X, ly = y + ContainerEncoderSA.LIST_Y;
        int lh = ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H;
        GuiHoloSC.screen(lx - 2, ly - 2, ContainerEncoderSA.LIST_W + 4, lh + 4);
        for (int i = 0; i < ContainerEncoderSA.ROWS; i++) {
            if (c.scroll + i == c.selected) {
                Gui.drawRect(lx, ly + i * ContainerEncoderSA.ROW_H, lx + ContainerEncoderSA.LIST_W, ly + (i + 1) * ContainerEncoderSA.ROW_H, 0x5546C8F0);
            }
        }
        // the arrow from the blank to the written pattern
        Gui.drawRect(x + ContainerEncoderSA.BLANK_X + 7, y + ContainerEncoderSA.BLANK_Y + 20, x + ContainerEncoderSA.BLANK_X + 9, y + ContainerEncoderSA.OUT_Y - 8, 0xFF4A5260);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRendererObj.drawString(LangSAAE.tr("tile.siliconageae2.encoder.name"), 8, 6, 0xE6F0FA);
        MachineType t = c.type();
        String name = t == null ? "-" : t.localizedName();
        int cx = ContainerEncoderSA.LIST_X + ContainerEncoderSA.LIST_W / 2;
        fontRendererObj.drawString(name, cx - fontRendererObj.getStringWidth(name) / 2, 23, 0x202830);
        List<MachineRecipe> rs = c.recipes();
        int lx = ContainerEncoderSA.LIST_X, ly = ContainerEncoderSA.LIST_Y;
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        for (int i = 0; i < ContainerEncoderSA.ROWS && c.scroll + i < rs.size(); i++) {
            FluidPatternData d = CoreRecipesSA.pattern(rs.get(c.scroll + i), 1);
            ItemStack icon = d.outputs.get(0);
            int ry = ly + i * ContainerEncoderSA.ROW_H + 1;
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, lx + 1, ry);
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), icon, lx + 1, ry);
            GL11.glDisable(GL11.GL_LIGHTING);
            String line = fontRendererObj.trimStringToWidth(icon.getDisplayName() + fluidNote(d), ContainerEncoderSA.LIST_W - 22);
            fontRendererObj.drawString(line, lx + 20, ry + 4, GuiHoloSC.VALUE);
            GL11.glEnable(GL11.GL_LIGHTING);
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        int by = ly + ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H + 6;
        String m = "x" + c.mult;
        fontRendererObj.drawString(m, lx + 32 - fontRendererObj.getStringWidth(m) / 2, by + 3, 0x202830);
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"), ContainerEncoderSA.INV_X, ContainerEncoderSA.INV_Y - 10, 0x404040);
        int row = rowAt(mx, my);
        if (row >= 0) {
            drawHoveringText(details(rs.get(c.scroll + row)), mx - guiLeft, my - guiTop, fontRendererObj);
        }
    }

    private static String fluidNote(FluidPatternData d) {
        return d.fluids.isEmpty() ? "" : " §b+" + d.fluids.size() + "§r";
    }

    /** The recipe's pattern at the chosen multiplier, line by line, and the tools to put in the machine. */
    List<String> details(MachineRecipe r) {
        FluidPatternData d = CoreRecipesSA.pattern(r, c.mult);
        List<String> out = new ArrayList<String>();
        out.add(LangSAAE.tr("saae.pattern.tip.in"));
        for (ItemStack s : d.inputs) {
            out.add("  §7" + s.stackSize + " x " + s.getDisplayName());
        }
        for (FluidStack f : d.fluids) {
            out.add("  §b" + f.amount + " mB " + f.getLocalizedName());
        }
        out.add(LangSAAE.tr("saae.pattern.tip.out"));
        for (ItemStack s : d.outputs) {
            out.add("  §a" + s.stackSize + " x " + s.getDisplayName());
        }
        List<ItemStack> tools = CoreRecipesSA.tools(r);
        if (!tools.isEmpty()) {
            out.add(LangSAAE.tr("saae.gui.tools"));
            for (ItemStack s : tools) {
                out.add("  §6" + s.getDisplayName());
            }
        }
        if (r.defectChance > 0F) {
            out.add(LangSAAE.tr("saae.gui.defect", Math.round(r.defectChance * 1000F) / 10F));
        }
        return out;
    }
}
