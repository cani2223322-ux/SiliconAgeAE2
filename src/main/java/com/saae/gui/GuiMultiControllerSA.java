package com.saae.gui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.saae.init.ModSAAE;
import com.saae.tile.TileDisposalTankSA;
import com.saae.tile.TileMultiControllerSA;
import com.saae.util.LangSAAE;
import com.sc.block.BlockFactorySC;
import com.sc.init.ModBlocks;
import com.sc.tileentity.TileEntityFactoryChemAdvSC;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/** Factory group screen. Layout and mouse coordinates share one scaled drawing surface. */
public class GuiMultiControllerSA extends GuiContainer {
    private static final int W = 640, H = 350, WHITE = 0xffe6f4f3, MUTED = 0xff9ec7c3,
            GOLD = 0xffffb348, GREEN = 0xff88d692, RED = 0xffe89e85, EDGE = 0xff376663, CYAN = 0xff3fc8e0;
    private static final int ORDERS = 100, PLANTS = 101, BACK = 102, RENAME = 103,
            UNIT_MB = 104, UNIT_BUCKETS = 105, DISP_TOGGLE = 106, DISP_ADD = 107, DISP_MODE = 108;
    // Dynamic hit ranges for disposal table & modals
    private static final int DISP_MINUS_BASE = 200;  // 200..203
    private static final int DISP_PLUS_BASE = 210;   // 210..213
    private static final int DISP_DRAIN_BASE = 220;  // 220..223
    private static final int DISP_ZERO_BASE = 230;   // 230..233
    private static final int DISP_STOP_BASE = 240;   // 240..243
    private static final int DISP_DEL_BASE = 250;    // 250..253
    private static final int DISP_AUTO_BASE = 260;   // 260..263
    private static final int DISP_MAX_EDIT_BASE = 270; // 270..273
    private static final int DISP_STOP_AUTO_BASE = 280; // 280..283
    // Modals
    private static final int MODAL_CLOSE = 300, MODAL_CONFIRM = 301, MODAL_PREV = 302, MODAL_NEXT = 303;
    private static final int MODAL_PICK_BASE = 310;  // 310..315
    private static final int MODAL_UNIT_MB = 320, MODAL_UNIT_B = 321;
    private static final int MODAL_STEP_PLUS = 330;  // 330..333
    private static final int MODAL_STEP_MINUS = 340; // 340..343

    // Bridge section controls
    private static final int BR_FEED = 360, BR_AUTOCRAFT = 361, BR_DRAIN = 362,
            BR_POWER = 363, BR_OPEN_CLOSE = 364, BR_CALIBRATE = 365, BR_REPAIR = 366,
            BR_BM_PREV = 367, BR_BM_NEXT = 368, BR_GAS_BASE = 370; // 370..375
    private int bridgeBmIdx;
    private String bridgeLastId = "";
    private static final long[] DRAIN_STEPS_MB = { 1000L, 10000L, 100000L, 1000000L };
    private static final long[] DRAIN_STEPS_B = { 1L, 10L, 100L, 1000L };

    private static boolean chemBuckets = false; // default to mB to match the ME Fluid Terminal

    private final ContainerMultiControllerSA container;
    private final List<Hit> hits = new ArrayList<Hit>();
    private boolean plants;
    private GuiTextField editor;
    private String editingId = "";
    private float scale, left, top;
    private Method smoothWidth, smoothDraw, smoothSupports;
    private Object smoothFont;

    // Disposal UI modal states
    private boolean addModal;
    private GuiTextField addSearch;
    private int addPage;
    private List<PickCandidate> addCandidates = new ArrayList<PickCandidate>();

    private boolean drainModal;
    private boolean modalForMax;
    private String drainFluid = "";
    private boolean drainInBuckets;
    private GuiTextField drainField;

    private String confirmZeroFluid = "";
    private long confirmZeroTime;
    private final String[] visibleRuleFluids = new String[4];
    private final int[] visibleRuleMax = new int[4];
    private final Map<String, Integer> draftMaxBuckets = new HashMap<String, Integer>();

    private static final class PickCandidate {
        final String fluidName;
        final String displayName;
        final long stockMb;

        PickCandidate(String fluidName, String displayName, long stockMb) {
            this.fluidName = fluidName;
            this.displayName = displayName;
            this.stockMb = stockMb;
        }
    }

    public GuiMultiControllerSA(TileMultiControllerSA tile) {
        super(new ContainerMultiControllerSA(tile));
        container = (ContainerMultiControllerSA) inventorySlots;
        try {
            Class<?> type = Class.forName("com.silicongate.menu.SGFont");
            smoothFont = type.getMethod("get", float.class).invoke(null, Float.valueOf(10F));
            smoothWidth = type.getMethod("width", String.class);
            smoothSupports = type.getMethod("canDisplay", String.class);
            smoothDraw = type.getMethod("draw", String.class, float.class, float.class, int.class);
        } catch (ReflectiveOperationException absent) {
            smoothFont = null;
        }
    }

    private String tr(String key) {
        return LangSAAE.tr("saae.multi." + key);
    }

    @Override
    public void initGui() {
        xSize = width;
        ySize = height;
        super.initGui();
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (editor != null) editor.updateCursorCounter();
        if (addSearch != null) addSearch.updateCursorCounter();
        if (drainField != null) drainField.updateCursorCounter();
    }

