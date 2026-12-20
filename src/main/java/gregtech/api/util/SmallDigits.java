package gregtech.api.util;

import org.jetbrains.annotations.NotNull;

public final class SmallDigits {

    private static final int SMALL_DOWN_NUMBER_BASE = '\u2080';
    private static final char[] SMALL_UP_DIGITS = {
            '\u2070', '\u00B9', '\u00B2', '\u00B3', '\u2074',
            '\u2075', '\u2076', '\u2077', '\u2078', '\u2079'
    };
    private static final int NUMBER_BASE = '0';
    private static final int FORMATTING_SYMBOL = '\u00a7';

    private SmallDigits() {}

    public static @NotNull String toSmallUpNumbers(String string) {
        return convert(string, true);
    }

    public static @NotNull String toSmallDownNumbers(String string) {
        return convert(string, false);
    }

    private static @NotNull String convert(@NotNull String string, boolean superscript) {
        char[] chars = string.toCharArray();
        boolean hasPrefix = false;
        boolean hasFormat = false;
        for (int i = 0; i < chars.length; i++) {
            if (hasFormat) {
                // skip over the next character once the format flag is set
                hasFormat = false;
                continue;
            }

            char c = chars[i];
            if (c == '-') {
                hasPrefix = true;
                continue;
            }
            if (c == FORMATTING_SYMBOL) {
                hasFormat = true;
                continue;
            }

            if (c >= '0' && c <= '9') {
                if (!hasPrefix) {
                    int digit = c - NUMBER_BASE;
                    chars[i] = superscript ? SMALL_UP_DIGITS[digit] : (char) (SMALL_DOWN_NUMBER_BASE + digit);
                }
            } else {
                // reset prefix as soon as a non-digit is encountered
                hasPrefix = false;
            }
        }
        return new String(chars);
    }
}
