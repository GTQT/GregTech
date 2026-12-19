package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IAccelerateMultiblock;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IOverclockMultiblock;
import gregtech.api.capability.IParallelMultiblock;
import gregtech.api.capability.IThreadMultiblock;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class GCYMMultiblockRecipeLogicEdgeTest {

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

    private static IEnergyContainer hvEnergy() {
        IEnergyContainer energy = Mockito.mock(IEnergyContainer.class);
        when(energy.getInputVoltage()).thenReturn(GTValues.V[GTValues.HV]);
        return energy;
    }

    @Test
    void disabledParallelThreadAndCrossParallelReturnDefaults() {
        ToggleController ctrl = new ToggleController(hvEnergy());
        GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(ctrl);
        ctrl.parallel = false;
        ctrl.crossParallel = true;
        ctrl.thread = false;
        assertEquals(1, logic.getParallelLimit());
        assertEquals(1, logic.getThreadLimit());
        assertFalse(logic.isCrossRecipeParallelEnabled());
        ctrl.parallel = true;
        ctrl.crossParallel = false;
        assertFalse(logic.isCrossRecipeParallelEnabled());
    }

    @Test
    void overclockFactorAndAccelerateFallbackWhenUnsetOrNonReducing() {
        ToggleController ctrl = new ToggleController(hvEnergy());
        GCYMMultiblockRecipeLogic std = new GCYMMultiblockRecipeLogic(ctrl);
        GCYMMultiblockRecipeLogic perfect = new GCYMMultiblockRecipeLogic(ctrl, true);
        ctrl.divisor = 0;
        assertEquals(0.5D, std.getOverclockingDurationFactor());
        assertEquals(0.25D, perfect.getOverclockingDurationFactor());
        ctrl.divisor = -2;
        assertEquals(0.5D, std.getOverclockingDurationFactor());
        OCResult result = new OCResult();
        result.init(128L, 10);
        ctrl.accel = 1.0f;
        std.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(10, result.duration());
        ctrl.accel = 1.5f;
        std.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(10, result.duration());
    }

    @Test
    void plainControllerUsesSuperOverclockAndAccelerateDefaults() {
        PlainController plain = new PlainController(hvEnergy());
        GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(plain);
        GCYMMultiblockRecipeLogic perfect = new GCYMMultiblockRecipeLogic(plain, true);
        assertEquals(0.5D, logic.getOverclockingDurationFactor());
        assertEquals(0.25D, perfect.getOverclockingDurationFactor());
        OCResult result = new OCResult();
        result.init(128L, 10);
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(10, result.duration());
    }

    private static final class PlainController extends RecipeMapMultiblockController {
        final IEnergyContainer energy;
        PlainController(IEnergyContainer energy) {
            super(new ResourceLocation("gregtech", "unit_test_gcym_edge_plain"), null);
            this.energy = energy;
        }
        @Override public IEnergyContainer getEnergyContainer() { return energy; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class ToggleController extends RecipeMapMultiblockController
            implements IParallelMultiblock, IThreadMultiblock, IOverclockMultiblock, IAccelerateMultiblock {
        final IEnergyContainer energy;
        boolean parallel, crossParallel, thread;
        int divisor;
        float accel = 1.0f;
        ToggleController(IEnergyContainer energy) {
            super(new ResourceLocation("gregtech", "unit_test_gcym_edge_toggle"), null);
            this.energy = energy;
        }
        @Override public IEnergyContainer getEnergyContainer() { return energy; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean isParallel() { return parallel; }
        @Override public int getParallel() { return 8; }
        @Override public void setParallel(int p) {}
        @Override public int getMaxParallel() { return 8; }
        @Override public boolean isCrossParallel() { return crossParallel; }
        @Override public boolean isThread() { return thread; }
        @Override public int getThread() { return 4; }
        @Override public void setThread(int t) {}
        @Override public int getMaxThread() { return 4; }
        @Override public boolean isOverclock() { return true; }
        @Override public int getOverclockDurationDivisor() { return divisor; }
        @Override public boolean isAccelerate() { return true; }
        @Override public float getAccelerateMultiplier(int tier) { return accel; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
