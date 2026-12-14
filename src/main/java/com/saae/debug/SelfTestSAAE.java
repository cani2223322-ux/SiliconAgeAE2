package com.saae.debug;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saae.init.ModSAAE;
import com.saae.pattern.CoreRecipesSA;
import com.saae.pattern.FluidPatternData;
import com.saae.pattern.FluidPatternDetails;
import com.saae.tile.TileEncoderSA;
import com.saae.tile.TilePatternInterfaceSA;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineRecipe;
import com.sc.machine.MachineType;

import appeng.api.AEApi;
import appeng.api.implementations.ICraftingPatternItem;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/** Developer check (-Dsaae.selftest=true): prints [SAAE-TEST] PASS/FAIL lines and a SUMMARY. */
public final class SelfTestSAAE {

    private static int passed, failed;

    private SelfTestSAAE() {
    }

    private static void check(boolean ok, String what) {
        if (ok) {
            passed++;
            System.out.println("[SAAE-TEST] PASS " + what);
        } else {
            failed++;
            System.out.println("[SAAE-TEST] FAIL " + what);
        }
    }

    public static void run() {
        try {
            registry();
            patternData();
            coreRecipes();
            insertion();
            gateway();
            fluidTerminal();
            disposalTank();
            patternInterfacePart();
            interfaceTerminal();
            customEncoder();
            meSmartCable();
            meMultitool();
            electronicsTools();
            fluidCells();
        } catch (Throwable t) {
            failed++;
            System.out.println("[SAAE-TEST] FAIL crashed: " + t);
            t.printStackTrace(System.out);
        }
        System.out.println("[SAAE-TEST] SUMMARY passed=" + passed + " failed=" + failed);
    }

    /** The ME Factory Gateway: drops, a line's crafting option, its settings kept in NBT. */
    private static void gateway() throws Exception {
        net.minecraftforge.fluids.Fluid ox = com.sc.init.ModFluids.oxygen;
        ItemStack d = com.saae.item.ItemFluidDropSA.of(ox, 1000);
        check(ModSAAE.gateway != null && ModSAAE.drop != null && d.stackSize == 1000 && com.saae.item.ItemFluidDropSA.fluidOf(d) == ox
                && com.saae.item.ItemFluidDropSA.fluidOf(new ItemStack(Items.coal)) == null,
                "gateway and drop registered; a drop knows its fluid (" + d.getDisplayName() + ")");
        com.saae.pattern.FluidPatternDetails det = com.saae.tile.TileFactoryGatewaySA.lineOption(ox);
        FluidPatternData back = det == null ? null : FluidPatternData.read(det.getPattern());
        check(det != null && det.getInputs().length == 1 && com.saae.item.ItemFluidDropSA.isToken(det.getInputs()[0].getItemStack()) && det.getOutputs().length == 1 && det.getOutputs()[0].getStackSize() == 1000
                && back != null && back.isFactory() && ox.getName().equals(back.factoryFluid())
                && det.equals(com.saae.tile.TileFactoryGatewaySA.lineOption(ox)),
                "a plant line's crafting option: an order token in, a bucket of drops out, read back as a factory line");
        com.sc.tileentity.TileEntityFactorySC orePlant = new com.sc.tileentity.TileEntityFactorySC() {
            @Override public net.minecraft.block.Block getBlockType() { return net.minecraft.init.Blocks.iron_block; }
            @Override public int getBlockMetadata() { return 0; }
        };
        com.sc.tileentity.TileEntityFactoryAdvSC metals = new com.sc.tileentity.TileEntityFactoryAdvSC() {
            @Override public net.minecraft.block.Block getBlockType() { return net.minecraft.init.Blocks.iron_block; }
            @Override public int getBlockMetadata() { return 0; }
        };
        com.sc.tileentity.TileEntityFactoryElecSC electronics = new com.sc.tileentity.TileEntityFactoryElecSC();
        com.sc.tileentity.TileEntityFactoryElecAdvSC advancedElectronics = new com.sc.tileentity.TileEntityFactoryElecAdvSC();
        ItemStack die = electronics.meLineItem(0);
        com.saae.pattern.FluidPatternDetails item = com.saae.tile.TileFactoryGatewaySA.itemOption(die);
        FluidPatternData itemData = FluidPatternData.read(item.getPattern());
        check(orePlant.meLines() == 0 && metals.meLines() == 4 && electronics.meLines() == 1 && advancedElectronics.meLines() == 6
                        && itemData.isFactoryItem() && itemData.factoryFluid() == null && itemData.outputs.get(0).isItemEqual(die)
                        && item.getOutputs()[0].getStackSize() == 1 && com.saae.item.ItemFluidDropSA.isToken(item.getInputs()[0].getItemStack()),
                "fixed plants expose item recipes; the ordinary ore plant exposes no ME order");
        int output = com.sc.tileentity.TileEntityFactorySC.FIRST_OUT;
        ItemStack outputDies = die.copy();
        outputDies.stackSize = 12;
        electronics.setInventorySlotContents(output, outputDies);
        boolean quote = electronics.meTake(0, 7, false) == 7 && electronics.meStock(0) == 12;
        check(quote && electronics.meTake(0, 7, true) == 7 && electronics.meStock(0) == 5,
                "item line lookup, simulation, and extraction use the real output slots");
        com.saae.tile.TileFactoryGatewaySA oreGateway = new com.saae.tile.TileFactoryGatewaySA();
        ItemStack ore = new ItemStack(net.minecraft.init.Blocks.iron_ore, 20);
        oreGateway.setOreExample(0, ore);
        oreGateway.setOreExample(1, new ItemStack(Items.stick));
        oreGateway.setOreExample(26, ore);
        net.minecraft.nbt.NBTTagCompound oreNbt = new net.minecraft.nbt.NBTTagCompound();
        oreGateway.writeToNBT(oreNbt);
        com.saae.tile.TileFactoryGatewaySA restored = new com.saae.tile.TileFactoryGatewaySA();
        restored.readFromNBT(oreNbt);
        ItemStack sample = restored.oreExample(0);
        restored.setOreExample(0, null);
        check(sample != null && sample.isItemEqual(ore) && sample.stackSize == 1 && ore.stackSize == 20
                        && restored.oreExample(1) == null && restored.oreExample(0) == null && ItemStack.areItemStacksEqual(sample, restored.oreExample(26)),
                "ore filter stores only ore samples, preserves the real stack, survives NBT and can be cleared");
        com.sc.tileentity.FactoryMeSC[] factories = {orePlant, metals, electronics, advancedElectronics,
                new com.sc.tileentity.TileEntityFactoryChemSC(), new com.sc.tileentity.TileEntityFactoryChemAdvSC()};
        net.minecraft.entity.player.InventoryPlayer inv = new net.minecraft.entity.player.InventoryPlayer(null);
        java.lang.reflect.Field target = com.saae.tile.TileFactoryGatewaySA.class.getDeclaredField("plant");
        target.setAccessible(true);
        checkLineEquipment(metals, target);
        int rightWindows = 0;
        for (com.sc.tileentity.FactoryMeSC factory : factories) {
            boolean oreWindow = com.saae.tile.TileFactoryGatewaySA.supportsOreFilter(factory);
            com.saae.gui.ContainerFactoryGatewaySA container = new com.saae.gui.ContainerFactoryGatewaySA(inv, oreGateway, oreWindow);
            boolean expectOres = factory == orePlant || factory == metals;
            if (factory == orePlant || factory == metals) {
                target.set(oreGateway, factory);
                container.detectAndSendChanges();
                if (factory == metals) {
                    // Populate the controller display values just as its server tick does.
                    metals.toggleLine(com.sc.tileentity.TileEntityFactoryAdvSC.ORES);
                }
                boolean before = oreGateway.oreLineOn();
                boolean switched = container.enchantItem(null, com.saae.gui.ContainerFactoryGatewaySA.BTN_ORE_LINE);
                boolean canSwitch = factory == metals;
                boolean correctSwitch = canSwitch ? oreGateway.oreLineOn() != before : oreGateway.oreLineOn() == before;
                check(switched == canSwitch && correctSwitch && (factory != orePlant || before == !orePlant.off()),
                        "gateway synchronizes and respects the ore switch: " + (factory == orePlant ? "ordinary" : "improved"));
            }
            boolean playerSlots = false;
            for (Object o : container.inventorySlots) {
                playerSlots |= ((net.minecraft.inventory.Slot) o).inventory == inv;
            }
            int hidden = com.saae.gui.ContainerFactoryGatewaySA.ORES + com.saae.gui.ContainerFactoryGatewaySA.CANDIDATES;
            if (oreWindow == expectOres && !playerSlots && container.inventorySlots.size() == (expectOres ? hidden : 0)) {
                rightWindows++;
            }
        }
        check(rightWindows == factories.length,
                "all six plants open the correct gateway: no player inventory; hidden ore and candidate slots at ore-capable plants");
        com.saae.tile.TileFactoryGatewaySA pick = new com.saae.tile.TileFactoryGatewaySA();
        target.set(pick, orePlant);
        boolean added = pick.addOreExample(new ItemStack(net.minecraft.init.Blocks.iron_ore, 5));
        boolean twice = pick.addOreExample(new ItemStack(net.minecraft.init.Blocks.iron_ore));
        boolean stick = pick.addOreExample(new ItemStack(Items.stick));
        boolean gold = pick.addOreExample(new ItemStack(net.minecraft.init.Blocks.gold_ore));
        com.saae.gui.ContainerFactoryGatewaySA pickWindow = new com.saae.gui.ContainerFactoryGatewaySA(inv, pick, true);
        pickWindow.slotClick(com.saae.gui.ContainerFactoryGatewaySA.chosenSlot(0), 0, 0, null);
        boolean removed = pick.oreExample(0) == null;
        boolean refused = !pickWindow.enchantItem(null, com.saae.gui.ContainerFactoryGatewaySA.BTN_MODE);
        boolean unformed = com.saae.tile.TileFactoryGatewaySA.oreCandidates(new com.sc.tileentity.TileEntityFactorySC(), 64).isEmpty()
                && com.saae.tile.TileFactoryGatewaySA.oreCandidates(null, 64).isEmpty();
        check(added && !twice && !stick && gold && pick.oreExample(0) == null && pick.oreExample(1) != null && pick.oreExample(1).stackSize == 1
                        && removed && refused && unformed,
                "ore list: added once, ores only, removed by its button; other buttons refused; an unformed plant offers no ores");
        com.saae.tile.TileFactoryGatewaySA g = new com.saae.tile.TileFactoryGatewaySA();
        g.changeKeep(2, 10);
        g.changeKeep(2, -3);
        g.changeKeep(3, -5);
        g.toggleMode();
        boolean dustFirst = g.feed && !g.feedOre;
        g.toggleFeed();
        g.toggleByproducts();
        net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
        g.writeToNBT(t);
        com.saae.tile.TileFactoryGatewaySA g2 = new com.saae.tile.TileFactoryGatewaySA();
        g2.readFromNBT(t);
        g.toggleFeed();
        boolean off = !g.feed;
        g.toggleFeed();
        check(g2.keep(2) == 7 && g2.keep(3) == 0 && g2.mode == com.saae.tile.TileFactoryGatewaySA.MODE_ME_ONLY && g2.feed && g2.feedOre
                        && g2.byproducts && dustFirst && off && g.feed && !g.feedOre && !new com.saae.tile.TileFactoryGatewaySA().byproducts,
                "gateway keeps its stock, mode, feeding (dust -> ore -> off) and by-products in NBT (keep " + g2.keep(2) + ")");
    }

