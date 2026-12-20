package gregtech.api.pattern.casing;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeclarativePatternHelperPropertyTest {

    @Property(tries = 100)
    void computeMinCasingsStaysBoundedAndHonorsUnboundedSentinel(
            @ForAll @IntRange(min = 0, max = 500) int totalSlots,
            @ForAll @IntRange(min = -5, max = 500) int explicitMin,
            @ForAll @Size(max = 8) List<@IntRange(min = -2, max = 200) Integer> maxList) {
        int[] maxCounts = maxList.stream().mapToInt(Integer::intValue).toArray();
        int actual = DeclarativePatternHelper.computeMinCasings(totalSlots, explicitMin, maxCounts);
        int floor = Math.max(0, explicitMin);
        assertTrue(actual >= floor);
        boolean hasUnbounded = maxList.stream().anyMatch(v -> v < 0);
        if (hasUnbounded) {
            assertEquals(floor, actual);
            return;
        }
        long sum = maxList.stream().mapToLong(Integer::longValue).sum();
        long expectedAuto = Math.max(0L, totalSlots) - Math.min(Math.max(0L, totalSlots), sum);
        assertEquals(Math.max(floor, (int) expectedAuto), actual);
    }

    @Property(tries = 100)
    void computeMinCasingsNeverOverflowsOnHugePositiveMaxCounts(
            @ForAll @IntRange(min = 0, max = 2000) int totalSlots,
            @ForAll @IntRange(min = 0, max = 2000) int explicitMin) {
        int[] huge = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE};
        assertEquals(explicitMin, DeclarativePatternHelper.computeMinCasings(totalSlots, explicitMin, huge));
    }

    @Property(tries = 100)
    void computeEnergyIoMaxTotalPreservesSentinelAndSaturates(
            @ForAll int maxPerType) {
        int actual = DeclarativePatternHelper.computeEnergyIoMaxTotal(maxPerType);
        if (maxPerType < 0) {
            assertEquals(-1, actual);
        } else {
            long doubled = Math.min(Integer.MAX_VALUE, maxPerType * 2L);
            assertEquals((int) doubled, actual);
            assertTrue(actual >= 0);
        }
    }
}
