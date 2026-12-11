package gregtech.common.metatileentities.multi.multiblockpart;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaintenanceDurationClampTest {

    @Test
    void nonConfigurableHatchForcesUnitDurationMultiplier() {
        assertEquals(1.0d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(false, 1.0d, 0.0001d));
        assertEquals(1.0d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(false, 1.0d, 0.95d));
        assertEquals(1.0d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(false, 1.0d, 1.125d));
        assertEquals(1.0d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(false, 1.0d, Double.NaN));
    }

    @Test
    void configurableHatchClampsBoundsAndRejectsNonFiniteValues() {
        assertEquals(0.9d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.0d, 0.0d));
        assertEquals(0.9d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.0d, -5.0d));
        assertEquals(1.05d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.0d, 1.05d), 1.0e-9);
        assertEquals(1.1d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.0d, 1.125d));
        assertEquals(1.03d, MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.03d, Double.NaN));
        assertEquals(1.03d,
                MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.03d, Double.POSITIVE_INFINITY));
        assertEquals(1.03d,
                MetaTileEntityMaintenanceHatch.sanitizeDurationMultiplier(true, 1.03d, Double.NEGATIVE_INFINITY));
    }
}
