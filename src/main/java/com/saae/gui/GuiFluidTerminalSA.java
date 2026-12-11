package com.saae.gui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.saae.gui.FluidTerminalNetSA.CpuRow;
import com.saae.gui.FluidTerminalNetSA.FluidRow;
import com.saae.gui.FluidTerminalNetSA.MsgAction;
import com.saae.gui.FluidTerminalNetSA.MsgPlan;
import com.saae.gui.FluidTerminalNetSA.PlanRow;
import com.saae.part.FluidContainerHelperSA;
import com.saae.part.PartFluidTerminalSA;
import com.saae.util.LangSAAE;

import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * Detailed ME Fluid Terminal GUI (v2): AE2 bevel frame + SiliconAge dark cyan holo screens,
 * labeled top filter bar, 2-column fluid/gas cards (or compact grid toggle), right substance inspector,
 * container fill/drain column, player inventory, controls summary, and clean non-leaking order/CPU modals.
 */
public class GuiFluidTerminalSA extends GuiContainer {

    private static final int WIN_W = 344, WIN_H = 246;

    // Header & filter bar
    private static final int SEARCH_X = 186, SEARCH_Y = 4, SEARCH_W = 98, SEARCH_H = 13;
    private static final int FILTER_X = 8, FILTER_Y = 20, FILTER_W = 278, FILTER_H = 16;
    private static final int CPU_BTN_X = 290, CPU_BTN_Y = 20, CPU_BTN_W = 46, CPU_BTN_H = 16;

    // Filter buttons inside filter bar (y = 21, h = 14)
    private static final int F_TYPE_X = 10, F_TYPE_W = 62;
    private static final int F_VIEW_X = 74, F_VIEW_W = 58;
    private static final int F_SORT_X = 134, F_SORT_W = 44;
    private static final int F_DIR_X = 180, F_DIR_W = 14;
    private static final int F_UNIT_X = 196, F_UNIT_W = 36;
    private static final int F_MODE_X = 234, F_MODE_W = 50;

    // Main left list / cards screen
    private static final int LIST_X = 8, LIST_Y = 40, LIST_W = 186, LIST_H = 110;
    private static final int SCROLL_X = 189, SCROLL_Y = 42, SCROLL_H = 106;

    // Cards layout (2 cols x 4 rows)
    private static final int CARD_COLS = 2, CARD_ROWS = 4, CARD_W = 86, CARD_H = 25, CARD_GAP = 2;
    private static final int CARD_X0 = 11, CARD_Y0 = 42;

    // Compact grid layout (9 cols x 5 rows)
    private static final int GRID_COLS = 9, GRID_ROWS = 5, CELL_W = 19, CELL_H = 21;
    private static final int GRID_X0 = 11, GRID_Y0 = 42;

    // Right-center inspector panel
    private static final int INSP_X = 198, INSP_Y = 40, INSP_W = 90, INSP_H = 110;
    private static final int ORDER_BTN_X = 204, ORDER_BTN_Y = 129, ORDER_BTN_W = 78, ORDER_BTN_H = 17;

    // Right container I/O column
    private static final int IO_X = 292, IO_Y = 40, IO_W = 44, IO_H = 110;
    private static final int MODE_BTN_X = 294, MODE_BTN_Y = 82, MODE_BTN_W = 40, MODE_BTN_H = 17;

    // Bottom-right controls & summary box
    private static final int HELP_X = 176, HELP_Y = 162, HELP_W = 160, HELP_H = 78;

    // Palette (AE2 + SiliconAge)
    private static final int COL_CYAN = 0xFF3FC8E0;
    private static final int COL_CYAN_DARK = 0xFF143640;
    private static final int COL_GOLD = 0xFFFFB348;
    private static final int COL_WHITE = 0xFFE6F4F3;
    private static final int COL_MUTED = 0xFF9EC7C3;
    private static final int COL_GREEN = 0xFF7CE08A;
    private static final int COL_RED = 0xFFFF6B6B;
    private static final int COL_GAS_BG = 0xFF1A5A6A;
    private static final int COL_GAS_FG = 0xFF9BF4FF;
    private static final int COL_LIQ_BG = 0xFF1C3F7A;
    private static final int COL_LIQ_FG = 0xFFAAD2FF;

    private static final long[] STEPS_MB = { 100L, 1000L, 10000L, 100000L };
    private static final long[] STEPS_B = { 1L, 10L, 100L, 1000L };

    private final ContainerFluidTerminalSA container;
    private GuiTextField searchField;
    private GuiTextField amountField;

    // Optional smooth font from SiliconGateMenu (falls back cleanly to vanilla FontRenderer)
    private Object smoothFont;
    private Method smoothWidth, smoothDraw, smoothSupports;

    private int listScroll;
    private List<FluidRow> visibleRows = new ArrayList<FluidRow>();
    private int countGases, countLiquids;

    // Modal states
    private boolean orderModal;
    private String orderFluidName = "";
    private boolean orderInBuckets; // false = mB by default
    private boolean planStep;
    private int selectedCpuIndex = -1;
    private int planScroll;
    private int lastSeenPlanVersion;

    private boolean cpuModal;
    private int cpuScroll;

    private long lastClickTime;
    private String lastClickFluid = "";

    public GuiFluidTerminalSA(InventoryPlayer inv, PartFluidTerminalSA part) {
        super(new ContainerFluidTerminalSA(inv, part));
        this.container = (ContainerFluidTerminalSA) inventorySlots;
        this.xSize = WIN_W;
        this.ySize = WIN_H;
        try {
            Class<?> type = Class.forName("com.silicongate.menu.SGFont");
            smoothFont = type.getMethod("get", float.class).invoke(null, Float.valueOf(10F));
            smoothWidth = type.getMethod("width", String.class);
            smoothSupports = type.getMethod("canDisplay", String.class);
            smoothDraw = type.getMethod("draw", String.class, float.class, float.class, int.class);
        } catch (Throwable absent) {
            smoothFont = null;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        String prevSearch = searchField == null ? "" : searchField.getText();
        searchField = new GuiTextField(fontRendererObj, guiLeft + SEARCH_X + 3, guiTop + SEARCH_Y + 3, SEARCH_W - 16, 10);
        searchField.setMaxStringLength(32);
        searchField.setEnableBackgroundDrawing(false);
        searchField.setTextColor(0xE6F4F3);
        searchField.setText(prevSearch);

        String prevAmt = amountField == null ? "1000" : amountField.getText();
        int mx = (width - 204) / 2;
        int my = (height - 178) / 2;
        amountField = new GuiTextField(fontRendererObj, mx + 12, my + 58, 96, 12);
        amountField.setMaxStringLength(9);
        amountField.setEnableBackgroundDrawing(false);
        amountField.setTextColor(0x88F0FF);
        amountField.setText(prevAmt);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
        if (amountField != null && orderModal && !planStep) {
            amountField.updateCursorCounter();
        }
        if (orderModal && container.clientPlanVersion != lastSeenPlanVersion) {
            lastSeenPlanVersion = container.clientPlanVersion;
            planStep = true;
            planScroll = 0;
            selectedCpuIndex = -1;
        }
    }

    // ---------- Filtering & sorting ----------

    private void rebuildVisible() {
        String q = searchField == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<FluidRow> list = new ArrayList<FluidRow>();
        int gases = 0, liquids = 0;
        for (FluidRow r : container.clientRows) {
            Fluid f = FluidRegistry.getFluid(r.fluidName);
            if (f == null) {
                continue;
            }
            boolean gas = f.isGaseous();
            if (gas) {
                gases++;
            } else {
                liquids++;
            }
            if (container.clientViewMode == PartFluidTerminalSA.VIEW_STORED && r.amount <= 0) {
                continue;
            }
            if (container.clientViewMode == PartFluidTerminalSA.VIEW_CRAFTABLE && !r.craftable) {
                continue;
            }
            if (container.clientTypeMode == PartFluidTerminalSA.TYPE_LIQUID && gas) {
                continue;
            }
            if (container.clientTypeMode == PartFluidTerminalSA.TYPE_GAS && !gas) {
                continue;
            }
            if (!q.isEmpty()) {
                String loc = f.getLocalizedName(new FluidStack(f, 1)).toLowerCase(Locale.ROOT);
                String raw = r.fluidName.toLowerCase(Locale.ROOT);
                if (!loc.contains(q) && !raw.contains(q)) {
                    continue;
                }
            }
            list.add(r);
        }
        countGases = gases;
        countLiquids = liquids;

        final int sortBy = container.clientSortBy;
        final boolean asc = container.clientSortAsc;
        Collections.sort(list, new Comparator<FluidRow>() {
            @Override
            public int compare(FluidRow a, FluidRow b) {
                int cmp;
                if (sortBy == PartFluidTerminalSA.SORT_NAME) {
                    cmp = displayName(a.fluidName).compareToIgnoreCase(displayName(b.fluidName));
                } else {
                    cmp = Long.valueOf(a.amount).compareTo(Long.valueOf(b.amount));
                    if (cmp == 0) {
                        cmp = displayName(a.fluidName).compareToIgnoreCase(displayName(b.fluidName));
                    }
                }
                return asc ? cmp : -cmp;
            }
        });

        visibleRows = list;
        int cols = container.clientCompactGrid ? GRID_COLS : CARD_COLS;
        int rows = container.clientCompactGrid ? GRID_ROWS : CARD_ROWS;
        int totalRows = (visibleRows.size() + cols - 1) / cols;
        int maxScroll = Math.max(0, totalRows - rows);
        if (listScroll > maxScroll) {
            listScroll = maxScroll;
        }
        if (listScroll < 0) {
            listScroll = 0;
        }
    }

    private FluidRow findRow(String fluidName) {
        if (fluidName == null || fluidName.isEmpty()) {
            return null;
        }
        for (FluidRow r : container.clientRows) {
            if (fluidName.equals(r.fluidName)) {
                return r;
            }
        }
        return null;
    }

    private static String displayName(String fluidName) {
        Fluid f = FluidRegistry.getFluid(fluidName);
        return f == null ? fluidName : f.getLocalizedName(new FluidStack(f, 1));
    }

    // ---------- Formatting helpers ----------

    private String formatCardAmount(long mb) {
        if (container.clientShowBuckets) {
            if (mb >= 1000000L) {
                return String.format(Locale.US, "%.2fk B", mb / 1000000.0);
            }
            if (mb >= 10000L) {
                return String.format(Locale.US, "%.1f B", mb / 1000.0);
            }
            return formatBuckets(mb);
        }
        if (mb >= 1000000000L) {
            return String.format(Locale.US, "%.2fG mB", mb / 1000000000.0);
        }
        if (mb >= 1000000L) {
            return String.format(Locale.US, "%.2fM mB", mb / 1000000.0);
        }
        if (mb >= 100000L) {
            return String.format(Locale.US, "%.1fk mB", mb / 1000.0);
        }
        return formatExactMb(mb) + " mB";
    }

    private String formatCompactCellAmount(long mb) {
        if (container.clientShowBuckets) {
            if (mb >= 1000000L) {
                return String.format(Locale.US, "%.1fkB", mb / 1000000.0);
            }
            if (mb >= 10000L) {
                return (mb / 1000L) + "B";
            }
            if (mb >= 1000L) {
                return String.format(Locale.US, "%.1fB", mb / 1000.0);
            }
            return String.format(Locale.US, "%.2fB", mb / 1000.0);
        }
        if (mb >= 1000000000L) {
            return String.format(Locale.US, "%.1fG", mb / 1000000000.0);
        }
        if (mb >= 1000000L) {
            return String.format(Locale.US, "%.1fM", mb / 1000000.0);
        }
        if (mb >= 10000L) {
            return String.format(Locale.US, "%.0fk", mb / 1000.0);
        }
        if (mb >= 1000L) {
            return String.format(Locale.US, "%.1fk", mb / 1000.0);
        }
        return mb + "";
    }

    private static String formatExactMb(long mb) {
        String s = Long.toString(Math.abs(mb));
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(s.charAt(i));
        }
        return (mb < 0 ? "-" : "") + sb.toString();
    }

