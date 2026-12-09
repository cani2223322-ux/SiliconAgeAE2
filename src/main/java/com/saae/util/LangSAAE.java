package com.saae.util;

import net.minecraft.util.StatCollector;

/** Translation helpers (the lang files are assets/siliconageae2/lang). */
public final class LangSAAE {

    private LangSAAE() {
    }

    public static String tr(String key, Object... args) {
        return args.length == 0 ? StatCollector.translateToLocal(key) : StatCollector.translateToLocalFormatted(key, args);
    }

    /** Client only (tooltips): shift is held. */
    public static boolean shift() {
        return net.minecraft.client.gui.GuiScreen.isShiftKeyDown();
    }
}
