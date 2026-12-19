package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.LocalizationUtils;

import java.util.Locale;
import java.util.function.BiFunction;

interface OreGlobMessages {

    String PREFIX = "cover.ore_dictionary_filter.";

    String COMPILE_PREFIX = PREFIX + "compile.";
    String COMPILE_ERROR_PREFIX = COMPILE_PREFIX + "error.";
    String COMPILE_WARN_PREFIX = COMPILE_PREFIX + "warn.";
    String PREVIEW_PREFIX = PREFIX + "preview.";

    // <text>... followed by </text>
    String PREVIEW_NEXT = PREVIEW_PREFIX + "next";

    // <node>'<value>%s</value>'</node>
    String PREVIEW_MATCH = PREVIEW_PREFIX + "match";
    // <node><not>not</not> '<value>%s</value>'</node>
    String PREVIEW_MATCH_NOT = PREVIEW_PREFIX + "match.not";

    // <node><value>1</value> character</node>
    String PREVIEW_CHAR = PREVIEW_PREFIX + "char";
    // <node><logic>either</logic> more than <value>1</value> character <logic>or</logic> nothing</node>
    String PREVIEW_CHAR_NOT = PREVIEW_PREFIX + "char.not";

    // <node><value>%s</value> characters</node>
    String PREVIEW_CHARS = PREVIEW_PREFIX + "chars";
    // <node><logic>either</logic> more <logic>or</logic> less than <value>%s</value> characters</node>
    String PREVIEW_CHARS_NOT = PREVIEW_PREFIX + "chars.not";

    // <node><value>%s</value> or more characters</node>
    String PREVIEW_CHARS_OR_MORE = PREVIEW_PREFIX + "chars_or_more";
    // <node>less than <value>%s</value> characters</node>
    String PREVIEW_CHARS_OR_MORE_NOT = PREVIEW_PREFIX + "chars_or_more.not";

    // <node><not>not</not>:</node>
    String PREVIEW_GROUP_NOT = PREVIEW_PREFIX + "group";

    // <node><logic>one of</logic>...</node>
    String PREVIEW_OR = PREVIEW_PREFIX + "or";
    // <node><logic>anything that <not>isn't</not> one of</logic>...</node>
    String PREVIEW_NOR = PREVIEW_PREFIX + "nor";

    // <label>&gt; <logic>or</logic> </label>
    String PREVIEW_OR_ENTRY = PREVIEW_PREFIX + "or.entry";
    // <label>&gt; </label>
    String PREVIEW_OR_ENTRY_START = PREVIEW_PREFIX + "or.entry.start";

    // <node><logic>anything that is</logic>...</node>
    String PREVIEW_AND = PREVIEW_PREFIX + "and";
    // <node><logic>anything that <not>isn't</not></logic>...</node>
    String PREVIEW_NAND = PREVIEW_PREFIX + "nand";

    // <label>&gt; <logic>and</logic> </label>
    String PREVIEW_AND_ENTRY = PREVIEW_PREFIX + "and.entry";
    // <label>&gt; </label>
    String PREVIEW_AND_ENTRY_START = PREVIEW_PREFIX + "and.entry.start";

    // <node><logic>only one of</logic>...</node>
    String PREVIEW_XOR = PREVIEW_PREFIX + "xor";
    // <node><logic>either both or none of</logic>...</node>
    String PREVIEW_XNOR = PREVIEW_PREFIX + "xnor";

    // <label>&gt; </label>
    String PREVIEW_XOR_ENTRY = PREVIEW_PREFIX + "xor.entry";

    // <node>anything</node>
    String PREVIEW_EVERYTHING = PREVIEW_PREFIX + "everything";

    // <node>(impossible to match)</node>
    String PREVIEW_IMPOSSIBLE = PREVIEW_PREFIX + "impossible";

    // <node>something</node>
    String PREVIEW_NONEMPTY = PREVIEW_PREFIX + "nonempty";

    // <node>nothing</node>
    String PREVIEW_EMPTY = PREVIEW_PREFIX + "empty";

    // <error>ERROR!</error>
    String PREVIEW_ERROR = PREVIEW_PREFIX + "error";

    static String compileEOF() {
        return compileEOF(LocalizationUtils::format);
    }

    static String compileEOF(BiFunction<String, Object[], String> localizer) {
        // ** End of line **
        return localizer.apply(COMPILE_PREFIX + "eof", new Object[0]);
    }

    static String compileErrorUnexpectedEOF() {
        return compileErrorUnexpectedEOF(LocalizationUtils::format);
    }

    static String compileErrorUnexpectedEOF(BiFunction<String, Object[], String> localizer) {
        // Unexpected end of expression
        return localizer.apply(COMPILE_ERROR_PREFIX + "unexpected_eof", new Object[0]);
    }

    static String compileErrorUnexpectedToken(String token) {
        return compileErrorUnexpectedToken(token, LocalizationUtils::format);
    }

    static String compileErrorUnexpectedToken(String token, BiFunction<String, Object[], String> localizer) {
        // Unexpected token '%s'
        return localizer.apply(COMPILE_ERROR_PREFIX + "unexpected_token", new Object[] { token });
    }

    static String compileErrorUnexpectedTokenAfterEOF(String token) {
        return compileErrorUnexpectedTokenAfterEOF(token, LocalizationUtils::format);
    }

    static String compileErrorUnexpectedTokenAfterEOF(String token, BiFunction<String, Object[], String> localizer) {
        // Unexpected token '%s' after end of expression
        return localizer.apply(COMPILE_ERROR_PREFIX + "unexpected_token_after_eof", new Object[] { token });
    }

    static String compileErrorEOFAfterEscape() {
        return compileErrorEOFAfterEscape(LocalizationUtils::format);
    }

    static String compileErrorEOFAfterEscape(BiFunction<String, Object[], String> localizer) {
        // End of file after escape character ('\\')
        return localizer.apply(COMPILE_ERROR_PREFIX + "eof_after_escape", new Object[0]);
    }

    static String compileErrorInvalidChar(int codepoint) {
        return compileErrorInvalidChar(codepoint, LocalizationUtils::format);
    }

    static String compileErrorInvalidChar(int codepoint, BiFunction<String, Object[], String> localizer) {
        // Invalid character U+%s('%s')
        return localizer.apply(COMPILE_ERROR_PREFIX + "invalid_char", new Object[] {
                Integer.toHexString(codepoint).toUpperCase(Locale.ROOT),
                new StringBuilder().appendCodePoint(codepoint).toString() });
    }

    static String compileWarnNestedNegation() {
        return compileWarnNestedNegation(LocalizationUtils::format);
    }

    static String compileWarnNestedNegation(BiFunction<String, Object[], String> localizer) {
        // Nested negations can be unintuitive. Consider using groups ( () ) to eliminate ambiguity.
        return localizer.apply(COMPILE_WARN_PREFIX + "nested_negation", new Object[0]);
    }

    static String compileWarnConsecutiveNegation() {
        return compileWarnConsecutiveNegation(LocalizationUtils::format);
    }

    static String compileWarnConsecutiveNegation(BiFunction<String, Object[], String> localizer) {
        // Consecutive negations can be unintuitive. Please check if the evaluation result is desirable.
        return localizer.apply(COMPILE_WARN_PREFIX + "consecutive_negation", new Object[0]);
    }
}
