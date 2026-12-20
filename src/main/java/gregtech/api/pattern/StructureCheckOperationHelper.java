package gregtech.api.pattern;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java 8 logic helper for {@link StructureCheckOperationService} and
 * {@link StructureDirtyPrecheck}.
 *
 * <p>Deliberately zero-{@code <clinit>} and zero-{@code $SwitchMap}.
 */
public final class StructureCheckOperationHelper {

    public static final int FAILURE_KIND_COUNT_LIMIT = 0;
    public static final int FAILURE_KIND_MISSING_ABILITY = 1;

    private StructureCheckOperationHelper() {}

    /** Return {@code true} when a detached async precheck matches the current baseline generation. */
    public static boolean isDetachedPrecheckApplicable(boolean hasDetachedPrecheck,
                                                       long precheckGeneration,
                                                       long baselineGeneration) {
        return hasDetachedPrecheck && precheckGeneration == baselineGeneration;
    }

    /** Return {@code true} if any dependency aspect along {@code edge} changed between evaluations. */
    public static boolean edgeChanged(@NotNull PieceEvaluationResult oldSource,
                                      @NotNull PieceEvaluationResult newSource,
                                      @NotNull PieceDependencyGraph.Edge edge) {
        if (oldSource == newSource) {
            return false;
        }
        for (PieceDependencyAspect aspect : edge.getAspects()) {
            if (!oldSource.aspectEquals(newSource, aspect)) {
                return true;
            }
        }
        return false;
    }

    /** Propagate changed outgoing aspects from {@code newSource} into {@code recheckPieces}/{@code prunedPieces}. */
    public static void propagateChangedAspects(@NotNull PieceDependencyGraph graph,
                                               @NotNull PieceEvaluationResult oldSource,
                                               @NotNull PieceEvaluationResult newSource,
                                               @NotNull Set<String> recheckPieces,
                                               @NotNull Set<String> prunedPieces) {
        for (PieceDependencyGraph.Edge edge : graph.getOutgoingEdges(newSource.getPiece().getName())) {
            String target = edge.getTargetPiece();
            if (recheckPieces.contains(target)) {
                continue;
            }
            if (edgeChanged(oldSource, newSource, edge)) {
                recheckPieces.add(target);
                prunedPieces.remove(target);
            } else {
                prunedPieces.add(target);
            }
        }
    }

    /** Return {@code true} when a piece qualifies for cached-block reuse probe against its baseline. */
    public static boolean isEligibleForBaselineCacheProbe(boolean isRepeatGroup,
                                                          boolean inOriginalDirtyRoots,
                                                          boolean inExternalDependencyRoots,
                                                          boolean hasIncomingEdges,
                                                          boolean baselineActive,
                                                          @NotNull BlockPos currentCenter,
                                                          @Nullable BlockPos baselineCenter) {
        if (isRepeatGroup || !inOriginalDirtyRoots || inExternalDependencyRoots || hasIncomingEdges || !baselineActive) {
            return false;
        }
        return currentCenter.equals(baselineCenter);
    }

    /** Retain only piece names present in {@code knownPieces}, preserving encounter order. */
    @NotNull
    public static Set<String> filterKnownPieces(@NotNull Set<String> candidates,
                                                @NotNull Set<String> knownPieces) {
        if (candidates.isEmpty() || knownPieces.isEmpty()) {
            return Collections.emptySet();
        }
        LinkedHashSet<String> filtered = new LinkedHashSet<>();
        for (String name : candidates) {
            if (knownPieces.contains(name)) {
                filtered.add(name);
            }
        }
        return filtered.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(filtered);
    }

    /**
     * Compute reused piece count safely clamped to {@code [0, totalPieces]} (P1-30).
     */
    public static int computeReusedPieceCount(int totalPieces, int recheckedPieces) {
        if (totalPieces <= 0) {
            return 0;
        }
        int clampedRechecked = Math.max(0, Math.min(totalPieces, recheckedPieces));
        return totalPieces - clampedRechecked;
    }

    /** Return 1-based depth of {@code pieceName} within {@code orderedPieceNames}, or 0 if absent. */
    public static int activePieceDepth(@NotNull List<String> orderedPieceNames,
                                       @Nullable String pieceName) {
        if (pieceName == null) {
            return 0;
        }
        int index = orderedPieceNames.indexOf(pieceName);
        return index < 0 ? 0 : index + 1;
    }

    /** Classify aggregate failure as {@link #FAILURE_KIND_MISSING_ABILITY} or {@link #FAILURE_KIND_COUNT_LIMIT}. */
    public static int classifyAggregateFailure(boolean missingAbilitiesEmpty) {
        return missingAbilitiesEmpty ? FAILURE_KIND_COUNT_LIMIT : FAILURE_KIND_MISSING_ABILITY;
    }

    /**
     * Merge expected state tokens for {@code watchedPositions} into {@code target}.
     * Returns {@code false} if any watched position is missing or conflicts with an earlier token.
     */
    public static <S> boolean mergeWatchedStates(@NotNull Map<Long, S> target,
                                                 @NotNull Iterable<Long> watchedPositions,
                                                 @NotNull Map<Long, S> sourceStates) {
        for (long posLong : watchedPositions) {
            S state = sourceStates.get(posLong);
            if (state == null) {
                return false;
            }
            S previous = target.putIfAbsent(posLong, state);
            if (previous != null && !previous.equals(state)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Compute min and max immutable {@link BlockPos} corners over packed positions.
     * Returns {@code null} when {@code packedPositions} is empty, else {@code [min, max]}.
     */
    @Nullable
    public static BlockPos[] computePackedBounds(@NotNull Iterable<Long> packedPositions) {
        int minX = 0, minY = 0, minZ = 0;
        int maxX = 0, maxY = 0, maxZ = 0;
        boolean hasAny = false;
        for (long posLong : packedPositions) {
            BlockPos pos = BlockPos.fromLong(posLong);
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            if (!hasAny) {
                minX = maxX = x;
                minY = maxY = y;
                minZ = maxZ = z;
                hasAny = true;
            } else {
                if (x < minX) minX = x;
                if (y < minY) minY = y;
                if (z < minZ) minZ = z;
                if (x > maxX) maxX = x;
                if (y > maxY) maxY = y;
                if (z > maxZ) maxZ = z;
            }
        }
        if (!hasAny) {
            return null;
        }
        return new BlockPos[]{new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ)};
    }

    /** Compare expected and observed state maps for exact key-set and value equality. */
    public static <S> boolean matchesBaseline(@NotNull Map<Long, S> expected,
                                              @NotNull Map<Long, S> observed) {
        if (observed.size() != expected.size()) {
            return false;
        }
        for (Map.Entry<Long, S> entry : expected.entrySet()) {
            S actual = observed.get(entry.getKey());
            if (!entry.getValue().equals(actual)) {
                return false;
            }
        }
        return true;
    }

    /** Helper overload to defensively snapshot an expected map in insertion order. */
    @NotNull
    public static <S> Map<Long, S> copyOrdered(@NotNull Map<Long, S> source) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
