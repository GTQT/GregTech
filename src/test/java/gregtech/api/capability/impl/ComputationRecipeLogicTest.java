package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IOpticalComputationReceiver;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.ComputationProperty;
import gregtech.api.recipes.properties.impl.TotalComputationProperty;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static gregtech.api.capability.impl.ComputationRecipeLogic.ComputationType.SPORADIC;
import static gregtech.api.capability.impl.ComputationRecipeLogic.ComputationType.STEADY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class ComputationRecipeLogicTest {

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

    private static IOpticalComputationProvider provider(int available) {
        IOpticalComputationProvider mock = Mockito.mock(IOpticalComputationProvider.class);
        when(mock.requestCWUt(anyInt(), anyBoolean())).thenAnswer(inv -> Math.min(available, inv.getArgument(0)));
        return mock;
    }

    @Test
    void constructorRejectsNonReceiverAndExposesProviderOnValidController() {
        RecipeMapMultiblockController bad = new NonReceiverController();
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new ComputationRecipeLogic(bad, STEADY));
        assertTrue(ex.getMessage().contains("IOpticalComputationReceiver"));
        IOpticalComputationProvider prov = provider(16);
        StubCompController ok = new StubCompController(prov);
        ComputationRecipeLogic logic = new ComputationRecipeLogic(ok, STEADY);
        assertEquals(prov, logic.getComputationProvider());
        assertEquals(0, logic.getRecipeCWUt());
    }

    @Test
    void checkRecipeEnforcesComputationAndReportsChineseFailure() {
        StubCompController ctrl = new StubCompController(provider(4));
        TestableCompLogic logic = new TestableCompLogic(ctrl, STEADY);
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(ComputationProperty.getInstance(), 8);
        Recipe recipe = RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props);
        assertFalse(logic.checkRecipe(recipe));
        assertEquals("算力不足", logic.getWhyFailed());
        ctrl.provider = provider(8);
        assertTrue(logic.checkRecipe(recipe));
        Recipe plain = RecipeUnitTestFixtures.recipe(20, 16);
        assertTrue(logic.checkRecipe(plain));
    }

    @Test
    void totalComputationProgressSaturatesAndClearsEnergyShortageWithoutOverflow() {
        StubCompController ctrl = new StubCompController(provider(10));
        TestableCompLogic logic = new TestableCompLogic(ctrl, STEADY);
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(ComputationProperty.getInstance(), 4);
        props.store(TotalComputationProperty.getInstance(), 1);
        logic.setupRecipe(RecipeUnitTestFixtures.recipe(Collections.emptyList(), Integer.MAX_VALUE, 16, props));
        logic.maxProgressTime = Integer.MAX_VALUE;
        logic.progressTime = Integer.MAX_VALUE - 3;
        logic.hasNotEnoughEnergy = true;
        logic.energyIn = Long.MAX_VALUE;
        logic.recipeEUt = Long.MAX_VALUE / 2;
        logic.updateRecipeProgress();
        assertEquals(Integer.MAX_VALUE, logic.progressTime);
        assertEquals(10, logic.getCurrentDrawnCWUt());
        assertFalse(logic.shouldShowDuration());
        assertTrue(logic.hasNotEnoughEnergy);
    }

    @Test
    void steadyVsSporadicAndInvalidateAndNbtClearStaleFields() {
        boolean prevReset = ConfigHolder.machines.resetRecipeOnPowerLoss;
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        try {
            StubCompController ctrl = new StubCompController(provider(2));
            TestableCompLogic steady = new TestableCompLogic(ctrl, STEADY);
            RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
            props.store(ComputationProperty.getInstance(), 4);
            steady.setupRecipe(RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props));
            steady.maxProgressTime = 20;
            steady.progressTime = 5;
            steady.updateRecipeProgress();
            assertTrue(steady.isHasNotEnoughComputation());
            assertEquals(1, steady.progressTime);
            NBTTagCompound activeTag = steady.serializeNBT();
            steady.invalidate();
            assertEquals(0, steady.getRecipeCWUt());
            assertTrue(steady.shouldShowDuration());
            assertFalse(steady.isHasNotEnoughComputation());
            steady.deserializeNBT(activeTag);
            assertEquals(4, steady.getRecipeCWUt());
            activeTag.setInteger("Progress", 0);
            steady.deserializeNBT(activeTag);
            assertEquals(0, steady.getRecipeCWUt());
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prevReset;
        }
    }

    @Test
    void sporadicModeHoldsProgressWhenComputationIsInsufficient() {
        StubCompController ctrl = new StubCompController(provider(1));
        TestableCompLogic sporadic = new TestableCompLogic(ctrl, SPORADIC);
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(ComputationProperty.getInstance(), 4);
        sporadic.setupRecipe(RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props));
        sporadic.maxProgressTime = 20;
        sporadic.progressTime = 5;
        sporadic.updateRecipeProgress();
        assertTrue(sporadic.isHasNotEnoughComputation());
        assertEquals(5, sporadic.progressTime);
        ctrl.provider = provider(4);
        sporadic.updateRecipeProgress();
        assertFalse(sporadic.isHasNotEnoughComputation());
        assertEquals(6, sporadic.progressTime);
        assertEquals(4, sporadic.getCurrentDrawnCWUt());
    }

    private static final class NonReceiverController extends RecipeMapMultiblockController {
        NonReceiverController() { super(new ResourceLocation("gregtech", "unit_test_non_rx"), null); }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class StubCompController extends RecipeMapMultiblockController
            implements IOpticalComputationReceiver {
        IOpticalComputationProvider provider;
        StubCompController(IOpticalComputationProvider provider) {
            super(new ResourceLocation("gregtech", "unit_test_comp_ctrl"), null);
            this.provider = provider;
        }
        @Override public IOpticalComputationProvider getComputationProvider() { return provider; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class TestableCompLogic extends ComputationRecipeLogic {
        long energyIn = 1000L;
        TestableCompLogic(RecipeMapMultiblockController ctrl, ComputationType type) { super(ctrl, type); }
        @Override protected boolean drawEnergy(long eut, boolean simulate) { return true; }
        @Override protected long getEnergyInputPerSecond() { return energyIn; }
    }
}
