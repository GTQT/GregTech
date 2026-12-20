package gregtech.api.metatileentity.multiblock;

import gregtech.common.ConfigHolder;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaintenancePropertyTest {

    @Property
    void problemCountMatchesToolsAndStaysWithinZeroToSix(@ForAll byte raw) {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            IMaintenance state = newState(raw);
            int count = state.getNumMaintenanceProblems();
            int expected = IMaintenance.POSSIBLE_PROBLEMS - Integer.bitCount(raw & IMaintenance.NO_PROBLEMS);
            assertEquals(expected, count);
            assertEquals(count, state.getToolsForMaintenance().size());
            assertEquals(count > 0, state.hasMaintenanceProblems());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    @Property
    void outOfRangeSetMaintenanceAtNeverMutatesByte(
            @ForAll byte raw,
            @ForAll @IntRange(min = -100, max = -1) int negativeIndex,
            @ForAll @IntRange(min = 6, max = 100) int highIndex) {
        IMaintenance state = newState(raw);
        state.setMaintenanceAt(negativeIndex, false);
        state.setMaintenanceAt(negativeIndex, true);
        state.setMaintenanceAt(highIndex, false);
        state.setMaintenanceAt(highIndex, true);
        assertEquals(raw, state.getMaintenanceProblems());
    }

    @Property
    void fixingBitThenClearingBitRestoresZeroOrOneProblem(@ForAll @IntRange(min = 0, max = 5) int bit) {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            IMaintenance state = newState(IMaintenance.NO_PROBLEMS);
            state.setMaintenanceAt(bit, false);
            assertEquals(1, state.getNumMaintenanceProblems());
            state.setMaintenanceFixed(bit);
            assertEquals(0, state.getNumMaintenanceProblems());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    private static IMaintenance newState(byte initial) {
        return new IMaintenance() {
            private byte value = initial;
            @Override public byte getMaintenanceProblems() { return value; }
            @Override public void setMaintenance(byte maintenance) { this.value = maintenance; }
            @Override public void storeTaped(boolean isTaped) {}
        };
    }
}
