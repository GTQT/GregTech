package gregtech.api.pattern;

import gregtech.api.util.RelativeDirection;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure Java 8 logic helper for {@link StructureRuntime}, {@link StructureCheckResult},
 * {@link StructureRuntimeDetectionContext}, and {@link StructureRuntimeDetectionEvaluator}.
 *
 * <p>Deliberately zero-{@code <clinit>} and zero-{@code $SwitchMap}.
 */
public final class StructureRuntimeHelper {

    public static final long FAILURE_TRACE_LOG_INTERVAL_NANOS = 5_000_000_000L;

    private StructureRuntimeHelper() {}

    /**
     * Resolve why incremental checking must fall back to a full check, or {@code null} if eligible.
     */
    @Nullable
    public static StructureIncrementalFallbackReason resolveIncrementalFallbackReason(
            boolean hasDefinition,
            boolean hasRuntimeDetector,
            boolean planEligible,
            @Nullable StructureIncrementalFallbackReason planFallbackReason,
            boolean hasBaseline,
            boolean orientationMatches) {
        if (!hasDefinition || hasRuntimeDetector) {
            return StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE;
        }
        if (!planEligible) {
            return planFallbackReason == null
                    ? StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE
                    : planFallbackReason;
        }
        if (!hasBaseline) {
            return StructureIncrementalFallbackReason.NO_BASELINE;
        }
        if (!orientationMatches) {
            return StructureIncrementalFallbackReason.ORIENTATION_CHANGED;
        }
        return null;
    }

    /** Format fallback diagnostic detail text. */
    @NotNull
    public static String formatFallbackDetail(@NotNull StructureIncrementalFallbackReason reason,
                                              @Nullable String detail) {
        return "fallback=" + reason
                + (detail == null || detail.isEmpty() ? "" : ", detail=" + detail);
    }

    /**
     * Determine whether a failure-trace log entry should be emitted given a monotonic nanosecond
     * clock reading (P1-33). {@code previousSummary == null} indicates no entry has been logged.
     */
    public static boolean shouldEmitFailureTraceLog(@Nullable String previousSummary,
                                                    @NotNull String currentSummary,
                                                    long lastLogNanos,
                                                    long nowNanos,
                                                    long intervalNanos) {
        if (previousSummary == null || !currentSummary.equals(previousSummary)) {
            return true;
        }
        return nowNanos - lastLogNanos >= intervalNanos;
    }

    /** Normalize missing-ability counts to an unmodifiable sorted map containing only {@code > 0}. */
    @NotNull
    public static Map<String, Integer> normalizeMissingAbilities(
            @NotNull Map<?, Integer> missingAbilities) {
        if (missingAbilities.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Integer> sorted = new TreeMap<>();
        for (Map.Entry<?, Integer> entry : missingAbilities.entrySet()) {
            Integer count = entry.getValue();
            if (entry.getKey() != null && count != null && count > 0) {
                sorted.put(entry.getKey().toString(), count);
            }
        }
        return sorted.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(sorted);
    }

    /** Merge pending dirty roots and external-dependency dirty roots into an unmodifiable set. */
    @NotNull
    public static Set<String> mergeDirtyRoots(@NotNull Set<String> pendingDirtyRoots,
                                              @NotNull Set<String> externalDirtyRoots) {
        if (pendingDirtyRoots.isEmpty()) {
            return externalDirtyRoots.isEmpty()
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(externalDirtyRoots));
        }
        LinkedHashSet<String> merged = new LinkedHashSet<>(pendingDirtyRoots);
        merged.addAll(externalDirtyRoots);
        return Collections.unmodifiableSet(merged);
    }

    /** Format a compact description of the runtime's shape and evaluation path. */
    @NotNull
    public static String describeShape(boolean hasDefinition,
                                       boolean hasRuntimeDetector,
                                       boolean hasSingleTemplate,
                                       int pieceCount) {
        String path;
        if (hasDefinition) {
            path = hasRuntimeDetector ? "runtime-detector" : "definition";
        } else {
            path = hasSingleTemplate ? "v3-typed-single" : "v3-typed-pattern";
        }
        return "path=" + path + ", singleTemplate=" + hasSingleTemplate + ", pieces=" + pieceCount;
    }

