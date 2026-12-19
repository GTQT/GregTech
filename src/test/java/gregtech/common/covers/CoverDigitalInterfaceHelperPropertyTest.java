package gregtech.common.covers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverDigitalInterfaceHelperPropertyTest {

    @Property
    void saturatePerSecondNeverNegativeOrOverflows(
                                                   @ForAll long perTick) {
        long result = CoverDigitalInterfaceHelper.saturatePerSecondFromPerTick(perTick);
        if (perTick <= 0L) {
            assertEquals(0L, result);
        } else if (perTick > Long.MAX_VALUE / 20L) {
            assertEquals(Long.MAX_VALUE, result);
        } else {
            assertEquals(perTick * 20L, result);
        }
    }

    @Property
    void arrowWrapAlwaysLandsInsideValidSlotRange(
                                                  @ForAll @IntRange(min = 0, max = 100) int current,
                                                  @ForAll @IntRange(min = 1, max = 100) int limit,
                                                  @ForAll @IntRange(min = 2, max = 5) int side) {
        int safeCurrent = Math.min(current, limit - 1);
        double localY = 14.0 / 16.0;
        double leftX = side == 3 ? 2.0 / 16.0 : side == 2 ? 14.0 / 16.0 : 0.5;
        double leftZ = side == 4 ? 2.0 / 16.0 : side == 5 ? 14.0 / 16.0 : 0.5;
        int prev = CoverDigitalInterfaceHelper.resolveSlotArrowClick(safeCurrent, limit, side, leftX, localY, leftZ);
        assertTrue(prev >= 0 && prev < limit);

        double rightX = side == 3 ? 14.0 / 16.0 : side == 2 ? 2.0 / 16.0 : 0.5;
        double rightZ = side == 4 ? 14.0 / 16.0 : side == 5 ? 2.0 / 16.0 : 0.5;
        int next = CoverDigitalInterfaceHelper.resolveSlotArrowClick(safeCurrent, limit, side, rightX, localY, rightZ);
        assertTrue(next >= 0 && next < limit);
    }

    @Property
    void formatDisplayAmountNeverThrowsAcrossAllModesAndNonNegativeLongs(
                                                                         @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long value,
                                                                         @ForAll @IntRange(min = 0, max = 4) int mode) {
        String formatted = CoverDigitalInterfaceHelper.formatDisplayAmount(value, mode);
        assertNotNull(formatted);
        assertTrue(!formatted.isEmpty());
    }

    @Property
    void computeBarWidthIsAlwaysFiniteAndAtLeastMinWidth(
                                                         @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long current,
                                                         @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long max) {
        float width = CoverDigitalInterfaceHelper.computeBarWidth(current, max, 0.001f);
        assertTrue(Float.isFinite(width));
        assertTrue(width >= 0.001f);
    }
}
