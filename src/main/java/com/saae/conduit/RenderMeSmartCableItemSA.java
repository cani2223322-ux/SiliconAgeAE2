package com.saae.conduit;

import org.lwjgl.opengl.GL11;

import com.sc.conduit.ConduitKind;
import com.sc.conduit.MeConduitBridgeSC;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.IItemRenderer;

/** 3D inventory / hand renderer for ItemMeSmartCableSA (matches SiliconAge's ConduitRenderer style). */
@SideOnly(Side.CLIENT)
public final class RenderMeSmartCableItemSA implements IItemRenderer {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.INVENTORY || type == ItemRenderType.EQUIPPED
                || type == ItemRenderType.EQUIPPED_FIRST_PERSON || type == ItemRenderType.ENTITY;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return true;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        MeConduitBridgeSC bridge = MeConduitBridgeSC.get();
        if (bridge == null) {
            return;
        }
        IIcon[] ic = bridge.icons();
        if (ic == null || ic.length < 12 || ic[0] == null || ic[1] == null) {
            return;
        }
        int color = ItemMeSmartCableSA.colorOf(item);
        int rgb = bridge.colorRgb(color, true);
        float cr = ((rgb >> 16) & 255) / 255F;
        float cg = ((rgb >> 8) & 255) / 255F;
        float cb = (rgb & 255) / 255F;

        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GL11.glPushMatrix();
        if (type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        }
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);

        float lo = 0.5F - ConduitKind.HALF_WIDTH * 1.6F, hi = 0.5F + ConduitKind.HALF_WIDTH * 1.6F;
        float clo = 0.5F - ConduitKind.HALF_WIDTH * 2.2F, chi = 0.5F + ConduitKind.HALF_WIDTH * 2.2F;
        float eps = 0.002F;

        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setNormal(0, 1, 0);
        // Steel arm & core
        box(t, new float[]{0, lo, lo, 1, hi, hi}, ic[0], 0, 1, 1, 1);
        box(t, new float[]{clo, clo, clo, chi, chi, chi}, ic[1], -1, 1, 1, 1);
        // Coloured glowing channel strip (level 4 preview) & core crystal
        box(t, new float[]{0, lo - eps, lo - eps, 1, hi + eps, hi + eps}, ic[3 + 4], 0, cr, cg, cb);
        box(t, new float[]{clo - eps, clo - eps, clo - eps, chi + eps, chi + eps, chi + eps}, ic[2], -1, cr, cg, cb);
        t.draw();

        GL11.glPopMatrix();
    }

    private static void box(Tessellator t, float[] b, IIcon icon, int axis, float r, float g, float bl) {
        if (icon == null) {
            return;
        }
        float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
        face(t, icon, axis, 0.55F, r, g, bl, b, 0, 2, new float[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}});
        face(t, icon, axis, 1.00F, r, g, bl, b, 0, 2, new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}});
        face(t, icon, axis, 0.80F, r, g, bl, b, 0, 1, new float[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}});
        face(t, icon, axis, 0.80F, r, g, bl, b, 0, 1, new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}});
        face(t, icon, axis, 0.65F, r, g, bl, b, 2, 1, new float[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}});
        face(t, icon, axis, 0.65F, r, g, bl, b, 2, 1, new float[][]{{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}});
    }

    private static void face(Tessellator t, IIcon icon, int axis, float shade,
            float r, float g, float bl, float[] b, int a, int c, float[][] corners) {
        t.setColorOpaque_F(shade * r, shade * g, shade * bl);
        int along = axis == a ? a : axis == c ? c : -1;
        for (float[] p : corners) {
            double u, v;
            if (along >= 0) {
                int across = along == a ? c : a;
                u = icon.getInterpolatedU(p[along] * 16);
                v = icon.getInterpolatedV(fraction(p[across], b[across], b[across + 3]) * 16);
            } else {
                u = icon.getInterpolatedU(fraction(p[a], b[a], b[a + 3]) * 16);
                v = icon.getInterpolatedV(16 - fraction(p[c], b[c], b[c + 3]) * 16);
            }
            t.addVertexWithUV(p[0], p[1], p[2], u, v);
        }
    }

    private static double fraction(float value, float lo, float hi) {
        return hi > lo ? (value - lo) / (hi - lo) : 0;
    }
}
