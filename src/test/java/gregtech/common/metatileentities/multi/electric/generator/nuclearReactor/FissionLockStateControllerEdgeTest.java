package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor.LockingState;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FissionLockStateControllerEdgeTest {

    @Test
    void onStructureFormed_doesNotConsumeColdTransientWhileShouldLock() {
        NBTTagCompound transientTag = new NBTTagCompound();
        transientTag.setDouble("Temperature", 920.0);
        transientTag.setDouble("ControlRodInsertion", 0.3);
        transientTag.setBoolean("IsOn", false);

        NBTTagCompound save = new NBTTagCompound();
        save.setBoolean("locked", true);
        save.setDouble("controlRodInsertion", 0.3);
        save.setTag("transientData", transientTag);

        FissionLockStateController controller = new FissionLockStateController();
        controller.readFromNBT(save);
        controller.onStructureFormed(3, 3);

        assertEquals(LockingState.SHOULD_LOCK, controller.getLockingState());
        assertNotNull(controller.getTransientData());
        assertTrue(controller.lockAndRestore(3, 3, () -> true, r -> {}, s -> {}, () -> {}));
        assertNull(controller.getTransientData());
        assertEquals(920.0, controller.getFissionReactor().temperature, 1e-9);
        assertTrue(controller.getFissionReactor().isReactorOn());
    }

    @Test
    void unlock_withoutReactorDoesNotThrowAndPreservesWarningState() {
        FissionLockStateController controller = new FissionLockStateController();
        controller.setLockingState(LockingState.MISSING_COOLANT, s -> {});
        controller.unlock(Collections.emptyList(), Collections.emptyList(), s -> {}, () -> {});
        assertEquals(LockingState.MISSING_COOLANT, controller.getLockingState());
        assertNull(controller.getFissionReactor());
    }
}
