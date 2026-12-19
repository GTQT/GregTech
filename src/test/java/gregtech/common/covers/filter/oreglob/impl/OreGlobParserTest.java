package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlob;
import gregtech.api.util.oreglob.OreGlobCompileResult;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class OreGlobParserTest {

    private static final BiFunction<String, Object[], String> STUB = (k, a) -> k + Arrays.toString(a);

    public static OreGlobCompileResult compileWithStub(String expr, boolean ignoreCase) {
        return new OreGlobParser(expr, ignoreCase, STUB).compile();
    }

    private static OreGlobCompileResult compile(String expr, boolean ignoreCase) {
        return compileWithStub(expr, ignoreCase);
    }

    @Test
    void emptyAndWhitespaceInputsProduceImpossibleOreGlob() {
        OreGlobCompileResult empty = compile("", true);
        OreGlobCompileResult ws = compile("  \t\r\n  ", false);

        assertSame(ImpossibleOreGlob.getInstance(), empty.getInstance());
        assertSame(ImpossibleOreGlob.getInstance(), ws.getInstance());
        assertFalse(empty.getInstance().matches(""));
        assertFalse(empty.hasError());
        assertEquals(0, empty.getReports().length);
    }

    @Test
    void literalsWildcardsEscapesAndDollarSignParseCleanly() {
        OreGlob ci = compile("ingot*", true).getInstance();
        OreGlob cs = compile("ingot?", false).getInstance();
        OreGlob escaped = compile("a\\*\\?\\\\b", false).getInstance();
        OreGlob dollar = compile("$ingot", false).getInstance();

        assertTrue(ci instanceof NodeOreGlob && ((NodeOreGlob) ci).getRoot() != null);
        assertTrue(ci.matches("INGOTIron"));
        assertFalse(ci.matches("plateIron"));
        assertTrue(cs.matches("ingotX"));
        assertFalse(cs.matches("INGOTX"));
        assertTrue(escaped.matches("a*?\\b"));
        assertFalse(escaped.matches("axx\\b"));
        assertTrue(dollar.matches("$ingot"));
        assertFalse(dollar.matches("ingot"));
    }

    @Test
    void booleanOperatorsRedundantDelimitersAndGroupsWork() {
        OreGlob orExpr = compile("ingotIron || ingotGold", false).getInstance();
        OreGlob andExpr = compile("ingot* && *Iron", false).getInstance();
        OreGlob xorExpr = compile("ingot* ^ *Iron", false).getInstance();
        OreGlob negGroup = compile("!(plate*)", false).getInstance();
        OreGlob negEmpty = compile("!()", false).getInstance();
        OreGlob emptyGroup = compile("()", false).getInstance();
        OreGlob unclosed = compile("(", false).getInstance();

        assertTrue(orExpr.matches("ingotIron") && orExpr.matches("ingotGold") && !orExpr.matches("plateIron"));
        assertTrue(andExpr.matches("ingotIron") && !andExpr.matches("ingotGold"));
        assertTrue(xorExpr.matches("ingotGold") && xorExpr.matches("plateIron") && !xorExpr.matches("ingotIron"));
        assertTrue(negGroup.matches("ingotIron") && !negGroup.matches("plateIron"));
        assertTrue(negEmpty.matches("x") && !negEmpty.matches(""));
        assertTrue(emptyGroup.matches("") && !emptyGroup.matches("x"));
        assertTrue(unclosed.matches(""));
    }

    @Test
    void doubleNegationAndUnclosedOrGroupsEvaluateCleanly() {
        OreGlob dblNeg = compile("!!ingotIron", false).getInstance();
        OreGlob openOr = compile("(ingot* | plate*", false).getInstance();
        OreGlob wildcardRun = compile("*?*??", false).getInstance();
        OreGlob negTrailingEof = compile("!(ingot*", false).getInstance();

        assertNotNull(((NodeOreGlob) dblNeg).getRoot());
        assertTrue(dblNeg.matches("ingotIron") && !dblNeg.matches("plateIron"));
        assertTrue(openOr.matches("ingotCopper") && openOr.matches("plateCopper"));
        assertTrue(wildcardRun.matches("abc") && !wildcardRun.matches("ab"));
        assertTrue(negTrailingEof.matches("plateIron") && !negTrailingEof.matches("ingotIron"));
    }
}
