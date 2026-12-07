package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.IFuelRodHandler;
import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionReactor;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.unification.material.properties.IFissionFuelStats;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor.LockingState;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class FissionLockLifecycleRaceTest {

    @Test
    void shouldLockRestore_restoresHotStateAndRecalculatesControlRodFactor() {
        FissionReactor baseline = new FissionReactor(3, 3, 0.25);
        populateCore(baseline, true);
        baseline.prepareThermalProperties();
        baseline.computeGeometry();
        double expectedFactorAt025 = baseline.getControlRodFactor();

        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(lockedSaveTag(0.9, 1350.0, 420.0, 2.5, 0.25, true));
        controller.onStructureFormed(3, 3);

        AtomicInteger dirtyCount = new AtomicInteger();
        assertTrue(controller.lockAndRestore(3, 3, () -> true, reactor -> populateCore(reactor, true),
                s -> {}, dirtyCount::incrementAndGet));
        assertTrue(controller.isLocked());
        assertNull(controller.getTransientData());
        assertEquals(1, dirtyCount.get());
        assertEquals(0.25, controller.getControlRodInsertion(), 1e-9);
        assertEquals(1350.0, controller.getFissionReactor().temperature, 1e-9);
        assertEquals(420.0, controller.getFissionReactor().fuelDepletion, 1e-9);
        assertEquals(expectedFactorAt025, controller.getFissionReactor().getControlRodFactor(), 1e-9);
    }

    @Test
    void manualLockDuringShouldLock_forcesReactorOnAndGuardsReentrantLock() {
        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(lockedSaveTag(0.45, 1280.0, 315.0, 1.8, 0.45, false));

        AtomicInteger populateCalls = new AtomicInteger();
        AtomicInteger dirtyCount = new AtomicInteger();
        assertTrue(controller.lockAndRestore(3, 3, () -> true, reactor -> {
            populateCalls.incrementAndGet();
            populateCore(reactor, false);
        }, s -> {}, dirtyCount::incrementAndGet));
        assertEquals(LockingState.LOCKED, controller.getLockingState());
        assertTrue(controller.getFissionReactor().isReactorOn());
        assertEquals(1280.0, controller.getFissionReactor().temperature, 1e-9);
        assertEquals(315.0, controller.getFissionReactor().fuelDepletion, 1e-9);

        assertFalse(controller.lockAndRestore(3, 3, () -> {
            throw new AssertionError("Verifier must not run when already LOCKED");
        }, reactor -> populateCalls.incrementAndGet(), s -> {}, dirtyCount::incrementAndGet));
        assertEquals(1, populateCalls.get());
        assertEquals(2, controller.getFissionReactor().getFuelRodCount());
    }

    @Test
    void unlockDuringShouldLock_transitionsToUnlockedClearsTransientAndSkipsColdDepletion() {
        FissionLockStateController unformed = new FissionLockStateController();
        unformed.readFromNBT(lockedSaveTag(0.5, 1400.0, 500.0, 2.0, 0.5, true));
        AtomicInteger dirty = new AtomicInteger();
        unformed.unlock(Collections.emptyList(), Collections.emptyList(), s -> {}, dirty::incrementAndGet);
        assertEquals(LockingState.UNLOCKED, unformed.getLockingState());
        assertNull(unformed.getTransientData());
        assertEquals(1, dirty.get());

        FissionLockStateController coldFormed = new FissionLockStateController();
        coldFormed.readFromNBT(lockedSaveTag(0.5, 1400.0, 500.0, 2.0, 0.5, true));
        coldFormed.onStructureFormed(3, 3);
        AtomicBoolean coolantLocked = new AtomicBoolean(true);
        AtomicBoolean fuelLocked = new AtomicBoolean(true);
        List<Double> depletions = new ArrayList<>();

        coldFormed.unlock(Collections.singletonList(mockCoolantHandler(coolantLocked)),
                Collections.singletonList(mockFuelHandler(fuelLocked, depletions)), s -> {}, dirty::incrementAndGet);
        assertEquals(LockingState.UNLOCKED, coldFormed.getLockingState());
        assertNull(coldFormed.getTransientData());
        assertFalse(coolantLocked.get());
        assertFalse(fuelLocked.get());
        assertTrue(depletions.isEmpty());
    }

    @Test
    void abortLockAttempt_preservesPendingTransientDataUntilSubsequentLockSucceeds() {
        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(lockedSaveTag(0.3, 1500.0, 777.0, 5.0, 0.3, true));
        controller.onStructureFormed(3, 3);

        AtomicBoolean coolantLocked = new AtomicBoolean(true);
        assertFalse(controller.lockAndRestore(3, 3, () -> {
            controller.abortLockAttempt(LockingState.MISSING_COOLANT,
                    Collections.singletonList(mockCoolantHandler(coolantLocked)), Collections.emptyList(), s -> {});
            return false;
        }, reactor -> {}, s -> {}, () -> {}));
        assertEquals(LockingState.MISSING_COOLANT, controller.getLockingState());
        assertFalse(coolantLocked.get());
        assertNotNull(controller.getTransientData());

        NBTTagCompound savedAfterFail = new NBTTagCompound();
        controller.writeToNBT(savedAfterFail);
        assertEquals(1500.0, savedAfterFail.getCompoundTag("transientData").getDouble("Temperature"), 1e-9);

        assertTrue(controller.lockAndRestore(3, 3, () -> true,
                reactor -> populateCore(reactor, false), s -> {}, () -> {}));
        assertEquals(1500.0, controller.getFissionReactor().temperature, 1e-9);
        assertEquals(777.0, controller.getFissionReactor().fuelDepletion, 1e-9);
    }

    @Test
    void unlockFromActiveLockedAndWarningStates_resetsDepletionOnceAndPreservesWarnings() {
        FissionLockStateController controller = new FissionLockStateController();
        assertTrue(controller.lockAndRestore(3, 3, () -> true,
                reactor -> populateCore(reactor, false), s -> {}, () -> {}));
        controller.getFissionReactor().fuelDepletion = 250.0;

        AtomicBoolean fuelLocked = new AtomicBoolean(true);
        List<Double> depletions = new ArrayList<>();
        IFuelRodHandler fuel = mockFuelHandler(fuelLocked, depletions);
        controller.unlock(Collections.emptyList(), Collections.singletonList(fuel), s -> {}, () -> {});

        assertEquals(LockingState.UNLOCKED, controller.getLockingState());
        assertFalse(controller.isLocked());
        assertFalse(fuelLocked.get());
        assertEquals(Collections.singletonList(250.0), depletions);
        assertFalse(controller.getFissionReactor().isReactorOn());
        assertEquals(0.0, controller.getFissionReactor().fuelDepletion, 1e-9);

        assertTrue(controller.lockAndRestore(3, 3, () -> true,
                reactor -> populateCore(reactor, false), s -> {}, () -> {}));
        controller.getFissionReactor().fuelDepletion = 90.0;
        controller.setLockingState(LockingState.FUEL_CLOGGED, s -> {});
        controller.unlock(Collections.emptyList(), Collections.singletonList(fuel), s -> {}, () -> {});
        assertEquals(LockingState.FUEL_CLOGGED, controller.getLockingState());
        assertEquals(2, depletions.size());
    }

    private static void populateCore(FissionReactor reactor, boolean moderatorTipped) {
        IFissionFuelStats fuel = Mockito.mock(IFissionFuelStats.class);
        when(fuel.getSlowNeutronCaptureCrossSection()).thenReturn(0.8);
        when(fuel.getSlowFissionMultiplier()).thenReturn(3.84);
        when(fuel.getFastFissionMultiplier()).thenReturn(2.16);
        when(fuel.getRequiredNeutrons()).thenReturn(1.0);
        when(fuel.getNeutronGenerationTime()).thenReturn(1.5);
        reactor.addComponent(new FuelRod(1800, 1.0, fuel, 650), 0, 0);
        reactor.addComponent(new ControlRod(100000, moderatorTipped, 1.0, 800), 1, 1);
        reactor.addComponent(new FuelRod(1800, 1.0, fuel, 650), 2, 2);
    }

    private static ICoolantHandler mockCoolantHandler(AtomicBoolean lockedState) {
        ICoolantHandler handler = Mockito.mock(ICoolantHandler.class);
        doAnswer(inv -> { lockedState.set(inv.getArgument(0)); return null; }).when(handler).setLock(anyBoolean());
        return handler;
    }

    private static IFuelRodHandler mockFuelHandler(AtomicBoolean lockedState, List<Double> depletions) {
        IFuelRodHandler handler = Mockito.mock(IFuelRodHandler.class);
        doAnswer(inv -> { lockedState.set(inv.getArgument(0)); return null; }).when(handler).setLock(anyBoolean());
        doAnswer(inv -> { depletions.add(inv.getArgument(0)); return null; }).when(handler).resetDepletion(anyDouble());
        return handler;
    }

    private static NBTTagCompound lockedSaveTag(double controllerInsertion, double temp, double depletion,
                                                double hydrogen, double transientInsertion, boolean isOn) {
        NBTTagCompound hot = new NBTTagCompound();
        hot.setDouble("Temperature", temp);
        hot.setDouble("FuelDepletion", depletion);
        hot.setDouble("AccumulatedHydrogen", hydrogen);
        hot.setDouble("ControlRodInsertion", transientInsertion);
        hot.setBoolean("IsOn", isOn);
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("locked", true);
        data.setDouble("controlRodInsertion", controllerInsertion);
        data.setTag("transientData", hot);
        return data;
    }
}