    private void text(String s, int x, int y, int room, int color, float size, boolean centered) {
        if (s == null || s.isEmpty()) return;
        float w = fontRendererObj.getStringWidth(s);
        boolean smooth = false;
        if (smoothFont != null) {
            try {
                smooth = ((Boolean) smoothSupports.invoke(smoothFont, s)).booleanValue();
                if (smooth) w = ((Float) smoothWidth.invoke(smoothFont, s)).floatValue();
            } catch (ReflectiveOperationException ex) {
                smooth = false;
                smoothFont = null;
            }
        }
        float k = Math.min(size, room / Math.max(1F, w));
        GL11.glPushMatrix();
        GL11.glTranslatef(x + (centered ? (room - w * k) / 2F : 0F), y, 0);
        GL11.glScalef(k, k, 1);
        if (smooth) {
            try {
                smoothDraw.invoke(smoothFont, s, Float.valueOf(0F), Float.valueOf(0F), Integer.valueOf(color));
            } catch (ReflectiveOperationException ex) {
                smooth = false;
                smoothFont = null;
            }
        }
        if (!smooth) fontRendererObj.drawString(s, 0, 0, color);
        GL11.glPopMatrix();
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void label(String s, int x, int y, int room, int color) {
        text(s, x, y, room, color, 1, false);
    }

    private void center(String s, int x, int y, int room, int color) {
        text(s, x, y, room, color, 1, true);
    }

    private void box(int x, int y, int w, int h, boolean selected) {
        boxColored(x, y, w, h, selected ? GOLD : EDGE, selected ? 0xd3264143 : 0xc6102629);
    }

    private void boxColored(int x, int y, int w, int h, int edge, int fill) {
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        drawRect(x + 1, y, x + w - 1, y + 1, edge);
        drawRect(x + 1, y + h - 1, x + w - 1, y + h, edge);
        drawRect(x, y + 1, x + 1, y + h - 1, edge);
        drawRect(x + w - 1, y + 1, x + w, y + h - 1, edge);
    }

    private static final class Hit {
        final int id, x, y, w, h;
        Hit(int id, int x, int y, int w, int h) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
        boolean contains(float a, float b) {
            return a >= x && b >= y && a < x + w && b < y + h;
        }
    }

    private void button(int id, String name, int x, int y, int w, int h, boolean selected) {
        box(x, y, w, h, selected);
        center(name, x + 2, y + (h - 10) / 2, w - 4, selected ? GOLD : WHITE);
        hits.add(new Hit(id, x, y, w, h));
    }

    private void accentButton(int id, String name, int x, int y, int w, int h, int edge, int fill, int txtCol) {
        boxColored(x, y, w, h, edge, fill);
        center(name, x + 2, y + (h - 10) / 2, w - 4, txtCol);
        hits.add(new Hit(id, x, y, w, h));
    }

    private void icon(ItemStack s, int x, int y, int size, boolean offline) {
        if (s == null) return;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glScalef(size / 16F, size / 16F, 1);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), s, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        if (offline) drawRect(0, 0, 16, 16, 0x92767d7d);
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

    private static ItemStack controller(int section, int lines) {
        if (section == 3) return new ItemStack(ModSAAE.disposalTank);
        Block block = section == 0 ? ModBlocks.factoryAdv : section == 1 ? ModBlocks.factoryChemAdv
                : lines == 1 ? ModBlocks.factoryElec : ModBlocks.factoryElecAdv;
        return new ItemStack(block, 1, BlockFactorySC.CONTROLLER);
    }

    private void productIcon(int line, int x, int y) {
        if (line >= TileMultiControllerSA.CHEMISTRY) {
            GuiStyleSA.fluid(mc, TileEntityFactoryChemAdvSC.fluid(line - TileMultiControllerSA.CHEMISTRY + 1), x, y, 16, 16);
        } else {
            icon(container.tile.product(line), x, y, 16, false);
        }
    }

    private int value(NBTTagCompound n, String key, int index) {
        int[] values = n.getIntArray(key);
        return index < values.length ? values[index] : 0;
    }

    private static String fluidDisplayName(String fluidName) {
        Fluid f = FluidRegistry.getFluid(fluidName);
        return f == null ? fluidName : f.getLocalizedName(new FluidStack(f, 1));
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float f, int mx, int my) {
        NBTTagCompound n = container.data();
        hits.clear();
        scale = Math.min(width / (float) W, height / (float) H);
        left = (width - W * scale) / 2;
        top = (height - H * scale) / 2;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        GL11.glTranslatef(left, top, 0);
        GL11.glScalef(scale, scale, 1);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);

        text(LangSAAE.tr("tile.siliconageae2.multiController.name").toUpperCase(Locale.ROOT), 5, 3, 630, WHITE, 1.55F, true);
        box(4, 26, 145, 294, false);
        box(154, 26, 482, 294, false);
        center(tr("sections"), 8, 33, 137, WHITE);

        int section = n.getInteger("section"), y = 52;
        for (int i = 0; i < 5; i++) {
            if (value(n, "families", i) == 0) continue;
            boolean selected = i == section;
            box(9, y, 135, 34, selected);
            if (i == 1) icon(new ItemStack(net.minecraft.init.Items.potionitem), 15, y + 9, 16, false);
            else if (i == 3) icon(new ItemStack(ModSAAE.disposalTank), 15, y + 9, 16, false);
            else if (i == 4) icon(ModBlocks.bridge != null ? new ItemStack(ModBlocks.bridge, 1, com.sc.block.BlockBridgeSC.CONTROLLER)
                    : new ItemStack(ModSAAE.gateway), 15, y + 9, 16, false);
            else icon(container.tile.product(i == 0 ? 0 : TileMultiControllerSA.ELECTRONICS + 2), 15, y + 9, 16, false);
            label(tr("family" + i), 35, y + 11, 104, selected ? GOLD : WHITE);
            if (!hasModal()) hits.add(new Hit(50 + i, 9, y, 135, 34));
            y += 39;
        }

        if (section != 4) {
            String tab1 = section == 3 ? tr("disposal.rules") : tr("orders");
            String tab2 = (section == 3 ? tr("disposal.tanks") : tr("plants")) + " (" + n.getInteger("count") + ")";
            if (hasModal()) {
                box(158, 29, 79, 22, !plants);
                center(tab1, 160, 35, 75, !plants ? GOLD : WHITE);
                box(239, 29, 98, 22, plants);
                center(tab2, 241, 35, 94, plants ? GOLD : WHITE);
            } else {
                button(ORDERS, tab1, 158, 29, 79, 22, !plants);
                button(PLANTS, tab2, 239, 29, 98, 22, plants);
            }
        } else {
            box(158, 29, 160, 22, true);
            center(tr("family4") + " (" + n.getInteger("count") + ")", 160, 35, 156, GOLD);
        }

        if (n.hasKey("other")) merge(n);
        else if (n.getInteger("visible") == 0) center(tr("empty"), 160, 151, 470, MUTED);
        else if (section == 4) bridgesView(n);
        else if (section == 3) {
            if (plants) disposalTanks(n);
            else disposalRules(n);
        } else if (plants) factories(n, section);
        else orders(n, section);

        if (!hasModal()) {
            button(BACK, tr("back"), 253, 325, 134, 21, false);
        } else {
            hits.clear();
            if (addModal) drawAddModal(n);
            else if (drainModal) drawDrainModal(n);
        }

        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    private boolean hasModal() {
        return addModal || drainModal;
    }

    private void pager(int page, int pages, int x, int y, int prev, int next) {
        if (pages < 2) return;
        if (page > 0) button(prev, "<", x, y, 17, 16, false);
        center((page + 1) + "/" + pages, x + 19, y + 3, 33, MUTED);
        if (page + 1 < pages) button(next, ">", x + 54, y, 17, 16, false);
    }

    private boolean thousandStep() {
        return isCtrlKeyDown() && isShiftKeyDown();
    }

    private static String formatInt(long v) {
        String s = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append(' ');
            sb.append(s.charAt(i));
        }
        return (v < 0 ? "-" : "") + sb.toString();
    }

    private static String formatChem(long mb, boolean buckets) {
        if (!buckets) return formatInt(mb);
        long whole = mb / 1000L;
        long rem = Math.abs(mb % 1000L);
        if (rem == 0) return formatInt(whole);
        long tenths = rem / 100L;
        return tenths == 0 ? formatInt(whole) : (formatInt(whole) + "." + tenths);
    }

    // ---------- Orders section (ore / chemistry / electronics) ----------

    private void orders(NBTTagCompound n, int section) {
        boolean chem = section == 1;
        label(tr("products" + section), 163, 60, 152, GOLD);
        if (chem) {
            button(UNIT_MB, tr("unit.mb"), 320, 56, 44, 18, !chemBuckets);
            button(UNIT_BUCKETS, tr("unit.buckets"), 367, 56, 64, 18, chemBuckets);
        }
        text(tr(!n.getBoolean("online") ? "offline" : n.getBoolean("leader") ? "leader" : "passive"), 440, 60, 190, MUTED, 1, true);
        String[] keys = { "product", "stock", "keep", "cpu", "work", "plants" };
        int[] col = { 160, 302, 358, 455, 520, 578, 631 };
        box(159, 79, 473, 181, false);
        for (int i = 0; i < keys.length; i++) {
            center(tr(keys[i]), col[i] + 2, 89, col[i + 1] - col[i] - 4, WHITE);
            if (i > 0) drawRect(col[i], 80, col[i] + 1, 259, EDGE);
        }
        int first = n.getInteger("first"), end = n.getInteger("start") + n.getInteger("length");
        boolean thousand = thousandStep();
        int buttonWidth = thousand ? (chem && !chemBuckets ? 24 : 30) : 15;
        String minusLbl = thousand ? (chem && !chemBuckets ? "-1M" : "-1 000") : "-";
        String plusLbl = thousand ? (chem && !chemBuckets ? "+1M" : "+1 000") : "+";
        for (int r = 0; r < 4 && first + r < end; r++) {
            int l = first + r, y = 107 + 38 * r;
            drawRect(160, y, 631, y + 1, EDGE);
            productIcon(l, 164, y + 11);
            label(container.tile.productName(l), 184, y + 14, 115, value(n, "available", l) > 0 ? WHITE : MUTED);
            long st = value(n, "stock", l), kp = value(n, "keep", l), ord = value(n, "orders", l), asg = value(n, "assigned", l);
            center(chem ? formatChem(st, chemBuckets) : "" + st, 304, y + 14, 52, WHITE);
            button(r, minusLbl, 361, y + 8, buttonWidth, 20, false);
            center(chem ? formatChem(kp * 1000L, chemBuckets) : "" + kp, 362 + buttonWidth, y + 14, 89 - 2 * buttonWidth, WHITE);
            button(4 + r, plusLbl, 452 - buttonWidth, y + 8, buttonWidth, 20, false);
            String ordText = chem ? formatChem(ord, chemBuckets) : "" + ord;
            if (ord > 0) {
                center(ordText, 457, y + 14, 42, GOLD);
                accentButton(ContainerMultiControllerSA.CANCEL_BASE + r, "x", 501, y + 9, 16, 18, RED, 0xd34a1a1a, RED);
            } else {
                center(ordText, 457, y + 14, 61, MUTED);
            }
            center(chem ? formatChem(asg, chemBuckets) : "" + asg, 522, y + 14, 54, WHITE);
            center("" + value(n, "available", l), 580, y + 14, 49, WHITE);
        }
        if (chem) {
            label(tr(chemBuckets ? "units.buckets" : "units.mb"), 163, 265, 380, MUTED);
            label(tr(chemBuckets ? "step.buckets" : "step.mb"), 163, 296, 380, MUTED);
        } else {
            label(tr("step"), 163, 296, 350, MUTED);
        }
        pager(n.getInteger("productPage"), n.getInteger("pages"), 554, 292, 35, 36);
    }

