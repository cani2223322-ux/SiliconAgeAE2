package com.saae.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.saae.tile.TileFactoryGatewaySA;
import com.saae.util.LangSAAE;
import com.sc.bridge.BridgeMathSC;
import com.sc.tileentity.TileEntityBridgeControllerSC;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;

/** ME Gateway screen when attached to a Ground or Space Bridge (controller or gas port). */
public class GuiBridgeGatewaySA extends GuiContainer {

    public static final int W = 380, H = 252;
    private static final int WHITE = 0xffe6f4f3, MUTED = 0xff9ec7c3, GOLD = 0xffffb348,
            GREEN = 0xff88d692, RED = 0xffe89e85, CYAN = 0xff3fc8e0, EDGE = 0xff376663;

    private static final int HIT_FEED = 1, HIT_AUTOCRAFT = 2, HIT_DRAIN = 3,
            HIT_POWER = 4, HIT_OPEN_CLOSE = 5, HIT_CALIBRATE = 6, HIT_REPAIR = 7,
            HIT_BM_PREV = 8, HIT_BM_NEXT = 9, HIT_GAS_BASE = 20;

    private final ContainerBridgeGatewaySA container;
    private final List<Hit> hits = new ArrayList<Hit>();
    private int bmIdx;

    private static final class Hit {
        final int x, y, w, h, id, arg;
        Hit(int x, int y, int w, int h, int id, int arg) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.id = id; this.arg = arg;
        }
        boolean inside(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public GuiBridgeGatewaySA(TileFactoryGatewaySA tile) {
        super(new ContainerBridgeGatewaySA(tile));
        container = (ContainerBridgeGatewaySA) inventorySlots;
        xSize = W;
        ySize = H;
    }

    private void box(int x, int y, int w, int h, int fill, int edge) {
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        drawRect(x + 1, y, x + w - 1, y + 1, edge);
        drawRect(x + 1, y + h - 1, x + w - 1, y + h, edge);
        drawRect(x, y + 1, x + 1, y + h - 1, edge);
        drawRect(x + w - 1, y + 1, x + w, y + h - 1, edge);
    }

    private void addBtn(int x, int y, int w, int h, String label, boolean on, int accent, int id, int arg, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        int bg = on ? (hov ? 0xff1c4a46 : 0xff163a37) : (hov ? 0xff1b3336 : 0xff122325);
        int border = on ? accent : (hov ? MUTED : EDGE);
        box(x, y, w, h, bg, border);
        int tw = fontRendererObj.getStringWidth(label);
        fontRendererObj.drawString(label, x + Math.max(2, (w - tw) / 2), y + (h - 8) / 2, on ? WHITE : MUTED);
        hits.add(new Hit(x, y, w, h, id, arg));
    }

    public static String formatEu(long v) {
        if (v >= 1000000000L) return String.format(java.util.Locale.ROOT, "%.2fG", v / 1e9);
        if (v >= 1000000L) return String.format(java.util.Locale.ROOT, "%.1fM", v / 1e6);
        if (v >= 1000L) return String.format(java.util.Locale.ROOT, "%.1fk", v / 1e3);
        return String.valueOf(v);
    }

    public static String formatMb(long mb) {
        if (mb >= 1000000L) return String.format(java.util.Locale.ROOT, "%.1fM", mb / 1e6);
        if (mb >= 10000L) return String.format(java.util.Locale.ROOT, "%.1fk", mb / 1e3);
        return String.valueOf(mb);
    }

    public static String gasShortName(int i) {
        if (i < 0 || i >= BridgeMathSC.GASES.length) return "?";
        Fluid f = BridgeMathSC.GASES[i].fluidOf();
        if (f != null) {
            return f.getLocalizedName(new net.minecraftforge.fluids.FluidStack(f, 1));
        }
        return BridgeMathSC.GASES[i].key();
    }

    public static String bridgeStatusText(NBTTagCompound d) {
        if (!d.getBoolean("hasBridge")) return LangSAAE.tr("saae.bridge.state.none");
        if (!d.getBoolean("valid")) return LangSAAE.tr("saae.bridge.state.unformed");
        if (d.getBoolean("open")) {
            int sec = Math.max(0, (d.getInteger("lifeLeft") + 19) / 20);
            return LangSAAE.tr("saae.bridge.state.open", sec);
        }
        if (d.getInteger("coolTicks") > 0) {
            int sec = (d.getInteger("coolTicks") + 19) / 20;
            return LangSAAE.tr("saae.bridge.state.cooling", sec);
        }
        if (d.getBoolean("overheat")) return LangSAAE.tr("saae.bridge.state.overheat");
        if (!d.getBoolean("powerOn")) return LangSAAE.tr("saae.bridge.state.off");
        if (!d.getBoolean("calibrated")) return LangSAAE.tr("saae.bridge.state.uncal");
        return LangSAAE.tr("saae.bridge.state.ready");
    }

    public static int bridgeStatusColor(NBTTagCompound d) {
        if (!d.getBoolean("hasBridge") || !d.getBoolean("valid") || d.getBoolean("overheat")) return RED;
        if (d.getBoolean("open")) return CYAN;
        if (d.getInteger("coolTicks") > 0 || !d.getBoolean("powerOn") || !d.getBoolean("calibrated")) return GOLD;
        return GREEN;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        GL11.glColor4f(1F, 1F, 1F, 1F);
        hits.clear();
        NBTTagCompound d = container.data();
        int x0 = guiLeft, y0 = guiTop;

        box(x0, y0, W, H, 0xff0d1c1e, EDGE);
        box(x0 + 6, y0 + 6, W - 12, 24, 0xff12272a, EDGE);

        boolean online = d.getBoolean("online");
        boolean grouped = d.getBoolean("grouped");
        int kind = d.getInteger("kind");
        String kindName = LangSAAE.tr(kind == BridgeMathSC.SPACE ? "saae.bridge.kind.space" : "saae.bridge.kind.ground");
        String bName = d.getString("bridgeName");
        String title = bName.isEmpty() ? kindName : kindName + ": " + bName;
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(title, W - 115), x0 + 12, y0 + 14, WHITE);

        String netLabel = LangSAAE.tr(online ? "saae.gateway.online" : "saae.gateway.offline");
        int nw = fontRendererObj.getStringWidth(netLabel);
        fontRendererObj.drawString(netLabel, x0 + W - 12 - nw, y0 + 14, online ? GREEN : RED);

        // Bridge status + EU charge bar
        box(x0 + 6, y0 + 34, W - 12, 42, 0xff102225, EDGE);
        String stText = bridgeStatusText(d);
        fontRendererObj.drawString(stText, x0 + 12, y0 + 40, bridgeStatusColor(d));
        if (grouped) {
            String grp = LangSAAE.tr("saae.bridge.linked_multi");
            fontRendererObj.drawString(grp, x0 + W - 12 - fontRendererObj.getStringWidth(grp), y0 + 40, CYAN);
        }

        long eu = d.getLong("eu");
        long euMax = Math.max(1L, d.getLong("euMax"));
        int barX = x0 + 12, barY = y0 + 52, barW = 210, barH = 10;
        box(barX, barY, barW, barH, 0xff091416, EDGE);
        int fill = (int) Math.min(barW - 2, (eu * (barW - 2)) / euMax);
        if (fill > 0) {
            drawRect(barX + 1, barY + 1, barX + 1 + fill, barY + barH - 1, 0xff2b9e8f);
        }
        String euTxt = "EU: " + formatEu(eu) + " / " + formatEu(euMax);
        fontRendererObj.drawString(euTxt, barX + 4, barY + 1, WHITE);

        String stats = LangSAAE.tr("saae.bridge.metrics",
                d.getInteger("stability"),
                String.format(java.util.Locale.ROOT, "%.1f", d.getInteger("heat") / 10.0),
                d.getInteger("wear"));
        fontRendererObj.drawString(stats, x0 + 228, y0 + 53, MUTED);

        // 6 Gas tanks table
        box(x0 + 6, y0 + 80, W - 12, 102, 0xff102225, EDGE);
        fontRendererObj.drawString(LangSAAE.tr("saae.bridge.gases_hdr"), x0 + 12, y0 + 85, MUTED);
        int[] tanks = d.getIntArray("tanks");
        int[] caps = d.getIntArray("caps");
        int gasMask = d.hasKey("gasMask") ? d.getInteger("gasMask") : 0x3F;
        for (int i = 0; i < BridgeMathSC.GASES.length; i++) {
            int ry = y0 + 97 + i * 13;
            boolean gOn = (gasMask & (1 << i)) != 0;
            addBtn(x0 + 12, ry, 24, 11, gOn ? "ON" : "OFF", gOn, GREEN, HIT_GAS_BASE + i, i, mx, my);
            String gName = fontRendererObj.trimStringToWidth(gasShortName(i), 98);
            fontRendererObj.drawString(gName, x0 + 40, ry + 2, gOn ? WHITE : MUTED);

            int cur = i < tanks.length ? tanks[i] : 0;
            int cap = i < caps.length ? Math.max(1, caps[i]) : 1;
            int gbX = x0 + 142, gbW = 122, gbH = 10;
            box(gbX, ry, gbW, gbH, 0xff091416, EDGE);
            int gf = (int) Math.min(gbW - 2, ((long) cur * (gbW - 2)) / cap);
            if (gf > 0) {
                drawRect(gbX + 1, ry + 1, gbX + 1 + gf, ry + gbH - 1, gOn ? 0xff287e99 : 0xff3b4c50);
            }
            String tankTxt = formatMb(cur) + " / " + formatMb(cap);
            fontRendererObj.drawString(tankTxt, gbX + 3, ry + 1, WHITE);

            long me = d.getLong("me" + i);
            String meTxt = "ME: " + formatMb(me) + " mB";
            fontRendererObj.drawString(meTxt, x0 + 270, ry + 2, me > 0 ? GREEN : MUTED);
        }

        // Gateway controls row
        boolean feed = d.getBoolean("feed");
        boolean ac = d.getBoolean("autoCraft");
        boolean drain = d.getBoolean("drain");
        boolean gasOut = d.getBoolean("gasOut");
        int r1Y = y0 + 186;
        addBtn(x0 + 6, r1Y, 118, 18,
                LangSAAE.tr(feed ? "saae.gateway.feed_on" : "saae.gateway.feed_off"),
                feed && !drain, GREEN, HIT_FEED, 0, mx, my);
        addBtn(x0 + 131, r1Y, 118, 18,
                LangSAAE.tr(ac ? "saae.gateway.autocraft_on" : "saae.gateway.autocraft_off"),
                ac && feed && !drain, CYAN, HIT_AUTOCRAFT, 0, mx, my);
        String drainLbl = LangSAAE.tr(drain ? "saae.bridge.drain_on" : "saae.bridge.drain_off");
        if (drain && !gasOut) {
            drainLbl = LangSAAE.tr("saae.bridge.drain_blocked");
        }
        addBtn(x0 + 256, r1Y, 118, 18, drainLbl, drain, drain && !gasOut ? RED : GOLD, HIT_DRAIN, 0, mx, my);

        // Bridge target / bookmarks row
        int r2Y = y0 + 208;
        NBTTagList bms = d.getTagList("bookmarks", 10);
        int bmCount = bms.tagCount();
        if (bmCount > 0 && bmIdx >= bmCount) bmIdx = 0;
        String targetStr;
        if (d.getBoolean("targetSet")) {
            int ty = d.getInteger("ty");
            String yTxt = ty == TileEntityBridgeControllerSC.AUTO_Y ? "auto" : String.valueOf(ty);
            targetStr = LangSAAE.tr("saae.bridge.target",
                    d.getInteger("tx"), yTxt, d.getInteger("tz"), d.getInteger("tdim"));
        } else {
            targetStr = LangSAAE.tr("saae.bridge.target_none");
        }
        if (bmCount > 0) {
            addBtn(x0 + 6, r2Y, 16, 16, "<", false, CYAN, HIT_BM_PREV, 0, mx, my);
            addBtn(x0 + 24, r2Y, 16, 16, ">", false, CYAN, HIT_BM_NEXT, 0, mx, my);
            NBTTagCompound bm = bms.getCompoundTagAt(bmIdx);
            String bmName = bm.getString("n");
            String bmLabel = (bmName.isEmpty() ? "#" + (bmIdx + 1) : bmName) + " | " + targetStr;
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(bmLabel, W - 52), x0 + 44, r2Y + 4, WHITE);
        } else {
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(targetStr, W - 20), x0 + 10, r2Y + 4, MUTED);
        }

        // Bridge action buttons row
        int r3Y = y0 + 228;
        boolean power = d.getBoolean("powerOn");
        boolean open = d.getBoolean("open");
        addBtn(x0 + 6, r3Y, 88, 18,
                LangSAAE.tr(power ? "saae.bridge.power_on" : "saae.bridge.power_off"),
                power, GREEN, HIT_POWER, 0, mx, my);
        addBtn(x0 + 100, r3Y, 92, 18,
                LangSAAE.tr(open ? "saae.bridge.close" : "saae.bridge.open"),
                open, open ? RED : CYAN, HIT_OPEN_CLOSE, 0, mx, my);
        addBtn(x0 + 198, r3Y, 86, 18,
                LangSAAE.tr("saae.bridge.calibrate"),
                !d.getBoolean("calibrated"), GOLD, HIT_CALIBRATE, 0, mx, my);
        addBtn(x0 + 290, r3Y, 84, 18,
                LangSAAE.tr("saae.bridge.repair"),
                d.getInteger("wear") > 0, GOLD, HIT_REPAIR, 0, mx, my);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        if (button == 0) {
            for (Hit h : hits) {
                if (!h.inside(mx, my)) continue;
                int wid = container.windowId;
                if (h.id == HIT_FEED) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_TOGGLE_FEED, 0);
                } else if (h.id == HIT_AUTOCRAFT) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_TOGGLE_AUTOCRAFT, 0);
                } else if (h.id == HIT_DRAIN) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_TOGGLE_DRAIN, 0);
                } else if (h.id == HIT_POWER) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_POWER, 0);
                } else if (h.id == HIT_OPEN_CLOSE) {
                    boolean open = container.data().getBoolean("open");
                    BridgeActionSA.send(wid, "", open ? BridgeActionSA.ACT_CLOSE : BridgeActionSA.ACT_OPEN, 0);
                } else if (h.id == HIT_CALIBRATE) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_CALIBRATE, 0);
                } else if (h.id == HIT_REPAIR) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_REPAIR, 0);
                } else if (h.id == HIT_BM_PREV || h.id == HIT_BM_NEXT) {
                    int n = container.data().getTagList("bookmarks", 10).tagCount();
                    if (n > 0) {
                        bmIdx = (bmIdx + (h.id == HIT_BM_NEXT ? 1 : n - 1)) % n;
                        BridgeActionSA.send(wid, "", BridgeActionSA.ACT_SELECT_BOOKMARK, bmIdx);
                    }
                } else if (h.id >= HIT_GAS_BASE && h.id < HIT_GAS_BASE + BridgeMathSC.GASES.length) {
                    BridgeActionSA.send(wid, "", BridgeActionSA.ACT_TOGGLE_GAS, h.arg);
                }
                return;
            }
        }
        super.mouseClicked(mx, my, button);
    }
}
