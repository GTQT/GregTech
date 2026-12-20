package gregtech.api.unification.ore;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class StoneTypeResolver {

    private StoneTypeResolver() {}

    static int claimNextFreeId(int maxId, @NotNull IntPredicate isRegistered, @NotNull Set<Integer> claimedIds) {
        for (int id = 0; id < maxId; id++) {
            if (!isRegistered.test(id) && !claimedIds.contains(id)) {
                claimedIds.add(id);
                return id;
            }
        }
        throw new IllegalStateException("No free StoneType id left; the stone type registry is full (" + maxId + " ids)");
    }

    static boolean shouldDropAsItem(boolean explicitDrop, boolean allUniqueStoneTypes) {
        return explicitDrop || allUniqueStoneTypes;
    }

    static @Nullable <T> T resolveStoneType(boolean stateOnly,
                                            @NotNull Supplier<T> cachedLookup,
                                            @NotNull BooleanSupplier probeReplaceable,
                                            @NotNull BooleanSupplier didDummyPredicateRun,
                                            @NotNull Runnable resetDummyFlag,
                                            @NotNull Iterable<T> candidates,
                                            @NotNull Predicate<T> worldAwareTest,
                                            @NotNull Predicate<T> stateOnlyTest) {
        if (stateOnly) {
            return cachedLookup.get();
        }
        resetDummyFlag.run();
        boolean dummyResult;
        try {
            dummyResult = probeReplaceable.getAsBoolean();
            if (didDummyPredicateRun.getAsBoolean()) {
                for (T candidate : candidates) {
                    if (worldAwareTest.test(candidate)) {
                        return candidate;
                    }
                }
                return null;
            }
        } finally {
            resetDummyFlag.run();
        }
        if (dummyResult) {
            for (T candidate : candidates) {
                if (stateOnlyTest.test(candidate)) {
                    return candidate;
                }
            }
        }
        return null;
    }
}
