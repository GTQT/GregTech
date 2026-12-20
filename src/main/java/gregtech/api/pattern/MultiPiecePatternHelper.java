package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure, bootstrap-free indexing helpers extracted from {@link MultiPiecePattern}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class MultiPiecePatternHelper {

    private MultiPiecePatternHelper() {}

    @NotNull
    public static <T> List<T> collectToolingPieces(@NotNull List<T> pieces,
                                                   @NotNull java.util.function.Predicate<T> isVisible) {
        List<T> visible = new ArrayList<>();
        for (T piece : pieces) {
            if (isVisible.test(piece)) {
                visible.add(piece);
            }
        }
        return visible;
    }

    @NotNull
    public static <T> Map<String, Integer> mapToolingPieceCompiledIndices(
            @NotNull List<T> pieces,
            @NotNull java.util.function.Predicate<T> isVisible,
            @NotNull java.util.function.Function<T, String> nameOf) {
        Map<String, Integer> indices = new LinkedHashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            T piece = pieces.get(i);
            if (isVisible.test(piece)) {
                indices.put(nameOf.apply(piece), i + 1);
            }
        }
        return indices;
    }

    public static int resolveCompiledIndex(int toolingPieceIndex,
                                           @NotNull List<String> toolingPieceNames,
                                           @NotNull Map<String, Integer> compiledIndicesByName) {
        if (!isValidOneBasedIndex(toolingPieceIndex, toolingPieceNames.size())) {
            return -1;
        }
        Integer compiled = compiledIndicesByName.get(toolingPieceNames.get(toolingPieceIndex - 1));
        return compiled == null ? -1 : compiled;
    }

    @Nullable
    public static <T> T selectToolingPiece(int toolingPieceIndex, @NotNull List<T> toolingPieces) {
        if (!isValidOneBasedIndex(toolingPieceIndex, toolingPieces.size())) {
            return null;
        }
        return toolingPieces.get(toolingPieceIndex - 1);
    }

    public static int computeActivePieceDepth(int zeroBasedIndex) {
        return zeroBasedIndex < 0 ? 0 : zeroBasedIndex + 1;
    }

    public static boolean isValidOneBasedIndex(int index, int size) {
        return index >= 1 && index <= size;
    }

    public static boolean isSingleNonRepeatable(int pieceCount, boolean firstIsRepeatable) {
        return pieceCount == 1 && !firstIsRepeatable;
    }
}
