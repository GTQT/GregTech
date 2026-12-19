package gregtech.common.covers.filter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OreDictFilterHelperTest {

    @Test
    void highlightRuleColorsOperatorsWildcardsNegationAndEscapes() {
        assertEquals("", OreDictFilterHelper.highlightRule(""));
        assertEquals("ingotIron", OreDictFilterHelper.highlightRule("ingotIron"));
        assertEquals("\u00a76|\u00a7r", OreDictFilterHelper.highlightRule("|"));
        assertEquals("\u00a76&\u00a7r", OreDictFilterHelper.highlightRule("&"));
        assertEquals("\u00a76^\u00a7r", OreDictFilterHelper.highlightRule("^"));
        assertEquals("\u00a76(\u00a7r", OreDictFilterHelper.highlightRule("("));
        assertEquals("\u00a76)\u00a7r", OreDictFilterHelper.highlightRule(")"));
        assertEquals("\u00a7a*\u00a7r", OreDictFilterHelper.highlightRule("*"));
        assertEquals("\u00a7a?\u00a7r", OreDictFilterHelper.highlightRule("?"));
        assertEquals("\u00a7c!\u00a7r", OreDictFilterHelper.highlightRule("!"));
        assertEquals("\u00a7e\\*\u00a7r", OreDictFilterHelper.highlightRule("\\*"));
        assertEquals("\u00a7e\\\\\u00a7r\u00a7a*\u00a7r", OreDictFilterHelper.highlightRule("\\\\*"));
    }

    @Test
    void highlightRuleHandlesTrailingBackslashWithoutOverflow() {
        String single = OreDictFilterHelper.highlightRule("\\");
        String withPrefix = OreDictFilterHelper.highlightRule("ingot\\");
        String combo = OreDictFilterHelper.highlightRule("!(\\*|?)\\");

        assertEquals("\u00a7e\\\u00a7r", single);
        assertEquals("ingot\u00a7e\\\u00a7r", withPrefix);
        assertEquals(
                "\u00a7c!\u00a7r\u00a76(\u00a7r\u00a7e\\*\u00a7r\u00a76|\u00a7r\u00a7a?\u00a7r\u00a76)\u00a7r\u00a7e\\\u00a7r",
                combo);
    }

    @ParameterizedTest
    @CsvSource({
            "false, 0, false, 0",
            "false, 3, true,  0",
            "true,  0, false, 1",
            "true,  0, true,  1",
            "true,  2, false, 2",
            "true,  1, true,  3"
    })
    void classifyStatusMapsCompilationState(boolean hasResult, int reports, boolean hasError, int expected) {
        int actual = OreDictFilterHelper.classifyStatus(hasResult, reports, hasError);
        assertEquals(expected, actual);
        assertEquals(0, OreDictFilterHelper.STATUS_WAITING);
        assertEquals(1, OreDictFilterHelper.STATUS_SUCCESS);
        assertEquals(2, OreDictFilterHelper.STATUS_WARN);
        assertEquals(3, OreDictFilterHelper.STATUS_ERROR);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, cover.ore_dictionary_filter.status.no_issues",
            "0, 2, cover.ore_dictionary_filter.status.warn",
            "1, 0, cover.ore_dictionary_filter.status.err",
            "2, 3, cover.ore_dictionary_filter.status.err_warn"
    })
    void statusHeaderKeySelectsExactLangKey(int errors, int warnings, String expectedKey) {
        String key = OreDictFilterHelper.statusHeaderKey(errors, warnings);
        assertEquals(expectedKey, key);
    }
}
