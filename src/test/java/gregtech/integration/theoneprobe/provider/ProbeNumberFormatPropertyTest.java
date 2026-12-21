package gregtech.integration.theoneprobe.provider;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeNumberFormatPropertyTest {

    @Property
    void feDisplayMatchesClampedBigIntegerProduct(
            @ForAll @LongRange(min = 0L, max = 1_000_000_000_000L) long voltage,
            @ForAll @LongRange(min = 0L, max = 10_000_000L) long amperage,
            @ForAll @IntRange(min = 0, max = 100) int ratio) {
        BigInteger exact = BigInteger.valueOf(voltage)
                .multiply(BigInteger.valueOf(amperage))
                .multiply(BigInteger.valueOf(ratio));
        long expected = exact.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0
                ? Long.MAX_VALUE
                : exact.longValue();
        assertEquals(expected, ProbeNumberFormatHelper.toFeDisplay(voltage, amperage, ratio));
    }

    @Property
    void temperatureOpticalAndFuelPercentsStayWithinZeroToHundred(
            @ForAll int currentTemp,
            @ForAll int maxTemp,
            @ForAll double fraction) {
        int tempPct = ProbeNumberFormatHelper.computeTemperaturePercent(currentTemp, maxTemp);
        int optPct = ProbeNumberFormatHelper.toOpticalSignalPercent(fraction);
        int fuelPct = ProbeNumberFormatHelper.toFuelPercent(fraction);

        assertTrue(tempPct >= 0 && tempPct <= 100);
        assertTrue(optPct >= 0 && optPct <= 100);
        assertTrue(fuelPct >= 0 && fuelPct <= 100);
    }

    @Property
    void exactFlagAlwaysDisablesCompactMode(@ForAll long value) {
        assertEquals(false, ProbeNumberFormatHelper.shouldUseCompact(value, true));
        boolean expectedCompact = value >= ProbeNumberFormatHelper.COMPACT_THRESHOLD
                || value <= -ProbeNumberFormatHelper.COMPACT_THRESHOLD;
        assertEquals(expectedCompact, ProbeNumberFormatHelper.shouldUseCompact(value, false));
    }
}
