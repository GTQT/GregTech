package gregtech.common.metatileentities.multi.multiblockpart;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MufflerAndGasMathTest {

    @Test
    void recoveryChanceClampsZeroAtUlvAndHundredAtZpmPlus() {
        assertEquals(0, RotorAndMaintenanceMath.recoveryChance(Integer.MIN_VALUE));
        assertEquals(0, RotorAndMaintenanceMath.recoveryChance(-1));
        assertEquals(0, RotorAndMaintenanceMath.recoveryChance(0));
        assertEquals(0, RotorAndMaintenanceMath.recoveryChance(1));
        assertEquals(10, RotorAndMaintenanceMath.recoveryChance(2));
        assertEquals(20, RotorAndMaintenanceMath.recoveryChance(3));
        assertEquals(90, RotorAndMaintenanceMath.recoveryChance(10));
        assertEquals(100, RotorAndMaintenanceMath.recoveryChance(11));
        assertEquals(100, RotorAndMaintenanceMath.recoveryChance(12));
        assertEquals(100, RotorAndMaintenanceMath.recoveryChance(Integer.MAX_VALUE));
    }

    @Test
    void shouldRecoverHonorsZeroStrictRollAndHundredShortcut() {
        assertFalse(RotorAndMaintenanceMath.shouldRecover(0, 0));
        assertFalse(RotorAndMaintenanceMath.shouldRecover(0, 99));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(10, 0));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(10, 9));
        assertFalse(RotorAndMaintenanceMath.shouldRecover(10, 10));
        assertFalse(RotorAndMaintenanceMath.shouldRecover(10, 99));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(99, 98));
        assertFalse(RotorAndMaintenanceMath.shouldRecover(99, 99));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(100, 99));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(100, 100));
        assertTrue(RotorAndMaintenanceMath.shouldRecover(120, 500));
    }

    @Test
    void pollutionReductionStepsDownByEighthPerTierFromMv() {
        assertEquals(1.0d, RotorAndMaintenanceMath.pollutionReduction(-1), 1.0e-12);
        assertEquals(1.0d, RotorAndMaintenanceMath.pollutionReduction(0), 1.0e-12);
        assertEquals(1.0d, RotorAndMaintenanceMath.pollutionReduction(1), 1.0e-12);
        assertEquals(0.875d, RotorAndMaintenanceMath.pollutionReduction(2), 1.0e-12);
        assertEquals(0.75d, RotorAndMaintenanceMath.pollutionReduction(3), 1.0e-12);
        assertEquals(0.5d, RotorAndMaintenanceMath.pollutionReduction(5), 1.0e-12);
        assertEquals(0.125d, RotorAndMaintenanceMath.pollutionReduction(8), 1.0e-12);
        assertEquals(0.0d, RotorAndMaintenanceMath.pollutionReduction(9), 1.0e-12);
        assertEquals(0.0d, RotorAndMaintenanceMath.pollutionReduction(14), 1.0e-12);
    }

    @Test
    void scaledRecoveryCountGuardsNonPositiveAndIntOverflow() {
        assertEquals(0, RotorAndMaintenanceMath.scaledRecoveryCount(0, 5));
        assertEquals(0, RotorAndMaintenanceMath.scaledRecoveryCount(-1, 5));
        assertEquals(0, RotorAndMaintenanceMath.scaledRecoveryCount(5, 0));
        assertEquals(0, RotorAndMaintenanceMath.scaledRecoveryCount(5, -2));
        assertEquals(1, RotorAndMaintenanceMath.scaledRecoveryCount(1, 1));
        assertEquals(12, RotorAndMaintenanceMath.scaledRecoveryCount(3, 4));
        assertEquals(1024, RotorAndMaintenanceMath.scaledRecoveryCount(64, 16));
        assertEquals(Integer.MAX_VALUE - 1,
                RotorAndMaintenanceMath.scaledRecoveryCount(Integer.MAX_VALUE - 1, 1));
        assertEquals(Integer.MAX_VALUE, RotorAndMaintenanceMath.scaledRecoveryCount(Integer.MAX_VALUE, 1));
        assertEquals(Integer.MAX_VALUE, RotorAndMaintenanceMath.scaledRecoveryCount(65536, 65536));
        assertEquals(Integer.MAX_VALUE, RotorAndMaintenanceMath.scaledRecoveryCount(Integer.MAX_VALUE, 2));
        assertEquals(Integer.MAX_VALUE,
                RotorAndMaintenanceMath.scaledRecoveryCount(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void mufflerInventorySizeClampsTierBetweenUlvAndUhv() {
        assertEquals(1, RotorAndMaintenanceMath.mufflerInventorySize(-5));
        assertEquals(1, RotorAndMaintenanceMath.mufflerInventorySize(-1));
        assertEquals(1, RotorAndMaintenanceMath.mufflerInventorySize(0));
        assertEquals(4, RotorAndMaintenanceMath.mufflerInventorySize(1));
        assertEquals(9, RotorAndMaintenanceMath.mufflerInventorySize(2));
        assertEquals(81, RotorAndMaintenanceMath.mufflerInventorySize(8));
        assertEquals(100, RotorAndMaintenanceMath.mufflerInventorySize(9));
        assertEquals(100, RotorAndMaintenanceMath.mufflerInventorySize(10));
        assertEquals(100, RotorAndMaintenanceMath.mufflerInventorySize(14));
    }
}