    private static void registry() {
        check(ModSAAE.patternInterface != null && ModSAAE.encoder != null && ModSAAE.fluidPattern instanceof ICraftingPatternItem,
                "blocks and the Fluid Pattern item registered; the pattern is an AE2 pattern item");
        ItemStack blank = AEApi.instance().definitions().materials().blankPattern().maybeStack(1).orNull();
        check(blank != null && TileEncoderSA.isBlank(blank) && TileEncoderSA.isBlank(new ItemStack(ModSAAE.fluidPattern))
                && !TileEncoderSA.isBlank(new ItemStack(Items.paper)), "the encoder takes AE2's blank pattern and Fluid Patterns, nothing else");
    }

    private static void patternData() {
        FluidStack h2 = new FluidStack(FluidRegistry.getFluid("hydrogen"), 1500);
        ItemStack in = new ItemStack(Items.coal, 100);
        FluidPatternData d = new FluidPatternData(Arrays.asList(in), Arrays.asList(h2), Arrays.asList(new ItemStack(Items.diamond, 2)), "sc.machine.chem_reactor");
        ItemStack p = new ItemStack(ModSAAE.fluidPattern);
        d.write(p);
        FluidPatternData r = FluidPatternData.read(p);
        check(r != null && r.inputs.get(0).stackSize == 100 && r.inputs.get(0).getItem() == Items.coal
                && r.fluids.get(0).amount == 1500 && r.fluids.get(0).getFluid() == h2.getFluid()
                && r.outputs.get(0).stackSize == 2 && "sc.machine.chem_reactor".equals(r.source),
                "Fluid Pattern NBT round trip (100 coal over a stack, 1500 mB hydrogen, 2 diamonds, the machine)");
        FluidPatternDetails det = (FluidPatternDetails) ((ICraftingPatternItem) ModSAAE.fluidPattern).getPatternForItem(p, null);
        check(det != null && !det.isCraftable() && det.getInputs().length == 1 && det.getInputs()[0].getStackSize() == 100
                && det.getOutputs()[0].getStackSize() == 2 && det.fluids().size() == 1 && det.equals(new FluidPatternDetails(p, r)),
                "AE2 sees a processing pattern of the items only; the fluids ride along");
        check(FluidPatternData.read(new ItemStack(ModSAAE.fluidPattern)) == null
                && new FluidPatternData(new ArrayList<ItemStack>(), Arrays.asList(h2), new ArrayList<ItemStack>(), null).valid() == false,
                "an empty pattern and one with no item output are not valid");
    }

