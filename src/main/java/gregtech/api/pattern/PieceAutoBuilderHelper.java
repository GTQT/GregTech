package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

/**
 * Pure, bootstrap-free build policy helpers extracted from {@link PieceAutoBuilder},
 * {@link StructureBuildOperationService}, and {@link StructureBuildPlanner}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class PieceAutoBuilderHelper {

    public static final int HINT_TRIGGER_HANDLED = 0;
    public static final int HINT_CONTEXT_FALLBACK = 1;
    public static final int HINT_DONE = 2;

    private PieceAutoBuilderHelper() {}

    public static boolean canEditBuildCell(boolean isDryRun,
                                           boolean spectator,
                                           boolean allowEdit,
                                           @NotNull BooleanSupplier blockModifiable) {
        return isDryRun || (!spectator && allowEdit && blockModifiable.getAsBoolean());
    }

    public static boolean canReplaceBuildTarget(boolean existingReplaceable,
                                                boolean isCreativeBuild,
                                                boolean hasExistingTile,
                                                boolean hasTargetTile,
                                                boolean targetIsAir,
                                                boolean sameBlock) {
        if (existingReplaceable) {
            return true;
        }
        if (!isCreativeBuild || hasExistingTile || hasTargetTile) {
            return false;
        }
        return !targetIsAir && sameBlock;
    }

    public static boolean isQuotaReached(int used, int limit) {
        return limit != -1 && used >= limit;
    }

    /**
     * Passes 1..3 of {@code PieceAutoBuilder#selectCandidateGroup}.
     * Returns the chosen limited-group index {@code 0..count-1} (without mutating counters —
     * caller commits quota increments once placement succeeds), or {@code -1} to fall through to Pass 4.
     */
    public static int selectExplicitLimitedGroup(int count,
                                                 @NotNull int[] minLayer,
                                                 @NotNull int[] maxLayer,
                                                 @NotNull int[] minGlobal,
                                                 @NotNull int[] maxGlobal,
                                                 @NotNull int[] previewCount,
                                                 @NotNull int[] layerUsed,
                                                 @NotNull int[] globalUsed,
                                                 @NotNull IntPredicate hasPlaceableCandidate) {
        // Pass 1: satisfy per-layer minimums while respecting BOTH maxLayer and maxGlobal
        for (int i = 0; i < count; i++) {
            if (minLayer[i] <= 0) continue;
            if (layerUsed[i] >= minLayer[i]
                    || isQuotaReached(layerUsed[i], maxLayer[i])
                    || isQuotaReached(globalUsed[i], maxGlobal[i])) {
                continue;
            }
            if (hasPlaceableCandidate.test(i)) {
                return i;
            }
        }
        // Pass 2: satisfy global minimums while respecting BOTH maxGlobal and maxLayer
        for (int i = 0; i < count; i++) {
            if (minGlobal[i] <= 0) continue;
            if (globalUsed[i] >= minGlobal[i]
                    || isQuotaReached(globalUsed[i], maxGlobal[i])
                    || isQuotaReached(layerUsed[i], maxLayer[i])) {
                continue;
            }
            if (hasPlaceableCandidate.test(i)) {
                return i;
            }
        }
        // Pass 3: satisfy explicit preview counts while respecting BOTH maxGlobal and maxLayer
        for (int i = 0; i < count; i++) {
            if (previewCount[i] <= 0) continue;
            if (globalUsed[i] >= previewCount[i]
                    || isQuotaReached(globalUsed[i], maxGlobal[i])
                    || isQuotaReached(layerUsed[i], maxLayer[i])) {
                continue;
            }
            if (hasPlaceableCandidate.test(i)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isEligibleInPass4(int layerUsed, int maxLayer, int globalUsed, int maxGlobal) {
        return !isQuotaReached(layerUsed, maxLayer) && !isQuotaReached(globalUsed, maxGlobal);
    }

    /**
     * Decide whether {@code PieceAutoBuilder#spawnHints} should stop after the trigger call
     * or invoke context fallback. Never calls context fallback twice when {@code skippedFromContext} is true.
     */
    public static int resolveHintAction(boolean triggerSkipped, boolean skippedFromContext) {
        if (!triggerSkipped) {
            return HINT_TRIGGER_HANDLED;
        }
        return skippedFromContext ? HINT_DONE : HINT_CONTEXT_FALLBACK;
    }

    @NotNull
    public static int[] partitionNonHatch(@NotNull boolean[] isAir, @NotNull boolean[] isHatch) {
        List<Integer> kept = new ArrayList<>();
        for (int i = 0; i < isAir.length; i++) {
            if (!isAir[i] && !isHatch[i]) {
                kept.add(i);
            }
        }
        int[] result = new int[kept.size()];
        for (int i = 0; i < kept.size(); i++) {
            result[i] = kept.get(i);
        }
        return result;
    }

    public static int selectOrientationFacing(int facingCount,
                                              @NotNull IntPredicate isValidAndUnblocked,
                                              @NotNull IntPredicate isValidAndWorldAir) {
        for (int i = 0; i < facingCount; i++) {
            if (isValidAndUnblocked.test(i)) {
                return i;
            }
        }
        for (int i = 0; i < facingCount; i++) {
            if (isValidAndWorldAir.test(i)) {
                return i;
            }
        }
        return -1;
    }

    @NotNull
    public static Map<String, Integer> buildTierChannelValues(@NotNull int[] minRepeats,
                                                              @NotNull int[] maxRepeats,
                                                              @NotNull String[] channelNames,
                                                              int tier) {
        Map<String, Integer> channels = new HashMap<>();
        if (tier <= 0) {
            return channels;
        }
        int length = Math.min(minRepeats.length, Math.min(maxRepeats.length, channelNames.length));
        for (int i = 0; i < length; i++) {
            if (minRepeats[i] == maxRepeats[i]) {
                continue;
            }
            String name = channelNames[i];
            if (name != null) {
                channels.put(name, tier);
            }
        }
        return channels;
    }

    /**
     * Resolve 1-based tooling piece indices to compiled indices (or {@code -1} if invalid),
     * skipping excluded pieces.
     */
    @NotNull
    public static int[] planActiveToolingPieces(int toolingPieceCount,
                                                @NotNull IntPredicate isExcluded,
                                                @NotNull java.util.function.IntUnaryOperator resolveCompiledIndex) {
        List<Integer> planned = new ArrayList<>();
        for (int pieceIndex = 1; pieceIndex <= toolingPieceCount; pieceIndex++) {
            if (isExcluded.test(pieceIndex)) {
                continue;
            }
            planned.add(resolveCompiledIndex.applyAsInt(pieceIndex));
        }
        int[] result = new int[planned.size()];
        for (int i = 0; i < planned.size(); i++) {
            result[i] = planned.get(i);
        }
        return result;
    }

    public static int remapPreferredIndex(int preferredBeforeFilter, @NotNull int[] keptOriginalIndices) {
        if (preferredBeforeFilter < 0) {
            return -1;
        }
        for (int i = 0; i < keptOriginalIndices.length; i++) {
            if (keptOriginalIndices[i] == preferredBeforeFilter) {
                return i;
            }
        }
        return -1;
    }
}
