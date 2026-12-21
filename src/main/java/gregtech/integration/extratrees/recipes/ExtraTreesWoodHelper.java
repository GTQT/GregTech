package gregtech.integration.extratrees.recipes;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;

final class ExtraTreesWoodHelper {

    private ExtraTreesWoodHelper() {}

    static int plankBlockIndex(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal / 16;
    }

    static int plankMeta(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal % 16;
    }

    static int logBlockIndex(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal / 4;
    }

    static int logMeta(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal % 4;
    }

    static int slabBlockIndex(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal / 8;
    }

    static int slabMeta(int ordinal) {
        validateOrdinal(ordinal);
        return ordinal % 8;
    }

    @NotNull
    static String normalizeWoodName(@NotNull String enumName) {
        return enumName.toLowerCase(Locale.ROOT);
    }

    @NotNull
    static String normalRecipeName(@NotNull String woodName, @NotNull String suffix) {
        return woodName + suffix;
    }

    @NotNull
    static String fireproofRecipeName(@NotNull String woodName, @NotNull String suffix) {
        return woodName + "_fireproof" + suffix;
    }

    private static void validateOrdinal(int ordinal) {
        if (ordinal < 0) {
            throw new IllegalArgumentException("Wood ordinal must be non-negative: " + ordinal);
        }
    }
}
