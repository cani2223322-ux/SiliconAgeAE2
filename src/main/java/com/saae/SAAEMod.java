package com.saae;

import com.saae.proxy.CommonProxySAAE;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Silicon Age: AE2 + EC2 Compatibility - Applied Energistics 2 autocrafting for the core's machines that take
 * gases and fluids. AE2's patterns hold items only: our Fluid Pattern keeps the fluids (exact mB) beside the
 * items, the Improved ME Pattern Interface hands the machine both (the fluids taken from the ME fluid storage
 * that Extra Cells 2 adds), and the Fluid Pattern Encoder writes such patterns from the core's recipe lists.
 */
@Mod(modid = ReferenceSAAE.MODID, name = ReferenceSAAE.NAME, version = ReferenceSAAE.VERSION, dependencies = ReferenceSAAE.DEPS)
public class SAAEMod {

    @Mod.Instance(ReferenceSAAE.MODID)
    public static SAAEMod instance;

    @SidedProxy(clientSide = ReferenceSAAE.CLIENT_PROXY, serverSide = ReferenceSAAE.COMMON_PROXY)
    public static CommonProxySAAE proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        proxy.preInit(e);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        proxy.init(e);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent e) {
        proxy.postInit(e);
        if (Boolean.getBoolean("saae.selftest")) {
            com.saae.debug.SelfTestSAAE.run();            // developer check only
        }
    }
}
