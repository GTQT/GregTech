package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IHPCAComponentHatch;
import gregtech.api.capability.IHPCAComputationProvider;
import gregtech.api.capability.IHPCACoolantProvider;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA.HPCAGridHandler;
import gregtech.testutil.RecipeUnitTestFixtures;
import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HPCAGridHandlerCoolingAndAllocTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;
    private static Material previousCoolant;
    private static Fluid coolantFluid;

    @BeforeAll
    static void setupCoolant() {
        Bootstrap.register();
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        previousCoolant = Materials.PCBCoolant;
        coolantFluid = RecipeUnitTestFixtures.testFluid("hpca_test_pcb_coolant");
        Material coolantMat = mock(Material.class);
        when(coolantMat.getFluid()).thenReturn(coolantFluid);
        Materials.PCBCoolant = coolantMat;
    }

    @AfterAll
    static void restoreCoolant() {
        Materials.PCBCoolant = previousCoolant;
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void passiveOnlyAndInvalidActiveCoolantReturnBaseTempChange() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        handler.onStructureForm(Arrays.asList(compute(10, 20, 10, 50), passive(5)));
        handler.allocateCWUt(10, false);
        assertEquals(15.0, handler.calculateTemperatureChange(null, false), 1e-9);
        assertSame(coolantFluid, handler.getCoolantStack(12).getFluid());
        assertEquals(12, handler.getCoolantStack(12).amount);

        handler.onStructureForm(Arrays.asList(compute(10, 20, 10, 50), active(10, 0)));
        handler.allocateCWUt(10, false);
        assertEquals(20.0, handler.calculateTemperatureChange(mock(IFluidHandler.class), true), 1e-9);

        handler.onStructureForm(Arrays.asList(compute(10, 20, 10, 50), active(10, 40)));
        handler.allocateCWUt(10, false);
        assertEquals(20.0, handler.calculateTemperatureChange(null, true), 1e-9);
    }

    @Test
    void forcedAndMaxActiveCoolingHandleNullPartialAndFullCoolant() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        handler.onStructureForm(Arrays.asList(compute(10, 20, 10, 50), passive(5), active(10, 40)));
        handler.allocateCWUt(10, false);
        IFluidHandler tank = mock(IFluidHandler.class);

        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(null);
        assertEquals(15.0, handler.calculateTemperatureChange(tank, true), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 20));
        assertEquals(10.0, handler.calculateTemperatureChange(tank, false), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 40));
        assertEquals(5.0, handler.calculateTemperatureChange(tank, false), 1e-9);

        handler.allocateCWUt(0, true);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 40));
        assertEquals(5.0, handler.calculateTemperatureChange(tank, true), 1e-9);
    }

    @Test
    void partialStabilizationHandlesFullPartialNullAndNegativeBaseChange() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        handler.onStructureForm(Arrays.asList(compute(10, 20, 10, 50), passive(5), active(20, 100)));
        IFluidHandler tank = mock(IFluidHandler.class);

        assertEquals(-5.0, handler.calculateTemperatureChange(tank, false), 1e-9);
        handler.allocateCWUt(5, false);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(null);
        assertEquals(5.0, handler.calculateTemperatureChange(tank, false), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 0));
        assertEquals(5.0, handler.calculateTemperatureChange(tank, false), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 10));
        assertEquals(3.0, handler.calculateTemperatureChange(tank, false), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 25));
        assertEquals(0.0, handler.calculateTemperatureChange(tank, false), 1e-9);
    }

    @Test
    void allocateCWUtGuardsNonPositiveAndMidTickCapacityDrop() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        int[] cwut = new int[] { 10 };
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCWUPerTick()).thenAnswer(inv -> cwut[0]);
        when(comp.getCoolingPerTick()).thenReturn(4);
        when(comp.getUpkeepEUt()).thenReturn(10);
        when(comp.getMaxEUt()).thenReturn(110);
        handler.onStructureForm(Collections.singletonList(comp));

        assertEquals(0, handler.allocateCWUt(-3, false));
        assertEquals(8, handler.allocateCWUt(8, true));
        assertEquals(0, handler.getAllocatedCWUt());
        assertEquals(8, handler.allocateCWUt(8, false));
        assertEquals(8, handler.getAllocatedCWUt());
        cwut[0] = 2;
        assertEquals(0, handler.allocateCWUt(5, false));
        assertEquals(8, handler.getAllocatedCWUt());
        assertEquals(110L, handler.getCurrentEUt());
    }

    @Test
    void energyTotalsAndTickResetAllocatedComputation() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider c1 = compute(8, 12, 100, 500);
        IHPCAComputationProvider c2 = compute(8, 12, 200, 600);
        IHPCAComponentHatch bridge = mock(IHPCAComponentHatch.class);
        when(bridge.getUpkeepEUt()).thenReturn(50);
        when(bridge.getMaxEUt()).thenReturn(50);
        when(bridge.isBridge()).thenReturn(true);
        handler.onStructureForm(Arrays.asList(c1, c2, bridge));

        assertEquals(350L, handler.getUpkeepEUt());
        assertEquals(1150L, handler.getMaxEUt());
        assertEquals(350L, handler.getCurrentEUt());
        assertEquals(8, handler.allocateCWUt(8, false));
        assertEquals(750L, handler.getCurrentEUt());
        handler.tick();
        assertEquals(0, handler.getAllocatedCWUt());
        assertEquals(350L, handler.getCurrentEUt());
    }

    private static IHPCAComputationProvider compute(int cwut, int heat, int upkeep, int max) {
        IHPCAComputationProvider p = mock(IHPCAComputationProvider.class);
        when(p.getCWUPerTick()).thenReturn(cwut);
        when(p.getCoolingPerTick()).thenReturn(heat);
        when(p.getUpkeepEUt()).thenReturn(upkeep);
        when(p.getMaxEUt()).thenReturn(max);
        return p;
    }

    private static IHPCACoolantProvider passive(int cooling) {
        IHPCACoolantProvider p = mock(IHPCACoolantProvider.class);
        when(p.isActiveCooler()).thenReturn(false);
        when(p.getCoolingAmount()).thenReturn(cooling);
        when(p.getMaxCoolantPerTick()).thenReturn(0);
        return p;
    }

    private static IHPCACoolantProvider active(int cooling, int coolant) {
        IHPCACoolantProvider p = mock(IHPCACoolantProvider.class);
        when(p.isActiveCooler()).thenReturn(true);
        when(p.getCoolingAmount()).thenReturn(cooling);
        when(p.getMaxCoolantPerTick()).thenReturn(coolant);
        return p;
    }
}
