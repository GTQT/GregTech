package gregtech.integration.opencomputers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ColorArgumentTest {

    @Test
    void rejectsSignsUnicodeDigitsAndWrongLength() {
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("+1234567"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("-1234567"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("\uff11fffffff"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("0x1234567"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("ABCDEF1G"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse(null));
    }

    @Test
    void acceptsBoundaryDigitsAndRejectsAdjacentAsciiCharacters() {
        assertEquals("09AFaf09", ColorArgument.parse("0x09AFaf09"));
        assertEquals("00000000", ColorArgument.parse("00000000"));
        assertEquals("ffffffff", ColorArgument.parse("0xffffffff"));

        for (char invalid : new char[] { '/', ':', '@', 'G', (char) 96, 'g', ' ', (char) 92 }) {
            assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("1234567" + invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("0XFFFFFFFF"));
        assertThrows(IllegalArgumentException.class, () -> ColorArgument.parse("000000000"));
    }

    @Property
    void arbitraryRgbaRoundTripsBothAcceptedFormats(@ForAll int rgba, @ForAll boolean upperCase) {
        String expected = String.format(Locale.ROOT, "%08x", rgba);
        if (upperCase) expected = expected.toUpperCase(Locale.ROOT);

        assertEquals(expected, ColorArgument.parse(expected));
        assertEquals(expected, ColorArgument.parse("0x" + expected));
    }
}
