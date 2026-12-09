package com.saae.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.tile.TileEncoderSA;
import com.saae.util.LangSAAE;
import com.sc.block.BlockMachineSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * The Fluid Pattern Encoder's screen (see ContainerEncoderSA), AE2-style: machines on the left with a search, the
 * machine's recipes in the middle with a search (by the output, the inputs or the fluids), the slots, multiplier,
 * Encode and a preview of the picked recipe on the right.
 */
public class GuiEncoderSA extends GuiContainer {

    private final ContainerEncoderSA c;
    private GuiTextField machineSearch, recipeSearch;
    private final List<Integer> machines = new ArrayList<Integer>(), recipes = new ArrayList<Integer>();
    private int machineScroll, recipeScroll;
    private String lastMachineQuery = null, lastRecipeQuery = null;
    private int lastMachine = -1;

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
        String ms = machineSearch == null ? "" : machineSearch.getText(), rs = recipeSearch == null ? "" : recipeSearch.getText();
        machineSearch = new GuiTextField(fontRendererObj, x + ContainerEncoderSA.MACH_X + 1, y + ContainerEncoderSA.SEARCH_Y, ContainerEncoderSA.MACH_W - 2, 12);
        recipeSearch = new GuiTextField(fontRendererObj, x + ContainerEncoderSA.REC_X + 1, y + ContainerEncoderSA.SEARCH_Y, ContainerEncoderSA.REC_W - 2, 12);
        machineSearch.setMaxStringLength(40);
        recipeSearch.setMaxStringLength(40);
        machineSearch.setText(ms);
        recipeSearch.setText(rs);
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

    // ---- the filtered lists ----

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
        machineScroll = clampScroll(machineScroll, machines.size());
        recipeScroll = clampScroll(recipeScroll, recipes.size());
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

    private static int clampScroll(int s, int n) {
        return Math.max(0, Math.min(s, n - ContainerEncoderSA.ROWS));
    }

