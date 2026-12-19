package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static gregtech.common.metatileentities.multi.electric.AssemblyLineHelper.ORDER_MISMATCH;
import static gregtech.common.metatileentities.multi.electric.AssemblyLineHelper.ORDER_MISSING_INPUT;
import static gregtech.common.metatileentities.multi.electric.AssemblyLineHelper.ORDER_NOT_ENOUGH_SLOTS;
import static gregtech.common.metatileentities.multi.electric.AssemblyLineHelper.ORDER_OK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class AssemblyLineHelperTest {

    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    static void initFluids() {
        water = RecipeUnitTestFixtures.testFluid("assembly_line_helper_water");
        lava = RecipeUnitTestFixtures.testFluid("assembly_line_helper_lava");
    }

    @Test
    void checkOrderedItemsMatchesAndSkipsEmptyOrZeroSlotHandlers() {
        List<GTRecipeInput> inputs = Arrays.asList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)),
                new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 1)));
        IItemHandler zeroSlot = mock(IItemHandler.class);
        when(zeroSlot.getSlots()).thenReturn(0);
        when(zeroSlot.getStackInSlot(0)).thenThrow(new AssertionError("must not read slot 0"));
        IItemHandler empty = itemHandler(ItemStack.EMPTY);
        IItemHandler iron = itemHandler(new ItemStack(Items.IRON_INGOT, 4));
        IItemHandler gold = itemHandler(new ItemStack(Items.GOLD_INGOT, 2));

        assertEquals(ORDER_OK, AssemblyLineHelper.checkOrderedItems(Collections.emptyList(), Collections.emptyList()));
        assertEquals(ORDER_OK, AssemblyLineHelper.checkOrderedItems(inputs, Arrays.asList(zeroSlot, empty, iron, gold)));
        assertEquals(ORDER_OK, AssemblyLineHelper.checkOrderedItems(inputs, Arrays.asList(iron, gold)));
    }

    @Test
    void checkOrderedItemsReportsNotEnoughSlotsMissingAndMismatch() {
        List<GTRecipeInput> inputs = Arrays.asList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)),
                new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 1)));
        IItemHandler zeroSlot = mock(IItemHandler.class);
        when(zeroSlot.getSlots()).thenReturn(0);
        IItemHandler empty = itemHandler(ItemStack.EMPTY);
        IItemHandler iron = itemHandler(new ItemStack(Items.IRON_INGOT, 1));
        IItemHandler diamond = itemHandler(new ItemStack(Items.DIAMOND, 1));

        assertEquals(ORDER_NOT_ENOUGH_SLOTS,
                AssemblyLineHelper.checkOrderedItems(inputs, Collections.singletonList(iron)));
        assertEquals(ORDER_MISSING_INPUT,
                AssemblyLineHelper.checkOrderedItems(inputs, Arrays.asList(iron, empty)));
        assertEquals(ORDER_MISSING_INPUT,
                AssemblyLineHelper.checkOrderedItems(inputs, Arrays.asList(zeroSlot, empty)));
        assertEquals(ORDER_MISMATCH,
                AssemblyLineHelper.checkOrderedItems(inputs, Arrays.asList(iron, diamond)));
    }

    @Test
    void checkOrderedFluidsEnforcesTankCountPresenceAndOrder() {
        List<GTRecipeInput> inputs = Arrays.asList(
                new GTRecipeFluidInput(new FluidStack(water, 100)),
                new GTRecipeFluidInput(new FluidStack(lava, 50)));
        IFluidTank waterTank = fluidTank(new FluidStack(water, 100));
        IFluidTank lavaTank = fluidTank(new FluidStack(lava, 50));
        IFluidTank nullTank = fluidTank(null);

        assertEquals(ORDER_OK, AssemblyLineHelper.checkOrderedFluids(Collections.emptyList(), Collections.emptyList()));
        assertEquals(ORDER_OK, AssemblyLineHelper.checkOrderedFluids(inputs, Arrays.asList(waterTank, lavaTank)));
        assertEquals(ORDER_OK,
                AssemblyLineHelper.checkOrderedFluids(inputs, Arrays.asList(waterTank, lavaTank, nullTank)));
        assertEquals(ORDER_NOT_ENOUGH_SLOTS,
                AssemblyLineHelper.checkOrderedFluids(inputs, Collections.singletonList(waterTank)));
        assertEquals(ORDER_MISMATCH, AssemblyLineHelper.checkOrderedFluids(inputs, Arrays.asList(lavaTank, waterTank)));
        assertEquals(ORDER_MISMATCH, AssemblyLineHelper.checkOrderedFluids(inputs, Arrays.asList(waterTank, nullTank)));
    }

    @Test
    void isRecipeAvailableChecksCreativeAndResearchHatches() {
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 16);
        IDataAccessHatch emptyHatch = mock(IDataAccessHatch.class);
        IDataAccessHatch matchingHatch = mock(IDataAccessHatch.class);
        when(matchingHatch.isRecipeAvailable(recipe)).thenReturn(true);
        IDataAccessHatch creativeHatch = mock(IDataAccessHatch.class);
        when(creativeHatch.isCreative()).thenReturn(true);

        assertFalse(AssemblyLineHelper.isRecipeAvailable(Collections.emptyList(), recipe));
        assertFalse(AssemblyLineHelper.isRecipeAvailable(Collections.singletonList(emptyHatch), recipe));
        assertTrue(AssemblyLineHelper.isRecipeAvailable(Collections.singletonList(creativeHatch), recipe));
        assertTrue(AssemblyLineHelper.isRecipeAvailable(Arrays.asList(emptyHatch, matchingHatch), recipe));
        assertTrue(AssemblyLineHelper.isRecipeAvailable(Arrays.asList(emptyHatch, creativeHatch), recipe));
    }

    @Test
    void beamTimeAndBeamCountHandleBoundariesAndInvalidInputs() {
        assertEquals(25, AssemblyLineHelper.computeBeamTime(100, 4));
        assertEquals(1, AssemblyLineHelper.computeBeamTime(3, 4));
        assertEquals(1, AssemblyLineHelper.computeBeamTime(0, 4));
        assertEquals(1, AssemblyLineHelper.computeBeamTime(-10, 2));
        assertEquals(10, AssemblyLineHelper.computeBeamTime(10, 0));
        assertEquals(10, AssemblyLineHelper.computeBeamTime(10, -2));
        assertEquals(0, AssemblyLineHelper.computeBeamCount(10, 5, 0));
        assertEquals(0, AssemblyLineHelper.computeBeamCount(10, 5, -3));
        assertEquals(1, AssemblyLineHelper.computeBeamCount(-5, 25, 4));
        assertEquals(1, AssemblyLineHelper.computeBeamCount(0, 25, 4));
        assertEquals(1, AssemblyLineHelper.computeBeamCount(24, 25, 4));
        assertEquals(2, AssemblyLineHelper.computeBeamCount(25, 25, 4));
        assertEquals(4, AssemblyLineHelper.computeBeamCount(75, 25, 4));
        assertEquals(4, AssemblyLineHelper.computeBeamCount(500, 25, 4));
        assertEquals(3, AssemblyLineHelper.computeBeamCount(2, 0, 5));
        assertEquals(3, AssemblyLineHelper.computeBeamCount(2, -1, 5));
    }

    private static IItemHandler itemHandler(ItemStack stack) {
        IItemHandler handler = mock(IItemHandler.class);
        when(handler.getSlots()).thenReturn(1);
        when(handler.getStackInSlot(0)).thenReturn(stack);
        return handler;
    }

    private static IFluidTank fluidTank(FluidStack stack) {
        IFluidTank tank = mock(IFluidTank.class);
        when(tank.getFluid()).thenReturn(stack);
        return tank;
    }
}
