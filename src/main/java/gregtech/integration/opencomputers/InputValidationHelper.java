package gregtech.integration.opencomputers;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class InputValidationHelper {

    private InputValidationHelper() {}

    public static int validateIntRange(int value, int min, int max) {
        if (min > max) {
            throw new IllegalArgumentException("Invalid bounds: min (" + min + ") > max (" + max + ")");
        }
        if (value > max || value < min) {
            throw new IllegalArgumentException("Passed value must be within " + min + " and " + max);
        }
        return value;
    }

    @NotNull
    public static <T extends Enum<?>> T validateEnumIndex(int value, @Nullable T[] array) {
        if (array == null || array.length == 0) {
            throw new IllegalArgumentException("Enum array must not be empty");
        }
        if (value < 0 || value >= array.length) {
            throw new IllegalArgumentException("Passed value must be within 0 and " + (array.length - 1));
        }
        return array[value];
    }

    public static int converterModeToInt(boolean feToEu) {
        return feToEu ? 0 : 1;
    }

    public static boolean parseConverterMode(int mode) {
        return validateIntRange(mode, 0, 1) == 0;
    }
}
