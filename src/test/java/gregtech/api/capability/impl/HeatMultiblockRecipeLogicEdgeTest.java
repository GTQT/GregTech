package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IHeatable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.HeatMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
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
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatMultiblockRecipeLogicEdgeTest {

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
    void onlyAnActualOverclockLocksTheMvThresholdAboveTheRecipeMinimum() {
        StubHeatCtrl ctrl = new StubHeatCtrl();
        ctrl.formed = true;
        ctrl.temperature = 946;
        ctrl.heatStored = 100;
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(TemperatureProperty.getInstance(), 773);
        Recipe recipe = RecipeUnitTestFixtures.recipe(Collections.singletonList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT))), 100, 1, props);
        ItemStackHandler inputs = new ItemStackHandler(1);
        inputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        logic.setAllowOverclocking(true);
        assertTrue(logic.prepareRecipe(recipe, inputs, new FluidTankList(false)));
        assertTrue(logic.getMaxProgress() < 100);
        assertEquals(873, logic.recipeOperatingTemperature);
        logic.invalidate();
        inputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        logic.setAllowOverclocking(false);
        assertTrue(logic.prepareRecipe(recipe, inputs, new FluidTankList(false)));
        assertEquals(100, logic.getMaxProgress());
        assertEquals(773, logic.recipeOperatingTemperature);
    }

    @Test
    void setupCheckAndRunOverclockingVerifyExactTemperatureFormula() {
        StubHeatCtrl ctrl = new StubHeatCtrl();
        HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
        Recipe mv = RecipeUnitTestFixtures.recipe(20, 128L);
        logic.setAllowOverclocking(false);
        logic.calculateOverclock(mv);
        logic.setupRecipe(mv);
        assertEquals(873, logic.recipeTemperature);
        ctrl.temperature = 1800;
        ctrl.heatStored = 100L;
        RecipePropertyStorageImpl props = new RecipePropertyStorageImpl();
        props.store(TemperatureProperty.getInstance(), 1800);
        assertTrue(logic.checkRecipe(RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 16, props)));
        OCParams params = new OCParams();
        params.initialize(64L, 20, 0);
        OCResult ocRes = new OCResult();
        logic.runOverclockingLogic(params, ocRes, new RecipePropertyStorageImpl(), 32L);
        assertEquals(20, ocRes.duration());
    }

    @Test
    void modifyOverclockPostAppliesExcessDiscountAndMaintenancePenalty() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        ConfigHolder.machines.enableMaintenance = true;
        try {
            StubHeatCtrl ctrl = new StubHeatCtrl();
            ctrl.formed = true;
            IHeatable hatch = Mockito.mock(IHeatable.class);
            when(hatch.getTemperature()).thenReturn(900);
            ctrl.hatches = Collections.singletonList(hatch);
            HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
            OCResult post = new OCResult();
            post.init(16L, 100);
            RecipePropertyStorageImpl target = new RecipePropertyStorageImpl();
            target.store(TemperatureProperty.getInstance(), 500);
            logic.modifyOverclockPost(post, target);
            assertEquals(81, post.duration());
            ctrl.maint = true;
            ctrl.problems = 2;
            when(hatch.getTemperature()).thenReturn(500);
            logic.recipeTemperature = 500;
            OCResult maintRes = new OCResult();
            maintRes.init(16L, 100);
            logic.modifyOverclockPost(maintRes, new RecipePropertyStorageImpl());
            assertEquals(120, maintRes.duration());
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
        }
    }

    @Test
    void updateProgressAndSuperLifecycleMethodsPreserveState() {
        boolean prevReset = ConfigHolder.machines.resetRecipeOnPowerLoss;
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        try {
            StubHeatCtrl ctrl = new StubHeatCtrl();
            HeatMultiblockRecipeLogic logic = new HeatMultiblockRecipeLogic(ctrl);
            logic.progressTime = 1;
            logic.maxProgressTime = 10;
            logic.canRecipeProgress = true;
            logic.recipeHeat = 10;
            ctrl.heatStored = 100L;
            logic.updateRecipeProgress();
            assertEquals(2, logic.progressTime);
            ctrl.heatStored = 0L;
            logic.progressTime = 5;
            logic.updateRecipeProgress();
            assertEquals(5, logic.progressTime);
            assertTrue(logic.isPaused());
            NBTTagCompound tag = logic.serializeNBT();
            logic.completeRecipe();
            assertEquals(0, logic.progressTime);
            logic.deserializeNBT(tag);
            assertEquals(5, logic.progressTime);
            logic.invalidate();
            assertEquals(0, logic.progressTime);
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prevReset;
        }
    }

    private static final class StubHeatCtrl extends HeatMultiblockController {
        int temperature = 300, problems;
        long heatStored;
        boolean formed, maint;
        List<IHeatable> hatches = Collections.emptyList();
        StubHeatCtrl() { super(new ResourceLocation("gregtech", "unit_test_heat_edge"), null); }
        @Override public boolean isStructureFormed() { return formed; }
        @Override public boolean hasMaintenanceMechanics() { return maint; }
        @Override public int getNumMaintenanceProblems() { return problems; }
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
