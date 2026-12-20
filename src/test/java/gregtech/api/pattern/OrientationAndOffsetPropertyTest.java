package gregtech.api.pattern;

import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureCompiler;
import gregtech.api.util.RelativeDirection;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class OrientationAndOffsetPropertyTest {

    private static PieceTemplate singleCenterTemplate() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        return new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
    }

    @Provide
    Arbitrary<EnumFacing> horizontals() {
        return Arbitraries.of(EnumFacing.HORIZONTALS);
    }

    @Provide
    Arbitrary<EnumFacing> allFacings() {
        return Arbitraries.of(EnumFacing.values());
    }

    @Property(tries = 100)
    void relativeOffsetIsIsometricAndMatchesRelativeDirectionAcrossAllHorizontals(
            @ForAll("horizontals") EnumFacing front,
            @ForAll("horizontals") EnumFacing up,
            @ForAll boolean flipped,
            @ForAll @IntRange(min = -10, max = 10) int dx,
            @ForAll @IntRange(min = -10, max = 10) int dy,
            @ForAll @IntRange(min = -10, max = 10) int dz) {
        StructureOrientation orient = StructureOrientation.of(front, front, up, flipped, true);
        BlockPos origin = new BlockPos(5, 10, -3);
        BlockPos applied = OffsetMode.RELATIVE.apply(origin, new int[]{dx, dy, dz}, orient);
        BlockPos expected = origin.add(RelativeDirection.setActualRelativeOffset(
                dx, dy, dz, front, up, flipped,
                new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK}));
        assertEquals(expected, applied);
        long distSq = (long) (applied.getX() - 5) * (applied.getX() - 5)
                + (long) (applied.getY() - 10) * (applied.getY() - 10)
                + (long) (applied.getZ() + 3) * (long) (applied.getZ() + 3);
        assertEquals((long) dx * dx + (long) dy * dy + (long) dz * dz, distSq);
    }

    @Property(tries = 100)
    void horizontalRelativePreservesRollContributionAcrossAllFacings(
            @ForAll("allFacings") EnumFacing front,
            @ForAll("horizontals") EnumFacing up,
            @ForAll boolean flipped,
            @ForAll @IntRange(min = -5, max = 5) int dx,
            @ForAll @IntRange(min = -5, max = 5) int dy,
            @ForAll @IntRange(min = -5, max = 5) int dz) {
        StructureOrientation orient = StructureOrientation.of(front, front, up, flipped, true);
        BlockPos horiz = RelativeDirection.setActualRelativeOffset(
                dx, 0, dz, front, up, flipped,
                new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK});
        BlockPos applied = OffsetMode.HORIZONTAL_RELATIVE.apply(BlockPos.ORIGIN, new int[]{dx, dy, dz}, orient);
        assertEquals(horiz.getX(), applied.getX());
        assertEquals(dy + horiz.getY(), applied.getY());
        assertEquals(horiz.getZ(), applied.getZ());
    }

    @Test
    void traversalFreezesMutablePosAndCoversEqualityAndHashCode() {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(1, 2, 3);
        StructureOrientation north = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        StructureOrientation south = StructureOrientation.of(
                EnumFacing.SOUTH, EnumFacing.SOUTH, EnumFacing.UP, false, false);
        StructureCellTraversal t1 = StructureCellTraversal.at(cursor, north);
        cursor.setPos(9, 9, 9);
        assertEquals(new BlockPos(1, 2, 3), t1.getCenterPos());
        assertEquals(north, t1.getOrientation());
        assertSame(t1, t1.withLocalOffset(0, 0, 0));
        assertEquals(t1, t1);
        assertEquals(t1, StructureCellTraversal.at(new BlockPos(1, 2, 3), north));
        assertEquals(t1.hashCode(), StructureCellTraversal.at(new BlockPos(1, 2, 3), north).hashCode());
        assertNotEquals(t1, "not-traversal");
        assertNotEquals(t1, StructureCellTraversal.at(new BlockPos(2, 2, 3), north));
        assertNotEquals(t1, StructureCellTraversal.at(new BlockPos(1, 2, 3), south));
        assertNotEquals(t1, t1.withLocalOffset(1, 0, 0));
        assertNotEquals(t1, t1.withLocalOffset(0, 1, 0));
        assertNotEquals(t1, t1.withLocalOffset(0, 0, 1));
        assertEquals(1, t1.withLocalOffset(1, 2, 3).getXOffset());
        assertEquals(2, t1.withLocalOffset(1, 2, 3).getYOffset());
        assertEquals(3, t1.withLocalOffset(1, 2, 3).getZOffset());
        assertNotEquals(t1.hashCode(), StructureCellTraversal.at(new BlockPos(2, 2, 3), north).hashCode());
        assertNotEquals(t1.hashCode(), StructureCellTraversal.at(new BlockPos(1, 2, 3), south).hashCode());
        assertNotEquals(t1.hashCode(), t1.withLocalOffset(1, 0, 0).hashCode());
        assertNotEquals(t1.hashCode(), t1.withLocalOffset(0, 1, 0).hashCode());
        assertNotEquals(t1.hashCode(), t1.withLocalOffset(0, 0, 1).hashCode());
    }

    @Test
    void dynamicOffsetPieceValidatesStepHandlesFallbacksAndChecksChirality() {
        PieceTemplate tpl = singleCenterTemplate();
        assertThrows(IllegalArgumentException.class, () -> new DynamicOffsetPiece(
                "bad", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null, "base", new int[]{1, 2}));
        DynamicOffsetPiece dyn = new DynamicOffsetPiece(
                "top", tpl, new Vec3i(1, 2, 3), OffsetMode.RELATIVE, null, "base", new int[]{0, 2, 1}, true, true);
        assertTrue(dyn.isOptional() && dyn.hasSnapshotChecker());
        assertEquals("base", dyn.getAnchorPieceName());
        int[] step = dyn.getAnchorStep();
        step[1] = 99;
        assertArrayEquals(new int[]{0, 2, 1}, dyn.getAnchorStep());
        FormedStructureMetadata empty = FormedStructureMetadata.fromCheckResult(
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());
        FormedStructureMetadata prior = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("base", new int[]{3}), Collections.emptyMap(),
                Collections.singletonMap("base", new BlockPos(10, 0, 0)));
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            StructureOrientation o = StructureOrientation.of(f, f, EnumFacing.UP, false, false);
            assertEquals(OffsetMode.RELATIVE.apply(BlockPos.ORIGIN, new int[]{1, 2, 3}, o),
                    dyn.getCenterPos(BlockPos.ORIGIN, o, null));
            assertEquals(OffsetMode.RELATIVE.apply(BlockPos.ORIGIN, new int[]{1, 2, 3}, o),
                    dyn.getCenterPos(BlockPos.ORIGIN, o, empty));
            assertEquals(OffsetMode.RELATIVE.apply(new BlockPos(10, 0, 0), new int[]{1, 8, 6}, o),
                    dyn.getCenterPos(BlockPos.ORIGIN, o, prior));
        }
        assertFalse(dyn.checkOnSnapshot(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN,
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                prior, new PieceRuntime(dyn), new StructureMatchSession()));
    }

    @Test
    void dynamicRepeatGroupPieceValidatesCtorAndHandlesFallbacks() {
        PieceTemplate tpl = singleCenterTemplate();
        assertThrows(IllegalArgumentException.class, () -> new DynamicRepeatGroupPiece(
                "drg", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null,
                new int[]{0}, new int[][]{{1, 2}}, new int[]{1}, null, new int[]{0, 0, 0},
                StructureCompiler.SearchStrategy.SLIDING_1D, "base", new int[]{1, 2}));
        DynamicRepeatGroupPiece drg = new DynamicRepeatGroupPiece(
                "drg", tpl, new Vec3i(0, 1, 0), OffsetMode.ABSOLUTE, null,
                new int[]{0}, new int[][]{{1, 2}}, new int[]{1}, null, new int[]{0, 0, 0},
                StructureCompiler.SearchStrategy.SLIDING_1D, "base", new int[]{0, 2, 0});
        assertTrue(drg.isToolingVisible());
        assertEquals("base", drg.getAnchorPieceName());
        int[] step = drg.getAnchorStep();
        step[1] = 77;
        assertArrayEquals(new int[]{0, 2, 0}, drg.getAnchorStep());
        StructureOrientation north = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        assertEquals(new BlockPos(0, 1, 0), drg.getCenterPos(BlockPos.ORIGIN, north, null));
        assertEquals(new BlockPos(0, 1, 0), drg.getCenterPos(BlockPos.ORIGIN, north,
                FormedStructureMetadata.fromCheckResult(
                        Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap())));
        assertEquals(new BlockPos(5, 3, 0), drg.getCenterPos(BlockPos.ORIGIN, north,
                FormedStructureMetadata.fromCheckResult(Collections.emptyMap(), Collections.emptyMap(),
                        Collections.singletonMap("base", new BlockPos(5, 0, 0)))));
        assertEquals(new BlockPos(5, 7, 0), drg.getCenterPos(BlockPos.ORIGIN, north,
                FormedStructureMetadata.fromCheckResult(Collections.singletonMap("base", new int[]{3}),
                        Collections.emptyMap(), Collections.singletonMap("base", new BlockPos(5, 0, 0)))));
    }
}
