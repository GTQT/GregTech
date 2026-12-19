package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicVoltageAndDistinctMutantTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private final boolean prevMaint = ConfigHolder.machines.enableMaintenance;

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

    @AfterEach
    void restoreConfig() { ConfigHolder.machines.enableMaintenance = prevMaint; }

    @Test
    void maxOverclockVoltageAndTotalPowerBudgetCoverListAndSingle() {
        StubController ctrl = new StubController(testMap("mrl_vd_volt"));
        IEnergyContainer single = mockEnergy(128L, 1L, 32L, 1L);
        assertEquals(128L, new StubLogic(ctrl, single).getMaximumOverclockVoltage());
        EnergyContainerList in1A = new EnergyContainerList(Collections.singletonList(single));
        StubLogic in1ALogic = new StubLogic(ctrl, in1A);
        assertEquals(GTValues.VOC[GTValues.MV], in1ALogic.getMaximumOverclockVoltage());
        assertEquals(128L, in1ALogic.getTotalPowerBudget());
        EnergyContainerList in2A = new EnergyContainerList(Arrays.asList(single, single));
        StubLogic in2ALogic = new StubLogic(ctrl, in2A);
        assertEquals(128L, in2ALogic.getMaximumOverclockVoltage());
        assertEquals(256L, in2ALogic.getTotalPowerBudget());
        IEnergyContainer gen = mockEnergy(32L, 1L, 512L, 1L);
        EnergyContainerList out1A = new EnergyContainerList(Collections.singletonList(gen));
        StubLogic out1ALogic = new StubLogic(ctrl, out1A);
        assertEquals(GTValues.VOC[GTValues.HV], out1ALogic.getMaximumOverclockVoltage());
        assertEquals(512L, out1ALogic.getTotalPowerBudget());
    }

    @Test
    void maintenanceValuesAndOverclockHooksCoverEnabledAndDisabled() {
        StubController ctrl = new StubController(testMap("mrl_vd_maint"));
        StubLogic logic = new StubLogic(ctrl, mockEnergy(128L, 1L, 0L, 0L));
        ConfigHolder.machines.enableMaintenance = false;
        assertEquals(0, logic.getMaintenanceValues().getFirst());
        ConfigHolder.machines.enableMaintenance = true;
        ctrl.hasMaint = false;
        assertEquals(0, logic.getMaintenanceValues().getFirst());
        ctrl.hasMaint = true;
        ctrl.problems = 2;
        ctrl.multiplier = 1.2D;
        Tuple<Integer, Double> active = logic.getMaintenanceValues();
        assertEquals(2, active.getFirst());
        assertEquals(1.2D, active.getSecond(), 1e-9);
        OCParams params = new OCParams();
        params.initialize(32L, 20, 0);
        logic.modifyOverclockPre(params, new RecipePropertyStorageImpl());
        assertEquals(24, params.duration());
        OCResult result = new OCResult();
        result.init(32L, 20);
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(24, result.duration());
    }

    private static IEnergyContainer mockEnergy(long iv, long ia, long ov, long oa) {
        IEnergyContainer c = Mockito.mock(IEnergyContainer.class);
        Mockito.when(c.getInputVoltage()).thenReturn(iv);
        Mockito.when(c.getInputAmperage()).thenReturn(ia);
        Mockito.when(c.getOutputVoltage()).thenReturn(ov);
        Mockito.when(c.getOutputAmperage()).thenReturn(oa);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {
        boolean hasMaint;
        int problems;
        double multiplier = 1.0D;
        StubController(RecipeMap<?> map) { super(new ResourceLocation("gregtech", "unit_test_mrl_vd_ctrl"), map); }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return hasMaint; }
        @Override public int getNumMaintenanceProblems() { return problems; }
        @Override public double getMaintenanceDurationMultiplier() { return multiplier; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {
        private final IEnergyContainer container;
        private final ItemStackHandler outputs = new ItemStackHandler(2);
        private final FluidTankList fluids = new FluidTankList(false);
        StubLogic(StubController c, IEnergyContainer e) { super(c); this.container = e; }
        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
