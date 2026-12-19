package gregtech.api.cover;

import net.minecraft.util.EnumFacing;

import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.DoubleRange;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverUtilPropertyTest {

    @Property
    void coverPlateBoxHasExpectedVolumeAndBounds(@ForAll("sides") EnumFacing side,
                                                 @ForAll @DoubleRange(min = 0.01, max = 1.0) double thickness) {
        Cuboid6 box = CoverUtil.getCoverPlateBox(side, thickness);

        assertTrue(box.min.x >= 0.0 && box.max.x <= 1.0);
        assertTrue(box.min.y >= 0.0 && box.max.y <= 1.0);
        assertTrue(box.min.z >= 0.0 && box.max.z <= 1.0);
        double volume = (box.max.x - box.min.x) * (box.max.y - box.min.y) * (box.max.z - box.min.z);
        assertEquals(thickness, volume, 1e-9);
    }

    @Property
    void coverPlateBoxHugsAttachedSide(@ForAll("sides") EnumFacing side,
                                       @ForAll @DoubleRange(min = 0.01, max = 0.5) double thickness) {
        Cuboid6 box = CoverUtil.getCoverPlateBox(side, thickness);
        double expectedMin = side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1.0 - thickness : 0.0;
        double expectedMax = side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1.0 : thickness;
        switch (side.getAxis()) {
            case X:
                assertEquals(expectedMin, box.min.x, 1e-9);
                assertEquals(expectedMax, box.max.x, 1e-9);
                break;
            case Y:
                assertEquals(expectedMin, box.min.y, 1e-9);
                assertEquals(expectedMax, box.max.y, 1e-9);
                break;
            case Z:
                assertEquals(expectedMin, box.min.z, 1e-9);
                assertEquals(expectedMax, box.max.z, 1e-9);
                break;
        }
    }

    @Property
    void doesCoverCollideIsFalseForNonPositiveThickness(@ForAll("sides") EnumFacing side,
                                                        @ForAll @DoubleRange(min = -2.0, max = 0.0) double thickness) {
        List<IndexedCuboid6> boxes = Collections.singletonList(new IndexedCuboid6("full", Cuboid6.full));
        assertFalse(CoverUtil.doesCoverCollide(side, boxes, thickness));
    }

    @Property
    void doesCoverCollideDetectsCenteredCubeBasedOnThickness(
                                                             @ForAll("sides") EnumFacing side,
                                                             @ForAll @DoubleRange(min = 0.01, max = 0.49) double thickness) {
        Cuboid6 center = new Cuboid6(0.25, 0.25, 0.25, 0.75, 0.75, 0.75);
        List<IndexedCuboid6> boxes = Collections.singletonList(new IndexedCuboid6("center", center));
        boolean collides = CoverUtil.doesCoverCollide(side, boxes, thickness);
        assertEquals(thickness > 0.25, collides);
    }

    @Provide
    Arbitrary<EnumFacing> sides() {
        return Arbitraries.of(EnumFacing.VALUES);
    }
}
