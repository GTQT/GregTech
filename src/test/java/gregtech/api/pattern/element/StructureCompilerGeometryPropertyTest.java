package gregtech.api.pattern.element;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureCompilerGeometryPropertyTest {

    @Provide
    Arbitrary<String[][]> smallPatterns() {
        Arbitrary<String> row = Arbitraries.strings().withChars('A', ' ').ofLength(3);
        return row.list().ofSize(3).map(rows -> rows.toArray(new String[0]))
                .list().ofSize(3).map(aisles -> aisles.toArray(new String[0][]));
    }

    @Property(tries = 100)
    void tensorProductAlwaysImpliesAxisSeparable(@ForAll("smallPatterns") String[][] pattern) {
        int flags = StructureCompilerGeometryHelper.analyzeShapeFlags(pattern, new int[]{0, 1, 2}, c -> true);
        if (StructureCompilerGeometryHelper.isTensorProductFlag(flags)) {
            assertTrue(StructureCompilerGeometryHelper.isAxisSeparableFlag(flags));
        }
    }

    @Property(tries = 100)
    void expandLocalPieceBoundsEnclosesFirstAndLastSlices(
            @ForAll @IntRange(min = -20, max = 20) int origin,
            @ForAll @IntRange(min = 1, max = 5) int dim,
            @ForAll @IntRange(min = 0, max = 4) int center,
            @ForAll @IntRange(min = 1, max = 4) int maxRepeat,
            @ForAll @IntRange(min = -6, max = 6) int step) {
        int safeCenter = Math.min(center, dim - 1);
        int[] bounds = StructureCompilerGeometryHelper.expandLocalPieceBounds(
                origin, origin, origin,
                dim, dim, dim,
                safeCenter, safeCenter, safeCenter, safeCenter,
                new int[]{0, 1, 2},
                new int[][]{{1, maxRepeat}, {1, maxRepeat}, {1, maxRepeat}},
                new int[]{step, step, step});
        assertTrue(bounds[0] <= bounds[3]);
        assertTrue(bounds[1] <= bounds[4]);
        assertTrue(bounds[2] <= bounds[5]);
        int lastShift = step * (maxRepeat - 1);
        int slice0 = origin - safeCenter;
        int sliceLast = origin + dim - 1 - safeCenter + lastShift;
        assertTrue(bounds[0] <= slice0 && bounds[0] <= origin - safeCenter + lastShift);
        assertTrue(bounds[3] >= origin + dim - 1 - safeCenter && bounds[3] >= sliceLast);
    }
}
