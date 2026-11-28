package gregtech.api.pattern;

import net.minecraft.util.math.BlockPos;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable successful result for one compiled structure piece.
 */
public final class PieceEvaluationResult {

    private static final long FINGERPRINT_SEED = 0x9E3779B97F4A7C15L;

    public enum Status {
        ACTIVE_MATCHED,
        OPTIONAL_UNMATCHED,
        INACTIVE
    }

    @NotNull
    private final StructurePiece piece;
    @NotNull
    private final Status status;
    @Nullable
    private final BlockPos resolvedCenter;
    @NotNull
    private final int[] repetitions;
    @NotNull
    private final LongSet formedPositions;
    @NotNull
    private final LongSet watchedPositions;
    @Nullable
    private final PieceRuntime.Publication matcherPublication;
    @NotNull
    private final StructureContribution contribution;
    private final long semanticFingerprint;
    @NotNull
    private final long[] aspectFingerprints;

    private PieceEvaluationResult(@NotNull StructurePiece piece,
                                  @NotNull Status status,
                                  @Nullable BlockPos resolvedCenter,
                                  @NotNull int[] repetitions,
                                  @NotNull LongSet formedPositions,
                                  @NotNull LongSet watchedPositions,
                                  @Nullable PieceRuntime.Publication matcherPublication,
                                  @NotNull StructureContribution contribution) {
        this.piece = piece;
        this.status = status;
        this.resolvedCenter = resolvedCenter == null ? null : resolvedCenter.toImmutable();
        this.repetitions = repetitions.clone();
        this.formedPositions = immutableLongSet(formedPositions);
        this.watchedPositions = immutableLongSet(watchedPositions);
        this.matcherPublication = matcherPublication;
        this.contribution = contribution;
        this.aspectFingerprints = computeAspectFingerprints();
        this.semanticFingerprint = aspectFingerprints[PieceDependencyAspect.ANY_RESULT.ordinal()];
    }

    @NotNull
    public static PieceEvaluationResult activeMatched(
            @NotNull StructurePiece piece,
            @NotNull BlockPos resolvedCenter,
            @Nullable int[] repetitions,
            @NotNull LongSet formedPositions,
            @NotNull LongSet watchedPositions,
            @NotNull StructureContribution contribution) {
        return activeMatched(
                piece, resolvedCenter, repetitions, formedPositions, watchedPositions,
                (PieceRuntime.Publication) null, contribution);
    }

    @NotNull
    public static PieceEvaluationResult activeMatchedWithRuntime(
            @NotNull StructurePiece piece,
            @NotNull BlockPos resolvedCenter,
            @Nullable int[] repetitions,
            @NotNull LongSet formedPositions,
            @NotNull LongSet watchedPositions,
            @NotNull PieceRuntime runtime,
            @NotNull StructureContribution contribution) {
        return activeMatched(
                piece, resolvedCenter, repetitions, formedPositions, watchedPositions,
                runtime.capturePublication(), contribution);
    }

    @NotNull
    static PieceEvaluationResult activeMatched(
            @NotNull StructurePiece piece,
            @NotNull BlockPos resolvedCenter,
            @Nullable int[] repetitions,
            @NotNull LongSet formedPositions,
            @NotNull LongSet watchedPositions,
            @Nullable PieceRuntime.Publication matcherPublication,
            @NotNull StructureContribution contribution) {
        return new PieceEvaluationResult(
                piece, Status.ACTIVE_MATCHED, resolvedCenter,
                repetitions == null ? new int[0] : repetitions,
                formedPositions, watchedPositions, matcherPublication, contribution);
    }

    @NotNull
    public static PieceEvaluationResult inactive(@NotNull StructurePiece piece) {
        return new PieceEvaluationResult(
                piece, Status.INACTIVE, null, new int[0],
                LongSets.EMPTY_SET, LongSets.EMPTY_SET, null, StructureContribution.empty());
    }

    /**
     * Result for an optional fixed piece whose pattern is currently absent.
     * It contributes no formed blocks or abilities, but retains its complete
     * candidate volume as watched positions for event-driven rechecks.
     */
    @NotNull
    public static PieceEvaluationResult optionalUnmatched(
            @NotNull StructurePiece piece,
            @NotNull LongSet watchedPositions) {
        if (!piece.isOptional()) {
            throw new IllegalArgumentException(
                    "Only optional pieces may produce an optional-unmatched result: " + piece.getName());
        }
        return new PieceEvaluationResult(
                piece, Status.OPTIONAL_UNMATCHED, null, new int[0],
                LongSets.EMPTY_SET, watchedPositions, null, StructureContribution.empty());
    }

    @NotNull
    public StructurePiece getPiece() {
        return piece;
    }

