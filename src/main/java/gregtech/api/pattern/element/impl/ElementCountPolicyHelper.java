package gregtech.api.pattern.element.impl;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Pure, bootstrap-free count and matching policy helpers extracted from
 * {@link AbilityElement}, {@link HatchElement}, and {@link MetaTileEntityElement}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class ElementCountPolicyHelper {

    private ElementCountPolicyHelper() {}

    public static int normalizeMinCount(int minCount) {
        return Math.max(0, minCount);
    }

    public static void validateCountBounds(int minCount, int maxCount, @NotNull String label) {
        int normalizedMin = normalizeMinCount(minCount);
        if (maxCount < -1) {
            throw new IllegalArgumentException(label + " maxCount must be >= -1, got " + maxCount);
        }
        if (maxCount >= 0 && maxCount < normalizedMin) {
            throw new IllegalArgumentException(
                    label + " minCount (" + normalizedMin + ") cannot exceed maxCount (" + maxCount + ")");
        }
    }

    public static boolean hasLimit(int minCount, int maxCount) {
        return minCount > 0 || maxCount >= 0;
    }

    public static boolean isPreviewLimited(int minGlobal, int maxGlobal, int minLayer, int maxLayer) {
        return hasLimit(minGlobal, maxGlobal) || hasLimit(minLayer, maxLayer);
    }

    public static boolean shouldDeclareSingleAbility(boolean hasAbility, boolean hasCountConstraint) {
        return hasAbility;
    }

    public static int indexOfIdentityMatch(@Nullable Object[] expected, @Nullable Object[] actual) {
        if (expected == null || actual == null) {
            return -1;
        }
        for (int i = 0; i < actual.length; i++) {
            Object candidate = actual[i];
            if (candidate == null) {
                continue;
            }
            for (Object target : expected) {
                if (target == candidate) {
                    return i;
                }
            }
        }
        return -1;
    }

    public static boolean containsEquals(@Nullable Object[] array, @Nullable Object target) {
        if (array == null || target == null) {
            return false;
        }
        for (Object item : array) {
            if (Objects.equals(item, target)) {
                return true;
            }
        }
        return false;
    }
}
