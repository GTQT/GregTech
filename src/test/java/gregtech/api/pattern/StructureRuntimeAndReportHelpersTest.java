package gregtech.api.pattern;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureRuntimeAndReportHelpersTest {

    @Test
    void runtimeHelperCoversFallbackReason() {
        assertEquals(StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(false, false, true, null, true, true));
        assertEquals(StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(true, true, true, null, true, true));
        assertEquals(StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(true, false, false, null, true, true));
        assertEquals(StructureIncrementalFallbackReason.OPAQUE_ELEMENT,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(
                        true, false, false, StructureIncrementalFallbackReason.OPAQUE_ELEMENT, true, true));
        assertEquals(StructureIncrementalFallbackReason.NO_BASELINE,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(true, false, true, null, false, true));
        assertEquals(StructureIncrementalFallbackReason.ORIENTATION_CHANGED,
                StructureRuntimeHelper.resolveIncrementalFallbackReason(true, false, true, null, true, false));
        assertNull(StructureRuntimeHelper.resolveIncrementalFallbackReason(true, false, true, null, true, true));
    }

    @Test
    void runtimeHelperCoversLogRateLimitAndDirtyRoots() {
        assertTrue(StructureRuntimeHelper.shouldEmitFailureTraceLog(null, "err", -1L, 10L, 50L));
        assertFalse(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "err", -1L, 10L, 50L));
        assertFalse(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "err", -100L, -60L, 50L));
        assertTrue(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "err", -100L, -50L, 50L));
        assertFalse(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "err", 10L, 59L, 50L));
        assertTrue(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "err", 10L, 60L, 50L));
        assertTrue(StructureRuntimeHelper.shouldEmitFailureTraceLog("err", "new", 10L, 11L, 50L));
        Map<String, Integer> raw = new HashMap<>();
        raw.put("b", 2);
        raw.put("zero", 0);
        raw.put("null", null);
        raw.put(null, 5);
        assertEquals(Collections.singletonMap("b", 2), StructureRuntimeHelper.normalizeMissingAbilities(raw));
        assertTrue(StructureRuntimeHelper.normalizeMissingAbilities(Collections.singletonMap("z", 0)).isEmpty());
        assertEquals(2, StructureRuntimeHelper.mergeDirtyRoots(
                Collections.singleton("a"), Collections.singleton("b")).size());
        assertTrue(StructureRuntimeHelper.mergeDirtyRoots(Collections.emptySet(), Collections.emptySet()).isEmpty());
        assertEquals(Collections.singleton("b"),
                StructureRuntimeHelper.mergeDirtyRoots(Collections.emptySet(), Collections.singleton("b")));
    }

    @Test
    void failureReportHelperCoversAllKindsTranslationKeyAndLongOffsets() {
        assertTrue(StructureFailureReportHelper.isTranslationKey("gregtech.multiblock.error"));
        assertFalse(StructureFailureReportHelper.isTranslationKey(null));
        assertFalse(StructureFailureReportHelper.isTranslationKey("Not a key."));
        assertFalse(StructureFailureReportHelper.isTranslationKey("a%b.c"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("a'b.c"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("a\"b.c"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("a:b.c"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("a,b.c"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("nodot"));
        assertFalse(StructureFailureReportHelper.isTranslationKey("trailing."));
        assertFalse(StructureFailureReportHelper.isTranslationKey(""));
        assertFalse(StructureFailureReportHelper.isTranslationKey(".leading"));
        for (StructureFailureTrace.Kind kind : StructureFailureTrace.Kind.values()) {
            assertTrue(StructureFailureReportHelper.kindLangKey(kind)
                    .startsWith("gregtech.multiblock.pattern.failure.kind."));
        }
        assertEquals("gregtech.multiblock.pattern.failure.kind.unknown",
                StructureFailureReportHelper.kindLangKey(null));
        assertEquals("X+4294967294 Y+0 Z+0", StructureFailureReportHelper.formatOffset(
                new BlockPos(Integer.MIN_VALUE + 1, 0, 0), new BlockPos(Integer.MAX_VALUE, 0, 0)));
        assertEquals("-3", StructureFailureReportHelper.formatSigned(-3L));
        assertEquals("", StructureFailureReportHelper.formatPosString(null));
        assertEquals("[X:1 Y:2 Z:3]", StructureFailureReportHelper.formatPosString(new BlockPos(1, 2, 3)));
    }

    @Test
    void failureReportHelperCoversErrorPosCandidatesStackAndOverflow() {
        BlockPos p1 = new BlockPos(1, 2, 3);
        BlockPos p2 = new BlockPos(4, 5, 6);
        assertEquals(p1, StructureFailureReportHelper.resolveErrorPos(p1, p2));
        assertEquals(p2, StructureFailureReportHelper.resolveErrorPos(null, p2));
        assertNull(StructureFailureReportHelper.resolveErrorPos(null, null));
        assertTrue(StructureFailureReportHelper.areCandidatesMatchingPosition(null, p1));
        assertTrue(StructureFailureReportHelper.areCandidatesMatchingPosition(p1, null));
        assertTrue(StructureFailureReportHelper.areCandidatesMatchingPosition(p1, p1));
        assertFalse(StructureFailureReportHelper.areCandidatesMatchingPosition(p1, p2));
        assertEquals("unknown", StructureFailureReportHelper.formatStackDescription(null, ""));
        assertEquals("gt:stone", StructureFailureReportHelper.formatStackDescription("", "gt:stone"));
        assertEquals("Stone (gt:stone)", StructureFailureReportHelper.formatStackDescription("Stone", "gt:stone"));
        assertFalse(StructureFailureReportHelper.shouldIncludeTraceDetail(
                true, StructureFailureTrace.Kind.COUNT_LIMIT, ""));
        assertTrue(StructureFailureReportHelper.shouldIncludeTraceDetail(
                false, StructureFailureTrace.Kind.BLOCK_MISMATCH, "detail"));
        assertTrue(StructureFailureReportHelper.shouldIncludeTraceDetail(
                true, StructureFailureTrace.Kind.COUNT_LIMIT, "exceeded"));
        assertTrue(StructureFailureReportHelper.shouldIncludeTraceDetail(
                true, StructureFailureTrace.Kind.MISSING_ABILITY, "missing"));
        assertFalse(StructureFailureReportHelper.shouldIncludeTraceDetail(
                true, StructureFailureTrace.Kind.BLOCK_MISMATCH, "mismatch"));
        assertEquals(0, StructureFailureReportHelper.computeOverflowCount(0, 4));
        assertEquals(2, StructureFailureReportHelper.computeOverflowCount(6, 4));
        assertEquals("a, b, ...", StructureFailureReportHelper.formatRepresentativeList(
                Arrays.asList("a", "", null, "b")));
    }
}
