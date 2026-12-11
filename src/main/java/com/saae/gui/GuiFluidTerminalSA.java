package com.saae.gui;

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
 * ME Fluid Terminal GUI (AE2 grey bevel frame + SiliconAge dark cyan holographic screens),
 * with sorting/filtering/search, bucket & portable tank I/O, and an integrated fluid autocraft order modal.
 */
public class GuiFluidTerminalSA extends GuiContainer {

    private static final int MAIN_W = 194, MAIN_H = 226;
    private static final int GRID_COLS = 9, GRID_ROWS = 4, CELL_W = 18, CELL_H = 20;
    private static final int GRID_X = 12, GRID_Y = 21;
    private static final int SCROLL_X = 180, SCROLL_Y = 21, SCROLL_H = 80;
    private static final int INFO_X = 8, INFO_Y = 105, INFO_W = 178, INFO_H = 24;
    private static final int ORDER_BTN_X = 130, ORDER_BTN_Y = 109, ORDER_BTN_W = 52, ORDER_BTN_H = 16;
    private static final int MODE_BTN_X = 201, MODE_BTN_Y = 48, MODE_BTN_W = 20, MODE_BTN_H = 20;
    private static final int SIDE_BTN_X = -20, SIDE_BTN_Y0 = 8, SIDE_BTN_STEP = 20, SIDE_BTN_SZ = 18;

    private static final int COL_CYAN = 0xFF3FC8E0;
    private static final int COL_CYAN_DARK = 0xFF14323A;
    private static final int COL_GOLD = 0xFFFFB348;
    private static final int COL_WHITE = 0xFFE6F4F3;
    private static final int COL_MUTED = 0xFF9EC7C3;
    private static final int COL_GREEN = 0xFF88D692;
    private static final int COL_RED = 0xFFFF6B6B;

    private static final long[] STEPS_MB = { 100L, 1000L, 10000L, 100000L };
    private static final long[] STEPS_B = { 1L, 10L, 100L, 1000L };

    private final ContainerFluidTerminalSA container;
    private GuiTextField searchField;
    private GuiTextField amountField;

    private int gridScroll;
    private List<FluidRow> visibleRows = new ArrayList<FluidRow>();

    // Modal states
    private boolean orderModal;
    private String orderFluidName = "";
    private boolean orderInBuckets; // false = mB by default
    private boolean planStep;       // false = enter amount, true = review plan & submit
    private int selectedCpuIndex = -1; // -1 = Auto
    private int planScroll;
    private int lastSeenPlanVersion;

    private boolean cpuModal;
    private int cpuScroll;

    private long lastClickTime;
    private String lastClickFluid = "";

