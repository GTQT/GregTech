package gregtech.resources;

import gregtech.api.capability.impl.RecipeFailureCode;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranslationContractTest {

    // Mirrors net.minecraft.client.resources.Locale.PATTERN in MC 1.12.2.
    private static final Pattern MC_LOCALE_NUMERIC_REWRITE = Pattern.compile("%(\\d+\\$)?[\\d\\.]*[df]");
    private static final Pattern FORMAT_SPECIFIER = Pattern.compile("%(?:(\\d+)\\$)?([-#+ 0,(<]*)(\\d+)?(\\.\\d+)?([A-Za-z%])");

    @Test
    void languageFilesAgreeOnKeysAndRealMcLocaleFormatSpecs() throws IOException {
        Map<String, String> english = load("en_us");
        Map<String, String> chinese = load("zh_cn");
        assertEquals(english.keySet(), chinese.keySet());

        List<String> differences = new ArrayList<>();
        for (Map.Entry<String, String> entry : english.entrySet()) {
            String key = entry.getKey();
            boolean rawTicDesc = key.startsWith("modifier.") && key.endsWith(".desc");
            Map<Integer, Character> enArgs = validateLocaleValue("en_us", key, entry.getValue(), rawTicDesc);
            Map<Integer, Character> zhArgs = validateLocaleValue("zh_cn", key, chinese.get(key), rawTicDesc);
            if (!enArgs.equals(zhArgs)) {
                differences.add(key + " (en=" + enArgs + ", zh=" + zhArgs + ")");
            }
        }
        assertEquals(Collections.emptyList(), differences);
    }

    @Test
    void recipeFailureKeysExistInBothLocalesAndUseTextComponentCompatiblePlaceholders() throws IOException {
        Map<String, String> english = load("en_us");
        Map<String, String> chinese = load("zh_cn");
        assertTrue(english.containsKey("gregtech.top.recipe_failure.prefix"));
        assertTrue(chinese.containsKey("gregtech.top.recipe_failure.prefix"));
        for (RecipeFailureCode code : RecipeFailureCode.values()) {
            if (code.getTranslationKey() != null) {
                assertTextComponentKey(english, chinese, code.getTranslationKey(), 0);
            }
            if (code.getDetailedTranslationKey() != null) {
                assertTextComponentKey(english, chinese, code.getDetailedTranslationKey(), code.getDetailedArgCount());
            }
        }
    }

    @Test
    void validatorAcceptsRealMcLocaleSpecsAndRejectsUnescapedPercentsOrMismatches() {
        Map<Integer, Character> valid = validateLocaleValue("test", "k", "%s %1$s %,d %%", false);
        assertEquals(Character.valueOf('s'), valid.get(1));
        assertEquals(Character.valueOf('d'), valid.get(2));
        assertEquals(Character.valueOf('s'), validateLocaleValue("test", "k", "%,.1f %d", false).get(2));

        assertThrows(IllegalArgumentException.class, () -> validateLocaleValue("test", "k", "Chance 50%", false));
        assertThrows(IllegalArgumentException.class, () -> validateLocaleValue("test", "k", "15% chance %s", false));
        assertThrows(IllegalArgumentException.class, () -> validateLocaleValue("test", "k", "100%% + 50%", false));
        assertThrows(IllegalArgumentException.class, () -> validateLocaleValue("test", "k", "Bad %q spec", false));

        assertFalse(validateLocaleValue("en_us", "k", "%,d", false)
                .equals(validateLocaleValue("zh_cn", "k", "%d", false)));
    }

    private static void assertTextComponentKey(Map<String, String> en, Map<String, String> zh, String key, int args) {
        String enVal = en.get(key);
        String zhVal = zh.get(key);
        assertNotNull(enVal, "Missing en_us key: " + key);
        assertNotNull(zhVal, "Missing zh_cn key: " + key);
        Map<Integer, Character> enSlots = validateLocaleValue("en_us", key, enVal, false);
        assertEquals(args, enSlots.size(), key);
        assertEquals(enSlots, validateLocaleValue("zh_cn", key, zhVal, false), key);
        for (Character conv : enSlots.values()) {
            assertEquals(Character.valueOf('s'), conv, "TextComponentTranslation requires %s placeholder: " + key);
        }
    }

    static Map<Integer, Character> validateLocaleValue(String locale, String key, String rawValue,
                                                       boolean allowRawNumericPercent) {
        String normalized = MC_LOCALE_NUMERIC_REWRITE.matcher(rawValue).replaceAll("%$1s");
        Map<Integer, Character> slots = new TreeMap<>();
        int implicitIndex = 0;
        for (int i = 0; i < normalized.length(); ) {
            if (normalized.charAt(i) != '%') { i++; continue; }
            if (allowRawNumericPercent && i > 0 && Character.isDigit(normalized.charAt(i - 1))) { i++; continue; }
            Matcher matcher = FORMAT_SPECIFIER.matcher(normalized);
            if (!matcher.find(i) || matcher.start() != i) {
                throw new IllegalArgumentException(locale + " " + key + ": unescaped '%' in \"" + rawValue + "\"");
            }
            String indexGroup = matcher.group(1);
            String flags = matcher.group(2);
            char conversion = matcher.group(5).charAt(0);
            if (conversion == '%') {
                if (indexGroup != null || !flags.isEmpty() || matcher.group(3) != null || matcher.group(4) != null) {
                    throw new IllegalArgumentException(locale + " " + key + ": invalid %% in \"" + rawValue + "\"");
                }
                i = matcher.end();
                continue;
            }
            if (flags.indexOf(' ') >= 0 || flags.indexOf('<') >= 0) {
                throw new IllegalArgumentException(locale + " " + key + ": unsupported flags '" + matcher.group() + "'");
            }
            if (conversion != 's' && conversion != 'd' && conversion != 'f' && conversion != 'c') {
                throw new IllegalArgumentException(locale + " " + key + ": unsupported conversion '" + matcher.group() + "'");
            }
            int slotIndex = indexGroup == null ? ++implicitIndex : Integer.parseInt(indexGroup);
            if (slotIndex <= 0) throw new IllegalArgumentException(locale + " " + key + ": bad index " + slotIndex);
            Character previous = slots.putIfAbsent(slotIndex, conversion);
            if (previous != null && previous.charValue() != conversion) {
                throw new IllegalArgumentException(locale + " " + key + ": conflicting arg " + slotIndex);
            }
            i = matcher.end();
        }
        if (!allowRawNumericPercent) {
            formatWithTypedArgs(locale, key, normalized, slots);
        }
        return slots;
    }

    private static void formatWithTypedArgs(String locale, String key, String normalized,
                                            Map<Integer, Character> slots) {
        int maxIndex = slots.isEmpty() ? 0 : Collections.max(slots.keySet());
        Object[] args = new Object[maxIndex];
        for (int idx = 1; idx <= maxIndex; idx++) {
            Character conv = slots.get(idx);
            if (conv == null) throw new IllegalArgumentException(locale + " " + key + ": skipped arg " + idx);
            args[idx - 1] = conv == 'd' ? 1234 : (conv == 'f' ? 12.34D : (conv == 'c' ? 'a' : "value"));
        }
        try {
            String.format(Locale.ROOT, normalized, args);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(locale + " " + key + ": MC Locale format failed: " + e.getMessage(), e);
        }
    }

    private static Map<String, String> load(String locale) throws IOException {
        Map<String, String> entries = new TreeMap<>();
        InputStream resource = TranslationContractTest.class.getResourceAsStream(
                "/assets/gregtech/lang/" + locale + ".lang");
        assertNotNull(resource, locale);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int split = line.indexOf('=');
                if (line.startsWith("#") || split <= 0) continue;
                String key = line.substring(0, split);
                assertNull(entries.put(key, line.substring(split + 1)), locale + " duplicate " + key);
            }
        }
        return entries;
    }
}
