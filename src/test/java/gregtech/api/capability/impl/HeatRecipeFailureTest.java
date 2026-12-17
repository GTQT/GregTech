package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IHeatable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.HeatMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatRecipeFailureTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarkerRegistry() {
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
    static void restoreMarkerRegistry() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void heatMultiblockLogicPreservesTemperatureAndHeatSemanticsNeverLowPower() {
        StubHeatController controller = new StubHeatController();
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(controller);
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getPowerFailureCode());

        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(TemperatureProperty.getInstance(), 1800);
        Recipe hotRecipe = RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props);

        controller.temperature = 1200;
        assertFalse(logic.checkRecipe(hotRecipe));
        assertEquals(RecipeFailureCode.LOW_TEMPERATURE, logic.getRecipeFailure().getCode());
        assertEquals(Collections.singletonList("1800"), logic.getRecipeFailure().getArgs());
        assertEquals("温度过低，配方需求至少 1800K 温度", logic.getWhyFailed());

        boolean prevReset = ConfigHolder.machines.resetRecipeOnPowerLoss;
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        try {
            logic.recipeHeat = 64;
            logic.progressTime = 1;
            logic.maxProgressTime = 20;
            controller.heatStored = 10L;
            logic.updateRecipeProgress();
            assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
            assertEquals(Collections.singletonList("64"), logic.getRecipeFailure().getArgs());

            controller.heatStored = 200L;
            logic.updateRecipeProgress();
            assertTrue(logic.getRecipeFailure().isNone());
            assertEquals(2, logic.progressTime);
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prevReset;
        }
    }

    private static final class StubHeatController extends HeatMultiblockController {

        int temperature = 300;
        long heatStored = 0L;

        StubHeatController() { super(new ResourceLocation("gregtech", "unit_test_heat_multi"), null); }

        @Override public int getTemperature() { return temperature; }
        @Override public long getHeatStored() { return heatStored; }
        @Override public long getHeatCapacity() { return 10000L; }
        @Override public void changeHeat(long amount) { heatStored += amount; }
        @Override public List<IHeatable> getHeatHatch() { return Collections.emptyList(); }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
