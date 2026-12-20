package gregtech.common.metatileentities.multi.electric;

import gregtech.api.recipes.logic.OCResult;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrackingUnitEnergyDiscountTest {

    private static final long[] TEST_EUTS = { -32L, 0L, 1L, 5L, 10L, 120L, Long.MAX_VALUE / 4L };

    @Test
    void coilEnergyPercentClampsNonPositiveTiersToHundredAndHighTiersToTwenty() {
        int[] expected = {
                100, // tier -1
                100, // tier 0 (ULV)
                90,  // tier 1 (LV)
                80,  // tier 2 (MV)
                70,  // tier 3 (HV)
                60,  // tier 4 (EV)
                50,  // tier 5 (IV)
                40,  // tier 6 (LuV)
                30,  // tier 7 (ZPM)
                20,  // tier 8 (UV)
                20,  // tier 9 (UHV)
                20,  // tier 10 (UEV)
                20,  // tier 11 (UIV)
                20,  // tier 12 (UXV)
                20,  // tier 13 (OpV)
                20   // tier 14 (MAX)
        };
        for (int tier = -1; tier <= 14; tier++) {
            assertEquals(expected[tier + 1], MetaTileEntityCrackingUnit.getCoilEnergyPercent(tier), "tier=" + tier);
        }
        assertEquals(100, MetaTileEntityCrackingUnit.getCoilEnergyPercent(Integer.MIN_VALUE));
        assertEquals(20, MetaTileEntityCrackingUnit.getCoilEnergyPercent(Integer.MAX_VALUE));
    }

    @Test
    void nonPositiveEutOrNonPositiveCoilTierReturnsOriginalValue() {
        for (int tier = -1; tier <= 14; tier++) {
            assertEquals(-32L, MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(-32L, tier));
            assertEquals(0L, MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(0L, tier));
        }
        for (long eut : TEST_EUTS) {
            assertEquals(eut, MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(eut, -1));
            assertEquals(eut, MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(eut, 0));
        }
    }

    @Test
    void exactIntegerRoundingAndTwentyPercentFloorForSmallAndStandardEut() {
        long[] expectedFor5 = { 4, 4, 3, 3, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1 };
        long[] expectedFor6 = { 5, 4, 4, 3, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2 };
        long[] expectedFor10 = { 9, 8, 7, 6, 5, 4, 3, 2, 2, 2, 2, 2, 2, 2 };
        long[] expectedFor120 = { 108, 96, 84, 72, 60, 48, 36, 24, 24, 24, 24, 24, 24, 24 };

        for (int tier = 1; tier <= 14; tier++) {
            assertEquals(1L, MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(1L, tier));
            assertEquals(expectedFor5[tier - 1], MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(5L, tier));
            assertEquals(expectedFor6[tier - 1], MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(6L, tier));
            assertEquals(expectedFor10[tier - 1], MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(10L, tier));
            assertEquals(expectedFor120[tier - 1], MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(120L, tier));
        }
    }

    @Test
    void fullTierAndEutMatrixMatchesBigIntegerWithoutOverflowAndEnforcesFloor() {
        long[] matrix = { -32L, 0L, 1L, 5L, 10L, 120L, Long.MAX_VALUE / 4L, Long.MAX_VALUE };
        for (int tier = -1; tier <= 14; tier++) {
            for (long eut : matrix) {
                long actual = MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(eut, tier);
                long expected = referenceDiscount(eut, tier);
                assertEquals(expected, actual, "eut=" + eut + ", tier=" + tier);
                if (eut > 0L) {
                    assertTrue(actual >= 1L);
                    BigInteger fiveTimesActual = BigInteger.valueOf(actual).multiply(BigInteger.valueOf(5L));
                    assertTrue(fiveTimesActual.compareTo(BigInteger.valueOf(eut)) >= 0,
                            "20% floor violated for eut=" + eut + ", tier=" + tier);
                }
            }
        }
    }

    @Test
    void ocResultOverloadDiscountsEutAndPositiveParallelEutOnly() {
        OCResult single = new OCResult();
        single.init(120L, 80);
        MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(single, 8);
        assertEquals(24L, single.eut());
        assertEquals(24L, single.parallelEUt());
        assertEquals(80, single.duration());
        assertEquals(0, single.parallel());

        OCResult subTick = new OCResult();
        subTick.init(120L, 1, 2, 480L);
        MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(subTick, 10);
        assertEquals(24L, subTick.eut());
        assertEquals(96L, subTick.parallelEUt());

        OCResult nonPositiveParallel = new OCResult();
        nonPositiveParallel.init(120L, 20, 0, 0L);
        MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(nonPositiveParallel, 8);
        assertEquals(24L, nonPositiveParallel.eut());
        assertEquals(0L, nonPositiveParallel.parallelEUt());

        OCResult tierZero = new OCResult();
        tierZero.init(120L, 20, 2, 480L);
        MetaTileEntityCrackingUnit.applyCoilEnergyDiscount(tierZero, 0);
        assertEquals(120L, tierZero.eut());
        assertEquals(480L, tierZero.parallelEUt());
    }

    private static long referenceDiscount(long eut, int coilTier) {
        if (eut <= 0L || coilTier <= 0) {
            return eut;
        }
        int percent = MetaTileEntityCrackingUnit.getCoilEnergyPercent(coilTier);
        BigInteger bigEut = BigInteger.valueOf(eut);
        BigInteger scaled = bigEut.multiply(BigInteger.valueOf(percent)).divide(BigInteger.valueOf(100L));
        BigInteger minimum = bigEut.add(BigInteger.valueOf(4L)).divide(BigInteger.valueOf(5L));
        return scaled.max(minimum).max(BigInteger.ONE).longValueExact();
    }
}
