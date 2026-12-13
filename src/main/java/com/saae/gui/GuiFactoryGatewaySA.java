package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import com.saae.tile.TileFactoryGatewaySA;
import com.saae.util.LangSAAE;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** The ME Factory Gateway's screen (ContainerFactoryGatewaySA): the status, two switches, the lines' list with the stock to keep. */
public class GuiFactoryGatewaySA extends GuiContainer {

    static final int ST_X = 8, ST_Y = 18, ST_W = 324, ST_H = 24;
    static final int BTN_Y = 46;
    static final int HEAD_Y = 72, LIST_X = 8, LIST_Y = 82, LIST_W = 316, ROW_H = 18, ROWS = 8;
    /** The columns, from the list's left. */
    static final int C_NAME = 22, C_PLANT = 132, C_ORDER = 180, C_ME = 222, C_MINUS = 266, C_KEEP = 278, C_PLUS = 302, BTN_W = 10;

    /** Ore mode (2026-12-10): the chosen ores' list, the «add an ore» drop-down with a search over the ores the plant takes now. */
    static final int ORE_HEAD_Y = 76, ORE_LIST_Y = 92, ORE_ROWS = 7, DEL_X = LIST_W - 14, DEL_W = 11;
    static final int DD_X = 172, DD_W = 160, BOX_X = 118, BOX_W = DD_X + DD_W - BOX_X, DD_Y = 70, DD_SEARCH_Y = DD_Y + 22, DD_LIST_Y = DD_SEARCH_Y + 16, DD_ROWS = 7;
    static final int BTN_ADD = 1000;  // client only: opens the drop-down

    private final ContainerFactoryGatewaySA c;
    private GuiButton orePage, oreLine, targetBtn, autoCraftBtn;
    private boolean editingOres;

