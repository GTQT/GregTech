package gregtech.common.metatileentities.multi.electric;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryAccumulatorMathPropertyTest {

    @Property
    void computeEuForAmountMatchesBigIntegerClamped(
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long euPerBucket,
            @ForAll @IntRange(min = 1, max = Integer.MAX_VALUE) int amountMb) {
        BigInteger exact = BigInteger.valueOf(euPerBucket)
                .multiply(BigInteger.valueOf(amountMb))
                .divide(BigInteger.valueOf(1000L));
        long expected = exact.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0
                ? Long.MAX_VALUE : exact.longValue();
        assertEquals(expected, BatteryAccumulatorMath.computeEuForAmount(euPerBucket, amountMb));
    }

    @Property
    void computeAmountForEuMatchesBigIntegerClamped(
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long euPerBucket,
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long eu) {
        BigInteger exact = BigInteger.valueOf(eu)
                .multiply(BigInteger.valueOf(1000L))
                .divide(BigInteger.valueOf(euPerBucket));
        int expected = exact.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0
                ? Integer.MAX_VALUE : exact.intValue();
        assertEquals(expected, BatteryAccumulatorMath.computeAmountForEu(euPerBucket, eu));
    }

    @Property
    void chargeDrawNeverOverflowsProgressOrExceedsLimits(
            @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long availableEnergy,
            @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long voltage,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long amperage,
            @ForAll @IntRange(min = 0, max = Integer.MAX_VALUE) int availableMb,
            @ForAll @LongRange(min = 1L, max = Long.MAX_VALUE) long euPerMb,
            @ForAll @LongRange(min = -1000L, max = Long.MAX_VALUE) long progress) {
        long drawn = BatteryAccumulatorMath.computeChargeEnergyToDraw(
                availableEnergy, voltage, amperage, availableMb, euPerMb, progress);
        long safeProgress = Math.max(0L, progress);
        assertTrue(drawn >= 0L);
        assertTrue(drawn <= availableEnergy);
        assertTrue(safeProgress <= Long.MAX_VALUE - drawn);
    }

    @Property
    void progressRatioAndRoundTripEfficiencyStayInValidRanges(
            @ForAll long chargeProgress,
            @ForAll long euNeeded,
            @ForAll @DoubleRange(min = -0.5, max = 1.5) double lossRatio) {
        double ratio = BatteryAccumulatorMath.computeChargeProgressRatio(chargeProgress, euNeeded);
        double efficiency = BatteryAccumulatorMath.computeRoundTripEfficiencyPercent(lossRatio);
        assertTrue(ratio >= 0.0 && ratio <= 1.0);
        assertTrue(efficiency >= 0.0 && efficiency <= 100.0);
        if (lossRatio >= 0.0 && lossRatio < 1.0) {
            double expected = (1.0 - lossRatio) * (1.0 - lossRatio) * 100.0;
            assertEquals(expected, efficiency, 1e-9);
        } else {
            assertEquals(0.0, efficiency);
        }
    }
}
