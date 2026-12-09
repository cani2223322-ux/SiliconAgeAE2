package com.saae.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.Fluid;

import org.lwjgl.opengl.GL11;

/**
 * The addon's screens drawn the way AE2 draws its own (vanilla grey bevelled panels, inset slots), with the core's
 * dark holo screen for the status - all in code, no texture sheet.
 */
public final class GuiStyleSA {

    public static final int PANEL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, SHADE = 0xFF555555, EDGE = 0xFF000000;
    public static final int SLOT = 0xFF8B8B8B, SLOT_DARK = 0xFF373737;
    public static final int LABEL = 0x404040;
    /** The dark list / screen field: fill, the thin cyan corner marks, a row hover and a picked row. */
    public static final int FIELD = 0xFF101820, CORNER = 0xFF3FC8E0, HOVER = 0x30FFFFFF, PICKED = 0x5546C8F0;

    private GuiStyleSA() {
    }

    /** A vanilla window: a black rounded edge, a white bevel top-left and a dark one bottom-right. */
    public static void panel(int x, int y, int w, int h) {
        Gui.drawRect(x + 2, y, x + w - 2, y + 1, EDGE);
        Gui.drawRect(x + 2, y + h - 1, x + w - 2, y + h, EDGE);
        Gui.drawRect(x, y + 2, x + 1, y + h - 2, EDGE);
        Gui.drawRect(x + w - 1, y + 2, x + w, y + h - 2, EDGE);
        Gui.drawRect(x + 1, y + 1, x + 2, y + 2, EDGE);
        Gui.drawRect(x + w - 2, y + 1, x + w - 1, y + 2, EDGE);
        Gui.drawRect(x + 1, y + h - 2, x + 2, y + h - 1, EDGE);
        Gui.drawRect(x + w - 2, y + h - 2, x + w - 1, y + h - 1, EDGE);
        Gui.drawRect(x + 1, y + 2, x + w - 1, y + h - 2, PANEL);
        Gui.drawRect(x + 2, y + 1, x + w - 2, y + h - 1, PANEL);
        Gui.drawRect(x + 2, y + 1, x + w - 3, y + 3, LIGHT);
        Gui.drawRect(x + 1, y + 2, x + 3, y + h - 3, LIGHT);
        Gui.drawRect(x + 3, y + h - 3, x + w - 2, y + h - 1, SHADE);
        Gui.drawRect(x + w - 3, y + 3, x + w - 1, y + h - 2, SHADE);
    }

    /** A title that fits `maxW`: drawn smaller when it is too long (the interface's long name). */
    public static void title(net.minecraft.client.gui.FontRenderer fr, String s, int x, int y, int maxW) {
        int w = fr.getStringWidth(s);
        if (w <= maxW) {
            fr.drawString(s, x, y, LABEL);
            return;
        }
        float k = Math.max(0.6F, maxW / (float) w);
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y + (1F - k) * 4F, 0F);
        GL11.glScalef(k, k, 1F);
        fr.drawString(fr.trimStringToWidth(s, (int) (maxW / k)), 0, 0, LABEL);
        GL11.glPopMatrix();
    }

    /** A slot whose item sits at (x, y). */
    public static void slot(int x, int y) {
        inset(x - 1, y - 1, 18, 18, SLOT);
    }

    /** A sunken box: dark top-left, white bottom-right. */
    public static void inset(int x, int y, int w, int h, int fill) {
        Gui.drawRect(x, y, x + w, y + h, fill);
        Gui.drawRect(x, y, x + w - 1, y + 1, SLOT_DARK);
        Gui.drawRect(x, y, x + 1, y + h - 1, SLOT_DARK);
        Gui.drawRect(x + 1, y + h - 1, x + w, y + h, LIGHT);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h, LIGHT);
    }

    /** A dark field sunk into the panel, with cyan corner marks (the status screen, the lists). */
    public static void field(int x, int y, int w, int h) {
        inset(x - 1, y - 1, w + 2, h + 2, FIELD);
        int k = 4;
        Gui.drawRect(x, y, x + k, y + 1, CORNER);
        Gui.drawRect(x, y, x + 1, y + k, CORNER);
        Gui.drawRect(x + w - k, y, x + w, y + 1, CORNER);
        Gui.drawRect(x + w - 1, y, x + w, y + k, CORNER);
        Gui.drawRect(x, y + h - 1, x + k, y + h, CORNER);
        Gui.drawRect(x, y + h - k, x + 1, y + h, CORNER);
        Gui.drawRect(x + w - k, y + h - 1, x + w, y + h, CORNER);
        Gui.drawRect(x + w - 1, y + h - k, x + w, y + h, CORNER);
    }

    /** A list's scrollbar: a track at the field's right edge and a thumb for the rows shown. */
    public static void scrollbar(int x, int y, int h, int shown, int total, int first) {
        Gui.drawRect(x, y, x + 4, y + h, 0xFF1E2A34);
        if (total <= shown) {
            return;
        }
        int th = Math.max(8, h * shown / total);
        int ty = y + (h - th) * first / Math.max(1, total - shown);
        Gui.drawRect(x, ty, x + 4, ty + th, 0xFF7A8C99);
    }

    /** A fluid's still icon tinted with its colour, in a 16x16 square (the block atlas is left bound). */
    public static void fluid(Minecraft mc, Fluid f, int x, int y, int w, int h) {
        IIcon icon = f == null ? null : f.getStillIcon();
        if (icon == null) {
            return;
        }
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        int c = f.getColor();
        GL11.glColor4f((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1F);
        GL11.glEnable(GL11.GL_BLEND);
        new Gui().drawTexturedModelRectFromIcon(x, y, icon, w, h);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }
}
