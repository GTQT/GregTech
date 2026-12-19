package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlobCompileResult;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobParserErrorsTest {

    private static final BiFunction<String, Object[], String> STUB = (k, a) -> k + Arrays.toString(a);

    private static OreGlobCompileResult compile(String expr) {
        return new OreGlobParser(expr, true, STUB).compile();
    }

    @Test
    void trailingEscapeAndSupplementaryCodepointReportErrors() {
        OreGlobCompileResult escape = compile("ingot\\");
        OreGlobCompileResult surrogate = compile("a\uD83D\uDE00b");

        assertTrue(escape.hasError());
        assertSame(ImpossibleOreGlob.getInstance(), escape.getInstance());
        assertTrue(escape.getReports()[0].getMessage().contains("eof_after_escape"));

        assertTrue(surrogate.hasError());
        assertSame(ImpossibleOreGlob.getInstance(), surrogate.getInstance());
        assertTrue(surrogate.getReports()[0].getMessage().contains("invalid_char"));
        assertTrue(surrogate.getReports()[0].getMessage().contains("1F600"));
    }

    @Test
    void unexpectedTokensAndUnexpectedEofReportExactMessageKeys() {
        OreGlobCompileResult afterEof = compile("ingot)");
        OreGlobCompileResult eofAfterOp = compile("ingot |");
        OreGlobCompileResult leadingOp = compile("| ingot");
        OreGlobCompileResult badNegGroup = compile("!(ingot |)");
        OreGlobCompileResult bareNot = compile("!");

        assertTrue(afterEof.hasError());
        assertTrue(afterEof.getReports()[0].getMessage().contains("unexpected_token_after_eof"));
        assertTrue(eofAfterOp.hasError());
        assertTrue(eofAfterOp.getReports()[0].getMessage().contains("unexpected_eof"));
        assertTrue(leadingOp.hasError());
        assertTrue(leadingOp.getReports()[0].getMessage().contains("unexpected_token"));
        assertTrue(badNegGroup.hasError());
        assertTrue(badNegGroup.getReports()[0].getMessage().contains("unexpected_token"));
        assertTrue(bareNot.hasError());
        assertTrue(bareNot.getReports()[0].getMessage().contains("unexpected_eof"));
    }

    @Test
    void nestedAndConsecutiveNegationsEmitWarningsWithoutFailing() {
        OreGlobCompileResult nested = compile("!a!b");
        OreGlobCompileResult consecutive = compile("!(a)!b");

        assertFalse(nested.hasError());
        assertEquals(1, nested.getReports().length);
        assertFalse(nested.getReports()[0].isError());
        assertTrue(nested.getReports()[0].getMessage().contains("nested_negation"));

        assertFalse(consecutive.hasError());
        assertTrue(consecutive.getReports().length >= 1);
        boolean foundConsecutive = Arrays.stream(consecutive.getReports())
                .anyMatch(r -> r.getMessage().contains("consecutive_negation"));
        assertTrue(foundConsecutive);
    }

    @Test
    void unexpectedTrailingTokenReportsEofKeyInNegatedGroup() {
        OreGlobCompileResult res = compile("!(a &");
        assertTrue(res.hasError());
        assertSame(ImpossibleOreGlob.getInstance(), res.getInstance());
        assertTrue(res.getReports()[0].getMessage().contains("unexpected_eof"));

        OreGlobCompileResult extraClose = compile("!(a b | )");
        assertTrue(extraClose.hasError());
        assertTrue(extraClose.getReports()[0].getMessage().contains("unexpected_token"));
    }
}
