package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.saae.gui.MultitoolNetSA.DeviceEntry;
import com.saae.gui.MultitoolNetSA.MsgAction;
import com.saae.gui.MultitoolNetSA.MsgSync;
import com.saae.item.ItemMeMultitoolSA;
import com.saae.util.LangSAAE;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Dark titanium + cyan/purple AE2 + SiliconAge hybrid screen for the ME Quantum Multitool.
 * Matches the approved layout: header (title, EU charge bar, Facades toggle), 4 mode tabs,
 * left ME Network Status panel with scrollable device list, right 3x3 AE2 upgrade card pocket
 * and Copy buffer box, plus centered player inventory below.
 */
@SideOnly(Side.CLIENT)
public class GuiMeMultitoolSA extends GuiContainer {

    private static final int W = 316, H = 240;

    // Header & controls
    private static final int FAC_X = 10, FAC_Y = 18, FAC_W = 112, FAC_H = 13;
    private static final int EU_X = 174, EU_Y = 7, EU_W = 132, EU_H = 10;

    // 4 mode tabs
    private static final int TAB_Y = 36, TAB_H = 16, TAB_W = 74, TAB_GAP = 2, TAB_X0 = 8;

    // Main body
    private static final int BODY_X = 6, BODY_Y = 51, BODY_W = 304, BODY_H = 98;
    private static final int LIST_X = 12, LIST_Y = 76, LIST_W = 182, LIST_H = 68;
    private static final int ROW_H = 17, VISIBLE_ROWS = 4;

    // Right column (cards + copy buffer)
    private static final int COPY_X = 200, COPY_Y = 124, COPY_W = 104, COPY_H = 21;
    private static final int CLR_X = 262, CLR_Y = 133, CLR_W = 40, CLR_H = 10;

    // Inventory panel
    private static final int INVP_X = 68, INVP_Y = 148, INVP_W = 180, INVP_H = 90;

    // Colors
    private static final int C_BG = 0xFF141C24;
    private static final int C_PANEL = 0xFF1A242E;
    private static final int C_FIELD = 0xFF0E151C;
    private static final int C_EDGE = 0xFF070B0F;
    private static final int C_CYAN = 0xFF3FD6F0;
    private static final int C_PURPLE = 0xFFB866FF;
    private static final int C_ORANGE = 0xFFFF9A2E;
    private static final int C_GREEN = 0xFF4BE876;
    private static final int C_TEXT = 0xFFEAF6FF;
    private static final int C_MUTED = 0xFF8EA4B8;

    private static final int[] MODE_COLORS = { C_CYAN, C_ORANGE, C_GREEN, C_PURPLE };

    private final ContainerMeMultitoolSA cont;

    int mode;
    boolean hideFacades;
    int charge;
    int maxCharge = ItemMeMultitoolSA.MAX_CHARGE;
    String copyKind = "";
    String copyDetail = "";

    boolean hasGrid;
    boolean gridPowered;
    long avgUsage;
    long avgInject;
    long storedPower;
    long maxPower;
    int usedChannels;
    int maxChannels;
    int totalNodes;
    List<DeviceEntry> devices = new ArrayList<DeviceEntry>();

    private int scroll;

    public GuiMeMultitoolSA(InventoryPlayer inv, World world, boolean hasTarget, int tx, int ty, int tz) {
        super(new ContainerMeMultitoolSA(inv, world, hasTarget, tx, ty, tz));
        this.cont = (ContainerMeMultitoolSA) this.inventorySlots;
        this.xSize = W;
        this.ySize = H;
        ItemStack held = cont.heldStack();
        if (held != null) {
            this.mode = ItemMeMultitoolSA.modeOf(held);
            this.hideFacades = ItemMeMultitoolSA.isHideFacades(held);
            this.charge = ItemMeMultitoolSA.chargeOf(held);
            this.copyKind = ItemMeMultitoolSA.copyKindOf(held);
            this.copyDetail = ItemMeMultitoolSA.copyDetailOf(held);
        }
    }

