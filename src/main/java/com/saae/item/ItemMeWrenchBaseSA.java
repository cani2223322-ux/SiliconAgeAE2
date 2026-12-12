package com.saae.item;

import appeng.items.tools.ToolNetworkTool;

/**
 * Intermediate base extending AE2's ToolNetworkTool whose class name contains "Wrench",
 * so Silicon Age's BlockConduitSC.isWrench() recognizes the multitool even when BuildCraft is absent.
 */
public abstract class ItemMeWrenchBaseSA extends ToolNetworkTool {
    protected ItemMeWrenchBaseSA() {
        super();
    }
}
