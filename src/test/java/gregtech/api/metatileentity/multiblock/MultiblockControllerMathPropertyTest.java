package gregtech.api.metatileentity.multiblock;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockControllerMathPropertyTest {

    @Property
    void heatProgressAlwaysStaysWithinUnitInterval(@ForAll long stored, @ForAll long capacity) {
        double progress = MultiblockControllerMath.heatProgress(stored, capacity);
        assertTrue(progress >= 0.0D && progress <= 1.0D);
    }

    @Property
    void cycleForwardThenReverseReturnsNormalizedIndex(
            @ForAll int current,
            @ForAll @IntRange(min = 1, max = 500) int mapCount) {
        int expected = Math.floorMod(current, mapCount);
        int forward = MultiblockControllerMath.cycleRecipeMapIndex(current, mapCount, false);
        int back = MultiblockControllerMath.cycleRecipeMapIndex(forward, mapCount, true);
        assertTrue(forward >= 0 && forward < mapCount);
        assertEquals(expected, back);
    }

    @Property
    void dynamoTierCheckMatchesExactBigIntegerProduct(
            @ForAll @LongRange(min = 0L, max = 1_000_000_000_000L) long voltage,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long amps,
            @ForAll long eut) {
        boolean actual = MultiblockControllerMath.isDynamoTierTooLow(voltage, amps, eut);
        long expectedMax = voltage == 0L || amps == 0L ? 0L :
                (voltage > Long.MAX_VALUE / amps ? Long.MAX_VALUE : voltage * amps);
        assertEquals(expectedMax < eut, actual);
    }
}
