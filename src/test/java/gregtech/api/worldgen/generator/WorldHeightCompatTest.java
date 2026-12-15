package gregtech.api.worldgen.generator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldHeightCompatTest {

    @Test
    void constantsExposeVanillaAndExtendedWorldHeightBounds() {
        assertEquals(0, WorldHeightCompat.VANILLA_MIN_Y);
        assertEquals(256, WorldHeightCompat.VANILLA_MAX_Y_EXCLUSIVE);
        assertEquals(-64, WorldHeightCompat.FFD_MIN_Y);
        assertEquals(320, WorldHeightCompat.FFD_MAX_Y_EXCLUSIVE);
    }

    @Test
    void scaleToExtendedHeightMapsVanillaAnchorsAndHalfUpRounding() {
        assertEquals(-64, WorldHeightCompat.scaleToExtendedHeight(0));
        assertEquals(-62, WorldHeightCompat.scaleToExtendedHeight(1));
        assertEquals(-61, WorldHeightCompat.scaleToExtendedHeight(2));
        assertEquals(-49, WorldHeightCompat.scaleToExtendedHeight(10));
        assertEquals(32, WorldHeightCompat.scaleToExtendedHeight(64));
        assertEquals(56, WorldHeightCompat.scaleToExtendedHeight(80));
        assertEquals(128, WorldHeightCompat.scaleToExtendedHeight(128));
        assertEquals(224, WorldHeightCompat.scaleToExtendedHeight(192));
        assertEquals(319, WorldHeightCompat.scaleToExtendedHeight(255));
        assertEquals(319, WorldHeightCompat.scaleToExtendedHeight(256));
    }

    @Test
    void scaleToExtendedHeightPreservesUnboundedIntegerSentinels() {
        assertEquals(Integer.MIN_VALUE, WorldHeightCompat.scaleToExtendedHeight(Integer.MIN_VALUE));
        assertEquals(Integer.MAX_VALUE, WorldHeightCompat.scaleToExtendedHeight(Integer.MAX_VALUE));
    }

    @Test
    void scaleToExtendedHeightIsMonotonicAndClampedAcrossOutOfRangeInputs() {
        int previous = WorldHeightCompat.scaleToExtendedHeight(-512);
        assertEquals(WorldHeightCompat.FFD_MIN_Y, previous);

        for (int y = -511; y <= 1024; y++) {
            int mapped = WorldHeightCompat.scaleToExtendedHeight(y);
            assertTrue(mapped >= WorldHeightCompat.FFD_MIN_Y, "below min for y=" + y);
            assertTrue(mapped <= WorldHeightCompat.FFD_MAX_Y_EXCLUSIVE - 1, "above max for y=" + y);
            assertTrue(mapped >= previous, "non-monotonic at y=" + y);
            previous = mapped;
        }
        assertEquals(WorldHeightCompat.FFD_MAX_Y_EXCLUSIVE - 1, previous);
    }

    @Test
    void scaleToExtendedHeightClampsNonSentinelExtremeBoundaries() {
        assertEquals(WorldHeightCompat.FFD_MIN_Y, WorldHeightCompat.scaleToExtendedHeight(-100000));
        assertEquals(WorldHeightCompat.FFD_MIN_Y, WorldHeightCompat.scaleToExtendedHeight(-1431655723));
        assertEquals(WorldHeightCompat.FFD_MIN_Y, WorldHeightCompat.scaleToExtendedHeight(Integer.MIN_VALUE + 1));
        assertEquals(WorldHeightCompat.FFD_MAX_Y_EXCLUSIVE - 1, WorldHeightCompat.scaleToExtendedHeight(100000));
        assertEquals(WorldHeightCompat.FFD_MAX_Y_EXCLUSIVE - 1,
                WorldHeightCompat.scaleToExtendedHeight(Integer.MAX_VALUE - 1));
    }

    @Test
    void nullWorldFallsBackToVanillaBoundsIndependentOfOptionalFfdMod() {
        assertFalse(WorldHeightCompat.isExtended(null));
        assertEquals(WorldHeightCompat.VANILLA_MIN_Y, WorldHeightCompat.minY(null));
        assertEquals(WorldHeightCompat.VANILLA_MAX_Y_EXCLUSIVE, WorldHeightCompat.maxYExclusive(null));
    }
}
