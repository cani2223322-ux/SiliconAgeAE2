package com.saae.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.saae.gui.InterfaceTerminalNetSA.IfaceRow;
import com.saae.gui.InterfaceTerminalNetSA.MsgAction;
import com.saae.init.ModSAAE;
import com.saae.part.PartInterfaceTerminalSA;
import com.saae.tile.TilePatternInterfaceSA;
import com.saae.util.LangSAAE;

import appeng.api.AEApi;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * ME Improved Interface Terminal screen (Variant A):
 * Displays BOTH SiliconAge Improved ME Pattern Interfaces (36 slots, Fluid Patterns)
 * AND standard AE2 ME Interfaces (9 slots, AE2 Encoded Patterns) in one unified screen.
 */
public class GuiInterfaceTerminalSA extends GuiContainer {

    private static final int FILTER_ALL = 0;
    private static final int FILTER_FREE = 1;
    private static final int FILTER_ISSUE = 2;

    private static final int VISIBLE_ROWS = 4;
    private static final int ROW_H = 25;

    private static final int SEARCH_X = 156, SEARCH_Y = 6, SEARCH_W = 128, SEARCH_H = 13;
    private static final int BADGE_X = 287, BADGE_Y = 6, BADGE_W = 31, BADGE_H = 13;

    private static final int FLT_Y = 22, FLT_H = 13;
    private static final int FLT_ALL_X = 8, FLT_ALL_W = 34;
    private static final int FLT_FREE_X = 44, FLT_FREE_W = 52;
    private static final int FLT_ISS_X = 98, FLT_ISS_W = 52;

    private static final int BP_W = 54, BP_H = 11;
    private static final int BP_X = ContainerInterfaceTerminalSA.STAT_X + ContainerInterfaceTerminalSA.STAT_W - BP_W - 4;
    private static final int BP_Y = ContainerInterfaceTerminalSA.STAT_Y + ContainerInterfaceTerminalSA.STAT_H - BP_H - 3;

    private final ContainerInterfaceTerminalSA c;
    private GuiTextField searchField;
    private int filterMode = FILTER_ALL;
    private int scrollOffset = 0;
    private IIcon ae2PatternIcon;

    public GuiInterfaceTerminalSA(InventoryPlayer inv, PartInterfaceTerminalSA part) {
        super(new ContainerInterfaceTerminalSA(inv, part));
        this.c = (ContainerInterfaceTerminalSA) inventorySlots;
        this.xSize = ContainerInterfaceTerminalSA.W;
        this.ySize = ContainerInterfaceTerminalSA.H;
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        String prev = searchField != null ? searchField.getText() : "";
        searchField = new GuiTextField(fontRendererObj, guiLeft + SEARCH_X + 3, guiTop + SEARCH_Y + 3, SEARCH_W - 6, SEARCH_H - 4);
        searchField.setMaxStringLength(48);
        searchField.setEnableBackgroundDrawing(false);
        searchField.setTextColor(0xE6F4FA);
        searchField.setText(prev);
        if (ae2PatternIcon == null) {
            ItemStack aePat = AEApi.instance().definitions().materials().blankPattern().maybeStack(1).orNull();
            if (aePat != null && aePat.getItem() != null) {
                ae2PatternIcon = aePat.getIconIndex();
            }
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
    }

    private List<IfaceRow> filteredRows() {
        List<IfaceRow> out = new ArrayList<IfaceRow>();
        String q = searchField == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        for (IfaceRow r : c.clientRows) {
            if (filterMode == FILTER_FREE && r.usedSlots >= r.slotCap) {
                continue;
            }
            if (filterMode == FILTER_ISSUE && r.statusKind != InterfaceTerminalNetSA.STATUS_WARNING
                    && r.statusKind != InterfaceTerminalNetSA.STATUS_ERROR) {
                continue;
            }
            if (!q.isEmpty()) {
                String name = machineTitle(r).toLowerCase(Locale.ROOT);
                String blob = r.searchBlob == null ? "" : r.searchBlob.toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !blob.contains(q)) {
                    continue;
                }
            }
            out.add(r);
        }
        int maxScroll = Math.max(0, out.size() - VISIBLE_ROWS);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
        if (scrollOffset < 0) {
            scrollOffset = 0;
        }
        return out;
    }

