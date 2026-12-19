package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicSearchMutantTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void trySearchNewRecipeClearsFailureChecksPreviousAndHandlesConditionFallback() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("arl_srch_prev");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1)).outputs(new ItemStack(Items.GOLD_INGOT, 1)).duration(20).EUt(16).buildAndRegister();
        Recipe r = map.getRecipeList().iterator().next();
        StubLogic logic = new StubLogic(new StubMte(), mockEnergy(512L), map);
        logic.stored = logic.capacity = 10_000L;
        assertFalse(logic.checkPreviousRecipe());
        logic.inputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        logic.previousRecipe = r;
        assertTrue(logic.checkPreviousRecipe());
        logic.allowStart = false;
        logic.setRecipeFailure(RecipeFailureCode.LOW_POWER);
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());
        logic.allowStart = true;
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        assertEquals(20, logic.getMaxProgress());
        assertEquals(3, logic.inputs.getStackInSlot(0).getCount());
    }

    @Test
    void prepareRecipeAppliesDiscountsParallelLimitAndRejectsFailingCondition() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("arl_srch_prep");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1)).outputs(new ItemStack(Items.GOLD_INGOT, 1)).duration(20).EUt(100).buildAndRegister();
        Recipe r = map.getRecipeList().iterator().next();
        StubLogic logic = new StubLogic(new StubMte(), mockEnergy(512L), map);
        logic.stored = logic.capacity = 10_000L;
        logic.inputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        logic.setEUDiscount(0.5D);
        logic.setSpeedBonus(0.5D);
        logic.setParallelLimit(4);
        logic.setParallelRecipesPerformed(9);
        logic.allowStart = false;
        assertFalse(logic.prepareRecipe(r));
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());
        logic.allowStart = true;
        assertTrue(logic.prepareRecipe(r));
        assertEquals(200L, logic.getRecipeEUt());
        assertEquals(10, logic.getMaxProgress());
        assertEquals(4, logic.getParallelRecipesPerformed());
        assertEquals(4, logic.singleTotalOperations);
        logic.setParallelLimit(1);
        logic.setParallelRecipesPerformed(9);
        assertTrue(logic.prepareRecipe(r));
        assertEquals(0, logic.getParallelRecipesPerformed());
    }

    @Test
    void setupAndConsumeInputsRunsPostOcNotifiesInputAndGuardsPowerAndConsume() {
        StubMte mte = new StubMte();
        RecipeMap<SimpleRecipeBuilder> map = testMap("arl_srch_setup");
        Recipe r = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList());
        StubLogic logic = new StubLogic(mte, mockEnergy(512L), map);
        logic.inputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        logic.stored = 0L;
        logic.capacity = 10_000L;
        assertNull(logic.setupAndConsumeRecipeInputs(r, logic.inputs, logic.fluids));
        assertEquals(1, logic.postOcCalls);
        assertEquals(0L, logic.getOcResult().eut());
        logic.stored = 10_000L;
        logic.consumeOk = false;
        assertNull(logic.setupAndConsumeRecipeInputs(r, logic.inputs, logic.fluids));
        assertEquals(RecipeFailureCode.INPUT_CHANGED, logic.getRecipeFailure().getCode());
        logic.consumeOk = true;
        assertNotNull(logic.setupAndConsumeRecipeInputs(r, logic.inputs, logic.fluids));
        assertEquals(1, mte.notifiedCount);
    }

    private static IEnergyContainer mockEnergy(long v) {
        IEnergyContainer c = Mockito.mock(IEnergyContainer.class);
        Mockito.when(c.getInputVoltage()).thenReturn(v);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 1, 1);
    }

    private static final class StubMte extends MetaTileEntity {
        int notifiedCount;
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_srch_mte")); }
        @Override public void addNotifiedInput(Object input) { notifiedCount++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final IEnergyContainer container;
        final ItemStackHandler inputs = new ItemStackHandler(2), outputs = new ItemStackHandler(1);
        final FluidTankList fluids = new FluidTankList(false);
        long stored, capacity;
        boolean allowStart = true, consumeOk = true;
        int postOcCalls;
        StubLogic(StubMte mte, IEnergyContainer c, RecipeMap<?> map) { super(mte, map); this.container = c; }
        @Override protected boolean canStartConditions(@NotNull Recipe r, @NotNull IItemHandlerModifiable i, @NotNull IMultipleTankHandler f) { return allowStart; }
        @Override protected boolean consumeSingleRecipeInputs(@NotNull Recipe r, @NotNull IItemHandlerModifiable i, @NotNull IMultipleTankHandler f) { return consumeOk && super.consumeSingleRecipeInputs(r, i, f); }
        @Override protected void modifyOverclockPost(@NotNull OCResult r, @NotNull RecipePropertyStorage s) { postOcCalls++; }
        @Override protected IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return stored; }
        @Override protected long getEnergyCapacity() { return capacity; }
        @Override protected IItemHandlerModifiable getInputInventory() { return inputs; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