    // ---------- Disposal section (section == 3) ----------

    private void disposalRules(NBTTagCompound n) {
        label(tr("disposal.title"), 163, 60, 198, GOLD);
        button(UNIT_MB, tr("unit.mb"), 364, 56, 38, 18, !chemBuckets);
        button(UNIT_BUCKETS, tr("unit.buckets"), 405, 56, 54, 18, chemBuckets);

        boolean enabled = n.getBoolean("disposalEnabled");
        accentButton(DISP_TOGGLE, tr(enabled ? "disposal.active" : "disposal.paused"),
                463, 56, 74, 18,
                enabled ? GREEN : GOLD,
                enabled ? 0xd3163b2a : 0xd33d2e14,
                enabled ? GREEN : GOLD);
        accentButton(DISP_ADD, tr("disposal.add"),
                541, 56, 90, 18,
                CYAN, 0xd3143844, WHITE);

        String[] headers = { "disposal.col.fluid", "stock", "disposal.col.max", "disposal.col.auto", "disposal.col.drain", "" };
        int[] col = { 160, 276, 344, 452, 504, 608, 631 };
        box(159, 79, 473, 181, false);
        for (int i = 0; i < headers.length; i++) {
            if (!headers[i].isEmpty()) {
                center(tr(headers[i]), col[i] + 2, 89, col[i + 1] - col[i] - 4, WHITE);
            } else {
                center("x", col[i] + 2, 89, col[i + 1] - col[i] - 4, MUTED);
            }
            if (i > 0) drawRect(col[i], 80, col[i] + 1, 259, EDGE);
        }

        NBTTagList rules = n.getTagList("dRules", 10);
        int first = n.getInteger("first");
        for (int i = 0; i < 4; i++) {
            visibleRuleFluids[i] = "";
            visibleRuleMax[i] = 0;
        }

        if (rules.tagCount() == 0) {
            center(tr("disposal.empty"), 164, 165, 462, MUTED);
        } else {
            boolean thousand = thousandStep();
            int bw = thousand ? (!chemBuckets ? 22 : 28) : 14;
            String minusLbl = thousand ? (!chemBuckets ? "-1M" : "-1 000") : "-";
            String plusLbl = thousand ? (!chemBuckets ? "+1M" : "+1 000") : "+";

            long now = System.currentTimeMillis();
            if (!confirmZeroFluid.isEmpty() && now - confirmZeroTime > 3000L) {
                confirmZeroFluid = "";
            }

            for (int r = 0; r < 4 && first + r < rules.tagCount(); r++) {
                NBTTagCompound rt = rules.getCompoundTagAt(first + r);
                String fn = rt.getString("fluid");
                visibleRuleFluids[r] = fn;
                long stock = rt.getLong("stock");
                int maxB = rt.getInteger("max");
                visibleRuleMax[r] = maxB;
                boolean autoOn = rt.getBoolean("auto");
                long drainOrd = rt.getLong("drain");
                boolean toZero = rt.getBoolean("zero");
                int keepFloor = rt.getInteger("keepFloor");

                Integer draftObj = draftMaxBuckets.get(fn);
                boolean hasDraft = draftObj != null && draftObj.intValue() != maxB;
                if (draftObj != null && draftObj.intValue() == maxB) {
                    draftMaxBuckets.remove(fn);
                }
                int shownMaxB = hasDraft ? draftObj.intValue() : maxB;

                int y = 107 + 38 * r;
                drawRect(160, y, 631, y + 1, EDGE);
                Fluid fl = FluidRegistry.getFluid(fn);
                if (fl != null) {
                    GuiStyleSA.fluid(mc, fl, 164, y + 11, 16, 16);
                }
                label(fluidDisplayName(fn), 183, y + 14, 91, WHITE);
                center(formatChem(stock, chemBuckets), 278, y + 14, 64, WHITE);

                // Max column (local draft on -/+, click number to type directly)
                button(DISP_MINUS_BASE + r, minusLbl, 347, y + 8, bw, 20, false);
                int numX = 348 + bw;
                int numW = 102 - 2 * bw;
                if (hasDraft) {
                    boxColored(numX, y + 8, numW, 20, GOLD, 0x992e2210);
                }
                String maxText = shownMaxB <= 0 ? tr("disposal.off") : formatChem((long) shownMaxB * 1000L, chemBuckets);
                boolean clampedByKeep = !hasDraft && maxB > 0 && keepFloor > maxB;
                int maxColor = hasDraft ? GOLD : (maxB <= 0 ? MUTED : (clampedByKeep ? GOLD : (autoOn ? WHITE : MUTED)));
                center(maxText, numX + 1, y + 14, numW - 2, maxColor);
                hits.add(new Hit(DISP_MAX_EDIT_BASE + r, numX, y + 8, numW, 20));
                button(DISP_PLUS_BASE + r, plusLbl, 450 - bw, y + 8, bw, 20, false);

                // Auto column: "Start/Apply" if draft pending, otherwise per-row "On / Off" toggle
                if (hasDraft) {
                    String applyLbl = shownMaxB > 0 ? tr("disposal.start.short") : tr("disposal.apply");
                    accentButton(DISP_AUTO_BASE + r, applyLbl, 455, y + 8, 46, 20,
                            GOLD, 0xd34a3010, GOLD);
                } else if (maxB > 0) {
                    if (autoOn) {
                        accentButton(DISP_AUTO_BASE + r, tr("disposal.auto.on"), 455, y + 8, 46, 20,
                                GREEN, 0xd3163b2a, GREEN);
                    } else {
                        button(DISP_AUTO_BASE + r, tr("disposal.auto.off"), 455, y + 8, 46, 20, false);
                    }
                } else {
                    center("-", 455, y + 14, 46, MUTED);
                }

                // Drain column
                long effectiveMaxMb = Math.max((long) maxB * 1000L, (long) keepFloor * 1000L);
                long excess = (autoOn && maxB > 0 && stock > effectiveMaxMb) ? (stock - effectiveMaxMb) : 0L;
                if (toZero || drainOrd > 0L) {
                    String prog = toZero ? tr("disposal.tozero") : ("-" + formatChem(drainOrd, chemBuckets));
                    center(prog, 507, y + 14, 54, GOLD);
                    accentButton(DISP_STOP_BASE + r, tr("disposal.stop"), 563, y + 8, 42, 20, RED, 0xd33d1a1a, RED);
                } else if (enabled && excess > 0L) {
                    center("-" + formatChem(excess, chemBuckets), 507, y + 14, 54, GOLD);
                    accentButton(DISP_STOP_AUTO_BASE + r, tr("disposal.stop"), 563, y + 8, 42, 20, RED, 0xd33d1a1a, RED);
                } else {
                    button(DISP_DRAIN_BASE + r, tr("disposal.drain"), 507, y + 8, 56, 20, false);
                    boolean confirming = fn.equals(confirmZeroFluid);
                    if (confirming) {
                        accentButton(DISP_ZERO_BASE + r, tr("disposal.sure"), 566, y + 8, 39, 20, RED, 0xd34a1c1c, GOLD);
                    } else {
                        button(DISP_ZERO_BASE + r, tr("disposal.zero"), 566, y + 8, 39, 20, false);
                    }
                }

                // Remove row button
                button(DISP_DEL_BASE + r, "x", 611, y + 8, 17, 20, false);
            }
        }

        int onlineTanks = n.getInteger("disposalOnline");
        int totalRate = n.getInteger("disposalRate");
        boolean even = !n.hasKey("disposalEven") || n.getBoolean("disposalEven");
        String rateText = chemBuckets ? (formatChem(totalRate, true) + " B/с") : (formatInt(totalRate) + " мБ/с");
        label(LangSAAE.tr("saae.multi.disposal.summary",
                tr(chemBuckets ? "unit.buckets" : "unit.mb"),
                Integer.valueOf(onlineTanks), rateText), 163, 267, 329, MUTED);
        accentButton(DISP_MODE, tr(even ? "disposal.mode.even" : "disposal.mode.order"),
                496, 263, 135, 18,
                even ? CYAN : GOLD,
                even ? 0xd3143844 : 0xd33d2e14,
                even ? CYAN : GOLD);
        label(tr(chemBuckets ? "step.buckets" : "step.mb"), 163, 296, 380, MUTED);
        pager(n.getInteger("productPage"), n.getInteger("pages"), 554, 292, 35, 36);
    }

