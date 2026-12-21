package gregtech.integration.forestry.recipes;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;

final class ForestryWoodHelper {

    private ForestryWoodHelper() {}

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
    static String removalRecipeName(@NotNull String prefix, @NotNull String type, @NotNull String woodName) {
        return prefix + type + woodName;
    }

    private static void validateOrdinal(int ordinal) {
        if (ordinal < 0) {
            throw new IllegalArgumentException("Wood ordinal must be non-negative: " + ordinal);
        }
    }
}