    /** The list row under the mouse: 0 machines / 1 recipes in [0], the index in the filtered list in [1]; null if none. */
    private int[] rowAt(int mx, int my) {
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

    // ---- input ----

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        super.mouseClicked(mx, my, button);
        machineSearch.mouseClicked(mx, my, button);
        recipeSearch.mouseClicked(mx, my, button);
        if (button == 1) {                                       // right click on a search field clears it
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

    private static boolean inside(int mx, int my, GuiTextField f) {
        return mx >= f.xPosition && mx < f.xPosition + f.width && my >= f.yPosition && my < f.yPosition + f.height;
    }

    @Override
    protected void keyTyped(char ch, int key) {
        if (machineSearch.isFocused() || recipeSearch.isFocused()) {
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
        int step = w > 0 ? -1 : 1;
        if (mx < guiLeft + ContainerEncoderSA.REC_X) {
            machineScroll = clampScroll(machineScroll + step, machines.size());
        } else if (mx < guiLeft + ContainerEncoderSA.RIGHT_X) {
            recipeScroll = clampScroll(recipeScroll + step, recipes.size());
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        machineSearch.updateCursorCounter();
        recipeSearch.updateCursorCounter();
    }

    // ---- drawing ----

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        refilter();
        int x = guiLeft, y = guiTop;
        GuiStyleSA.panel(x, y, xSize, ySize);
        int lh = ContainerEncoderSA.ROWS * ContainerEncoderSA.ROW_H;
        int ly = y + ContainerEncoderSA.LIST_Y;
        // the two lists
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
        // the right column: slots, the arrow between them, the preview box, the inventory
        GuiStyleSA.slot(x + ContainerEncoderSA.BLANK_X, y + ContainerEncoderSA.BLANK_Y);
        GuiStyleSA.slot(x + ContainerEncoderSA.OUT_X, y + ContainerEncoderSA.OUT_Y);
        arrow(x + ContainerEncoderSA.BLANK_X + 22, y + ContainerEncoderSA.BLANK_Y + 5, 28);
        int px = x + ContainerEncoderSA.RIGHT_X, py = y + ContainerEncoderSA.PREVIEW_Y;
        GuiStyleSA.inset(px, py, 162, 62, 0xFFB4B4B4);
        for (int i = 0; i < 9; i++) {
            GuiStyleSA.slot(px + 4 + (i % 3) * 18, py + 4 + (i / 3) * 18);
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
        machineSearch.drawTextBox();
        recipeSearch.drawTextBox();
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /** A grey AE2-like arrow pointing right. */
    private static void arrow(int x, int y, int len) {
        Gui.drawRect(x, y + 3, x + len - 4, y + 5, 0xFF707070);
        for (int i = 0; i < 4; i++) {
            Gui.drawRect(x + len - 4 + i, y + i, x + len - 3 + i, y + 8 - i, 0xFF707070);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRendererObj.drawString(LangSAAE.tr("tile.siliconageae2.encoder.name"), 8, 6, GuiStyleSA.LABEL);
        if (machineSearch.getText().isEmpty() && !machineSearch.isFocused()) {
            fontRendererObj.drawString("§8" + LangSAAE.tr("saae.gui.search.machine"), ContainerEncoderSA.MACH_X + 5, ContainerEncoderSA.SEARCH_Y + 2, 0x808080);
        }
        if (recipeSearch.getText().isEmpty() && !recipeSearch.isFocused()) {
            fontRendererObj.drawString("§8" + LangSAAE.tr("saae.gui.search.recipe"), ContainerEncoderSA.REC_X + 5, ContainerEncoderSA.SEARCH_Y + 2, 0x808080);
        }
        List<MachineType> types = CoreRecipesSA.types();
        List<MachineRecipe> all = c.recipes();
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
                text(fontRendererObj.trimStringToWidth(icon.getDisplayName(), ContainerEncoderSA.REC_W - 28 - nw), ContainerEncoderSA.REC_X + 20, ry + 4, 0xE6F0FA);
                text(note, ContainerEncoderSA.REC_X + ContainerEncoderSA.REC_W - 8 - nw, ry + 4, 0x55E0F0);
            }
        }
        // the multiplier and the preview of the picked recipe
        String m = "x" + c.mult;
        GL11.glDisable(GL11.GL_LIGHTING);
        fontRendererObj.drawString(m, ContainerEncoderSA.RIGHT_X + 113 - fontRendererObj.getStringWidth(m) / 2, 40, GuiStyleSA.LABEL);
        MachineRecipe r = c.chosen();
        ItemStack hoverStack = null;
        String hoverFluid = null;
        int px = ContainerEncoderSA.RIGHT_X, py = ContainerEncoderSA.PREVIEW_Y;
        if (r != null) {
            FluidPatternData d = CoreRecipesSA.pattern(r, c.mult);
            GL11.glEnable(GL11.GL_LIGHTING);
            for (int i = 0; i < d.inputs.size() && i < 9; i++) {
                int ix = px + 4 + (i % 3) * 18, iy = py + 4 + (i / 3) * 18;
                item(d.inputs.get(i), ix, iy, true);
                if (over(mx, my, ix, iy)) {
                    hoverStack = d.inputs.get(i);
                }
            }
            for (int i = 0; i < d.outputs.size() && i < 4; i++) {
                int ix = px + 118 + (i % 2) * 18, iy = py + 14 + (i / 2) * 18;
                item(d.outputs.get(i), ix, iy, true);
                if (over(mx, my, ix, iy)) {
                    hoverStack = d.outputs.get(i);
                }
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            for (int i = 0; i < d.fluids.size() && i < 2; i++) {
                FluidStack f = d.fluids.get(i);
                int fx = px + 64, fy = py + 4 + i * 27;
                GuiStyleSA.fluid(mc, f.getFluid(), fx, fy, 16, 16);
                GL11.glPushMatrix();
                GL11.glTranslatef(fx, fy + 17, 300F);
                GL11.glScalef(0.5F, 0.5F, 1F);
                fontRendererObj.drawString(f.amount + " mB", 0, 0, 0x1060A0);
                GL11.glPopMatrix();
                if (over(mx, my, fx, fy)) {
                    hoverFluid = "§b" + f.amount + " mB " + f.getLocalizedName();
                }
            }
            if (r.defectChance > 0F) {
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
            renderToolTip(hoverStack, mx - guiLeft, my - guiTop);
        } else if (hoverFluid != null) {
            List<String> l = new ArrayList<String>();
            l.add(hoverFluid);
            drawHoveringText(l, mx - guiLeft, my - guiTop, fontRendererObj);
        }
        GL11.glDisable(GL11.GL_LIGHTING);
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

    private void text(String s, int x, int y, int color) {
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        fontRendererObj.drawString(s, x, y, color);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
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
