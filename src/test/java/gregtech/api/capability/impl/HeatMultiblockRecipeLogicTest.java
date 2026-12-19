package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IHeatable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.HeatMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.HeatProperty;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatMultiblockRecipeLogicTest {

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
    void calculateBonusCountClampsHighTemperaturesToValidVoltageTier() {
        StubHeatController ctrl = new StubHeatController();
        ctrl.formed = true;
        IHeatable hatch = Mockito.mock(IHeatable.class);
        ctrl.hatches = Collections.singletonList(hatch);
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        when(hatch.getTemperature()).thenReturn(300);
        assertEquals(0, logic.calculateBousCount());
        assertEquals(GTValues.V[0], logic.getMaxVoltage());
        when(hatch.getTemperature()).thenReturn(673);
        assertEquals(1, logic.calculateBousCount());
        assertEquals(GTValues.V[1], logic.getMaximumOverclockVoltage());
        when(hatch.getTemperature()).thenReturn(5000);
        assertEquals(GTValues.V.length - 1, logic.calculateBousCount());
        assertEquals(GTValues.V[GTValues.V.length - 1], logic.getMaxVoltage());
    }

    @Test
    void checkRecipeDoesNotMutateRecipeTemperatureWhenRejected() {
        StubHeatController ctrl = new StubHeatController();
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        logic.recipeTemperature = 500;
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(TemperatureProperty.getInstance(), 1800);
        Recipe hot = RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props);
        ctrl.temperature = 1000;
        assertFalse(logic.checkRecipe(hot));
        assertEquals(500, logic.recipeTemperature);
        assertEquals(RecipeFailureCode.LOW_TEMPERATURE, logic.getRecipeFailure().getCode());
    }

    @Test
    void setupRecipeClampsHugeEutAndUsesHeatPropertyWhenEutIsZero() {
        StubHeatController ctrl = new StubHeatController();
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        logic.setAllowOverclocking(false);
        Recipe huge = RecipeUnitTestFixtures.recipe(20, GTValues.V[GTValues.MAX]);
        logic.calculateOverclock(huge);
        logic.setupRecipe(huge);
        assertEquals(Integer.MAX_VALUE, logic.recipeHeat);
        assertEquals(Integer.MAX_VALUE, logic.getInfoProviderEUt());

        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(HeatProperty.getInstance(), 42);
        props.store(TemperatureProperty.getInstance(), 900);
        Recipe heatOnly = RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 0, props);
        logic.calculateOverclock(heatOnly);
        logic.setupRecipe(heatOnly);
        assertEquals(42, logic.recipeHeat);
        assertEquals(900, logic.recipeTemperature);
    }

    @Test
    void drawHeatHandlesOverflowAndModifyOverclockPostReadsStorageAndClamps() {
        StubHeatController ctrl = new StubHeatController();
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        ctrl.heatStored = 100L;
        assertTrue(logic.drawHeat(40L, true));
        assertEquals(100L, ctrl.heatStored);
        assertTrue(logic.drawHeat(40L, false));
        assertEquals(60L, ctrl.heatStored);
        assertFalse(logic.drawHeat(Long.MIN_VALUE, false));
        assertFalse(logic.drawHeat(61L, false));

        IHeatable hotHatch = Mockito.mock(IHeatable.class);
        when(hotHatch.getTemperature()).thenReturn(5000);
        ctrl.formed = true;
        ctrl.hatches = Collections.singletonList(hotHatch);
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        storage.store(TemperatureProperty.getInstance(), 500);
        OCResult result = new OCResult();
        result.init(16L, 2);
        logic.modifyOverclockPost(result, storage);
        assertEquals(1, result.duration());
    }

    @Test
    void temperatureAndSpoofedEnergyAndNbtAndCompleteRecipeWork() {
        StubHeatController ctrl = new StubHeatController();
        IHeatable hatch = Mockito.mock(IHeatable.class);
        when(hatch.getTemperature()).thenReturn(850);
        ctrl.hatches = Collections.singletonList(hatch);
        ctrl.formed = true;
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        assertEquals(850, logic.getTemperature());
        ctrl.formed = false;
        assertEquals(293, logic.getTemperature());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyStored());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyCapacity());
        assertEquals(Integer.MAX_VALUE, logic.getEnergyInputPerSecond());
        assertTrue(logic.drawEnergy(10L, false));
        logic.recipeHeat = 30;
        logic.recipeTemperature = 700;
        NBTTagCompound tag = logic.serializeNBT();
        logic.completeRecipe();
        assertEquals(0, logic.recipeHeat); assertEquals(0, logic.recipeTemperature);
        logic.deserializeNBT(tag);
        assertEquals(30, logic.recipeHeat); assertEquals(700, logic.recipeTemperature);
        logic.invalidate();
        assertEquals(0, logic.recipeHeat); assertEquals(0, logic.recipeTemperature);
        OCParams params = new OCParams();
        params.initialize(64L, 20, 0);
        logic.runOverclockingLogic(params, new OCResult(), new RecipePropertyStorageImpl(), 32L);
        assertEquals(1L, params.eut());
    }

    private static final class StubHeatController extends HeatMultiblockController {
        int temperature = 300;
        long heatStored;
        boolean formed;
        List<IHeatable> hatches = Collections.emptyList();
        StubHeatController() { super(new ResourceLocation("gregtech", "unit_test_heat_logic"), null); }
        @Override public boolean isStructureFormed() { return formed; }
        @Override public int getTemperature() { return temperature; }
        @Override public long getHeatStored() { return heatStored; }
        @Override public long getHeatCapacity() { return 10000L; }
        @Override public void changeHeat(long amount) { heatStored += amount; }
        @Override public List<IHeatable> getHeatHatch() { return hatches; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
