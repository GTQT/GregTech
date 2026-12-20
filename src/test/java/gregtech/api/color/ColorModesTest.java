package gregtech.api.color;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorModesTest {

    @Test
    void colorModesExposeExpectedDyeAndArgbFlags() {
        assertTrue(ColorMode.DYE.dye());
        assertFalse(ColorMode.DYE.argb());
        assertFalse(ColorMode.ARGB.dye());
        assertTrue(ColorMode.ARGB.argb());
        assertTrue(ColorMode.PREFER_DYE.dye());
        assertTrue(ColorMode.PREFER_DYE.argb());
        assertTrue(ColorMode.PREFER_ARGB.dye());
        assertTrue(ColorMode.PREFER_ARGB.argb());
    }

    @Test
    void colorModeSupportMatchesEveryColorModeAndExposesErrorText() {
        assertTrue(ColorModeSupport.DYE_ONLY.supportsMode(ColorMode.DYE));
        assertFalse(ColorModeSupport.DYE_ONLY.supportsMode(ColorMode.ARGB));
        assertTrue(ColorModeSupport.DYE_ONLY.supportsMode(ColorMode.PREFER_DYE));
        assertTrue(ColorModeSupport.DYE_ONLY.supportsMode(ColorMode.PREFER_ARGB));
        assertFalse(ColorModeSupport.ARGB_ONLY.supportsMode(ColorMode.DYE));
        assertTrue(ColorModeSupport.ARGB_ONLY.supportsMode(ColorMode.ARGB));
        assertTrue(ColorModeSupport.ARGB_ONLY.supportsMode(ColorMode.PREFER_DYE));
        assertTrue(ColorModeSupport.ARGB_ONLY.supportsMode(ColorMode.PREFER_ARGB));
        for (ColorMode mode : ColorMode.values()) {
            assertTrue(ColorModeSupport.EITHER.supportsMode(mode));
        }
        assertEquals("gregtech.color_mode.error.argb", ColorModeSupport.DYE_ONLY.getErrorTranslationKey());
        assertEquals("gregtech.color_mode.error.dye", ColorModeSupport.ARGB_ONLY.getErrorTranslationKey());
        assertEquals("gregtech.color_mode.error.either", ColorModeSupport.EITHER.getErrorTranslationKey());
        assertNotNull(ColorModeSupport.DYE_ONLY.getErrorKey());
        assertNotNull(ColorModeSupport.ARGB_ONLY.getErrorText());
    }
}