    private void disposalTanks(NBTTagCompound n) {
        box(158, 55, 167, 260, false);
        box(329, 55, 303, 260, false);
        center(tr("disposal.tanklist"), 160, 63, 163, WHITE);
        int page = n.getInteger("page");
        ItemStack tankIcon = new ItemStack(ModSAAE.disposalTank);
        for (int i = 0; i < 4; i++) {
            NBTTagCompound row = n.getCompoundTag("row" + i);
            if (!row.hasKey("id")) continue;
            int y = 81 + 49 * i;
            boolean chosen = row.getString("id").equals(n.getString("selected"));
            String title = row.getString("name");
            if (title.isEmpty()) title = tr("disposal.tankname") + " №" + (page * 4 + i + 1);
            boolean online = row.getBoolean("online");
            box(163, y, 157, 46, chosen);
            icon(tankIcon, 168, y + 10, 25, !online);
            label(title, 198, y + 3, 118, WHITE);
            label(tr(row.getBoolean("detach") ? "draining" : online ? "online" : "offline"), 198, y + 17, 118, online ? GREEN : RED);
            label(row.getString("pos"), 198, y + 31, 118, MUTED);
            hits.add(new Hit(20 + i, 163, y, 157, 46));
            if (chosen) disposalTankDetails(row, title, tankIcon);
        }
        pager(page, (n.getInteger("visible") + 3) / 4, 204, 290, 16, 17);
    }

    private void disposalTankDetails(NBTTagCompound row, String title, ItemStack tankIcon) {
        boolean online = row.getBoolean("online");
        icon(tankIcon, 337, 64, 28, !online);
        if (editor != null && !editingId.equals(row.getString("id"))) editor = null;
        if (editor == null) {
            text(title, 371, 61, 249, WHITE, 1.25F, false);
            hits.add(new Hit(RENAME, 369, 57, 253, 23));
        } else {
            editor.drawTextBox();
        }
        label(tankIcon.getDisplayName(), 371, 81, 253, MUTED);

        box(334, 108, 292, 132, false);
        label(tr("disposal.status") + " " + tr(online ? "online" : "offline"), 344, 118, 272, online ? GREEN : RED);
        label(tr("disposal.pos") + " " + row.getString("pos"), 344, 138, 272, MUTED);
        String capStr = chemBuckets
                ? (formatChem(TileDisposalTankSA.RATE_PER_SECOND, true) + " B/с")
                : (formatInt(TileDisposalTankSA.RATE_PER_SECOND) + " мБ/с");
        label(tr("disposal.maxrate") + " " + capStr, 344, 158, 272, WHITE);

        int rate = row.getInteger("rate");
        String lf = row.getString("lastFluid");
        if (online && rate > 0 && !lf.isEmpty()) {
            String rStr = chemBuckets ? (formatChem(rate, true) + " B/с") : (formatInt(rate) + " мБ/с");
            label(tr("disposal.now") + " " + fluidDisplayName(lf) + " (" + rStr + ")", 344, 182, 272, GOLD);
        } else {
            label(tr("disposal.now") + " " + tr("state14"), 344, 182, 272, MUTED);
        }
        button(24, tr("detach"), 506, 286, 118, 21, false);
    }

    // ---------- Add Fluid Modal ----------