    public void applySync(MsgSync m) {
        this.mode = m.mode;
        this.hideFacades = m.hideFacades;
        this.charge = m.charge;
        this.maxCharge = Math.max(1, m.maxCharge);
        this.copyKind = m.copyKind == null ? "" : m.copyKind;
        this.copyDetail = m.copyDetail == null ? "" : m.copyDetail;
        this.hasGrid = m.hasGrid;
        this.gridPowered = m.gridPowered;
        this.avgUsage = m.avgUsage;
        this.avgInject = m.avgInject;
        this.storedPower = m.storedPower;
        this.maxPower = m.maxPower;
        this.usedChannels = m.usedChannels;
        this.maxChannels = m.maxChannels;
        this.totalNodes = m.totalNodes;
        this.devices = m.devices != null ? m.devices : new ArrayList<DeviceEntry>();
        int maxScroll = Math.max(0, devices.size() - VISIBLE_ROWS);
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && hasGrid && devices.size() > VISIBLE_ROWS) {
            int maxScroll = Math.max(0, devices.size() - VISIBLE_ROWS);
            scroll += wheel > 0 ? -1 : 1;
            if (scroll < 0) scroll = 0;
            if (scroll > maxScroll) scroll = maxScroll;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            int rx = mouseX - guiLeft;
            int ry = mouseY - guiTop;

            // Facade toggle
            if (inBox(rx, ry, FAC_X, FAC_Y, FAC_W, FAC_H)) {
                MultitoolNetSA.sendToServer(new MsgAction(cont.windowId, MultitoolNetSA.ACT_TOGGLE_FACADES, 0));
                return;
            }
            // 4 mode tabs
            for (int i = 0; i < ItemMeMultitoolSA.MODE_COUNT; i++) {
                int tx = TAB_X0 + i * (TAB_W + TAB_GAP);
                if (inBox(rx, ry, tx, TAB_Y, TAB_W, TAB_H)) {
                    if (mode != i) {
                        mode = i;
                        MultitoolNetSA.sendToServer(new MsgAction(cont.windowId, MultitoolNetSA.ACT_SET_MODE, i));
                    }
                    return;
                }
            }
            // Clear copy buffer button
            if (!copyKind.isEmpty() && inBox(rx, ry, CLR_X, CLR_Y, CLR_W, CLR_H)) {
                MultitoolNetSA.sendToServer(new MsgAction(cont.windowId, MultitoolNetSA.ACT_CLEAR_COPY, 0));
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        int gx = guiLeft;
        int gy = guiTop;
        int rx = mouseX - gx;
        int ry = mouseY - gy;

        // 1. Top header box
        drawBorderedBox(gx + 6, gy + 3, 304, 32, C_PANEL, 0xFF334759);

        // Title
        fontRendererObj.drawString(LangSAAE.tr("saae.mtool.gui.title"), gx + 12, gy + 7, C_TEXT);

        // Facades button
        boolean facHov = inBox(rx, ry, FAC_X, FAC_Y, FAC_W, FAC_H);
        int facBg = hideFacades ? (facHov ? 0xFF1F4C5D : 0xFF173B49) : (facHov ? 0xFF283440 : 0xFF1E2934);
        int facBorder = hideFacades ? C_CYAN : 0xFF4A6073;
        drawBorderedBox(gx + FAC_X, gy + FAC_Y, FAC_W, FAC_H, facBg, facBorder);
        String facTxt = LangSAAE.tr(hideFacades ? "saae.mtool.gui.facades.hidden" : "saae.mtool.gui.facades.shown");
        drawScaledCentered(facTxt, gx + FAC_X + FAC_W / 2, gy + FAC_Y + 3, 0.85F, hideFacades ? 0xFFA4F7FF : C_MUTED);

        // EU Charge bar
        drawBorderedBox(gx + EU_X, gy + EU_Y, EU_W, EU_H, C_FIELD, 0xFF2E4757);
        int fillW = (int) ((long) (EU_W - 2) * charge / Math.max(1, maxCharge));
        if (fillW > 0) {
            drawGradientRect(gx + EU_X + 1, gy + EU_Y + 1, gx + EU_X + 1 + fillW, gy + EU_Y + EU_H - 1, 0xFF2AE898, 0xFF14A8B8);
        }
        drawScaled("EU", gx + EU_X + 4, gy + EU_Y + 2, 0.78F, 0xFFE8FFF4);
        String euTxt = formatInt(charge) + " / " + formatInt(maxCharge) + " EU (HV)";
        drawScaledRight(euTxt, gx + EU_X + EU_W, gy + 21, 0.80F, 0xFF5AF2A8);

        // 2. Main body box (split border: cyan left, purple right like mockup)
        drawRect(gx + BODY_X, gy + BODY_Y, gx + BODY_X + BODY_W, gy + BODY_Y + BODY_H, C_BG);
        int mid = gx + BODY_X + BODY_W / 2;
        // outer edge
        drawRect(gx + BODY_X - 1, gy + BODY_Y - 1, gx + BODY_X + BODY_W + 1, gy + BODY_Y + BODY_H + 1, C_EDGE);
        drawRect(gx + BODY_X, gy + BODY_Y, gx + BODY_X + BODY_W, gy + BODY_Y + BODY_H, C_BG);
        // top/bottom/side accent lines
        drawRect(gx + BODY_X, gy + BODY_Y, mid, gy + BODY_Y + 1, C_CYAN);
        drawRect(mid, gy + BODY_Y, gx + BODY_X + BODY_W, gy + BODY_Y + 1, C_PURPLE);
        drawRect(gx + BODY_X, gy + BODY_Y + BODY_H - 1, mid, gy + BODY_Y + BODY_H, C_CYAN);
        drawRect(mid, gy + BODY_Y + BODY_H - 1, gx + BODY_X + BODY_W, gy + BODY_Y + BODY_H, C_PURPLE);
        drawRect(gx + BODY_X, gy + BODY_Y, gx + BODY_X + 1, gy + BODY_Y + BODY_H, C_CYAN);
        drawRect(gx + BODY_X + BODY_W - 1, gy + BODY_Y, gx + BODY_X + BODY_W, gy + BODY_Y + BODY_H, C_PURPLE);

        // 3. 4 mode tabs (drawn over top border so active tab connects seamlessly)
        for (int i = 0; i < ItemMeMultitoolSA.MODE_COUNT; i++) {
            int tx = TAB_X0 + i * (TAB_W + TAB_GAP);
            boolean active = (i == mode);
            boolean hov = inBox(rx, ry, tx, TAB_Y, TAB_W, TAB_H);
            int accent = MODE_COLORS[i];
            int bg = active ? 0xFF1A2834 : (hov ? 0xFF222E3B : 0xFF151E27);
            int brd = active ? accent : 0xFF3A4B5C;
            int hh = active ? TAB_H + 1 : TAB_H - 1;
            drawBorderedBox(gx + tx, gy + TAB_Y, TAB_W, hh, bg, brd);
            if (active) {
                drawRect(gx + tx + 1, gy + TAB_Y + hh - 1, gx + tx + TAB_W - 1, gy + TAB_Y + hh, C_BG);
            }
            // Small colored LED dot
            drawRect(gx + tx + 5, gy + TAB_Y + 5, gx + tx + 9, gy + TAB_Y + 9, accent);
            String label = LangSAAE.tr("saae.mtool.mode." + i);
            drawScaled(label, gx + tx + 12, gy + TAB_Y + 4, 0.85F, active ? accent : C_TEXT);
        }

        // 4. Left panel: ME Network Status
        fontRendererObj.drawString(LangSAAE.tr("saae.mtool.gui.status"), gx + 13, gy + 56, C_TEXT);
        if (hasGrid) {
            String summary = LangSAAE.tr("saae.mtool.gui.metrics",
                    formatAe(avgUsage), formatCompact(storedPower),
                    maxChannels > 0 ? (usedChannels + "/" + maxChannels) : String.valueOf(totalNodes));
            drawScaled(summary, gx + 13, gy + 67, 0.78F, gridPowered ? 0xFF9DE6F5 : 0xFFFF8888);
        } else {
            drawScaled(LangSAAE.tr("saae.mtool.gui.nogrid.short"), gx + 13, gy + 67, 0.78F, C_MUTED);
        }

        // Scrollable list frame
        drawBorderedBox(gx + LIST_X, gy + LIST_Y, LIST_W, LIST_H, C_FIELD, 0xFF2A3E4E);
        if (hasGrid) {
            if (devices.isEmpty()) {
                drawScaled(LangSAAE.tr("saae.mtool.gui.nodevices"), gx + LIST_X + 6, gy + LIST_Y + 8, 0.85F, C_MUTED);
            } else {
                int end = Math.min(devices.size(), scroll + VISIBLE_ROWS);
                for (int i = scroll; i < end; i++) {
                    DeviceEntry de = devices.get(i);
                    int rowY = LIST_Y + (i - scroll) * ROW_H;
                    boolean rowHov = inBox(rx, ry, LIST_X + 1, rowY, LIST_W - 8, ROW_H);
                    if (rowHov) {
                        drawRect(gx + LIST_X + 1, gy + rowY, gx + LIST_X + LIST_W - 7, gy + rowY + ROW_H, 0x2646D8F0);
                    }
                    if (de.icon != null) {
                        renderSmallItem(de.icon, gx + LIST_X + 3, gy + rowY + 1);
                    }
                    String name = de.icon != null ? de.icon.getDisplayName() : "?";
                    String cnt = "x" + de.count;
                    int cntW = fontRendererObj.getStringWidth(cnt);
                    String trimmed = fontRendererObj.trimStringToWidth(name, LIST_W - 34 - cntW);
                    fontRendererObj.drawString(trimmed, gx + LIST_X + 20, gy + rowY + 4, C_TEXT);
                    fontRendererObj.drawString(cnt, gx + LIST_X + LIST_W - 9 - cntW, gy + rowY + 4, 0xFFA4F0FF);
                }
                GuiStyleSA.scrollbar(gx + LIST_X + LIST_W - 6, gy + LIST_Y + 2, LIST_H - 4, VISIBLE_ROWS, devices.size(), scroll);
            }
        } else {
            // Helpful mode guide when opened in air
            drawScaledWrapped(LangSAAE.tr("saae.mtool.gui.nogrid.hint"), gx + LIST_X + 6, gy + LIST_Y + 6, LIST_W - 12, 0.82F, C_MUTED);
            String mHint = LangSAAE.tr("saae.mtool.mode.hint." + mode);
            drawScaledWrapped(mHint, gx + LIST_X + 6, gy + LIST_Y + 34, LIST_W - 12, 0.82F, MODE_COLORS[mode]);
        }

        // 5. Right panel: AE2 Upgrade Cards 3x3
        fontRendererObj.drawString(LangSAAE.tr("saae.mtool.gui.cards"), gx + 204, gy + 56, C_TEXT);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                drawDarkSlot(gx + ContainerMeMultitoolSA.CARDS_X + c * 18, gy + ContainerMeMultitoolSA.CARDS_Y + r * 18, false);
            }
        }

