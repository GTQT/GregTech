package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IAccelerateMultiblock;
import gregtech.api.capability.IHeatingCoil;
import gregtech.api.capability.IOverclockMultiblock;
import gregtech.api.capability.IParallelMultiblock;
import gregtech.api.capability.IThreadMultiblock;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.metatileentity.multiblock.RecipeMapPrimitiveMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class GcymAndPrimitiveRecipeLogicTest {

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

    @Test
    void gcymLogicReadsParallelThreadCrossAndAccelerateCapabilities() {
        GcymFullController ctrl = new GcymFullController();
        GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(ctrl, true);
        assertEquals(8, logic.getParallelLimit());
        assertEquals(4, logic.getThreadLimit());
        assertTrue(logic.isCrossRecipeParallelEnabled());
        assertFalse(logic.shouldParallelMultiplyPower());
        assertEquals(0.25D, logic.getOverclockingDurationFactor());
        OCResult result = new OCResult();
        result.init(128L, 10);
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(5, result.duration());
        ctrl.accel = 0.01f;
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(1, result.duration());
    }

    @Test
    void gcymLogicFallsBackToDefaultsWhenDisabledOrPlainController() {
        boolean prevTiered = ConfigHolder.globalMultiblocks.enableTieredCasings;
        ConfigHolder.globalMultiblocks.enableTieredCasings = false;
        try {
            PlainGcymController plain = new PlainGcymController();
            GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(plain);
            assertEquals(1, logic.getParallelLimit());
            assertEquals(1, logic.getThreadLimit());
            assertFalse(logic.isCrossRecipeParallelEnabled());
            assertEquals(0L, logic.getMaxVoltage());
        } finally {
            ConfigHolder.globalMultiblocks.enableTieredCasings = prevTiered;
        }
    }

    @Test
    void gcymHeatCoilLogicValidatesOneArgAndTwoArgConstructors() {
        PlainGcymController plain = new PlainGcymController();
        assertThrows(IllegalArgumentException.class, () -> new GCYMHeatCoilRecipeLogic(plain));
        assertThrows(IllegalArgumentException.class, () -> new GCYMHeatCoilRecipeLogic(plain, true));
        GcymFullController coil = new GcymFullController();
        GCYMHeatCoilRecipeLogic logic = new GCYMHeatCoilRecipeLogic(coil);
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        storage.store(TemperatureProperty.getInstance(), 1800);
        OCParams params = new OCParams();
        params.initialize(100L, 100, 1);
        logic.modifyOverclockPre(params, storage);
        assertTrue(params.eut() < 100L);
        OCResult result = new OCResult();
        logic.runOverclockingLogic(params, result, storage, 512L);
        assertTrue(result.duration() < 100);
    }

    @Test
    void primitiveRecipeLogicExposesAllOverridesWithoutChangingMaxVoltage() {
        StubPrimitiveController ctrl = new StubPrimitiveController();
        PrimitiveRecipeLogic logic = new PrimitiveRecipeLogic(ctrl, null);
        assertEquals(Integer.MAX_VALUE, logic.getEnergyInputPerSecond());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyStored());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyCapacity());
        assertTrue(logic.drawEnergy(100L, false));
        assertTrue(logic.hasEnoughPower(100L, 20));
        assertEquals(GTValues.LV, logic.getMaxVoltage());
        assertEquals(GTValues.V[GTValues.LV], logic.getMaximumOverclockVoltage());
        OCParams params = new OCParams();
        params.initialize(16L, 40, 1);
        OCResult result = new OCResult();
        logic.runOverclockingLogic(params, result, new RecipePropertyStorageImpl(), 32L);
        assertEquals(1L, params.eut());
    }

    private static final class PlainGcymController extends RecipeMapMultiblockController {
        PlainGcymController() { super(new ResourceLocation("gregtech", "unit_test_gcym_plain"), null); }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class GcymFullController extends RecipeMapMultiblockController
            implements IParallelMultiblock, IThreadMultiblock, IOverclockMultiblock, IAccelerateMultiblock,
            IHeatingCoil {
        float accel = 0.5f;
        GcymFullController() { super(new ResourceLocation("gregtech", "unit_test_gcym_full"), null); }
        @Override public boolean isParallel() { return true; }
        @Override public int getParallel() { return 8; }
        @Override public void setParallel(int parallelAmount) {}
        @Override public int getMaxParallel() { return 8; }
        @Override public boolean isCrossParallel() { return true; }
        @Override public boolean isThread() { return true; }
        @Override public int getThread() { return 4; }
        @Override public void setThread(int threadAmount) {}
        @Override public int getMaxThread() { return 4; }
        @Override public boolean isOverclock() { return true; }
        @Override public int getOverclockDurationDivisor() { return 4; }
        @Override public boolean isAccelerate() { return true; }
        @Override public float getAccelerateMultiplier(int tier) { return accel; }
        @Override public int getCurrentTemperature() { return 3600; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class StubPrimitiveController extends RecipeMapPrimitiveMultiblockController {
        StubPrimitiveController() { super(new ResourceLocation("gregtech", "unit_test_primitive"), null); }
        @Override protected void initializeAbilities() {}
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
