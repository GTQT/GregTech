package gregtech.api;

import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;

/**
 * Pure Java 8 helper for {@link GTValues} with zero static initialization.
 */
public final class GTValuesHelper {

    private GTValuesHelper() {}

    public static boolean isAprilFools(boolean specialEventsEnabled, @Nullable LocalDate date) {
        return specialEventsEnabled && date != null && date.getMonthValue() == 4 && date.getDayOfMonth() == 1;
    }

    public static boolean isChristmas(boolean specialEventsEnabled, @Nullable LocalDate date) {
        if (!specialEventsEnabled || date == null || date.getMonthValue() != 12) {
            return false;
        }
        int day = date.getDayOfMonth();
        return day == 24 || day == 25;
    }
}
