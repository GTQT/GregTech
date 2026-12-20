package gregtech.api.metatileentity.multiblock;

import gregtech.common.ConfigHolder;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.SoundEvents;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaintenanceBitmaskTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static IMaintenance newState(byte initial) {
        return new IMaintenance() {
            private byte value = initial;
            @Override public byte getMaintenanceProblems() { return value; }
            @Override public void setMaintenance(byte maintenance) { this.value = maintenance; }
            @Override public void storeTaped(boolean isTaped) {}
        };
    }

    @Test
    void cleanAndHighBitMaskedBytesReportNoProblemsAndEmptyTools() {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            IMaintenance clean = newState(IMaintenance.NO_PROBLEMS);
            assertEquals(0, clean.getNumMaintenanceProblems());
            assertFalse(clean.hasMaintenanceProblems());
            assertTrue(clean.getToolsForMaintenance().isEmpty());

            IMaintenance negative = newState((byte) -1);
            assertEquals(0, negative.getNumMaintenanceProblems());
            assertFalse(negative.hasMaintenanceProblems());
            assertTrue(negative.getToolsForMaintenance().isEmpty());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    @Test
    void highBitOnlyByteReportsAllSixProblemsInsteadOfFalseClean() {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            IMaintenance corrupt = newState((byte) 0x40);
            assertEquals(IMaintenance.POSSIBLE_PROBLEMS, corrupt.getNumMaintenanceProblems());
            assertTrue(corrupt.hasMaintenanceProblems());
            assertEquals(IMaintenance.POSSIBLE_PROBLEMS, corrupt.getToolsForMaintenance().size());

            IMaintenance oneFixed = newState((byte) (0x80 | 0x01));
            assertEquals(5, oneFixed.getNumMaintenanceProblems());
            assertTrue(oneFixed.hasMaintenanceProblems());
            assertEquals(5, oneFixed.getToolsForMaintenance().size());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    @Test
    void setMaintenanceAtGuardsOutOfBoundsAndTogglesValidBits() {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            IMaintenance state = newState(IMaintenance.NO_PROBLEMS);
            state.setMaintenanceAt(-1, false);
            state.setMaintenanceAt(IMaintenance.POSSIBLE_PROBLEMS, false);
            assertEquals(IMaintenance.NO_PROBLEMS, state.getMaintenanceProblems());

            state.setMaintenanceAt(0, false);
            state.setMaintenanceAt(5, false);
            assertEquals(2, state.getNumMaintenanceProblems());
            state.setMaintenanceFixed(0);
            assertEquals(1, state.getNumMaintenanceProblems());
            state.fixAllMaintenance();
            assertEquals(0, state.getNumMaintenanceProblems());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    @Test
    void disabledMaintenanceConfigAndCauseProblemAndDefaultSoundWork() {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = false;
            IMaintenance state = newState((byte) 0);
            assertFalse(state.hasMaintenanceMechanics());
            assertEquals(0, state.getNumMaintenanceProblems());
            assertFalse(state.hasMaintenanceProblems());
            assertSame(SoundEvents.ENTITY_ITEM_BREAK, state.getBreakdownSound());

            ConfigHolder.machines.enableMaintenance = true;
            state.fixAllMaintenance();
            state.causeMaintenanceProblems();
            assertTrue(state.getNumMaintenanceProblems() <= 1);
            assertEquals(state.getNumMaintenanceProblems() > 0, state.hasMaintenanceProblems());
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }
}