    private IfaceRow selectedRow() {
        return c.clientSelectedRow();
    }

    private String machineTitle(IfaceRow r) {
        if (r == null) {
            return "";
        }
        if (r.customName != null && !r.customName.isEmpty()) {
            return r.customName;
        }
        if (r.noMachine || r.icon == null) {
            return LangSAAE.tr("saae.iterm.nomachine");
        }
        String base = r.icon.getDisplayName();
        if (r.machineCount > 1) {
            return base + " x" + r.machineCount;
        }
        return base;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int x = guiLeft, y = guiTop;
        int ax = mx - x, ay = my - y;

        // Main AE2-style bevelled window
        GuiStyleSA.panel(x, y, xSize, ySize);

        // Search input dark inset box
        GuiStyleSA.inset(x + SEARCH_X, y + SEARCH_Y, SEARCH_W, SEARCH_H,
                searchField != null && searchField.isFocused() ? 0xFF142430 : GuiStyleSA.FIELD);
        if (searchField != null && searchField.isFocused()) {
            drawBorder(x + SEARCH_X, y + SEARCH_Y, SEARCH_W, SEARCH_H, GuiStyleSA.CORNER);
        }

        // Online + count badge on top right
        GuiStyleSA.inset(x + BADGE_X, y + BADGE_Y, BADGE_W, BADGE_H, GuiStyleSA.FIELD);

        // Filter toggle buttons
        drawFilterBtn(x + FLT_ALL_X, y + FLT_Y, FLT_ALL_W, FLT_H,
                LangSAAE.tr("saae.iterm.filter.all"), filterMode == FILTER_ALL,
                inRect(ax, ay, FLT_ALL_X, FLT_Y, FLT_ALL_W, FLT_H));
        drawFilterBtn(x + FLT_FREE_X, y + FLT_Y, FLT_FREE_W, FLT_H,
                LangSAAE.tr("saae.iterm.filter.free"), filterMode == FILTER_FREE,
                inRect(ax, ay, FLT_FREE_X, FLT_Y, FLT_FREE_W, FLT_H));
        drawFilterBtn(x + FLT_ISS_X, y + FLT_Y, FLT_ISS_W, FLT_H,
                LangSAAE.tr("saae.iterm.filter.issue"), filterMode == FILTER_ISSUE,
                inRect(ax, ay, FLT_ISS_X, FLT_Y, FLT_ISS_W, FLT_H));

        // Left machine list field
        GuiStyleSA.field(x + ContainerInterfaceTerminalSA.LIST_X, y + ContainerInterfaceTerminalSA.LIST_Y,
                ContainerInterfaceTerminalSA.LIST_W, ContainerInterfaceTerminalSA.LIST_H);

        // 36 pattern slots (9x4): active up to sel.slotCap, disabled dark blanks beyond slotCap (e.g. 9..35 for AE2)
        IfaceRow sel = selectedRow();
        int activeCap = (c.clientOnline && sel != null) ? sel.slotCap : 0;
        for (int i = 0; i < TilePatternInterfaceSA.PATTERN_SLOTS; i++) {
            int sx = x + ContainerInterfaceTerminalSA.PAT_X + (i % 9) * 18;
            int sy = y + ContainerInterfaceTerminalSA.PAT_Y + (i / 9) * 18;
            if (i < activeCap || sel == null) {
                GuiStyleSA.slot(sx, sy);
            } else {
                GuiStyleSA.inset(sx - 1, sy - 1, 18, 18, 0xFF4A4E54);
            }
        }
        drawPatternGhosts(x, y, sel, activeCap);

        // Selected interface status dark field
        GuiStyleSA.field(x + ContainerInterfaceTerminalSA.STAT_X, y + ContainerInterfaceTerminalSA.STAT_Y,
                ContainerInterfaceTerminalSA.STAT_W, ContainerInterfaceTerminalSA.STAT_H);

        // Player inventory slots (3x9 + 9 hotbar)
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                GuiStyleSA.slot(x + ContainerInterfaceTerminalSA.INV_X + col * 18,
                        y + ContainerInterfaceTerminalSA.INV_Y + r * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiStyleSA.slot(x + ContainerInterfaceTerminalSA.INV_X + col * 18,
                    y + ContainerInterfaceTerminalSA.HOTBAR_Y);
        }

        // Right-bottom summary / controls dark field
        GuiStyleSA.field(x + ContainerInterfaceTerminalSA.INFO_X, y + ContainerInterfaceTerminalSA.INFO_Y,
                ContainerInterfaceTerminalSA.INFO_W, ContainerInterfaceTerminalSA.INFO_H);

        // Machine list cards + icons + scrollbar
        List<IfaceRow> rows = filteredRows();
        drawMachineList(x, y, ax, ay, rows);

        // Search text box
        if (searchField != null) {
            searchField.drawTextBox();
            if (!searchField.isFocused() && searchField.getText().isEmpty()) {
                drawScaledText(LangSAAE.tr("saae.iterm.search.hint"), x + SEARCH_X + 4, y + SEARCH_Y + 3, 0.85F, 0x6A8396);
            }
        }

        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void drawPatternGhosts(int x, int y, IfaceRow sel, int activeCap) {
        IIcon icon = (sel != null && sel.ae2 && ae2PatternIcon != null)
                ? ae2PatternIcon : ModSAAE.fluidPattern.getIconFromDamage(0);
        if (icon == null) {
            return;
        }
        mc.getTextureManager().bindTexture(TextureMap.locationItemsTexture);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1F, 1F, 1F, activeCap > 0 ? 0.25F : 0.10F);
        int limit = sel == null ? TilePatternInterfaceSA.PATTERN_SLOTS : activeCap;
        for (int i = 0; i < limit; i++) {
            Slot s = (Slot) inventorySlots.inventorySlots.get(i);
            if (!s.getHasStack()) {
                drawTexturedModelRectFromIcon(x + s.xDisplayPosition, y + s.yDisplayPosition, icon, 16, 16);
            }
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void drawFilterBtn(int x, int y, int w, int h, String label, boolean active, boolean hover) {
        int bg = active ? 0xFF163646 : (hover ? 0xFF213240 : GuiStyleSA.FIELD);
        GuiStyleSA.inset(x, y, w, h, bg);
        if (active) {
            drawBorder(x, y, w, h, GuiStyleSA.CORNER);
        }
        int tw = fontRendererObj.getStringWidth(label);
        float k = tw > w - 4 ? Math.max(0.65F, (w - 4) / (float) tw) : 0.85F;
        int sx = x + Math.max(2, (w - (int) (tw * k)) / 2);
        int sy = y + (h - (int) (8 * k)) / 2;
        drawScaledText(label, sx, sy, k, active ? 0xE8FAFF : 0xA8C0D0);
    }

    private void drawMachineList(int gx, int gy, int ax, int ay, List<IfaceRow> rows) {
        int lx = gx + ContainerInterfaceTerminalSA.LIST_X;
        int ly = gy + ContainerInterfaceTerminalSA.LIST_Y;
        int lw = ContainerInterfaceTerminalSA.LIST_W;
        int lh = ContainerInterfaceTerminalSA.LIST_H;
        int cardW = lw - 6;

        if (!c.clientOnline) {
            drawScaledText(LangSAAE.tr("saae.iterm.offline"), lx + 6, ly + 8, 0.85F, 0xFF6666);
            GuiStyleSA.scrollbar(lx + lw - 4, ly, lh, VISIBLE_ROWS, 0, 0);
            return;
        }
        if (rows.isEmpty()) {
            String msg = c.clientRows.isEmpty() ? LangSAAE.tr("saae.iterm.empty") : LangSAAE.tr("saae.iterm.nomatch");
            int ty = ly + 8;
            for (Object o : fontRendererObj.listFormattedStringToWidth(msg, cardW - 6)) {
                drawScaledText((String) o, lx + 5, ty, 0.80F, 0x8BA3B4);
                ty += 9;
            }
            GuiStyleSA.scrollbar(lx + lw - 4, ly, lh, VISIBLE_ROWS, 0, 0);
            return;
        }

        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int idx = scrollOffset + i;
            if (idx >= rows.size()) {
                break;
            }
            IfaceRow r = rows.get(idx);
            int ry = ly + i * ROW_H;
            boolean selected = r.key.equals(c.clientSelectedKey);
            boolean hover = inRect(ax, ay, ContainerInterfaceTerminalSA.LIST_X,
                    ContainerInterfaceTerminalSA.LIST_Y + i * ROW_H, cardW, ROW_H - 1);

            int bg = selected ? (r.ae2 ? 0xFF282040 : 0xFF1A3A4A) : (hover ? 0xFF182632 : 0xFF121C25);
            Gui.drawRect(lx + 1, ry + 1, lx + cardW, ry + ROW_H - 1, bg);
            if (selected) {
                drawBorder(lx + 1, ry + 1, cardW - 1, ROW_H - 2, r.ae2 ? 0xFFB888F0 : GuiStyleSA.CORNER);
            } else {
                Gui.drawRect(lx + 1, ry + ROW_H - 1, lx + cardW, ry + ROW_H, 0xFF1F2D3A);
            }

            // Status color dot on far right
            int dotCol = statusColor(r.statusKind);
            Gui.drawRect(lx + cardW - 6, ry + 5, lx + cardW - 3, ry + 8, dotCol);

            // Machine icon (16x16)
            if (r.icon != null) {
                GL11.glPushMatrix();
                RenderHelper.enableGUIStandardItemLighting();
                GL11.glEnable(GL12.GL_RESCALE_NORMAL);
                GL11.glColor4f(1F, 1F, 1F, 1F);
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), r.icon, lx + 4, ry + 4);
                RenderHelper.disableStandardItemLighting();
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glPopMatrix();
            }

            // Line 1: machine title (clipped)
            int tx = lx + 23;
            int maxTitleW = cardW - 32;
            String title = trimScaled(machineTitle(r), maxTitleW, 0.80F);
            drawScaledText(title, tx, ry + 4, 0.80F, selected ? 0xFFFFFF : 0xDCEAF4);

            // Line 2: slot count + type tag
            String slotsStr = r.usedSlots + "/" + r.slotCap;
            int slotCol = r.usedSlots >= r.slotCap ? 0xF0A840 : (r.ae2 ? 0xC49AF0 : 0x62D4E8);
            drawScaledText(slotsStr, tx, ry + 14, 0.75F, slotCol);

            String tag = tagFor(r);
            int tagW = (int) (fontRendererObj.getStringWidth(tag) * 0.70F);
            drawScaledText(tag, lx + cardW - tagW - 4, ry + 14, 0.70F, r.ae2 ? 0xC49AF0 : 0x8AA0B0);
        }

