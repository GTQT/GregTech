package gregtech.resources;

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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class TranslationContractTest {

    private static final Pattern ARGUMENT = Pattern.compile("%(?:(\\d+)\\$)?[.,0-9]*([cdsf])");

    // A bare percent in plain, unformatted text is only used for literal numbers, such as 50%.
    private static final Pattern UNRECOGNIZED = Pattern.compile("(?<![0-9])%");

    @Test
    void languageFilesAgreeOnKeysAndFormatArguments() throws IOException {
        Map<String, String> english = load("en_us");
        Map<String, String> chinese = load("zh_cn");
        List<String> differences = new ArrayList<>();
        assertEquals(english.keySet(), chinese.keySet());
        for (Map.Entry<String, String> entry : english.entrySet()) {
            String key = entry.getKey();
            if (!arguments(entry.getValue()).equals(arguments(chinese.get(key)))) differences.add(key);
        }
        assertEquals(Collections.emptyList(), differences);
    }

    private static Map<String, String> load(String locale) throws IOException {
        Map<String, String> entries = new TreeMap<>();
        InputStream resource = getClassLoaderResource(locale);
        assertNotNull(resource, locale);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int split = line.indexOf('=');
                if (line.startsWith("#") || split <= 0) continue;
                String key = line.substring(0, split);
                String value = line.substring(split + 1);
                assertNull(entries.put(key, value), locale + " duplicate " + key);
                String unescaped = value.replace("%%", "");
                String remainder = ARGUMENT.matcher(unescaped).replaceAll("");
                assertFalse(UNRECOGNIZED.matcher(remainder).find(), locale + " " + key);
                if (!remainder.equals(unescaped)) {
                    // Formatter accepts null for all conversions, so this validates syntax independently of call sites.
                    assertDoesNotThrow(() -> String.format(Locale.ROOT, value, new Object[64]), locale + " " + key);
                }
            }
        }
        return entries;
    }

    private static InputStream getClassLoaderResource(String locale) {
        return TranslationContractTest.class.getResourceAsStream("/assets/gregtech/lang/" + locale + ".lang");
    }

    private static List<String> arguments(String text) {
        List<String> args = new ArrayList<>();
        Matcher matcher = ARGUMENT.matcher(text.replace("%%", ""));
        int implicit = 0;
        while (matcher.find()) {
            String index = matcher.group(1);
            args.add((index == null ? Integer.toString(++implicit) : index) + matcher.group(2));
        }
        Collections.sort(args);
        return args;
    }
}
