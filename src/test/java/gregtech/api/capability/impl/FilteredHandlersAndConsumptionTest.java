package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleNotifiableHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.items.itemhandlers.FilteredExportItemHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.util.GTQTUtility;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class FilteredHandlersAndConsumptionTest {

    private static Fluid fluidA;
    private static Fluid fluidB;
    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("filtered_unit_fluid_a");
        fluidB = RecipeUnitTestFixtures.testFluid("filtered_unit_fluid_b");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static Recipe ironRecipe(int amount) {
        return RecipeUnitTestFixtures.recipe(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, amount))),
                20, 30, new RecipePropertyStorageImpl());
    }

    @Test
    void filteredExportItemHandlerFiltersInsertOnlyAndForwardsNotifiers() {
        IItemHandlerModifiable delegate = Mockito.mock(IItemHandlerModifiable.class,
                withSettings().extraInterfaces(INotifiableHandler.class));
        ItemFilterContainer filter = Mockito.mock(ItemFilterContainer.class);
        ItemStack allowed = new ItemStack(Items.IRON_INGOT, 4);
        ItemStack rejected = new ItemStack(Items.GOLD_INGOT, 4);
        when(filter.test(allowed)).thenReturn(true);
        when(filter.test(rejected)).thenReturn(false);
        when(delegate.insertItem(0, allowed, false)).thenReturn(ItemStack.EMPTY);
        when(delegate.extractItem(0, 2, false)).thenReturn(new ItemStack(Items.GOLD_INGOT, 2));

        FilteredExportItemHandler handler = new FilteredExportItemHandler(delegate, filter);
        assertSame(rejected, handler.insertItem(0, rejected, false));
        assertTrue(handler.insertItem(0, allowed, false).isEmpty());
        assertEquals(2, handler.extractItem(0, 2, false).getCount());
        assertEquals(1, handler.getBackingNotifiers().size());
        assertSame(delegate, handler.getBackingNotifiers().iterator().next());

        IItemHandlerModifiable multi = Mockito.mock(IItemHandlerModifiable.class,
                withSettings().extraInterfaces(IMultipleNotifiableHandler.class));
        INotifiableHandler child = Mockito.mock(INotifiableHandler.class);
        when(((IMultipleNotifiableHandler) multi).getBackingNotifiers())
                .thenReturn(Collections.singletonList(child));
        FilteredExportItemHandler multiWrapper = new FilteredExportItemHandler(multi, filter);
        assertSame(child, multiWrapper.getBackingNotifiers().iterator().next());
    }

    @Test
    void notifiableFilteredFluidHandlerHandlesNullNotifiersAndEnforcesFilter() {
        NotifiableFilteredFluidHandler tank = new NotifiableFilteredFluidHandler(1000, null, false);
        tank.addNotifiableMetaTileEntity(null);
        tank.removeNotifiableMetaTileEntity(null);

        tank.setFilter(fluid -> fluid != null && fluid.getFluid() == fluidA);
        assertEquals(0, tank.fill(new FluidStack(fluidB, 400), true));
        assertEquals(400, tank.fill(new FluidStack(fluidA, 400), true));
        FluidStack drained = tank.drain(150, true);
        assertNotNull(drained);
        assertEquals(150, drained.amount);
        assertEquals(250, tank.getFluidAmount());
    }

    @Test
    void tankAndItemHandlerListsCacheViewsAndMergeSingleFastPath() {
        FluidTankList tankList = new FluidTankList(false, new FluidTank(1000));
        assertSame(tankList.getFluidTanks(), tankList.getFluidTanks());
        assertSame(tankList, GTQTUtility.mergeTankHandlers(Collections.singletonList(tankList), false));

        IItemHandlerModifiable bus = Mockito.mock(IItemHandlerModifiable.class,
                withSettings().extraInterfaces(INotifiableHandler.class));
        ItemHandlerList itemList = new ItemHandlerList(Collections.singletonList(bus));
        assertSame(itemList.getBackingHandlers(), itemList.getBackingHandlers());
        assertSame(itemList.getBackingNotifiers(), itemList.getBackingNotifiers());
    }

    @Test
    void consumeMultipliedInputsFailsFastOnShortExtraction() {
        Recipe recipe = ironRecipe(2);
        IItemHandlerModifiable brokenBus = Mockito.mock(IItemHandlerModifiable.class);
        when(brokenBus.getSlots()).thenReturn(1);
        when(brokenBus.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 6));
        when(brokenBus.extractItem(eq(0), eq(6), eq(false))).thenReturn(new ItemStack(Items.IRON_INGOT, 2));
        IMultipleTankHandler emptyFluids = new FluidTankList(false);

        assertThrows(IllegalStateException.class,
                () -> MultiblockRecipeLogic.consumeMultipliedInputs(recipe, brokenBus, emptyFluids, 3));
    }

    @Test
    void consumeMultipliedInputsValidatesBeforeExtractingAndConsumesExactAmount() {
        Recipe recipe = ironRecipe(2);
        IMultipleTankHandler emptyFluids = new FluidTankList(false);

        ItemStackHandler shortBus = new ItemStackHandler(1);
        shortBus.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        assertFalse(MultiblockRecipeLogic.consumeMultipliedInputs(recipe, shortBus, emptyFluids, 3));
        assertEquals(4, shortBus.getStackInSlot(0).getCount());

        ItemStackHandler enoughBus = new ItemStackHandler(1);
        enoughBus.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 7));
        assertTrue(MultiblockRecipeLogic.consumeMultipliedInputs(recipe, enoughBus, emptyFluids, 3));
        assertEquals(1, enoughBus.getStackInSlot(0).getCount());
    }
}
