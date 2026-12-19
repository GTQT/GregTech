package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IQCComponentHatch;
import gregtech.api.capability.IQCUncertaintyHatch;
import gregtech.api.capability.QCComponentStats;
import gregtech.api.metatileentity.multiblock.ui.KeyManager;
import gregtech.api.metatileentity.multiblock.ui.Operation;
import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityQuantumComputer.QCGridHandler;
import gregtech.testutil.ComputationGraphTestSupport;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumComputerGridHandlerTest {

    private static Material previousCoolant;
    private static Fluid coolantFluid;

    @BeforeAll
    static void setupCoolant() {
        previousCoolant = Materials.PCBCoolant;
        coolantFluid = RecipeUnitTestFixtures.testFluid("qc_test_pcb_coolant");
        Material coolantMat = mock(Material.class);
        when(coolantMat.getFluid()).thenReturn(coolantFluid);
        Materials.PCBCoolant = coolantMat;
    }

    @AfterAll
    static void restoreCoolant() {
        Materials.PCBCoolant = previousCoolant;
    }

    @Test
    void formedQuantumComputerCanBridgeForNetworkSwitch() {
        MetaTileEntityQuantumComputer qc = ComputationGraphTestSupport.quantumComputer(64);
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();
        boolean bridged = qc.canBridge(seen);
        assertTrue(bridged);
        assertTrue(qc.isStructureFormed());
        assertTrue(seen.contains(qc));
        assertEquals(64, qc.getMaxCWUt(new ArrayList<>()));
        assertEquals(0, qc.requestCWUt(0, true, new ArrayList<>()));
        assertEquals(32, qc.requestCWUt(32, true, new ArrayList<>()));
    }

    @Test
    void onStructureFormSetsUncertaintyModeAndResetsPriorState() {
        QCGridHandler handler = new QCGridHandler(null);
        assertEquals(0, handler.getUncertaintyMode());
        assertFalse(handler.isResolved());
        assertEquals(1, handler.getMaxUncertaintyMode());
        int[] recordedMode = new int[1];
        IQCUncertaintyHatch hatch = mock(IQCUncertaintyHatch.class);
        when(hatch.getUncertaintyMode()).thenAnswer(inv -> recordedMode[0]);
        when(hatch.isResolved()).thenReturn(true);
        doAnswer(inv -> { recordedMode[0] = inv.getArgument(0); return null; })
                .when(hatch).updateUncertaintyMode(anyInt());
        List<IQCComponentHatch> racks = new ArrayList<>();
        for (int i = 0; i < 14; i++) racks.add(rack(4, 1));
        handler.onStructureForm(racks, Collections.singletonList(hatch));
        assertEquals(3, recordedMode[0]);
        assertEquals(3, handler.getUncertaintyMode());
        assertTrue(handler.isResolved());
        assertEquals(56, handler.getMaxCWUt());
        assertEquals(14, handler.getMaxCoolingDemand());
        assertEquals(14 * 16, handler.getMaxCoolingAmount());
        assertEquals(14 * 64, handler.getMaxCoolantDemand());
        assertEquals(8, handler.allocateCWUt(8, false));
        handler.onStructureForm(Collections.emptyList(), Collections.emptyList());
        assertEquals(0, handler.getUncertaintyMode());
        assertEquals(0, handler.getAllocatedCWUt());
        assertEquals(0, handler.getMaxCWUt());
    }

    @Test
    void calculateTemperatureChangeHandlesIdleNullPartialAndFullCoolant() {
        QCGridHandler handler = new QCGridHandler(null);
        handler.onStructureForm(Collections.singletonList(rack(10, 20)), Collections.emptyList());
        IFluidHandler tank = mock(IFluidHandler.class);

        assertEquals(0.0, handler.calculateTemperatureChange(tank), 1e-9);
        assertEquals(10, handler.allocateCWUt(10, false));
        assertEquals(20.0, handler.calculateTemperatureChange(null), 1e-9);

        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(null);
        assertEquals(20.0, handler.calculateTemperatureChange(tank), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 32));
        assertEquals(12.0, handler.calculateTemperatureChange(tank), 1e-9);
        when(tank.drain(any(FluidStack.class), anyBoolean())).thenReturn(new FluidStack(coolantFluid, 64));
        assertEquals(4.0, handler.calculateTemperatureChange(tank), 1e-9);
    }

    @Test
    void allocateEnergyTickAndCacheClearFollowLinearModel() {
        QCGridHandler handler = new QCGridHandler(null);
        handler.onStructureForm(Arrays.asList(rack(10, 5), rack(10, 5)), Collections.emptyList());
        long upkeep = 2L * GTValues.VA[GTValues.LuV];
        long max = 2L * GTValues.VA[GTValues.UHV];
        assertEquals(upkeep, handler.getUpkeepEUt());
        assertEquals(max, handler.getMaxEUt());
        assertEquals(upkeep, handler.getCurrentEUt());

        assertEquals(0, handler.allocateCWUt(-5, false));
        assertEquals(10, handler.allocateCWUt(10, true));
        assertEquals(0, handler.getAllocatedCWUt());
        assertEquals(10, handler.allocateCWUt(10, false));
        assertEquals(10, handler.getAllocatedCWUt());
        assertEquals(10, handler.allocateCWUt(15, false));
        assertEquals(max, handler.getCurrentEUt());
        handler.tick();
        assertEquals(0, handler.getAllocatedCWUt());
        handler.allocateCWUt(5, false);
        handler.clearComputationCache();
        assertEquals(0, handler.getAllocatedCWUt());
    }

    @Test
    void destroyRandomComputingComponentSkipsEmptyRacks() {
        QCGridHandler handler = new QCGridHandler(null);
        int[] emptyCalls = new int[1];
        int[] activeCalls = new int[1];
        IQCComponentHatch emptyRack = mock(IQCComponentHatch.class);
        when(emptyRack.getComputingStats()).thenReturn(Collections.emptyList());
        doAnswer(inv -> { emptyCalls[0]++; return null; }).when(emptyRack).destroyRandomComputingComponent();
        IQCComponentHatch activeRack = rack(8, 2);
        doAnswer(inv -> { activeCalls[0]++; return null; }).when(activeRack).destroyRandomComputingComponent();

        handler.onStructureForm(Collections.singletonList(emptyRack), Collections.emptyList());
        handler.destroyRandomComputingComponent();
        assertEquals(0, emptyCalls[0]);
        handler.onStructureForm(Arrays.asList(emptyRack, activeRack), Collections.emptyList());
        handler.destroyRandomComputingComponent();
        assertEquals(0, emptyCalls[0]);
        assertEquals(1, activeCalls[0]);
    }

    @Test
    void addWarningsReportsNoComputationAndLowCooling() {
        QCGridHandler handler = new QCGridHandler(null);
        UISyncer syncer = mock(UISyncer.class);
        when(syncer.syncBoolean(anyBoolean())).thenAnswer(inv -> inv.getArgument(0));
        List<Operation> ops = new ArrayList<>();
        KeyManager km = ops::add;

        handler.onStructureForm(Collections.singletonList(rack(10, 10)), Collections.emptyList());
        handler.addWarnings(km, syncer);
        assertEquals(0, ops.size());

        handler.onStructureForm(Collections.singletonList(rack(0, 0)), Collections.emptyList());
        handler.addWarnings(km, syncer);
        assertEquals(2, ops.size());

        ops.clear();
        handler.onStructureForm(Collections.singletonList(rack(0, 20)), Collections.emptyList());
        handler.addWarnings(km, syncer);
        assertEquals(3, ops.size());
    }

    private static IQCComponentHatch rack(int cwut, int heat) {
        IQCComponentHatch rack = mock(IQCComponentHatch.class);
        when(rack.getComputingStats()).thenReturn(Collections.singletonList(new QCComponentStats(cwut, heat)));
        return rack;
    }
}
