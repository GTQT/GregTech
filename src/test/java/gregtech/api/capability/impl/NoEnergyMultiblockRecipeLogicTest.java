package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.NoEnergyMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static gregtech.api.capability.impl.NoEnergyMultiblockRecipeLogic.VIRTUAL_POWER_BUDGET;
import static gregtech.api.capability.impl.NoEnergyMultiblockRecipeLogic.recipeVoltageLimit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class NoEnergyMultiblockRecipeLogicTest {

    private static MarkerMaterialRegistry prevRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
    }

    private static Recipe recipe(Item item, long eut) {
        return RecipeUnitTestFixtures.recipe(Collections.singletonList(new GTRecipeItemInput(new ItemStack(item))),
                20, eut, new RecipePropertyStorageImpl());
    }

    @Test
    void virtualBudgetAllowsTwoParallelOperationsInOneSlot() {
        CrossRecipeParallelScheduler scheduler = new CrossRecipeParallelScheduler(2);
        scheduler.setTotalPowerBudget(VIRTUAL_POWER_BUDGET);
        Recipe recipe = recipe(Items.STICK, GTValues.V[GTValues.ULV]);
        assertTrue(scheduler.canAcceptMoreRecipes());
        assertTrue(scheduler.getRemainingPowerBudget() >= 2 * recipe.getEUt());
        RecipeSlot slot = scheduler.acquireSlot();
        assertNotNull(slot);
        slot.startRecipe(recipe, recipe.getDuration(), 2 * recipe.getEUt(),
                Collections.emptyList(), Collections.emptyList(), 2);
        scheduler.tickSlots(new ItemStackHandler(1), new FluidTankList(false), (eu, simulate) -> true, false, false);
        assertEquals(2, scheduler.getRunningParallelCount());
        assertEquals(2, slot.getProgressTime());
        assertFalse(scheduler.canAcceptMoreRecipes());
    }

    @Test
    void aggregateBudgetDoesNotRaiseTheVoltageOfIndividualRecipes() {
        RecipeMap<?> map = RecipeMaps.SAWMILL_RECIPES;
        long ulv = GTValues.V[GTValues.ULV];
        ItemStackHandler inputs = new ItemStackHandler(2);
        inputs.setStackInSlot(0, new ItemStack(Items.APPLE));
        inputs.setStackInSlot(1, new ItemStack(Items.STICK));
        FluidTankList fluids = new FluidTankList(false);
        Recipe high = recipe(Items.APPLE, ulv + 1);
        Recipe low = recipe(Items.STICK, ulv);
        try {
            assertTrue(map.compileRecipe(high));
            assertTrue(map.compileRecipe(low));
            assertSame(high, map.findRecipe(recipeVoltageLimit(VIRTUAL_POWER_BUDGET, GTValues.V[GTValues.LV]),
                    inputs, fluids));
            assertSame(low, map.findRecipe(recipeVoltageLimit(VIRTUAL_POWER_BUDGET, ulv), inputs, fluids));
            assertNull(map.findRecipe(recipeVoltageLimit(ulv - 1, ulv), inputs, fluids));
        } finally {
            map.removeRecipe(high);
            map.removeRecipe(low);
        }
    }

    @Test
    void noEnergyLogicExposesVirtualBudgetVoltageAndCheckRecipeBounds() {
        StubNoEnergyController ctrl = new StubNoEnergyController();
        NoEnergyMultiblockRecipeLogic logic = new NoEnergyMultiblockRecipeLogic(ctrl);
        assertEquals(Integer.MAX_VALUE, logic.getEnergyInputPerSecond());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyStored());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyCapacity());
        assertEquals(VIRTUAL_POWER_BUDGET, logic.getMaxParallelVoltage());
        assertEquals(VIRTUAL_POWER_BUDGET, logic.getTotalPowerBudget());
        assertTrue(logic.drawEnergy(100L, false));
        assertEquals(GTValues.V[GTValues.ULV], logic.getMaxVoltage());
        assertEquals(GTValues.V[GTValues.LV], logic.getMaximumOverclockVoltage());
        assertEquals(0L, logic.getInfoProviderEUt());
        Recipe tooHigh = recipe(Items.APPLE, GTValues.V[GTValues.ULV] + 1);
        assertFalse(logic.checkRecipe(tooHigh, new ItemStackHandler(1), new FluidTankList(false)));
        OCParams params = new OCParams();
        params.initialize(8L, 20, 1);
        logic.runOverclockingLogic(params, new OCResult(), new RecipePropertyStorageImpl(), GTValues.V[GTValues.LV]);
        assertEquals(1L, params.eut());
    }

    @Test
    void findRecipeClampsVoltageAndCheckRecipeEvaluatesAllBranches() {
        StubNoEnergyController ctrl = new StubNoEnergyController();
        NoEnergyMultiblockRecipeLogic logic = new NoEnergyMultiblockRecipeLogic(ctrl);
        RecipeMap<?> map = RecipeMaps.SAWMILL_RECIPES;
        long ulv = GTValues.V[GTValues.ULV];
        ItemStackHandler inputs = new ItemStackHandler(2);
        inputs.setStackInSlot(0, new ItemStack(Items.APPLE));
        inputs.setStackInSlot(1, new ItemStack(Items.STICK));
        FluidTankList fluids = new FluidTankList(false);
        Recipe high = recipe(Items.APPLE, ulv + 1);
        Recipe low = recipe(Items.STICK, ulv);
        try {
            assertTrue(map.compileRecipe(high));
            assertTrue(map.compileRecipe(low));
            assertSame(low, logic.findRecipe(map, VIRTUAL_POWER_BUDGET, inputs, fluids));
            assertNull(logic.findRecipe(map, ulv - 1, inputs, fluids));
            assertFalse(logic.checkRecipe(high, inputs, fluids));
            ctrl.allowCheck = false;
            assertFalse(logic.checkRecipe(low, inputs, fluids));
            ctrl.allowCheck = true;
            assertTrue(logic.checkRecipe(low, inputs, fluids));
        } finally {
            map.removeRecipe(high);
            map.removeRecipe(low);
        }
    }

    private static final class StubNoEnergyController extends NoEnergyMultiblockController {
        boolean allowCheck = true;
        StubNoEnergyController() { super(new ResourceLocation("gregtech", "unit_test_no_energy"), null); }
        @Override public boolean checkRecipe(@NotNull Recipe recipe, boolean consumeIfSuccess) { return allowCheck; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
