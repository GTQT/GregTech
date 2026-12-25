package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IHeatingCoil;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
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
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(HeadlessMteTestExtension.class)
class FuelAndCoilRecipeLogicTest {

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
    void recipeLogicEnergyExposesSupplierAndRunsSubTickOverclock() {
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        when(container.getInputVoltage()).thenReturn(128L);
        StubMte mte = new StubMte();
        RecipeLogicEnergy logic = new RecipeLogicEnergy(mte, null, () -> container);
        assertSame(container, logic.getEnergyContainer());
        assertEquals(128L, logic.getMaximumOverclockVoltage());
        OCParams params = new OCParams();
        params.initialize(32L, 40, 1);
        OCResult result = new OCResult();
        logic.runOverclockingLogic(params, result, new RecipePropertyStorageImpl(), 128L);
        assertEquals(128L, result.eut());
        assertEquals(20, result.duration());
    }

    @Test
    void fuelRecipeLogicOverridesAndCompletesProgress() {
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        when(container.getInputVoltage()).thenReturn(128L);
        FuelRecipeLogic logic = new FuelRecipeLogic(new StubMte(), null, () -> container);
        assertEquals(ParallelLogicType.CROSS_RECIPE, logic.getParallelLogicType());
        assertFalse(logic.consumesEnergy());
        assertTrue(logic.hasEnoughPower(1000L, 100));
        assertEquals(Integer.MAX_VALUE, logic.getParallelLimit());
        assertFalse(logic.isAllowOverclocking());
        logic.progressTime = 2;
        logic.maxProgressTime = 2;
        logic.canRecipeProgress = true;
        logic.recipeEUt = 0L;
        logic.updateRecipeProgress();
        assertEquals(0, logic.progressTime);
        OCParams params = new OCParams();
        params.initialize(32L, 40, 1);
        OCResult result = new OCResult();
        logic.runOverclockingLogic(params, result, new RecipePropertyStorageImpl(), 128L);
        assertEquals(20, result.duration());
    }

    @Test
    void fuelRecipeLogicProgressGuardsPausedFullContainerAndIncompleteTick() {
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        when(container.getInputVoltage()).thenReturn(128L);
        when(container.getEnergyStored()).thenReturn(100L);
        when(container.getEnergyCapacity()).thenReturn(100L);
        FuelRecipeLogic logic = new FuelRecipeLogic(new StubMte(), null, () -> container);
        logic.progressTime = 1;
        logic.maxProgressTime = 2;
        logic.recipeEUt = 32L;
        logic.canRecipeProgress = false;
        logic.updateRecipeProgress();
        assertEquals(1, logic.progressTime);
        logic.canRecipeProgress = true;
        logic.updateRecipeProgress();
        assertEquals(1, logic.progressTime);
        verify(container, never()).changeEnergy(anyLong());
        when(container.getEnergyStored()).thenReturn(0L);
        logic.updateRecipeProgress();
        assertEquals(2, logic.progressTime);
        verify(container).changeEnergy(32L);
    }

    @Test
    void heatingCoilRecipeLogicRejectsNonCoilAndAppliesDiscountAndOc() {
        RecipeMapMultiblockController plain = new PlainController();
        assertThrows(IllegalArgumentException.class, () -> new HeatingCoilRecipeLogic(plain));
        CoilController coil = new CoilController(3600);
        HeatingCoilRecipeLogic logic = new HeatingCoilRecipeLogic(coil);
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
    void coilLogicSwitchesBetweenSubTickAndStandardOverclocking() {
        HeatingCoilRecipeLogic logic = new HeatingCoilRecipeLogic(new CoilController(3600));
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        storage.store(TemperatureProperty.getInstance(), 1800);
        OCParams params = new OCParams();
        params.initialize(100L, 4, 5);
        OCResult subTick = new OCResult();
        logic.runOverclockingLogic(params, subTick, storage, 1_000_000L);
        assertTrue(logic.isSubTickOverclockingEnabled());
        assertTrue(subTick.parallel() > 1);
        logic.setSubTickOverclockingEnabled(false);
        OCResult standard = new OCResult();
        logic.runOverclockingLogic(params, standard, storage, 1_000_000L);
        assertEquals(0, standard.parallel());
        assertEquals(subTick.eut(), standard.eut());
        assertEquals(1, standard.duration());
    }

    private static final class StubMte extends MetaTileEntity {
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_fuel_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class PlainController extends RecipeMapMultiblockController {
        PlainController() { super(new ResourceLocation("gregtech", "unit_test_plain_ctrl"), null); }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class CoilController extends RecipeMapMultiblockController implements IHeatingCoil {
        final int temp;
        CoilController(int temp) {
            super(new ResourceLocation("gregtech", "unit_test_coil_ctrl"), null);
            this.temp = temp;
        }
        @Override public int getCurrentTemperature() { return temp; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
