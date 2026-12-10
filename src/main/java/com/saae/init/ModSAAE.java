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
import net.minecraftforge.oredict.ShapedOreRecipe;

/** The addon's blocks, items, tile entities, screens' ids and recipes. */
public final class ModSAAE {

    public static final int GUI_INTERFACE = 0, GUI_ENCODER = 1, GUI_GATEWAY = 2, GUI_GATEWAY_ORES = 3, GUI_MULTI = 4;

    public static final CreativeTabs TAB = new CreativeTabs(ReferenceSAAE.ASSETS) {
        @Override
        public Item getTabIconItem() {
            return Item.getItemFromBlock(patternInterface);
        }
    };

    public static Block patternInterface;
    public static Block encoder;
    public static Item fluidPattern;
    public static Block gateway, multiController;
    public static Item drop;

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
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(encoder),
                "PEP", "ICI", "III", 'P', blank, 'E', eng, 'I', "ingotIron", 'C', net.minecraft.init.Blocks.crafting_table));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(multiController),
                "IEI", "LGL", "IEI", 'I', "ingotIron", 'E', eng, 'L', logic, 'G', gateway));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(gateway),
                "ILI", "BMB", "IEI", 'I', "ingotIron", 'L', logic, 'B', bucket, 'M', meInterface, 'E', eng));
    }
}