    private boolean showOres() {
        return c.oreMode() && (!c.hasOreLineSwitch() || editingOres);
    }
    private int first;
    private boolean dropOpen;
    private int dropFirst;
    private GuiTextField search;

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
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_MODE, guiLeft + 8, guiTop + BTN_Y, 104, 20, ""));
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_FEED, guiLeft + 115, guiTop + BTN_Y, 70, 20, ""));
        buttonList.add(new GuiButton(ContainerFactoryGatewaySA.BTN_BYPRODUCTS, guiLeft + 261, guiTop + BTN_Y, 71, 20, ""));
        if (c.oreMode()) {
            buttonList.add(new GuiButton(BTN_ADD, guiLeft + DD_X, guiTop + DD_Y - 1, DD_W, 20, ""));
            String q = search == null ? "" : search.getText();
            search = new GuiTextField(fontRendererObj, guiLeft + BOX_X + 2, guiTop + DD_SEARCH_Y, BOX_W - 4, 12);
            search.setMaxStringLength(40);
            search.setText(q);
            search.setFocused(dropOpen);
        }
        autoCraftBtn = new GuiButton(ContainerFactoryGatewaySA.BTN_AUTOCRAFT, guiLeft + 188, guiTop + BTN_Y, 70, 20, "");
        buttonList.add(autoCraftBtn);
        oreLine = new GuiButton(ContainerFactoryGatewaySA.BTN_ORE_LINE, guiLeft + 204, guiTop + 2, 128, 15, "");
        oreLine.visible = false;
        buttonList.add(oreLine);
        orePage = new GuiButton(1001, guiLeft + 110, guiTop + 2, 91, 15, "");
        orePage.visible = false;
        buttonList.add(orePage);
        targetBtn = new GuiButton(ContainerFactoryGatewaySA.BTN_TARGET, guiLeft + 204, guiTop + 2, 128, 15, "");
        targetBtn.visible = false;
        buttonList.add(targetBtn);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        orePage.visible = c.hasOreLineSwitch();
        orePage.displayString = LangSAAE.tr(editingOres ? "saae.gw.page.products" : "saae.gw.page.ores");
        if (c.oreMode()) {
            ((GuiButton) buttonList.get(3)).visible = showOres();
        }
        oreLine.visible = c.hasOreLineSwitch();
        oreLine.displayString = LangSAAE.tr(c.oreLineOn() ? "saae.gw.ore.line.on" : "saae.gw.ore.line.off");
        targetBtn.visible = c.isElectronicsPlant();
        targetBtn.displayString = LangSAAE.tr("saae.gw.target." + c.sputterTarget());
        ((GuiButton) buttonList.get(0)).displayString = LangSAAE.tr(c.mode() == TileFactoryGatewaySA.MODE_ME_ONLY
                ? "saae.gw.mode.me" : "saae.gw.mode.normal");
        ((GuiButton) buttonList.get(0)).visible = !showOres();
        ((GuiButton) buttonList.get(0)).enabled = !c.grouped();
        if (c.grouped()) ((GuiButton) buttonList.get(0)).displayString = LangSAAE.tr("saae.multi.managed");
        GuiButton feed = (GuiButton) buttonList.get(1);
        feed.displayString = LangSAAE.tr(!c.feed() ? "saae.gw.feed.off" : showOres() || c.itemLines() ? "saae.gw.feed.materials"
                : c.feedMode() == 2 ? "saae.gw.feed.ore" : "saae.gw.feed.on");
        GuiButton byproducts = (GuiButton) buttonList.get(2);
        byproducts.visible = !showOres();
        byproducts.displayString = LangSAAE.tr(c.byproducts() ? "saae.gw.byp.on" : "saae.gw.byp.off");
        if (autoCraftBtn != null) {
            autoCraftBtn.visible = true;
            autoCraftBtn.displayString = LangSAAE.tr(c.autoCraft() ? "saae.gw.autocraft.on" : "saae.gw.autocraft.off");
        }
        if (showOres()) {
            ((GuiButton) buttonList.get(3)).displayString = LangSAAE.tr("saae.gw.ore.add") + (dropOpen ? " \u25B2" : " \u25BC");
            search.updateCursorCounter();
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b == orePage) {
            editingOres = !editingOres;
            first = 0;
            dropOpen = false;
            search.setFocused(false);
            return;
        }
        if (b.id == BTN_ADD) {
            dropOpen = !dropOpen;
            dropFirst = 0;
            search.setFocused(dropOpen);
            return;
        }
        mc.playerController.sendEnchantPacket(c.windowId, b.id);
    }

    // ---- ore mode ----

    /** The chosen cells in order (empty ones skipped). */
    private List<Integer> chosen() {
        List<Integer> out = new ArrayList<Integer>();
        for (int i = 0; i < ContainerFactoryGatewaySA.ORES; i++) {
            if (c.chosenOre(i) != null) {
                out.add(i);
            }
        }
        return out;
    }

    private boolean isChosen(ItemStack s) {
        for (int i = 0; i < ContainerFactoryGatewaySA.ORES; i++) {
            ItemStack o = c.chosenOre(i);
            if (o != null && o.isItemEqual(s)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the plant takes this ore now (it is among the candidates). */
    private boolean taken(ItemStack s) {
        for (int k = 0; k < ContainerFactoryGatewaySA.CANDIDATES; k++) {
            ItemStack o = c.candidate(k);
            if (o != null && o.isItemEqual(s)) {
                return true;
            }
        }
        return false;
    }

    /** The drop-down's rows: candidates not chosen yet that match the search, by name. */
    private List<Integer> dropRows() {
        String q = search == null ? "" : search.getText().trim().toLowerCase();
        List<Integer> out = new ArrayList<Integer>();
        for (int k = 0; k < ContainerFactoryGatewaySA.CANDIDATES; k++) {
            ItemStack s = c.candidate(k);
            if (s != null && !isChosen(s) && (q.isEmpty() || s.getDisplayName().toLowerCase().contains(q) || modName(s).toLowerCase().contains(q))) {
                out.add(k);
            }
        }
        java.util.Collections.sort(out, new java.util.Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int byName = c.candidate(a).getDisplayName().compareToIgnoreCase(c.candidate(b).getDisplayName());
                return byName != 0 ? byName : modName(c.candidate(a)).compareToIgnoreCase(modName(c.candidate(b)));
            }
        });
        return out;
    }

    /** The mod an item comes of (several mods add «Copper Ore»). */
    static String modName(ItemStack s) {
        cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id = s == null ? null
                : cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor(s.getItem());
        if (id == null || "minecraft".equals(id.modId)) {
            return "Minecraft";
        }
        cpw.mods.fml.common.ModContainer mod = cpw.mods.fml.common.Loader.instance().getIndexedModList().get(id.modId);
        return mod == null ? id.modId : mod.getName();
    }

    /** The name, and the mod in grey at the right (shortened first when both don't fit). */
    private void nameAndMod(String name, String mod, int x, int right, int y, int color) {
        int room = right - x, modW = Math.min(fontRendererObj.getStringWidth(mod), Math.max(40, room * 2 / 5));
        String m = fontRendererObj.trimStringToWidth(mod, modW);
        int mw = fontRendererObj.getStringWidth(m);
        String n = fontRendererObj.trimStringToWidth(name, room - mw - 6);
        fontRendererObj.drawString(n, x, y, color);
        fontRendererObj.drawString(m, right - mw, y, 0x707A88);
    }

    private void item(ItemStack s, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), s, x, y);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    /** Window coordinates inside the drop-down box. */
    private boolean inDrop(int ax, int ay) {
        return dropOpen && ax >= BOX_X - 2 && ax < BOX_X + BOX_W + 2 && ay >= DD_SEARCH_Y - 3 && ay < DD_LIST_Y + DD_ROWS * ROW_H + 2;
    }

    private void drawOres(int mx, int my) {
        List<Integer> list = chosen();
        first = Math.max(0, Math.min(first, list.size() - ORE_ROWS));
        GuiStyleSA.field(guiLeft + LIST_X, guiTop + ORE_LIST_Y, LIST_W, ORE_ROWS * ROW_H);
        GuiStyleSA.scrollbar(guiLeft + LIST_X + LIST_W + 2, guiTop + ORE_LIST_Y, ORE_ROWS * ROW_H, ORE_ROWS, list.size(), first);
        boolean overDrop = inDrop(mx - guiLeft, my - guiTop);
        for (int r = 0; r < ORE_ROWS && first + r < list.size(); r++) {
            int x = guiLeft + LIST_X, y = guiTop + ORE_LIST_Y + r * ROW_H;
            if (!overDrop && mx >= x && mx < x + LIST_W && my >= y && my < y + ROW_H) {
                Gui.drawRect(x, y, x + LIST_W, y + ROW_H, GuiStyleSA.HOVER);
            }
            item(c.chosenOre(list.get(first + r)), x + 2, y + 1);
        }
    }

    private List<String> oreForeground(int mx, int my) {
        List<Integer> list = chosen();
        fontRendererObj.drawString(LangSAAE.tr("saae.gw.ore.title") + " (" + list.size() + "/" + ContainerFactoryGatewaySA.ORES + ")", LIST_X,
                ORE_HEAD_Y, GuiStyleSA.LABEL);
        int ax = mx - guiLeft, ay = my - guiTop;
        boolean overDrop = inDrop(ax, ay);
        List<String> tip = null;
        for (int r = 0; r < ORE_ROWS && first + r < list.size(); r++) {
            ItemStack s = c.chosenOre(list.get(first + r));
            int y = ORE_LIST_Y + r * ROW_H;
            boolean ok = taken(s);
            String name = s.getDisplayName(), mod = modName(s);
            int right = LIST_X + DEL_X - 6;
            if (!ok) {
                String n = LangSAAE.tr("saae.gw.ore.notnow");
                right -= fontRendererObj.getStringWidth(n);
                fontRendererObj.drawString(n, right, y + 5, 0xFF8080);
                right -= 8;
            }
            nameAndMod(name, mod, LIST_X + C_NAME, right, y + 5, ok ? 0xE0E0E0 : 0x909090);
            button(LIST_X + DEL_X, y + 3, "x", overDrop ? -1 : mx, my);
            if (!overDrop && ax >= LIST_X && ax < LIST_X + LIST_W && ay >= y && ay < y + ROW_H) {
                tip = new ArrayList<String>();
                tip.add("§b" + name);
                tip.add("§9" + mod);
                if (!ok) {
                    tip.add("§c" + LangSAAE.tr("saae.gw.ore.notnow.tip"));
                }
                tip.add("§8" + LangSAAE.tr("saae.gw.ore.del.tip"));
            }
        }
        if (list.isEmpty()) {
            fontRendererObj.drawSplitString(LangSAAE.tr("saae.gw.ore.empty"), LIST_X + 6, ORE_LIST_Y + 6, LIST_W - 12, 0x909090);
        }
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(LangSAAE.tr("saae.gw.ore.help"), xSize - 16), LIST_X,
                ORE_LIST_Y + ORE_ROWS * ROW_H + 8, GuiStyleSA.LABEL);
        return tip;
    }

    /** The open drop-down, over everything (screen coordinates). @return its tooltip. */
    private List<String> drawDrop(int mx, int my) {
        int x = guiLeft + BOX_X, top = guiTop + DD_SEARCH_Y - 3, bottom = guiTop + DD_LIST_Y + DD_ROWS * ROW_H + 2;
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);      // the list under it never shows through
        Gui.drawRect(x - 3, top - 1, x + BOX_W + 3, bottom + 1, 0xFF000000);
        GuiStyleSA.field(x - 2, top, BOX_W + 4, bottom - top);
        search.drawTextBox();
        if (search.getText().isEmpty() && !search.isFocused()) {
            fontRendererObj.drawString(LangSAAE.tr("saae.gw.ore.search"), search.xPosition + 4, search.yPosition + 2, 0x707070);
        }
        List<Integer> rows = dropRows();
        dropFirst = Math.max(0, Math.min(dropFirst, rows.size() - DD_ROWS));
        GuiStyleSA.scrollbar(x + BOX_W - 4, guiTop + DD_LIST_Y, DD_ROWS * ROW_H, DD_ROWS, rows.size(), dropFirst);
        List<String> tip = null;
        for (int r = 0; r < DD_ROWS && dropFirst + r < rows.size(); r++) {
            ItemStack s = c.candidate(rows.get(dropFirst + r));
            int y = guiTop + DD_LIST_Y + r * ROW_H;
            boolean over = mx >= x && mx < x + BOX_W - 5 && my >= y && my < y + ROW_H;
            if (over) {
                Gui.drawRect(x, y, x + BOX_W - 5, y + ROW_H, GuiStyleSA.PICKED);
                tip = new ArrayList<String>();
                tip.add("§b" + s.getDisplayName());
                tip.add("§9" + modName(s));
                tip.add("§8" + LangSAAE.tr("saae.gw.ore.pick.tip"));
            }
            item(s, x + 2, y + 1);
            nameAndMod(s.getDisplayName(), modName(s), x + 22, x + BOX_W - 8, y + 5, 0xE0E0E0);
        }
        if (rows.isEmpty()) {
            boolean none = c.candidate(0) == null;
            fontRendererObj.drawSplitString(LangSAAE.tr(none ? "saae.gw.ore.none" : "saae.gw.ore.nomatch"), x + 4, guiTop + DD_LIST_Y + 4, BOX_W - 10,
                    0x909090);
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
        return tip;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GuiStyleSA.panel(guiLeft, guiTop, xSize, ySize);
        GuiStyleSA.field(guiLeft + ST_X, guiTop + ST_Y, ST_W, ST_H);
        if (showOres()) {
            drawOres(mx, my);
            GL11.glColor4f(1F, 1F, 1F, 1F);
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

    private String lineReason(int line, int missing) {
        if (missing >= 0) {
            return LangSAAE.tr("sc.gui.factory.line.state.nomachine", LangSAAE.tr("sc.gui.factory.line.kinds." + missing));
        }
        int state = c.line(line, ContainerFactoryGatewaySA.L_STATE);
        if (state >= 201) {
            return LangSAAE.tr("saae.multi.toolcraft", LangSAAE.tr("sc.gui.factory.elec.tool." + (state - 201)));
        }
        if (state >= 100) {
            return LangSAAE.tr("sc.gui.factory.chips.state.lacks", LangSAAE.tr("sc.gui.factory.chips.of." + (state - 100)));
        }
        switch (state) {
            case com.sc.tileentity.TileEntityFactoryAdvSC.L_NO_MAGNESIUM: return LangSAAE.tr("saae.gw.wait.magnesium");
            case com.sc.tileentity.TileEntityFactoryAdvSC.L_NO_COAL: return LangSAAE.tr("sc.gui.factory.line.state.nocoal");
            case com.sc.tileentity.TileEntityFactoryAdvSC.L_NO_WATER: return LangSAAE.tr("sc.gui.factory.line.state.nowater");
            case com.sc.tileentity.TileEntityFactoryAdvSC.L_NO_HALITE: return LangSAAE.tr("sc.gui.factory.line.state.nohalite");
            case com.sc.tileentity.TileEntityFactoryAdvSC.L_NO_IRON: return LangSAAE.tr("sc.gui.factory.line.state.noiron");
            default: return "";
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
        if (showOres()) {
            List<String> tip = oreForeground(mx, my);
            GuiButton feed = (GuiButton) buttonList.get(1);
            if (tip == null && !dropOpen && mx >= feed.xPosition && mx < feed.xPosition + feed.width && my >= feed.yPosition
                    && my < feed.yPosition + feed.height) {
                tip = new ArrayList<String>();
                for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gw.ore.feed.tip"), 180)) {
                    tip.add("§7" + o);
                }
            }
            if (tip == null && !dropOpen && autoCraftBtn != null && autoCraftBtn.visible
                    && mx >= autoCraftBtn.xPosition && mx < autoCraftBtn.xPosition + autoCraftBtn.width
                    && my >= autoCraftBtn.yPosition && my < autoCraftBtn.yPosition + autoCraftBtn.height) {
                tip = new ArrayList<String>();
                for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gw.autocraft.tip"), 180)) {
                    tip.add("§7" + o);
                }
            }
            pendingTip = tip;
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
            int missing = c.line(l, ContainerFactoryGatewaySA.L_LACK) - 1;
            String reason = lineReason(l, missing);
            int width = C_PLANT - C_NAME - 4;
            int muted = 0x879098;
            int state = c.line(l, ContainerFactoryGatewaySA.L_STATE);
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(name, width), hx + C_NAME, reason.isEmpty() ? y : y - 5, missing >= 0 ? muted : 0xE0E0E0);
            if (!reason.isEmpty()) {
                fontRendererObj.drawString(fontRendererObj.trimStringToWidth(reason, width), hx + C_NAME, y + 4,
                        missing >= 0 ? muted : state >= 201 ? 0x55D8FF : 0xFFD060);
            }
            int plantMb = c.line(l, ContainerFactoryGatewaySA.L_PLANT), order = c.line(l, ContainerFactoryGatewaySA.L_ORDER),
                    me = c.line(l, ContainerFactoryGatewaySA.L_ME), keep = c.line(l, ContainerFactoryGatewaySA.L_KEEP);
            fontRendererObj.drawString(amount(plantMb), hx + C_PLANT, y, missing >= 0 ? muted : 0xB0E8FF);
            fontRendererObj.drawString(order > 0 ? amount(order) : "-", hx + C_ORDER, y, missing >= 0 ? muted : order > 0 ? 0xFFD060 : 0x707070);
            fontRendererObj.drawString(amount(me), hx + C_ME, y, missing >= 0 ? muted : keep > 0 && me < keep * (c.itemLines() ? 1 : TileFactoryGatewaySA.BUCKET) ? 0xFF8080 : 0xB0FFB0);
            if (!c.grouped()) {
                button(hx + C_MINUS, y - 2, "-", mx, my);
                String k = keep == 0 ? LangSAAE.tr("saae.gw.keep.off") : String.valueOf(keep);
                fontRendererObj.drawString(k, hx + C_KEEP + (C_PLUS - C_KEEP - fontRendererObj.getStringWidth(k)) / 2, y, keep > 0 ? 0xFFFFFF : 0x707070);
                button(hx + C_PLUS, y - 2, "+", mx, my);
            }
            int ax = mx - guiLeft, ay = my - guiTop;
            if (ax >= LIST_X && ax < LIST_X + LIST_W && ay >= LIST_Y + r * ROW_H && ay < LIST_Y + (r + 1) * ROW_H) {
                tip = new ArrayList<String>();
                tip.add("§b" + name);
                if (!reason.isEmpty()) {
                    tip.add((state >= 201 ? "§b" : "§e") + reason);
                }
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.plant" : "saae.gw.tip.plant", plantMb));
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.order" : "saae.gw.tip.order", order));
                tip.add(LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.me" : "saae.gw.tip.me", me));
                if (!c.grouped()) {
                    tip.add(keep > 0 ? LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.keep" : "saae.gw.tip.keep", keep) : LangSAAE.tr("saae.gw.tip.nokeep"));
                    tip.add("§8" + LangSAAE.tr(c.itemLines() ? "saae.gw.tip.item.how" : "saae.gw.tip.how"));
                }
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
        if (tip == null && autoCraftBtn != null && autoCraftBtn.visible
                && mx >= autoCraftBtn.xPosition && mx < autoCraftBtn.xPosition + autoCraftBtn.width
                && my >= autoCraftBtn.yPosition && my < autoCraftBtn.yPosition + autoCraftBtn.height) {
            tip = new ArrayList<String>();
            for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gw.autocraft.tip"), 180)) {
                tip.add("§7" + o);
            }
        }
        if (tip == null && targetBtn != null && targetBtn.visible
                && mx >= targetBtn.xPosition && mx < targetBtn.xPosition + targetBtn.width
                && my >= targetBtn.yPosition && my < targetBtn.yPosition + targetBtn.height) {
            tip = new ArrayList<String>();
            for (Object o : fontRendererObj.listFormattedStringToWidth(LangSAAE.tr("saae.gw.target.tip"), 180)) {
                tip.add("§7" + o);
            }
        }
        pendingTip = tip;                                     // drawn in drawScreen, in screen coordinates: never off the screen
    }

    private List<String> pendingTip;

    @Override
    public void drawScreen(int mx, int my, float pt) {
        pendingTip = null;
        super.drawScreen(mx, my, pt);
        if (showOres() && dropOpen) {
            pendingTip = drawDrop(mx, my);
        }
        if (pendingTip != null) {
            drawHoveringText(pendingTip, mx, my, fontRendererObj);
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }

    /** A small «−» / «+» key in the list (relative to the window). */
    private void button(int x, int y, String s, int mx, int my) {
        if (mx < 0) {
            mx = Integer.MIN_VALUE / 2;
        }
        boolean over = mx - guiLeft >= x && mx - guiLeft < x + BTN_W && my - guiTop >= y && my - guiTop < y + 11;
        Gui.drawRect(x, y, x + BTN_W, y + 11, over ? 0xFF4A6A80 : 0xFF2A3A48);
        fontRendererObj.drawString(s, x + (BTN_W - fontRendererObj.getStringWidth(s)) / 2 + 1, y + 2, 0xFFFFFF);
    }

    @Override
    protected void mouseClicked(int mx, int my, int b) {
        if (showOres()) {
            oreClicked(mx, my, b);
            return;
        }
        super.mouseClicked(mx, my, b);
        if (c.grouped()) return;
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

    private void oreClicked(int mx, int my, int b) {
        int ax = mx - guiLeft, ay = my - guiTop;
        if (inDrop(ax, ay)) {
            search.mouseClicked(mx, my, b);
            if (b == 1 && ay >= DD_SEARCH_Y && ay < DD_SEARCH_Y + 12) {
                search.setText("");
            }
            List<Integer> rows = dropRows();
            for (int r = 0; r < DD_ROWS && dropFirst + r < rows.size() && b == 0; r++) {
                int y = DD_LIST_Y + r * ROW_H;
                if (ax >= BOX_X && ax < BOX_X + BOX_W - 5 && ay >= y && ay < y + ROW_H) {
                    click(ContainerFactoryGatewaySA.candidateSlot(rows.get(dropFirst + r)));
                }
            }
            return;
        }
        GuiButton add = (GuiButton) buttonList.get(3);
        boolean onAdd = mx >= add.xPosition && mx < add.xPosition + add.width && my >= add.yPosition && my < add.yPosition + add.height;
        if (dropOpen && !onAdd) {
            dropOpen = false;                                  // a click outside closes the drop-down
            search.setFocused(false);
            return;
        }
        super.mouseClicked(mx, my, b);
        List<Integer> list = chosen();
        for (int r = 0; r < ORE_ROWS && first + r < list.size(); r++) {
            int y = ORE_LIST_Y + r * ROW_H;
            boolean row = ax >= LIST_X && ax < LIST_X + LIST_W && ay >= y && ay < y + ROW_H;
            boolean del = ax >= LIST_X + DEL_X && ax < LIST_X + DEL_X + DEL_W && ay >= y + 3 && ay < y + 14;
            if (b == 0 && del || b == 1 && row) {
                click(ContainerFactoryGatewaySA.chosenSlot(list.get(first + r)));
            }
        }
    }

    /** A click on a hidden slot: the server adds or removes the ore. */
    private void click(int slot) {
        mc.playerController.windowClick(c.windowId, slot, 0, 0, mc.thePlayer);
    }

    @Override
    protected void keyTyped(char ch, int key) {
        if (showOres() && dropOpen) {
            if (key == Keyboard.KEY_ESCAPE) {
                dropOpen = false;                              // Esc closes the drop-down first, then the window
                search.setFocused(false);
                return;
            }
            if (search.isFocused()) {
                search.textboxKeyTyped(ch, key);
                dropFirst = 0;
                return;
            }
        }
        super.keyTyped(ch, key);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int w = Mouse.getEventDWheel();
        if (w != 0) {
            int step = w > 0 ? -1 : 1;
            if (showOres() && dropOpen) {
                dropFirst += step;                             // clamped when drawn
            } else {
                first += step;
                if (!showOres()) {
                    clampFirst();
                }
            }
        }
    }
}