    /** Return {@code true} when a check fell back from definition checking to active-graph checking. */
    public static boolean usedActiveGraphFallback(boolean hasPlan,
                                                  boolean planEligible,
                                                  @Nullable String tracePath) {
        return hasPlan && !planEligible && "active-graph-fallback".equals(tracePath);
    }

    /** Return {@code true} when a check completed via the incremental evaluator. */
    public static boolean usedIncrementalEvaluator(boolean hasIncrementalResult,
                                                   @Nullable String tracePath) {
        return hasIncrementalResult && "incremental".equals(tracePath);
    }

    /** Append a diagnostic detail suffix using {@code "; "} when both sides are non-empty. */
    @Nullable
    public static String appendDetail(@Nullable String actual, @Nullable String detail) {
        if (detail == null || detail.isEmpty()) {
            return actual;
        }
        if (actual == null || actual.isEmpty()) {
            return detail;
        }
        return actual + "; " + detail;
    }

    /**
     * Transform local coordinates {@code (x, y, z)} into world coordinates relative to
     * {@code controllerPos} using {@link RelativeDirection#setActualRelativeOffset}.
     */
    @NotNull
    public static BlockPos resolveLocalPos(@NotNull BlockPos controllerPos,
                                           @NotNull StructureOrientation orientation,
                                           int x, int y, int z,
                                           @NotNull RelativeDirection charDir,
                                           @NotNull RelativeDirection stringDir,
                                           @NotNull RelativeDirection aisleDir) {
        BlockPos offset = RelativeDirection.setActualRelativeOffset(
                x, y, z,
                orientation.getStructureFront(), orientation.getUp(),
                orientation.isFlipped(),
                new RelativeDirection[]{charDir, stringDir, aisleDir});
        return controllerPos.add(offset);
    }

    /** Format observed world state text, returning {@code "unloaded"} when unloaded. */
    @NotNull
    public static String formatWorldBlockState(boolean isLoaded, @Nullable Object blockState) {
        return isLoaded ? String.valueOf(blockState) : "unloaded";
    }

    /** Resolve expected text for a runtime detector failure, falling back to a default message. */
    @NotNull
    public static String resolveDetectorExpected(@Nullable String expected) {
        return expected == null || expected.isEmpty() ? "runtime detector matched" : expected;
    }

    /** Resolve actual text for a runtime detector failure, falling back to a default message. */
    @NotNull
    public static String resolveDetectorActual(@Nullable String actual) {
        return actual == null || actual.isEmpty() ? "runtime detector rejected the structure" : actual;
    }

    /** Resolve failure position, falling back to {@code controllerPos}. */
    @NotNull
    public static BlockPos resolveFailurePos(@Nullable BlockPos failurePos,
                                             @NotNull BlockPos controllerPos) {
        return (failurePos == null ? controllerPos : failurePos).toImmutable();
    }

    /** Classify a runtime detector failure kind without losing {@code COUNT_LIMIT} errors (P1-36). */
    @NotNull
    public static StructureFailureTrace.Kind resolveDetectorFailureKind(boolean isCountLimitError) {
        return isCountLimitError
                ? StructureFailureTrace.Kind.COUNT_LIMIT
                : StructureFailureTrace.Kind.BLOCK_MISMATCH;
    }

    /** Classify an aggregate validation failure kind. */
    @NotNull
    public static StructureFailureTrace.Kind resolveAggregateFailureKind(boolean missingAbilitiesEmpty) {
        return missingAbilitiesEmpty
                ? StructureFailureTrace.Kind.COUNT_LIMIT
                : StructureFailureTrace.Kind.MISSING_ABILITY;
    }

    /** Resolve expected text for an aggregate failure. */
    @NotNull
    public static String resolveAggregateExpected(@NotNull StructureFailureTrace.Kind kind) {
        return kind == StructureFailureTrace.Kind.MISSING_ABILITY
                ? "required abilities present"
                : "typed contributions satisfied";
    }

    /** Resolve aggregate failure message, falling back to a default message. */
    @NotNull
    public static String resolveAggregateMessage(@Nullable String errorMessage) {
        return errorMessage == null || errorMessage.isEmpty()
                ? "Runtime detector contribution validation failed"
                : errorMessage;
    }

    /** Resolve controller identifier for failure traces, falling back to {@code "unknown"}. */
    @NotNull
    public static String resolveControllerId(@Nullable String metaName) {
        return metaName == null || metaName.isEmpty() ? "unknown" : metaName;
    }
}
