package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import com.saae.tile.TileFactoryGatewaySA;
import com.saae.util.LangSAAE;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** The ME Factory Gateway's screen (ContainerFactoryGatewaySA): the status, two switches, the lines' list with the stock to keep. */
public class GuiFactoryGatewaySA extends GuiContainer {

    static final int ST_X = 8, ST_Y = 18, ST_W = 324, ST_H = 24;
    static final int BTN_Y = 46;
    static final int HEAD_Y = 72, LIST_X = 8, LIST_Y = 82, LIST_W = 316, ROW_H = 18, ROWS = 8;
    /** The columns, from the list's left. */
    static final int C_NAME = 22, C_PLANT = 132, C_ORDER = 180, C_ME = 222, C_MINUS = 266, C_KEEP = 278, C_PLUS = 302, BTN_W = 10;

    private final ContainerFactoryGatewaySA c;
    private int first;

    public GuiFactoryGatewaySA(InventoryPlayer inv, TileFactoryGatewaySA tile, boolean oreMode) {
        super(new ContainerFactoryGatewaySA(inv, tile, oreMode));
        c = (ContainerFactoryGatewaySA) inventorySlots;
        xSize = ContainerFactoryGatewaySA.W;
        ySize = ContainerFactoryGatewaySA.H;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        buttonList.clear();
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_MODE, guiLeft + 8, guiTop + BTN_Y, 136, 20, ""));
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_FEED, guiLeft + 148, guiTop + BTN_Y, 90, 20, ""));
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_BYPRODUCTS, guiLeft + 242, guiTop + BTN_Y, 90, 20, ""));
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ((GuiButton) buttonList.get(0)).displayString = LangSAAE.tr(c.mode() == TileFactoryGatewaySA.MODE_ME_ONLY
                ? "saae.gw.mode.me" : "saae.gw.mode.normal");
        ((GuiButton) buttonList.get(0)).visible = !c.oreMode();
        GuiButton feed = (GuiButton) buttonList.get(1);
        feed.displayString = LangSAAE.tr(!c.feed() ? "saae.gw.feed.off" : c.oreMode() || c.itemLines() ? "saae.gw.feed.materials"
                : c.feedMode() == 2 ? "saae.gw.feed.ore" : "saae.gw.feed.on");
        GuiButton byproducts = (GuiButton) buttonList.get(2);
        byproducts.visible = !c.oreMode();
        byproducts.displayString = LangSAAE.tr(c.byproducts() ? "saae.gw.byp.on" : "saae.gw.byp.off");
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        mc.playerController.sendEnchantPacket(c.windowId, b.id);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GuiStyleSA.panel(guiLeft, guiTop, xSize, ySize);
        GuiStyleSA.field(guiLeft + ST_X, guiTop + ST_Y, ST_W, ST_H);
        if (c.oreMode()) {
            slotGrid(ContainerFactoryGatewaySA.ORE_X, ContainerFactoryGatewaySA.SLOT_Y, ContainerFactoryGatewaySA.ORE_ROWS);
            slotGrid(ContainerFactoryGatewaySA.INV_X, ContainerFactoryGatewaySA.SLOT_Y, 3);
            slotGrid(ContainerFactoryGatewaySA.INV_X, ContainerFactoryGatewaySA.HOTBAR_Y, 1);
            return;
        }
        GuiStyleSA.field(guiLeft + LIST_X, guiTop + LIST_Y, LIST_W, ROWS * ROW_H);
        GuiStyleSA.scrollbar(guiLeft + LIST_X + LIST_W + 2, guiTop + LIST_Y, ROWS * ROW_H, ROWS, c.lines(), first);
        clampFirst();
        for (int r = 0; r < ROWS && first + r < c.lines(); r++) {
            int l = first + r, x = guiLeft + LIST_X, y = guiTop + LIST_Y + r * ROW_H;
            if (mx >= x && mx < x + LIST_W && my >= y && my < y + ROW_H) {
                Gui.drawRect(x, y, x + LIST_W, y + ROW_H, GuiStyleSA.HOVER);
            }
            ItemStack item = lineItem(l);
            if (item == null) {
                GuiStyleSA.fluid(mc, fluid(l), x + 2, y + 1, 16, 16);
            } else {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), item, x + 2, y + 1);
                RenderHelper.disableStandardItemLighting();
            }
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void slotGrid(int x, int y, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < ContainerFactoryGatewaySA.SLOT_COLUMNS; col++) {
                GuiStyleSA.field(guiLeft + x + col * 18 - 1, guiTop + y + row * 18 - 1, 18, 18);
            }
        }
    }

    private ItemStack lineItem(int line) {
        int id = c.line(line, ContainerFactoryGatewaySA.L_ITEM);
        Item item = id == 0 ? null : Item.getItemById(id);
        return item == null ? null : new ItemStack(item, 1, c.line(line, ContainerFactoryGatewaySA.L_META));
    }

    private String amount(int value) {
        return c.itemLines() ? String.valueOf(value) : buckets(value);
    }

    private Fluid fluid(int l) {
        int id = c.line(l, ContainerFactoryGatewaySA.L_FLUID);
        return id < 0 ? null : FluidRegistry.getFluid(id);
    }

    private void clampFirst() {
        first = Math.max(0, Math.min(first, c.lines() - ROWS));
    }

    /** Buckets with a tenth: 12500 -> "12.5". */
    static String buckets(int mb) {
        return mb % 1000 == 0 ? String.valueOf(mb / 1000) : mb / 1000 + "." + mb % 1000 / 100;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        GuiStyleSA.title(fontRendererObj, LangSAAE.tr("tile.siliconageae2.gateway.name"), 8, 6, xSize - 16);
        String plant = c.plantName();
        fontRendererObj.drawString(c.online() ? "§a" + LangSAAE.tr("saae.gui.online") : "§c" + LangSAAE.tr("saae.gui.offline"), ST_X + 4, ST_Y + 3,
                0xFFFFFF);
        fontRendererObj.drawString(plant == null ? "§c" + LangSAAE.tr("saae.gw.noplant") : "§b" + LangSAAE.tr("saae.gw.plant", plant), ST_X + 4,
                ST_Y + 13, 0xFFFFFF);
        if (c.oreMode()) {
            int slotY = ContainerFactoryGatewaySA.SLOT_Y;
            fontRendererObj.drawString(LangSAAE.tr("saae.gw.ore.title"), ContainerFactoryGatewaySA.ORE_X, slotY - 12, GuiStyleSA.LABEL);
            fontRendererObj.drawString(LangSAAE.tr("container.inventory"), ContainerFactoryGatewaySA.INV_X, slotY - 12, GuiStyleSA.LABEL);
            fontRendererObj.drawSplitString(LangSAAE.tr("saae.gw.ore.help"), ContainerFactoryGatewaySA.ORE_X,
                    slotY + ContainerFactoryGatewaySA.ORE_ROWS * 18 + 7, ContainerFactoryGatewaySA.SLOT_COLUMNS * 18 - 4, GuiStyleSA.LABEL);
            return;
        }
        int hx = LIST_X;
        fontRendererObj.drawString(LangSAAE.tr(c.itemLines() ? "saae.gw.col.item" : "saae.gw.col.name"), hx + C_NAME, HEAD_Y, GuiStyleSA.LABEL);
        fontRendererObj.drawString(LangSAAE.tr("saae.gw.col.plant"), hx + C_PLANT, HEAD_Y, GuiStyleSA.LABEL);
        fontRendererObj.drawString(LangSAAE.tr("saae.gw.col.order"), hx + C_ORDER, HEAD_Y, GuiStyleSA.LABEL);
        fontRendererObj.drawString(LangSAAE.tr("saae.gw.col.me"), hx + C_ME, HEAD_Y, GuiStyleSA.LABEL);
        fontRendererObj.drawString(LangSAAE.tr("saae.gw.col.keep"), hx + C_MINUS, HEAD_Y, GuiStyleSA.LABEL);
        String hover = null;
        List<String> tip = null;
        for (int r = 0; r < ROWS && first + r < c.lines(); r++) {
            int l = first + r, y = LIST_Y + r * ROW_H + 5;
            Fluid f = fluid(l);
            ItemStack item = lineItem(l);
            String name = item != null ? item.getDisplayName() : f == null ? "?" : f.getLocalizedName(new FluidStack(f, 1));
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(name, C_PLANT - C_NAME - 4), hx + C_NAME, y, 0xE0E0E0);
            int plantMb = c.line(l, ContainerFactoryGatewaySA.L_PLANT), order = c.line(l, ContainerFactoryGatewaySA.L_ORDER),
                    me = c.line(l, ContainerFactoryGatewaySA.L_ME), keep = c.line(l, ContainerFactoryGatewaySA.L_KEEP);
            fontRendererObj.drawString(amount(plantMb), hx + C_PLANT, y, 0xB0E8FF);
            fontRendererObj.drawString(order > 0 ? amount(order) : "-", hx + C_ORDER, y, order > 0 ? 0xFFD060 : 0x707070);
            fontRendererObj.drawString(amount(me), hx + C_ME, y, keep > 0 && me < keep * (c.itemLines() ? 1 : TileFactoryGatewaySA.BUCKET) ? 0xFF8080 : 0xB0FFB0);
            button(hx + C_MINUS, y - 2, "-", mx, my);
            String k = keep == 0 ? LangSAAE.tr("saae.gw.keep.off") : String.valueOf(keep);
            fontRendererObj.drawString(k, hx + C_KEEP + (C_PLUS - C_KEEP - fontRendererObj.getStringWidth(k)) / 2, y, keep > 0 ? 0xFFFFFF : 0x707070);
            button(hx + C_PLUS, y - 2, "+", mx, my);
            int ax = mx - guiLeft, ay = my - guiTop;
            if (ax >= LIST_X && ax < LIST_X + LIST_W && ay >= LIST_Y + r * ROW_H && ay < LIST_Y + (r + 1) * ROW_H) {
                tip = new ArrayList<String>();
                tip.add("§b" + name);
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.plant" : "saae.gw.tip.plant", plantMb));
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.order" : "saae.gw.tip.order", order));
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.me" : "saae.gw.tip.me", me));
                tip.add(keep > 0 ? LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.keep" : "saae.gw.tip.keep", keep) : LangSAAE.tr("saae.gw.tip.nokeep"));
                tip.add("§8" + LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.how" : "saae.gw.tip.how"));
            }
        }
        if (c.lines() == 0) {
            fontRendererObj.drawSplitString(LangSAAE.tr("saae.gw.empty"), LIST_X + 6, LIST_Y + 6, LIST_W - 12, 0x909090);
        }
        String[] tips = {"saae.gw.mode.tip", c.itemLines() ? "saae.gw.feed.materials.tip" : "saae.gw.feed.tip",
                c.itemLines() ? "saae.gw.byp.items.tip" : "saae.gw.byp.tip"};
        for (int i = 0; i < 3 && tip == null; i++) {
            GuiButton b = (GuiButton) buttonList.get(i);
            if (mx >= b.xPosition && mx < b.xPosition + b.width && my >= b.yPosition && my < b.yPosition + b.height) {
                tip = new ArrayList<String>();
                for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr(tips[i]), 180)) {
                    tip.add("§7" + o);
                }
            }
        }
        pendingTip = tip;                                     // drawn in drawScreen, in screen coordinates: never off the screen
    }

    private List<String> pendingTip;

    @Override
    public void drawScreen(int mx, int my, float pt) {
        pendingTip = null;
        super.drawScreen(mx, my, pt);
        if (pendingTip != null) {
            drawHoveringText(pendingTip, mx, my, fontRendererObj);
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }

    /** A small «−» / «+» key in the list (relative to the window). */
    private void button(int x, int y, String s, int mx, int my) {
        boolean over = mx - guiLeft >= x && mx - guiLeft < x + BTN_W && my - guiTop >= y && my - guiTop < y + 11;
        Gui.drawRect(x, y, x + BTN_W, y + 11, over ? 0xFF4A6A80 : 0xFF2A3A48);
        fontRendererObj.drawString(s, x + (BTN_W - fontRendererObj.getStringWidth(s)) / 2 + 1, y + 2, 0xFFFFFF);
    }

    @Override
    protected void mouseClicked(int mx, int my, int b) {
        super.mouseClicked(mx, my, b);
        if (c.oreMode()) {
            return;
        }
        int ax = mx - guiLeft, ay = my - guiTop;
        for (int r = 0; r < ROWS && first + r < c.lines() && b == 0; r++) {
            int l = first + r, y = LIST_Y + r * ROW_H + 3;
            boolean big = isShiftKeyDown();
            if (ay >= y && ay < y + 11) {
                int base = big ? ContainerFactoryGatewaySA.BTN_LINE10 : ContainerFactoryGatewaySA.BTN_LINE;
                if (ax >= LIST_X + C_MINUS && ax < LIST_X + C_MINUS + BTN_W) {
                    mc.playerController.sendEnchantPacket(c.windowId, base + l * 2);
                } else if (ax >= LIST_X + C_PLUS && ax < LIST_X + C_PLUS + BTN_W) {
                    mc.playerController.sendEnchantPacket(c.windowId, base + l * 2 + 1);
                }
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int w = Mouse.getEventDWheel();
        if (w != 0) {
            first += w > 0 ? -1 : 1;
            clampFirst();
        }
    }
}
