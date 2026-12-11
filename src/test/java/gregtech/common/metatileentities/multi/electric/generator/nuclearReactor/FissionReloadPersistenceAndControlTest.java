package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionReactor;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor.LockingState;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FissionReloadPersistenceAndControlTest {

    @Test
    void writeToNBT_preservesPendingTransientDataWhenReactorIsNullBeforeForm() {
        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(saveTag(true, 0.4, transientTag(1320.0, 480.0, 3.25, 0.4, true)));

        assertNull(controller.getFissionReactor());
        assertEquals(LockingState.SHOULD_LOCK, controller.getLockingState());
        assertTrue(controller.hasPendingTransientData());
        assertTrue(controller.isLockedOrPendingLock());

        NBTTagCompound saved = new NBTTagCompound();
        controller.writeToNBT(saved);
        assertTrue(saved.getBoolean("locked"));
        assertTrue(saved.hasKey("controlRodInsertion"));
        assertEquals(0.4, saved.getDouble("controlRodInsertion"), 1e-9);
        assertTrue(saved.hasKey("transientData"));
        NBTTagCompound persisted = saved.getCompoundTag("transientData");
        assertEquals(1320.0, persisted.getDouble("Temperature"), 1e-9);
        assertEquals(480.0, persisted.getDouble("FuelDepletion"), 1e-9);
        assertEquals(3.25, persisted.getDouble("AccumulatedHydrogen"), 1e-9);
    }

    @Test
    void writeToNBT_preservesPendingTransientDataOverColdFormedReactorInReloadWindow() {
        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(saveTag(true, 0.35, transientTag(1450.0, 610.0, 4.5, 0.35, true)));
        controller.onStructureFormed(3, 3);

        FissionReactor coldFormed = controller.getFissionReactor();
        assertNotNull(coldFormed);
        assertEquals(FissionReactor.roomTemperature, coldFormed.temperature, 1e-9);
        assertEquals(-1.0, coldFormed.fuelDepletion, 1e-9);

        NBTTagCompound savedInWindow = new NBTTagCompound();
        controller.writeToNBT(savedInWindow);
        NBTTagCompound persisted = savedInWindow.getCompoundTag("transientData");
        assertEquals(1450.0, persisted.getDouble("Temperature"), 1e-9);
        assertEquals(610.0, persisted.getDouble("FuelDepletion"), 1e-9);
        assertEquals(4.5, persisted.getDouble("AccumulatedHydrogen"), 1e-9);
    }

    @Test
    void writeToNBT_serializesLiveReactorWhenActiveAndOmitsTransientWhenNeverFormed() {
        FissionLockStateController unformed = new FissionLockStateController();
        NBTTagCompound emptyOut = new NBTTagCompound();
        unformed.writeToNBT(emptyOut);
        assertFalse(emptyOut.getBoolean("locked"));
        assertFalse(emptyOut.hasKey("transientData"));
        assertFalse(unformed.hasPendingTransientData());

        FissionLockStateController active = new FissionLockStateController();
        active.onStructureFormed(3, 3);
        assertTrue(active.lockAndRestore(3, 3, () -> true, reactor -> {}, s -> {}, () -> {}));
        active.getFissionReactor().temperature = 980.0;

        NBTTagCompound activeOut = new NBTTagCompound();
        active.writeToNBT(activeOut);
        assertTrue(activeOut.getBoolean("locked"));
        assertEquals(980.0, activeOut.getCompoundTag("transientData").getDouble("Temperature"), 1e-9);
    }

    @Test
    void onStructureFormed_andReadFromNBT_coverUnlockedCooldownAndPendingBranches() {
        FissionLockStateController cooldown = new FissionLockStateController();
        cooldown.readFromNBT(saveTag(false, 0.3, transientTag(640.0, 0.0, 0.5, 0.3, false)));
        cooldown.onStructureFormed(3, 3);
        FissionReactor firstReactor = cooldown.getFissionReactor();
        assertEquals(640.0, firstReactor.temperature, 1e-9);
        assertNull(cooldown.getTransientData());
        cooldown.onStructureFormed(3, 3);
        assertSame(firstReactor, cooldown.getFissionReactor());

        FissionLockStateController pendingHot = new FissionLockStateController();
        pendingHot.readFromNBT(saveTag(false, 0.5, transientTag(1200.0, 200.0, 1.0, 0.5, true)));
        pendingHot.onStructureFormed(3, 3);
        assertNotNull(pendingHot.getTransientData());

        pendingHot.readFromNBT(saveTag(true, 0.5, null));
        assertEquals(LockingState.SHOULD_LOCK, pendingHot.getLockingState());
        assertNull(pendingHot.getTransientData());
        pendingHot.readFromNBT(saveTag(false, 0.5, null));
        assertEquals(LockingState.UNLOCKED, pendingHot.getLockingState());
    }

    @Test
    void setControlRodInsertion_clampsBeforeUpdatingReactorAndTransientAndMarksDirty() {
        FissionLockStateController controller = new FissionLockStateController();
        AtomicInteger dirtyCount = new AtomicInteger();

        assertEquals(0.001, controller.setControlRodInsertion(-2.0, dirtyCount::incrementAndGet), 1e-9);
        assertEquals(1, dirtyCount.get());

        controller.readFromNBT(saveTag(true, 0.5, transientTag(1100.0, 100.0, 0.0, 0.5, true)));
        assertEquals(0.001, controller.setControlRodInsertion(0.0, dirtyCount::incrementAndGet), 1e-9);
        assertEquals(0.001, controller.getTransientData().getDouble("ControlRodInsertion"), 1e-9);

        controller.onStructureFormed(3, 3);
        assertEquals(1.0, controller.setControlRodInsertion(4.0, dirtyCount::incrementAndGet), 1e-9);
        assertEquals(1.0, controller.getFissionReactor().controlRodInsertion, 1e-9);
        assertEquals(1.0, controller.getTransientData().getDouble("ControlRodInsertion"), 1e-9);
        assertEquals(3, dirtyCount.get());
    }

    @Test
    void syncAndClientHelpers_coverRemainingSyncAndAlreadyLockedReadBranches() {
        FissionLockStateController controller = new FissionLockStateController();
        List<LockingState> syncedStates = new ArrayList<>();
        controller.syncControlRodInsertionFromReactor();
        controller.setLockingState(LockingState.UNLOCKED, syncedStates::add);
        assertTrue(syncedStates.isEmpty());
        controller.setLockingState(LockingState.MISSING_FUEL, syncedStates::add);
        assertEquals(Collections.singletonList(LockingState.MISSING_FUEL), syncedStates);
        controller.applyClientInitialSync(2.0, false);
        assertEquals(LockingState.MISSING_FUEL, controller.getLockingState());
        controller.applyClientInitialSync(-1.0, true);
        assertEquals(LockingState.LOCKED, controller.getLockingState());
        controller.readFromNBT(saveTag(true, 0.6, null));
        assertEquals(LockingState.LOCKED, controller.getLockingState());
        controller.applyClientInitialSync(0.5, false);
        assertEquals(LockingState.UNLOCKED, controller.getLockingState());
        controller.applyClientLockingState(LockingState.SHOULD_LOCK);
        controller.applyClientInitialSync(0.4, false);
        assertEquals(LockingState.UNLOCKED, controller.getLockingState());
        controller.onStructureFormed(3, 3);
        controller.getFissionReactor().controlRodInsertion = 0.72;
        controller.syncControlRodInsertionFromReactor();
        assertEquals(0.72, controller.getControlRodInsertion(), 1e-9);
        controller.applyClientSyncedInsertion(0.33);
        assertEquals(0.33, controller.getControlRodInsertion(), 1e-9);
        controller.clearReactor();
        assertNull(controller.getFissionReactor());
    }

    @Test
    void loadingUnlockedSaveCancelsPendingLockAndWritesExplicitState() {
        var controller = new FissionLockStateController();
        controller.readFromNBT(saveTag(true, 0.7, transientTag(510, 0, 0, 0.7, true)));
        assertTrue(controller.isLockedOrPendingLock());
        controller.readFromNBT(saveTag(false, 0.2, null));
        assertFalse(controller.isLockedOrPendingLock());
        assertFalse(controller.hasPendingTransientData());
        NBTTagCompound saved = new NBTTagCompound();
        controller.writeToNBT(saved);
        assertTrue(saved.hasKey("locked"));
        assertFalse(saved.getBoolean("locked"));
        assertEquals(0.2, saved.getDouble("controlRodInsertion"), 1e-9);
    }

    private static NBTTagCompound transientTag(double temp, double depletion, double hydrogen,
                                               double insertion, boolean isOn) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setDouble("Temperature", temp);
        tag.setDouble("FuelDepletion", depletion);
        tag.setDouble("AccumulatedHydrogen", hydrogen);
        tag.setDouble("ControlRodInsertion", insertion);
        tag.setBoolean("IsOn", isOn);
        return tag;
    }

    private static NBTTagCompound saveTag(boolean locked, double insertion, @Nullable NBTTagCompound transientData) {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("locked", locked);
        data.setDouble("controlRodInsertion", insertion);
        if (transientData != null) {
            data.setTag("transientData", transientData.copy());
        }
        return data;
    }
}
