package gregtech.api.wireless;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessHudMathTest {

    @Test
    void formatEnergyScalesAcrossAllUnitsAndRoundsHalfUp() {
        assertEquals("0 EU", WirelessHudMath.formatEnergy(BigInteger.ZERO));
        assertEquals("1 EU", WirelessHudMath.formatEnergy(BigInteger.ONE));
        assertEquals("999 EU", WirelessHudMath.formatEnergy(BigInteger.valueOf(999)));
        assertEquals("1 KEU", WirelessHudMath.formatEnergy(BigInteger.valueOf(1000)));
        assertEquals("1.5 KEU", WirelessHudMath.formatEnergy(BigInteger.valueOf(1540)));
        assertEquals("1.6 KEU", WirelessHudMath.formatEnergy(BigInteger.valueOf(1550)));
        assertEquals("1 MEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(6)));
        assertEquals("1 GEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(9)));
        assertEquals("1 TEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(12)));
        assertEquals("1 PEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(15)));
        assertEquals("1 EEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(18)));
        assertEquals("1 ZEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(21)));
        assertEquals("1 YEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(24)));
        assertEquals("1000 YEU", WirelessHudMath.formatEnergy(BigInteger.TEN.pow(27)));
    }

    @Test
    void formatRateHandlesZeroPositiveNegativeAndScaling() {
        assertEquals("0 EU/s", WirelessHudMath.formatRate(BigDecimal.ZERO));
        assertEquals("0 EU/s", WirelessHudMath.formatRate(new BigDecimal("0.00")));
        assertEquals("+500 EU/s", WirelessHudMath.formatRate(BigDecimal.valueOf(500)));
        assertEquals("+1 KEU/s", WirelessHudMath.formatRate(BigDecimal.valueOf(1000)));
        assertEquals("-1.6 KEU/s", WirelessHudMath.formatRate(BigDecimal.valueOf(-1550)));
        assertEquals("+1 MEU/s", WirelessHudMath.formatRate(new BigDecimal(BigInteger.TEN.pow(6))));
        assertEquals("-1 YEU/s", WirelessHudMath.formatRate(new BigDecimal(BigInteger.TEN.pow(24)).negate()));
    }

    @Test
    void formatSignedEnergyHandlesZeroPositiveAndNegative() {
        assertEquals("0 EU", WirelessHudMath.formatSignedEnergy(BigInteger.ZERO));
        assertEquals("+1 EU", WirelessHudMath.formatSignedEnergy(BigInteger.ONE));
        assertEquals("+1.5 KEU", WirelessHudMath.formatSignedEnergy(BigInteger.valueOf(1500)));
        assertEquals("-1.5 KEU", WirelessHudMath.formatSignedEnergy(BigInteger.valueOf(-1500)));
        assertEquals("-500 EU", WirelessHudMath.formatSignedEnergy(BigInteger.valueOf(-500)));
    }

    @Test
    void formatTimedEnergyDiffOmitsDuplicateEuUnit() {
        assertEquals("5m: 0 EU (0 EU/t)",
                WirelessHudMath.formatTimedEnergyDiff("5m: ", BigInteger.ZERO, 6000));
        assertEquals("5m: +12 KEU (+2 EU/t)",
                WirelessHudMath.formatTimedEnergyDiff("5m: ", BigInteger.valueOf(12000), 6000));
        assertEquals("1h: -72 KEU (-1 EU/t)",
                WirelessHudMath.formatTimedEnergyDiff("1h: ", BigInteger.valueOf(-72000), 72000));

        String result = WirelessHudMath.formatTimedEnergyDiff("5m: ", BigInteger.valueOf(1500), 100);
        assertEquals("5m: +1.5 KEU (+15 EU/t)", result);
        assertFalse(result.contains("EU EU"));
    }

    @Test
    void formatTimedComputationDiffFormatsSignAndSuffix() {
        assertEquals("5m: 0 CWU", WirelessHudMath.formatTimedComputationDiff("5m: ", 0));
        assertEquals("5m: +12 CWU", WirelessHudMath.formatTimedComputationDiff("5m: ", 12));
        assertEquals("1h: -7 CWU", WirelessHudMath.formatTimedComputationDiff("1h: ", -7));
        assertEquals("5m: +1 CWU", WirelessHudMath.formatTimedComputationDiff("5m: ", 1));
    }

    @Test
    void formatPercentageAndEnergyPercentageClampAndHandleZeroMax() {
        assertEquals("0.00%", WirelessHudMath.formatPercentage(-0.5));
        assertEquals("0.00%", WirelessHudMath.formatPercentage(0.0));
        assertEquals("56.78%", WirelessHudMath.formatPercentage(0.5678));
        assertEquals("100.00%", WirelessHudMath.formatPercentage(1.5));

        assertEquals("0.00%", WirelessHudMath.formatEnergyPercentage(BigInteger.TEN, BigInteger.ZERO));
        assertEquals("0.00%", WirelessHudMath.formatEnergyPercentage(BigInteger.TEN, BigInteger.valueOf(-5)));
        BigInteger hugeMax = BigInteger.TEN.pow(400);
        BigInteger quarter = hugeMax.divide(BigInteger.valueOf(4));
        assertEquals("25.00%", WirelessHudMath.formatEnergyPercentage(quarter, hugeMax));
    }

    @Test
    void tailWindowHandlesNegativeZeroPartialFullAndExcessCounts() {
        List<String> source = Arrays.asList("a", "b", "c", "d");
        assertTrue(WirelessHudMath.tailWindow(Collections.emptyList(), 5).isEmpty());
        assertTrue(WirelessHudMath.tailWindow(source, -3).isEmpty());
        assertTrue(WirelessHudMath.tailWindow(source, 0).isEmpty());
        assertEquals(Arrays.asList("c", "d"), WirelessHudMath.tailWindow(source, 2));
        assertEquals(source, WirelessHudMath.tailWindow(source, 4));

        List<String> copy = WirelessHudMath.tailWindow(source, 10);
        assertEquals(source, copy);
        copy.clear();
        assertEquals(4, source.size());
    }

    @Test
    void bigDeltaAndIntDeltaComputeNewestMinusOldest() {
        assertEquals(BigInteger.valueOf(70),
                WirelessHudMath.bigDelta(BigInteger.valueOf(30), BigInteger.valueOf(100)));
        assertEquals(BigInteger.valueOf(-40),
                WirelessHudMath.bigDelta(BigInteger.valueOf(100), BigInteger.valueOf(60)));
        assertEquals(BigInteger.ZERO,
                WirelessHudMath.bigDelta(BigInteger.valueOf(50), BigInteger.valueOf(50)));

        assertEquals(15, WirelessHudMath.intDelta(10, 25));
        assertEquals(-15, WirelessHudMath.intDelta(25, 10));
        assertEquals(0, WirelessHudMath.intDelta(12, 12));
    }

    @Test
    void computeDifferenceRatioHandlesZeroStoredAndHugeBigIntegers() {
        assertEquals(0.0,
                WirelessHudMath.computeDifferenceRatio(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO), 1e-12);
        assertEquals(-1.0,
                WirelessHudMath.computeDifferenceRatio(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ONE), 1e-12);
        assertEquals(-0.25,
                WirelessHudMath.computeDifferenceRatio(BigInteger.valueOf(200), BigInteger.valueOf(-50), BigInteger.TEN),
                1e-12);

        BigInteger huge = BigInteger.TEN.pow(400);
        BigInteger half = huge.divide(BigInteger.valueOf(2));
        assertEquals(0.5, WirelessHudMath.computeDifferenceRatio(huge, half, huge), 1e-12);
    }
}