        GuiStyleSA.scrollbar(lx + lw - 4, ly, lh, VISIBLE_ROWS, rows.size(), scrollOffset);
    }

    private static String tagFor(IfaceRow r) {
        if (r.ae2) {
            return LangSAAE.tr(r.flat ? "saae.iterm.tag.ae2.panel" : "saae.iterm.tag.ae2.block");
        }
        return LangSAAE.tr(r.flat ? "saae.iterm.tag.panel" : "saae.iterm.tag.block");
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        int ax = mx - guiLeft, ay = my - guiTop;

        // Window title
        GuiStyleSA.title(fontRendererObj, LangSAAE.tr("saae.iterm.title"), 8, 7, SEARCH_X - 12);

        // Online indicator dot + count in top-right badge
        int dotCol = c.clientOnline ? 0xFF42E07A : 0xFFE05252;
        Gui.drawRect(BADGE_X + 3, BADGE_Y + 5, BADGE_X + 6, BADGE_Y + 8, dotCol);
        List<IfaceRow> filtered = filteredRows();
        String cnt = filtered.size() == c.clientRows.size()
                ? String.valueOf(c.clientRows.size())
                : filtered.size() + "/" + c.clientRows.size();
        drawScaledText(cnt, BADGE_X + 9, BADGE_Y + 3, 0.78F, 0xDCEAF4);

        // Inventory label
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"),
                ContainerInterfaceTerminalSA.INV_X, ContainerInterfaceTerminalSA.INV_Y - 10, GuiStyleSA.LABEL);

        // Selected interface status panel
        drawSelectedStatus(ax, ay);

        // Right-bottom summary + controls card
        drawInfoCard();
    }

    private void drawSelectedStatus(int ax, int ay) {
        int sx = ContainerInterfaceTerminalSA.STAT_X + 4;
        int sy = ContainerInterfaceTerminalSA.STAT_Y + 3;
        int sw = ContainerInterfaceTerminalSA.STAT_W - 8;

        IfaceRow sel = selectedRow();
        if (!c.clientOnline) {
            drawScaledText(LangSAAE.tr("saae.iterm.offline"), sx, sy + 10, 0.85F, 0xFF6666);
            return;
        }
        if (sel == null) {
            drawScaledText(LangSAAE.tr("saae.iterm.select.hint"), sx, sy + 10, 0.80F, 0x8BA3B4);
            return;
        }

        // Line 1: machine title + coords
        String coords = sel.x + " " + sel.y + " " + sel.z;
        int cw = (int) (fontRendererObj.getStringWidth(coords) * 0.72F);
        drawScaledText(trimScaled(machineTitle(sel), sw - cw - 6, 0.82F), sx, sy, 0.82F, 0xE8F6FF);
        drawScaledText(coords, sx + sw - cw, sy + 1, 0.72F, 0x7E9BAE);

        // Line 2: live status text
        String stText = statusLine(sel);
        int stCol = sel.ae2 ? (sel.noMachine ? 0xFF6B6B : 0xC49AF0) : statusTextColor(sel.statusKind);
        drawScaledText(trimScaled(stText, sw, 0.78F), sx, sy + 11, 0.78F, stCol);

        // Line 3: slots & type on left, remote Byproducts toggle button on right (SA Improved only)
        String meta = LangSAAE.tr("saae.iterm.slots", sel.usedSlots, sel.slotCap) + " - " + tagFor(sel);
        int metaMaxW = sel.ae2 ? sw : (BP_X - sx - 4);
        drawScaledText(trimScaled(meta, metaMaxW, 0.72F), sx, sy + 24, 0.72F, 0x9BB5C6);

        if (!sel.ae2) {
            boolean overBp = inRect(ax, ay, BP_X, BP_Y, BP_W, BP_H);
            int bpBg = sel.byproducts ? (overBp ? 0xFF349456 : 0xFF287844) : (overBp ? 0xFF344452 : 0xFF22303C);
            GuiStyleSA.inset(BP_X, BP_Y, BP_W, BP_H, bpBg);
            String bpLbl = LangSAAE.tr(sel.byproducts ? "saae.iterm.bp.on" : "saae.iterm.bp.off");
            int bpw = (int) (fontRendererObj.getStringWidth(bpLbl) * 0.72F);
            drawScaledText(bpLbl, BP_X + (BP_W - bpw) / 2, BP_Y + 3, 0.72F, sel.byproducts ? 0xFFFFFF : 0xC0D0DC);
        }
    }

    private void drawInfoCard() {
        int ix = ContainerInterfaceTerminalSA.INFO_X + 5;
        int iy = ContainerInterfaceTerminalSA.INFO_Y + 4;
        int iw = ContainerInterfaceTerminalSA.INFO_W - 10;

        int saCnt = 0, aeCnt = 0, freeSlots = 0;
        for (IfaceRow r : c.clientRows) {
            if (r.ae2) aeCnt++; else saCnt++;
            freeSlots += Math.max(0, r.slotCap - r.usedSlots);
        }

        drawScaledText(LangSAAE.tr("saae.iterm.summary.both", c.clientRows.size(), saCnt, aeCnt),
                ix, iy, 0.75F, 0x5AD0E8);
        drawScaledText(LangSAAE.tr("saae.iterm.summary.free", freeSlots),
                ix, iy + 10, 0.75F, 0x8CE0A0);

        Gui.drawRect(ix, iy + 20, ix + iw, iy + 21, 0xFF213644);

        drawScaledText(LangSAAE.tr("saae.iterm.help.title"), ix, iy + 24, 0.78F, 0xE2F0FA);
        drawScaledText(trimScaled(LangSAAE.tr("saae.iterm.help.1"), iw, 0.70F), ix, iy + 35, 0.70F, 0xA8C0D0);
        drawScaledText(trimScaled(LangSAAE.tr("saae.iterm.help.2"), iw, 0.70F), ix, iy + 45, 0.70F, 0xA8C0D0);
        drawScaledText(trimScaled(LangSAAE.tr("saae.iterm.help.3"), iw, 0.70F), ix, iy + 55, 0.70F, 0xA8C0D0);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        super.drawScreen(mx, my, pt);
        int ax = mx - guiLeft, ay = my - guiTop;

        IfaceRow sel = selectedRow();
        if (sel != null && !sel.ae2 && inRect(ax, ay, BP_X, BP_Y, BP_W, BP_H)) {
            List<String> tip = new ArrayList<String>();
            tip.add(LangSAAE.tr(sel.byproducts ? "saae.gui.byproducts.on" : "saae.gui.byproducts.off"));
            int w = Math.max(120, Math.min(220, width - mx - 24));
            for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gui.byproducts.how"), w)) {
                tip.add("\u00a77" + o);
            }
            drawHoveringText(tip, mx, my, fontRendererObj);
            GL11.glDisable(GL11.GL_LIGHTING);
        } else if (inRect(ax, ay, BADGE_X, BADGE_Y, BADGE_W, BADGE_H)) {
            List<String> tip = new ArrayList<String>();
            tip.add(c.clientOnline ? "\u00a7a" + LangSAAE.tr("saae.gui.online") : "\u00a7c" + LangSAAE.tr("saae.gui.offline"));
            tip.add("\u00a77" + LangSAAE.tr("saae.iterm.badge.tip", c.clientRows.size()));
            drawHoveringText(tip, mx, my, fontRendererObj);
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        int ax = mx - guiLeft, ay = my - guiTop;

        if (searchField != null) {
            boolean inSearch = inRect(ax, ay, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H);
            if (button == 1 && inSearch) {
                searchField.setText("");
                searchField.setFocused(true);
                scrollOffset = 0;
                return;
            }
            searchField.mouseClicked(mx, my, button);
            if (inSearch) {
                searchField.setFocused(true);
                return;
            } else {
                searchField.setFocused(false);
            }
        }

        if (button == 0) {
            if (inRect(ax, ay, FLT_ALL_X, FLT_Y, FLT_ALL_W, FLT_H)) {
                filterMode = FILTER_ALL;
                scrollOffset = 0;
                clickSound();
                return;
            }
            if (inRect(ax, ay, FLT_FREE_X, FLT_Y, FLT_FREE_W, FLT_H)) {
                filterMode = FILTER_FREE;
                scrollOffset = 0;
                clickSound();
                return;
            }
            if (inRect(ax, ay, FLT_ISS_X, FLT_Y, FLT_ISS_W, FLT_H)) {
                filterMode = FILTER_ISSUE;
                scrollOffset = 0;
                clickSound();
                return;
            }
            int cardW = ContainerInterfaceTerminalSA.LIST_W - 6;
            if (inRect(ax, ay, ContainerInterfaceTerminalSA.LIST_X, ContainerInterfaceTerminalSA.LIST_Y,
                    cardW, ContainerInterfaceTerminalSA.LIST_H)) {
                int relRow = (ay - ContainerInterfaceTerminalSA.LIST_Y) / ROW_H;
                List<IfaceRow> rows = filteredRows();
                int idx = scrollOffset + relRow;
                if (relRow >= 0 && relRow < VISIBLE_ROWS && idx >= 0 && idx < rows.size()) {
                    IfaceRow picked = rows.get(idx);
                    if (!picked.key.equals(c.clientSelectedKey)) {
                        c.clientSelectedKey = picked.key;
                        InterfaceTerminalNetSA.sendToServer(new MsgAction(c.windowId, InterfaceTerminalNetSA.ACT_SELECT, picked.key));
                    }
                    clickSound();
                    return;
                }
            }
            IfaceRow sel = selectedRow();
            if (sel != null && !sel.ae2 && inRect(ax, ay, BP_X, BP_Y, BP_W, BP_H)) {
                InterfaceTerminalNetSA.sendToServer(new MsgAction(c.windowId, InterfaceTerminalNetSA.ACT_TOGGLE_BYPRODUCTS, sel.key));
                clickSound();
                return;
            }
        }

        super.mouseClicked(mx, my, button);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int ax = mx - guiLeft, ay = my - guiTop;
            if (inRect(ax, ay, ContainerInterfaceTerminalSA.LIST_X, ContainerInterfaceTerminalSA.LIST_Y,
                    ContainerInterfaceTerminalSA.LIST_W, ContainerInterfaceTerminalSA.LIST_H)) {
                int maxScroll = Math.max(0, filteredRows().size() - VISIBLE_ROWS);
                scrollOffset += wheel > 0 ? -1 : 1;
                if (scrollOffset < 0) scrollOffset = 0;
                if (scrollOffset > maxScroll) scrollOffset = maxScroll;
            }
        }
    }

    @Override
    protected void keyTyped(char ch, int keyCode) {
        if (searchField != null && searchField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                searchField.setFocused(false);
                return;
            }
            if (searchField.textboxKeyTyped(ch, keyCode)) {
                scrollOffset = 0;
                return;
            }
        }
        super.keyTyped(ch, keyCode);
    }

    private String statusLine(IfaceRow r) {
        if (r.ae2) {
            return r.noMachine ? LangSAAE.tr("saae.gui.nomachine") : LangSAAE.tr("saae.iterm.ae2.status");
        }
        if (r.noMachine) {
            return LangSAAE.tr("saae.gui.nomachine");
        }
        if (r.shortFluid != null && !r.shortFluid.isEmpty() && r.shortAmount > 0) {
            Fluid f = FluidRegistry.getFluid(r.shortFluid);
            String fn = f != null ? f.getLocalizedName(new FluidStack(f, 1)) : r.shortFluid;
            return LangSAAE.tr("saae.gui.short", fn, r.shortAmount);
        }
        if (r.pendingItems > 0 || r.pendingMb > 0) {
            return LangSAAE.tr("saae.gui.sending", r.pendingItems, r.pendingMb);
        }
        return LangSAAE.tr("saae.gui.idle");
    }

    private static int statusColor(int kind) {
        if (kind == InterfaceTerminalNetSA.STATUS_ERROR) return 0xFFE84C4C;
        if (kind == InterfaceTerminalNetSA.STATUS_WARNING) return 0xFFF0A838;
        if (kind == InterfaceTerminalNetSA.STATUS_WORKING) return 0xFF3FC8E0;
        return 0xFF42D874;
    }

    private static int statusTextColor(int kind) {
        if (kind == InterfaceTerminalNetSA.STATUS_ERROR) return 0xFF6B6B;
        if (kind == InterfaceTerminalNetSA.STATUS_WARNING) return 0xF5B848;
        if (kind == InterfaceTerminalNetSA.STATUS_WORKING) return 0x62E0F5;
        return 0x7CE09B;
    }

    private static boolean inRect(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private static void drawBorder(int x, int y, int w, int h, int color) {
        Gui.drawRect(x, y, x + w, y + 1, color);
        Gui.drawRect(x, y + h - 1, x + w, y + h, color);
        Gui.drawRect(x, y, x + 1, y + h, color);
        Gui.drawRect(x + w - 1, y, x + w, y + h, color);
    }

    private void drawScaledText(String text, int x, int y, float scale, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(scale, scale, 1F);
        fontRendererObj.drawString(text, 0, 0, color);
        GL11.glPopMatrix();
    }

    private String trimScaled(String text, int maxPx, float scale) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        int limit = Math.max(8, (int) (maxPx / scale));
        if (fontRendererObj.getStringWidth(text) <= limit) {
            return text;
        }
        String ell = "..";
        int ellW = fontRendererObj.getStringWidth(ell);
        return fontRendererObj.trimStringToWidth(text, Math.max(4, limit - ellW)) + ell;
    }

    private void clickSound() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(
                new ResourceLocation("gui.button.press"), 1.0F));
    }
}
