package gregtech.common.items.behaviors.monitorplugin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorPluginMathTest {

    @Test
    void isValidAdvancedConfig_acceptsBoundsAndRejectsNonFiniteOrOutOfRange() {
        assertTrue(MonitorPluginMath.isValidAdvancedConfig(0.3F, 0, -90, 0.0F));
        assertTrue(MonitorPluginMath.isValidAdvancedConfig(2.0F, 360, 90, 2.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(Float.NaN, 0, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(Float.POSITIVE_INFINITY, 0, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(0.29F, 0, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(2.01F, 0, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, -1, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, 361, 0, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, 0, -91, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, 0, 91, 0.0F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, 0, 0, -0.1F));
        assertFalse(MonitorPluginMath.isValidAdvancedConfig(1.0F, 0, 0, Float.NaN));
    }

    @Test
    void sanitizeScaleAndSpin_returnFallbackForInvalidValues() {
        assertEquals(0.6F, MonitorPluginMath.sanitizeScale(0.0F, 0.6F));
        assertEquals(0.6F, MonitorPluginMath.sanitizeScale(Float.NaN, 0.6F));
        assertEquals(0.6F, MonitorPluginMath.sanitizeScale(3.0F, 0.6F));
        assertEquals(1.2F, MonitorPluginMath.sanitizeScale(1.2F, 0.6F));
        assertEquals(0.0F, MonitorPluginMath.sanitizeSpin(-1.0F, 0.0F));
        assertEquals(0.0F, MonitorPluginMath.sanitizeSpin(Float.POSITIVE_INFINITY, 0.0F));
        assertEquals(1.5F, MonitorPluginMath.sanitizeSpin(1.5F, 0.0F));
    }

    @Test
    void nextSpinPitch_wrapsNegativesAndIgnoresNonFiniteSpin() {
        assertEquals(350, MonitorPluginMath.nextSpinPitch(-10, 0.0F));
        assertEquals(350, MonitorPluginMath.nextSpinPitch(-10, Float.NaN));
        assertEquals(2, MonitorPluginMath.nextSpinPitch(358, 1.0F));
        assertEquals(4, MonitorPluginMath.nextSpinPitch(0, 1.0F));
    }

    @Test
    void computeFakeGuiMouse_mapsCenterAndRejectsInvalidInputs() {
        assertEquals(-1, MonitorPluginMath.computeFakeGuiMouse(0.5D, 0, 100));
        assertEquals(-1, MonitorPluginMath.computeFakeGuiMouse(0.5D, 100, 0));
        assertEquals(-1, MonitorPluginMath.computeFakeGuiMouse(Double.NaN, 176, 166));
        assertEquals(88, MonitorPluginMath.computeFakeGuiMouse(0.5D, 176, 166));
        assertEquals(83, MonitorPluginMath.computeFakeGuiMouse(0.5D, 166, 176));
        assertEquals(100, MonitorPluginMath.computeFakeGuiMouse(0.5D, 200, 200));
    }

    @Test
    void textLineAndPacketArrayLength_enforceStrictBoundsWithoutOverflow() {
        assertFalse(MonitorPluginMath.isValidTextLine(-1, 16));
        assertFalse(MonitorPluginMath.isValidTextLine(16, 16));
        assertFalse(MonitorPluginMath.isValidTextLine(0, 0));
        assertTrue(MonitorPluginMath.isValidTextLine(0, 16));
        assertTrue(MonitorPluginMath.isValidTextLine(15, 16));

        assertTrue(MonitorPluginMath.isValidPacketArrayLength(0, 0, 8));
        assertTrue(MonitorPluginMath.isValidPacketArrayLength(3, 24, 8));
        assertFalse(MonitorPluginMath.isValidPacketArrayLength(4, 24, 8));
        assertFalse(MonitorPluginMath.isValidPacketArrayLength(-1, 24, 8));
        assertFalse(MonitorPluginMath.isValidPacketArrayLength(Integer.MAX_VALUE, 100, 5));
        assertFalse(MonitorPluginMath.isValidPacketArrayLength(1, 10, 0));
    }

    @Test
    void truncateUrl_handlesNullShortExactAndLongStrings() {
        assertEquals("", MonitorPluginMath.truncateUrl(null, 40));
        assertEquals("", MonitorPluginMath.truncateUrl("https://example.com", 0));
        assertEquals("abc", MonitorPluginMath.truncateUrl("abc", 40));
        assertEquals("ab", MonitorPluginMath.truncateUrl("abcdef", 2));
        assertEquals("abcdefg...", MonitorPluginMath.truncateUrl("abcdefghijk", 10));
    }
}
