package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureIndexExclusionsAndExternalDepsTest {

    private static StructurePiece makePiece(String name) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
    }

    @Test
    void positionIndexValidatesSizeOrderAndDefensivelyCopiesOwnerBits() {
        StructurePiece p = makePiece("core");
        StructurePiece other = makePiece("other");
        MultiPiecePattern pattern = new MultiPiecePattern(Collections.singletonList(p));
        MultiPiecePattern two = new MultiPiecePattern(Arrays.asList(p, other));
        MultiPiecePattern alt = new MultiPiecePattern(Collections.singletonList(other));

        long formedOnly = new BlockPos(5, 6, 7).toLong();
        long absent = new BlockPos(9, 9, 9).toLong();
        StructureResultTable table = StructureResultTable.builder(pattern)
                .add(PieceEvaluationResult.activeMatched(p, BlockPos.ORIGIN, new int[]{1},
                        new LongOpenHashSet(new long[]{formedOnly}), new LongOpenHashSet(),
                        StructureContribution.empty())).build();
        StructureResultTable twoTable = StructureResultTable.builder(two)
                .add(PieceEvaluationResult.inactive(p)).add(PieceEvaluationResult.inactive(other)).build();
        StructureResultTable altTable = StructureResultTable.builder(alt)
                .add(PieceEvaluationResult.inactive(other)).build();
        assertThrows(IllegalArgumentException.class, () -> StructurePositionIndex.fromResultTable(pattern, twoTable));
        assertThrows(IllegalArgumentException.class, () -> StructurePositionIndex.fromResultTable(pattern, altTable));
        assertIndexContents(StructurePositionIndex.fromResultTable(pattern, table), formedOnly, absent);
    }

    private static void assertIndexContents(StructurePositionIndex index, long formedOnly, long absent) {
        assertTrue(index.getAllWatchedPositions().contains(formedOnly));
        assertEquals(Collections.singleton(formedOnly), index.getAllFormedPositions());
        assertEquals(Collections.singletonList("core"), index.getOwners(formedOnly));
        assertTrue(index.getOwners(absent).isEmpty());
        BitSet bits = index.getOwnerBits(formedOnly);
        assertTrue(bits.get(0));
        bits.clear();
        assertTrue(index.getOwnerBits(formedOnly).get(0));
        assertTrue(index.getOwnerBits(absent).isEmpty());
        assertEquals(1, index.formedPositionCount());
        assertEquals(1, index.watchedPositionCount());
    }

    @Property(tries = 100)
    void exclusionsRoundTripAndIncrementalResultClampsAndExposesFields(
            @ForAll @IntRange(min = 1, max = 50) int idx) {
        String key = StructureExclusions.key(idx);
        assertTrue(StructureExclusions.isExclusionKey(key));
        assertFalse(StructureExclusions.isExclusionKey(null));
        assertEquals(idx, StructureExclusions.indexOf(key));
        assertEquals(-1, StructureExclusions.indexOf(null));
        assertEquals(-1, StructureExclusions.indexOf("coil"));
        assertEquals(-1, StructureExclusions.indexOf("@exclude:0"));
        assertEquals(-1, StructureExclusions.indexOf("@exclude:abc"));
        assertTrue(StructureExclusions.isExcluded(Collections.singletonMap(key, 1), idx));
        assertFalse(StructureExclusions.isExcluded(Collections.singletonMap(key, 0), idx));
        assertFalse(StructureExclusions.isExcluded(Collections.emptyMap(), idx));
        assertFalse(StructureExclusions.isExcluded(null, idx));
        assertFalse(StructureExclusions.isExcluded(Collections.singletonMap(key, 1), 0));

        StructureIncrementalCheckResult inc = new StructureIncrementalCheckResult(
                Collections.singleton("a"), Collections.singleton("a"), -5, -2);
        assertEquals(0, inc.getRecheckedPieces());
        assertEquals(0, inc.getReusedPieces());
        assertTrue(inc.describe().contains("rechecked=0"));
        assertEquals("StructureSessionKey[s:k]", StructureSessionKey.immutable("s:k").toString());
    }

    @Test
    void incrementalCheckResultOverloadsExposeAllDiagnosticFields() {
        StructureIncrementalCheckResult mid = new StructureIncrementalCheckResult(
                Collections.singleton("r"), Collections.singleton("c"),
                Collections.singleton("p"), 2, 3, true, false);
        assertEquals(Collections.singleton("r"), mid.getDirtyRoots());
        assertEquals(Collections.singleton("c"), mid.getDependencyClosure());
        assertEquals(Collections.singleton("p"), mid.getPrunedPieces());
        assertTrue(mid.wasSnapshotPrecheckAttempted());
        assertFalse(mid.didSnapshotPrecheckFail());
        assertFalse(mid.wasSnapshotPrecheckAsynchronous());
        assertEquals(0, mid.getSnapshotPrecheckPositions());

        StructureIncrementalCheckResult full = new StructureIncrementalCheckResult(
                Collections.singleton("r"), Collections.singleton("c"),
                Collections.singleton("p"), 1, 2, 4, 3, 1, true, true, true, -7);
        assertEquals(4, full.getCacheProbeAttempts());
        assertEquals(3, full.getCacheProbeHits());
        assertEquals(1, full.getCacheProbeMisses());
        assertTrue(full.didSnapshotPrecheckFail());
        assertTrue(full.wasSnapshotPrecheckAsynchronous());
        assertEquals(0, full.getSnapshotPrecheckPositions());
    }

    @Test
    void externalKeyValidationAndEqualityCoverAllBranches() {
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencyKey.create("", c -> "a", String::equals));
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencyKey.create("bad", c -> "a", String::equals));
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencyKey.create(":x", c -> "a", String::equals));
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencyKey.create("ns:", c -> "a", String::equals));

        StructureExternalDependencyKey<String> k1 = StructureExternalDependencyKey.create(
                "test:k", c -> "a", String::equals);
        StructureExternalDependencyKey<String> k1Same = StructureExternalDependencyKey.create(
                "test:k", c -> "b", String::equals);
        StructureExternalDependencyKey<String> k2 = StructureExternalDependencyKey.create(
                "test:other", c -> "a", String::equals);
        assertTrue(k1.equivalent("a", "a"));
        assertFalse(k1.equivalent("a", "b"));
        assertEquals(k1, k1);
        assertEquals(k1, k1Same);
        assertEquals(k1.hashCode(), k1Same.hashCode());
        assertNotEquals(k1, "other");
        assertNotEquals(k1, k2);
        assertEquals("test:k", k1.toString());
    }

    @Test
    void externalSnapshotHandlesEmptyAddedRemovedUnchangedAndCollisions() {
        StructureExternalDependencySnapshot emptyA = StructureExternalDependencySnapshot.capture(Collections.emptyList(), null);
        StructureExternalDependencySnapshot emptyB = StructureExternalDependencySnapshot.capture(Collections.emptyList(), null);
        assertTrue(emptyA.getValues().isEmpty());
        assertTrue(emptyA.isEquivalentTo(emptyB));
        int[] box = {1};
        StructureExternalDependencyKey<Integer> k1 = StructureExternalDependencyKey.create("test:k", c -> box[0], Integer::equals);
        StructureExternalDependencyKey<Integer> k2 = StructureExternalDependencyKey.create("test:k", c -> 2, Integer::equals);
        StructureExternalDependencyKey<Integer> extra = StructureExternalDependencyKey.create("test:extra", c -> 9, Integer::equals);
        assertThrows(IllegalArgumentException.class, () -> StructureExternalDependencySnapshot.capture(Arrays.asList(k1, k2), null));
        assertEquals(Integer.valueOf(1), StructureExternalDependencySnapshot.capture(Arrays.asList(k1, k1), null).get(k1));
        StructureExternalDependencySnapshot s1 = StructureExternalDependencySnapshot.capture(Collections.singletonList(k1), null);
        assertEquals(Integer.valueOf(1), s1.get(k1));
        assertNull(s1.get(extra));
        assertTrue(s1.isEquivalentTo(StructureExternalDependencySnapshot.capture(Collections.singletonList(k1), null)));
        box[0] = 2;
        assertEquals(Collections.singleton(k1), StructureExternalDependencySnapshot.capture(Collections.singletonList(k1), null).changedKeys(s1));
        assertEquals(Collections.singleton(k1), s1.changedKeys(emptyA));
        assertEquals(Collections.singleton(k1), emptyA.changedKeys(s1));
        assertEquals(Collections.singleton(extra), StructureExternalDependencySnapshot.capture(Collections.singletonList(extra), null).changedKeys(emptyA));
        assertThrows(IllegalArgumentException.class, () -> s1.changesFrom(StructureExternalDependencySnapshot.capture(Collections.singletonList(k2), null)));
        assertEquals("test:k=1", s1.describe());
    }
}
