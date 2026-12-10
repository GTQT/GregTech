package gregtech.common.metatileentities.workbench;

import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.ShapedOreRecipe;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.function.UnaryOperator;

import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.NS;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.assertSlotFluid;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.concrete;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.createConcreteRecipe;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.lava;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.lockedWaterTank;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.machineItemBlock;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.multiTankWith;
import static gregtech.common.metatileentities.workbench.AutoWorkbenchFluidReplaceTest.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AutoWorkbenchMixedMultiTankTest {

    private static Fluid oil;
    private static Fluid gas;

    @BeforeAll
    static void setUpClass() {
        AutoWorkbenchFluidReplaceTest.setUpClass();
        oil = RecipeUnitTestFixtures.testFluid("awb_qmt_oil");
        gas = RecipeUnitTestFixtures.testFluid("awb_qmt_gas");
    }

    @AfterAll
    static void tearDownClass() {
        AutoWorkbenchFluidReplaceTest.tearDownClass();
    }

    private static ItemStack fourFluidTank() {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        IFluidHandlerItem cap = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(cap);
        cap.fill(new FluidStack(water, 1_000), true);
        cap.fill(new FluidStack(lava, 1_000), true);
        cap.fill(new FluidStack(oil, 1_000), true);
        cap.fill(new FluidStack(gas, 1_000), true);
        return stack;
    }

    @Test
    void modeZeroAcceptsFillsAndCraftsMixedMultiTankWithFreeSlot() {
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation(NS, "concrete_sticks"),
                new ItemStack(Items.STICK, 4), "FC",
                'F', multiTankWith(concrete, 1_000, null, 0), 'C', new ItemStack(Items.CLAY_BALL));
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, multiTankWith(concrete, 1_000, null, 0));
        template.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        Ingredient[] slotIngs = AutoWorkbenchLogic.mapModeZeroIngredients(recipe, template);
        ItemStack mixed = multiTankWith(water, 1_000, lava, 1_000);
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(mixed, template, slotIngs));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(fourFluidTank(), template, slotIngs));

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, mixed);
        bench.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        FluidTank tank = new FluidTank(4_000);
        tank.fill(new FluidStack(concrete, 4_000), true);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, recipe, template);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, recipe, template);
        assertEquals(3_000, tank.getFluidAmount());
        assertSlotFluid(bench.getStackInSlot(0), 2, concrete, 1_000);

        ItemStack[] grid = { ItemStack.EMPTY, template.getStackInSlot(1), null, null, null, null, null, null, null };
        ItemStack crafted = AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, grid, slotIngs, recipe, null, ItemStack.EMPTY, UnaryOperator.identity());
        assertEquals(4, crafted.getCount());
        assertSlotFluid(bench.getStackInSlot(AutoWorkbenchLogic.OUTPUT_SLOT_OFFSET), 0, water, 1_000);
        assertSlotFluid(bench.getStackInSlot(AutoWorkbenchLogic.OUTPUT_SLOT_OFFSET), 1, lava, 1_000);
        assertSlotFluid(bench.getStackInSlot(AutoWorkbenchLogic.OUTPUT_SLOT_OFFSET), 2, null, 0);
    }

    @Test
    void craftingChainSolverReusesMixedMultiTankOnlyInNonClearingGtFluidRecipes() {
        ItemStack concreteSample = multiTankWith(concrete, 1_000, null, 0);
        IRecipe shapedFluid = new GTShapedOreRecipe(false, new ResourceLocation(NS, "solver_shaped"),
                new ItemStack(Items.STICK, 4), "FC", 'F', concreteSample, 'C', new ItemStack(Items.CLAY_BALL));
        IRecipe shapelessFluid = new GTShapelessOreRecipe(false, new ResourceLocation(NS, "solver_shapeless"),
                new ItemStack(Items.STICK, 4), concreteSample, new ItemStack(Items.CLAY_BALL));
        IRecipe clearingShaped = new GTShapedOreRecipe(true, new ResourceLocation(NS, "solver_clearing"),
                new ItemStack(Items.STICK, 4), "FC", 'F', concreteSample, 'C', new ItemStack(Items.CLAY_BALL));
        FluidReplaceRecipe replaceRecipe = createConcreteRecipe();
        IRecipe nonGtShaped = new ShapedOreRecipe(new ResourceLocation(NS, "solver_forge"),
                new ItemStack(Items.STICK, 4), "FC", 'F', concreteSample, 'C', new ItemStack(Items.CLAY_BALL));

        ItemStack mixedConcrete = multiTankWith(water, 1_000, concrete, 2_000);
        ItemStack mixedNoConcrete = multiTankWith(water, 1_000, lava, 1_000);
        ItemStack singleWater = multiTankWith(water, 1_000, null, 0);

        assertTrue(CraftingChainSolver.isReusableIngredient(shapedFluid, mixedConcrete));
        assertTrue(CraftingChainSolver.isReusableIngredient(shapelessFluid, mixedConcrete));
        assertFalse(CraftingChainSolver.isReusableIngredient(shapedFluid, mixedNoConcrete));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShaped, mixedConcrete));
        assertFalse(CraftingChainSolver.isReusableIngredient(replaceRecipe, mixedConcrete));
        assertFalse(CraftingChainSolver.isReusableIngredient(nonGtShaped, mixedConcrete));
        assertTrue(CraftingChainSolver.isReusableIngredient(nonGtShaped, singleWater));
    }

    @Test
    void modeZeroFluidReplaceRejectsLavaMultiTankAndFillsEmptyMultiTank() {
        FluidReplaceRecipe recipe = createConcreteRecipe();
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, multiTankWith(water, 1_000, null, 0));
        template.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        Ingredient[] slotIngs = AutoWorkbenchLogic.mapModeZeroIngredients(recipe, template);
        ItemStackHandler emptyTemplate = new ItemStackHandler(9);
        ItemStack lavaTank = multiTankWith(lava, 1_000, null, 0);
        ItemStack emptyTank = multiTankWith(null, 0, null, 0);

        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(lavaTank, template, slotIngs, recipe));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(multiTankWith(water, 1_000, lava, 1_000), template, slotIngs, recipe));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(lockedWaterTank(), template, slotIngs, recipe));
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(emptyTank, emptyTemplate, slotIngs, recipe));
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(multiTankWith(water, 500, null, 0), emptyTemplate, slotIngs, recipe));
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(Items.CLAY_BALL), emptyTemplate, slotIngs, recipe));

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, lavaTank);
        FluidTank tank = new FluidTank(4_000);
        tank.fill(new FluidStack(water, 4_000), true);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, recipe, template);
        assertEquals(4_000, tank.getFluidAmount());
        bench.setStackInSlot(1, emptyTank);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, recipe, template);
        assertEquals(3_000, tank.getFluidAmount());
        assertSlotFluid(bench.getStackInSlot(0), 0, lava, 1_000);
        assertSlotFluid(bench.getStackInSlot(0), 1, null, 0);
        assertSlotFluid(bench.getStackInSlot(1), 0, water, 1_000);
    }

    @Test
    void craftingChainSolverConsumesContainersInClearingAndFluidReplaceRecipes() {
        ItemStack waterSample = multiTankWith(water, 1_000, null, 0);
        ItemStack waterBucket = new ItemStack(Items.WATER_BUCKET);
        Item toolItem = new Item();
        toolItem.setContainerItem(toolItem);
        ItemStack tool = new ItemStack(toolItem);
        FluidReplaceRecipe replace = createConcreteRecipe();
        FluidReplaceRecipe clearingReplace = new FluidReplaceRecipe(true, new ResourceLocation(NS, "clear_replace"),
                multiTankWith(concrete, 1_000, null, 0), "FC", 'F', waterSample, 'C', new ItemStack(Items.CLAY_BALL));
        IRecipe clearingShaped = new GTShapedOreRecipe(true, new ResourceLocation(NS, "clear_shaped"),
                new ItemStack(Items.STICK, 4), "FC", 'F', waterSample, 'C', new ItemStack(Items.CLAY_BALL));
        IRecipe clearingShapeless = new GTShapelessOreRecipe(true, new ResourceLocation(NS, "clear_shapeless"),
                new ItemStack(Items.STICK, 4), waterSample, new ItemStack(Items.CLAY_BALL));
        IRecipe normalShaped = new GTShapedOreRecipe(false, new ResourceLocation(NS, "norm_shaped"),
                new ItemStack(Items.STICK, 4), "FC", 'F', waterSample, 'C', new ItemStack(Items.CLAY_BALL));
        IRecipe normalShapeless = new GTShapelessOreRecipe(false, new ResourceLocation(NS, "norm_shapeless"),
                new ItemStack(Items.STICK, 4), waterSample, new ItemStack(Items.CLAY_BALL));

        assertFalse(CraftingChainSolver.isReusableIngredient(replace, waterBucket));
        assertFalse(CraftingChainSolver.isReusableIngredient(replace, waterSample));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingReplace, tool));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShaped, waterBucket));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShaped, waterSample));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShaped, tool));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShapeless, waterBucket));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShapeless, waterSample));
        assertFalse(CraftingChainSolver.isReusableIngredient(clearingShapeless, tool));
        assertTrue(CraftingChainSolver.isReusableIngredient(normalShaped, waterBucket));
        assertTrue(CraftingChainSolver.isReusableIngredient(normalShapeless, waterSample));
        assertTrue(CraftingChainSolver.isReusableIngredient(replace, tool));
    }
}
