package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.IntPredicate;

/**
 * Pure, bootstrap-free candidate-selection helpers extracted from {@link StructurePlacementDecision}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructurePlacementDecisionHelper {

    public static final int CHOICE_NONE = 0;
    public static final int CHOICE_INVENTORY_BASE = 1;
    public static final int CHOICE_EXTERNAL_BASE = 1;

    private StructurePlacementDecisionHelper() {}

    public static boolean shouldUseSurvivalSelection(boolean isSurvivalBuild,
                                                       boolean isDryRun,
                                                       boolean isCreativePlayer) {
        return (isSurvivalBuild || isDryRun) && !isCreativePlayer;
    }

    public static int resolveChannelCandidateIndex(int candidateCount,
                                                   @Nullable String channelName,
                                                   @Nullable Map<String, Integer> channelValues) {
        if (candidateCount <= 0 || channelName == null || channelValues == null) {
            return -1;
        }
        Integer cv = channelValues.get(channelName);
        if (cv == null || cv <= 0) {
            return -1;
        }
        int idx = cv - 1;
        return idx < candidateCount ? idx : -1;
    }

    public static int selectPreferredIndex(int channelIndex, int defaultCandidateIndex) {
        return channelIndex >= 0 ? channelIndex : defaultCandidateIndex;
    }

    public static int findRequiredIndex(int count,
                                        int preferredIndex,
                                        @NotNull IntPredicate isStillRequired,
                                        @NotNull IntPredicate isAllowed) {
        if (preferredIndex >= 0 && preferredIndex < count
                && isStillRequired.test(preferredIndex)
                && isAllowed.test(preferredIndex)) {
            return preferredIndex;
        }
        for (int i = 0; i < count; i++) {
            if (isStillRequired.test(i) && isAllowed.test(i)) {
                return i;
            }
        }
        return -1;
    }

    public static int selectPlaceableIndex(int count,
                                           int preferredIndex,
                                           int requiredIndex,
                                           @NotNull IntPredicate canPlace) {
        if (requiredIndex >= 0 && requiredIndex < count) {
            return requiredIndex;
        }
        if (preferredIndex >= 0 && preferredIndex < count && canPlace.test(preferredIndex)) {
            return preferredIndex;
        }
        for (int i = 0; i < count; i++) {
            if (canPlace.test(i)) {
                return i;
            }
        }
        return -1;
    }

    public static int selectCreativeOrRepresentativeIndex(int count,
                                                          int preferredIndex,
                                                          int requiredIndex,
                                                          @NotNull IntPredicate isNonEmpty) {
        if (requiredIndex >= 0 && requiredIndex < count && isNonEmpty.test(requiredIndex)) {
            return requiredIndex;
        }
        if (preferredIndex >= 0 && preferredIndex < count && isNonEmpty.test(preferredIndex)) {
            return preferredIndex;
        }
        for (int i = 0; i < count; i++) {
            if (isNonEmpty.test(i)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Encodes survival choice as:
     * <ul>
     *   <li>{@code 0} — none available</li>
     *   <li>{@code +(index + 1)} — inventory hit at {@code index}</li>
     *   <li>{@code -(index + 1)} — external hit at {@code index}</li>
     * </ul>
     */
    public static int selectSurvivalChoiceEncoded(int count,
                                                    int requiredIndex,
                                                    int preferredIndex,
                                                    boolean allowExternal,
                                                    @NotNull IntPredicate isNonEmpty,
                                                    @NotNull IntPredicate inInventory,
                                                    @NotNull IntPredicate inExternal) {
        int requiredChoice = trySingleSurvival(count, requiredIndex, allowExternal,
                isNonEmpty, inInventory, inExternal);
        if (requiredChoice != CHOICE_NONE) {
            return requiredChoice;
        }
        int preferredChoice = trySingleSurvival(count, preferredIndex, allowExternal,
                isNonEmpty, inInventory, inExternal);
        if (preferredChoice != CHOICE_NONE) {
            return preferredChoice;
        }
        for (int i = 0; i < count; i++) {
            if (isNonEmpty.test(i) && inInventory.test(i)) {
                return i + CHOICE_INVENTORY_BASE;
            }
        }
        if (allowExternal) {
            for (int i = 0; i < count; i++) {
                if (isNonEmpty.test(i) && inExternal.test(i)) {
                    return -(i + CHOICE_EXTERNAL_BASE);
                }
            }
        }
        return CHOICE_NONE;
    }

    private static int trySingleSurvival(int count,
                                         int index,
                                         boolean allowExternal,
                                         @NotNull IntPredicate isNonEmpty,
                                         @NotNull IntPredicate inInventory,
                                         @NotNull IntPredicate inExternal) {
        if (index < 0 || index >= count || !isNonEmpty.test(index)) {
            return CHOICE_NONE;
        }
        if (inInventory.test(index)) {
            return index + CHOICE_INVENTORY_BASE;
        }
        if (allowExternal && inExternal.test(index)) {
            return -(index + CHOICE_EXTERNAL_BASE);
        }
        return CHOICE_NONE;
    }
}
