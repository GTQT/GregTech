package gregtech.common.items.behaviors.monitorplugin;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorPluginMathPropertyTest {

    @Property
    void isValidPacketArrayLength_impliesSafeProduct(
            @ForAll int count,
            @ForAll int readableBytes,
            @ForAll int minBytesPerElem) {
        boolean valid = MonitorPluginMath.isValidPacketArrayLength(count, readableBytes, minBytesPerElem);
        if (valid) {
            assertTrue(count >= 0);
            assertTrue(readableBytes >= 0);
            assertTrue(minBytesPerElem > 0);
            assertTrue((long) count * (long) minBytesPerElem <= (long) readableBytes);
        }
    }

    @Property
    void nextSpinPitch_alwaysStaysInDegreeRange(@ForAll int pitch, @ForAll float spin) {
        int next = MonitorPluginMath.nextSpinPitch(pitch, spin);
        assertTrue(next >= 0);
        assertTrue(next < 360);
    }

    @Property
    void isValidAdvancedConfig_rejectsNonFiniteValues(
            @ForAll float scale,
            @ForAll int rY,
            @ForAll int rX,
            @ForAll float spin) {
        boolean valid = MonitorPluginMath.isValidAdvancedConfig(scale, rY, rX, spin);
        if (valid) {
            assertTrue(Float.isFinite(scale));
            assertTrue(Float.isFinite(spin));
            assertTrue(scale >= 0.3F && scale <= 2.0F);
            assertTrue(rY >= 0 && rY <= 360);
            assertTrue(rX >= -90 && rX <= 90);
            assertTrue(spin >= 0.0F && spin <= 2.0F);
        } else {
            assertFalse(Float.isFinite(scale) && Float.isFinite(spin) &&
                    scale >= 0.3F && scale <= 2.0F &&
                    rY >= 0 && rY <= 360 && rX >= -90 && rX <= 90 &&
                    spin >= 0.0F && spin <= 2.0F);
        }
    }

    @Property
    void isValidTextLine_matchesStrictBounds(@ForAll int line, @ForAll int length) {
        assertEquals(length > 0 && line >= 0 && line < length,
                MonitorPluginMath.isValidTextLine(line, length));
    }

    @Property
    void truncateUrl_neverExceedsMaxLen(
            @ForAll String url,
            @ForAll @IntRange(min = 1, max = 100) int maxLen) {
        String truncated = MonitorPluginMath.truncateUrl(url, maxLen);
        assertTrue(truncated.length() <= maxLen);
        if (url.length() <= maxLen) {
            assertEquals(url, truncated);
        }
    }

    @Property
    void sanitizeScale_alwaysReturnsFiniteBoundedValue(@ForAll float raw) {
        float value = MonitorPluginMath.sanitizeScale(raw, 0.6F);
        assertTrue(Float.isFinite(value));
        assertTrue(value >= 0.3F && value <= 2.0F);
    }
}