    private static void coreRecipes() {
        List<MachineType> types = CoreRecipesSA.types();
        check(types.contains(MachineType.CHEM_REACTOR) && types.contains(MachineType.CVD_CHAMBER)
                && types.contains(MachineType.WIRE_SAW) && types.contains(MachineType.ELECTRIC_FURNACE)
                && types.contains(MachineType.INDUCTION_FURNACE),
                "the encoder lists the chemical reactor, CVD, wire saw, Electric Furnace and Induction Furnace (" + types.size() + " machines)");
        boolean sawIronSmelt = false;
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.INDUCTION_FURNACE)) {
            if (r.outputs != null && r.outputs.length > 0 && r.outputs[0].getItem() == Items.iron_ingot) {
                sawIronSmelt = true;
                break;
            }
        }
        check(sawIronSmelt && !CoreRecipesSA.recipes(MachineType.ELECTRIC_FURNACE).isEmpty(),
                "Electric Furnace and Induction Furnace expose FurnaceRecipes smelting list (iron ingot found)");
        boolean cvd = false, saw = false, gasOnly = false;
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.CVD_CHAMBER)) {
            FluidPatternData d = CoreRecipesSA.pattern(r, 3);
            cvd |= d.fluids.size() == 2 && d.fluids.get(0).amount == r.fluidInputA.amount * 3 && d.outputs.get(0).stackSize == r.outputs[0].stackSize * 3;
        }
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.WIRE_SAW)) {
            boolean tool = false;
            for (ItemStack s : CoreRecipesSA.pattern(r, 1).inputs) {
                tool |= s.getItem() instanceof ItemToolSC;
            }
            saw |= !tool && !CoreRecipesSA.tools(r).isEmpty() && !CoreRecipesSA.pattern(r, 1).fluids.isEmpty();
        }
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.CHEM_REACTOR)) {
            gasOnly |= r.outputs == null || r.outputs.length == 0;
        }
        check(cvd, "CVD: trichlorosilane + hydrogen x3 -> silicon x3, both gases in the pattern");
        boolean toolsBack = false;
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.WIRE_SAW)) {
            List<ItemStack> want = CoreRecipesSA.tools(r);
            ItemStack p = new ItemStack(ModSAAE.fluidPattern);
            CoreRecipesSA.pattern(r, 4).write(p);
            List<ItemStack> got = CoreRecipesSA.toolsFor(FluidPatternData.read(p));
            toolsBack |= !want.isEmpty() && got.size() == want.size() && got.get(0).getItem() == want.get(0).getItem();
        }
        check(toolsBack, "a written wire saw pattern (x4) finds its recipe's tool again - the interface keeps it in the machine");
        com.saae.tile.TilePatternInterfaceSA ti = new com.saae.tile.TilePatternInterfaceSA();
        check(ti.load(0) == 0 && ti.load(3) == 0, "an idle interface has no runs on any side (jobs go to the least loaded machine)");
        net.minecraft.nbt.NBTTagCompound it = new net.minecraft.nbt.NBTTagCompound();
        ti.writeToNBT(it);
        net.minecraft.nbt.NBTTagList el = new net.minecraft.nbt.NBTTagList();
        net.minecraft.nbt.NBTTagCompound ec = new ItemStack(Items.coal).writeToNBT(new net.minecraft.nbt.NBTTagCompound());
        ec.setInteger("Cnt", 300);
        ec.setInteger("Dir", 2);
        el.appendTag(ec);
        it.setTag("Expected", el);
        com.saae.tile.TilePatternInterfaceSA ti2 = new com.saae.tile.TilePatternInterfaceSA();
        ti2.readFromNBT(it);
        net.minecraft.nbt.NBTTagCompound it2 = new net.minecraft.nbt.NBTTagCompound();
        ti2.writeToNBT(it2);
        com.saae.tile.TilePatternInterfaceSA ti3 = new com.saae.tile.TilePatternInterfaceSA();
        ti3.readFromNBT(it2);
        boolean flOut = false;
        String flWhy = "none found";
        for (MachineType mt : CoreRecipesSA.types()) {
            for (MachineRecipe r : CoreRecipesSA.recipes(mt)) {
                if (!flOut && r.fluidOutputA != null && r.fluidOutputA.amount > 0) {
                    ItemStack p = new ItemStack(ModSAAE.fluidPattern);
                    CoreRecipesSA.pattern(r, 2).write(p);
                    List<net.minecraftforge.fluids.FluidStack> fo = CoreRecipesSA.fluidOutputsFor(FluidPatternData.read(p));
                    flOut = !fo.isEmpty() && fo.get(0).isFluidEqual(r.fluidOutputA) && fo.get(0).amount == r.fluidOutputA.amount * 2;
                    flWhy = mt + " " + (fo.isEmpty() ? "-" : fo.get(0).amount + " mB");
                }
            }
        }
        check(flOut, "a pattern (x2) knows its recipe's fluid output to drain from the machine (" + flWhy + ")");
        ti3.toggleByproducts();
        net.minecraft.nbt.NBTTagCompound it3 = new net.minecraft.nbt.NBTTagCompound();
        ti3.writeToNBT(it3);
        com.saae.tile.TilePatternInterfaceSA ti4 = new com.saae.tile.TilePatternInterfaceSA();
        ti4.readFromNBT(it3);
        check(ti4.byproducts && !new com.saae.tile.TilePatternInterfaceSA().byproducts, "«take by-products» is off at first and kept in NBT");
        check(ti3.expectedCount(2) == 300 && ti3.expectedCount(0) == 0,
                "the interface keeps what it still takes out of a machine in NBT (300 past a stack, side 2: " + ti3.expectedCount(2) + ")");
        boolean runs = false;
        for (MachineRecipe r : CoreRecipesSA.recipes(MachineType.CVD_CHAMBER)) {
            ItemStack p = new ItemStack(ModSAAE.fluidPattern);
            CoreRecipesSA.pattern(r, 3).write(p);
            FluidPatternData back = FluidPatternData.read(p);
            runs |= back != null && back.runs == 3 && back.runFluids().get(0).amount == r.fluidInputA.amount
                    && (back.inputs.isEmpty() || back.runInputs().get(0).stackSize * 3 == back.inputs.get(0).stackSize);
        }
        check(runs, "a x3 pattern keeps its 3 runs in NBT; one run (re-sent after a defect) takes a third of it");
        check(saw, "wire saw: the diamond wire stays out of the pattern (a tool), the water goes in");
        check(!gasOnly, "recipes that give only fluids (HCl from chlorine and hydrogen) are not offered - AE2 tracks items");
    }

    private static void checkLineEquipment(com.sc.tileentity.TileEntityFactoryAdvSC metals, java.lang.reflect.Field target) throws Exception {
        com.saae.tile.TileFactoryGatewaySA gateway = new com.saae.tile.TileFactoryGatewaySA() {
            @Override public boolean online() { return true; }
        };
        target.set(gateway, metals);
        java.lang.reflect.Field field = com.sc.tileentity.TileEntityFactorySC.class.getDeclaredField("stageCount");
        field.setAccessible(true);
        int[] counts = (int[]) field.get(metals);
        Arrays.fill(counts, 1);
        int titanium = metals.TITANIUM - 1;
        FluidPatternDetails recipe = com.saae.tile.TileFactoryGatewaySA.itemOption(metals.meLineItem(titanium));
        final List<appeng.api.networking.crafting.ICraftingPatternDetails> offers = new ArrayList<appeng.api.networking.crafting.ICraftingPatternDetails>();
        appeng.api.networking.crafting.ICraftingProviderHelper helper = new appeng.api.networking.crafting.ICraftingProviderHelper() {
            public void addCraftingOption(appeng.api.networking.crafting.ICraftingMedium medium, appeng.api.networking.crafting.ICraftingPatternDetails option) {
                offers.add(option);
            }
            public void setEmitable(appeng.api.storage.data.IAEItemStack stack) {}
        };
        gateway.changeKeep(titanium, 18);
        metals.extra()[metals.TITANIUM * metals.LINE_INFOS + metals.INFO_STATE] = metals.L_NO_MAGNESIUM;
        gateway.provideCrafting(helper);
        check(gateway.lineState(titanium) == metals.L_NO_MAGNESIUM && offers.contains(recipe) && gateway.pushPattern(recipe, null),
                "titanium waiting for magnesium stays craftable and accepts an order");
        counts[metals.K_BLAST] = 0;
        offers.clear();
        gateway.provideCrafting(helper);
        check(gateway.lineLacks(titanium) == metals.K_BLAST && !offers.contains(recipe) && offers.size() == 2
                && !gateway.pushPattern(recipe, null) && gateway.order(titanium) == 1 && gateway.keep(titanium) == 18,
                "missing blast furnace hides steel and titanium, refuses stale recipe, preserves order and target");
        counts[metals.K_BLAST] = 1;
        offers.clear();
        gateway.provideCrafting(helper);
        check(offers.size() == 4 && offers.contains(recipe) && gateway.pushPattern(recipe, null)
                && gateway.order(titanium) == 2 && gateway.keep(titanium) == 18, "restoring the furnace returns the recipe and preserves stock target");
    }
    private static void fluidTerminal() {
        check(ModSAAE.fluidTerminal instanceof appeng.api.parts.IPartItem,
                "ME Fluid Terminal item is registered as an AE2 IPartItem");
        appeng.api.parts.IPart part = ((appeng.api.parts.IPartItem) ModSAAE.fluidTerminal)
                .createPartFromItemStack(new ItemStack(ModSAAE.fluidTerminal));
        check(part instanceof com.saae.part.PartFluidTerminalSA,
                "ME Fluid Terminal creates PartFluidTerminalSA");
        com.saae.part.PartFluidTerminalSA term = (com.saae.part.PartFluidTerminalSA) part;
        term.sortBy = com.saae.part.PartFluidTerminalSA.SORT_NAME;
        term.sortAsc = true;
        term.viewMode = com.saae.part.PartFluidTerminalSA.VIEW_CRAFTABLE;
        term.typeMode = com.saae.part.PartFluidTerminalSA.TYPE_GAS;
        term.showBuckets = true;
        term.fillMode = false;
        term.compactGrid = true;
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        term.writeToNBT(tag);
        com.saae.part.PartFluidTerminalSA restored = new com.saae.part.PartFluidTerminalSA(
                new ItemStack(ModSAAE.fluidTerminal));
        restored.readFromNBT(tag);
        check(restored.sortBy == com.saae.part.PartFluidTerminalSA.SORT_NAME
                        && restored.sortAsc
                        && restored.viewMode == com.saae.part.PartFluidTerminalSA.VIEW_CRAFTABLE
                        && restored.typeMode == com.saae.part.PartFluidTerminalSA.TYPE_GAS
                        && restored.showBuckets
                        && !restored.fillMode
                        && restored.compactGrid,
                "ME Fluid Terminal settings survive NBT round-trip");
        ItemStack bucket = new ItemStack(Items.bucket);
        ItemStack singularTank = new ItemStack(com.sc.init.ModBlocks.tankSC, 1, 4);
        check(com.saae.part.FluidContainerHelperSA.isContainer(bucket)
                        && com.saae.part.FluidContainerHelperSA.isContainer(singularTank)
                        && !com.saae.part.FluidContainerHelperSA.isContainer(new ItemStack(Items.coal)),
                "FluidContainerHelper recognizes buckets and SiliconAge portable tanks");
        boolean foundRecipe = false;
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out != null && out.getItem() == ModSAAE.fluidTerminal) {
                    foundRecipe = true;
                    break;
                }
            }
        }
        check(foundRecipe, "ME Fluid Terminal mixed AE2+SiliconAge crafting recipe is registered");
    }

    private static void disposalTank() {
        check(ModSAAE.disposalTank instanceof com.saae.block.BlockDisposalTankSA,
                "ME Disposal Tank block is registered");
        net.minecraft.tileentity.TileEntity te = ModSAAE.disposalTank.createTileEntity(null, 0);
        check(te instanceof com.saae.tile.TileDisposalTankSA,
                "ME Disposal Tank creates TileDisposalTankSA");
        com.saae.tile.TileDisposalTankSA tank = (com.saae.tile.TileDisposalTankSA) te;
        String id = tank.disposalId();
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        tank.writeToNBT(tag);
        com.saae.tile.TileDisposalTankSA restored = new com.saae.tile.TileDisposalTankSA();
        restored.readFromNBT(tag);
        check(id != null && !id.isEmpty() && id.equals(restored.disposalId())
                        && com.saae.tile.TileDisposalTankSA.RATE_PER_SECOND == 200000
                        && com.saae.tile.TileDisposalTankSA.RATE_PER_4_TICKS == 40000,
                "ME Disposal Tank id survives NBT round-trip and rate is 200000 mB/s");
        try {
            Class<?> grpCls = Class.forName("com.saae.tile.FactoryGroupsSA$Group");
            java.lang.reflect.Constructor<?> ctor = grpCls.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object grp = ctor.newInstance();
            java.lang.reflect.Field idF = grpCls.getDeclaredField("id");
            idF.setAccessible(true);
            idF.set(grp, "self-disp-test");
            java.lang.reflect.Field evenF = grpCls.getDeclaredField("disposalEven");
            evenF.setAccessible(true);
            boolean defEven = evenF.getBoolean(grp);
            evenF.setBoolean(grp, false);
            java.lang.reflect.Method saveM = grpCls.getDeclaredMethod("save");
            saveM.setAccessible(true);
            net.minecraft.nbt.NBTTagCompound gTag = (net.minecraft.nbt.NBTTagCompound) saveM.invoke(grp);
            java.lang.reflect.Method loadM = grpCls.getDeclaredMethod("load", net.minecraft.nbt.NBTTagCompound.class);
            loadM.setAccessible(true);
            Object grpRestored = loadM.invoke(null, gTag);
            boolean restoredEven = evenF.getBoolean(grpRestored);
            check(defEven && !restoredEven, "FactoryGroupsSA.Group defaults to disposalEven=true and persists false via NBT");
        } catch (Throwable ex) {
            check(false, "FactoryGroupsSA.Group disposalEven check failed: " + ex);
        }
        boolean foundRecipe = false;
        net.minecraft.item.Item blockItem = net.minecraft.item.Item.getItemFromBlock(ModSAAE.disposalTank);
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out != null && out.getItem() == blockItem) {
                    foundRecipe = true;
                    break;
                }
            }
        }
        check(foundRecipe, "ME Disposal Tank mixed AE2+SiliconAge crafting recipe is registered");
    }

    private static void patternInterfacePart() {
        check(ModSAAE.patternInterfacePart instanceof appeng.api.parts.IPartItem,
                "Improved ME Pattern Interface (Flat) is registered as an AE2 IPartItem");
        appeng.api.parts.IPart part = ((appeng.api.parts.IPartItem) ModSAAE.patternInterfacePart)
                .createPartFromItemStack(new ItemStack(ModSAAE.patternInterfacePart));
        check(part instanceof com.saae.part.PartPatternInterfaceSA,
                "Flat interface item creates PartPatternInterfaceSA");
        com.saae.part.PartPatternInterfaceSA iface = (com.saae.part.PartPatternInterfaceSA) part;
        ItemStack pat = new ItemStack(ModSAAE.fluidPattern);
        new FluidPatternData(Arrays.asList(new ItemStack(Items.coal, 2)),
                Arrays.asList(new FluidStack(FluidRegistry.WATER, 500)),
                Arrays.asList(new ItemStack(Items.diamond, 1)), null).write(pat);
        iface.logic().setInventorySlotContents(0, pat);
        iface.logic().toggleByproducts();
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        iface.writeToNBT(tag);
        com.saae.part.PartPatternInterfaceSA restored = new com.saae.part.PartPatternInterfaceSA(
                new ItemStack(ModSAAE.patternInterfacePart));
        restored.readFromNBT(tag);
        check(restored.logic().getStackInSlot(0) != null
                        && FluidPatternData.read(restored.logic().getStackInSlot(0)) != null
                        && restored.logic().byproducts,
                "Flat interface patterns and byproducts setting survive NBT round-trip");
        boolean blockToPart = false, partToBlock = false;
        net.minecraft.item.Item blockItem = net.minecraft.item.Item.getItemFromBlock(ModSAAE.patternInterface);
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.ShapelessRecipes) {
                net.minecraft.item.crafting.ShapelessRecipes sr = (net.minecraft.item.crafting.ShapelessRecipes) r;
                ItemStack out = sr.getRecipeOutput();
                if (out != null && sr.recipeItems != null && sr.recipeItems.size() == 1) {
                    ItemStack in = (ItemStack) sr.recipeItems.get(0);
                    if (out.getItem() == ModSAAE.patternInterfacePart && in != null && in.getItem() == blockItem) {
                        blockToPart = true;
                    }
                    if (out.getItem() == blockItem && in != null && in.getItem() == ModSAAE.patternInterfacePart) {
                        partToBlock = true;
                    }
                }
            }
        }
        check(blockToPart && partToBlock, "1x1 shapeless conversion recipes Block <-> Flat Panel are registered");
    }

    private static void interfaceTerminal() {
        check(ModSAAE.interfaceTerminal instanceof appeng.api.parts.IPartItem,
                "ME Improved Interface Terminal is registered as an AE2 IPartItem");
        appeng.api.parts.IPart part = ((appeng.api.parts.IPartItem) ModSAAE.interfaceTerminal)
                .createPartFromItemStack(new ItemStack(ModSAAE.interfaceTerminal));
        check(part instanceof com.saae.part.PartInterfaceTerminalSA,
                "Interface Terminal item creates PartInterfaceTerminalSA");
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        part.writeToNBT(tag);
        com.saae.part.PartInterfaceTerminalSA restored = new com.saae.part.PartInterfaceTerminalSA(
                new ItemStack(ModSAAE.interfaceTerminal));
        restored.readFromNBT(tag);
        check(restored.getItemStack(appeng.api.parts.PartItemStack.Break).getItem() == ModSAAE.interfaceTerminal,
                "PartInterfaceTerminalSA survives NBT round-trip and drops itself");
        boolean foundRecipe = false;
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out != null && out.getItem() == ModSAAE.interfaceTerminal) {
                    foundRecipe = true;
                    break;
                }
            }
        }
        check(foundRecipe, "ME Improved Interface Terminal mixed AE2+SiliconAge crafting recipe is registered");
    }

    private static void customEncoder() {
        TileEncoderSA enc = new TileEncoderSA();
        enc.customMode = true;
        enc.setCustomItem(false, 0, new ItemStack(Items.iron_ingot), 2);
        enc.setCustomItem(true, 0, new ItemStack(Items.diamond), 1);
        enc.setCustomFluid(0, new FluidStack(FluidRegistry.WATER, 250));
        FluidPatternData d = enc.customPattern(3);
        check(d != null && d.valid() && d.inputs.size() == 1 && d.inputs.get(0).stackSize == 6
                && d.fluids.size() == 1 && d.fluids.get(0).amount == 750
                && d.outputs.size() == 1 && d.outputs.get(0).stackSize == 3
                && "saae.pattern.custom".equals(d.source),
                "Custom encoder builds valid scaled FluidPatternData (x3: 6 iron + 750 mB water -> 3 diamond)");
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        enc.writeToNBT(tag);
        TileEncoderSA restored = new TileEncoderSA();
        restored.readFromNBT(tag);
        check(restored.customMode && restored.customIn[0] != null && restored.customIn[0].stackSize == 2
                && restored.customOut[0] != null && restored.customOut[0].getItem() == Items.diamond
                && restored.customFluids[0] != null && restored.customFluids[0].amount == 250,
                "Custom encoder draft (items, fluid, mode) survives NBT round-trip");
        ItemStack pat = new ItemStack(ModSAAE.fluidPattern);
        d.write(pat);
        restored.clearCustom();
        boolean loaded = restored.loadCustomFrom(FluidPatternData.read(pat));
        check(loaded && restored.customIn[0] != null && restored.customIn[0].stackSize == 6
                && restored.customFluids[0] != null && restored.customFluids[0].amount == 750,
                "Custom encoder can reload an existing FluidPatternData for editing");

        // OreDict input variant switching + persistence in TileEncoderSA
        ItemStack scTin = com.sc.init.ModItems.ingot.stackOf(com.sc.util.Material.TIN);
        List<ItemStack> tinVars = CoreRecipesSA.oreVariants(scTin);
        boolean oreOk = "ingotTin".equals(CoreRecipesSA.oreKey(scTin)) && tinVars.size() >= 2;
        if (oreOk) {
            ItemStack altTin = tinVars.get(1);
            TileEncoderSA oreEnc = new TileEncoderSA();
            oreEnc.setOrePref("ingotTin", altTin);
            net.minecraft.nbt.NBTTagCompound ot = new net.minecraft.nbt.NBTTagCompound();
            oreEnc.writeToNBT(ot);
            TileEncoderSA oreRestored = new TileEncoderSA();
            oreRestored.readFromNBT(ot);
            boolean prefSaved = oreRestored.orePrefs.containsKey("ingotTin")
                    && oreRestored.orePrefs.get("ingotTin").isItemEqual(altTin);
            // Find any Blast Furnace recipe taking ingotTin (e.g. Nb3Sn)
            boolean substituted = false, recipeFound = false;
            for (MachineRecipe mr : CoreRecipesSA.recipes(MachineType.BLAST_FURNACE)) {
                FluidPatternData baseP = CoreRecipesSA.pattern(mr, 2);
                boolean hasTin = false;
                for (ItemStack inS : baseP.inputs) {
                    if ("ingotTin".equals(CoreRecipesSA.oreKey(inS))) {
                        hasTin = true;
                        break;
                    }
                }
                if (hasTin) {
                    FluidPatternData subP = CoreRecipesSA.pattern(mr, 2, oreRestored.orePrefs);
                    for (ItemStack inS : subP.inputs) {
                        if (inS.isItemEqual(altTin)) {
                            substituted = true;
                        }
                    }
                    recipeFound = CoreRecipesSA.recipeFor(subP) != null;
                    break;
                }
            }
            check(prefSaved && substituted && recipeFound,
                    "Encoder OreDict pref (ingotTin -> alt mod) survives NBT, substitutes recipe input and still resolves recipeFor()");
        } else {
            check(false, "OreDict variants for ingotTin should contain >=2 entries (got=" + tinVars.size() + ")");
        }
    }

    private static void meSmartCable() {
        check(ModSAAE.meSmartCable instanceof com.saae.conduit.ItemMeSmartCableSA
                        && com.sc.conduit.MeConduitBridgeSC.get() instanceof com.saae.conduit.MeConduitImplSA,
                "Improved ME Smart Cable item and MeConduitBridgeSC are registered");
        com.sc.tileentity.TileEntityConduitBundleSC b = new com.sc.tileentity.TileEntityConduitBundleSC();
        boolean all4 = b.addPart(com.sc.conduit.ConduitKind.CABLE, com.sc.energy.CableType.SUPERCONDUCTOR.ordinal())
                && b.addPart(com.sc.conduit.ConduitKind.PIPE, com.sc.util.PipeType.PTFE.ordinal())
                && b.addPart(com.sc.conduit.ConduitKind.TUBE, 0)
                && b.addPart(com.sc.conduit.ConduitKind.ME, 9);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        b.writeToNBT(tag);
        com.sc.tileentity.TileEntityConduitBundleSC back = new com.sc.tileentity.TileEntityConduitBundleSC();
        back.readFromNBT(tag);
        check(all4 && back.has(com.sc.conduit.ConduitKind.CABLE)
                        && back.has(com.sc.conduit.ConduitKind.PIPE)
                        && back.has(com.sc.conduit.ConduitKind.TUBE)
                        && back.has(com.sc.conduit.ConduitKind.ME)
                        && back.getMeColor() == 9,
                "All 4 conduits (power cable + fluid pipe + item tube + ME smart cable) share one bundle and survive NBT");
        ItemStack removed = back.removePart(com.sc.conduit.ConduitKind.ME);
        check(removed != null && removed.getItem() == ModSAAE.meSmartCable && removed.getItemDamage() == 9
                        && !back.has(com.sc.conduit.ConduitKind.ME) && back.has(com.sc.conduit.ConduitKind.CABLE),
                "Removing ME conduit drops matching coloured cable and keeps power cable intact");
        int baseRecipes = 0, dyeRecipes = 0, washRecipes = 0;
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out != null && out.getItem() == ModSAAE.meSmartCable) {
                    if (out.getItemDamage() == com.sc.conduit.MeConduitBridgeSC.COLOR_FLUIX && out.stackSize == 8) {
                        baseRecipes++;
                    } else if (out.getItemDamage() == com.sc.conduit.MeConduitBridgeSC.COLOR_FLUIX && out.stackSize == 1) {
                        washRecipes++;
                    } else if (out.getItemDamage() >= 0 && out.getItemDamage() < 16) {
                        dyeRecipes++;
                    }
                }
            }
        }
        check(baseRecipes >= 1 && dyeRecipes == 32 && washRecipes >= 1,
                "ME Smart Cable base recipe (x8), 32 dye recipes (16x1 + 16x8) and water wash recipe are registered");
    }

    private static void meMultitool() {
        check(ModSAAE.meMultitool instanceof com.saae.item.ItemMeMultitoolSA
                        && ModSAAE.meMultitool instanceof appeng.items.tools.ToolNetworkTool
                        && ModSAAE.meMultitool instanceof appeng.api.implementations.items.IAEWrench,
                "ME Quantum Multitool extends ToolNetworkTool and implements IAEWrench");
        ItemStack stack = new ItemStack(ModSAAE.meMultitool);
        check(com.sc.block.BlockConduitSC.isWrench(stack),
                "Silicon Age BlockConduitSC.isWrench recognizes ME Quantum Multitool");
        check(com.saae.item.ItemMeMultitoolSA.charge(stack, 150000) == com.saae.item.ItemMeMultitoolSA.MAX_CHARGE
                        && com.saae.item.ItemMeMultitoolSA.chargeOf(stack) == com.saae.item.ItemMeMultitoolSA.MAX_CHARGE
                        && com.saae.item.ItemMeMultitoolSA.discharge(stack, 500) == 500
                        && com.saae.item.ItemMeMultitoolSA.chargeOf(stack) == com.saae.item.ItemMeMultitoolSA.MAX_CHARGE - 500,
                "ME Quantum Multitool EU battery charges/discharges cleanly (HV 100000 EU)");
        com.saae.item.ItemMeMultitoolSA.setMode(stack, com.saae.item.ItemMeMultitoolSA.MODE_AE2_NET);
        com.saae.item.ItemMeMultitoolSA.setHideFacades(stack, true);
        Object guiObj = ((appeng.api.implementations.guiobjects.IGuiItem) ModSAAE.meMultitool).getGuiObject(stack, null, 0, 0, 0);
        boolean viewerOk = guiObj instanceof appeng.items.contents.NetworkToolViewer;
        if (viewerOk) {
            net.minecraft.inventory.IInventory v = (net.minecraft.inventory.IInventory) guiObj;
            ItemStack accel = AEApi.instance().definitions().materials().cardSpeed().maybeStack(1).orNull();
            if (accel != null) {
                v.setInventorySlotContents(0, accel.copy());
                v.markDirty();
            }
        }
        check(viewerOk
                        && com.saae.item.ItemMeMultitoolSA.modeOf(stack) == com.saae.item.ItemMeMultitoolSA.MODE_AE2_NET
                        && com.saae.item.ItemMeMultitoolSA.isHideFacades(stack)
                        && com.saae.item.ItemMeMultitoolSA.cardCountOf(stack) == 1,
                "ME Quantum Multitool persists mode, hideFacades and AE2 NetworkToolViewer upgrade cards in NBT");
        boolean foundRecipe = false;
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out != null && out.getItem() == ModSAAE.meMultitool) {
                    foundRecipe = true;
                    break;
                }
            }
        }
        check(foundRecipe, "ME Quantum Multitool mixed AE2+SiliconAge crafting recipe is registered");
    }

    private static void electronicsTools() throws Exception {
        com.sc.tileentity.TileEntityFactoryElecSC basic = new com.sc.tileentity.TileEntityFactoryElecSC();
        com.sc.tileentity.TileEntityFactoryElecAdvSC adv = new com.sc.tileentity.TileEntityFactoryElecAdvSC();
        check(basic.meToolMask(0) == 0x0F
                        && adv.meToolMask(0) == 0x0F
                        && adv.meToolMask(1) == (0x0F | (1 << 4))
                        && adv.meToolMask(2) == (0x0F | (1 << 5))
                        && adv.meToolMask(3) == (0x0F | (1 << 6))
                        && adv.meToolMask(4) == 0x0F
                        && adv.meToolMask(5) == (1 << 6),
                "Electronics plant tool masks match line requirements (base + adv lines 0..5)");
        ItemStack tCu = com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(2, 0);
        ItemStack tAl = com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(2, 1);
        ItemStack tW = com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(2, 2);
        boolean allSamples = tCu != null && tAl != null && tW != null
                && !tCu.isItemEqual(tAl) && !tAl.isItemEqual(tW) && !tCu.isItemEqual(tW);
        for (int col = 0; col < 8; col++) {
            allSamples &= com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(col, 0) != null;
        }
        check(allSamples, "Electronics tool samples exist for columns 0..7 (incl. EUV_MASK) and all 3 sputter targets are distinct");

        ItemStack wire = com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(0, 0);
        ItemStack wire2 = wire.copy();
        ItemStack wire3 = wire.copy();
        boolean emptyBefore = !adv.meHasTool(0, false) && !adv.meHasTool(0, true);
        boolean insActive = adv.meInsertTool(0, false, wire) && wire.stackSize == 0;
        boolean rejectBusyActive = !adv.meInsertTool(0, false, wire2) && wire2.stackSize == 1;
        boolean hasActiveOnly = adv.meHasTool(0, false) && !adv.meHasTool(0, true);
        boolean insSpare = adv.meInsertTool(0, true, wire2) && wire2.stackSize == 0;
        boolean rejectBusySpare = !adv.meInsertTool(0, true, wire3) && wire3.stackSize == 1;
        boolean hasBoth = adv.meHasTool(0, false) && adv.meHasTool(0, true);
        check(emptyBefore && insActive && rejectBusyActive && hasActiveOnly && insSpare && rejectBusySpare && hasBoth,
                "Electronics plant meHasTool/meInsertTool fills both active and spare slots without overwriting");

        com.saae.tile.TileFactoryGatewaySA gw = new com.saae.tile.TileFactoryGatewaySA();
        java.lang.reflect.Field plantField = com.saae.tile.TileFactoryGatewaySA.class.getDeclaredField("plant");
        plantField.setAccessible(true);
        plantField.set(gw, adv);
        gw.cycleSputterTarget();
        gw.cycleSputterTarget();
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        gw.writeToNBT(tag);
        com.saae.tile.TileFactoryGatewaySA gw2 = new com.saae.tile.TileFactoryGatewaySA();
        gw2.readFromNBT(tag);
        int savedTarget = gw2.sputterTarget;
        gw2.cycleSputterTarget();
        net.minecraft.entity.player.InventoryPlayer inv = new net.minecraft.entity.player.InventoryPlayer(null);
        com.saae.gui.ContainerFactoryGatewaySA cont = new com.saae.gui.ContainerFactoryGatewaySA(inv, gw, false);
        boolean clicked = cont.enchantItem(null, com.saae.gui.ContainerFactoryGatewaySA.BTN_TARGET);
        boolean acDefault = gw.autoCraft;
        boolean acClicked = cont.enchantItem(null, com.saae.gui.ContainerFactoryGatewaySA.BTN_AUTOCRAFT);
        net.minecraft.nbt.NBTTagCompound acTag = new net.minecraft.nbt.NBTTagCompound();
        gw.writeToNBT(acTag);
        com.saae.tile.TileFactoryGatewaySA gw3 = new com.saae.tile.TileFactoryGatewaySA();
        gw3.readFromNBT(acTag);
        check(savedTarget == 2 && gw2.sputterTarget == 0 && clicked && gw.sputterTarget == 0 && !gw.canOfferLine(2)
                        && !acDefault && acClicked && gw.autoCraft && gw3.autoCraft,
                "Gateway sputterTarget & autoCraft persist in NBT, toggle via Container buttons, and block unready electronics lines");

        ItemStack blk = com.saae.item.ItemFluidDropSA.blocker("saae.blocker.off", null);
        ItemStack mem = adv.meLineItem(2);
        ItemStack freshWire = com.sc.tileentity.TileEntityFactoryElecSC.meToolSample(0, 0);
        FluidPatternDetails bp = com.saae.tile.TileFactoryGatewaySA.blockedItemOption(mem,
                java.util.Arrays.asList(freshWire, blk));
        FluidPatternData bpd = bp == null ? null : FluidPatternData.read(bp.getPattern());
        check(com.saae.item.ItemFluidDropSA.isBlocker(blk) && !com.saae.item.ItemFluidDropSA.isToken(blk)
                        && com.saae.item.ItemFluidDropSA.fluidOf(blk) == null
                        && bp != null && bpd != null && bpd.isFactoryBlocked() && !bpd.isFactoryItem()
                        && bp.getInputs().length == 2 && bp.getOutputs().length == 1
                        && !gw.pushPattern(bp, null),
                "Blocked electronics pattern carries missing tools/blockers, is recognized as factoryBlocked, and is refused by pushPattern");

        java.lang.reflect.Method varM = com.saae.tile.TileFactoryGatewaySA.class.getDeclaredMethod("variants", int.class);
        varM.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ItemStack> copperVars = (List<ItemStack>) varM.invoke(gw, com.sc.tileentity.TileEntityFactoryElecAdvSC.M_COPPER);
        boolean hasAltCopper = false;
        ItemStack saCopper = adv.sample(com.sc.tileentity.TileEntityFactoryElecAdvSC.M_COPPER);
        for (ItemStack c : copperVars) {
            if (!c.isItemEqual(saCopper)) {
                hasAltCopper = true;
            }
        }
        check(copperVars.size() >= 2 && hasAltCopper,
                "Gateway material variants expand OreDictionary equivalents (e.g. foreign mod ingotCopper, count=" + copperVars.size() + ")");

        // Fluid-only pattern (e.g. CVD Chamber: Trichlorosilane + Hydrogen -> Electronic Silicon)
        List<com.sc.machine.MachineRecipe> cvdRecipes = com.saae.pattern.CoreRecipesSA.recipes(com.sc.machine.MachineType.CVD_CHAMBER);
        FluidPatternData cvdData = null;
        for (com.sc.machine.MachineRecipe r : cvdRecipes) {
            FluidPatternData cand = com.saae.pattern.CoreRecipesSA.pattern(r, 1);
            if (cand != null && cand.inputs.isEmpty() && !cand.fluids.isEmpty()) {
                cvdData = cand;
                break;
            }
        }
        ItemStack cvdPat = new ItemStack(ModSAAE.fluidPattern, 1);
        if (cvdData != null) {
            cvdData.write(cvdPat);
        }
        FluidPatternDetails cvdDet = cvdData == null ? null : new FluidPatternDetails(cvdPat, cvdData);
        TilePatternInterfaceSA piCheck = new TilePatternInterfaceSA();
        boolean beforeFluidOnly = piCheck.hasFluidOnlyPatterns();
        if (cvdData != null) {
            piCheck.setInventorySlotContents(0, cvdPat);
        }
        boolean afterFluidOnly = piCheck.hasFluidOnlyPatterns();
        check(cvdDet != null && cvdDet.getInputs().length == 1
                        && com.saae.item.ItemFluidDropSA.isToken(cvdDet.getInputs()[0].getItemStack())
                        && cvdDet.fluids().size() >= 2 && !beforeFluidOnly && afterFluidOnly,
                "Fluid-only pattern (CVD Chamber) attaches 1 virtual order token for AE2 and enables interface token storage");

        // Chemistry plant solid output slots (e.g. polymer plates / rubber) exposed via meOutputs() & drained via meTakeOutput()
        com.sc.tileentity.TileEntityFactoryChemAdvSC chemAdv = new com.sc.tileentity.TileEntityFactoryChemAdvSC();
        ItemStack chemByprod = new ItemStack(Items.paper, 42);
        chemAdv.setInventorySlotContents(com.sc.tileentity.TileEntityFactorySC.FIRST_OUT, chemByprod.copy());
        int chemFound = 0;
        for (ItemStack out : chemAdv.meOutputs()) {
            if (out != null && out.isItemEqual(chemByprod)) {
                chemFound += out.stackSize;
            }
        }
        int chemTaken = chemAdv.meTakeOutput(chemByprod, 42, true);
        check(chemFound == 42 && chemTaken == 42 && chemAdv.getStackInSlot(com.sc.tileentity.TileEntityFactorySC.FIRST_OUT) == null,
                "Chemistry plant solid output slots (by-products) are visible to gateway meOutputs() and drained cleanly");
    }

    @SuppressWarnings("unchecked")
    private static void fluidCells() {
        appeng.api.storage.ICellRegistry reg = AEApi.instance().registries().cell();
        boolean allHandled = ModSAAE.fluidCellHousing != null && ModSAAE.fluidCellComponent != null && ModSAAE.fluidCell != null;
        for (int i = 0; i < com.saae.cell.FluidCellTierSA.VALUES.length; i++) {
            ItemStack cell = new ItemStack(ModSAAE.fluidCell, 1, i);
            appeng.api.storage.ICellHandler h = reg.getHandler(cell);
            allHandled &= reg.isCellHandled(cell)
                    && h instanceof com.saae.cell.FluidCellHandlerSA
                    && reg.getCellInventory(cell, null, appeng.api.storage.StorageChannel.ITEMS) == null
                    && reg.getCellInventory(cell, null, appeng.api.storage.StorageChannel.FLUIDS) instanceof com.saae.cell.FluidCellInventorySA
                    && h.cellIdleDrain(cell, null) == com.saae.cell.FluidCellTierSA.VALUES[i].idleDrain;
        }
        check(allHandled, "All 6 ME Fluid Storage Cell tiers are registered with AE2 ICellRegistry (FLUIDS only, exact idleDrain)");

        // Test 256K: inject/extract remainder, SIMULATE safety, NBT persistence, ISaveProvider callback, LED status 1/2/3/4
        final int[] saveCalls = {0};
        appeng.api.storage.ISaveProvider saver = new appeng.api.storage.ISaveProvider() {
            @Override
            public void saveChanges(appeng.api.storage.IMEInventory cellInventory) {
                saveCalls[0]++;
            }
        };
        ItemStack c256 = new ItemStack(ModSAAE.fluidCell, 1, 0);
        com.saae.cell.FluidCellInventorySA inv256 = (com.saae.cell.FluidCellInventorySA) reg.getCellInventory(
                c256, saver, appeng.api.storage.StorageChannel.FLUIDS);
        appeng.api.storage.ICellHandler handler = reg.getHandler(c256);
        int stEmpty = handler.getStatusForCell(c256, inv256);
        appeng.api.storage.data.IAEFluidStack waterReq = AEApi.instance().storage().createFluidStack(
                new FluidStack(FluidRegistry.WATER, 1));
        waterReq.setStackSize(600000L);
        appeng.api.storage.data.IAEFluidStack simRem = inv256.injectItems(waterReq.copy(),
                appeng.api.config.Actionable.SIMULATE, null);
        boolean simUntouched = simRem == null && inv256.isEmpty() && saveCalls[0] == 0;
        appeng.api.storage.data.IAEFluidStack modRem = inv256.injectItems(waterReq.copy(),
                appeng.api.config.Actionable.MODULATE, null);
        int stPartial = handler.getStatusForCell(c256, inv256);
        appeng.api.storage.data.IAEFluidStack lavaReq = AEApi.instance().storage().createFluidStack(
                new FluidStack(FluidRegistry.LAVA, 1));
        lavaReq.setStackSize(500000L); // only 424000 free on 1024000 cell
        appeng.api.storage.data.IAEFluidStack overflow = inv256.injectItems(lavaReq.copy(),
                appeng.api.config.Actionable.MODULATE, null);
        int stFull = handler.getStatusForCell(c256, inv256);
        // Reopen from same ItemStack to verify NBT persistence
        com.saae.cell.FluidCellInventorySA reopened = new com.saae.cell.FluidCellInventorySA(c256, null);
        appeng.api.storage.data.IAEFluidStack gotWater = reopened.extractItems(waterReq.copy(),
                appeng.api.config.Actionable.MODULATE, null);
        appeng.api.storage.data.IAEFluidStack gotLava = reopened.extractItems(lavaReq.copy(),
                appeng.api.config.Actionable.MODULATE, null);
        check(stEmpty == 1 && simUntouched && modRem == null && stPartial == 2
                        && overflow != null && overflow.getStackSize() == 76000L && stFull == 4
                        && saveCalls[0] == 2
                        && gotWater != null && gotWater.getStackSize() == 600000L
                        && gotLava != null && gotLava.getStackSize() == 424000L
                        && reopened.isEmpty() && !c256.hasTagCompound(),
                "256K fluid cell: SIMULATE/MODULATE, exact overflow remainder, LED status 1/2/4, NBT round-trip and clean empty tag");

        // Test 256K type limit (16 types -> status 3, 17th rejected)
        ItemStack cTypes = new ItemStack(ModSAAE.fluidCell, 1, 0);
        com.saae.cell.FluidCellInventorySA invTypes = new com.saae.cell.FluidCellInventorySA(cTypes, null);
        int added = 0;
        boolean seventeenthRejected = false;
        for (net.minecraftforge.fluids.Fluid f : FluidRegistry.getRegisteredFluids().values()) {
            if (f == null) {
                continue;
            }
            appeng.api.storage.data.IAEFluidStack fs = AEApi.instance().storage().createFluidStack(new FluidStack(f, 1000));
            if (fs == null) {
                continue;
            }
            appeng.api.storage.data.IAEFluidStack rem = invTypes.injectItems(fs, appeng.api.config.Actionable.MODULATE, null);
            if (added < 16) {
                if (rem == null) {
                    added++;
                }
            } else {
                seventeenthRejected = (rem != null && rem.getStackSize() == 1000L);
                break;
            }
        }
        check(added == 16 && invTypes.getStatus() == 3 && seventeenthRejected,
                "256K fluid cell enforces 16-type cap (LED status 3, 17th fluid rejected)");

        // Test MONO 1M: 1,000,000,000 mB (1M buckets), 1 type, status stays 2 while partial, rejects 2nd type
        ItemStack cMono = new ItemStack(ModSAAE.fluidCell, 1, com.saae.cell.FluidCellTierSA.MONO_1M.meta);
        com.saae.cell.FluidCellInventorySA invMono = new com.saae.cell.FluidCellInventorySA(cMono, null);
        appeng.api.storage.data.IAEFluidStack huge = AEApi.instance().storage().createFluidStack(
                new FluidStack(FluidRegistry.WATER, 1));
        huge.setStackSize(750000000L); // 750,000 buckets
        appeng.api.storage.data.IAEFluidStack remHuge = invMono.injectItems(huge.copy(),
                appeng.api.config.Actionable.MODULATE, null);
        int monoPartial = invMono.getStatus();
        appeng.api.storage.data.IAEFluidStack secondType = AEApi.instance().storage().createFluidStack(
                new FluidStack(FluidRegistry.LAVA, 1000));
        appeng.api.storage.data.IAEFluidStack rejSecond = invMono.injectItems(secondType,
                appeng.api.config.Actionable.MODULATE, null);
        appeng.api.storage.data.IAEFluidStack topOff = AEApi.instance().storage().createFluidStack(
                new FluidStack(FluidRegistry.WATER, 1));
        topOff.setStackSize(300000000L); // 250M fits, 50M left
        appeng.api.storage.data.IAEFluidStack remTopOff = invMono.injectItems(topOff,
                appeng.api.config.Actionable.MODULATE, null);
        com.saae.cell.FluidCellInventorySA monoBack = new com.saae.cell.FluidCellInventorySA(cMono, null);
        check(remHuge == null && monoPartial == 2
                        && rejSecond != null && rejSecond.getStackSize() == 1000L
                        && remTopOff != null && remTopOff.getStackSize() == 50000000L
                        && monoBack.getUsedMb() == 1000000000L && monoBack.getStatus() == 4,
                "MONO 1M fluid cell holds 1,000,000,000 mB (1M buckets) of 1 fluid, rejects 2nd fluid, status 2->4");

        // Test ICellWorkbenchItem formatting (whitelist + Inverter Card blacklist) with bucket, drop and SA tank
        ItemStack cFmt = new ItemStack(ModSAAE.fluidCell, 1, 1);
        com.saae.cell.ItemFluidCellSA cellItem = (com.saae.cell.ItemFluidCellSA) ModSAAE.fluidCell;
        net.minecraft.inventory.IInventory cfg = cellItem.getConfigInventory(cFmt);
        cfg.setInventorySlotContents(0, new ItemStack(Items.water_bucket));
        cfg.setInventorySlotContents(1, com.saae.item.ItemFluidDropSA.of(com.sc.init.ModFluids.oxygen, 1));
        cfg.markDirty();
        com.saae.cell.FluidCellInventorySA invWl = new com.saae.cell.FluidCellInventorySA(cFmt, null);
        boolean wlOk = invWl.isFormatted() && !invWl.isInverted()
                && invWl.validForPass(1) && !invWl.validForPass(2)
                && invWl.allowsFluid(FluidRegistry.WATER)
                && invWl.allowsFluid(com.sc.init.ModFluids.oxygen)
                && !invWl.allowsFluid(FluidRegistry.LAVA)
                && invWl.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(FluidRegistry.LAVA, 1000)),
                        appeng.api.config.Actionable.MODULATE, null) != null;
        ItemStack inverter = AEApi.instance().definitions().materials().cardInverter().maybeStack(1).orNull();
        net.minecraft.inventory.IInventory upg = cellItem.getUpgradesInventory(cFmt);
        if (inverter != null) {
            upg.setInventorySlotContents(0, inverter.copy());
            upg.markDirty();
        }
        com.saae.cell.FluidCellInventorySA invBl = new com.saae.cell.FluidCellInventorySA(cFmt, null);
        boolean blOk = inverter != null && invBl.isFormatted() && invBl.isInverted()
                && !invBl.validForPass(1) && invBl.validForPass(2)
                && !invBl.allowsFluid(FluidRegistry.WATER)
                && invBl.allowsFluid(FluidRegistry.LAVA)
                && invBl.injectItems(AEApi.instance().storage().createFluidStack(new FluidStack(FluidRegistry.LAVA, 1000)),
                        appeng.api.config.Actionable.MODULATE, null) == null;
        check(wlOk && blOk, "Cell Workbench formatting: whitelist (bucket + drop) and Inverter Card blacklist work cleanly");

        // Test crafting recipes (housing + 6 components + 12 cell assembly recipes)
        int housingRec = 0;
        boolean[] compRec = new boolean[6];
        int[] cellRec = new int[6];
        for (Object r : net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList()) {
            if (r instanceof net.minecraft.item.crafting.IRecipe) {
                ItemStack out = ((net.minecraft.item.crafting.IRecipe) r).getRecipeOutput();
                if (out == null) {
                    continue;
                }
                if (out.getItem() == ModSAAE.fluidCellHousing) {
                    housingRec++;
                } else if (out.getItem() == ModSAAE.fluidCellComponent && out.getItemDamage() >= 0 && out.getItemDamage() < 6) {
                    compRec[out.getItemDamage()] = true;
                } else if (out.getItem() == ModSAAE.fluidCell && out.getItemDamage() >= 0 && out.getItemDamage() < 6) {
                    cellRec[out.getItemDamage()]++;
                }
            }
        }
        boolean allRec = housingRec >= 1;
        for (int i = 0; i < 6; i++) {
            allRec &= compRec[i] && cellRec[i] >= 2;
        }
        check(allRec, "Fluid cell recipes registered: housing, all 6 components, and 2 assembly paths (shapeless + shaped) per cell");

        // 0.1.39 checks: Rolling Machine tool requirement (alFoil -> MOLD_PLATE), isOwnOutput recursion guard
        List<com.sc.machine.MachineRecipe> rollRecs = com.saae.pattern.CoreRecipesSA.recipes(com.sc.machine.MachineType.ROLLING_MACHINE);
        FluidPatternData foilPat = null;
        for (com.sc.machine.MachineRecipe r : rollRecs) {
            FluidPatternData cand = com.saae.pattern.CoreRecipesSA.pattern(r, 1);
            if (cand != null && !cand.outputs.isEmpty() && cand.outputs.get(0).getItem() == com.sc.init.ModItems.alFoil) {
                foilPat = cand;
                break;
            }
        }
        List<ItemStack> foilTools = foilPat == null ? java.util.Collections.<ItemStack>emptyList()
                : com.saae.pattern.CoreRecipesSA.toolsFor(foilPat);
        TilePatternInterfaceSA piGuard = new TilePatternInterfaceSA();
        ItemStack fpItem = new ItemStack(ModSAAE.fluidPattern, 1);
        if (foilPat != null) {
            foilPat.write(fpItem);
            piGuard.setInventorySlotContents(0, fpItem);
        }
        boolean ownCheck = false;
        try {
            java.lang.reflect.Method ownM = TilePatternInterfaceSA.class.getDeclaredMethod("isOwnOutput", ItemStack.class);
            ownM.setAccessible(true);
            ownCheck = Boolean.TRUE.equals(ownM.invoke(piGuard, new ItemStack(com.sc.init.ModItems.alFoil)))
                    && Boolean.FALSE.equals(ownM.invoke(piGuard, new ItemStack(Items.diamond)));
        } catch (Throwable t) {
            ownCheck = false;
        }
        check(foilPat != null && foilTools.size() == 1
                        && foilTools.get(0).getItem() instanceof com.sc.item.ItemToolSC
                        && ownCheck && !piGuard.hasActiveTools(),
                "0.1.39 pattern interface guards: alFoil pattern requires MOLD_PLATE tool, isOwnOutput blocks self-recursion");

        // 0.1.40 CraftCheckSA link tracking helper
        final boolean[] linkDone = {false};
        appeng.api.networking.crafting.ICraftingLink fakeLink = new appeng.api.networking.crafting.ICraftingLink() {
            @Override public boolean isCanceled() { return false; }
            @Override public boolean isDone() { return linkDone[0]; }
            @Override public void cancel() {}
            @Override public boolean isStandalone() { return true; }
            @Override public void writeToNBT(net.minecraft.nbt.NBTTagCompound tag) {}
            @Override public String getCraftingID() { return "test"; }
        };
        java.util.Map<String, appeng.api.networking.crafting.ICraftingLink> lm =
                new java.util.HashMap<String, appeng.api.networking.crafting.ICraftingLink>();
        com.saae.util.CraftCheckSA.trackLink(lm, "k1", fakeLink);
        boolean activeBefore = com.saae.util.CraftCheckSA.isLinkActive(lm, "k1");
        linkDone[0] = true;
        boolean activeAfter = com.saae.util.CraftCheckSA.isLinkActive(lm, "k1");
        check(activeBefore && !activeAfter && lm.isEmpty() && !com.saae.util.CraftCheckSA.isInAnyCpu(null, null),
                "0.1.40 CraftCheckSA tracks active ICraftingLink and auto-cleans finished links");

        // 0.1.46 checks: Matter Compressor in CoreRecipesSA (liquid singular matter + capsules) & Bridge gateway NBT
        List<com.sc.machine.MachineRecipe> compRecs = com.saae.pattern.CoreRecipesSA.recipes(com.sc.machine.MachineType.MATTER_COMPRESSOR);
        boolean hasSmClot = false, hasCapsuleRec = false;
        ItemStack capSample = com.sc.tileentity.TileEntityMachineSC.capsuleStack();
        for (com.sc.machine.MachineRecipe r : compRecs) {
            FluidPatternData pd = com.saae.pattern.CoreRecipesSA.pattern(r, 1);
            if (pd != null && !pd.outputs.isEmpty()) {
                if (com.saae.item.ItemFluidDropSA.fluidOf(pd.outputs.get(0)) == com.sc.init.ModFluids.singularMatter
                        && !pd.inputs.isEmpty() && com.sc.item.ItemSingularClotSC.isClot(pd.inputs.get(0))) {
                    hasSmClot = true;
                }
                if (capSample != null && capSample.isItemEqual(pd.outputs.get(0))) {
                    hasCapsuleRec = true;
                }
            }
        }
        com.saae.tile.TileFactoryGatewaySA brGw = new com.saae.tile.TileFactoryGatewaySA();
        brGw.toggleBridgeDrain();
        brGw.toggleBridgeGas(2);
        net.minecraft.nbt.NBTTagCompound brTag = new net.minecraft.nbt.NBTTagCompound();
        brGw.writeToNBT(brTag);
        com.saae.tile.TileFactoryGatewaySA brGw2 = new com.saae.tile.TileFactoryGatewaySA();
        brGw2.readFromNBT(brTag);
        check(com.saae.pattern.CoreRecipesSA.types().contains(com.sc.machine.MachineType.MATTER_COMPRESSOR)
                        && hasSmClot && hasCapsuleRec && brGw2.bridgeDrain && brGw2.bridgeGasMask == (0x3F ^ (1 << 2)),
                "0.1.46 Matter Compressor encoder recipes (liquid SM clot + capsules) & Bridge gateway NBT round-trip");

        // 0.1.47 checks: Matter Compressor auto mode-switch predicates (liquid/capsule need & busy guards)
        FluidPatternData liqData = null, capData = null, nonCompData = null;
        for (com.sc.machine.MachineRecipe r : compRecs) {
            FluidPatternData pd = com.saae.pattern.CoreRecipesSA.pattern(r, 1);
            if (pd == null || pd.outputs.isEmpty()) continue;
            if (liqData == null && com.saae.item.ItemFluidDropSA.fluidOf(pd.outputs.get(0)) == com.sc.init.ModFluids.singularMatter
                    && !pd.inputs.isEmpty() && com.sc.item.ItemSingularClotSC.isClot(pd.inputs.get(0))) {
                liqData = pd;
            }
            if (capData == null && capSample != null && capSample.isItemEqual(pd.outputs.get(0))) {
                capData = pd;
            }
        }
        List<com.sc.machine.MachineRecipe> crushRecs = com.saae.pattern.CoreRecipesSA.recipes(com.sc.machine.MachineType.CRUSHER);
        if (!crushRecs.isEmpty()) {
            nonCompData = com.saae.pattern.CoreRecipesSA.pattern(crushRecs.get(0), 1);
        }
        ItemStack liqPatStack = new ItemStack(ModSAAE.fluidPattern, 1);
        ItemStack capPatStack = new ItemStack(ModSAAE.fluidPattern, 1);
        ItemStack nonCompStack = new ItemStack(ModSAAE.fluidPattern, 1);
        if (liqData != null) liqData.write(liqPatStack);
        if (capData != null) capData.write(capPatStack);
        if (nonCompData != null) nonCompData.write(nonCompStack);
        int needLiq = liqData == null ? 0 : TilePatternInterfaceSA.compressorLiquidNeed(new com.saae.pattern.FluidPatternDetails(liqPatStack, liqData));
        int needCap = capData == null ? 0 : TilePatternInterfaceSA.compressorLiquidNeed(new com.saae.pattern.FluidPatternDetails(capPatStack, capData));
        int needOther = nonCompData == null ? -99 : TilePatternInterfaceSA.compressorLiquidNeed(new com.saae.pattern.FluidPatternDetails(nonCompStack, nonCompData));
        com.sc.tileentity.TileEntityMachineSC comp = new com.sc.tileentity.TileEntityMachineSC();
        comp.setMachineType(com.sc.machine.MachineType.MATTER_COMPRESSOR);
        comp.setPowerOn(false);
        boolean swOff = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        comp.setPowerOn(true);
        boolean swIdle = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        boolean swSideBusy = TilePatternInterfaceSA.canSwitchCompressor(comp, true);
        comp.setMatterForTest(50);
        boolean swMatter = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        comp.setMatterForTest(0);
        if (comp.getOutputTankB() != null && com.sc.init.ModFluids.singularMatter != null) {
            comp.getOutputTankB().fill(new FluidStack(com.sc.init.ModFluids.singularMatter, 100), true);
        }
        boolean swTank = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        if (comp.getOutputTankB() != null) {
            comp.getOutputTankB().drain(1000, true);
        }
        comp.setInventorySlotContents(0, new ItemStack(net.minecraft.init.Blocks.cobblestone, 1));
        boolean swIn = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        comp.setInventorySlotContents(0, null);
        comp.setInventorySlotContents(com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS, capSample == null ? new ItemStack(Items.diamond, 1) : capSample.copy());
        boolean swOut = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        comp.setInventorySlotContents(com.sc.tileentity.TileEntityMachineSC.INPUT_SLOTS, null);
        boolean swClean = TilePatternInterfaceSA.canSwitchCompressor(comp, false);
        check(needLiq == 1 && needCap == -1 && needOther == 0
                        && !swOff && swIdle && !swSideBusy && !swMatter && !swTank && !swIn && !swOut && swClean,
                "0.1.47 Matter Compressor auto mode-switch predicates (liquid/capsule need & busy guards)");

        // 0.1.48 checks: ME Gateway ore filter accepts crushed & purified crushed ores (e.g. crushed lithium -> ingots)
        com.saae.tile.TileFactoryGatewaySA crGw = new com.saae.tile.TileFactoryGatewaySA();
        ItemStack crushedLi = com.sc.init.ModItems.crushedOre.stackOf(com.sc.util.Material.LITHIUM);
        ItemStack purifiedLi = com.sc.init.ModItems.purifiedCrushedOre.stackOf(com.sc.util.Material.LITHIUM);
        boolean addCr = crGw.addOreExample(crushedLi);
        boolean addPur = crGw.addOreExample(purifiedLi);
        boolean refStick = !crGw.addOreExample(new ItemStack(Items.stick));
        boolean refCobble = !crGw.addOreExample(new ItemStack(net.minecraft.init.Blocks.cobblestone));
        List<ItemStack> advCands = com.saae.tile.TileFactoryGatewaySA.oreCandidates(new com.sc.tileentity.TileEntityFactoryAdvSC(), 512);
        boolean hasCrLiCand = false, hasPurLiCand = false;
        for (ItemStack c : advCands) {
            if (c != null && c.isItemEqual(crushedLi)) hasCrLiCand = true;
            if (c != null && c.isItemEqual(purifiedLi)) hasPurLiCand = true;
        }
        check(addCr && addPur && refStick && refCobble && hasCrLiCand && hasPurLiCand,
                "0.1.48 ME Gateway ore list accepts crushed/purified ores (lithium) and exposes them in oreCandidates");
    }

    private static void insertion() {
        InventoryBasic inv = new InventoryBasic("t", false, 3);
        ItemStack coal = new ItemStack(Items.coal, 100);
        check(TilePatternInterfaceSAProbe.hasSlot(inv, coal), "an empty inventory has room");
        TilePatternInterfaceSAProbe.insert(inv, coal);
        check(coal.stackSize == 0 && inv.getStackInSlot(0).stackSize == 64 && inv.getStackInSlot(1).stackSize == 36,
                "100 coal go into an inventory as 64 + 36");
        inv.setInventorySlotContents(2, new ItemStack(Items.diamond, 64));
        ItemStack more = new ItemStack(Items.coal, 40);
        TilePatternInterfaceSAProbe.insert(inv, more);
        check(more.stackSize == 12 && inv.getStackInSlot(1).stackSize == 64, "what does not fit stays in the buffer (12 of 40)");
    }

    /** Access to the interface's package-private helpers. */
    static final class TilePatternInterfaceSAProbe extends TilePatternInterfaceSA {
        static boolean hasSlot(InventoryBasic inv, ItemStack s) {
            return hasSlotFor(inv, ForgeDirection.UP, s);
        }

        static void insert(InventoryBasic inv, ItemStack s) {
            TilePatternInterfaceSA.insert(inv, ForgeDirection.UP, s);
        }
    }
}
