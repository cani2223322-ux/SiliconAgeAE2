package com.saae.nei;

import java.util.ArrayList;
import java.util.List;

import com.saae.gui.GuiStyleSA;
import com.saae.init.ModSAAE;
import com.saae.pattern.ItemFluidPatternSA;
import com.saae.util.LangSAAE;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

/**
 * NEI page of the Fluid Pattern: no crafting-table recipe - an AE2 blank pattern written in the Fluid Pattern Encoder. R on the Fluid
 * Pattern (any), U on the blank pattern or the encoder.
 */
public class PatternHandlerSA extends TemplateRecipeHandler {

    static final String ID = "saae.pattern";
    private static final int W = 166, H = 96, ROW_Y = 6, BLANK_X = 20, ENC_X = 56, OUT_X = 128, TEXT_Y = 30;

    @Override
    public String getRecipeName() {
        return LangSAAE.tr("saae.nei.pattern.title");
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public String getOverlayIdentifier() {
        return ID;
    }

    @Override
    public int recipiesPerPage() {
        return 1;
    }

    @Override
    public List<Class<? extends GuiContainer>> getRecipeTransferRectGuis() {
        return new ArrayList<Class<? extends GuiContainer>>();
    }

    @Override
    public void loadCraftingRecipes(String id, Object... results) {
        if (ID.equals(id)) {
            add();
        } else {
            super.loadCraftingRecipes(id, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result != null && result.getItem() == ModSAAE.fluidPattern) {
            add();
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack in) {
        ItemStack blank = ItemFluidPatternSA.blankPattern();
        if (in != null && (blank != null && in.getItem() == blank.getItem() && in.getItemDamage() == blank.getItemDamage()
                || ModSAAE.encoder != null && in.getItem() == net.minecraft.item.Item.getItemFromBlock(ModSAAE.encoder))) {
            add();
        }
    }

    private void add() {
        arecipes.add(new Page());
    }

    @Override
    public void drawBackground(int recipe) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GuiStyleSA.slot(BLANK_X, ROW_Y);
        GuiStyleSA.slot(ENC_X, ROW_Y);
        GuiStyleSA.slot(OUT_X, ROW_Y);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    @Override
    public void drawExtras(int recipe) {
        Minecraft mc = Minecraft.getMinecraft();
        GuiDraw.drawString("+", BLANK_X + 24, ROW_Y + 4, GuiStyleSA.LABEL, false);
        GuiDraw.drawString("→", ENC_X + 32, ROW_Y + 4, GuiStyleSA.LABEL, false);
        int y = TEXT_Y;
        for (String key : new String[]{"saae.nei.pattern.how", "saae.nei.pattern.steps", "saae.nei.pattern.wipe"}) {
            @SuppressWarnings("unchecked")
            List<String> lines = mc.fontRenderer.listFormattedStringToWidth(LangSAAE.tr(key), W - 4);
            for (String l : lines) {
                if (y + 9 > H) {
                    return;
                }
                GuiDraw.drawString(l, 2, y, GuiStyleSA.LABEL, false);
                y += 9;
            }
            y += 2;
        }
    }

    public class Page extends CachedRecipe {
        private final List<PositionedStack> ins = new ArrayList<PositionedStack>();
        private final PositionedStack out;

        Page() {
            ItemStack blank = ItemFluidPatternSA.blankPattern();
            if (blank != null) {
                ins.add(new PositionedStack(blank, BLANK_X, ROW_Y));
            }
            if (ModSAAE.encoder != null) {
                ins.add(new PositionedStack(new ItemStack(ModSAAE.encoder), ENC_X, ROW_Y));
            }
            out = new PositionedStack(new ItemStack(ModSAAE.fluidPattern), OUT_X, ROW_Y);
        }

        @Override
        public PositionedStack getResult() {
            return out;
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return ins;
        }
    }
}
