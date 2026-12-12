package com.saae.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.saae.item.ItemFluidDropSA;
import com.saae.part.FluidContainerHelperSA;
import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.tile.TileEncoderSA;
import com.saae.util.LangSAAE;
import com.sc.block.BlockMachineSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Fluid Pattern Encoder's screen:
 * - Tab 1 ("Рецепты SA"): Silicon Age machines (including Electric & Induction Furnaces) + recipe browser.
 * - Tab 2 ("Свой шаблон"): AE2-style manual 3x3 item inputs, 2 optional fluid/gas inputs (with bucket click
 *   or built-in searchable fluid/gas picker), 2x2 item outputs, load-from-pattern & clear — works with any mod.
 */
public class GuiEncoderSA extends GuiContainer {

    // Mode switch tabs in the top bar
    private static final int TAB_Y = 4, TAB_H = 12;
    private static final int TAB0_X = 186, TAB0_W = 78;
    private static final int TAB1_X = 266, TAB1_W = 80;

    // Custom mode layout (replaces the left+middle lists area: x=8..346, y=20..228)
    private static final int CUST_X = 8, CUST_Y = 20, CUST_W = 338, CUST_H = 208;
    private static final int CIN_X = 18, CIN_Y = 38;
    private static final int CFL_X = 82, CFL_Y0 = 38, CFL_STEP = 28;
    private static final int COUT_X = 224, COUT_Y = 46;
    private static final int BTN_LOAD_X = 272, BTN_LOAD_Y = 46, BTN_ACT_W = 66, BTN_ACT_H = 16;
    private static final int BTN_CLR_X = 272, BTN_CLR_Y = 66;

    // Built-in fluid/gas picker area (bottom half of custom panel when pickingFluidSlot >= 0)
    private static final int PICK_X = 14, PICK_Y = 108, PICK_W = 326, PICK_H = 114;
    private static final int PICK_LIST_Y = 126, PICK_ROW_H = 16, PICK_ROWS = 5, PICK_COLS = 2;

    private final ContainerEncoderSA c;
    private GuiTextField machineSearch, recipeSearch, fluidSearch;
    private final List<Integer> machines = new ArrayList<Integer>(), recipes = new ArrayList<Integer>();
    private int machineScroll, recipeScroll;
    private String lastMachineQuery = null, lastRecipeQuery = null;
    private int lastMachine = -1;