    @NotNull
    public Status getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == Status.ACTIVE_MATCHED;
    }

    public boolean isOptionalUnmatched() {
        return status == Status.OPTIONAL_UNMATCHED;
    }

    @Nullable
    public BlockPos getResolvedCenter() {
        return resolvedCenter;
    }

    @NotNull
    public int[] getRepetitions() {
        return repetitions.clone();
    }

    @NotNull
    public LongSet getFormedPositions() {
        return formedPositions;
    }

    @NotNull
    public LongSet getWatchedPositions() {
        return watchedPositions;
    }

    @NotNull
    public StructureContribution getContribution() {
        return contribution;
    }

    public long getSemanticFingerprint() {
        return semanticFingerprint;
    }

    public long getAspectFingerprint(@NotNull PieceDependencyAspect aspect) {
        return aspectFingerprints[aspect.ordinal()];
    }

    boolean aspectEquals(@NotNull PieceEvaluationResult other, @NotNull PieceDependencyAspect aspect) {
        if (this == other) {
            return true;
        }
        if (getAspectFingerprint(aspect) != other.getAspectFingerprint(aspect)) {
            return false;
        }
        return switch (aspect) {
            case ACTIVATION -> status == other.status;
            case CENTER -> status == other.status && Objects.equals(resolvedCenter, other.resolvedCenter);
            case REPETITIONS -> status == other.status && Arrays.equals(repetitions, other.repetitions);
            case CONTRIBUTION_VALUE, CONTROLLER_STATE ->
                    status == other.status && contribution.semanticEquals(other.contribution);
            case ANY_RESULT -> semanticallyEquals(other);
        };
    }

    boolean semanticallyEquals(@NotNull PieceEvaluationResult other) {
        if (this == other) {
            return true;
        }
        return semanticFingerprint == other.semanticFingerprint
                && piece == other.piece
                && status == other.status
                && Objects.equals(resolvedCenter, other.resolvedCenter)
                && Arrays.equals(repetitions, other.repetitions)
                && formedPositions.equals(other.formedPositions)
                && watchedPositions.equals(other.watchedPositions)
                && contribution.semanticEquals(other.contribution);
    }

    private long[] computeAspectFingerprints() {
        long[] result = new long[PieceDependencyAspect.values().length];
        long activation = mixInt(FINGERPRINT_SEED, status.ordinal());
        long center = resolvedCenter == null
                ? mixInt(activation, 0)
                : mixLong(mixInt(activation, 1), resolvedCenter.toLong());
        long repetitionsFingerprint = mixInt(activation, repetitions.length);
        for (int rep : repetitions) {
            repetitionsFingerprint = mixInt(repetitionsFingerprint, rep);
        }
        long contributionFingerprint = computeContributionFingerprint(activation, contribution);
        long any = mixLong(activation, center);
        any = mixLong(any, repetitionsFingerprint);
        any = mixLong(any, hashLongSet(formedPositions));
        any = mixLong(any, hashLongSet(watchedPositions));
        any = mixLong(any, contributionFingerprint);

        result[PieceDependencyAspect.ACTIVATION.ordinal()] = activation;
        result[PieceDependencyAspect.CENTER.ordinal()] = center;
        result[PieceDependencyAspect.REPETITIONS.ordinal()] = repetitionsFingerprint;
        result[PieceDependencyAspect.CONTRIBUTION_VALUE.ordinal()] = contributionFingerprint;
        result[PieceDependencyAspect.CONTROLLER_STATE.ordinal()] = contributionFingerprint;
        result[PieceDependencyAspect.ANY_RESULT.ordinal()] = any;
        return result;
    }

    private static long computeContributionFingerprint(long seed, @NotNull StructureContribution contribution) {
        long h = seed;
        h = mixLong(h, hashMap(contribution.getRequirements()));
        h = mixLong(h, hashMap(contribution.getCounts()));
        h = mixLong(h, hashSet(contribution.getParts()));
        h = mixLong(h, hashMap(contribution.getAbilityCounts()));
        h = mixLong(h, hashMap(contribution.getAbilityParts()));
        h = mixLong(h, hashMap(contribution.getCountedAbilityParts()));
        h = mixLong(h, hashBlockPosList(contribution.getVariantActiveBlocks()));
        h = mixLong(h, hashMap(contribution.getTypedEmissions()));
        return h;
    }

    static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    static long mixLong(long acc, long value) {
        return mix64(acc ^ mix64(value));
    }

    private static long mixInt(long acc, int value) {
        return mixLong(acc, value & 0xFFFFFFFFL);
    }

    private static long hashLongSet(@NotNull LongSet set) {
        if (set.isEmpty()) {
            return FINGERPRINT_SEED;
        }
        long sum = 0L;
        long xor = 0L;
        LongIterator iterator = set.iterator();
        while (iterator.hasNext()) {
            long mixed = mix64(iterator.nextLong());
            sum += mixed;
            xor ^= mixed;
        }
        return mixLong(mixLong(mixInt(FINGERPRINT_SEED, set.size()), sum), xor);
    }

    private static long hashMap(@NotNull Map<?, ?> map) {
        if (map.isEmpty()) {
            return FINGERPRINT_SEED;
        }
        long sum = 0L;
        long xor = 0L;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            long entryHash = mixLong(
                    mix64(Objects.hashCode(entry.getKey()) & 0xFFFFFFFFL),
                    Objects.hashCode(entry.getValue()) & 0xFFFFFFFFL);
            sum += entryHash;
            xor ^= entryHash;
        }
        return mixLong(mixLong(mixInt(FINGERPRINT_SEED, map.size()), sum), xor);
    }

    private static long hashSet(@NotNull Set<?> set) {
        if (set.isEmpty()) {
            return FINGERPRINT_SEED;
        }
        long sum = 0L;
        long xor = 0L;
        for (Object item : set) {
            long mixed = mix64(Objects.hashCode(item) & 0xFFFFFFFFL);
            sum += mixed;
            xor ^= mixed;
        }
        return mixLong(mixLong(mixInt(FINGERPRINT_SEED, set.size()), sum), xor);
    }

    private static long hashBlockPosList(@NotNull List<BlockPos> positions) {
        long h = mixInt(FINGERPRINT_SEED, positions.size());
        for (BlockPos pos : positions) {
            h = mixLong(h, pos.toLong());
        }
        return h;
    }

    @NotNull
    private static LongSet immutableLongSet(@NotNull LongSet source) {
        if (source.isEmpty()) {
            return LongSets.EMPTY_SET;
        }
        return LongSets.unmodifiable(new LongOpenHashSet(source));
    }
}
