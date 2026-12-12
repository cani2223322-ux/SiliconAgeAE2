package com.saae.init;

import com.saae.ReferenceSAAE;
import com.saae.block.BlockEncoderSA;
import com.saae.block.BlockPatternInterfaceSA;
import com.saae.item.ItemBlockTipSAAE;
import com.saae.pattern.ItemFluidPatternSA;
import com.saae.tile.TileEncoderSA;
import com.saae.tile.TilePatternInterfaceSA;

import appeng.api.AEApi;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/** The addon's blocks, items, tile entities, screens' ids and recipes. */
public final class ModSAAE {

    public static final int GUI_INTERFACE = 0, GUI_ENCODER = 1, GUI_GATEWAY = 2, GUI_GATEWAY_ORES = 3, GUI_MULTI = 4,
            GUI_FLUID_TERMINAL = 10, GUI_INTERFACE_PART = 20, GUI_IFACE_TERMINAL = 30,
            GUI_MULTITOOL_AIR = 40, GUI_MULTITOOL_NET = 41;

    public static final CreativeTabs TAB = new CreativeTabs(ReferenceSAAE.ASSETS) {
        @Override
        public Item getTabIconItem() {
            return Item.getItemFromBlock(patternInterface);
        }
    };

    public static Block patternInterface;
    public static Block encoder;
    public static Item fluidPattern;
    public static Block gateway, multiController, disposalTank;
    public static Item drop;
    public static Item fluidTerminal;
    public static Item patternInterfacePart;
    public static Item interfaceTerminal;
    public static Item meSmartCable;
    public static Item meMultitool;

    private ModSAAE() {
    }

    public static void register() {
        patternInterface = new BlockPatternInterfaceSA();
        encoder = new BlockEncoderSA();
        fluidPattern = new ItemFluidPatternSA();
        GameRegistry.registerBlock(patternInterface, ItemBlockTipSAAE.class, "patternInterface");
        GameRegistry.registerBlock(encoder, ItemBlockTipSAAE.class, "encoder");
        GameRegistry.registerItem(fluidPattern, "fluidPattern");
        GameRegistry.registerTileEntity(TilePatternInterfaceSA.class, ReferenceSAAE.MODID + ".patternInterface");
        GameRegistry.registerTileEntity(TileEncoderSA.class, ReferenceSAAE.MODID + ".encoder");
        multiController = new com.saae.block.BlockMultiControllerSA();
        GameRegistry.registerBlock(multiController, ItemBlockTipSAAE.class, "multiController");
        GameRegistry.registerTileEntity(com.saae.tile.TileMultiControllerSA.class, ReferenceSAAE.MODID + ".multiController");
        gateway = new com.saae.block.BlockFactoryGatewaySA();
        drop = new com.saae.item.ItemFluidDropSA();
        GameRegistry.registerBlock(gateway, ItemBlockTipSAAE.class, "gateway");
        GameRegistry.registerItem(drop, "drop");
        GameRegistry.registerTileEntity(com.saae.tile.TileFactoryGatewaySA.class, ReferenceSAAE.MODID + ".gateway");
        fluidTerminal = new com.saae.part.ItemFluidTerminalSA();
        GameRegistry.registerItem(fluidTerminal, "fluidTerminal");
        patternInterfacePart = new com.saae.part.ItemPatternInterfacePartSA();
        GameRegistry.registerItem(patternInterfacePart, "patternInterfacePart");
        interfaceTerminal = new com.saae.part.ItemInterfaceTerminalSA();
        GameRegistry.registerItem(interfaceTerminal, "interfaceTerminal");
        meSmartCable = new com.saae.conduit.ItemMeSmartCableSA();
        GameRegistry.registerItem(meSmartCable, "meSmartCable");
        com.sc.conduit.MeConduitBridgeSC.set(new com.saae.conduit.MeConduitImplSA());
        disposalTank = new com.saae.block.BlockDisposalTankSA();
        GameRegistry.registerBlock(disposalTank, ItemBlockTipSAAE.class, "disposalTank");
        GameRegistry.registerTileEntity(com.saae.tile.TileDisposalTankSA.class, ReferenceSAAE.MODID + ".disposalTank");
        meMultitool = new com.saae.item.ItemMeMultitoolSA();
        GameRegistry.registerItem(meMultitool, "meMultitool");
    }