    public GuiFluidTerminalSA(InventoryPlayer inv, PartFluidTerminalSA part) {
        super(new ContainerFluidTerminalSA(inv, part));
        this.container = (ContainerFluidTerminalSA) inventorySlots;
        this.xSize = 232;
        this.ySize = MAIN_H;
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        String prevSearch = searchField == null ? "" : searchField.getText();
        searchField = new GuiTextField(fontRendererObj, guiLeft + 114, guiTop + 6, 62, 10);
        searchField.setMaxStringLength(32);
        searchField.setEnableBackgroundDrawing(false);
        searchField.setTextColor(0xE6F4F3);
        searchField.setText(prevSearch);

        String prevAmt = amountField == null ? "1000" : amountField.getText();
        int mx = (width - 196) / 2;
        int my = (height - 176) / 2;
        amountField = new GuiTextField(fontRendererObj, mx + 12, my + 58, 92, 12);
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
        for (FluidRow r : container.clientRows) {
            Fluid f = FluidRegistry.getFluid(r.fluidName);
            if (f == null) {
                continue;
            }
            if (container.clientViewMode == PartFluidTerminalSA.VIEW_STORED && r.amount <= 0) {
                continue;
            }
            if (container.clientViewMode == PartFluidTerminalSA.VIEW_CRAFTABLE && !r.craftable) {
                continue;
            }
            boolean gas = f.isGaseous();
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
        int totalRows = (visibleRows.size() + GRID_COLS - 1) / GRID_COLS;
        int maxScroll = Math.max(0, totalRows - GRID_ROWS);
        if (gridScroll > maxScroll) {
            gridScroll = maxScroll;
        }
        if (gridScroll < 0) {
            gridScroll = 0;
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

    private String formatTileAmount(long mb) {
        if (container.clientShowBuckets) {
            if (mb >= 1000000L) {
                return String.format(Locale.US, "%.1fkB", mb / 1000000.0);
            }
            if (mb >= 100000L) {
                return (mb / 1000L) + "B";
            }
            if (mb >= 1000L) {
                double b = mb / 1000.0;
                return (mb % 1000L == 0) ? (mb / 1000L) + "B" : String.format(Locale.US, "%.1fB", b);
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
            return String.format(Locale.US, "%.1fk", mb / 1000.0);
        }
        if (mb >= 1000L) {
            return String.format(Locale.US, "%.2fk", mb / 1000.0);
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

    // ---------- Drawing ----------

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        rebuildVisible();
        GL11.glColor4f(1F, 1F, 1F, 1F);
        int gx = guiLeft, gy = guiTop;

        // Main AE2 grey panel + right container I/O wing joined seamlessly
        GuiStyleSA.panel(gx, gy, MAIN_W, MAIN_H);
        GuiStyleSA.panel(gx + 190, gy + 18, 42, 86);
        drawRect(gx + 190, gy + 21, gx + 195, gy + 101, GuiStyleSA.PANEL);

        // Title
        GuiStyleSA.title(fontRendererObj, LangSAAE.tr("saae.fterm.title"), gx + 8, gy + 7, 102);

        // Search box (dark SiliconAge input with cyan outline when focused)
        int sx = gx + 112, sy = gy + 4, sw = 76, sh = 12;
        GuiStyleSA.inset(sx, sy, sw, sh, GuiStyleSA.FIELD);
        if (searchField != null && searchField.isFocused()) {
            drawHollowRect(sx, sy, sw, sh, COL_CYAN);
        }
        // Magnifying glass / clear mark on right of search bar
        if (searchField != null && !searchField.getText().isEmpty()) {
            drawScaledString("x", sx + sw - 8, sy + 3, 0xFF9EC7C3, 0.9F);
        } else {
            // tiny pixel lens
            drawRect(sx + sw - 9, sy + 3, sx + sw - 5, sy + 4, COL_CYAN);
            drawRect(sx + sw - 9, sy + 7, sx + sw - 5, sy + 8, COL_CYAN);
            drawRect(sx + sw - 10, sy + 4, sx + sw - 9, sy + 7, COL_CYAN);
            drawRect(sx + sw - 5, sy + 4, sx + sw - 4, sy + 7, COL_CYAN);
            drawRect(sx + sw - 5, sy + 7, sx + sw - 3, sy + 9, COL_CYAN);
        }
        if (searchField != null) {
            searchField.drawTextBox();
        }

        // Left side AE2-style toolbar buttons
        drawSideButtons(gx, gy, mx, my);

        // Center holographic fluid grid screen
        GuiStyleSA.field(gx + 8, gy + 21, 170, 80);
        int totalRows = (visibleRows.size() + GRID_COLS - 1) / GRID_COLS;
        GuiStyleSA.scrollbar(gx + SCROLL_X, gy + SCROLL_Y, SCROLL_H, GRID_ROWS, Math.max(GRID_ROWS, totalRows), gridScroll);
        drawFluidGrid(gx, gy, mx, my);

        // Info bar under grid
        drawInfoBar(gx, gy, mx, my);

        // Right wing: container input/output slots + mode arrow button
        GuiStyleSA.slot(gx + ContainerFluidTerminalSA.SLOT_IN_X, gy + ContainerFluidTerminalSA.SLOT_IN_Y);
        GuiStyleSA.slot(gx + ContainerFluidTerminalSA.SLOT_OUT_X, gy + ContainerFluidTerminalSA.SLOT_OUT_Y);
        drawContainerModeButton(gx, gy, mx, my);

        // Player inventory label & slots
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"), gx + 8, gy + 133, GuiStyleSA.LABEL);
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
    }

    private void drawSideButtons(int gx, int gy, int mx, int my) {
        for (int i = 0; i < 6; i++) {
            int bx = gx + SIDE_BTN_X;
            int by = gy + SIDE_BTN_Y0 + i * SIDE_BTN_STEP;
            boolean hov = !hasModal() && hit(mx, my, bx, by, SIDE_BTN_SZ, SIDE_BTN_SZ);
            GuiStyleSA.panel(bx, by, SIDE_BTN_SZ, SIDE_BTN_SZ);
            if (hov) {
                drawRect(bx + 2, by + 2, bx + SIDE_BTN_SZ - 2, by + SIDE_BTN_SZ - 2, 0x303FC8E0);
            }
            drawSideIcon(i, bx, by);
        }
    }

    private void drawSideIcon(int idx, int x, int y) {
        int dark = 0xFF2B3842;
        int cyan = COL_CYAN;
        int gold = COL_GOLD;
        switch (idx) {
            case 0: // Sort by: amount (bars) vs name (AZ)
                if (container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT) {
                    drawRect(x + 4, y + 11, x + 7, y + 14, dark);
                    drawRect(x + 8, y + 8, x + 11, y + 14, cyan);
                    drawRect(x + 12, y + 4, x + 15, y + 14, dark);
                } else {
                    drawScaledString("AZ", x + 4, y + 6, dark, 0.85F);
                }
                break;
            case 1: // Sort direction: desc / asc arrow
                drawRect(x + 8, y + 4, x + 10, y + 14, dark);
                if (container.clientSortAsc) {
                    drawRect(x + 6, y + 6, x + 12, y + 8, cyan);
                    drawRect(x + 7, y + 5, x + 11, y + 6, cyan);
                } else {
                    drawRect(x + 6, y + 10, x + 12, y + 12, cyan);
                    drawRect(x + 7, y + 12, x + 11, y + 13, cyan);
                }
                break;
            case 2: // View mode: All / Stored / Craftable
                if (container.clientViewMode == PartFluidTerminalSA.VIEW_ALL) {
                    drawRect(x + 4, y + 4, x + 8, y + 8, cyan);
                    drawRect(x + 10, y + 4, x + 14, y + 8, gold);
                    drawRect(x + 4, y + 10, x + 8, y + 14, dark);
                    drawRect(x + 10, y + 10, x + 14, y + 14, cyan);
                } else if (container.clientViewMode == PartFluidTerminalSA.VIEW_STORED) {
                    drawRect(x + 5, y + 5, x + 13, y + 13, dark);
                    drawRect(x + 6, y + 8, x + 12, y + 12, cyan);
                } else {
                    drawRect(x + 8, y + 4, x + 10, y + 14, gold);
                    drawRect(x + 4, y + 8, x + 14, y + 10, gold);
                }
                break;
            case 3: // Type mode: All / Liquids / Gases
                if (container.clientTypeMode == PartFluidTerminalSA.TYPE_LIQUID) {
                    drawDroplet(x + 6, y + 4, 0xFF3399FF);
                } else if (container.clientTypeMode == PartFluidTerminalSA.TYPE_GAS) {
                    drawRect(x + 5, y + 6, x + 13, y + 12, 0xFF7BE8F5);
                    drawRect(x + 7, y + 4, x + 11, y + 14, 0xFF7BE8F5);
                    drawRect(x + 7, y + 7, x + 11, y + 11, 0xFF1A3A44);
                } else {
                    drawDroplet(x + 3, y + 4, 0xFF3399FF);
                    drawRect(x + 10, y + 6, x + 15, y + 12, 0xFF7BE8F5);
                }
                break;
            case 4: // Display units: mB / B
                drawScaledString(container.clientShowBuckets ? "B" : "mB",
                        container.clientShowBuckets ? x + 6 : x + 3, y + 6,
                        container.clientShowBuckets ? 0xFF145E6E : dark, 0.85F);
                break;
            case 5: // CPU status
                drawRect(x + 5, y + 5, x + 13, y + 13, dark);
                drawRect(x + 6, y + 6, x + 12, y + 12, 0xFF1A323A);
                drawRect(x + 8, y + 8, x + 10, y + 10, gold);
                drawRect(x + 4, y + 6, x + 5, y + 8, dark);
                drawRect(x + 4, y + 10, x + 5, y + 12, dark);
                drawRect(x + 13, y + 6, x + 14, y + 8, dark);
                drawRect(x + 13, y + 10, x + 14, y + 12, dark);
                break;
            default:
                break;
        }
    }

    private void drawDroplet(int x, int y, int col) {
        drawRect(x + 2, y, x + 4, y + 2, col);
        drawRect(x + 1, y + 2, x + 5, y + 5, col);
        drawRect(x, y + 5, x + 6, y + 8, col);
        drawRect(x + 1, y + 8, x + 5, y + 10, col);
    }

    private void drawFluidGrid(int gx, int gy, int mx, int my) {
        if (!container.clientActive) {
            String off = LangSAAE.tr("saae.gui.offline");
            int w = fontRendererObj.getStringWidth(off);
            fontRendererObj.drawString(off, gx + 93 - w / 2, gy + 57, COL_RED);
            return;
        }

        int start = gridScroll * GRID_COLS;
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int idx = start + row * GRID_COLS + col;
                int cx = gx + GRID_X + col * CELL_W;
                int cy = gy + GRID_Y + row * CELL_H;
                // Subtle cell frame
                drawRect(cx + 1, cy + 1, cx + CELL_W - 1, cy + CELL_H - 1, 0x451D343E);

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

                // Fluid texture icon
                if (f != null) {
                    GuiStyleSA.fluid(mc, f, cx + 2, cy + 2, 14, 12);
                }

                // Golden '+' craftable badge (top-right)
                if (fr.craftable) {
                    drawRect(cx + CELL_W - 6, cy + 1, cx + CELL_W - 1, cy + 6, 0xCC101820);
                    drawRect(cx + CELL_W - 4, cy + 2, cx + CELL_W - 3, cy + 5, COL_GOLD);
                    drawRect(cx + CELL_W - 5, cy + 3, cx + CELL_W - 2, cy + 4, COL_GOLD);
                }

                // Active crafting indicator dot (top-left)
                if (fr.crafting > 0) {
                    drawRect(cx + 1, cy + 1, cx + 4, cy + 4, COL_GREEN);
                }

                // Crisp bottom amount / Craft label
                drawRect(cx + 1, cy + CELL_H - 7, cx + CELL_W - 1, cy + CELL_H - 1, 0xBB0B1218);
                String label;
                int lcol;
                if (fr.amount <= 0 && fr.craftable) {
                    label = LangSAAE.tr("saae.fterm.craft.short");
                    lcol = COL_GOLD;
                } else {
                    label = formatTileAmount(fr.amount);
                    lcol = COL_WHITE;
                }
                drawCenteredScaled(label, cx + 1, cy + CELL_H - 6, CELL_W - 2, lcol, 0.55F);
            }
        }
    }

    private void drawInfoBar(int gx, int gy, int mx, int my) {
        int ix = gx + INFO_X, iy = gy + INFO_Y;
        GuiStyleSA.field(ix, iy, INFO_W, INFO_H);

        if (!container.clientActive) {
            drawScaledString(LangSAAE.tr("saae.gui.offline"), ix + 5, iy + 8, COL_RED, 0.85F);
            return;
        }

        FluidRow sel = findRow(container.clientSelected);
        if (sel != null) {
            Fluid f = FluidRegistry.getFluid(sel.fluidName);
            String name = displayName(sel.fluidName);
            String kind = (f != null && f.isGaseous())
                    ? LangSAAE.tr("saae.fterm.kind.gas")
                    : LangSAAE.tr("saae.fterm.kind.liquid");
            int textMaxW = sel.craftable ? 116 : 168;
            drawClampedScaled(name + " (" + kind + ")", ix + 4, iy + 3, textMaxW, COL_WHITE, 0.85F);
            String vol = formatExactMb(sel.amount) + " mB (" + formatBuckets(sel.amount) + ")";
            drawClampedScaled(vol, ix + 4, iy + 13, textMaxW, COL_CYAN, 0.8F);

            if (sel.craftable) {
                int bx = gx + ORDER_BTN_X, by = gy + ORDER_BTN_Y;
                boolean hov = !hasModal() && hit(mx, my, bx, by, ORDER_BTN_W, ORDER_BTN_H);
                drawRect(bx, by, bx + ORDER_BTN_W, by + ORDER_BTN_H, hov ? 0xFF1F4F5E : COL_CYAN_DARK);
                drawHollowRect(bx, by, ORDER_BTN_W, ORDER_BTN_H, hov ? COL_GOLD : COL_CYAN);
                drawCenteredScaled(LangSAAE.tr("saae.fterm.order"), bx + 2, by + 5, ORDER_BTN_W - 4,
                        hov ? COL_GOLD : COL_WHITE, 0.85F);
            }
        } else if (container.clientStatusMsg != null && !container.clientStatusMsg.isEmpty()) {
            drawClampedScaled(container.clientStatusMsg, ix + 4, iy + 8, INFO_W - 8, COL_GREEN, 0.85F);
        } else {
            drawClampedScaled(LangSAAE.tr("saae.fterm.hint.select"), ix + 4, iy + 8, INFO_W - 8, COL_MUTED, 0.8F);
        }
    }

    private void drawContainerModeButton(int gx, int gy, int mx, int my) {
        int bx = gx + MODE_BTN_X, by = gy + MODE_BTN_Y;
        boolean hov = !hasModal() && hit(mx, my, bx, by, MODE_BTN_W, MODE_BTN_H);
        GuiStyleSA.inset(bx, by, MODE_BTN_W, MODE_BTN_H, hov ? 0xFF1B3440 : GuiStyleSA.FIELD);
        drawHollowRect(bx, by, MODE_BTN_W, MODE_BTN_H, container.clientFillMode ? COL_CYAN : COL_GOLD);

        int col = container.clientFillMode ? COL_CYAN : COL_GOLD;
        // Down arrow = fill container from ME; Up arrow = drain container into ME
        drawRect(bx + 9, by + 4, bx + 11, by + 15, col);
        if (container.clientFillMode) {
            drawRect(bx + 6, by + 11, bx + 14, by + 13, col);
            drawRect(bx + 7, by + 13, bx + 13, by + 15, col);
            drawRect(bx + 9, by + 15, bx + 11, by + 16, col);
        } else {
            drawRect(bx + 9, by + 3, bx + 11, by + 5, col);
            drawRect(bx + 7, by + 5, bx + 13, by + 7, col);
            drawRect(bx + 6, by + 7, bx + 14, by + 9, col);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        // Nothing extra in foreground; modals & tooltips draw in drawScreen on top of items!
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        super.drawScreen(mx, my, partial);

        if (orderModal) {
            drawOrderModal(mx, my);
            return;
        }
        if (cpuModal) {
            drawCpuModal(mx, my);
            return;
        }
        drawHoverTooltips(mx, my);
    }

    // ---------- Hover tooltips (main screen) ----------

    private void drawHoverTooltips(int mx, int my) {
        int gx = guiLeft, gy = guiTop;

        // Left side buttons
        for (int i = 0; i < 6; i++) {
            int bx = gx + SIDE_BTN_X;
            int by = gy + SIDE_BTN_Y0 + i * SIDE_BTN_STEP;
            if (hit(mx, my, bx, by, SIDE_BTN_SZ, SIDE_BTN_SZ)) {
                List<String> tip = new ArrayList<String>();
                switch (i) {
                    case 0:
                        tip.add(LangSAAE.tr("saae.fterm.tip.sort"));
                        tip.add("\u00a77" + LangSAAE.tr(container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT
                                ? "saae.fterm.sort.amount" : "saae.fterm.sort.name"));
                        break;
                    case 1:
                        tip.add(LangSAAE.tr("saae.fterm.tip.dir"));
                        tip.add("\u00a77" + LangSAAE.tr(container.clientSortAsc
                                ? "saae.fterm.dir.asc" : "saae.fterm.dir.desc"));
                        break;
                    case 2:
                        tip.add(LangSAAE.tr("saae.fterm.tip.view"));
                        tip.add("\u00a77" + LangSAAE.tr("saae.fterm.view." + container.clientViewMode));
                        break;
                    case 3:
                        tip.add(LangSAAE.tr("saae.fterm.tip.type"));
                        tip.add("\u00a77" + LangSAAE.tr("saae.fterm.type." + container.clientTypeMode));
                        break;
                    case 4:
                        tip.add(LangSAAE.tr("saae.fterm.tip.units"));
                        tip.add("\u00a77" + LangSAAE.tr(container.clientShowBuckets
                                ? "saae.fterm.units.buckets" : "saae.fterm.units.mb"));
                        break;
                    case 5:
                        tip.add(LangSAAE.tr("saae.fterm.tip.cpus"));
                        break;
                    default:
                        break;
                }
                drawHoveringText(tip, mx, my, fontRendererObj);
                return;
            }
        }

        // Container mode button
        if (hit(mx, my, gx + MODE_BTN_X, gy + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            List<String> tip = new ArrayList<String>();
            tip.add(LangSAAE.tr(container.clientFillMode ? "saae.fterm.mode.fill" : "saae.fterm.mode.drain"));
            tip.add("\u00a77" + LangSAAE.tr("saae.fterm.mode.hint"));
            drawHoveringText(tip, mx, my, fontRendererObj);
            return;
        }

        // Fluid grid cell tooltip
        FluidRow hov = fluidAt(mx, my);
        if (hov != null) {
            Fluid f = FluidRegistry.getFluid(hov.fluidName);
            List<String> tip = new ArrayList<String>();
            String kind = (f != null && f.isGaseous())
                    ? LangSAAE.tr("saae.fterm.kind.gas")
                    : LangSAAE.tr("saae.fterm.kind.liquid");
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

    // ---------- Autocraft order modal ----------

    private void drawOrderModal(int mx, int my) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(0, 0, width, height, 0xAA000000);

        int mw = 196, mh = 176;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;
        GuiStyleSA.panel(x, y, mw, mh);

        String title = LangSAAE.tr("saae.fterm.order.title");
        int tw = fontRendererObj.getStringWidth(title);
        fontRendererObj.drawString(title, x + (mw - tw) / 2, y + 6, GuiStyleSA.LABEL);

        // Header holo box with fluid icon, name & current network stock
        GuiStyleSA.field(x + 8, y + 18, mw - 16, 30);
        Fluid f = FluidRegistry.getFluid(orderFluidName);
        if (f != null) {
            GuiStyleSA.fluid(mc, f, x + 13, y + 23, 20, 20);
        }
        drawHollowRect(x + 12, y + 22, 22, 22, COL_CYAN);
        String kind = (f != null && f.isGaseous())
                ? LangSAAE.tr("saae.fterm.kind.gas")
                : LangSAAE.tr("saae.fterm.kind.liquid");
        drawClampedScaled(displayName(orderFluidName) + " (" + kind + ")", x + 39, y + 23, mw - 52, COL_WHITE, 0.9F);
        FluidRow row = findRow(orderFluidName);
        long stock = row == null ? 0L : row.amount;
        drawClampedScaled(LangSAAE.tr("saae.fterm.order.stock", formatExactMb(stock)),
                x + 39, y + 35, mw - 52, COL_CYAN, 0.85F);

        if (!planStep) {
            drawOrderAmountStep(x, y, mw, mh, mx, my);
        } else {
            drawOrderPlanStep(x, y, mw, mh, mx, my);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private void drawOrderAmountStep(int x, int y, int mw, int mh, int mx, int my) {
        // Input field + unit toggle buttons (mB | Buckets)
        GuiStyleSA.inset(x + 8, y + 54, 98, 16, 0xFF2B3136);
        if (amountField != null) {
            amountField.xPosition = x + 12;
            amountField.yPosition = y + 58;
            amountField.drawTextBox();
        }

        // mB button
        int mbX = x + 110, uY = y + 54, mbW = 30, bW = 46, uH = 16;
        drawModalButton(mbX, uY, mbW, uH, LangSAAE.tr("saae.fterm.unit.mb"),
                !orderInBuckets, hit(mx, my, mbX, uY, mbW, uH), COL_GOLD);
        // Buckets button
        int bX = x + 142;
        drawModalButton(bX, uY, bW, uH, LangSAAE.tr("saae.fterm.unit.b"),
                orderInBuckets, hit(mx, my, bX, uY, bW, uH), COL_GOLD);

        // Conversion hint line
        long mb = parsedOrderMb();
        String conv = orderInBuckets
                ? ("= " + formatExactMb(mb) + " mB")
                : ("= " + formatBuckets(mb));
        fontRendererObj.drawString(conv, x + 10, y + 73, GuiStyleSA.LABEL);

        // Step buttons: two rows of 4
        long[] steps = orderInBuckets ? STEPS_B : STEPS_MB;
        int bw = 43, bh = 16, gap = 2;
        for (int i = 0; i < 4; i++) {
            int bx = x + 8 + i * (bw + gap);
            int yPlus = y + 85;
            int yMinus = y + 104;
            drawStepBtn(bx, yPlus, bw, bh, "+" + steps[i], hit(mx, my, bx, yPlus, bw, bh));
            drawStepBtn(bx, yMinus, bw, bh, "-" + steps[i], hit(mx, my, bx, yMinus, bw, bh));
        }

        // Status / calculating banner
        GuiStyleSA.field(x + 8, y + 124, mw - 16, 20);
        String msg = container.clientPlanning
                ? LangSAAE.tr("saae.fterm.order.calculating")
                : LangSAAE.tr("saae.fterm.order.ready", formatExactMb(mb));
        drawClampedScaled(msg, x + 13, y + 130, mw - 26, container.clientPlanning ? COL_GOLD : COL_MUTED, 0.85F);

        // Bottom buttons: Cancel & Next
        int cancelX = x + 8, okX = x + 102, botY = y + mh - 24, botW = 86, botH = 16;
        drawModalButton(cancelX, botY, botW, botH, LangSAAE.tr("saae.fterm.cancel"),
                false, hit(mx, my, cancelX, botY, botW, botH), COL_WHITE);
        boolean canCalc = mb > 0 && !container.clientPlanning;
        drawModalButton(okX, botY, botW, botH, LangSAAE.tr("saae.fterm.next"),
                canCalc, canCalc && hit(mx, my, okX, botY, botW, botH), COL_CYAN);
    }

    private void drawOrderPlanStep(int x, int y, int mw, int mh, int mx, int my) {
        MsgPlan plan = container.clientPlan;
        // CPU selector bar
        int cpuX = x + 8, cpuY = y + 52, cpuW = mw - 16, cpuH = 18;
        GuiStyleSA.field(cpuX, cpuY, cpuW, cpuH);
        if (hit(mx, my, cpuX, cpuY, cpuW, cpuH)) {
            drawRect(cpuX, cpuY, cpuX + cpuW, cpuY + cpuH, 0x223FC8E0);
        }

        if (plan == null || !plan.ok) {
            String err = (plan == null || plan.error == null || plan.error.isEmpty())
                    ? LangSAAE.tr("saae.fterm.err.nocraft") : plan.error;
            drawClampedScaled(err, cpuX + 5, cpuY + 5, cpuW - 10, COL_RED, 0.85F);
            GuiStyleSA.field(x + 8, y + 74, mw - 16, 70);
            int cancelX = x + 8, botY = y + mh - 24, botW = 86, botH = 16;
            drawModalButton(cancelX, botY, botW, botH, LangSAAE.tr("saae.fterm.back"),
                    false, hit(mx, my, cancelX, botY, botW, botH), COL_WHITE);
            return;
        }

        String cpuText = formatSelectedCpuLabel(plan);
        drawClampedScaled(cpuText, cpuX + 5, cpuY + 5, cpuW - 58, COL_WHITE, 0.82F);
        String bytesTxt = formatBytes(plan.bytes);
        drawScaledString(bytesTxt, cpuX + cpuW - (int) (fontRendererObj.getStringWidth(bytesTxt) * 0.8F) - 5,
                cpuY + 5, COL_CYAN, 0.8F);

        // Ingredients list box (4 rows)
        int listX = x + 8, listY = y + 74, listW = mw - 16, listH = 70;
        GuiStyleSA.field(listX, listY, listW, listH);

        int rowsShown = 4;
        int rowH = 16;
        int maxSc = Math.max(0, plan.items.size() - rowsShown);
        if (planScroll > maxSc) {
            planScroll = maxSc;
        }
        GuiStyleSA.scrollbar(listX + listW - 5, listY + 2, listH - 4, rowsShown, Math.max(rowsShown, plan.items.size()), planScroll);

        if (plan.items.isEmpty()) {
            drawClampedScaled(LangSAAE.tr("saae.fterm.plan.direct"), listX + 5, listY + 28, listW - 14, COL_GREEN, 0.85F);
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
                drawClampedScaled(pr.label, listX + 18, ry + 4, 82, pr.missing > 0 ? COL_RED : COL_WHITE, 0.78F);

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
                int sw = (int) (fontRendererObj.getStringWidth(stat) * 0.78F);
                drawScaledString(stat, listX + listW - 10 - sw, ry + 4, scol, 0.78F);
            }
        }

        // Bottom buttons: Back & Start
        int backX = x + 8, startX = x + 102, botY = y + mh - 24, botW = 86, botH = 16;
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
        if (isFluid) {
            return ContainerFluidTerminalSA.formatCompactMb(n);
        }
        return Long.toString(n);
    }

    // ---------- CPU list modal ----------

    private void drawCpuModal(int mx, int my) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        drawRect(0, 0, width, height, 0xAA000000);

        int mw = 208, mh = 152;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;
        GuiStyleSA.panel(x, y, mw, mh);

        String title = LangSAAE.tr("saae.fterm.cpus.title");
        fontRendererObj.drawString(title, x + (mw - fontRendererObj.getStringWidth(title)) / 2, y + 6, GuiStyleSA.LABEL);

        int lx = x + 8, ly = y + 20, lw = mw - 16, lh = 100;
        GuiStyleSA.field(lx, ly, lw, lh);

        List<CpuRow> cpus = container.clientCpus;
        int shown = 4, rowH = 24;
        int maxSc = Math.max(0, cpus.size() - shown);
        if (cpuScroll > maxSc) {
            cpuScroll = maxSc;
        }
        GuiStyleSA.scrollbar(lx + lw - 5, ly + 2, lh - 4, shown, Math.max(shown, cpus.size()), cpuScroll);

        if (cpus.isEmpty()) {
            drawClampedScaled(LangSAAE.tr("saae.fterm.cpus.empty"), lx + 6, ly + 44, lw - 16, COL_MUTED, 0.85F);
        } else {
            for (int i = 0; i < shown; i++) {
                int idx = cpuScroll + i;
                if (idx >= cpus.size()) {
                    break;
                }
                CpuRow c = cpus.get(idx);
                int ry = ly + 2 + i * rowH;
                drawRect(lx + 2, ry, lx + lw - 7, ry + rowH - 2, 0x351B3540);
                String hdr = c.name + "  [" + formatBytes(c.storage) + ", +" + c.coProcessors + "]";
                drawClampedScaled(hdr, lx + 5, ry + 3, lw - 20, COL_WHITE, 0.82F);
                String st = c.busy ? c.taskSummary : LangSAAE.tr("saae.fterm.cpu.idle");
                drawClampedScaled(st, lx + 5, ry + 13, lw - 20, c.busy ? COL_GOLD : COL_GREEN, 0.78F);
            }
        }

        int bx = x + (mw - 80) / 2, by = y + mh - 24;
        drawModalButton(bx, by, 80, 16, LangSAAE.tr("saae.fterm.close"),
                false, hit(mx, my, bx, by, 80, 16), COL_CYAN);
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
            int mw = 208, mh = 152;
            int x = (width - mw) / 2, y = (height - mh) / 2;
            if (hit(mx, my, x + (mw - 80) / 2, y + mh - 24, 80, 16) || !hit(mx, my, x, y, mw, mh)) {
                cpuModal = false;
            }
            return;
        }

        int gx = guiLeft, gy = guiTop;

        // Search field click (right-click or 'x' clears)
        int sx = gx + 112, sy = gy + 4, sw = 76, sh = 12;
        if (hit(mx, my, sx, sy, sw, sh)) {
            if (button == 1 || (searchField != null && !searchField.getText().isEmpty() && mx >= sx + sw - 11)) {
                if (searchField != null) {
                    searchField.setText("");
                    searchField.setFocused(true);
                }
                gridScroll = 0;
                return;
            }
            if (searchField != null) {
                searchField.mouseClicked(mx, my, button);
            }
            return;
        } else if (searchField != null) {
            searchField.setFocused(false);
        }

        // Left side AE2 toolbar buttons
        for (int i = 0; i < 6; i++) {
            int bx = gx + SIDE_BTN_X;
            int by = gy + SIDE_BTN_Y0 + i * SIDE_BTN_STEP;
            if (hit(mx, my, bx, by, SIDE_BTN_SZ, SIDE_BTN_SZ)) {
                clickSideButton(i);
                return;
            }
        }

        // Container mode toggle button
        if (hit(mx, my, gx + MODE_BTN_X, gy + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H)) {
            sendSetting(FluidTerminalNetSA.SET_FILL_MODE, container.clientFillMode ? 0 : 1);
            return;
        }

        // Info bar "Order" button
        FluidRow sel = findRow(container.clientSelected);
        if (sel != null && sel.craftable && hit(mx, my, gx + ORDER_BTN_X, gy + ORDER_BTN_Y, ORDER_BTN_W, ORDER_BTN_H)) {
            openOrderModal(sel.fluidName);
            return;
        }

        // Fluid grid click
        if (hit(mx, my, gx + 8, gy + 21, 170, 80)) {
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

    private void clickSideButton(int idx) {
        switch (idx) {
            case 0:
                sendSetting(FluidTerminalNetSA.SET_SORT_BY,
                        container.clientSortBy == PartFluidTerminalSA.SORT_AMOUNT ? 1 : 0);
                break;
            case 1:
                sendSetting(FluidTerminalNetSA.SET_SORT_ASC, container.clientSortAsc ? 0 : 1);
                break;
            case 2:
                sendSetting(FluidTerminalNetSA.SET_VIEW_MODE, (container.clientViewMode + 1) % 3);
                gridScroll = 0;
                break;
            case 3:
                sendSetting(FluidTerminalNetSA.SET_TYPE_MODE, (container.clientTypeMode + 1) % 3);
                gridScroll = 0;
                break;
            case 4:
                sendSetting(FluidTerminalNetSA.SET_SHOW_BUCKETS, container.clientShowBuckets ? 0 : 1);
                break;
            case 5:
                cpuModal = true;
                cpuScroll = 0;
                FluidTerminalNetSA.sendToServer(new MsgAction(
                        container.windowId, FluidTerminalNetSA.ACT_REQUEST_CPUS, 0, 0L, ""));
                break;
            default:
                break;
        }
    }

    private void sendSetting(int id, int value) {
        FluidTerminalNetSA.sendToServer(new MsgAction(
                container.windowId, FluidTerminalNetSA.ACT_SETTING, id, value, ""));
    }

    private void openOrderModal(String fluidName) {
        orderModal = true;
        orderFluidName = fluidName;
        orderInBuckets = false; // Default to mB as requested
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
        int mw = 196, mh = 176;
        int x = (width - mw) / 2;
        int y = (height - mh) / 2;

        if (!planStep) {
            if (amountField != null) {
                amountField.mouseClicked(mx, my, button);
            }
            // Unit toggles
            if (hit(mx, my, x + 110, y + 54, 30, 16) && orderInBuckets) {
                long mb = parsedOrderMb();
                orderInBuckets = false;
                setAmountField(Math.max(1L, mb));
                return;
            }
            if (hit(mx, my, x + 142, y + 54, 46, 16) && !orderInBuckets) {
                long mb = parsedOrderMb();
                orderInBuckets = true;
                setAmountField(Math.max(1L, (mb + 999L) / 1000L));
                return;
            }
            // Step buttons
            long[] steps = orderInBuckets ? STEPS_B : STEPS_MB;
            int bw = 43, bh = 16, gap = 2;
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
            // Cancel / Next
            int botY = y + mh - 24;
            if (hit(mx, my, x + 8, botY, 86, 16)) {
                closeOrderModal();
                return;
            }
            if (hit(mx, my, x + 102, botY, 86, 16)) {
                requestPlan();
            }
        } else {
            MsgPlan plan = container.clientPlan;
            // Click CPU bar to cycle available CPUs
            if (plan != null && plan.ok && hit(mx, my, x + 8, y + 52, mw - 16, 18)) {
                cycleCpu(plan);
                return;
            }
            int botY = y + mh - 24;
            if (hit(mx, my, x + 8, botY, 86, 16)) {
                planStep = false;
                container.clientPlanning = false;
                if (amountField != null) {
                    amountField.setFocused(true);
                }
                return;
            }
            if (plan != null && plan.ok && !plan.simulation && hasEligibleCpu(plan)
                    && hit(mx, my, x + 102, botY, 86, 16)) {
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
        long next = Math.max(1L, Math.min(max, cur + delta));
        setAmountField(next);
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
            gridScroll = 0;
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
            int totalRows = (visibleRows.size() + GRID_COLS - 1) / GRID_COLS;
            int max = Math.max(0, totalRows - GRID_ROWS);
            gridScroll = Math.max(0, Math.min(max, gridScroll + step));
        }
    }

    // ---------- Drawing utilities ----------

    private boolean hasModal() {
        return orderModal || cpuModal;
    }

    private FluidRow fluidAt(int mx, int my) {
        int gx = guiLeft, gy = guiTop;
        int rx = mx - (gx + GRID_X);
        int ry = my - (gy + GRID_Y);
        if (rx < 0 || ry < 0 || rx >= GRID_COLS * CELL_W || ry >= GRID_ROWS * CELL_H) {
            return null;
        }
        int col = rx / CELL_W;
        int row = ry / CELL_H;
        int idx = (gridScroll + row) * GRID_COLS + col;
        return (idx >= 0 && idx < visibleRows.size()) ? visibleRows.get(idx) : null;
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
        drawCenteredScaled(label, x + 2, y + (h - 7) / 2, w - 4, active ? accent : COL_WHITE, 0.85F);
    }

    private void drawStepBtn(int x, int y, int w, int h, String label, boolean hover) {
        int bg = hover ? 0xFF888888 : 0xFF707070;
        drawRect(x, y, x + w, y + h, bg);
        drawHollowRect(x, y, w, h, hover ? COL_CYAN : 0xFF373737);
        drawCenteredScaled(label, x + 1, y + 4, w - 2, COL_WHITE, 0.8F);
    }

    private void drawScaledString(String s, int x, int y, int color, float scale) {
        if (s == null || s.isEmpty()) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0F);
        GL11.glScalef(scale, scale, 1F);
        fontRendererObj.drawString(s, 0, 0, color);
        GL11.glPopMatrix();
    }

    private void drawClampedScaled(String s, int x, int y, int maxW, int color, float scale) {
        if (s == null || s.isEmpty()) {
            return;
        }
        int w = fontRendererObj.getStringWidth(s);
        float k = Math.min(scale, maxW / Math.max(1F, (float) w));
        drawScaledString(s, x, y, color, k);
    }

    private void drawCenteredScaled(String s, int x, int y, int boxW, int color, float scale) {
        if (s == null || s.isEmpty()) {
            return;
        }
        int w = fontRendererObj.getStringWidth(s);
        float k = Math.min(scale, boxW / Math.max(1F, (float) w));
        int dx = x + Math.round((boxW - w * k) / 2F);
        drawScaledString(s, dx, y, color, k);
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
