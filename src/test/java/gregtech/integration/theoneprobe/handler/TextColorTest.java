package gregtech.integration.theoneprobe.handler;

import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextColorTest {

    @ParameterizedTest
    @CsvSource({
            "0, 100, 0xFF00FF00",
            "-50, 100, 0xFF00FF00",
            "29, 100, 0xFF00FF00",
            "30, 100, 0xFFFFFF00",
            "59, 100, 0xFFFFFF00",
            "60, 100, 0xFFFFA500",
            "79, 100, 0xFFFFA500",
            "80, 100, 0xFFFF0000",
            "120, 100, 0xFFFF0000"
    })
    void progressColorTransitionsAtExactRatioThresholds(int currentTemp, int maxTemp, String expectedHex) {
        int expected = (int) Long.parseLong(expectedHex.substring(2), 16);
        assertEquals(expected, TextColor.getTemperatureProgressColor(currentTemp, maxTemp));
    }

    @Test
    void progressColorHandlesNonPositiveMaxAndHighPrecisionBoundary() {
        assertEquals(0xFF00FF00, TextColor.getTemperatureProgressColor(500, 0));
        assertEquals(0xFF00FF00, TextColor.getTemperatureProgressColor(500, -10));
        assertEquals(0xFF00FF00, TextColor.getTemperatureProgressColor(29_999_999, 100_000_000));
        assertEquals(0xFFFFFF00, TextColor.getTemperatureProgressColor(30_000_000, 100_000_000));
        assertEquals(0xFFFFFF00, TextColor.getTemperatureProgressColor(59_999_999, 100_000_000));
        assertEquals(0xFFFFA500, TextColor.getTemperatureProgressColor(60_000_000, 100_000_000));
        assertEquals(0xFFFFA500, TextColor.getTemperatureProgressColor(79_999_999, 100_000_000));
        assertEquals(0xFFFF0000, TextColor.getTemperatureProgressColor(80_000_000, 100_000_000));
    }

    @Test
    void temperatureColorTransitionsAndHandlesInvalidMaxTemperature() {
        String info = TextStyleClass.INFO.toString();
        String ok = TextStyleClass.OK.toString();
        String warn = TextStyleClass.WARNING.toString();
        String err = TextStyleClass.ERROR.toString();

        assertEquals(info, TextColor.getTemperatureColor(500, 0));
        assertEquals(info, TextColor.getTemperatureColor(500, -1));
        assertEquals(ok, TextColor.getTemperatureColor(-20, 100));
        assertEquals(ok, TextColor.getTemperatureColor(59, 100));
        assertEquals(warn, TextColor.getTemperatureColor(60, 100));
        assertEquals(warn, TextColor.getTemperatureColor(79, 100));
        assertEquals(err, TextColor.getTemperatureColor(80, 100));
        assertEquals(err, TextColor.getTemperatureColor(150, 100));
    }
}
