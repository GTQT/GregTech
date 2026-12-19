package gregtech.api.recipes;

import it.unimi.dsi.fastutil.chars.Char2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Predicate;

final class RecipeShapingHelper {

    private RecipeShapingHelper() {}

    static int countLeadingRows(Object[] recipe) {
        int idx = 0;
        while (idx < recipe.length && recipe[idx] instanceof String) {
            idx++;
        }
        return idx;
    }

    static String padAndValidateRow(String row, int rowIndex) {
        if (row.length() > 3) {
            throw new IllegalArgumentException("Recipe row cannot be larger than 3. Index: " + rowIndex);
        }
        if (row.length() == 3) {
            return row;
        }
        StringBuilder sb = new StringBuilder(3);
        sb.append(row);
        while (sb.length() < 3) {
            sb.append(' ');
        }
        return sb.toString();
    }

    static void countRowSymbols(Object[] recipe, int rowCount, Predicate<Character> isTool, Char2IntOpenHashMap out) {
        for (int i = 0; i < rowCount; i++) {
            String row = (String) recipe[i];
            for (int j = 0; j < row.length(); j++) {
                char c = row.charAt(j);
                if (isTool.test(c)) {
                    continue;
                }
                out.addTo(c, 1);
            }
        }
    }

    static @Nullable String validateRecipeArray(@Nullable Object[] recipe) {
        if (recipe == null) {
            return "Recipe cannot be null";
        }
        if (recipe.length == 0) {
            return "Recipe cannot be empty";
        }
        return null;
    }

    static boolean matchesSmeltingMeta(int candidateMeta, int targetMeta, int wildcardMeta) {
        return candidateMeta == wildcardMeta || candidateMeta == targetMeta;
    }

    static String formatTieredRecipeName(String baseName, String tierName) {
        return baseName + tierName.toLowerCase(Locale.ROOT);
    }
}
