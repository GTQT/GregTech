package gregtech.api.pattern.element;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure, bootstrap-free helpers extracted from {@link StructureCheckState}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class StructureCheckSelectionHelper {

    public static final int DEFERRED_NONE = 0;
    public static final int DEFERRED_MISSING_ABILITY = 1;
    public static final int DEFERRED_COUNT_LIMIT = 2;

    private StructureCheckSelectionHelper() {}

    @NotNull
    public static boolean[] flipStatesToTry(boolean allowsFlip, boolean requestedFlipped) {
        if (!allowsFlip) {
            return new boolean[]{requestedFlipped};
        }
        return requestedFlipped ? new boolean[]{true, false} : new boolean[]{false, true};
    }

    public static int activePieceDepth(int pieceIndex) {
        return pieceIndex < 0 ? 0 : pieceIndex + 1;
    }

    public static int classifyDeferredFailureCode(boolean matched, boolean hasMissingAbilities) {
        if (matched) {
            return DEFERRED_NONE;
        }
        return hasMissingAbilities ? DEFERRED_MISSING_ABILITY : DEFERRED_COUNT_LIMIT;
    }

    @NotNull
    public static String resolveDeferredFailureMessage(int failureCode, @Nullable String aggregateErrorMessage) {
        if (failureCode == DEFERRED_MISSING_ABILITY) {
            return "Missing required multiblock abilities";
        }
        if (failureCode == DEFERRED_COUNT_LIMIT) {
            return (aggregateErrorMessage == null || aggregateErrorMessage.isEmpty())
                    ? "Structure-wide validation failed"
                    : aggregateErrorMessage;
        }
        return "";
    }
}