    private void rebuildAddCandidates(NBTTagCompound n) {
        Set<String> existing = new HashSet<String>();
        NBTTagList rules = n.getTagList("dRules", 10);
        for (int i = 0; i < rules.tagCount(); i++) {
            existing.add(rules.getCompoundTagAt(i).getString("fluid"));
        }
        Map<String, Long> meMap = new HashMap<String, Long>();
        NBTTagList meList = n.getTagList("meFluids", 10);
        for (int i = 0; i < meList.tagCount(); i++) {
            NBTTagCompound ft = meList.getCompoundTagAt(i);
            meMap.put(ft.getString("f"), Long.valueOf(ft.getLong("amt")));
        }

        String q = addSearch == null ? "" : addSearch.getText().trim().toLowerCase(Locale.ROOT);
        List<PickCandidate> list = new ArrayList<PickCandidate>();
        for (Map.Entry<String, Fluid> e : FluidRegistry.getRegisteredFluids().entrySet()) {
            String fn = e.getKey();
            Fluid fl = e.getValue();
            if (fl == null || existing.contains(fn)) continue;
            String disp = fl.getLocalizedName(new FluidStack(fl, 1));
            if (!q.isEmpty()) {
                if (!disp.toLowerCase(Locale.ROOT).contains(q) && !fn.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
            }
            Long amt = meMap.get(fn);
            list.add(new PickCandidate(fn, disp, amt == null ? 0L : amt.longValue()));
        }
        Collections.sort(list, new Comparator<PickCandidate>() {
            @Override
            public int compare(PickCandidate a, PickCandidate b) {
                if (a.stockMb > 0L != b.stockMb > 0L) return a.stockMb > 0L ? -1 : 1;
                if (a.stockMb != b.stockMb) return a.stockMb > b.stockMb ? -1 : 1;
                return a.displayName.compareToIgnoreCase(b.displayName);
            }
        });
        addCandidates = list;
        int pages = Math.max(1, (addCandidates.size() + 5) / 6);
        if (addPage >= pages) addPage = pages - 1;
        if (addPage < 0) addPage = 0;
    }

    private void drawAddModal(NBTTagCompound n) {
        rebuildAddCandidates(n);
        drawRect(0, 0, W, H, 0xaa000000);
        int mx = 145, my = 44, mw = 350, mh = 262;
        boxColored(mx, my, mw, mh, CYAN, 0xee0f2228);
        center(tr("disposal.add.title"), mx + 6, my + 8, mw - 12, GOLD);

        // Search input box
        boxColored(mx + 14, my + 26, mw - 28, 20, EDGE, 0xff091418);
        if (addSearch != null) {
            addSearch.xPosition = mx + 18;
            addSearch.yPosition = my + 32;
            addSearch.drawTextBox();
        }
        if (addSearch == null || addSearch.getText().isEmpty()) {
            label(tr("disposal.add.search"), mx + 20, my + 32, mw - 40, 0xff5a7a7c);
        }

        // List of 6 candidates
        int start = addPage * 6;
        if (addCandidates.isEmpty()) {
            center(tr("disposal.add.none"), mx + 14, my + 125, mw - 28, MUTED);
        } else {
            for (int i = 0; i < 6 && start + i < addCandidates.size(); i++) {
                PickCandidate pc = addCandidates.get(start + i);
                int ry = my + 54 + i * 28;
                boxColored(mx + 14, ry, mw - 28, 25, pc.stockMb > 0L ? EDGE : 0xff243d40, 0xd0112830);
                Fluid fl = FluidRegistry.getFluid(pc.fluidName);
                if (fl != null) GuiStyleSA.fluid(mc, fl, mx + 20, ry + 5, 16, 16);
                label(pc.displayName, mx + 42, ry + 8, 178, WHITE);
                if (pc.stockMb > 0L) {
                    String vol = formatChem(pc.stockMb, chemBuckets) + (chemBuckets ? " B" : " мБ");
                    center(vol, mx + 224, ry + 8, 104, CYAN);
                } else {
                    center("0", mx + 224, ry + 8, 104, MUTED);
                }
                hits.add(new Hit(MODAL_PICK_BASE + i, mx + 14, ry, mw - 28, 25));
            }
        }

        int pages = Math.max(1, (addCandidates.size() + 5) / 6);
        pager(addPage, pages, mx + 14, my + mh - 28, MODAL_PREV, MODAL_NEXT);
        button(MODAL_CLOSE, tr("back"), mx + mw - 104, my + mh - 30, 90, 20, false);
    }

    // ---------- Manual Drain Amount Modal ----------

    private void drawDrainModal(NBTTagCompound n) {
        drawRect(0, 0, W, H, 0xaa000000);
        int mx = 165, my = 68, mw = 310, mh = 208;
        boxColored(mx, my, mw, mh, CYAN, 0xee0f2228);
        center(tr(modalForMax ? "disposal.max.title" : "disposal.drain.title"), mx + 6, my + 8, mw - 12, GOLD);

        // Fluid info header
        boxColored(mx + 14, my + 26, mw - 28, 30, EDGE, 0xff0a181e);
        Fluid fl = FluidRegistry.getFluid(drainFluid);
        if (fl != null) GuiStyleSA.fluid(mc, fl, mx + 20, my + 33, 16, 16);
        label(fluidDisplayName(drainFluid), mx + 42, my + 30, 220, WHITE);
        long curStock = stockInSnapshot(n, drainFluid);
        label(tr("stock") + ": " + formatChem(curStock, drainInBuckets) + (drainInBuckets ? " B" : " мБ"),
                mx + 42, my + 42, 220, CYAN);

        // Input + unit buttons
        boxColored(mx + 14, my + 64, 164, 20, CYAN, 0xff091418);
        if (drainField != null) {
            drainField.xPosition = mx + 18;
            drainField.yPosition = my + 70;
            drainField.drawTextBox();
        }
        button(MODAL_UNIT_MB, tr("unit.mb"), mx + 184, my + 64, 48, 20, !drainInBuckets);
        button(MODAL_UNIT_B, tr("unit.buckets"), mx + 236, my + 64, 60, 20, drainInBuckets);

        long mb = parsedDrainMb();
        String conv;
        if (modalForMax && mb <= 0L) {
            conv = "= " + tr("disposal.off");
        } else {
            conv = drainInBuckets ? ("= " + formatInt(mb) + " мБ") : ("= " + formatChem(mb, true) + " B");
        }
        label(conv, mx + 16, my + 89, mw - 32, MUTED);

        // Step rows
        long[] steps = drainInBuckets ? DRAIN_STEPS_B : DRAIN_STEPS_MB;
        int bw = 68, gap = 3;
        for (int i = 0; i < 4; i++) {
            int bx = mx + 14 + i * (bw + gap);
            String ps = steps[i] >= 1000000L ? "+1M" : ("+" + formatInt(steps[i]));
            String ms = steps[i] >= 1000000L ? "-1M" : ("-" + formatInt(steps[i]));
            button(MODAL_STEP_PLUS + i, ps, bx, my + 106, bw, 20, false);
            button(MODAL_STEP_MINUS + i, ms, bx, my + 130, bw, 20, false);
        }

        button(MODAL_CLOSE, tr("disposal.cancel"), mx + 14, my + mh - 32, 130, 22, false);
        if (modalForMax) {
            String okLbl = mb > 0L ? tr("disposal.start") : tr("disposal.apply");
            accentButton(MODAL_CONFIRM, okLbl, mx + mw - 144, my + mh - 32, 130, 22,
                    mb > 0L ? GREEN : CYAN, mb > 0L ? 0xd3163b2a : 0xd3143844, mb > 0L ? GREEN : WHITE);
        } else {
            accentButton(MODAL_CONFIRM, tr("disposal.drain"), mx + mw - 144, my + mh - 32, 130, 22,
                    mb > 0 ? GOLD : EDGE, mb > 0 ? 0xd34a2e14 : 0xd31a2629, mb > 0 ? GOLD : MUTED);
        }
    }

    private long stockInSnapshot(NBTTagCompound n, String fn) {
        NBTTagList rules = n.getTagList("dRules", 10);
        for (int i = 0; i < rules.tagCount(); i++) {
            NBTTagCompound rt = rules.getCompoundTagAt(i);
            if (fn.equals(rt.getString("fluid"))) return rt.getLong("stock");
        }
        return 0L;
    }

    private long parsedDrainRaw() {
        if (drainField == null) return 0L;
        String t = drainField.getText().trim();
        if (t.isEmpty()) return 0L;
        try {
            return Math.max(0L, Long.parseLong(t));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private long parsedDrainMb() {
        long raw = parsedDrainRaw();
        long mb = drainInBuckets ? raw * 1000L : raw;
        return Math.min(mb, 1000000000L);
    }

    private void adjustDrain(long delta) {
        long cur = parsedDrainRaw();
        long min = modalForMax ? 0L : 1L;
        long max = drainInBuckets ? 1000000L : 1000000000L;
        long next = Math.max(min, Math.min(max, cur + delta));
        if (drainField != null) drainField.setText(Long.toString(next));
    }

    // ---------- Factories & Merge ----------

    private void factories(NBTTagCompound n, int section) {
        box(158, 55, 167, 260, false);
        box(329, 55, 303, 260, false);
        center(tr("list"), 160, 63, 163, WHITE);
        int page = n.getInteger("page");
        for (int i = 0; i < 4; i++) {
            NBTTagCompound row = n.getCompoundTag("row" + i);
            if (!row.hasKey("id")) continue;
            int y = 81 + 49 * i;
            boolean chosen = row.getString("id").equals(n.getString("selected"));
            String title = row.getString("name");
            if (title.isEmpty()) title = tr("factory") + " №" + (page * 4 + i + 1);
            boolean online = row.getBoolean("online");
            ItemStack block = controller(section, row.getInteger("lines"));
            box(163, y, 157, 46, chosen);
            icon(block, 168, y + 10, 25, !online);
            label(title, 198, y + 3, 118, WHITE);
            label(tr(row.getBoolean("detach") ? "draining" : online ? "online" : "offline"), 198, y + 17, 118, online ? GREEN : RED);
            label(row.getString("pos"), 198, y + 31, 118, MUTED);
            hits.add(new Hit(20 + i, 163, y, 157, 46));
            if (chosen) details(n, row, title, block);
        }
        pager(page, (n.getInteger("visible") + 3) / 4, 204, 290, 16, 17);
    }

    private void details(NBTTagCompound n, NBTTagCompound row, String title, ItemStack block) {
        boolean online = row.getBoolean("online");
        icon(block, 337, 64, 28, !online);
        if (editor != null && !editingId.equals(row.getString("id"))) editor = null;
        if (editor == null) {
            text(title, 371, 61, 249, WHITE, 1.25F, false);
            hits.add(new Hit(RENAME, 369, 57, 253, 23));
        } else editor.drawTextBox();
        label(block.getDisplayName(), 371, 81, 253, MUTED);
        if (online) {
            box(334, 104, 292, 140, false);
            label(tr("line"), 341, 110, 125, WHITE);
            label(tr("status"), 482, 110, 140, WHITE);
            int start = row.getInteger("offset"), length = row.getInteger("lines");
            int pg = Math.min(n.getInteger("productPage"), (length - 1) / 4);
            for (int r = 0; r < 4 && pg * 4 + r < length; r++) {
                int l = start + pg * 4 + r, y = 125 + r * 29, missing = row.getInteger("missing" + l), state = row.getInteger("state" + l);
                int lack = row.hasKey("lack" + l) ? row.getInteger("lack" + l) : -1;
                int tcraft = row.getInteger("tcraft" + l);
                drawRect(335, y, 625, y + 1, EDGE);
                productIcon(l, 339, y + 6);
                label(container.tile.productName(l), 358, y + 9, 117, WHITE);
                String reason;
                int color;
                if (missing >= 0) {
                    reason = LangSAAE.tr("sc.gui.factory.line.state.nomachine",
                            LangSAAE.tr(row.hasKey("machine" + l) ? row.getString("machine" + l) + ".name" : "sc.gui.factory.line.kinds." + missing));
                    color = MUTED;
                } else if (state == 3 || state == 4 || state == 5) {
                    reason = tr("state" + state);
                    color = state == 4 ? RED : GOLD;
                } else if (tcraft > 0) {
                    reason = LangSAAE.tr("saae.multi.toolcraft", LangSAAE.tr("sc.gui.factory.elec.tool." + (tcraft - 1)));
                    color = CYAN;
                } else if (lack >= 0) {
                    reason = LangSAAE.tr("sc.gui.factory.chips.state.lacks", LangSAAE.tr("sc.gui.factory.chips.of." + lack));
                    color = GOLD;
                } else {
                    reason = tr("state" + state);
                    color = state == 13 ? GREEN : state >= 3 && state <= 12 ? GOLD : MUTED;
                }
                label(reason, 481, y + 9, 140, color);
            }
            pager(pg, (length + 3) / 4, 548, 249, 35, 36);
        } else {
            label(tr("unknown"), 340, 136, 278, MUTED);
            label(row.getString("pos"), 340, 159, 278, WHITE);
        }
        button(24, tr("detach"), 506, 286, 118, 21, false);
    }

    private void bridgesView(NBTTagCompound n) {
        box(158, 56, 170, 258, false);
        box(334, 56, 298, 258, false);
        center(tr("bridge.list"), 162, 62, 162, WHITE);
        String chosen = n.getString("selected");
        if (!chosen.equals(bridgeLastId)) {
            bridgeLastId = chosen;
            bridgeBmIdx = 0;
        }
        NBTTagCompound row = n.getCompoundTag("row0");
        int page = n.getInteger("page"), shown = Math.min(4, Math.max(0, n.getInteger("visible") - page * 4));
        ItemStack bridgeIcon = ModBlocks.bridge != null
                ? new ItemStack(ModBlocks.bridge, 1, com.sc.block.BlockBridgeSC.CONTROLLER)
                : new ItemStack(ModSAAE.gateway);
        for (int i = 0; i < shown; i++) {
            NBTTagCompound r = n.getCompoundTag("row" + i);
            boolean sel = chosen.equals(r.getString("id"));
            if (sel) row = r;
            int ry = 80 + i * 50;
            box(163, ry, 160, 44, sel);
            boolean on = r.getBoolean("online");
            icon(bridgeIcon, 168, ry + 11, 20, !on);
            String title = r.getString("name");
            if (title.isEmpty()) {
                title = LangSAAE.tr(r.getInteger("kind") == com.sc.bridge.BridgeMathSC.SPACE
                        ? "saae.bridge.kind.space" : "saae.bridge.kind.ground") + " #" + (page * 4 + i + 1);
            }
            label(title, 193, ry + 4, 126, sel ? GOLD : WHITE);
            String st = on ? GuiBridgeGatewaySA.bridgeStatusText(r) : tr("offline");
            int stCol = on ? GuiBridgeGatewaySA.bridgeStatusColor(r) : RED;
            label(st, 193, ry + 17, 126, stCol);
            label(r.getString("pos"), 193, ry + 30, 126, MUTED);
            hits.add(new Hit(20 + i, 163, ry, 160, 44));
        }
        pager(page, (n.getInteger("visible") + 3) / 4, 206, 286, 16, 17);

        if (shown == 0) {
            return;
        }
        boolean on = row.getBoolean("online");
        icon(bridgeIcon, 342, 62, 22, !on);
        String name = row.getString("name");
        if (name.isEmpty()) {
            name = LangSAAE.tr(row.getInteger("kind") == com.sc.bridge.BridgeMathSC.SPACE
                    ? "saae.bridge.kind.space" : "saae.bridge.kind.ground");
        }
        if (editor != null && editingId.equals(row.getString("id"))) {
            editor.drawTextBox();
        } else {
            label(name, 370, 62, 160, WHITE);
            hits.add(new Hit(RENAME, 370, 58, 160, 18));
        }
        String kindLabel = LangSAAE.tr(row.getInteger("kind") == com.sc.bridge.BridgeMathSC.SPACE
                ? "saae.bridge.kind.space" : "saae.bridge.kind.ground");
        label(kindLabel + " | " + row.getString("pos"), 370, 75, 255, MUTED);

        if (!on || !row.getBoolean("hasBridge")) {
            label(tr("offline"), 342, 110, 280, RED);
            button(24, tr("detach"), 506, 286, 118, 21, false);
            return;
        }

        // Status + Power toggle
        label(GuiBridgeGatewaySA.bridgeStatusText(row), 342, 91, 190, GuiBridgeGatewaySA.bridgeStatusColor(row));
        boolean pwr = row.getBoolean("powerOn");
        accentButton(BR_POWER, LangSAAE.tr(pwr ? "saae.bridge.power_on" : "saae.bridge.power_off"),
                536, 88, 90, 17, pwr ? GREEN : EDGE, pwr ? 0xff163a37 : 0xff122325, pwr ? GREEN : MUTED);

        // EU bar + metrics
        long eu = row.getLong("eu"), euMax = Math.max(1L, row.getLong("euMax"));
        boxColored(342, 109, 174, 13, EDGE, 0xff091416);
        int euFill = (int) Math.min(172L, (eu * 172L) / euMax);
        if (euFill > 0) drawRect(343, 110, 343 + euFill, 121, 0xff2b9e8f);
        text("EU: " + GuiBridgeGatewaySA.formatEu(eu) + " / " + GuiBridgeGatewaySA.formatEu(euMax),
                346, 111, 166, WHITE, 0.9F, false);
        String metrics = LangSAAE.tr("saae.bridge.metrics",
                row.getInteger("stability"),
                String.format(Locale.ROOT, "%.1f", row.getInteger("heat") / 10.0),
                row.getInteger("wear"));
        text(metrics, 520, 111, 108, MUTED, 0.85F, false);

        // 6 Gas tanks in 2 columns x 3 rows
        int[] tanks = row.getIntArray("tanks");
        int[] caps = row.getIntArray("caps");
        int gMask = row.hasKey("gasMask") ? row.getInteger("gasMask") : 0x3F;
        for (int i = 0; i < com.sc.bridge.BridgeMathSC.GASES.length; i++) {
            int col = i / 3, r = i % 3;
            int gx = 342 + col * 144, gy = 127 + r * 26;
            boolean gOn = (gMask & (1 << i)) != 0;
            accentButton(BR_GAS_BASE + i, gOn ? "ON" : "OFF", gx, gy, 24, 22,
                    gOn ? GREEN : EDGE, gOn ? 0xff163a37 : 0xff122325, gOn ? GREEN : MUTED);
            int cur = i < tanks.length ? tanks[i] : 0;
            int cap = i < caps.length ? Math.max(1, caps[i]) : 1;
            long me = row.getLong("me" + i);
            text(GuiBridgeGatewaySA.gasShortName(i), gx + 27, gy, 62, gOn ? WHITE : MUTED, 0.85F, false);
            text("ME:" + GuiBridgeGatewaySA.formatMb(me), gx + 90, gy, 50, me > 0 ? GREEN : MUTED, 0.8F, false);
            boxColored(gx + 27, gy + 11, 112, 11, EDGE, 0xff091416);
            int gf = (int) Math.min(110L, ((long) cur * 110L) / cap);
            if (gf > 0) drawRect(gx + 28, gy + 12, 28 + gx + gf, gy + 21, gOn ? 0xff287e99 : 0xff3b4c50);
            text(GuiBridgeGatewaySA.formatMb(cur) + "/" + GuiBridgeGatewaySA.formatMb(cap),
                    gx + 30, gy + 12, 106, WHITE, 0.8F, false);
        }

        // Gateway gas modes row
        boolean feed = row.getBoolean("feed");
        boolean ac = row.getBoolean("autoCraft");
        boolean drain = row.getBoolean("drain");
        boolean gasOut = row.getBoolean("gasOut");
        accentButton(BR_FEED, LangSAAE.tr(feed ? "saae.gateway.feed_on" : "saae.gateway.feed_off"),
                342, 208, 92, 18, feed && !drain ? GREEN : EDGE, feed && !drain ? 0xff163a37 : 0xff122325,
                feed && !drain ? WHITE : MUTED);
        accentButton(BR_AUTOCRAFT, LangSAAE.tr(ac ? "saae.gateway.autocraft_on" : "saae.gateway.autocraft_off"),
                438, 208, 92, 18, ac && feed && !drain ? CYAN : EDGE, ac && feed && !drain ? 0xff163a37 : 0xff122325,
                ac && feed && !drain ? WHITE : MUTED);
        String drainLbl = drain && !gasOut ? LangSAAE.tr("saae.bridge.drain_blocked")
                : LangSAAE.tr(drain ? "saae.bridge.drain_on" : "saae.bridge.drain_off");
        accentButton(BR_DRAIN, drainLbl,
                534, 208, 92, 18, drain ? (gasOut ? GOLD : RED) : EDGE, drain ? 0xff2c2414 : 0xff122325,
                drain ? (gasOut ? GOLD : RED) : MUTED);

        // Target / bookmarks selector
        NBTTagList bms = row.getTagList("bookmarks", 10);
        int bmCount = bms.tagCount();
        if (bmCount > 0 && bridgeBmIdx >= bmCount) bridgeBmIdx = 0;
        String tgtStr;
        if (row.getBoolean("targetSet")) {
            int ty = row.getInteger("ty");
            String yTxt = ty == com.sc.tileentity.TileEntityBridgeControllerSC.AUTO_Y ? "auto" : String.valueOf(ty);
            tgtStr = LangSAAE.tr("saae.bridge.target", row.getInteger("tx"), yTxt, row.getInteger("tz"), row.getInteger("tdim"));
        } else {
            tgtStr = LangSAAE.tr("saae.bridge.target_none");
        }
        if (bmCount > 0) {
            button(BR_BM_PREV, "<", 342, 231, 18, 18, false);
            button(BR_BM_NEXT, ">", 362, 231, 18, 18, false);
            String bmName = bms.getCompoundTagAt(bridgeBmIdx).getString("n");
            String line = (bmName.isEmpty() ? "#" + (bridgeBmIdx + 1) : bmName) + " | " + tgtStr;
            text(line, 384, 235, 242, WHITE, 0.9F, false);
        } else {
            text(tgtStr, 342, 235, 284, MUTED, 0.9F, false);
        }

        // Portal control row + Detach
        boolean isOpen = row.getBoolean("open");
        accentButton(BR_OPEN_CLOSE, LangSAAE.tr(isOpen ? "saae.bridge.close" : "saae.bridge.open"),
                342, 255, 92, 22, isOpen ? RED : CYAN, isOpen ? 0xff3b1818 : 0xff14343c, WHITE);
        accentButton(BR_CALIBRATE, LangSAAE.tr("saae.bridge.calibrate"),
                438, 255, 92, 22, !row.getBoolean("calibrated") ? GOLD : EDGE, 0xff122325,
                !row.getBoolean("calibrated") ? GOLD : WHITE);
        accentButton(BR_REPAIR, LangSAAE.tr("saae.bridge.repair"),
                534, 255, 92, 22, row.getInteger("wear") > 0 ? GOLD : EDGE, 0xff122325,
                row.getInteger("wear") > 0 ? GOLD : WHITE);
        button(24, tr("detach"), 506, 286, 120, 21, false);
    }

    private void merge(NBTTagCompound n) {
        label(tr("conflict"), 164, 64, 455, GOLD);
        label(tr("against") + " " + n.getString("otherPos"), 164, 85, 455, MUTED);
        for (int r = 0; r < 4; r++) {
            int l = n.getInteger("first") + r, y = 110 + r * 32;
            label(container.tile.productName(l), 165, y + 4, 200, WHITE);
            boolean source = (n.getInteger("choices") & 1 << l) != 0;
            button(30 + r, tr(source ? "other" : "here") + " " + value(n, source ? "otherKeep" : "keep", l), 380, y, 180, 22, source);
        }
        button(34, tr("merge"), 165, 281, 300, 23, false);
        pager(n.getInteger("productPage"), 8, 551, 283, 35, 36);
    }

    // ---------- Input ----------

    @Override
    protected void mouseClicked(int mx, int my, int b) {
        if (b != 0 || scale <= 0) return;
        float sx = (mx - left) / scale;
        float sy = (my - top) / scale;

        if (addModal && addSearch != null) {
            addSearch.mouseClicked((int) sx, (int) sy, b);
        }
        if (drainModal && drainField != null) {
            drainField.mouseClicked((int) sx, (int) sy, b);
        }

        for (Hit hit : hits) {
            if (!hit.contains(sx, sy)) continue;
            int id = hit.id;
            if (hasModal()) {
                handleModalHit(id);
                return;
            }
            editor = null;
            if (id == BACK) {
                mc.thePlayer.closeScreen();
            } else if (id == RENAME) {
                NBTTagCompound n = container.data();
                editingId = n.getString("selected");
                editor = new GuiTextField(fontRendererObj, 370, 60, 243, 17);
                editor.setMaxStringLength(RenameFactorySA.MAX_NAME);
                for (int i = 0; i < 4; i++) {
                    NBTTagCompound row = n.getCompoundTag("row" + i);
                    if (editingId.equals(row.getString("id"))) editor.setText(row.getString("name"));
                }
                editor.setFocused(true);
            } else if (id == ORDERS || id == PLANTS) {
                plants = id == PLANTS;
            } else if (id == UNIT_MB) {
                chemBuckets = false;
            } else if (id == UNIT_BUCKETS) {
                chemBuckets = true;
            } else if (id == DISP_TOGGLE) {
                DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_TOGGLE, "", 0L);
            } else if (id == DISP_MODE) {
                DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_TOGGLE_MODE, "", 0L);
            } else if (id == DISP_ADD) {
                openAddModal();
            } else if (id >= DISP_MINUS_BASE && id < DISP_MINUS_BASE + 4) {
                int r = id - DISP_MINUS_BASE;
                String fn = visibleRuleFluids[r];
                if (!fn.isEmpty()) {
                    int mag = thousandStep() ? 1000 : isCtrlKeyDown() ? 100 : isShiftKeyDown() ? 10 : 1;
                    adjustDraftMax(fn, visibleRuleMax[r], -mag);
                }
            } else if (id >= DISP_PLUS_BASE && id < DISP_PLUS_BASE + 4) {
                int r = id - DISP_PLUS_BASE;
                String fn = visibleRuleFluids[r];
                if (!fn.isEmpty()) {
                    int mag = thousandStep() ? 1000 : isCtrlKeyDown() ? 100 : isShiftKeyDown() ? 10 : 1;
                    adjustDraftMax(fn, visibleRuleMax[r], mag);
                }
            } else if (id >= DISP_MAX_EDIT_BASE && id < DISP_MAX_EDIT_BASE + 4) {
                int r = id - DISP_MAX_EDIT_BASE;
                String fn = visibleRuleFluids[r];
                if (!fn.isEmpty()) {
                    Integer draftObj = draftMaxBuckets.get(fn);
                    int curB = draftObj != null ? draftObj.intValue() : visibleRuleMax[r];
                    openMaxModal(fn, curB);
                }
            } else if (id >= DISP_AUTO_BASE && id < DISP_AUTO_BASE + 4) {
                int r = id - DISP_AUTO_BASE;
                String fn = visibleRuleFluids[r];
                if (!fn.isEmpty()) {
                    Integer draftObj = draftMaxBuckets.get(fn);
                    if (draftObj != null && draftObj.intValue() != visibleRuleMax[r]) {
                        int targetB = draftObj.intValue();
                        draftMaxBuckets.remove(fn);
                        DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_SET_MAX, fn, targetB);
                    } else if (visibleRuleMax[r] > 0) {
                        DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_TOGGLE_AUTO, fn, 0L);
                    }
                }
            } else if (id >= DISP_STOP_AUTO_BASE && id < DISP_STOP_AUTO_BASE + 4) {
                String fn = visibleRuleFluids[id - DISP_STOP_AUTO_BASE];
                if (!fn.isEmpty()) {
                    DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_STOP_AUTO, fn, 0L);
                }
            } else if (id >= DISP_DRAIN_BASE && id < DISP_DRAIN_BASE + 4) {
                String fn = visibleRuleFluids[id - DISP_DRAIN_BASE];
                if (!fn.isEmpty()) openDrainModal(fn);
            } else if (id >= DISP_ZERO_BASE && id < DISP_ZERO_BASE + 4) {
                String fn = visibleRuleFluids[id - DISP_ZERO_BASE];
                if (!fn.isEmpty()) {
                    if (fn.equals(confirmZeroFluid)) {
                        confirmZeroFluid = "";
                        DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_DRAIN_ZERO, fn, 0L);
                    } else {
                        confirmZeroFluid = fn;
                        confirmZeroTime = System.currentTimeMillis();
                    }
                }
            } else if (id >= DISP_STOP_BASE && id < DISP_STOP_BASE + 4) {
                String fn = visibleRuleFluids[id - DISP_STOP_BASE];
                if (!fn.isEmpty()) {
                    DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_STOP_DRAIN, fn, 0L);
                }
            } else if (id >= DISP_DEL_BASE && id < DISP_DEL_BASE + 4) {
                String fn = visibleRuleFluids[id - DISP_DEL_BASE];
                if (!fn.isEmpty()) {
                    draftMaxBuckets.remove(fn);
                    DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_REMOVE, fn, 0L);
                }
            } else if (id == BR_FEED) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_TOGGLE_FEED, 0);
            } else if (id == BR_AUTOCRAFT) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_TOGGLE_AUTOCRAFT, 0);
            } else if (id == BR_DRAIN) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_TOGGLE_DRAIN, 0);
            } else if (id == BR_POWER) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_POWER, 0);
            } else if (id == BR_OPEN_CLOSE) {
                NBTTagCompound nd = container.data();
                String sel = nd.getString("selected");
                boolean isOpen = false;
                for (int i = 0; i < 4; i++) {
                    NBTTagCompound r = nd.getCompoundTag("row" + i);
                    if (sel.equals(r.getString("id"))) {
                        isOpen = r.getBoolean("open");
                        break;
                    }
                }
                BridgeActionSA.send(container.windowId, sel, isOpen ? BridgeActionSA.ACT_CLOSE : BridgeActionSA.ACT_OPEN, 0);
            } else if (id == BR_CALIBRATE) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_CALIBRATE, 0);
            } else if (id == BR_REPAIR) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_REPAIR, 0);
            } else if (id == BR_BM_PREV || id == BR_BM_NEXT) {
                NBTTagCompound nd = container.data();
                String sel = nd.getString("selected");
                int bmCount = 0;
                for (int i = 0; i < 4; i++) {
                    NBTTagCompound r = nd.getCompoundTag("row" + i);
                    if (sel.equals(r.getString("id"))) {
                        bmCount = r.getTagList("bookmarks", 10).tagCount();
                        break;
                    }
                }
                if (bmCount > 0) {
                    bridgeBmIdx = (bridgeBmIdx + (id == BR_BM_NEXT ? 1 : bmCount - 1)) % bmCount;
                    BridgeActionSA.send(container.windowId, sel, BridgeActionSA.ACT_SELECT_BOOKMARK, bridgeBmIdx);
                }
            } else if (id >= BR_GAS_BASE && id < BR_GAS_BASE + 6) {
                BridgeActionSA.send(container.windowId, container.data().getString("selected"), BridgeActionSA.ACT_TOGGLE_GAS, id - BR_GAS_BASE);
            } else {
                if (id < 8) {
                    id += thousandStep() ? ContainerMultiControllerSA.THOUSAND_BASE : isCtrlKeyDown() ? 40 : isShiftKeyDown() ? 8 : 0;
                }
                mc.playerController.sendEnchantPacket(container.windowId, id);
            }
            return;
        }
        if (editor != null) editor.mouseClicked((int) sx, (int) sy, b);
    }

    private void adjustDraftMax(String fn, int serverMaxB, int deltaB) {
        Integer curObj = draftMaxBuckets.get(fn);
        int cur = curObj != null ? curObj.intValue() : serverMaxB;
        int next = Math.max(0, Math.min(1000000, cur + deltaB));
        if (next == serverMaxB) {
            draftMaxBuckets.remove(fn);
        } else {
            draftMaxBuckets.put(fn, Integer.valueOf(next));
        }
    }

    private void openAddModal() {
        addModal = true;
        drainModal = false;
        modalForMax = false;
        addPage = 0;
        addSearch = new GuiTextField(fontRendererObj, 163, 76, 314, 12);
        addSearch.setMaxStringLength(32);
        addSearch.setEnableBackgroundDrawing(false);
        addSearch.setTextColor(WHITE);
        addSearch.setFocused(true);
    }

    private void openDrainModal(String fn) {
        drainModal = true;
        modalForMax = false;
        addModal = false;
        drainFluid = fn;
        drainInBuckets = chemBuckets;
        drainField = new GuiTextField(fontRendererObj, 183, 138, 156, 12);
        drainField.setMaxStringLength(10);
        drainField.setEnableBackgroundDrawing(false);
        drainField.setTextColor(CYAN);
        drainField.setText(drainInBuckets ? "100" : "100000");
        drainField.setFocused(true);
    }

    private void openMaxModal(String fn, int currentBuckets) {
        drainModal = true;
        modalForMax = true;
        addModal = false;
        drainFluid = fn;
        drainInBuckets = chemBuckets;
        drainField = new GuiTextField(fontRendererObj, 183, 138, 156, 12);
        drainField.setMaxStringLength(10);
        drainField.setEnableBackgroundDrawing(false);
        drainField.setTextColor(CYAN);
        long initVal = drainInBuckets ? currentBuckets : (long) currentBuckets * 1000L;
        drainField.setText(Long.toString(initVal));
        drainField.setFocused(true);
    }

    private void submitNumberModal() {
        long mb = parsedDrainMb();
        if (modalForMax) {
            int buckets = mb <= 0L ? 0 : (int) Math.max(1L, Math.min(1000000L, (mb + 500L) / 1000L));
            draftMaxBuckets.remove(drainFluid);
            DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_SET_MAX, drainFluid, buckets);
            drainModal = false;
            modalForMax = false;
            drainField = null;
        } else if (mb > 0L) {
            DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_DRAIN, drainFluid, mb);
            drainModal = false;
            drainField = null;
        }
    }

    private void handleModalHit(int id) {
        if (addModal) {
            if (id == MODAL_CLOSE) {
                addModal = false;
                addSearch = null;
            } else if (id == MODAL_PREV) {
                addPage = Math.max(0, addPage - 1);
            } else if (id == MODAL_NEXT) {
                int pages = Math.max(1, (addCandidates.size() + 5) / 6);
                addPage = Math.min(pages - 1, addPage + 1);
            } else if (id >= MODAL_PICK_BASE && id < MODAL_PICK_BASE + 6) {
                int idx = addPage * 6 + (id - MODAL_PICK_BASE);
                if (idx >= 0 && idx < addCandidates.size()) {
                    DisposalActionSA.send(container.windowId, DisposalActionSA.ACT_ADD, addCandidates.get(idx).fluidName, 0L);
                    addModal = false;
                    addSearch = null;
                }
            }
            return;
        }
        if (drainModal) {
            if (id == MODAL_CLOSE) {
                drainModal = false;
                modalForMax = false;
                drainField = null;
            } else if (id == MODAL_UNIT_MB && drainInBuckets) {
                long mb = parsedDrainMb();
                drainInBuckets = false;
                if (drainField != null) drainField.setText(Long.toString(modalForMax ? mb : Math.max(1L, mb)));
            } else if (id == MODAL_UNIT_B && !drainInBuckets) {
                long mb = parsedDrainMb();
                drainInBuckets = true;
                long b = mb <= 0L ? (modalForMax ? 0L : 1L) : Math.max(1L, (mb + 999L) / 1000L);
                if (drainField != null) drainField.setText(Long.toString(b));
            } else if (id >= MODAL_STEP_PLUS && id < MODAL_STEP_PLUS + 4) {
                long[] steps = drainInBuckets ? DRAIN_STEPS_B : DRAIN_STEPS_MB;
                adjustDrain(steps[id - MODAL_STEP_PLUS]);
            } else if (id >= MODAL_STEP_MINUS && id < MODAL_STEP_MINUS + 4) {
                long[] steps = drainInBuckets ? DRAIN_STEPS_B : DRAIN_STEPS_MB;
                adjustDrain(-steps[id - MODAL_STEP_MINUS]);
            } else if (id == MODAL_CONFIRM) {
                submitNumberModal();
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && addModal) {
            int pages = Math.max(1, (addCandidates.size() + 5) / 6);
            addPage = Math.max(0, Math.min(pages - 1, addPage + (wheel > 0 ? -1 : 1)));
        }
    }

    @Override
    protected void keyTyped(char ch, int key) {
        if (addModal) {
            if (key == Keyboard.KEY_ESCAPE) {
                addModal = false;
                addSearch = null;
                return;
            }
            if (addSearch != null && addSearch.isFocused()) {
                addSearch.textboxKeyTyped(ch, key);
                addPage = 0;
            }
            return;
        }
        if (drainModal) {
            if (key == Keyboard.KEY_ESCAPE) {
                drainModal = false;
                modalForMax = false;
                drainField = null;
                return;
            }
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                submitNumberModal();
                return;
            }
            if (drainField != null && drainField.isFocused()) {
                if (Character.isDigit(ch) || key == Keyboard.KEY_BACK || key == Keyboard.KEY_DELETE
                        || key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT
                        || key == Keyboard.KEY_HOME || key == Keyboard.KEY_END) {
                    drainField.textboxKeyTyped(ch, key);
                }
            }
            return;
        }
        if (editor == null) {
            super.keyTyped(ch, key);
            return;
        }
        if (key == 28 || key == 156) {
            RenameFactorySA.send(container.windowId, editingId, editor.getText());
            editor = null;
        } else if (key == 1) {
            editor = null;
        } else {
            editor.textboxKeyTyped(ch, key);
        }
    }
}
