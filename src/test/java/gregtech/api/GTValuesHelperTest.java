package gregtech.api;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTValuesHelperTest {

    @Test
    void isAprilFoolsMatchesOnlyAprilFirstWhenEnabled() {
        assertTrue(GTValuesHelper.isAprilFools(true, LocalDate.of(2026, 4, 1)));
        assertTrue(GTValuesHelper.isAprilFools(true, LocalDate.of(2024, 4, 1)));
        assertFalse(GTValuesHelper.isAprilFools(false, LocalDate.of(2026, 4, 1)));
        assertFalse(GTValuesHelper.isAprilFools(false, null));
        assertFalse(GTValuesHelper.isAprilFools(true, null));
        assertFalse(GTValuesHelper.isAprilFools(true, LocalDate.of(2026, 3, 31)));
        assertFalse(GTValuesHelper.isAprilFools(true, LocalDate.of(2026, 4, 2)));
        assertFalse(GTValuesHelper.isAprilFools(true, LocalDate.of(2026, 5, 1)));
    }

    @Test
    void isChristmasMatchesOnlyDecemberTwentyFourthAndTwentyFifth() {
        assertTrue(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 12, 24)));
        assertTrue(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 12, 25)));
        assertFalse(GTValuesHelper.isChristmas(false, LocalDate.of(2026, 12, 24)));
        assertFalse(GTValuesHelper.isChristmas(false, LocalDate.of(2026, 12, 25)));
        assertFalse(GTValuesHelper.isChristmas(true, null));
        assertFalse(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 12, 23)));
        assertFalse(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 12, 26)));
        assertFalse(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 11, 24)));
        assertFalse(GTValuesHelper.isChristmas(true, LocalDate.of(2026, 11, 25)));
    }

    @Property
    void specialEventHelpersMatchExactCalendarDatesAcrossFullYear(
            @ForAll boolean enabled,
            @ForAll @IntRange(min = 1, max = 366) int dayOfYear) {
        LocalDate date = LocalDate.ofYearDay(2024, dayOfYear);
        boolean expectedFools = enabled && date.getMonthValue() == 4 && date.getDayOfMonth() == 1;
        boolean expectedXmas = enabled && date.getMonthValue() == 12 &&
                (date.getDayOfMonth() == 24 || date.getDayOfMonth() == 25);
        assertEquals(expectedFools, GTValuesHelper.isAprilFools(enabled, date));
        assertEquals(expectedXmas, GTValuesHelper.isChristmas(enabled, date));
    }
}
