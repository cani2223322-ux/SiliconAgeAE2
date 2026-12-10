package com.saae.gui;

import com.saae.tile.TileMultiControllerSA;
import com.saae.util.LangSAAE;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.nbt.NBTTagCompound;

public class GuiMultiControllerSA extends GuiContainer {
    private final ContainerMultiControllerSA container;
    private boolean plants;
    public GuiMultiControllerSA(TileMultiControllerSA tile) {
        super(new ContainerMultiControllerSA(tile));
        container = (ContainerMultiControllerSA) inventorySlots;
        xSize = 340;
        ySize = 186;
    }
    private String tr(String key) {
        return LangSAAE.tr("saae.multi." + key);
    }
    private void label(String s, int x, int y, int color) {
        fontRendererObj.drawString(s, guiLeft + x, guiTop + y, color);
    }
    private void panel(int x, int y, int w, int h, int color) {
        drawRect(guiLeft + x, guiTop + y, guiLeft + x + w, guiTop + y + h, color);
    }
    private void button(String s, int x, int y, int w, boolean selected) {
        panel(x, y, w, 14, selected ? 0xff67dbdf : 0xff566575);
        panel(x + 1, y + 1, w - 2, 12, selected ? 0xff274850 : 0xff202c38);
        label(s, x + (w - fontRendererObj.getStringWidth(s)) / 2, y + 3, 0xffeeeeee);
    }
    private static int value(NBTTagCompound n, String k, int l) {
        int[] a = n.getIntArray(k);
        return a.length > l ? a[l] : 0;
    }
    @Override
    protected void drawGuiContainerBackgroundLayer(float f, int mx, int my) {
        NBTTagCompound n = container.data();
        panel(0, 0, xSize, ySize, 0xffbebfc4);
        panel(3, 3, xSize - 6, ySize - 6, 0xff202330);
        label(LangSAAE.tr("tile.siliconageae2.multiController.name"), 9, 8, 0xffefeff1);
        button(tr("orders"), 8, 22, 146, !plants);
        button(tr("plants") + " (" + n.getInteger("count") + ")", 155, 22, 177, plants);
        panel(8, 38, 324, 141, 0xff308387);
        panel(9, 39, 322, 139, 0xff111e27);
        int page=n.getInteger("productPage");
        button("<",235,40,16,false); label((page+1)+"/8",254,44,0xffeeeeee); button(">",280,40,16,false);
        if (n.hasKey("other")) {
            label(tr("conflict"), 14, 45, 0xffffbf70);
            label(tr("against") + " " + n.getString("otherPos"), 14, 58, 0xffdddddd);
            for (int r = 0; r < 4; r++) {
                int l=page*4+r;
                label(container.tile.productName(l), 14, 77 + r * 18, 0xffeeeeee);
                boolean source = (n.getInteger("choices") & 1 << l) != 0;
                button((source ? tr("other") : tr("here")) + " " + value(n, source ? "otherKeep" : "keep", l), 178,
                    74 + r * 18, 112, source);
            }
            button(tr("merge"), 20, 155, 268, true);
            return;
        }
        label(tr(!n.getBoolean("online") ? "offline" : n.getBoolean("leader") ? "leader" : "passive"), 14, 44, 0xff9ee4d7);
        if (!plants) {
            String[] heads = {"product", "stock", "keep", "cpu", "work", "plants"};
            int[] x = {14, 108, 154, 210, 249, 293};
            for (int i = 0; i < 6; i++) label(tr(heads[i]), x[i], 60, 0xffa4cdd4);
            for (int r = 0; r < 4; r++) {
                int l=page*4+r;
                int y = 76 + 22 * r;
                panel(11, y - 3, 318, 1, 0xff31515a);
                label(fontRendererObj.trimStringToWidth(container.tile.productName(l), 91), 14, y,
                    value(n, "available", l) > 0 ? 0xfff0eeee : 0xff8a9197);
                label("" + value(n, "stock", l), 108, y, 0xffbddba8);
                button("-", 140, y - 3, 10, false);
                label("" + value(n, "keep", l), 152, y, 0xffffffff);
                button("+", 194, y - 3, 10, false);
                label("" + value(n, "orders", l), 214, y, 0xfff1c47b);
                label("" + value(n, "assigned", l), 254, y, 0xffb0dceb);
                label("" + value(n, "available", l), 306, y, 0xffeeeeee);
            }
            if (page>=2) label(tr("units"),14,151,0xffa6b1b8);
            label(tr("step"), 14, 165, 0xffa6b1b8);
            return;
        }
        for (int i = 0; i < 4; i++) {
            NBTTagCompound row = n.getCompoundTag("row" + i);
            if (!row.hasKey("id"))
                continue;
            boolean selected = row.getString("id").equals(n.getString("selected"));
            button(row.getString("pos"), 12, 60 + i * 24, 111, selected);
            label(tr(row.getBoolean("detach")        ? "draining"
                          : row.getBoolean("online") ? "online"
                                                     : "offline"),
                16, 74 + i * 24, 0xffa5bcc6);
            if (selected && row.getBoolean("online"))
                for (int r = 0; r < 4; r++) {
                int l=page*4+r;
                    if(l<row.getInteger("offset") || l>=row.getInteger("offset")+row.getInteger("lines")) continue;
                    int missing = row.getInteger("missing" + l), state = row.getInteger("state" + l);
                    label(fontRendererObj.trimStringToWidth(container.tile.productName(l), 160), 131,
                        58 + r * 22, 0xffeeeeee);
                    String reason = missing >= 0 ? LangSAAE.tr("sc.gui.factory.line.state.nomachine",
                                                       LangSAAE.tr(row.hasKey("machine"+l) ? row.getString("machine"+l)+".name" : "sc.gui.factory.line.kinds." + missing))
                                                 : tr("state" + state);
                    label(fontRendererObj.trimStringToWidth(reason, 166), 131, 68 + r * 22,
                        missing >= 0 ? 0xffedb78f : 0xff92ccbe);
                }
        }
        button("<", 12, 155, 18, false);
        label("" + (n.getInteger("page") + 1), 34, 158, 0xffeeeeee);
        button(">", 55, 155, 18, false);
        if (!n.getString("selected").isEmpty())
            button(tr("detach"), 144, 155, 143, false);
    }
    private void send(int id) {
        mc.playerController.sendEnchantPacket(container.windowId, id);
    }
    @Override
    protected void mouseClicked(int mx, int my, int b) {
        if (b != 0)
            return;
        int x = mx - guiLeft, y = my - guiTop;
        if (y >= 22 && y < 36 && x >= 8 && x < 332) {
            plants = x >= 155;
            return;
        }
        if(y>=40 && y<54) {
            if(x>=235 && x<251) { send(35); return; }
            if(x>=280 && x<296) { send(36); return; }
        }
        NBTTagCompound n = container.data();
        if (n.hasKey("other")) {
            if (x >= 178 && x < 290 && y >= 74 && y < 146 && (y - 74) % 18 < 14)
                send(30 + (y - 74) / 18);
            if (x >= 20 && x < 288 && y >= 155 && y < 169)
                send(34);
        } else if (!plants) {
            if (y >= 73 && y < 161 && (y - 73) % 22 < 14 && (x >= 140 && x < 150 || x >= 194 && x < 204))
                send((y - 73) / 22 + (x >= 194 ? 4 : 0) + (isCtrlKeyDown() ? 40 : isShiftKeyDown() ? 8 : 0));
        } else {
            if (y >= 60 && y < 154 && (y - 60) % 24 < 14 && x >= 12 && x < 123)
                send(20 + (y - 60) / 24);
            if (y >= 155 && y < 169) {
                if (x >= 12 && x < 30)
                    send(16);
                if (x >= 55 && x < 73)
                    send(17);
                if (x >= 144 && x < 287)
                    send(24);
            }
        }
    }
}