    /**
     * Recipes (init, once AE2's items exist). An addon for AE2, so AE2's parts are used:
     * the interface - AE2's ME Interface, four engineering and two logic processors, two buckets;
     * the encoder - a crafting table, a pattern terminal's blank pattern, an engineering processor and iron.
     */
    public static void recipes() {
        ItemStack meInterface = AEApi.instance().definitions().blocks().iface().maybeStack(1).orNull();
        ItemStack eng = AEApi.instance().definitions().materials().engProcessor().maybeStack(1).orNull();
        ItemStack logic = AEApi.instance().definitions().materials().logicProcessor().maybeStack(1).orNull();
        ItemStack blank = AEApi.instance().definitions().materials().blankPattern().maybeStack(1).orNull();
        ItemStack bucket = new ItemStack(Items.bucket);
        if (meInterface == null || eng == null || logic == null || blank == null) {
            return;                                           // AE2 with those items switched off
        }
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(patternInterface),
                "EBE", "LIL", "EBE", 'E', eng, 'B', bucket, 'L', logic, 'I', meInterface));
        GameRegistry.addShapelessRecipe(new ItemStack(patternInterfacePart), new ItemStack(patternInterface));
        GameRegistry.addShapelessRecipe(new ItemStack(patternInterface), new ItemStack(patternInterfacePart));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(encoder),
                "PEP", "ICI", "III", 'P', blank, 'E', eng, 'I', "ingotIron", 'C', net.minecraft.init.Blocks.crafting_table));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(multiController),
                "IEI", "LGL", "IEI", 'I', "ingotIron", 'E', eng, 'L', logic, 'G', gateway));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(gateway),
                "ILI", "BMB", "IEI", 'I', "ingotIron", 'L', logic, 'B', bucket, 'M', meInterface, 'E', eng));
        ItemStack meTerminal = AEApi.instance().definitions().parts().terminal().maybeStack(1).orNull();
        if (meTerminal != null && com.sc.init.ModBlocks.tankSC != null && com.sc.init.ModItems.siliconMaterial != null) {
            ItemStack steel = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.STEEL);
            ItemStack tank = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 0);
            ItemStack transistor = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.TRANSISTOR);
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(fluidTerminal),
                    "SBS", "LTK", "SES",
                    'S', steel, 'B', tank, 'L', logic, 'T', meTerminal, 'K', transistor, 'E', eng));
        }
        ItemStack aeIfaceTerm = AEApi.instance().definitions().parts().interfaceTerminal().maybeStack(1).orNull();
        if (aeIfaceTerm != null && com.sc.init.ModItems.ingot != null && com.sc.init.ModItems.siliconMaterial != null) {
            ItemStack steel = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.STEEL);
            ItemStack transistor = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.TRANSISTOR);
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(interfaceTerminal),
                    "SIS", "LTE", "SKS",
                    'S', steel, 'I', new ItemStack(patternInterface), 'L', logic,
                    'T', aeIfaceTerm, 'E', eng, 'K', transistor));
        }
        ItemStack annihilation = AEApi.instance().definitions().materials().annihilationCore().maybeStack(1).orNull();
        if (annihilation != null && com.sc.init.ModBlocks.disposalTank != null && com.sc.init.ModItems.siliconMaterial != null) {
            ItemStack steel = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.STEEL);
            ItemStack baseDisposal = new ItemStack(com.sc.init.ModBlocks.disposalTank);
            ItemStack transistor = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.TRANSISTOR);
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(disposalTank),
                    "SAS", "LDE", "SKS",
                    'S', steel, 'A', annihilation, 'L', logic, 'D', baseDisposal, 'E', eng, 'K', transistor));
        }
        ItemStack aeSmart = AEApi.instance().definitions().parts().cableSmart().stack(appeng.api.util.AEColor.Transparent, 1);
        if (aeSmart != null && com.sc.init.ModItems.ingot != null && com.sc.init.ModItems.siliconMaterial != null) {
            ItemStack steel = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.STEEL);
            ItemStack die = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.DIE);
            ItemStack outFluix = new ItemStack(meSmartCable, 8, com.sc.conduit.MeConduitBridgeSC.COLOR_FLUIX);
            GameRegistry.addRecipe(new ShapedOreRecipe(outFluix,
                    "CCC", "SDS", "CCC",
                    'C', aeSmart, 'S', steel, 'D', die));
        }
        String[] dyes = {
            "dyeWhite", "dyeOrange", "dyeMagenta", "dyeLightBlue",
            "dyeYellow", "dyeLime", "dyePink", "dyeGray",
            "dyeLightGray", "dyeCyan", "dyePurple", "dyeBlue",
            "dyeBrown", "dyeGreen", "dyeRed", "dyeBlack"
        };
        ItemStack anyCable = new ItemStack(meSmartCable, 1, OreDictionary.WILDCARD_VALUE);
        for (int c = 0; c < dyes.length; c++) {
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(meSmartCable, 8, c),
                    "CCC", "CDC", "CCC", 'C', anyCable, 'D', dyes[c]));
            GameRegistry.addRecipe(new ShapelessOreRecipe(new ItemStack(meSmartCable, 1, c),
                    anyCable, dyes[c]));
        }
        GameRegistry.addRecipe(new ShapelessOreRecipe(
                new ItemStack(meSmartCable, 1, com.sc.conduit.MeConduitBridgeSC.COLOR_FLUIX),
                anyCable, new ItemStack(Items.water_bucket)));
        ItemStack netTool = AEApi.instance().definitions().items().networkTool().maybeStack(1).orNull();
        ItemStack calc = AEApi.instance().definitions().materials().calcProcessor().maybeStack(1).orNull();
        if (netTool != null && calc != null
                && com.sc.init.ModItems.WRENCHES.size() > com.sc.item.ItemWrenchSC.Tier.QUANTUM.ordinal()
                && com.sc.init.ModItems.ingot != null && com.sc.init.ModItems.siliconMaterial != null) {
            ItemStack qWrench = new ItemStack(
                    com.sc.init.ModItems.WRENCHES.get(com.sc.item.ItemWrenchSC.Tier.QUANTUM.ordinal()),
                    1, OreDictionary.WILDCARD_VALUE);
            ItemStack netToolAny = new ItemStack(netTool.getItem(), 1, OreDictionary.WILDCARD_VALUE);
            ItemStack ti = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.TITANIUM);
            ItemStack die = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.DIE);
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(meMultitool),
                    "TCT", "WDN", "TET",
                    'T', ti, 'C', calc, 'W', qWrench, 'D', die, 'N', netToolAny, 'E', eng));
        }
    }
}
