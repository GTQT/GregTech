package gregtech.common.covers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoverDigitalInterfaceRateTest {

    @Test
    void saturatePerSecondClampsNonPositiveValuesToZero() {
        assertEquals(0L, CoverDigitalInterface.saturatePerSecondFromPerTick(Long.MIN_VALUE));
        assertEquals(0L, CoverDigitalInterface.saturatePerSecondFromPerTick(-1L));
        assertEquals(0L, CoverDigitalInterface.saturatePerSecondFromPerTick(0L));
    }

    @Test
    void saturatePerSecondPreservesExactProductUpToThresholdAndSaturatesAbove() {
        long maxExactPerTick = Long.MAX_VALUE / 20L;
        assertEquals(20L, CoverDigitalInterface.saturatePerSecondFromPerTick(1L));
        assertEquals(10_000_000L, CoverDigitalInterface.saturatePerSecondFromPerTick(500_000L));
        assertEquals(maxExactPerTick * 20L, CoverDigitalInterface.saturatePerSecondFromPerTick(maxExactPerTick));
        assertEquals(Long.MAX_VALUE, CoverDigitalInterface.saturatePerSecondFromPerTick(maxExactPerTick + 1L));
        assertEquals(Long.MAX_VALUE, CoverDigitalInterface.saturatePerSecondFromPerTick(1L << 62));
        assertEquals(Long.MAX_VALUE, CoverDigitalInterface.saturatePerSecondFromPerTick(Long.MAX_VALUE));
    }
}