    private static String formatBuckets(long mb) {
        double b = mb / 1000.0;
        if (mb % 1000L == 0) {
            return formatExactMb(mb / 1000L) + " B";
        }
        return String.format(Locale.US, "%.2f B", b);
    }

    private static String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1fM", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024L) {
            return (bytes / 1024L) + "K";
        }
        return bytes + "B";
    }

    // ---------- Main background rendering ----------

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        rebuildVisible();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        int gx = guiLeft, gy = guiTop;

        // Outer AE2 bevel frame
        GuiStyleSA.panel(gx, gy, WIN_W, WIN_H);

        // 1. Header: title + online status dot + search bar + visible/total counter
        drawHeader(gx, gy, mx, my);

        // 2. Top filter bar + CPU button
        drawFilterBar(gx, gy, mx, my);

        // 3. Left main fluid/gas cards (or compact grid)
        drawMainArea(gx, gy, mx, my);

        // 4. Right-center substance inspector
        drawInspector(gx, gy, mx, my);

        // 5. Right container I/O column
        drawContainerColumn(gx, gy, mx, my);

        // 6. Bottom-left player inventory + bottom-right controls & summary card
        drawText(LangSAAE.tr("container.inventory"), gx + 8, gy + 153, 120, GuiStyleSA.LABEL, 0.9F, false);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                GuiStyleSA.slot(gx + ContainerFluidTerminalSA.INV_X + col * 18,
                        gy + ContainerFluidTerminalSA.INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiStyleSA.slot(gx + ContainerFluidTerminalSA.INV_X + col * 18,
                    gy + ContainerFluidTerminalSA.HOTBAR_Y);
        }
        drawHelpCard(gx, gy);
    }

    private void drawHeader(int gx, int gy, int mx, int my) {
        drawText(LangSAAE.tr("saae.fterm.title"), gx + 8, gy + 6, 126, GuiStyleSA.LABEL, 0.95F, false);

        // Online / offline status dot + label
        int dotX = gx + 136, dotY = gy + 8;
        int dotCol = container.clientActive ? 0xFF39C95A : 0xFFE04848;
        drawRect(dotX, dotY, dotX + 4, dotY + 4, dotCol);
        String st = LangSAAE.tr(container.clientActive ? "saae.fterm.online" : "saae.fterm.offline");
        drawText(st, dotX + 6, gy + 6, 40, container.clientActive ? 0xFF1F7A38 : 0xFFA82828, 0.8F, false);

        // Search box
        int sx = gx + SEARCH_X, sy = gy + SEARCH_Y;
        GuiStyleSA.inset(sx, sy, SEARCH_W, SEARCH_H, GuiStyleSA.FIELD);
        if (searchField != null && searchField.isFocused()) {
            drawHollowRect(sx, sy, SEARCH_W, SEARCH_H, COL_CYAN);
        }
        if (searchField != null && !searchField.getText().isEmpty()) {
            drawText("x", sx + SEARCH_W - 9, sy + 2, 8, COL_MUTED, 0.9F, false);
        } else {
            drawRect(sx + SEARCH_W - 10, sy + 3, sx + SEARCH_W - 6, sy + 4, COL_CYAN);
            drawRect(sx + SEARCH_W - 10, sy + 7, sx + SEARCH_W - 6, sy + 8, COL_CYAN);
            drawRect(sx + SEARCH_W - 11, sy + 4, sx + SEARCH_W - 10, sy + 7, COL_CYAN);
            drawRect(sx + SEARCH_W - 6, sy + 4, sx + SEARCH_W - 5, sy + 7, COL_CYAN);
            drawRect(sx + SEARCH_W - 6, sy + 7, sx + SEARCH_W - 4, sy + 9, COL_CYAN);
        }
        if (searchField != null) {
            searchField.drawTextBox();
        }

        // Visible / total count
        String cnt = visibleRows.size() + "/" + container.clientRows.size();
        drawText(cnt, gx + 288, gy + 6, 48, GuiStyleSA.LABEL, 0.88F, true);
    }

    private void drawFilterBar(int gx, int gy, int mx, int my) {
        GuiStyleSA.inset(gx + FILTER_X, gy + FILTER_Y, FILTER_W, FILTER_H, 0xFF1B2B33);
        int by = gy + FILTER_Y + 1, bh = 14;

        String typeLbl = LangSAAE.tr("saae.fterm.type.short." + container.clientTypeMode);
        drawFilterPill(gx + F_TYPE_X, by, F_TYPE_W, bh, typeLbl,
                container.clientTypeMode != PartFluidTerminalSA.TYPE_ALL,
                !hasModal() && hit(mx, my, gx + F_TYPE_X, by, F_TYPE_W, bh),
                container.clientTypeMode == PartFluidTerminalSA.TYPE_GAS ? COL_GAS_FG : COL_CYAN);

        String viewLbl = LangSAAE.tr("saae.fterm.view.short." + container.clientViewMode);
        drawFilterPill(gx + F_VIEW_X, by, F_VIEW_W, bh, viewLbl,
                container.clientViewMode != PartFluidTerminalSA.VIEW_ALL,
                !hasModal() && hit(mx, my, gx + F_VIEW_X, by, F_VIEW_W, bh),
                container.clientViewMode == PartFluidTerminalSA.VIEW_CRAFTABLE ? COL_GOLD : COL_CYAN);

        String sortLbl = LangSAAE.tr(container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT
                ? "saae.fterm.sort.short.amount" : "saae.fterm.sort.short.name");
        drawFilterPill(gx + F_SORT_X, by, F_SORT_W, bh, sortLbl,
                false, !hasModal() && hit(mx, my, gx + F_SORT_X, by, F_SORT_W, bh), COL_CYAN);

        drawFilterPill(gx + F_DIR_X, by, F_DIR_W, bh, "",
                false, !hasModal() && hit(mx, my, gx + F_DIR_X, by, F_DIR_W, bh), COL_CYAN);
        drawSmallArrow(gx + F_DIR_X + 4, by + 3, !container.clientSortAsc, COL_CYAN);

        String unitLbl = LangSAAE.tr(container.clientShowBuckets ? "saae.fterm.unit.b" : "saae.fterm.unit.mb");
        drawFilterPill(gx + F_UNIT_X, by, F_UNIT_W, bh, unitLbl,
                container.clientShowBuckets, !hasModal() && hit(mx, my, gx + F_UNIT_X, by, F_UNIT_W, bh), COL_GOLD);

        String modeLbl = LangSAAE.tr(container.clientCompactGrid ? "saae.fterm.layout.grid" : "saae.fterm.layout.cards");
        drawFilterPill(gx + F_MODE_X, by, F_MODE_W, bh, modeLbl,
                false, !hasModal() && hit(mx, my, gx + F_MODE_X, by, F_MODE_W, bh), COL_CYAN);

        // CPU button on right
        int cx = gx + CPU_BTN_X, cy = gy + CPU_BTN_Y;
        boolean cpuHov = !hasModal() && hit(mx, my, cx, cy, CPU_BTN_W, CPU_BTN_H);
        int cpuAccent = container.clientTotalCpus == 0 ? COL_MUTED
                : (container.clientFreeCpus > 0 ? COL_GREEN : COL_GOLD);
        drawRect(cx, cy, cx + CPU_BTN_W, cy + CPU_BTN_H, cpuHov ? 0xFF284854 : 0xFF1A2C34);
        drawHollowRect(cx, cy, CPU_BTN_W, CPU_BTN_H, cpuHov ? COL_CYAN : 0xFF3E6470);
        String cpuTxt = "CPU " + container.clientFreeCpus + "/" + container.clientTotalCpus;
        drawText(cpuTxt, cx + 2, cy + 4, CPU_BTN_W - 4, cpuAccent, 0.78F, true);
    }

    private void drawFilterPill(int x, int y, int w, int h, String label, boolean active, boolean hover, int accent) {
        int bg = active ? (hover ? 0xFF1F4B58 : 0xFF153844) : (hover ? 0xFF223944 : 0xFF101C24);
        int border = active ? accent : (hover ? COL_CYAN : 0xFF325460);
        drawRect(x, y, x + w, y + h, bg);
        drawHollowRect(x, y, w, h, border);
        drawText(label, x + 2, y + 3, w - 4, active ? accent : COL_WHITE, 0.78F, true);
    }

    private void drawMainArea(int gx, int gy, int mx, int my) {
        GuiStyleSA.field(gx + LIST_X, gy + LIST_Y, LIST_W, LIST_H);
        if (!container.clientActive) {
            drawText(LangSAAE.tr("saae.gui.offline"), gx + LIST_X + 6, gy + LIST_Y + 48, LIST_W - 12, COL_RED, 0.9F, true);
            return;
        }

        int cols = container.clientCompactGrid ? GRID_COLS : CARD_COLS;
        int rows = container.clientCompactGrid ? GRID_ROWS : CARD_ROWS;
        int totalRows = (visibleRows.size() + cols - 1) / cols;
        GuiStyleSA.scrollbar(gx + SCROLL_X, gy + SCROLL_Y, SCROLL_H, rows, Math.max(rows, totalRows), listScroll);

        if (visibleRows.isEmpty()) {
            drawText(LangSAAE.tr("saae.fterm.empty"), gx + LIST_X + 8, gy + LIST_Y + 48, LIST_W - 18, COL_MUTED, 0.88F, true);
            return;
        }

        if (container.clientCompactGrid) {
            drawCompactGrid(gx, gy, mx, my);
        } else {
            drawDetailedCards(gx, gy, mx, my);
        }
    }

    private void drawDetailedCards(int gx, int gy, int mx, int my) {
        int start = listScroll * CARD_COLS;
        for (int r = 0; r < CARD_ROWS; r++) {
            for (int c = 0; c < CARD_COLS; c++) {
                int idx = start + r * CARD_COLS + c;
                if (idx >= visibleRows.size()) {
                    continue;
                }
                FluidRow fr = visibleRows.get(idx);
                Fluid f = FluidRegistry.getFluid(fr.fluidName);
                boolean gas = f != null && f.isGaseous();
                boolean selected = fr.fluidName.equals(container.clientSelected);
                int cx = gx + CARD_X0 + c * (CARD_W + CARD_GAP);
                int cy = gy + CARD_Y0 + r * (CARD_H + CARD_GAP);
                boolean hov = !hasModal() && hit(mx, my, cx, cy, CARD_W, CARD_H);

                int bg = selected ? 0xFF194250 : (hov ? 0xFF17313D : 0xFF11212A);
                int border = selected ? COL_CYAN : (hov ? 0xFF4C8EA0 : 0xFF254450);
                drawRect(cx, cy, cx + CARD_W, cy + CARD_H, bg);
                drawHollowRect(cx, cy, CARD_W, CARD_H, border);

                // Active crafting indicator stripe on left edge
                if (fr.crafting > 0) {
                    drawRect(cx + 1, cy + 1, cx + 3, cy + CARD_H - 1, COL_GREEN);
                }

                // Fluid icon in framed box
                int ix = cx + 4, iy = cy + 5;
                drawRect(ix - 1, iy - 1, ix + 15, iy + 15, 0xFF0A141A);
                if (f != null) {
                    GuiStyleSA.fluid(mc, f, ix, iy, 14, 14);
                }
                drawHollowRect(ix - 1, iy - 1, 16, 16, selected ? COL_CYAN : 0xFF2D5360);

                // Substance name (top row)
                drawText(displayName(fr.fluidName), cx + 22, cy + 3, 42, COL_WHITE, 0.78F, false);

                // Gas / Liquid pill badge (top-right)
                int bx = cx + CARD_W - 21, by = cy + 2, bw = 19, bh = 9;
                drawRect(bx, by, bx + bw, by + bh, gas ? COL_GAS_BG : COL_LIQ_BG);
                drawText(LangSAAE.tr(gas ? "saae.fterm.badge.gas" : "saae.fterm.badge.liquid"),
                        bx + 1, by + 1, bw - 2, gas ? COL_GAS_FG : COL_LIQ_FG, 0.62F, true);

                // Bottom row: volume + craft badge
                if (fr.amount <= 0 && fr.craftable) {
                    drawText(LangSAAE.tr("saae.fterm.craft.badge"), cx + 22, cy + 14, 60, COL_GOLD, 0.78F, false);
                } else {
                    int amtRoom = fr.craftable ? 44 : 60;
                    drawText(formatCardAmount(fr.amount), cx + 22, cy + 14, amtRoom, COL_CYAN, 0.75F, false);
                    if (fr.craftable) {
                        int kx = cx + CARD_W - 19, ky = cy + 14;
                        drawText("+" + LangSAAE.tr("saae.fterm.craft.tiny"), kx, ky, 17, COL_GOLD, 0.62F, true);
                    }
                }
            }
        }
    }

    private void drawCompactGrid(int gx, int gy, int mx, int my) {
        int start = listScroll * GRID_COLS;
        for (int r = 0; r < GRID_ROWS; r++) {
            for (int c = 0; c < GRID_COLS; c++) {
                int idx = start + r * GRID_COLS + c;
                int cx = gx + GRID_X0 + c * CELL_W;
                int cy = gy + GRID_Y0 + r * CELL_H;
                drawRect(cx + 1, cy + 1, cx + CELL_W - 1, cy + CELL_H - 1, 0x401D343E);
                if (idx >= visibleRows.size()) {
                    continue;
                }
                FluidRow fr = visibleRows.get(idx);
                Fluid f = FluidRegistry.getFluid(fr.fluidName);
                boolean selected = fr.fluidName.equals(container.clientSelected);
                boolean hov = !hasModal() && hit(mx, my, cx, cy, CELL_W, CELL_H);

                if (selected) {
                    drawRect(cx, cy, cx + CELL_W, cy + CELL_H, GuiStyleSA.PICKED);
                    drawHollowRect(cx, cy, CELL_W, CELL_H, COL_CYAN);
                } else if (hov) {
                    drawRect(cx + 1, cy + 1, cx + CELL_W - 1, cy + CELL_H - 1, GuiStyleSA.HOVER);
                }

                if (f != null) {
                    GuiStyleSA.fluid(mc, f, cx + 2, cy + 2, 15, 12);
                }
                if (fr.craftable) {
                    drawRect(cx + CELL_W - 6, cy + 1, cx + CELL_W - 1, cy + 6, 0xCC101820);
                    drawRect(cx + CELL_W - 4, cy + 2, cx + CELL_W - 3, cy + 5, COL_GOLD);
                    drawRect(cx + CELL_W - 5, cy + 3, cx + CELL_W - 2, cy + 4, COL_GOLD);
                }
                if (fr.crafting > 0) {
                    drawRect(cx + 1, cy + 1, cx + 4, cy + 4, COL_GREEN);
                }

                drawRect(cx + 1, cy + CELL_H - 7, cx + CELL_W - 1, cy + CELL_H - 1, 0xCC0A1218);
                String lbl = (fr.amount <= 0 && fr.craftable)
                        ? LangSAAE.tr("saae.fterm.craft.short") : formatCompactCellAmount(fr.amount);
                drawText(lbl, cx + 1, cy + CELL_H - 6, CELL_W - 2,
                        (fr.amount <= 0 && fr.craftable) ? COL_GOLD : COL_WHITE, 0.58F, true);
            }
        }
    }

    private void drawInspector(int gx, int gy, int mx, int my) {
        int ix = gx + INSP_X, iy = gy + INSP_Y;
        GuiStyleSA.field(ix, iy, INSP_W, INSP_H);

        FluidRow sel = findRow(container.clientSelected);
        if (!container.clientActive || sel == null) {
            drawText(LangSAAE.tr("saae.fterm.hint.select"), ix + 5, iy + 48, INSP_W - 10, COL_MUTED, 0.8F, true);
            return;
        }

        Fluid f = FluidRegistry.getFluid(sel.fluidName);
        boolean gas = f != null && f.isGaseous();

        // Large 24x24 icon frame
        int picX = ix + (INSP_W - 24) / 2, picY = iy + 4;
        drawRect(picX - 2, picY - 2, picX + 26, picY + 26, 0xFF0A141A);
        if (f != null) {
            GuiStyleSA.fluid(mc, f, picX, picY, 24, 24);
        }
        drawHollowRect(picX - 2, picY - 2, 28, 28, COL_CYAN);

        // Name + type
        String kind = LangSAAE.tr(gas ? "saae.fterm.kind.gas" : "saae.fterm.kind.liquid");
        drawText(displayName(sel.fluidName), ix + 4, iy + 32, INSP_W - 8, COL_WHITE, 0.86F, true);
        drawText("(" + kind + ")", ix + 4, iy + 41, INSP_W - 8, gas ? COL_GAS_FG : COL_LIQ_FG, 0.72F, true);

        // Divider
        drawRect(ix + 5, iy + 51, ix + INSP_W - 5, iy + 52, 0xFF244450);

        // Exact volume in mB and Buckets
        drawText(LangSAAE.tr("saae.fterm.insp.me") + " " + formatExactMb(sel.amount) + " mB",
                ix + 4, iy + 55, INSP_W - 8, COL_WHITE, 0.74F, false);
        drawText(LangSAAE.tr("saae.fterm.insp.buckets") + " " + formatBuckets(sel.amount),
                ix + 4, iy + 65, INSP_W - 8, COL_GOLD, 0.74F, false);

        // Autocraft / active crafting status
        if (sel.crafting > 0) {
            drawText(LangSAAE.tr("saae.fterm.insp.working", formatCompactCellAmount(sel.crafting)),
                    ix + 4, iy + 75, INSP_W - 8, COL_GREEN, 0.72F, false);
        } else if (sel.craftable) {
            drawText(LangSAAE.tr("saae.fterm.insp.craft.yes"),
                    ix + 4, iy + 75, INSP_W - 8, COL_GREEN, 0.72F, false);
        } else {
            drawText(LangSAAE.tr("saae.fterm.insp.craft.no"),
                    ix + 4, iy + 75, INSP_W - 8, COL_MUTED, 0.72F, false);
        }

        // Order button at bottom of inspector (clear gap below status line)
        int bx = gx + ORDER_BTN_X, by = gy + ORDER_BTN_Y;
        boolean canOrder = sel.craftable;
        boolean hov = canOrder && !hasModal() && hit(mx, my, bx, by, ORDER_BTN_W, ORDER_BTN_H);
        int bg = canOrder ? (hov ? 0xFF1F5464 : COL_CYAN_DARK) : 0xFF162026;
        int border = canOrder ? (hov ? COL_GOLD : COL_CYAN) : 0xFF2B3A42;
        drawRect(bx, by, bx + ORDER_BTN_W, by + ORDER_BTN_H, bg);
        drawHollowRect(bx, by, ORDER_BTN_W, ORDER_BTN_H, border);
        drawText(LangSAAE.tr("saae.fterm.order"), bx + 2, by + 4, ORDER_BTN_W - 4,
                canOrder ? (hov ? COL_GOLD : COL_WHITE) : 0xFF5C6C74, 0.86F, true);
    }

    private void drawContainerColumn(int gx, int gy, int mx, int my) {
        int cx = gx + IO_X, cy = gy + IO_Y;
        drawText(LangSAAE.tr("saae.fterm.containers"), cx, cy + 2, IO_W, GuiStyleSA.LABEL, 0.82F, true);

        // Input & output slots
        GuiStyleSA.slot(gx + ContainerFluidTerminalSA.SLOT_IN_X, gy + ContainerFluidTerminalSA.SLOT_IN_Y);
        GuiStyleSA.slot(gx + ContainerFluidTerminalSA.SLOT_OUT_X, gy + ContainerFluidTerminalSA.SLOT_OUT_Y);

        // Small arrows above and below mode button
        int ax = gx + ContainerFluidTerminalSA.SLOT_IN_X + 7;
        int arrowCol = container.clientFillMode ? 0xFF287C90 : 0xFFB07828;
        drawRect(ax, gy + 74, ax + 2, gy + 80, arrowCol);
        drawRect(ax, gy + 101, ax + 2, gy + 107, arrowCol);

        // Mode toggle button: high-contrast "Залить" / "Слить" + pixel arrow
        int bx = gx + MODE_BTN_X, by = gy + MODE_BTN_Y;
        boolean hov = !hasModal() && hit(mx, my, bx, by, MODE_BTN_W, MODE_BTN_H);
        int accent = container.clientFillMode ? COL_CYAN : COL_GOLD;
        int bg = container.clientFillMode
                ? (hov ? 0xFF246678 : 0xFF184D5C)
                : (hov ? 0xFF6B4C1D : 0xFF4F3815);
        drawRect(bx, by, bx + MODE_BTN_W, by + MODE_BTN_H, bg);
        drawHollowRect(bx, by, MODE_BTN_W, MODE_BTN_H, accent);
        String lbl = LangSAAE.tr(container.clientFillMode ? "saae.fterm.btn.fill" : "saae.fterm.btn.drain");
        drawText(lbl, bx + 2, by + 4, MODE_BTN_W - 11, COL_WHITE, 0.74F, true);
        drawSmallArrow(bx + MODE_BTN_W - 9, by + 5, container.clientFillMode, accent);

        // Small tank/bucket readout below output slot
        ItemStack out = container.getSlot(1).getStack();
        ItemStack in = container.getSlot(0).getStack();
        ItemStack inspect = out != null ? out : in;
        if (inspect != null) {
            FluidStack fs = FluidContainerHelperSA.containedFluid(inspect);
            String txt = fs == null ? LangSAAE.tr("saae.fterm.slot.empty") : formatCompactCellAmount(fs.amount);
            drawText(txt, cx, gy + 131, IO_W, GuiStyleSA.LABEL, 0.72F, true);
        }
    }

    private void drawHelpCard(int gx, int gy) {
        int hx = gx + HELP_X, hy = gy + HELP_Y;
        GuiStyleSA.field(hx, hy, HELP_W, HELP_H);

        // Header or live status message
        if (container.clientStatusMsg != null && !container.clientStatusMsg.isEmpty()) {
            drawText(container.clientStatusMsg, hx + 5, hy + 4, HELP_W - 10, COL_GREEN, 0.78F, false);
        } else {
            String sum = LangSAAE.tr("saae.fterm.summary",
                    Integer.valueOf(container.clientRows.size()),
                    Integer.valueOf(countGases),
                    Integer.valueOf(countLiquids));
            drawText(sum, hx + 5, hy + 4, HELP_W - 10, COL_CYAN, 0.78F, false);
        }
        drawRect(hx + 4, hy + 15, hx + HELP_W - 4, hy + 16, 0xFF244450);

        drawText(LangSAAE.tr("saae.fterm.help.title"), hx + 5, hy + 19, HELP_W - 10, COL_WHITE, 0.78F, false);
        drawText(LangSAAE.tr("saae.fterm.help.1"), hx + 5, hy + 30, HELP_W - 10, COL_MUTED, 0.72F, false);
        drawText(LangSAAE.tr("saae.fterm.help.2"), hx + 5, hy + 41, HELP_W - 10, COL_MUTED, 0.72F, false);
        drawText(LangSAAE.tr("saae.fterm.help.3"), hx + 5, hy + 52, HELP_W - 10, COL_MUTED, 0.72F, false);
        drawText(LangSAAE.tr("saae.fterm.help.4"), hx + 5, hy + 63, HELP_W - 10, COL_MUTED, 0.72F, false);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        // Rendered in drawScreen so modals cleanly sit above all items & slots.
    }

    @Override
    protected void renderToolTip(ItemStack stack, int x, int y) {
        // Never allow inventory/slot tooltips to leak over an active modal dialog.
        if (hasModal()) {
            return;
        }
        super.renderToolTip(stack, x, y);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        if (hasModal()) {
            // Suppress background slot hover highlight and item tooltips while modal is active.
            super.drawScreen(-10000, -10000, partial);
            if (orderModal) {
                drawOrderModal(mx, my);
            } else if (cpuModal) {
                drawCpuModal(mx, my);
            }
            return;
        }
        super.drawScreen(mx, my, partial);
        drawHoverTooltips(mx, my);
    }

    // ---------- Hover tooltips (main screen) ----------

    private void drawHoverTooltips(int mx, int my) {
        int gx = guiLeft, gy = guiTop;
        int by = gy + FILTER_Y + 1, bh = 14;

        if (hit(mx, my, gx + F_TYPE_X, by, F_TYPE_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.type"), "\u00a77" + LangSAAE.tr("saae.fterm.type." + container.clientTypeMode));
            return;
        }
        if (hit(mx, my, gx + F_VIEW_X, by, F_VIEW_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.view"), "\u00a77" + LangSAAE.tr("saae.fterm.view." + container.clientViewMode));
            return;
        }
        if (hit(mx, my, gx + F_SORT_X, by, F_SORT_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.sort"),
                    "\u00a77" + LangSAAE.tr(container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT
                            ? "saae.fterm.sort.amount" : "saae.fterm.sort.name"));
            return;
        }
        if (hit(mx, my, gx + F_DIR_X, by, F_DIR_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.dir"),
                    "\u00a77" + LangSAAE.tr(container.clientSortAsc ? "saae.fterm.dir.asc" : "saae.fterm.dir.desc"));
            return;
        }
        if (hit(mx, my, gx + F_UNIT_X, by, F_UNIT_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.units"),
                    "\u00a77" + LangSAAE.tr(container.clientShowBuckets ? "saae.fterm.units.buckets" : "saae.fterm.units.mb"));
            return;
        }
        if (hit(mx, my, gx + F_MODE_X, by, F_MODE_W, bh)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.layout"),
                    "\u00a77" + LangSAAE.tr(container.clientCompactGrid ? "saae.fterm.layout.grid" : "saae.fterm.layout.cards"));
            return;
        }
        if (hit(mx, my, gx + CPU_BTN_X, gy + CPU_BTN_Y, CPU_BTN_W, CPU_BTN_H)) {
            showTip(mx, my, LangSAAE.tr("saae.fterm.tip.cpus"),
                    "\u00a77" + container.clientFreeCpus + " / " + container.clientTotalCpus);
            return;
        }
        if (hit(mx, my, gx + MODE_BTN_X, gy + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            showTip(mx, my, LangSAAE.tr(container.clientFillMode ? "saae.fterm.mode.fill" : "saae.fterm.mode.drain"),
                    "\u00a77" + LangSAAE.tr("saae.fterm.mode.hint"));
            return;
        }

        FluidRow hov = fluidAt(mx, my);
        if (hov != null) {
            Fluid f = FluidRegistry.getFluid(hov.fluidName);
            List<String> tip = new ArrayList<String>();
            String kind = LangSAAE.tr((f != null && f.isGaseous()) ? "saae.fterm.kind.gas" : "saae.fterm.kind.liquid");
            tip.add(displayName(hov.fluidName) + " \u00a78(" + kind + ")");
            tip.add("\u00a7b" + formatExactMb(hov.amount) + " mB \u00a77(" + formatBuckets(hov.amount) + ")");
            if (hov.crafting > 0) {
                tip.add("\u00a7a" + LangSAAE.tr("saae.fterm.tip.crafting", formatExactMb(hov.crafting)));
            }
            if (hov.craftable) {
                tip.add("\u00a76" + LangSAAE.tr("saae.fterm.tip.craftable"));
            }
            ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
            if (held != null && FluidContainerHelperSA.isContainer(held)) {
                tip.add("\u00a78" + LangSAAE.tr("saae.fterm.tip.held"));
            }
            drawHoveringText(tip, mx, my, fontRendererObj);
        }
    }

    private void showTip(int mx, int my, String line1, String line2) {
        List<String> tip = new ArrayList<String>(2);
        tip.add(line1);
        if (line2 != null && !line2.isEmpty()) {
            tip.add(line2);
        }
        drawHoveringText(tip, mx, my, fontRendererObj);
    }

    // ---------- Autocraft order modal ----------

    private void drawOrderModal(int mx, int my) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(0, 0, width, height, 0xBB000000);

        int mw = 204, mh = 178;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;
        GuiStyleSA.panel(x, y, mw, mh);

        drawText(LangSAAE.tr("saae.fterm.order.title"), x + 6, y + 6, mw - 12, GuiStyleSA.LABEL, 0.95F, true);

        // Header holo box
        GuiStyleSA.field(x + 8, y + 18, mw - 16, 30);
        Fluid f = FluidRegistry.getFluid(orderFluidName);
        if (f != null) {
            GuiStyleSA.fluid(mc, f, x + 13, y + 23, 20, 20);
        }
        drawHollowRect(x + 12, y + 22, 22, 22, COL_CYAN);
        String kind = LangSAAE.tr((f != null && f.isGaseous()) ? "saae.fterm.kind.gas" : "saae.fterm.kind.liquid");
        drawText(displayName(orderFluidName) + " (" + kind + ")", x + 39, y + 22, mw - 52, COL_WHITE, 0.9F, false);
        FluidRow row = findRow(orderFluidName);
        long stock = row == null ? 0L : row.amount;
        drawText(LangSAAE.tr("saae.fterm.order.stock", formatExactMb(stock)),
                x + 39, y + 34, mw - 52, COL_CYAN, 0.84F, false);

        if (!planStep) {
            drawOrderAmountStep(x, y, mw, mh, mx, my);
        } else {
            drawOrderPlanStep(x, y, mw, mh, mx, my);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private void drawOrderAmountStep(int x, int y, int mw, int mh, int mx, int my) {
        GuiStyleSA.inset(x + 8, y + 54, 102, 16, 0xFF222A30);
        if (amountField != null) {
            amountField.xPosition = x + 12;
            amountField.yPosition = y + 58;
            amountField.drawTextBox();
        }

        int mbX = x + 114, uY = y + 54, mbW = 32, bW = 48, uH = 16;
        drawModalButton(mbX, uY, mbW, uH, LangSAAE.tr("saae.fterm.unit.mb"),
                !orderInBuckets, hit(mx, my, mbX, uY, mbW, uH), COL_GOLD);
        int bX = x + 148;
        drawModalButton(bX, uY, bW, uH, LangSAAE.tr("saae.fterm.unit.b"),
                orderInBuckets, hit(mx, my, bX, uY, bW, uH), COL_GOLD);

        long mb = parsedOrderMb();
        String conv = orderInBuckets ? ("= " + formatExactMb(mb) + " mB") : ("= " + formatBuckets(mb));
        drawText(conv, x + 10, y + 73, mw - 20, GuiStyleSA.LABEL, 0.85F, false);

        long[] steps = orderInBuckets ? STEPS_B : STEPS_MB;
        int bw = 45, bh = 16, gap = 2;
        for (int i = 0; i < 4; i++) {
            int bx = x + 8 + i * (bw + gap);
            drawStepBtn(bx, y + 85, bw, bh, "+" + steps[i], hit(mx, my, bx, y + 85, bw, bh));
            drawStepBtn(bx, y + 104, bw, bh, "-" + steps[i], hit(mx, my, bx, y + 104, bw, bh));
        }

        GuiStyleSA.field(x + 8, y + 125, mw - 16, 20);
        String msg = container.clientPlanning
                ? LangSAAE.tr("saae.fterm.order.calculating")
                : LangSAAE.tr("saae.fterm.order.ready", formatExactMb(mb));
        drawText(msg, x + 13, y + 130, mw - 26, container.clientPlanning ? COL_GOLD : COL_MUTED, 0.85F, false);

        int cancelX = x + 8, okX = x + 106, botY = y + mh - 24, botW = 90, botH = 16;
        drawModalButton(cancelX, botY, botW, botH, LangSAAE.tr("saae.fterm.cancel"),
                false, hit(mx, my, cancelX, botY, botW, botH), COL_WHITE);
        boolean canCalc = mb > 0 && !container.clientPlanning;
        drawModalButton(okX, botY, botW, botH, LangSAAE.tr("saae.fterm.next"),
                canCalc, canCalc && hit(mx, my, okX, botY, botW, botH), COL_CYAN);
    }

    private void drawOrderPlanStep(int x, int y, int mw, int mh, int mx, int my) {
        MsgPlan plan = container.clientPlan;
        int cpuX = x + 8, cpuY = y + 52, cpuW = mw - 16, cpuH = 18;
        GuiStyleSA.field(cpuX, cpuY, cpuW, cpuH);
        if (hit(mx, my, cpuX, cpuY, cpuW, cpuH)) {
            drawRect(cpuX, cpuY, cpuX + cpuW, cpuY + cpuH, 0x223FC8E0);
        }

        if (plan == null || !plan.ok) {
            String err = (plan == null || plan.error == null || plan.error.isEmpty())
                    ? LangSAAE.tr("saae.fterm.err.nocraft") : plan.error;
            drawText(err, cpuX + 5, cpuY + 5, cpuW - 10, COL_RED, 0.84F, false);
            GuiStyleSA.field(x + 8, y + 74, mw - 16, 72);
            drawModalButton(x + 8, y + mh - 24, 90, 16, LangSAAE.tr("saae.fterm.back"),
                    false, hit(mx, my, x + 8, y + mh - 24, 90, 16), COL_WHITE);
            return;
        }

        drawText(formatSelectedCpuLabel(plan), cpuX + 5, cpuY + 5, cpuW - 56, COL_WHITE, 0.82F, false);
        String bytesTxt = formatBytes(plan.bytes);
        drawText(bytesTxt, cpuX + cpuW - 48, cpuY + 5, 44, COL_CYAN, 0.82F, true);

        int listX = x + 8, listY = y + 74, listW = mw - 16, listH = 72;
        GuiStyleSA.field(listX, listY, listW, listH);

        int rowsShown = 4, rowH = 16;
        int maxSc = Math.max(0, plan.items.size() - rowsShown);
        if (planScroll > maxSc) {
            planScroll = maxSc;
        }
        GuiStyleSA.scrollbar(listX + listW - 5, listY + 2, listH - 4, rowsShown, Math.max(rowsShown, plan.items.size()), planScroll);

        if (plan.items.isEmpty()) {
            drawText(LangSAAE.tr("saae.fterm.plan.direct"), listX + 5, listY + 28, listW - 14, COL_GREEN, 0.84F, false);
        } else {
            for (int i = 0; i < rowsShown; i++) {
                int idx = planScroll + i;
                if (idx >= plan.items.size()) {
                    break;
                }
                PlanRow pr = plan.items.get(idx);
                int ry = listY + 3 + i * rowH;
                if (pr.missing > 0) {
                    drawRect(listX + 2, ry, listX + listW - 7, ry + rowH - 1, 0x38FF4444);
                }
                if (pr.isFluid) {
                    Fluid pf = FluidRegistry.getFluid(pr.fluidName);
                    if (pf != null) {
                        GuiStyleSA.fluid(mc, pf, listX + 4, ry + 1, 12, 12);
                    }
                } else if (pr.iconStack != null) {
                    drawMiniItem(pr.iconStack, listX + 3, ry + 1);
                }
                drawText(pr.label, listX + 18, ry + 3, 92, pr.missing > 0 ? COL_RED : COL_WHITE, 0.78F, false);

                String stat;
                int scol;
                if (pr.missing > 0) {
                    stat = LangSAAE.tr("saae.fterm.plan.miss", formatPlanCount(pr.missing, pr.isFluid));
                    scol = COL_RED;
                } else if (pr.toCraft > 0) {
                    stat = LangSAAE.tr("saae.fterm.plan.craft", formatPlanCount(pr.toCraft, pr.isFluid));
                    scol = COL_GOLD;
                } else {
                    stat = formatPlanCount(pr.present, pr.isFluid);
                    scol = COL_GREEN;
                }
                drawText(stat, listX + listW - 72, ry + 3, 62, scol, 0.76F, true);
            }
        }

        int backX = x + 8, startX = x + 106, botY = y + mh - 24, botW = 90, botH = 16;
        drawModalButton(backX, botY, botW, botH, LangSAAE.tr("saae.fterm.back"),
                false, hit(mx, my, backX, botY, botW, botH), COL_WHITE);
        boolean canStart = !plan.simulation && hasEligibleCpu(plan);
        String startLabel = plan.simulation
                ? LangSAAE.tr("saae.fterm.plan.short")
                : (hasEligibleCpu(plan) ? LangSAAE.tr("saae.fterm.start") : LangSAAE.tr("saae.fterm.plan.nocpu"));
        drawModalButton(startX, botY, botW, botH, startLabel,
                canStart, canStart && hit(mx, my, startX, botY, botW, botH), canStart ? COL_CYAN : COL_RED);
    }

    private String formatSelectedCpuLabel(MsgPlan plan) {
        if (selectedCpuIndex >= 0 && selectedCpuIndex < plan.cpus.size()) {
            CpuRow c = plan.cpus.get(selectedCpuIndex);
            return LangSAAE.tr("saae.fterm.cpu.pick", c.name + " (" + formatBytes(c.storage) + ")");
        }
        CpuRow best = bestAutoCpu(plan);
        if (best != null) {
            return LangSAAE.tr("saae.fterm.cpu.auto", formatBytes(best.storage));
        }
        return LangSAAE.tr("saae.fterm.cpu.none");
    }

    private CpuRow bestAutoCpu(MsgPlan plan) {
        if (plan == null) {
            return null;
        }
        for (CpuRow c : plan.cpus) {
            if (!c.busy && c.storage >= plan.bytes) {
                return c;
            }
        }
        return null;
    }

    private boolean hasEligibleCpu(MsgPlan plan) {
        if (plan == null) {
            return false;
        }
        if (selectedCpuIndex >= 0 && selectedCpuIndex < plan.cpus.size()) {
            CpuRow c = plan.cpus.get(selectedCpuIndex);
            return !c.busy && c.storage >= plan.bytes;
        }
        return bestAutoCpu(plan) != null;
    }

    private static String formatPlanCount(long n, boolean isFluid) {
        return isFluid ? ContainerFluidTerminalSA.formatCompactMb(n) : Long.toString(n);
    }

    // ---------- CPU list modal ----------

    private void drawCpuModal(int mx, int my) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(0, 0, width, height, 0xBB000000);

        int mw = 216, mh = 154;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;
        GuiStyleSA.panel(x, y, mw, mh);

        drawText(LangSAAE.tr("saae.fterm.cpus.title"), x + 6, y + 6, mw - 12, GuiStyleSA.LABEL, 0.95F, true);

        int lx = x + 8, ly = y + 20, lw = mw - 16, lh = 102;
        GuiStyleSA.field(lx, ly, lw, lh);

        List<CpuRow> cpus = container.clientCpus;
        int shown = 4, rowH = 24;
        int maxSc = Math.max(0, cpus.size() - shown);
        if (cpuScroll > maxSc) {
            cpuScroll = maxSc;
        }
        GuiStyleSA.scrollbar(lx + lw - 5, ly + 2, lh - 4, shown, Math.max(shown, cpus.size()), cpuScroll);

        if (cpus.isEmpty()) {
            drawText(LangSAAE.tr("saae.fterm.cpus.empty"), lx + 6, ly + 44, lw - 16, COL_MUTED, 0.85F, true);
        } else {
            for (int i = 0; i < shown; i++) {
                int idx = cpuScroll + i;
                if (idx >= cpus.size()) {
                    break;
                }
                CpuRow c = cpus.get(idx);
                int ry = ly + 3 + i * rowH;
                drawRect(lx + 2, ry, lx + lw - 7, ry + rowH - 2, 0x351B3540);
                String hdr = c.name + "  [" + formatBytes(c.storage) + ", +" + c.coProcessors + "]";
                drawText(hdr, lx + 5, ry + 2, lw - 20, COL_WHITE, 0.82F, false);
                String st = c.busy ? c.taskSummary : LangSAAE.tr("saae.fterm.cpu.idle");
                drawText(st, lx + 5, ry + 12, lw - 20, c.busy ? COL_GOLD : COL_GREEN, 0.78F, false);
            }
        }

        int bx = x + (mw - 84) / 2, by = y + mh - 24;
        drawModalButton(bx, by, 84, 16, LangSAAE.tr("saae.fterm.close"),
                false, hit(mx, my, bx, by, 84, 16), COL_CYAN);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    // ---------- Input handling ----------

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        if (orderModal) {
            handleOrderModalClick(mx, my, button);
            return;
        }
        if (cpuModal) {
            int mw = 216, mh = 154;
            int x = (width - mw) / 2, y = (height - mh) / 2;
            if (hit(mx, my, x + (mw - 84) / 2, y + mh - 24, 84, 16) || !hit(mx, my, x, y, mw, mh)) {
                cpuModal = false;
            }
            return;
        }

        int gx = guiLeft, gy = guiTop;

        // Search box click
        int sx = gx + SEARCH_X, sy = gy + SEARCH_Y;
        if (hit(mx, my, sx, sy, SEARCH_W, SEARCH_H)) {
            if (button == 1 || (searchField != null && !searchField.getText().isEmpty() && mx >= sx + SEARCH_W - 12)) {
                if (searchField != null) {
                    searchField.setText("");
                    searchField.setFocused(true);
                }
                listScroll = 0;
                return;
            }
            if (searchField != null) {
                searchField.mouseClicked(mx, my, button);
            }
            return;
        } else if (searchField != null) {
            searchField.setFocused(false);
        }

        // Top filter bar buttons
        int by = gy + FILTER_Y + 1, bh = 14;
        if (hit(mx, my, gx + F_TYPE_X, by, F_TYPE_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_TYPE_MODE, (container.clientTypeMode + 1) % 3);
            listScroll = 0;
            return;
        }
        if (hit(mx, my, gx + F_VIEW_X, by, F_VIEW_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_VIEW_MODE, (container.clientViewMode + 1) % 3);
            listScroll = 0;
            return;
        }
        if (hit(mx, my, gx + F_SORT_X, by, F_SORT_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_SORT_BY,
                    container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT ? 1 : 0);
            return;
        }
        if (hit(mx, my, gx + F_DIR_X, by, F_DIR_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_SORT_ASC, container.clientSortAsc ? 0 : 1);
            return;
        }
        if (hit(mx, my, gx + F_UNIT_X, by, F_UNIT_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_SHOW_BUCKETS, container.clientShowBuckets ? 0 : 1);
            return;
        }
        if (hit(mx, my, gx + F_MODE_X, by, F_MODE_W, bh)) {
            sendSetting(FluidTerminalNetSA.SET_COMPACT_GRID, container.clientCompactGrid ? 0 : 1);
            listScroll = 0;
            return;
        }
        if (hit(mx, my, gx + CPU_BTN_X, gy + CPU_BTN_Y, CPU_BTN_W, CPU_BTN_H)) {
            cpuModal = true;
            cpuScroll = 0;
            FluidTerminalNetSA.sendToServer(new MsgAction(
                    container.windowId, FluidTerminalNetSA.ACT_REQUEST_CPUS, 0, 0L, ""));
            return;
        }

        // Container mode button
        if (hit(mx, my, gx + MODE_BTN_X, gy + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            sendSetting(FluidTerminalNetSA.SET_FILL_MODE, container.clientFillMode ? 0 : 1);
            return;
        }

        // Inspector "Order" button
        FluidRow sel = findRow(container.clientSelected);
        if (sel != null && sel.craftable && hit(mx, my, gx + ORDER_BTN_X, gy + ORDER_BTN_Y, ORDER_BTN_W, ORDER_BTN_H)) {
            openOrderModal(sel.fluidName);
            return;
        }

        // Click inside cards / grid area
        if (hit(mx, my, gx + LIST_X, gy + LIST_Y, LIST_W, LIST_H)) {
            FluidRow clicked = fluidAt(mx, my);
            ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
            if (held != null && FluidContainerHelperSA.isContainer(held)) {
                String fn = clicked == null ? "" : clicked.fluidName;
                FluidTerminalNetSA.sendToServer(new MsgAction(
                        container.windowId, FluidTerminalNetSA.ACT_CLICK_GRID, button, 0L, fn));
                return;
            }
            if (clicked != null) {
                if (!clicked.fluidName.equals(container.clientSelected)) {
                    container.clientSelected = clicked.fluidName;
                    FluidTerminalNetSA.sendToServer(new MsgAction(
                            container.windowId, FluidTerminalNetSA.ACT_SELECT, 0, 0L, clicked.fluidName));
                }
                long now = System.currentTimeMillis();
                boolean dbl = clicked.fluidName.equals(lastClickFluid) && (now - lastClickTime) < 350L;
                lastClickFluid = clicked.fluidName;
                lastClickTime = now;
                if (clicked.craftable && (button == 2 || isShiftKeyDown() || dbl || clicked.amount <= 0)) {
                    openOrderModal(clicked.fluidName);
                }
            }
            return;
        }

        super.mouseClicked(mx, my, button);
    }

    private void sendSetting(int id, int value) {
        FluidTerminalNetSA.sendToServer(new MsgAction(
                container.windowId, FluidTerminalNetSA.ACT_SETTING, id, value, ""));
    }

    private void openOrderModal(String fluidName) {
        orderModal = true;
        orderFluidName = fluidName;
        orderInBuckets = false; // Default to mB
        planStep = false;
        selectedCpuIndex = -1;
        container.clientPlanning = false;
        container.clientPlan = null;
        lastSeenPlanVersion = container.clientPlanVersion;
        if (amountField != null) {
            amountField.setText("1000");
            amountField.setFocused(true);
        }
    }

    private void closeOrderModal() {
        orderModal = false;
        planStep = false;
        container.clientPlanning = false;
        FluidTerminalNetSA.sendToServer(new MsgAction(
                container.windowId, FluidTerminalNetSA.ACT_CANCEL_PLAN, 0, 0L, ""));
    }

    private void handleOrderModalClick(int mx, int my, int button) {
        int mw = 204, mh = 178;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;

        if (!planStep) {
            if (amountField != null) {
                amountField.mouseClicked(mx, my, button);
            }
            if (hit(mx, my, x + 114, y + 54, 32, 16) && orderInBuckets) {
                long mb = parsedOrderMb();
                orderInBuckets = false;
                setAmountField(Math.max(1L, mb));
                return;
            }
            if (hit(mx, my, x + 148, y + 54, 48, 16) && !orderInBuckets) {
                long mb = parsedOrderMb();
                orderInBuckets = true;
                setAmountField(Math.max(1L, (mb + 999L) / 1000L));
                return;
            }
            long[] steps = orderInBuckets ? STEPS_B : STEPS_MB;
            int bw = 45, bh = 16, gap = 2;
            for (int i = 0; i < 4; i++) {
                int bx = x + 8 + i * (bw + gap);
                if (hit(mx, my, bx, y + 85, bw, bh)) {
                    adjustAmount(steps[i]);
                    return;
                }
                if (hit(mx, my, bx, y + 104, bw, bh)) {
                    adjustAmount(-steps[i]);
                    return;
                }
            }
            int botY = y + mh - 24;
            if (hit(mx, my, x + 8, botY, 90, 16)) {
                closeOrderModal();
                return;
            }
            if (hit(mx, my, x + 106, botY, 90, 16)) {
                requestPlan();
            }
        } else {
            MsgPlan plan = container.clientPlan;
            if (plan != null && plan.ok && hit(mx, my, x + 8, y + 52, mw - 16, 18)) {
                cycleCpu(plan);
                return;
            }
            int botY = y + mh - 24;
            if (hit(mx, my, x + 8, botY, 90, 16)) {
                planStep = false;
                container.clientPlanning = false;
                if (amountField != null) {
                    amountField.setFocused(true);
                }
                return;
            }
            if (plan != null && plan.ok && !plan.simulation && hasEligibleCpu(plan)
                    && hit(mx, my, x + 106, botY, 90, 16)) {
                FluidTerminalNetSA.sendToServer(new MsgAction(
                        container.windowId, FluidTerminalNetSA.ACT_SUBMIT, selectedCpuIndex, 0L, orderFluidName));
                orderModal = false;
                planStep = false;
            }
        }
    }

    private void cycleCpu(MsgPlan plan) {
        if (plan.cpus.isEmpty()) {
            selectedCpuIndex = -1;
            return;
        }
        int n = plan.cpus.size();
        for (int tries = 0; tries <= n; tries++) {
            selectedCpuIndex++;
            if (selectedCpuIndex >= n) {
                selectedCpuIndex = -1;
                return;
            }
            CpuRow c = plan.cpus.get(selectedCpuIndex);
            if (!c.busy && c.storage >= plan.bytes) {
                return;
            }
        }
        selectedCpuIndex = -1;
    }

    private void requestPlan() {
        long mb = parsedOrderMb();
        if (mb <= 0 || container.clientPlanning) {
            return;
        }
        container.clientPlanning = true;
        FluidTerminalNetSA.sendToServer(new MsgAction(
                container.windowId, FluidTerminalNetSA.ACT_PLAN, 0, mb, orderFluidName));
    }

    private long parsedRawAmount() {
        if (amountField == null) {
            return 0L;
        }
        String t = amountField.getText().trim();
        if (t.isEmpty()) {
            return 0L;
        }
        try {
            return Math.max(0L, Long.parseLong(t));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private long parsedOrderMb() {
        long raw = parsedRawAmount();
        long mb = orderInBuckets ? raw * 1000L : raw;
        return Math.min(mb, 100000000L);
    }

    private void adjustAmount(long delta) {
        long cur = parsedRawAmount();
        long max = orderInBuckets ? 100000L : 100000000L;
        setAmountField(Math.max(1L, Math.min(max, cur + delta)));
    }

    private void setAmountField(long val) {
        if (amountField != null) {
            amountField.setText(Long.toString(val));
        }
    }

    @Override
    protected void keyTyped(char ch, int code) {
        if (orderModal) {
            if (code == Keyboard.KEY_ESCAPE) {
                if (planStep) {
                    planStep = false;
                } else {
                    closeOrderModal();
                }
                return;
            }
            if (!planStep) {
                if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
                    requestPlan();
                    return;
                }
                if (amountField != null && amountField.isFocused()) {
                    if (Character.isDigit(ch) || code == Keyboard.KEY_BACK || code == Keyboard.KEY_DELETE
                            || code == Keyboard.KEY_LEFT || code == Keyboard.KEY_RIGHT
                            || code == Keyboard.KEY_HOME || code == Keyboard.KEY_END) {
                        amountField.textboxKeyTyped(ch, code);
                    }
                    return;
                }
            } else if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
                MsgPlan plan = container.clientPlan;
                if (plan != null && plan.ok && !plan.simulation && hasEligibleCpu(plan)) {
                    FluidTerminalNetSA.sendToServer(new MsgAction(
                            container.windowId, FluidTerminalNetSA.ACT_SUBMIT, selectedCpuIndex, 0L, orderFluidName));
                    orderModal = false;
                    planStep = false;
                }
                return;
            }
            return;
        }

        if (cpuModal) {
            if (code == Keyboard.KEY_ESCAPE) {
                cpuModal = false;
            }
            return;
        }

        if (searchField != null && searchField.isFocused()) {
            if (code == Keyboard.KEY_ESCAPE) {
                searchField.setFocused(false);
                return;
            }
            searchField.textboxKeyTyped(ch, code);
            listScroll = 0;
            return;
        }

        super.keyTyped(ch, code);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int step = wheel > 0 ? -1 : 1;
        if (orderModal && planStep && container.clientPlan != null) {
            int max = Math.max(0, container.clientPlan.items.size() - 4);
            planScroll = Math.max(0, Math.min(max, planScroll + step));
        } else if (cpuModal) {
            int max = Math.max(0, container.clientCpus.size() - 4);
            cpuScroll = Math.max(0, Math.min(max, cpuScroll + step));
        } else {
            int cols = container.clientCompactGrid ? GRID_COLS : CARD_COLS;
            int rows = container.clientCompactGrid ? GRID_ROWS : CARD_ROWS;
            int totalRows = (visibleRows.size() + cols - 1) / cols;
            int max = Math.max(0, totalRows - rows);
            listScroll = Math.max(0, Math.min(max, listScroll + step));
        }
    }

    // ---------- Hit-testing & drawing helpers ----------

    private boolean hasModal() {
        return orderModal || cpuModal;
    }

    private FluidRow fluidAt(int mx, int my) {
        int gx = guiLeft, gy = guiTop;
        if (container.clientCompactGrid) {
            int rx = mx - (gx + GRID_X0);
            int ry = my - (gy + GRID_Y0);
            if (rx < 0 || ry < 0 || rx >= GRID_COLS * CELL_W || ry >= GRID_ROWS * CELL_H) {
                return null;
            }
            int col = rx / CELL_W;
            int row = ry / CELL_H;
            int idx = (listScroll + row) * GRID_COLS + col;
            return (idx >= 0 && idx < visibleRows.size()) ? visibleRows.get(idx) : null;
        }
        for (int r = 0; r < CARD_ROWS; r++) {
            for (int c = 0; c < CARD_COLS; c++) {
                int idx = (listScroll + r) * CARD_COLS + c;
                if (idx >= visibleRows.size()) {
                    continue;
                }
                int cx = gx + CARD_X0 + c * (CARD_W + CARD_GAP);
                int cy = gy + CARD_Y0 + r * (CARD_H + CARD_GAP);
                if (hit(mx, my, cx, cy, CARD_W, CARD_H)) {
                    return visibleRows.get(idx);
                }
            }
        }
        return null;
    }

    private static boolean hit(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void drawHollowRect(int x, int y, int w, int h, int col) {
        drawRect(x, y, x + w, y + 1, col);
        drawRect(x, y + h - 1, x + w, y + h, col);
        drawRect(x, y, x + 1, y + h, col);
        drawRect(x + w - 1, y, x + w, y + h, col);
    }

    private void drawModalButton(int x, int y, int w, int h, String label, boolean active, boolean hover, int accent) {
        int bg = active ? (hover ? 0xFF285564 : 0xFF1F3E48) : (hover ? 0xFF848484 : 0xFF707070);
        int border = active ? accent : (hover ? 0xFFDDDDDD : 0xFF333333);
        drawRect(x, y, x + w, y + h, bg);
        drawHollowRect(x, y, w, h, border);
        drawText(label, x + 2, y + (h - 7) / 2, w - 4, active ? accent : COL_WHITE, 0.85F, true);
    }

    private void drawStepBtn(int x, int y, int w, int h, String label, boolean hover) {
        int bg = hover ? 0xFF888888 : 0xFF707070;
        drawRect(x, y, x + w, y + h, bg);
        drawHollowRect(x, y, w, h, hover ? COL_CYAN : 0xFF373737);
        drawText(label, x + 1, y + 4, w - 2, COL_WHITE, 0.8F, true);
    }

    private void drawSmallArrow(int x, int y, boolean down, int col) {
        drawRect(x + 2, y, x + 4, y + 7, col);
        if (down) {
            drawRect(x, y + 4, x + 6, y + 5, col);
            drawRect(x + 1, y + 5, x + 5, y + 6, col);
            drawRect(x + 2, y + 6, x + 4, y + 7, col);
        } else {
            drawRect(x + 2, y, x + 4, y + 1, col);
            drawRect(x + 1, y + 1, x + 5, y + 2, col);
            drawRect(x, y + 2, x + 6, y + 3, col);
        }
    }

    /** Draws crisp text using SGFont when available, clamped cleanly into `maxW`. */
    private void drawText(String s, int x, int y, int maxW, int color, float size, boolean centered) {
        if (s == null || s.isEmpty()) {
            return;
        }
        // SGFont uses the alpha byte; ensure opaque alpha for 24-bit colors like GuiStyleSA.LABEL (0x404040).
        if ((color & 0xFF000000) == 0) {
            color |= 0xFF000000;
        }
        float w = fontRendererObj.getStringWidth(s);
        boolean smooth = false;
        if (smoothFont != null) {
            try {
                smooth = ((Boolean) smoothSupports.invoke(smoothFont, s)).booleanValue();
                if (smooth) {
                    w = ((Float) smoothWidth.invoke(smoothFont, s)).floatValue();
                }
            } catch (Throwable ex) {
                smooth = false;
                smoothFont = null;
            }
        }
        float k = Math.min(size, maxW / Math.max(1F, w));
        GL11.glPushMatrix();
        GL11.glTranslatef(x + (centered ? (maxW - w * k) / 2F : 0F), y, 0F);
        GL11.glScalef(k, k, 1F);
        if (smooth) {
            try {
                smoothDraw.invoke(smoothFont, s, Float.valueOf(0F), Float.valueOf(0F), Integer.valueOf(color));
            } catch (Throwable ex) {
                smooth = false;
                smoothFont = null;
            }
        }
        if (!smooth) {
            fontRendererObj.drawString(s, 0, 0, color);
        }
        GL11.glPopMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void drawMiniItem(ItemStack stack, int x, int y) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(0.75F, 0.75F, 1F);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glPopMatrix();
    }
}
