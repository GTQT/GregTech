package gregtech.api.util;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Arrays;
import java.util.List;
import java.util.Map.Entry;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTUtilityMathSpatialStringTest {

    @Test
    void determineWrenchingSideCoversUpDownZonesAndNull() {
        assertNull(GTUtilityMath.determineWrenchingSide(null, 0.5f, 0.5f, 0.5f));
        assertEquals(EnumFacing.UP, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.5f, 0f, 0.5f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.1f, 0f, 0.1f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.1f, 0f, 0.9f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.1f, 0f, 0.5f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.9f, 0f, 0.1f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.9f, 0f, 0.9f));
        assertEquals(EnumFacing.EAST, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.9f, 0f, 0.5f));
        assertEquals(EnumFacing.NORTH, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.5f, 0f, 0.1f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.UP, 0.5f, 0f, 0.9f));
        assertEquals(EnumFacing.UP, GTUtilityMath.determineWrenchingSide(EnumFacing.DOWN, 0.1f, 0f, 0.1f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.DOWN, 0.25f, 0f, 0.75f));
    }

    @Test
    void determineWrenchingSideCoversNorthSouthAndEastWestZones() {
        assertEquals(EnumFacing.NORTH, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.5f, 0.5f, 0f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.1f, 0.1f, 0f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.1f, 0.9f, 0f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.1f, 0.5f, 0f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.9f, 0.1f, 0f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.9f, 0.9f, 0f));
        assertEquals(EnumFacing.EAST, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.9f, 0.5f, 0f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.5f, 0.1f, 0f));
        assertEquals(EnumFacing.UP, GTUtilityMath.determineWrenchingSide(EnumFacing.NORTH, 0.5f, 0.9f, 0f));
        assertEquals(EnumFacing.EAST, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.5f, 0.5f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.1f, 0.1f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.9f, 0.1f));
        assertEquals(EnumFacing.NORTH, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.5f, 0.1f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.1f, 0.9f));
        assertEquals(EnumFacing.WEST, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.9f, 0.9f));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.5f, 0.9f));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.1f, 0.5f));
        assertEquals(EnumFacing.UP, GTUtilityMath.determineWrenchingSide(EnumFacing.EAST, 0f, 0.9f, 0.5f));
    }

    @Test
    void facingToNeighborAndPosEqualityIdentifyUnitSteps() {
        BlockPos origin = new BlockPos(1, 2, 3);
        assertEquals(EnumFacing.EAST, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(2, 2, 3)));
        assertEquals(EnumFacing.WEST, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(0, 2, 3)));
        assertEquals(EnumFacing.UP, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 3, 3)));
        assertEquals(EnumFacing.DOWN, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 1, 3)));
        assertEquals(EnumFacing.SOUTH, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 2, 4)));
        assertEquals(EnumFacing.NORTH, GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 2, 2)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, origin));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(3, 2, 3)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(2, 3, 3)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(2, 2, 4)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 3, 4)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 4, 3)));
        assertNull(GTUtilityMath.getFacingToNeighbor(origin, new BlockPos(1, 2, 5)));
        assertTrue(GTUtilityMath.arePosEqual(origin, new BlockPos(1, 2, 3)));
        assertFalse(GTUtilityMath.arePosEqual(origin, new BlockPos(2, 2, 3)));
        assertFalse(GTUtilityMath.arePosEqual(origin, new BlockPos(1, 3, 3)));
        assertFalse(GTUtilityMath.arePosEqual(origin, new BlockPos(1, 2, 4)));
    }

    @Test
    void stringConversionsMapAndElapsedTimeFormatCorrectly() {
        assertArrayEquals(new String[] { "2", "4" }, GTUtilityMath.mapToString(new Integer[] { 1, 2 }, i -> "" + i * 2));
        assertEquals("maraging_steel_300", GTUtilityMath.toLowerCaseUnderscore("maragingSteel300"));
        assertEquals("a_1_b", GTUtilityMath.toLowerCaseUnderscore("a1b"));
        assertEquals("MaragingSteel300", GTUtilityMath.lowerUnderscoreToUpperCamel("maraging_steel_300"));
        assertEquals("", GTUtilityMath.lowerUnderscoreToUpperCamel("___"));
        assertNull(GTUtilityMath.replace(null, 0, 'x'));
        assertEquals("abc", GTUtilityMath.replace("abc", -1, 'x'));
        assertEquals("abc", GTUtilityMath.replace("abc", 3, 'x'));
        assertEquals("axc", GTUtilityMath.replace("abc", 1, 'x'));
        assertEquals("0:05", GTUtilityMath.ticksToElapsedTime(100));
        assertEquals("1:09", GTUtilityMath.ticksToElapsedTime(1380));
        assertEquals("1:10", GTUtilityMath.ticksToElapsedTime(1400));
    }

    @Test
    void durabilityButtonsAndScalesMatchThresholds() {
        assertEquals(0.25, GTUtilityMath.calculateDurabilityFromDamageTaken(25, 100));
        assertEquals(0.25, GTUtilityMath.calculateDurabilityFromRemaining(75, 100));
        assertEquals(1, GTUtilityMath.computeButtonIncrement(false, false, false));
        assertEquals(4, GTUtilityMath.computeButtonIncrement(true, false, false));
        assertEquals(16, GTUtilityMath.computeButtonIncrement(false, true, false));
        assertEquals(64, GTUtilityMath.computeButtonIncrement(false, false, true));
        assertEquals(4096, GTUtilityMath.computeButtonIncrement(true, true, true));
        assertEquals(1.0f, GTUtilityMath.computeAdjustOverlayScale(2));
        assertEquals(0.9f, GTUtilityMath.computeAdjustOverlayScale(3));
        assertEquals(0.8f, GTUtilityMath.computeAdjustOverlayScale(4));
        assertEquals(0.7f, GTUtilityMath.computeAdjustOverlayScale(5));
        assertEquals(1.0f, GTUtilityMath.computeMultiplierKeyScale(9));
        assertEquals(0.8f, GTUtilityMath.computeMultiplierKeyScale(10));
        assertEquals(0.8f, GTUtilityMath.computeMultiplierKeyScale(99));
        assertEquals(0.6f, GTUtilityMath.computeMultiplierKeyScale(100));
        assertEquals(0.6f, GTUtilityMath.computeMultiplierKeyScale(999));
        assertEquals(0.5f, GTUtilityMath.computeMultiplierKeyScale(1000));
    }

    @Test
    void getRandomItemRejectsInvalidWeightsAndSelectsSmallTotals() {
        List<Entry<Integer, String>> small = Arrays.asList(
                new SimpleImmutableEntry<>(1, "a"), new SimpleImmutableEntry<>(3, "b"));
        assertEquals(0, GTUtilityMath.getRandomItem(new Random(0), Arrays.asList(new SimpleImmutableEntry<>(1, "a")), 1));
        assertTrue(GTUtilityMath.getRandomItem(new Random(42), small, 2) >= 0);
        List<Entry<Integer, String>> huge = Arrays.asList(
                new SimpleImmutableEntry<>(Integer.MAX_VALUE, "a"), new SimpleImmutableEntry<>(Integer.MAX_VALUE, "b"));
        long[] seq = { -1L, 5L };
        int[] idx = { 0 };
        Random r = new Random() { @Override public long nextLong() { return seq[idx[0]++]; } };
        assertEquals(0, GTUtilityMath.getRandomItem(r, huge, 2));
        assertEquals(2, idx[0]);
        assertTrue(GTUtilityMath.rectanglesCollide(new java.awt.Rectangle(0, 0, 5, 5), new java.awt.Rectangle(4, 4, 2, 2)));
        assertFalse(GTUtilityMath.rectanglesCollide(new java.awt.Rectangle(0, 0, 5, 5), new java.awt.Rectangle(6, 0, 2, 2)));
        assertFalse(GTUtilityMath.rectanglesCollide(new java.awt.Rectangle(0, 0, 5, 5), new java.awt.Rectangle(0, 6, 2, 2)));
        List<Entry<Integer, String>> zero = Arrays.asList(new SimpleImmutableEntry<>(0, "z"));
        assertThrows(IllegalArgumentException.class, () -> GTUtilityMath.getRandomItem(new Random(0), zero, 1));
        List<Entry<Integer, String>> neg = Arrays.asList(new SimpleImmutableEntry<>(-5, "n"));
        assertThrows(IllegalArgumentException.class, () -> GTUtilityMath.getRandomItem(new Random(0), neg, 1));
    }
}