        // Copy buffer box
        drawBorderedBox(gx + COPY_X, gy + COPY_Y, COPY_W, COPY_H, C_FIELD, 0xFF2B3D4D);
        drawScaled(LangSAAE.tr("saae.mtool.gui.copy.title"), gx + COPY_X + 4, gy + COPY_Y + 3, 0.75F, C_MUTED);
        String copyVal = formatCopyBuffer();
        drawScaled(trimToScaled(copyVal, 56, 0.78F), gx + COPY_X + 4, gy + COPY_Y + 12, 0.78F,
                copyKind.isEmpty() ? 0xFF6A7A88 : 0xFF8BF5B0);

        boolean clrEnabled = !copyKind.isEmpty();
        boolean clrHov = clrEnabled && inBox(rx, ry, CLR_X, CLR_Y, CLR_W, CLR_H);
        drawBorderedBox(gx + CLR_X, gy + CLR_Y, CLR_W, CLR_H,
                clrEnabled ? (clrHov ? 0xFF3E4E5E : 0xFF283440) : 0xFF171E26,
                clrEnabled ? 0xFF6A8094 : 0xFF2A343E);
        drawScaledCentered(LangSAAE.tr("saae.mtool.gui.copy.clear"), gx + CLR_X + CLR_W / 2, gy + CLR_Y + 2, 0.75F,
                clrEnabled ? C_TEXT : 0xFF556370);

