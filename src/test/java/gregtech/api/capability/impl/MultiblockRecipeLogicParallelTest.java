package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicParallelTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void getTotalPowerBudgetSaturatesSingleContainerAndList() {
        IEnergyContainer single = Mockito.mock(IEnergyContainer.class);
        Mockito.when(single.getInputVoltage()).thenReturn(Long.MAX_VALUE / 2L);
        Mockito.when(single.getInputAmperage()).thenReturn(4L);
        StubController controller = new StubController(testMap("mrl_parallel_budget"));
        StubLogic logic = new StubLogic(controller, single);

        assertEquals(Long.MAX_VALUE, logic.getTotalPowerBudget());

        EnergyContainerList list = new EnergyContainerList(Collections.singletonList(single));
        StubLogic listLogic = new StubLogic(controller, list);
        assertEquals(Long.MAX_VALUE, listLogic.getTotalPowerBudget());
    }

    @Test
    void allocateSlotParallelReturnsNullWhenParallelBudgetIsZero() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_parallel_zero_budget");
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList());
        ItemStackHandler input = new ItemStackHandler(1);
        input.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16));
        StubLogic logic = new StubLogic(new StubController(map), Mockito.mock(IEnergyContainer.class));

        assertNull(logic.allocateSlotParallel(
                new RecipeSlot(0), recipe, map, input, new FluidTankList(false), 1000L, 0, 0));
    }

    @Test
    void multiplyOutputsCopiesStacksAndRejectsOverflowOrNonPositive() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("mrl_mult_water"), 100);
        ItemStack item = new ItemStack(Items.IRON_INGOT, 2);
        List<ItemStack> items = Arrays.asList(item);
        List<FluidStack> fluids = Arrays.asList(water);
        StubLogic logic = new StubLogic(new StubController(testMap("mrl_parallel_mult")),
                Mockito.mock(IEnergyContainer.class));

        logic.multiplyOutputs(items, fluids, 3);
        assertEquals(2, item.getCount());
        assertEquals(100, water.amount);
        assertEquals(6, items.get(0).getCount());
        assertEquals(300, fluids.get(0).amount);

        ItemStack afterFirst = items.get(0);
        logic.multiplyOutputs(items, fluids, 1);
        assertSame(afterFirst, items.get(0));
        assertThrows(IllegalArgumentException.class, () -> logic.multiplyOutputs(items, fluids, 0));
        items.get(0).setCount(Integer.MAX_VALUE / 2 + 1);
        assertThrows(ArithmeticException.class, () -> logic.multiplyOutputs(items, fluids, 2));
    }

    @Test
    void consumeMultipliedInputsRejectsNonPositiveAndChecksIntOverflow() {
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE))),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        ItemStackHandler input = new ItemStackHandler(1);
        FluidTankList fluids = new FluidTankList(false);

        assertFalse(MultiblockRecipeLogic.consumeMultipliedInputs(recipe, input, fluids, 0));
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {

        StubController(RecipeMap<?> map) {
            super(new ResourceLocation("gregtech", "unit_test_mrl_par_ctrl"), map);
        }

        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {

        private final IEnergyContainer container;
        private final ItemStackHandler outputItems = new ItemStackHandler(2);
        private final FluidTankList emptyFluids = new FluidTankList(false);

        StubLogic(RecipeMapMultiblockController controller, IEnergyContainer container) {
            super(controller);
            this.container = container;
        }

        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputItems; }
        @Override protected IMultipleTankHandler getOutputTank() { return emptyFluids; }
    }
}
