package com.saae.nei;

import com.saae.ReferenceSAAE;
import com.saae.init.ModSAAE;
import com.saae.item.ItemFluidDropSA;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;
import net.minecraft.item.ItemStack;

/** NEI plugin (NEI finds it by its class name, only when NEI is installed): the Fluid Pattern's page; the drops and order tokens hidden. */
public class NEISAAEConfig implements IConfigureNEI {

    @Override
    public void loadConfig() {
        PatternHandlerSA h = new PatternHandlerSA();
        API.registerRecipeHandler(h);
        API.registerUsageHandler(h);
        if (ModSAAE.drop != null) {
            API.hideItem(new ItemStack(ModSAAE.drop, 1, 0));
            API.hideItem(new ItemStack(ModSAAE.drop, 1, ItemFluidDropSA.TOKEN));
        }
    }

    @Override
    public String getName() {
        return "Silicon Age: AE2 + EC2";
    }

    @Override
    public String getVersion() {
        return ReferenceSAAE.VERSION;
    }
}