    // Built-in fluid picker state (custom mode)
    private int pickingFluidSlot = -1;
    private int fluidScroll = 0;
    private List<Fluid> allFluids;
    private final List<Fluid> filteredFluids = new ArrayList<Fluid>();
    private String lastFluidQuery = null;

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
        Keyboard.enableRepeatEvents(true);
        int x = guiLeft, y = guiTop;
        String ms = machineSearch == null ? "" : machineSearch.getText();
        String rs = recipeSearch == null ? "" : recipeSearch.getText();
        String fs = fluidSearch == null ? "" : fluidSearch.getText();
        machineSearch = new GuiTextField(fontRendererObj, x + ContainerEncoderSA.MACH_X + 1, y + ContainerEncoderSA.SEARCH_Y, ContainerEncoderSA.MACH_W - 2, 12);
        recipeSearch = new GuiTextField(fontRendererObj, x + ContainerEncoderSA.REC_X + 1, y + ContainerEncoderSA.SEARCH_Y, ContainerEncoderSA.REC_W - 2, 12);
        fluidSearch = new GuiTextField(fontRendererObj, x + PICK_X + 126, y + PICK_Y + 2, 178, 12);
        machineSearch.setMaxStringLength(40);
        recipeSearch.setMaxStringLength(40);
        fluidSearch.setMaxStringLength(40);
        machineSearch.setText(ms);
        recipeSearch.setText(rs);
        fluidSearch.setText(fs);
        int rx = x + ContainerEncoderSA.RIGHT_X;
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_LESS, rx + 82, y + 35, 16, 18, "-"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_MORE, rx + 128, y + 35, 16, 18, "+"));
        buttonList.add(new GuiButton(ContainerEncoderSA.BTN_ENCODE, rx + 82, y + 56, 76, 18, LangSAAE.tr("saae.gui.encode")));
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        mc.playerController.sendEnchantPacket(c.windowId, b.id);
    }

    private void send(int cmd, int n) {
        mc.playerController.sendEnchantPacket(c.windowId, ContainerEncoderSA.BTN_HI + (n >> 6));
        mc.playerController.sendEnchantPacket(c.windowId, ContainerEncoderSA.BTN_LO + (n & 63));
        mc.playerController.sendEnchantPacket(c.windowId, cmd);
    }

    // ---- filtered lists ----

    private static boolean matches(String q, String s) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }

    private void refilter() {
        String mq = machineSearch.getText().trim().toLowerCase(Locale.ROOT);
        if (!mq.equals(lastMachineQuery)) {
            lastMachineQuery = mq;
            machines.clear();
            List<MachineType> types = CoreRecipesSA.types();
            for (int i = 0; i < types.size(); i++) {
                if (mq.isEmpty() || matches(mq, types.get(i).localizedName())) {
                    machines.add(i);
                }
            }
            machineScroll = 0;
        }
        String rq = recipeSearch.getText().trim().toLowerCase(Locale.ROOT);
        if (!rq.equals(lastRecipeQuery) || lastMachine != c.machine) {
            lastRecipeQuery = rq;
            lastMachine = c.machine;
            recipes.clear();
            List<MachineRecipe> all = c.recipes();
            for (int i = 0; i < all.size(); i++) {
                if (rq.isEmpty() || recipeMatches(rq, CoreRecipesSA.pattern(all.get(i), 1))) {
                    recipes.add(i);
                }
            }
            recipeScroll = 0;
        }
        machineScroll = clampScroll(machineScroll, machines.size(), ContainerEncoderSA.ROWS);
        recipeScroll = clampScroll(recipeScroll, recipes.size(), ContainerEncoderSA.ROWS);
    }

    private void refilterFluids() {
        if (allFluids == null) {
            allFluids = new ArrayList<Fluid>();
            for (Fluid f : FluidRegistry.getRegisteredFluids().values()) {
                if (f != null) {
                    allFluids.add(f);
                }
            }
            Collections.sort(allFluids, new Comparator<Fluid>() {
                @Override
                public int compare(Fluid a, Fluid b) {
                    String na = a.getLocalizedName(new FluidStack(a, 1));
                    String nb = b.getLocalizedName(new FluidStack(b, 1));
                    return na.compareToIgnoreCase(nb);
                }
            });
        }
        String fq = fluidSearch == null ? "" : fluidSearch.getText().trim().toLowerCase(Locale.ROOT);
        if (!fq.equals(lastFluidQuery)) {
            lastFluidQuery = fq;
            filteredFluids.clear();
            for (Fluid f : allFluids) {
                String loc = f.getLocalizedName(new FluidStack(f, 1));
                if (fq.isEmpty() || matches(fq, loc) || matches(fq, f.getName())) {
                    filteredFluids.add(f);
                }
            }
            fluidScroll = 0;
        }
        int totalRows = (filteredFluids.size() + PICK_COLS - 1) / PICK_COLS;
        fluidScroll = clampScroll(fluidScroll, totalRows, PICK_ROWS);
    }

    private static boolean recipeMatches(String q, FluidPatternData d) {
        for (ItemStack s : d.outputs) {
            if (matches(q, s.getDisplayName())) {
                return true;
            }
        }
        for (ItemStack s : d.inputs) {
            if (matches(q, s.getDisplayName())) {
                return true;
            }
        }
        for (FluidStack f : d.fluids) {
            if (matches(q, f.getLocalizedName())) {
                return true;
            }
        }
        return false;
    }

    private static int clampScroll(int s, int total, int visible) {
        return Math.max(0, Math.min(s, total - visible));
    }

    /** The list row under the mouse: 0 machines / 1 recipes in [0], the index in the filtered list in [1]; null if none. */
    private int[] rowAt(int mx, int my) {
        if (c.clientCustomMode) {
            return null;
        }
        int ly = guiTop + ContainerEncoderSA.LIST_Y;
        if (my < ly || my >= ly + ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H) {
            return null;
        }
        int row = (my - ly) / ContainerEncoderSA.ROW_H;
        int mxl = guiLeft + ContainerEncoderSA.MACH_X, rxl = guiLeft + ContainerEncoderSA.REC_X;
        if (mx >= mxl && mx < mxl + ContainerEncoderSA.MACH_W - 6 && machineScroll + row < machines.size()) {
            return new int[]{0, machineScroll + row};
        }
        if (mx >= rxl && mx < rxl + ContainerEncoderSA.REC_W - 6 && recipeScroll + row < recipes.size()) {
            return new int[]{1, recipeScroll + row};
        }
        return null;
    }

    /** Returns {output(0/1), index} if cursor is over a custom ghost item slot, else null. */
    private int[] customItemSlotAt(int ax, int ay) {
        if (!c.clientCustomMode) {
            return null;
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
            int sx = CIN_X + (i % 3) * 18, sy = CIN_Y + (i / 3) * 18;
            if (inRect(ax, ay, sx - 1, sy - 1, 18, 18)) {
                return new int[]{0, i};
            }
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
            int sx = COUT_X + (i % 2) * 18, sy = COUT_Y + (i / 2) * 18;
            if (inRect(ax, ay, sx - 1, sy - 1, 18, 18)) {
                return new int[]{1, i};
            }
        }
        return null;
    }

    // ---- input ----

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        int ax = mx - guiLeft, ay = my - guiTop;

        // Top mode tabs
        if (button == 0) {
            if (inRect(ax, ay, TAB0_X, TAB_Y, TAB0_W, TAB_H)) {
                if (c.clientCustomMode) {
                    c.clientCustomMode = false;
                    pickingFluidSlot = -1;
                    fluidSearch.setFocused(false);
                    EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.mode(c.windowId, false));
                }
                clickSound();
                return;
            }
            if (inRect(ax, ay, TAB1_X, TAB_Y, TAB1_W, TAB_H)) {
                if (!c.clientCustomMode) {
                    c.clientCustomMode = true;
                    machineSearch.setFocused(false);
                    recipeSearch.setFocused(false);
                    EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.mode(c.windowId, true));
                }
                clickSound();
                return;
            }
        }

        if (c.clientCustomMode) {
            if (handleCustomMouseClick(mx, my, ax, ay, button)) {
                return;
            }
            super.mouseClicked(mx, my, button);
            return;
        }

        if (handlePreviewOreClick(ax, ay, button)) {
            return;
        }

        super.mouseClicked(mx, my, button);
        machineSearch.mouseClicked(mx, my, button);
        recipeSearch.mouseClicked(mx, my, button);
        if (button == 1) {
            if (inside(mx, my, machineSearch)) {
                machineSearch.setText("");
            } else if (inside(mx, my, recipeSearch)) {
                recipeSearch.setText("");
            }
        }
        int[] r = rowAt(mx, my);
        if (r != null && button == 0) {
            if (r[0] == 0) {
                send(ContainerEncoderSA.CMD_MACHINE, machines.get(r[1]));
            } else {
                send(ContainerEncoderSA.CMD_RECIPE, recipes.get(r[1]));
            }
        }
    }

    private boolean handleCustomMouseClick(int mx, int my, int ax, int ay, int button) {
        // 1. Built-in fluid picker interaction when open
        if (pickingFluidSlot >= 0) {
            if (inside(mx, my, fluidSearch)) {
                if (button == 1) {
                    fluidSearch.setText("");
                    fluidSearch.setFocused(true);
                    return true;
                }
                fluidSearch.mouseClicked(mx, my, button);
                fluidSearch.setFocused(true);
                return true;
            } else {
                fluidSearch.setFocused(false);
            }
            // Close picker X button
            if (button == 0 && inRect(ax, ay, PICK_X + PICK_W - 14, PICK_Y + 2, 12, 12)) {
                pickingFluidSlot = -1;
                clickSound();
                return true;
            }
            // Click on a fluid row in the picker grid
            if (button == 0 && inRect(ax, ay, PICK_X, PICK_LIST_Y, PICK_W - 6, PICK_ROWS * PICK_ROW_H)) {
                refilterFluids();
                int colW = (PICK_W - 8) / PICK_COLS;
                int col = (ax - PICK_X) / colW;
                int row = (ay - PICK_LIST_Y) / PICK_ROW_H;
                int idx = (fluidScroll + row) * PICK_COLS + col;
                if (col >= 0 && col < PICK_COLS && row >= 0 && row < PICK_ROWS && idx >= 0 && idx < filteredFluids.size()) {
                    Fluid picked = filteredFluids.get(idx);
                    FluidStack existing = c.clientCustomFluids[pickingFluidSlot];
                    int amt = (existing != null && existing.amount > 0) ? existing.amount : 1000;
                    setCustomFluidClient(pickingFluidSlot, new FluidStack(picked, amt));
                    pickingFluidSlot = -1;
                    clickSound();
                    return true;
                }
            }
        }

        // 2. Custom ghost item slots (input 3x3 & output 2x2)
        int[] hit = customItemSlotAt(ax, ay);
        if (hit != null) {
            boolean out = hit[0] == 1;
            int idx = hit[1];
            ItemStack cur = out ? c.clientCustomOut[idx] : c.clientCustomIn[idx];
            ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
            boolean shift = isShiftKeyDown();

            if (button == 2 || (button == 1 && shift)) {
                setCustomItemClient(out, idx, null, 0);
                clickSound();
                return true;
            }
            if (held != null && held.getItem() != null) {
                int add = button == 1 ? 1 : Math.max(1, held.stackSize);
                if (cur != null && cur.isItemEqual(held) && ItemStack.areItemStackTagsEqual(cur, held)) {
                    setCustomItemClient(out, idx, cur, Math.min(TileEncoderSA.MAX_CUSTOM_COUNT, cur.stackSize + add));
                } else {
                    setCustomItemClient(out, idx, held, Math.min(TileEncoderSA.MAX_CUSTOM_COUNT, add));
                }
                clickSound();
                return true;
            }
            if (cur != null) {
                int step = shift ? 10 : 1;
                int next = button == 0 ? cur.stackSize + step : cur.stackSize - step;
                if (next <= 0) {
                    setCustomItemClient(out, idx, null, 0);
                } else {
                    setCustomItemClient(out, idx, cur, Math.min(TileEncoderSA.MAX_CUSTOM_COUNT, next));
                }
                clickSound();
                return true;
            }
            return true;
        }

        // 3. Fluid/gas slots + (- / + / x) controls
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            int fy = CFL_Y0 + i * CFL_STEP;
            FluidStack cur = c.clientCustomFluids[i];
            if (inRect(ax, ay, CFL_X - 1, fy - 1, 18, 18)) {
                if (button == 2 || (button == 1 && isShiftKeyDown())) {
                    setCustomFluidClient(i, null);
                    clickSound();
                    return true;
                }
                ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
                FluidStack fromHeld = fluidFromHeld(held);
                if (fromHeld != null && fromHeld.getFluid() != null) {
                    int amt = fromHeld.amount > 0 ? fromHeld.amount : 1000;
                    setCustomFluidClient(i, new FluidStack(fromHeld.getFluid(), amt));
                    pickingFluidSlot = -1;
                    clickSound();
                    return true;
                }
                if (button == 0) {
                    pickingFluidSlot = (pickingFluidSlot == i) ? -1 : i;
                    fluidScroll = 0;
                    if (pickingFluidSlot >= 0) {
                        fluidSearch.setFocused(true);
                    }
                    clickSound();
                    return true;
                }
                return true;
            }
            if (button == 0) {
                int step = isCtrlKeyDown() ? 10000 : (isShiftKeyDown() ? 1000 : 100);
                // "-" button
                if (inRect(ax, ay, CFL_X + 70, fy + 8, 12, 11) && cur != null) {
                    int next = cur.amount - step;
                    if (next <= 0) {
                        setCustomFluidClient(i, null);
                    } else {
                        setCustomFluidClient(i, new FluidStack(cur.getFluid(), next));
                    }
                    clickSound();
                    return true;
                }
                // "+" button
                if (inRect(ax, ay, CFL_X + 84, fy + 8, 12, 11) && cur != null) {
                    int next = Math.min(TileEncoderSA.MAX_CUSTOM_MB, cur.amount + step);
                    setCustomFluidClient(i, new FluidStack(cur.getFluid(), next));
                    clickSound();
                    return true;
                }
                // "x" clear button
                if (inRect(ax, ay, CFL_X + 98, fy + 8, 12, 11) && cur != null) {
                    setCustomFluidClient(i, null);
                    clickSound();
                    return true;
                }
            }
        }

        // 4. "Load from pattern" & "Clear" buttons
        if (button == 0) {
            if (inRect(ax, ay, BTN_LOAD_X, BTN_LOAD_Y, BTN_ACT_W, BTN_ACT_H)) {
                EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.simple(c.windowId, EncoderNetSA.ACT_LOAD));
                pickingFluidSlot = -1;
                clickSound();
                return true;
            }
            if (inRect(ax, ay, BTN_CLR_X, BTN_CLR_Y, BTN_ACT_W, BTN_ACT_H)) {
                for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) c.clientCustomIn[i] = null;
                for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) c.clientCustomOut[i] = null;
                for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) c.clientCustomFluids[i] = null;
                EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.simple(c.windowId, EncoderNetSA.ACT_CLEAR));
                pickingFluidSlot = -1;
                clickSound();
                return true;
            }
        }

        return false;
    }

    private FluidStack fluidFromHeld(ItemStack held) {
        if (held == null || held.getItem() == null) {
            return null;
        }
        Fluid drop = ItemFluidDropSA.fluidOf(held);
        if (drop != null) {
            return new FluidStack(drop, 1000);
        }
        return FluidContainerHelperSA.containedFluid(held);
    }

    private void setCustomItemClient(boolean output, int idx, ItemStack sample, int count) {
        ItemStack[] arr = output ? c.clientCustomOut : c.clientCustomIn;
        if (sample == null || count <= 0) {
            arr[idx] = null;
            EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.item(c.windowId, output, idx, null, 0));
        } else {
            ItemStack copy = sample.copy();
            copy.stackSize = Math.max(1, Math.min(TileEncoderSA.MAX_CUSTOM_COUNT, count));
            arr[idx] = copy;
            EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.item(c.windowId, output, idx, copy, copy.stackSize));
        }
    }

    private void setCustomFluidClient(int idx, FluidStack f) {
        if (f == null || f.getFluid() == null || f.amount <= 0) {
            c.clientCustomFluids[idx] = null;
            EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.fluid(c.windowId, idx, "", 0));
        } else {
            FluidStack copy = f.copy();
            copy.amount = Math.max(1, Math.min(TileEncoderSA.MAX_CUSTOM_MB, copy.amount));
            c.clientCustomFluids[idx] = copy;
            EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.fluid(c.windowId, idx, copy.getFluid().getName(), copy.amount));
        }
    }

    private static boolean inside(int mx, int my, GuiTextField f) {
        return f != null && mx >= f.xPosition && mx < f.xPosition + f.width && my >= f.yPosition && my < f.yPosition + f.height;
    }

    @Override
    protected void keyTyped(char ch, int key) {
        if (c.clientCustomMode && pickingFluidSlot >= 0 && fluidSearch.isFocused()) {
            if (key == Keyboard.KEY_ESCAPE) {
                pickingFluidSlot = -1;
                fluidSearch.setFocused(false);
                return;
            }
            fluidSearch.textboxKeyTyped(ch, key);
            return;
        }
        if (!c.clientCustomMode && (machineSearch.isFocused() || recipeSearch.isFocused())) {
            if (key == Keyboard.KEY_ESCAPE) {
                super.keyTyped(ch, key);
                return;
            }
            machineSearch.textboxKeyTyped(ch, key);
            recipeSearch.textboxKeyTyped(ch, key);
            return;
        }
        super.keyTyped(ch, key);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int w = Mouse.getEventDWheel();
        if (w == 0) {
            return;
        }
        int mx = Mouse.getEventX() * width / mc.displayWidth;
        int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int ax = mx - guiLeft, ay = my - guiTop;

        if (c.clientCustomMode) {
            // Scroll over a custom item slot changes its count
            int[] hit = customItemSlotAt(ax, ay);
            if (hit != null) {
                boolean out = hit[0] == 1;
                int idx = hit[1];
                ItemStack cur = out ? c.clientCustomOut[idx] : c.clientCustomIn[idx];
                if (cur != null) {
                    int delta = (w > 0 ? 1 : -1) * (isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 10 : 1));
                    int next = cur.stackSize + delta;
                    if (next <= 0) {
                        setCustomItemClient(out, idx, null, 0);
                    } else {
                        setCustomItemClient(out, idx, cur, Math.min(TileEncoderSA.MAX_CUSTOM_COUNT, next));
                    }
                }
                return;
            }
            // Scroll over a fluid slot adjusts mB
            for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
                int fy = CFL_Y0 + i * CFL_STEP;
                if (inRect(ax, ay, CFL_X - 1, fy - 1, 112, 22) && c.clientCustomFluids[i] != null) {
                    int delta = (w > 0 ? 1 : -1) * (isCtrlKeyDown() ? 10000 : (isShiftKeyDown() ? 1000 : 100));
                    int next = c.clientCustomFluids[i].amount + delta;
                    if (next <= 0) {
                        setCustomFluidClient(i, null);
                    } else {
                        setCustomFluidClient(i, new FluidStack(c.clientCustomFluids[i].getFluid(), next));
                    }
                    return;
                }
            }
            // Scroll inside fluid picker list
            if (pickingFluidSlot >= 0 && inRect(ax, ay, PICK_X, PICK_LIST_Y, PICK_W, PICK_ROWS * PICK_ROW_H)) {
                refilterFluids();
                int totalRows = (filteredFluids.size() + PICK_COLS - 1) / PICK_COLS;
                fluidScroll = clampScroll(fluidScroll + (w > 0 ? -1 : 1), totalRows, PICK_ROWS);
            }
            return;
        }

        int step = w > 0 ? -1 : 1;
        if (mx < guiLeft + ContainerEncoderSA.REC_X) {
            machineScroll = clampScroll(machineScroll + step, machines.size(), ContainerEncoderSA.ROWS);
        } else if (mx < guiLeft + ContainerEncoderSA.RIGHT_X) {
            recipeScroll = clampScroll(recipeScroll + step, recipes.size(), ContainerEncoderSA.ROWS);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        machineSearch.updateCursorCounter();
        recipeSearch.updateCursorCounter();
        fluidSearch.updateCursorCounter();
    }

    // ---- drawing ----

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int x = guiLeft, y = guiTop;
        int ax = mx - x, ay = my - y;
        GuiStyleSA.panel(x, y, xSize, ySize);

        // Mode tabs in top bar
        drawTab(x + TAB0_X, y + TAB_Y, TAB0_W, TAB_H, LangSAAE.tr("saae.enc.tab.recipes"),
                !c.clientCustomMode, inRect(ax, ay, TAB0_X, TAB_Y, TAB0_W, TAB_H));
        drawTab(x + TAB1_X, y + TAB_Y, TAB1_W, TAB_H, LangSAAE.tr("saae.enc.tab.custom"),
                c.clientCustomMode, inRect(ax, ay, TAB1_X, TAB_Y, TAB1_W, TAB_H));

        if (!c.clientCustomMode) {
            refilter();
            int lh = ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H;
            int ly = y + ContainerEncoderSA.LIST_Y;
            int mxl = x + ContainerEncoderSA.MACH_X, rxl = x + ContainerEncoderSA.REC_X;
            GuiStyleSA.field(mxl, ly, ContainerEncoderSA.MACH_W, lh);
            GuiStyleSA.field(rxl, ly, ContainerEncoderSA.REC_W, lh);
            int[] hover = rowAt(mx, my);
            for (int i = 0; i < ContainerEncoderSA.ROWS; i++) {
                int ry = ly + i * ContainerEncoderSA.ROW_H;
                int mi = machineScroll + i, ri = recipeScroll + i;
                if (mi < machines.size() && machines.get(mi) == c.machine) {
                    Gui.drawRect(mxl + 1, ry, mxl + ContainerEncoderSA.MACH_W - 6, ry + ContainerEncoderSA.ROW_H, GuiStyleSA.PICKED);
                }
                if (ri < recipes.size() && recipes.get(ri) == c.selected) {
                    Gui.drawRect(rxl + 1, ry, rxl + ContainerEncoderSA.REC_W - 6, ry + ContainerEncoderSA.ROW_H, GuiStyleSA.PICKED);
                }
                if (hover != null && (hover[0] == 0 ? hover[1] == mi : hover[1] == ri)) {
                    int hx = hover[0] == 0 ? mxl : rxl, hw = hover[0] == 0 ? ContainerEncoderSA.MACH_W : ContainerEncoderSA.REC_W;
                    Gui.drawRect(hx + 1, ry, hx + hw - 6, ry + ContainerEncoderSA.ROW_H, GuiStyleSA.HOVER);
                }
            }
            GuiStyleSA.scrollbar(mxl + ContainerEncoderSA.MACH_W - 5, ly + 1, lh - 2, ContainerEncoderSA.ROWS, machines.size(), machineScroll);
            GuiStyleSA.scrollbar(rxl + ContainerEncoderSA.REC_W - 5, ly + 1, lh - 2, ContainerEncoderSA.ROWS, recipes.size(), recipeScroll);
            machineSearch.drawTextBox();
            recipeSearch.drawTextBox();
        } else {
            drawCustomBackground(x, y, ax, ay);
        }

        // Right column: slots, arrow, preview box, inventory
        GuiStyleSA.slot(x + ContainerEncoderSA.BLANK_X, y + ContainerEncoderSA.BLANK_Y);
        GuiStyleSA.slot(x + ContainerEncoderSA.OUT_X, y + ContainerEncoderSA.OUT_Y);
        arrow(x + ContainerEncoderSA.BLANK_X + 22, y + ContainerEncoderSA.BLANK_Y + 5, 28);
        int px = x + ContainerEncoderSA.RIGHT_X, py = y + ContainerEncoderSA.PREVIEW_Y;
        GuiStyleSA.inset(px, py, 162, 62, 0xFFB4B4B4);
        for (int i = 0; i < 9; i++) {
            GuiStyleSA.slot(px + 4 + (i % 3) * 18, py + 4 + (i / 3) * 18);
        }
        if (!c.clientCustomMode && c.chosen() != null) {
            FluidPatternData base = CoreRecipesSA.pattern(c.chosen(), 1);
            for (int i = 0; i < base.inputs.size() && i < 9; i++) {
                ItemStack orig = base.inputs.get(i);
                List<ItemStack> vars = CoreRecipesSA.oreVariants(orig);
                if (vars.size() > 1) {
                    int sx = px + 4 + (i % 3) * 18, sy = py + 4 + (i / 3) * 18;
                    String ok = CoreRecipesSA.oreKey(orig);
                    boolean overridden = ok != null && c.clientOrePrefs.containsKey(ok);
                    if (overridden) {
                        drawBorder(sx - 1, sy - 1, 18, 18, GuiStyleSA.CORNER);
                    }
                    // Small corner dot indicating OreDict variants are switchable
                    Gui.drawRect(sx + 13, sy, sx + 16, sy + 3, overridden ? 0xFF52F296 : GuiStyleSA.CORNER);
                }
            }
        }
        for (int i = 0; i < 2; i++) {
            GuiStyleSA.slot(px + 64, py + 4 + i * 27);
        }
        arrow(px + 88, py + 27, 22);
        for (int i = 0; i < 4; i++) {
            GuiStyleSA.slot(px + 118 + (i % 2) * 18, py + 14 + (i / 2) * 18);
        }
        for (int r = 0; r < 3; r++) {
            for (int col = 0; col < 9; col++) {
                GuiStyleSA.slot(x + ContainerEncoderSA.INV_X + col * 18, y + ContainerEncoderSA.INV_Y + r * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            GuiStyleSA.slot(x + ContainerEncoderSA.INV_X + col * 18, y + ContainerEncoderSA.HOTBAR_Y);
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    private void drawCustomBackground(int x, int y, int ax, int ay) {
        GuiStyleSA.field(x + CUST_X, y + CUST_Y, CUST_W, CUST_H);

        // Input 3x3 slots
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
            int sx = x + CIN_X + (i % 3) * 18, sy = y + CIN_Y + (i / 3) * 18;
            GuiStyleSA.slot(sx, sy);
        }

        // Fluid 2 slots + (- / + / x) controls
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            int fy = CFL_Y0 + i * CFL_STEP;
            GuiStyleSA.slot(x + CFL_X, y + fy);
            if (pickingFluidSlot == i) {
                drawBorder(x + CFL_X - 1, y + fy - 1, 18, 18, GuiStyleSA.CORNER);
            }
            FluidStack f = c.clientCustomFluids[i];
            if (f != null && f.getFluid() != null) {
                GuiStyleSA.fluid(mc, f.getFluid(), x + CFL_X, y + fy, 16, 16);
                drawSmallBtn(x + CFL_X + 70, y + fy + 8, 12, 11, "-", inRect(ax, ay, CFL_X + 70, fy + 8, 12, 11));
                drawSmallBtn(x + CFL_X + 84, y + fy + 8, 12, 11, "+", inRect(ax, ay, CFL_X + 84, fy + 8, 12, 11));
                drawSmallBtn(x + CFL_X + 98, y + fy + 8, 12, 11, "x", inRect(ax, ay, CFL_X + 98, fy + 8, 12, 11));
            }
        }

        // Arrow -> Output 2x2 slots
        arrowCyan(x + 196, y + 60, 22);
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
            int sx = x + COUT_X + (i % 2) * 18, sy = y + COUT_Y + (i / 2) * 18;
            GuiStyleSA.slot(sx, sy);
        }

        // Load / Clear action buttons
        drawSmallBtn(x + BTN_LOAD_X, y + BTN_LOAD_Y, BTN_ACT_W, BTN_ACT_H,
                LangSAAE.tr("saae.enc.custom.load"), inRect(ax, ay, BTN_LOAD_X, BTN_LOAD_Y, BTN_ACT_W, BTN_ACT_H));
        drawSmallBtn(x + BTN_CLR_X, y + BTN_CLR_Y, BTN_ACT_W, BTN_ACT_H,
                LangSAAE.tr("saae.enc.custom.clear"), inRect(ax, ay, BTN_CLR_X, BTN_CLR_Y, BTN_ACT_W, BTN_ACT_H));

        // Divider
        Gui.drawRect(x + 14, y + 102, x + CUST_X + CUST_W - 6, y + 103, 0xFF213644);

        // Built-in fluid picker
        if (pickingFluidSlot >= 0) {
            refilterFluids();
            GuiStyleSA.inset(x + PICK_X, y + PICK_Y, PICK_W, PICK_H, 0xFF0C141B);
            drawBorder(x + PICK_X, y + PICK_Y, PICK_W, PICK_H, GuiStyleSA.CORNER);
            drawSmallBtn(x + PICK_X + PICK_W - 14, y + PICK_Y + 2, 12, 12, "x",
                    inRect(ax, ay, PICK_X + PICK_W - 14, PICK_Y + 2, 12, 12));
            fluidSearch.drawTextBox();

            int colW = (PICK_W - 8) / PICK_COLS;
            int totalRows = (filteredFluids.size() + PICK_COLS - 1) / PICK_COLS;
            for (int r = 0; r < PICK_ROWS; r++) {
                for (int col = 0; col < PICK_COLS; col++) {
                    int idx = (fluidScroll + r) * PICK_COLS + col;
                    if (idx >= filteredFluids.size()) {
                        continue;
                    }
                    Fluid f = filteredFluids.get(idx);
                    int rx = PICK_X + 2 + col * colW;
                    int ry = PICK_LIST_Y + r * PICK_ROW_H;
                    boolean hov = inRect(ax, ay, rx, ry, colW - 2, PICK_ROW_H - 1);
                    Gui.drawRect(x + rx, y + ry, x + rx + colW - 2, y + ry + PICK_ROW_H - 1,
                            hov ? 0xFF1F3C4E : 0xFF121D27);
                    GuiStyleSA.fluid(mc, f, x + rx + 2, y + ry + 1, 13, 13);
                }
            }
            GuiStyleSA.scrollbar(x + PICK_X + PICK_W - 5, y + PICK_LIST_Y, PICK_ROWS * PICK_ROW_H - 2,
                    PICK_ROWS, totalRows, fluidScroll);
        }
    }

    private void drawTab(int x, int y, int w, int h, String label, boolean active, boolean hover) {
        int bg = active ? 0xFF163646 : (hover ? 0xFF213240 : GuiStyleSA.FIELD);
        GuiStyleSA.inset(x, y, w, h, bg);
        if (active) {
            drawBorder(x, y, w, h, GuiStyleSA.CORNER);
        }
        int tw = fontRendererObj.getStringWidth(label);
        float k = tw > w - 4 ? Math.max(0.65F, (w - 4) / (float) tw) : 0.80F;
        drawScaledText(label, x + Math.max(2, (w - (int) (tw * k)) / 2), y + (h - (int) (8 * k)) / 2, k,
                active ? 0xE8FAFF : 0xA8C0D0);
    }

    private void drawSmallBtn(int x, int y, int w, int h, String label, boolean hover) {
        GuiStyleSA.inset(x, y, w, h, hover ? 0xFF234254 : 0xFF182834);
        int tw = fontRendererObj.getStringWidth(label);
        float k = tw > w - 4 ? Math.max(0.60F, (w - 4) / (float) tw) : 0.78F;
        drawScaledText(label, x + Math.max(2, (w - (int) (tw * k)) / 2), y + (h - (int) (8 * k)) / 2, k, 0xE2F2FA);
    }

    /** A grey AE2-like arrow pointing right. */
    private static void arrow(int x, int y, int len) {
        Gui.drawRect(x, y + 3, x + len - 4, y + 5, 0xFF707070);
        for (int i = 0; i < 4; i++) {
            Gui.drawRect(x + len - 4 + i, y + i, x + len - 3 + i, y + 8 - i, 0xFF707070);
        }
    }

    private static void arrowCyan(int x, int y, int len) {
        Gui.drawRect(x, y + 3, x + len - 4, y + 5, GuiStyleSA.CORNER);
        for (int i = 0; i < 4; i++) {
            Gui.drawRect(x + len - 4 + i, y + i, x + len - 3 + i, y + 8 - i, GuiStyleSA.CORNER);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        GuiStyleSA.title(fontRendererObj, LangSAAE.tr("tile.siliconageae2.encoder.name"), 8, 6, TAB0_X - 12);

        ItemStack hoverStack = null;
        String hoverFluid = null;
        List<MachineRecipe> all = c.recipes();

        if (!c.clientCustomMode) {
            if (machineSearch.getText().isEmpty() && !machineSearch.isFocused()) {
                fontRendererObj.drawString(LangSAAE.tr("saae.gui.search.machine"), ContainerEncoderSA.MACH_X + 5, ContainerEncoderSA.SEARCH_Y + 2, 0x9AA4AE);
            }
            if (recipeSearch.getText().isEmpty() && !recipeSearch.isFocused()) {
                fontRendererObj.drawString(LangSAAE.tr("saae.gui.search.recipe"), ContainerEncoderSA.REC_X + 5, ContainerEncoderSA.SEARCH_Y + 2, 0x9AA4AE);
            }
            List<MachineType> types = CoreRecipesSA.types();
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            for (int i = 0; i < ContainerEncoderSA.ROWS; i++) {
                int ry = ContainerEncoderSA.LIST_Y + i * ContainerEncoderSA.ROW_H + 1;
                if (machineScroll + i < machines.size()) {
                    MachineType t = types.get(machines.get(machineScroll + i));
                    item(BlockMachineSC.stackOf(t, 1), ContainerEncoderSA.MACH_X + 2, ry, false);
                    text(fontRendererObj.trimStringToWidth(t.localizedName(), ContainerEncoderSA.MACH_W - 28), ContainerEncoderSA.MACH_X + 20, ry + 4, 0xE6F0FA);
                }
                if (recipeScroll + i < recipes.size()) {
                    FluidPatternData d = CoreRecipesSA.pattern(all.get(recipes.get(recipeScroll + i)), 1);
                    ItemStack icon = d.outputs.get(0);
                    item(icon, ContainerEncoderSA.REC_X + 2, ry, true);
                    String note = fluidNote(d);
                    int nw = fontRendererObj.getStringWidth(note);
                    text(fontRendererObj.trimStringToWidth(icon.getDisplayName(), ContainerEncoderSA.REC_W - 31 - nw), ContainerEncoderSA.REC_X + 23, ry + 4, 0xE6F0FA);
                    text(note, ContainerEncoderSA.REC_X + ContainerEncoderSA.REC_W - 8 - nw, ry + 4, 0x55E0F0);
                }
            }
        } else {
            hoverStack = drawCustomForeground(mx, my);
            if (hoverStack == null) {
                hoverFluid = customFluidHover(mx, my);
            }
        }

        // Multiplier and preview of the active recipe or custom pattern
        String m = "x" + c.mult;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        fontRendererObj.drawString(m, ContainerEncoderSA.RIGHT_X + 113 - fontRendererObj.getStringWidth(m) / 2, 40, GuiStyleSA.LABEL);

        FluidPatternData preview = null;
        FluidPatternData basePreview = null;
        MachineRecipe r = null;
        if (c.clientCustomMode) {
            FluidPatternData cd = c.clientCustomPreview();
            if (cd != null && (!cd.inputs.isEmpty() || !cd.outputs.isEmpty() || !cd.fluids.isEmpty())) {
                preview = cd;
            }
        } else {
            r = c.chosen();
            if (r != null) {
                basePreview = CoreRecipesSA.pattern(r, c.mult);
                preview = CoreRecipesSA.pattern(r, c.mult, c.clientOrePrefs);
            }
        }

        int px = ContainerEncoderSA.RIGHT_X, py = ContainerEncoderSA.PREVIEW_Y;
        int hoverOreIdx = -1;
        if (preview != null) {
            GL11.glEnable(GL11.GL_LIGHTING);
            for (int i = 0; i < preview.inputs.size() && i < 9; i++) {
                int ix = px + 4 + (i % 3) * 18, iy = py + 4 + (i / 3) * 18;
                itemWithBigCount(preview.inputs.get(i), ix, iy);
                if (over(mx, my, ix, iy)) {
                    hoverStack = preview.inputs.get(i);
                    hoverOreIdx = i;
                }
            }
            for (int i = 0; i < preview.outputs.size() && i < 4; i++) {
                int ix = px + 118 + (i % 2) * 18, iy = py + 14 + (i / 2) * 18;
                itemWithBigCount(preview.outputs.get(i), ix, iy);
                if (over(mx, my, ix, iy)) {
                    hoverStack = preview.outputs.get(i);
                }
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            for (int i = 0; i < preview.fluids.size() && i < 2; i++) {
                FluidStack f = preview.fluids.get(i);
                int fx = px + 64, fy = py + 4 + i * 27;
                GuiStyleSA.fluid(mc, f.getFluid(), fx, fy, 16, 16);
                GL11.glPushMatrix();
                GL11.glTranslatef(fx, fy + 17, 300F);
                GL11.glScalef(0.5F, 0.5F, 1F);
                fontRendererObj.drawString(f.amount + " mB", 0, 0, 0x1060A0);
                GL11.glPopMatrix();
                if (over(mx, my, fx, fy)) {
                    hoverFluid = "\u00a7b" + f.amount + " mB " + f.getLocalizedName();
                }
            }
            if (r != null && r.defectChance > 0F) {
                String dl = LangSAAE.tr("saae.gui.defect.short", Math.round(r.defectChance * 1000F) / 10F);
                fontRendererObj.drawString(dl, px, ContainerEncoderSA.SEARCH_Y + 2, 0x8A5A00);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        fontRendererObj.drawString(LangSAAE.tr("container.inventory"), ContainerEncoderSA.INV_X, ContainerEncoderSA.INV_Y - 10, GuiStyleSA.LABEL);

        int[] row = rowAt(mx, my);
        if (row != null && row[0] == 1) {
            drawHoveringText(details(all.get(recipes.get(row[1]))), mx - guiLeft, my - guiTop, fontRendererObj);
        } else if (hoverStack != null) {
            if (!c.clientCustomMode && hoverOreIdx >= 0 && basePreview != null && hoverOreIdx < basePreview.inputs.size()) {
                ItemStack orig = basePreview.inputs.get(hoverOreIdx);
                List<ItemStack> vars = CoreRecipesSA.oreVariants(orig);
                if (vars.size() > 1) {
                    renderOreVariantTip(hoverStack, vars, mx - guiLeft, my - guiTop);
                } else {
                    renderToolTip(hoverStack, mx - guiLeft, my - guiTop);
                }
            } else {
                renderToolTip(hoverStack, mx - guiLeft, my - guiTop);
            }
        } else if (hoverFluid != null) {
            List<String> l = new ArrayList<String>();
            l.add(hoverFluid);
            drawHoveringText(l, mx - guiLeft, my - guiTop, fontRendererObj);
        }
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    private ItemStack drawCustomForeground(int mx, int my) {
        ItemStack hovered = null;
        drawScaledText(LangSAAE.tr("saae.enc.custom.in"), CIN_X, 26, 0.78F, 0x7CE0F5);
        drawScaledText(LangSAAE.tr("saae.enc.custom.fluids"), CFL_X, 26, 0.78F, 0x7CE0F5);
        drawScaledText(LangSAAE.tr("saae.enc.custom.out"), COUT_X, 26, 0.78F, 0x8CE0A0);

        // Render ghost items (inputs 3x3 & outputs 2x2)
        for (int i = 0; i < TileEncoderSA.CUSTOM_IN; i++) {
            ItemStack s = c.clientCustomIn[i];
            int sx = CIN_X + (i % 3) * 18, sy = CIN_Y + (i / 3) * 18;
            if (s != null) {
                itemWithBigCount(s, sx, sy);
                if (over(mx, my, sx, sy)) {
                    hovered = s;
                }
            }
        }
        for (int i = 0; i < TileEncoderSA.CUSTOM_OUT; i++) {
            ItemStack s = c.clientCustomOut[i];
            int sx = COUT_X + (i % 2) * 18, sy = COUT_Y + (i / 2) * 18;
            if (s != null) {
                itemWithBigCount(s, sx, sy);
                if (over(mx, my, sx, sy)) {
                    hovered = s;
                }
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);

        // Fluid slot labels
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            int fy = CFL_Y0 + i * CFL_STEP;
            FluidStack f = c.clientCustomFluids[i];
            if (f != null && f.getFluid() != null) {
                String fn = f.getLocalizedName();
                drawScaledText(trimScaled(fn, 92, 0.72F), CFL_X + 20, fy, 0.72F, 0xE6F4FA);
                drawScaledText(f.amount + " mB", CFL_X + 20, fy + 10, 0.72F, 0x5AD0E8);
            } else {
                drawScaledText(LangSAAE.tr("saae.enc.custom.fluid.empty"), CFL_X + 20, fy + 4, 0.72F, 0x6F889B);
            }
        }

        // Bottom half: fluid picker text OR help hints
        if (pickingFluidSlot >= 0) {
            drawScaledText(LangSAAE.tr("saae.enc.custom.pick", pickingFluidSlot + 1), PICK_X + 5, PICK_Y + 4, 0.78F, 0x7CE0F5);
            if (fluidSearch.getText().isEmpty() && !fluidSearch.isFocused()) {
                drawScaledText(LangSAAE.tr("saae.iterm.search.hint"), PICK_X + 130, PICK_Y + 4, 0.78F, 0x708899);
            }
            int colW = (PICK_W - 8) / PICK_COLS;
            for (int r = 0; r < PICK_ROWS; r++) {
                for (int col = 0; col < PICK_COLS; col++) {
                    int idx = (fluidScroll + r) * PICK_COLS + col;
                    if (idx >= filteredFluids.size()) {
                        continue;
                    }
                    Fluid f = filteredFluids.get(idx);
                    String loc = f.getLocalizedName(new FluidStack(f, 1));
                    int rx = PICK_X + 2 + col * colW;
                    int ry = PICK_LIST_Y + r * PICK_ROW_H;
                    drawScaledText(trimScaled(loc, colW - 22, 0.75F), rx + 18, ry + 4, 0.75F, 0xDCEAF4);
                }
            }
        } else {
            int hx = 16, hy = 110, hw = 322;
            drawScaledText(LangSAAE.tr("saae.enc.custom.hint.0"), hx, hy, 0.78F, 0x5AD0E8);
            drawScaledText(trimScaled(LangSAAE.tr("saae.enc.custom.hint.1"), hw, 0.72F), hx, hy + 14, 0.72F, 0xC8DCE8);
            drawScaledText(trimScaled(LangSAAE.tr("saae.enc.custom.hint.2"), hw, 0.72F), hx, hy + 26, 0.72F, 0xC8DCE8);
            drawScaledText(trimScaled(LangSAAE.tr("saae.enc.custom.hint.3"), hw, 0.72F), hx, hy + 38, 0.72F, 0xC8DCE8);
            drawScaledText(trimScaled(LangSAAE.tr("saae.enc.custom.hint.4"), hw, 0.72F), hx, hy + 50, 0.72F, 0xA8C4D6);
            FluidPatternData cd = c.clientCustomPreview();
            boolean ready = cd != null && cd.valid();
            drawScaledText(LangSAAE.tr(ready ? "saae.enc.custom.ready" : "saae.enc.custom.need"),
                    hx, hy + 68, 0.78F, ready ? 0x62E88E : 0xF0A848);
        }
        return hovered;
    }

    private String customFluidHover(int mx, int my) {
        for (int i = 0; i < TileEncoderSA.CUSTOM_FLUIDS; i++) {
            int fy = CFL_Y0 + i * CFL_STEP;
            if (over(mx, my, CFL_X, fy)) {
                FluidStack f = c.clientCustomFluids[i];
                return f == null ? "\u00a77" + LangSAAE.tr("saae.enc.custom.fluid.tip")
                        : "\u00a7b" + f.amount + " mB " + f.getLocalizedName();
            }
        }
        return null;
    }

    private boolean over(int mx, int my, int x, int y) {
        int ax = mx - guiLeft, ay = my - guiTop;
        return ax >= x && ax < x + 16 && ay >= y && ay < y + 16;
    }

    private void item(ItemStack s, int x, int y, boolean count) {
        GL11.glEnable(GL11.GL_LIGHTING);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        if (count) {
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        }
    }

    private void itemWithBigCount(ItemStack s, int x, int y) {
        GL11.glEnable(GL11.GL_LIGHTING);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        if (s.stackSize <= 99) {
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        } else {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            String txt = String.valueOf(s.stackSize);
            float k = 0.65F;
            int w = (int) (fontRendererObj.getStringWidth(txt) * k);
            GL11.glPushMatrix();
            GL11.glTranslatef(x + 16 - w, y + 11, 250F);
            GL11.glScalef(k, k, 1F);
            fontRendererObj.drawStringWithShadow(txt, 0, 0, 0xFFFFFF);
            GL11.glPopMatrix();
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }

    private void text(String s, int x, int y, int color) {
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        fontRendererObj.drawString(s, x, y, color);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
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
        return fontRendererObj.trimStringToWidth(text, Math.max(4, limit - 8)) + "..";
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

    private void clickSound() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(
                new ResourceLocation("gui.button.press"), 1.0F));
    }

    /** The fluids one run takes: "+100 mB" (the sum), nothing for a recipe without fluids. */
    private static String fluidNote(FluidPatternData d) {
        int mb = 0;
        for (FluidStack f : d.fluids) {
            mb += f.amount;
        }
        return mb == 0 ? "" : "+" + mb + " mB";
    }

    /** The recipe's pattern at the chosen multiplier, line by line, and the tools to put in the machine. */
    List<String> details(MachineRecipe r) {
        FluidPatternData d = CoreRecipesSA.pattern(r, c.mult, c.clientOrePrefs);
        List<String> out = new ArrayList<String>();
        out.add(LangSAAE.tr("saae.pattern.tip.in"));
        for (ItemStack s : d.inputs) {
            out.add("  \u00a77" + s.stackSize + " x " + s.getDisplayName());
        }
        for (FluidStack f : d.fluids) {
            out.add("  \u00a7b" + f.amount + " mB " + f.getLocalizedName());
        }
        out.add(LangSAAE.tr("saae.pattern.tip.out"));
        for (ItemStack s : d.outputs) {
            out.add("  \u00a7a" + s.stackSize + " x " + s.getDisplayName());
        }
        List<ItemStack> tools = CoreRecipesSA.tools(r);
        if (!tools.isEmpty()) {
            out.add(LangSAAE.tr("saae.gui.tools"));
            for (ItemStack s : tools) {
                out.add("  \u00a76" + s.getDisplayName());
            }
        }
        if (r.defectChance > 0F) {
            out.add(LangSAAE.tr("saae.gui.defect", Math.round(r.defectChance * 1000F) / 10F));
        }
        return out;
    }

    private boolean handlePreviewOreClick(int ax, int ay, int button) {
        MachineRecipe r = c.chosen();
        if (r == null) {
            return false;
        }
        int px = ContainerEncoderSA.RIGHT_X, py = ContainerEncoderSA.PREVIEW_Y;
        FluidPatternData base = CoreRecipesSA.pattern(r, 1);
        FluidPatternData cur = CoreRecipesSA.pattern(r, 1, c.clientOrePrefs);
        for (int i = 0; i < base.inputs.size() && i < 9; i++) {
            int sx = px + 4 + (i % 3) * 18, sy = py + 4 + (i / 3) * 18;
            if (!inRect(ax, ay, sx - 1, sy - 1, 18, 18)) {
                continue;
            }
            ItemStack orig = base.inputs.get(i);
            String key = CoreRecipesSA.oreKey(orig);
            List<ItemStack> vars = CoreRecipesSA.oreVariants(orig);
            if (key == null || vars.size() <= 1) {
                return false;
            }
            ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
            ItemStack chosen = null;
            if (held != null && held.getItem() != null && key.equals(CoreRecipesSA.oreKey(held))) {
                ItemStack h = held.copy();
                h.stackSize = 1;
                chosen = h.isItemEqual(vars.get(0)) && ItemStack.areItemStackTagsEqual(h, vars.get(0)) ? null : h;
            } else if (button == 2 || (button == 1 && isShiftKeyDown())) {
                chosen = null;
            } else {
                ItemStack shown = i < cur.inputs.size() ? cur.inputs.get(i) : orig;
                int curIdx = findVariantIndex(vars, shown);
                int nextIdx = button == 1 ? (curIdx - 1 + vars.size()) % vars.size() : (curIdx + 1) % vars.size();
                chosen = nextIdx == 0 ? null : vars.get(nextIdx);
            }
            if (chosen == null) {
                c.clientOrePrefs.remove(key);
            } else {
                c.clientOrePrefs.put(key, chosen.copy());
            }
            EncoderNetSA.sendToServer(EncoderNetSA.MsgAction.orePref(c.windowId, key, chosen));
            clickSound();
            return true;
        }
        return false;
    }

    private static int findVariantIndex(List<ItemStack> vars, ItemStack shown) {
        if (shown == null) {
            return 0;
        }
        for (int i = 0; i < vars.size(); i++) {
            if (vars.get(i).isItemEqual(shown) && ItemStack.areItemStackTagsEqual(vars.get(i), shown)) {
                return i;
            }
        }
        return 0;
    }

    @SuppressWarnings("unchecked")
    private void renderOreVariantTip(ItemStack stack, List<ItemStack> vars, int rx, int ry) {
        List<String> lines = new ArrayList<String>();
        List<String> raw = stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips);
        for (int i = 0; i < raw.size(); i++) {
            lines.add(i == 0 ? stack.getRarity().rarityColor + raw.get(i) : "\u00a77" + raw.get(i));
        }
        int idx = findVariantIndex(vars, stack);
        lines.add("\u00a7b" + LangSAAE.tr("saae.enc.ore.variant", idx + 1, vars.size(), modNameOf(stack)));
        lines.add("\u00a77" + LangSAAE.tr("saae.enc.ore.hint"));
        drawHoveringText(lines, rx, ry, fontRendererObj);
    }

    private static String modNameOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "?";
        }
        try {
            cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier uid =
                    cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor(stack.getItem());
            if (uid == null || uid.modId == null || uid.modId.isEmpty()) {
                return "Minecraft";
            }
            cpw.mods.fml.common.ModContainer mc = cpw.mods.fml.common.Loader.instance().getIndexedModList().get(uid.modId);
            return mc != null && mc.getName() != null && !mc.getName().isEmpty() ? mc.getName() : uid.modId;
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
