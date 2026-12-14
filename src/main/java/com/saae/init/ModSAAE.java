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
            GUI_GATEWAY_BRIDGE = 5,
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
    public static Item fluidCellHousing;
    public static Item fluidCellComponent;
    public static Item fluidCell;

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
        fluidCellHousing = new com.saae.cell.ItemFluidCellHousingSA();
        GameRegistry.registerItem(fluidCellHousing, "fluidCellHousing");
        fluidCellComponent = new com.saae.cell.ItemFluidCellComponentSA();
        GameRegistry.registerItem(fluidCellComponent, "fluidCellComponent");
        fluidCell = new com.saae.cell.ItemFluidCellSA();
        GameRegistry.registerItem(fluidCell, "fluidCell");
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
        addFluidCellRecipes(logic, calc, eng, bucket);
    }

    private static void addFluidCellRecipes(ItemStack logic, ItemStack calc, ItemStack eng, ItemStack bucket) {
        if (fluidCellHousing == null || fluidCellComponent == null || fluidCell == null) {
            return;
        }
        for (int i = 0; i < com.saae.cell.FluidCellTierSA.VALUES.length; i++) {
            appeng.api.config.Upgrades.INVERTER.registerItem(new ItemStack(fluidCell, 1, i), 1);
            GameRegistry.addShapelessRecipe(new ItemStack(fluidCell, 1, i),
                    new ItemStack(fluidCellHousing, 1),
                    new ItemStack(fluidCellComponent, 1, i));
        }

        Object glass = AEApi.instance().definitions().blocks().quartzGlass().maybeStack(1).orNull();
        if (glass == null) {
            glass = "blockGlass";
        }
        Object steel = com.sc.init.ModItems.ingot != null
                ? com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.STEEL)
                : "ingotIron";
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(fluidCellHousing, 1),
                "GRG", "RBR", "SSS",
                'G', glass, 'R', "dustRedstone", 'B', bucket, 'S', steel));
        for (int i = 0; i < com.saae.cell.FluidCellTierSA.VALUES.length; i++) {
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(fluidCell, 1, i),
                    "GRG", "RCR", "SSS",
                    'G', glass, 'R', "dustRedstone", 'C', new ItemStack(fluidCellComponent, 1, i), 'S', steel));
        }

        if (com.sc.init.ModBlocks.tankSC == null || com.sc.init.ModItems.ingot == null
                || com.sc.init.ModItems.siliconMaterial == null) {
            return;
        }
        ItemStack certus = AEApi.instance().definitions().materials().certusQuartzCrystal().maybeStack(1).orNull();
        if (certus == null) {
            certus = new ItemStack(Items.quartz);
        }
        ItemStack ti = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.TITANIUM);
        ItemStack memChip = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.MEMORY_CHIP);
        ItemStack ctrl = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.CONTROLLER);
        ItemStack proc = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.PROCESSOR);
        ItemStack exoProc = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.EXO_PROCESSOR);
        ItemStack singMat = com.sc.init.ModItems.siliconMaterial.stackOf(com.sc.util.SiliconMaterial.SINGULAR_MATRIX);
        ItemStack tankSteel = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 0);
        ItemStack tankTi = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 1);
        ItemStack tankW = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 2);
        ItemStack tankSc = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 3);
        ItemStack tankSing = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 4);
        ItemStack comp256k = new ItemStack(fluidCellComponent, 1, 0);
        ItemStack comp1m = new ItemStack(fluidCellComponent, 1, 1);
        ItemStack comp4m = new ItemStack(fluidCellComponent, 1, 2);
        ItemStack comp16m = new ItemStack(fluidCellComponent, 1, 3);

        // 0: 256K (Steel)
        GameRegistry.addRecipe(new ShapedOreRecipe(comp256k,
                "RTR", "QLQ", "RMR",
                'R', "dustRedstone", 'T', tankSteel, 'Q', certus, 'L', logic, 'M', memChip));

        // 1: 1M (Titanium)
        if (calc != null) {
            GameRegistry.addRecipe(new ShapedOreRecipe(comp1m,
                    "IPI", "CTC", "ICI",
                    'I', ti, 'P', calc, 'C', comp256k, 'T', tankTi));
        }

        // 2: 4M (Quantum)
        GameRegistry.addRecipe(new ShapedOreRecipe(comp4m,
                "PEP", "CTC", "DCD",
                'P', proc, 'E', eng, 'C', comp1m, 'T', tankW, 'D', "dustGlowstone"));

        // 3: 16M (Exo / Superconductor)
        Item nb3SnCoil = com.sc.init.ModItems.COMPONENTS.get("nb3SnCoil");
        Item nb3SnPlate = com.sc.init.ModItems.COMPONENTS.get("nb3SnPlate");
        if (nb3SnCoil != null && nb3SnPlate != null) {
            GameRegistry.addRecipe(new ShapedOreRecipe(comp16m,
                    "XSX", "CTC", "KCK",
                    'X', exoProc, 'S', new ItemStack(nb3SnCoil),
                    'C', comp4m, 'T', tankSc, 'K', new ItemStack(nb3SnPlate)));
        }

        // 4: MONO 16K (Titanium Mono)
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(fluidCellComponent, 1, 4),
                "IEI", "CTC", "IKI",
                'I', ti, 'E', eng, 'C', comp1m, 'T', tankW, 'K', ctrl));

        // 5: MONO 1M (Singular Mono)
        if (com.sc.init.ModItems.singularClot != null) {
            GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(fluidCellComponent, 1, 5),
                    "SMS", "CTC", "SXS",
                    'S', new ItemStack(com.sc.init.ModItems.singularClot),
                    'M', singMat, 'C', comp16m, 'T', tankSing, 'X', exoProc));
        }
    }
}