        // 6. Centered player inventory panel
        drawBorderedBox(gx + INVP_X, gy + INVP_Y, INVP_W, INVP_H, C_PANEL, 0xFF3A4E60);
        drawScaled(LangSAAE.tr("saae.mtool.gui.inv"), gx + INVP_X + 9, gy + INVP_Y + 3, 0.80F, C_MUTED);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                drawDarkSlot(gx + ContainerMeMultitoolSA.INV_X + c * 18, gy + ContainerMeMultitoolSA.INV_Y + r * 18, false);
            }
        }
        int lockedHotbar = cont.getToolSlot();
        for (int c = 0; c < 9; c++) {
            drawDarkSlot(gx + ContainerMeMultitoolSA.INV_X + c * 18, gy + ContainerMeMultitoolSA.HOTBAR_Y, c == lockedHotbar);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        int rx = mouseX - guiLeft;
        int ry = mouseY - guiTop;

        // Tooltip for hovered device row in ME Network Status list
        if (hasGrid && !devices.isEmpty() && inBox(rx, ry, LIST_X + 1, LIST_Y, LIST_W - 8, LIST_H)) {
            int idx = scroll + (ry - LIST_Y) / ROW_H;
            if (idx >= 0 && idx < devices.size()) {
                DeviceEntry de = devices.get(idx);
                List<String> tip = new ArrayList<String>();
                tip.add(de.icon != null ? de.icon.getDisplayName() : "?");
                tip.add("\u00a77" + LangSAAE.tr("saae.mtool.gui.dev.count", de.count));
                tip.add("\u00a7b" + LangSAAE.tr("saae.mtool.gui.dev.power", formatAe(de.idleUsageHundredths)));
                drawHoveringText(tip, rx, ry, fontRendererObj);
                return;
            }
        }

        // Tooltip for EU charge bar
        if (inBox(rx, ry, EU_X, EU_Y, EU_W, EU_H)) {
            List<String> tip = new ArrayList<String>();
            tip.add(LangSAAE.tr("saae.mtool.tip.charge", charge, maxCharge, ItemMeMultitoolSA.CHARGE_TIER.name()));
            tip.add("\u00a77" + LangSAAE.tr("saae.mtool.gui.eu.hint"));
            drawHoveringText(tip, rx, ry, fontRendererObj);
            return;
        }

        // Tooltip for ME summary metrics
        if (hasGrid && inBox(rx, ry, 12, 65, 182, 10)) {
            List<String> tip = new ArrayList<String>();
            tip.add(LangSAAE.tr("saae.mtool.gui.tip.usage", formatAe(avgUsage)));
            tip.add(LangSAAE.tr("saae.mtool.gui.tip.inject", formatAe(avgInject)));
            tip.add(LangSAAE.tr("saae.mtool.gui.tip.stored", formatInt((int) Math.min(Integer.MAX_VALUE, storedPower)),
                    formatInt((int) Math.min(Integer.MAX_VALUE, maxPower))));
            tip.add(LangSAAE.tr("saae.mtool.gui.tip.nodes", totalNodes));
            drawHoveringText(tip, rx, ry, fontRendererObj);
        }
    }

    private String formatCopyBuffer() {
        if (copyKind == null || copyKind.isEmpty()) {
            return LangSAAE.tr("saae.mtool.gui.copy.empty");
        }
        String base = LangSAAE.tr("sc.wrench.kind." + copyKind);
        if ("machine".equals(copyKind) && !copyDetail.isEmpty()) {
            return base + " (" + copyDetail + ")";
        }
        if ("transformer".equals(copyKind) && !copyDetail.isEmpty()) {
            return base + " (" + LangSAAE.tr("up".equals(copyDetail) ? "saae.mtool.tr.up" : "saae.mtool.tr.down") + ")";
        }
        return base;
    }

    private void drawDarkSlot(int x, int y, boolean highlight) {
        int brd = highlight ? C_CYAN : 0xFF314252;
        drawRect(x - 1, y - 1, x + 17, y + 17, brd);
        drawRect(x, y, x + 16, y + 16, highlight ? 0xFF15303C : 0xFF101820);
    }

    private void drawBorderedBox(int x, int y, int w, int h, int fill, int border) {
        drawRect(x, y, x + w, y + h, border);
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private void renderSmallItem(ItemStack stack, int x, int y) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(0.875F, 0.875F, 1F);
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GL11.glPopMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void drawScaled(String s, int x, int y, float scale, int color) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(scale, scale, 1F);
        fontRendererObj.drawString(s, 0, 0, color);
        GL11.glPopMatrix();
    }

    private void drawScaledCentered(String s, int cx, int y, float scale, int color) {
        int sw = (int) (fontRendererObj.getStringWidth(s) * scale);
        drawScaled(s, cx - sw / 2, y, scale, color);
    }

    private void drawScaledRight(String s, int rx, int y, float scale, int color) {
        int sw = (int) (fontRendererObj.getStringWidth(s) * scale);
        drawScaled(s, rx - sw, y, scale, color);
    }

    private void drawScaledWrapped(String s, int x, int y, int maxPx, float scale, int color) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(scale, scale, 1F);
        fontRendererObj.drawSplitString(s, 0, 0, (int) (maxPx / scale), color);
        GL11.glPopMatrix();
    }

    private String trimToScaled(String s, int maxPx, float scale) {
        return fontRendererObj.trimStringToWidth(s, (int) (maxPx / scale));
    }

    private static boolean inBox(int rx, int ry, int x, int y, int w, int h) {
        return rx >= x && rx < x + w && ry >= y && ry < y + h;
    }

    private static String formatAe(long hundredths) {
        if (hundredths % 100 == 0) {
            return String.valueOf(hundredths / 100);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", hundredths / 100.0);
    }

    private static String formatCompact(long v) {
        if (v >= 1000000L) {
            return String.format(java.util.Locale.ROOT, "%.1fM", v / 1000000.0);
        }
        if (v >= 1000L) {
            return String.format(java.util.Locale.ROOT, "%.1fK", v / 1000.0);
        }
        return String.valueOf(v);
    }

    private static String formatInt(int n) {
        String s = String.valueOf(Math.max(0, n));
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }
}
