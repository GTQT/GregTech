package gregtech.api;

import gregtech.common.ConfigHolder;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTValuesTest {

    @Test
    void timeAndMaterialUnitConstantsMaintainExactDivisibility() {
        assertEquals(1, GTValues.TICK);
        assertEquals(20, GTValues.SECOND);
        assertEquals(1200, GTValues.MINUTE);
        assertEquals(72000, GTValues.HOUR);
        assertEquals(36000, GTValues.HALF_HOUR);
        assertEquals(18000, GTValues.QUAT_HOUR);
        assertEquals(3628800L, GTValues.M);
        assertEquals(144, GTValues.L);
        assertEquals(-1, GTValues.FALLBACK);
        assertEquals("gregtech", GTValues.MODID);
        assertEquals("GregTech", GTValues.MOD_NAME);
        assertNotNull(GTValues.RNG);

        int[] divisors = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 14, 15, 16, 18, 20, 21, 24, 32, 36, 48, 64, 81 };
        for (int divisor : divisors) {
            assertEquals(0L, GTValues.M % divisor);
        }
    }

    @Test
    void standardVoltageArraysSatisfyExactTierProgression() {
        int count = GTValues.MAX + 1;
        assertEquals(15, count);
        assertEquals(count, GTValues.V.length);
        assertEquals(count, GTValues.VH.length);
        assertEquals(count, GTValues.VA.length);
        assertEquals(count, GTValues.VHA.length);

        for (int tier = 0; tier < count; tier++) {
            long expectedV = 8L << (2 * tier);
            assertEquals(expectedV, GTValues.V[tier]);
            assertEquals(expectedV / 2L, GTValues.VH[tier]);
            int expectedVa = tier == 0 ? 7 : 30 << (2 * (tier - 1));
            assertEquals(expectedVa, GTValues.VA[tier]);
            assertTrue(GTValues.VA[tier] < GTValues.V[tier]);
            int expectedVha = tier == 0 ? 4 : (tier == 1 ? 16 : expectedVa / 2);
            assertEquals(expectedVha, GTValues.VHA[tier]);
        }
    }

    @Test
    void overclockVoltageArraysExtendUpToMaxTrueWithoutTypos() {
        int count = GTValues.MAX_TRUE + 1;
        assertEquals(31, count);
        assertEquals(count, GTValues.VOC.length);
        assertEquals(count, GTValues.VAOC.length);
        assertEquals(7L, GTValues.VAOC[0]);
        assertEquals(Long.MAX_VALUE, GTValues.VOC[GTValues.MAX_TRUE]);

        for (int tier = 0; tier <= GTValues.MAX; tier++) {
            assertEquals(GTValues.V[tier], GTValues.VOC[tier]);
            assertEquals(GTValues.VA[tier], GTValues.VAOC[tier]);
        }
        for (int tier = 1; tier <= GTValues.MAX_TRUE; tier++) {
            if (tier < GTValues.MAX_TRUE) {
                assertEquals(8L << (2 * tier), GTValues.VOC[tier]);
            }
            assertEquals(30L << (2 * (tier - 1)), GTValues.VAOC[tier]);
            assertTrue(GTValues.VAOC[tier] < GTValues.VOC[tier]);
        }
    }

    @Test
    void tierNameColorAndCwtArraysMatchVoltageTierIndices() {
        assertEquals(15, GTValues.VN.length);
        assertEquals(15, GTValues.VNF.length);
        assertEquals(15, GTValues.VC.length);
        assertEquals(15, GTValues.TIER_COLORS.length);
        assertEquals(15, GTValues.VOLTAGE_NAMES.length);
        assertEquals(31, GTValues.VOCN.length);
        assertEquals(31, GTValues.VOCNF.length);
        assertEquals(16, GTValues.CWT.length);

        for (int i = 0; i < GTValues.CWT.length; i++) {
            assertEquals(4 << i, GTValues.CWT[i]);
        }
        for (int i = 0; i <= GTValues.MAX; i++) {
            assertEquals(GTValues.VN[i], GTValues.VOCN[i]);
            assertEquals(GTValues.VNF[i], GTValues.VOCNF[i]);
            assertTrue(GTValues.VC[i] >= 0 && GTValues.VC[i] <= 0xFFFFFF);
            assertTrue(GTValues.TIER_COLORS[i] >= 0 && GTValues.TIER_COLORS[i] <= 0xFFFFFF);
            assertFalse(GTValues.VOLTAGE_NAMES[i].isEmpty());
        }
        for (int i = 1; i <= 16; i++) {
            assertEquals("MAX+" + i, GTValues.VOCN[GTValues.MAX + i]);
            assertTrue(GTValues.VOCNF[GTValues.MAX + i].endsWith(String.valueOf(i)));
        }
    }

    @Test
    void specialEventSuppliersShortCircuitWhenConfigDisabled() {
        boolean original = ConfigHolder.misc.specialEvents;
        try {
            ConfigHolder.misc.specialEvents = false;
            assertFalse(GTValues.FOOLS.get());
            assertFalse(GTValues.XMAS.get());
        } finally {
            ConfigHolder.misc.specialEvents = original;
        }
    }
}
