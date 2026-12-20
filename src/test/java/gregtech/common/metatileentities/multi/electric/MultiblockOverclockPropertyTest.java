package gregtech.common.metatileentities.multi.electric;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockOverclockPropertyTest {

    @Property
    void blastTemperatureIsNonNegativeAndMonotonicInTier(
            @ForAll int coilTemp,
            @ForAll int tierA,
            @ForAll int tierB) {
        int low = Math.min(tierA, tierB);
        int high = Math.max(tierA, tierB);
        int lowResult = MultiblockOverclockHelper.computeBlastTemperature(coilTemp, low);
        int highResult = MultiblockOverclockHelper.computeBlastTemperature(coilTemp, high);
        assertTrue(lowResult >= 0);
        assertTrue(highResult >= lowResult);
    }

    @Property
    void crackingPercentStaysWithinTwentyToHundred(@ForAll int coilTier) {
        long percent = MultiblockOverclockHelper.computeCrackingEnergyPercent(coilTier);
        assertTrue(percent >= 20L);
        assertTrue(percent <= 100L);
        if (coilTier <= 0) {
            assertEquals(100L, percent);
        } else if (coilTier >= 8) {
            assertEquals(20L, percent);
        } else {
            assertEquals(100L - 10L * coilTier, percent);
        }
    }

    @Property
    void scaledPositiveEUtRespectsMachineMinimums(
            @ForAll @LongRange(min = 1L, max = 1_000_000_000_000L) long eut,
            @ForAll int factorParam) {
        long pyro = MultiblockOverclockHelper.scaleLargePyrolyserEUt(eut, factorParam);
        long crack = MultiblockOverclockHelper.scaleCrackingEUt(eut, factorParam);
        assertTrue(pyro >= 1L);
        assertTrue(crack >= (eut + 4L) / 5L);
        assertTrue(pyro <= eut);
        assertTrue(crack <= eut);
    }

    @Property
    void processingArrayOCsStayNonNegativeAndBoundedByTierDelta(
            @ForAll boolean allowed,
            @ForAll int recipeTier,
            @ForAll int machineTier,
            @ForAll int maxTier) {
        int ocs = MultiblockOverclockHelper.computeProcessingArrayOCs(allowed, recipeTier, machineTier, maxTier);
        assertTrue(ocs >= 0);
        if (!allowed) {
            assertEquals(0, ocs);
        } else {
            int safeRecipe = Math.max(0, recipeTier);
            int max = Math.min(machineTier, maxTier);
            assertTrue(ocs <= Math.max(0L, (long) max - (long) safeRecipe));
        }
    }

    @Property
    void smelterDurationAndEUtStayPositive(
            @ForAll int parallel,
            @ForAll int limitOrDiscount) {
        int eut = MultiblockOverclockHelper.getSmelterEUtForParallel(parallel, limitOrDiscount);
        int duration = MultiblockOverclockHelper.getSmelterDurationForParallel(parallel, limitOrDiscount);
        assertTrue(eut >= 4);
        assertTrue(duration >= 1);
        if (parallel <= 0) {
            assertEquals(4, eut);
            assertEquals(1, duration);
        }
    }

    @Property
    void transferRateAndAccumulationNeverUnderflowNegative(
            @ForAll long a,
            @ForAll long b) {
        long rate = MultiblockOverclockHelper.computeMaxTransferRate(a, b);
        long net = MultiblockOverclockHelper.accumulateNetIO(a, b);
        long avg = MultiblockOverclockHelper.computeAverageIO(net);
        assertTrue(rate >= 0L);
        assertTrue(net >= 0L);
        assertTrue(avg >= 0L);
    }

    @Property
    void minerTierStaysInBaseToBasePlusOneRange(
            @ForAll @IntRange(min = 0, max = 14) int baseTier,
            @ForAll @IntRange(min = 0, max = 14) int inputTier) {
        int tier = MultiblockOverclockHelper.computeOverclockedMinerTier(baseTier, inputTier);
        assertTrue(tier >= baseTier);
        assertTrue(tier <= baseTier + 1);
        if (inputTier <= baseTier) {
            assertEquals(baseTier, tier);
        } else {
            assertEquals(baseTier + 1, tier);
        }
    }
}
