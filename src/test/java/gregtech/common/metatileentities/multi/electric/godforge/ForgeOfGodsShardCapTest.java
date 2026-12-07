package gregtech.common.metatileentities.multi.electric.godforge;

import gregtech.common.metatileentities.multi.electric.godforge.util.GodforgeMath;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ForgeOfGodsShardCapTest {

    @Test
    void maxAbsorbableShardsIsBoundedByReclaimableEjectedShards() {
        int activeUpgradeCost = 12;
        int shardsSpent = 20;
        int shardsAvailable = 5;

        int maxAbsorb = GodforgeMath.calculateMaxAbsorbableGravitonShards(
                shardsSpent, activeUpgradeCost, shardsAvailable);

        assertEquals(8, maxAbsorb);
        assertEquals(0, GodforgeMath.calculateMaxAbsorbableGravitonShards(
                activeUpgradeCost, activeUpgradeCost, shardsAvailable));
        assertEquals(0, GodforgeMath.calculateMaxAbsorbableGravitonShards(
                activeUpgradeCost - 5, activeUpgradeCost, shardsAvailable));
    }

    @Test
    void maxAbsorbableShardsRespectsAvailableIntMaxHeadroom() {
        int activeUpgradeCost = 4;
        int shardsSpent = 100;
        int shardsAvailable = Integer.MAX_VALUE - 3;

        int maxAbsorb = GodforgeMath.calculateMaxAbsorbableGravitonShards(
                shardsSpent, activeUpgradeCost, shardsAvailable);

        assertEquals(3, maxAbsorb);
        assertEquals(0, GodforgeMath.calculateMaxAbsorbableGravitonShards(
                shardsSpent, activeUpgradeCost, Integer.MAX_VALUE));
    }
}
