package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PowerSubstationStatsMathTest {

    @Test
    void accumulatesBeyondSignedLongWithoutOverflowAndSaturatesLongGetters() {
        PowerSubstationStats stats = new PowerSubstationStats();
        stats.recordEnergyIn(0L);
        stats.recordEnergyIn(-50L);
        stats.recordEnergyOut(0L);
        stats.recordEnergyOut(-25L);
        for (int i = 0; i < 25; i++) {
            stats.recordEnergyIn(Long.MAX_VALUE);
        }
        stats.recordEnergyOut(400L);

        BigInteger expectedNetIn = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(25L));
        assertEquals(expectedNetIn, stats.getNetInLastSec());
        assertEquals(BigInteger.valueOf(400L), stats.getNetOutLastSec());

        stats.tickSecond();
        assertEquals(BigInteger.ZERO, stats.getNetInLastSec());
        assertEquals(BigInteger.ZERO, stats.getNetOutLastSec());
        assertEquals(expectedNetIn.divide(BigInteger.valueOf(20L)), stats.getAverageInLastSec());
        assertEquals(BigInteger.valueOf(20L), stats.getAverageOutLastSec());
        assertEquals(Long.MAX_VALUE, stats.getAverageInLastSecLong());
        assertEquals(20L, stats.getAverageOutLastSecLong());

        stats.recordEnergyIn(100L);
        stats.recordEnergyOut(200L);
        stats.reset();
        assertEquals(BigInteger.ZERO, stats.getNetInLastSec());
        assertEquals(BigInteger.ZERO, stats.getNetOutLastSec());
        assertEquals(BigInteger.ZERO, stats.getAverageInLastSec());
        assertEquals(BigInteger.ZERO, stats.getAverageOutLastSec());
        assertEquals(0L, stats.getAverageOutLastSecLong());
    }

    @Test
    void clampToNonNegativeLongSaturatesTwoToTheSixtyThirdAndAbove() {
        assertEquals(0L, PowerSubstationStats.clampToNonNegativeLong(null));
        assertEquals(0L, PowerSubstationStats.clampToNonNegativeLong(BigInteger.valueOf(-1L)));
        assertEquals(0L, PowerSubstationStats.clampToNonNegativeLong(BigInteger.ZERO));
        assertEquals(123_456L, PowerSubstationStats.clampToNonNegativeLong(BigInteger.valueOf(123_456L)));
        assertEquals(Long.MAX_VALUE - 1L,
                PowerSubstationStats.clampToNonNegativeLong(BigInteger.valueOf(Long.MAX_VALUE - 1L)));
        assertEquals(Long.MAX_VALUE,
                PowerSubstationStats.clampToNonNegativeLong(BigInteger.valueOf(Long.MAX_VALUE)));
        assertEquals(Long.MAX_VALUE,
                PowerSubstationStats.clampToNonNegativeLong(BigInteger.ONE.shiftLeft(63)));
        assertEquals(Long.MAX_VALUE,
                PowerSubstationStats.clampToNonNegativeLong(BigInteger.ONE.shiftLeft(100)));
    }

    @Test
    void timeToFillHandlesZeroNegativeAndOverflowingTwoToSixtyTwoDelta() {
        BigInteger stored = BigInteger.valueOf(1_000L);
        BigInteger capacity = BigInteger.ONE.shiftLeft(70).add(stored);
        BigInteger hugeDelta = BigInteger.valueOf(1L << 62);

        assertNull(PowerSubstationStats.computeTimeToFillSeconds(
                stored, capacity, BigInteger.valueOf(50L), BigInteger.valueOf(50L)));
        assertNull(PowerSubstationStats.computeTimeToFillSeconds(
                stored, capacity, BigInteger.valueOf(40L), BigInteger.valueOf(50L)));
        assertEquals(BigInteger.ZERO, PowerSubstationStats.computeTimeToFillSeconds(
                capacity, capacity, BigInteger.valueOf(60L), BigInteger.valueOf(50L)));
        assertEquals(BigInteger.ZERO, PowerSubstationStats.computeTimeToFillSeconds(
                capacity.add(BigInteger.valueOf(1_000L)), capacity,
                BigInteger.valueOf(60L), BigInteger.valueOf(50L)));

        BigInteger expected = BigInteger.ONE.shiftLeft(70)
                .divide(hugeDelta.multiply(BigInteger.valueOf(20L)));
        assertEquals(expected, PowerSubstationStats.computeTimeToFillSeconds(
                stored, capacity, hugeDelta.add(BigInteger.TEN), BigInteger.TEN));
    }

    @Test
    void timeToDrainHandlesZeroNegativeAndOverflowingTwoToSixtyTwoDelta() {
        BigInteger hugeDelta = BigInteger.valueOf(1L << 62);
        BigInteger stored = hugeDelta.multiply(BigInteger.valueOf(20L * 45L));

        assertNull(PowerSubstationStats.computeTimeToDrainSeconds(
                stored, BigInteger.valueOf(50L), BigInteger.valueOf(50L)));
        assertNull(PowerSubstationStats.computeTimeToDrainSeconds(
                stored, BigInteger.valueOf(60L), BigInteger.valueOf(50L)));
        assertEquals(BigInteger.ZERO, PowerSubstationStats.computeTimeToDrainSeconds(
                BigInteger.ZERO, BigInteger.TEN, BigInteger.valueOf(20L)));
        assertEquals(BigInteger.ZERO, PowerSubstationStats.computeTimeToDrainSeconds(
                BigInteger.valueOf(-1_000L), BigInteger.TEN, BigInteger.valueOf(20L)));
        assertEquals(BigInteger.valueOf(45L), PowerSubstationStats.computeTimeToDrainSeconds(
                stored, BigInteger.TEN, hugeDelta.add(BigInteger.TEN)));
    }

    @Test
    void formatTimeDisplayCoversEveryDurationBucketAndExactBoundaries() {
        PowerSubstationStats.TimeDisplay negative = PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(-500L));
        assertEquals("gregtech.multiblock.power_substation.time_seconds", negative.translationKey);
        assertEquals("0", negative.formattedAmount);

        assertEquals("gregtech.multiblock.power_substation.time_seconds",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(180L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_minutes",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(181L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_minutes",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(180L * 60L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_hours",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(181L * 60L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_hours",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(72L * 3600L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_days",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(73L * 3600L)).translationKey);
        assertEquals("gregtech.multiblock.power_substation.time_days",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(730L * 86_400L)).translationKey);
        PowerSubstationStats.TimeDisplay years = PowerSubstationStats.formatTimeDisplay(
                BigInteger.valueOf(731L * 86_400L));
        assertEquals("gregtech.multiblock.power_substation.time_years", years.translationKey);
        assertEquals("2", years.formattedAmount);
        assertEquals("gregtech.multiblock.power_substation.time_years",
                PowerSubstationStats.formatTimeDisplay(BigInteger.valueOf(999_999L * 365L * 86_400L)).translationKey);

        PowerSubstationStats.TimeDisplay millionYears = PowerSubstationStats.formatTimeDisplay(
                BigInteger.valueOf(1_000_000L * 365L * 86_400L));
        assertEquals("gregtech.multiblock.power_substation.time_forever", millionYears.translationKey);
        assertNull(millionYears.formattedAmount);

        PowerSubstationStats.TimeDisplay beyondLong = PowerSubstationStats.formatTimeDisplay(
                BigInteger.ONE.shiftLeft(70));
        assertEquals("gregtech.multiblock.power_substation.time_forever", beyondLong.translationKey);
        assertNull(beyondLong.formattedAmount);
    }
}
