package gregtech.common.covers.filter.oreglob.impl;

import gregtech.common.covers.filter.oreglob.node.BranchType;
import gregtech.common.covers.filter.oreglob.node.OreGlobNode;
import gregtech.common.covers.filter.oreglob.node.OreGlobNodes;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeInterpreterTest {

    @Test
    void matchAndCaseFlagsAndNegationEvaluateCorrectly() {
        OreGlobNode ci = OreGlobNodes.match("ingot", true);
        OreGlobNode cs = OreGlobNodes.match("ingot", false);
        OreGlobNode neg = OreGlobNodes.not(OreGlobNodes.match("ab", false));

        assertTrue(new NodeInterpreter("INGOT").evaluate(ci).isMatch());
        assertFalse(new NodeInterpreter("INGOT").evaluate(cs).isMatch());
        assertTrue(new NodeInterpreter("ingot").evaluate(cs).isMatch());
        assertFalse(new NodeInterpreter("ab").evaluate(neg).isMatch());
        assertTrue(new NodeInterpreter("ac").evaluate(neg).isMatch());
        assertTrue(new NodeInterpreter("").evaluate(neg).isMatch());
        assertFalse(new NodeInterpreter("zzz")
                .evaluate(OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("b"))).isMatch());
    }

    @Test
    void charsAndCharsOrMoreBoundNegatedStatesToInputLength() {
        OreGlobNode fiveChars = OreGlobNodes.chars(5, false);
        OreGlobNode notFiveChars = OreGlobNodes.not(OreGlobNodes.chars(5, false));
        OreGlobNode fiveOrMore = OreGlobNodes.chars(5, true);
        OreGlobNode notFiveOrMore = OreGlobNodes.not(OreGlobNodes.chars(5, true));
        OreGlobNode maxChars = OreGlobNodes.not(OreGlobNodes.chars(Integer.MAX_VALUE, true));
        OreGlobNode notCharsTail = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.chars(5, false)), OreGlobNodes.empty());

        assertFalse(new NodeInterpreter("a").evaluate(fiveChars).isMatch());
        assertTrue(new NodeInterpreter("abcde").evaluate(fiveChars).isMatch());
        assertTrue(new NodeInterpreter("a").evaluate(notFiveChars).isMatch());
        assertFalse(new NodeInterpreter("abcde").evaluate(notFiveChars).isMatch());
        assertTrue(new NodeInterpreter("abcdef").evaluate(notFiveChars).isMatch());
        assertTrue(new NodeInterpreter("a").evaluate(notCharsTail).isMatch());
        assertTrue(new NodeInterpreter("abcde").evaluate(fiveOrMore).isMatch());
        assertTrue(new NodeInterpreter("abcd").evaluate(notFiveOrMore).isMatch());
        assertFalse(new NodeInterpreter("abcde").evaluate(notFiveOrMore).isMatch());
        assertTrue(new NodeInterpreter("abc").evaluate(maxChars).isMatch());
    }

    @Test
    void branchOrAndXorAndLeafNodesEvaluateAllPaths() {
        NodeInterpreter orInterp = new NodeInterpreter("ab");
        orInterp.branch(BranchType.OR, Arrays.asList(OreGlobNodes.everything(), OreGlobNodes.match("ab")), false);
        assertTrue(orInterp.isMatch());

        NodeInterpreter andInterp = new NodeInterpreter("ab");
        andInterp.branch(BranchType.AND, Arrays.asList(OreGlobNodes.nothing(), OreGlobNodes.everything()), false);
        assertFalse(andInterp.isMatch());

        NodeInterpreter xorInterp = new NodeInterpreter("ab");
        xorInterp.branch(BranchType.XOR, Arrays.asList(OreGlobNodes.match("ab"), OreGlobNodes.match("ab")), false);
        assertFalse(xorInterp.isMatch());

        NodeInterpreter negAll = new NodeInterpreter("ab");
        negAll.group(OreGlobNodes.everything(), true);
        assertFalse(negAll.isMatch());

        assertTrue(new NodeInterpreter("").evaluate(OreGlobNodes.empty()).isMatch());
        assertFalse(new NodeInterpreter("x").evaluate(OreGlobNodes.empty()).isMatch());
        assertTrue(new NodeInterpreter("x").evaluate(OreGlobNodes.nonempty()).isMatch());
        assertFalse(new NodeInterpreter("").evaluate(OreGlobNodes.nonempty()).isMatch());
        assertFalse(new NodeInterpreter("x").evaluate(OreGlobNodes.nothing()).isMatch());
        assertFalse(new NodeInterpreter("x").evaluate(OreGlobNodes.error()).isMatch());
    }

    @Test
    void charsNegatedMatchesAndChainedNextNodeRespectsInputLength() {
        OreGlobNode negCharsThenX = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.chars(3, false)), OreGlobNodes.match("x", false));
        OreGlobNode negMoreThenChar = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.chars(4, true)), OreGlobNodes.chars(1, false));
        OreGlobNode negMoreThenTwo = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.chars(4, true)), OreGlobNodes.chars(2, false));
        OreGlobNode maxSingleChars = OreGlobNodes.not(OreGlobNodes.chars(Integer.MAX_VALUE, false));

        assertFalse(new NodeInterpreter("a").evaluate(negCharsThenX).isMatch());
        assertTrue(new NodeInterpreter("x").evaluate(negCharsThenX).isMatch());
        assertTrue(new NodeInterpreter("a").evaluate(negMoreThenChar).isMatch());
        assertFalse(new NodeInterpreter("a").evaluate(negMoreThenTwo).isMatch());
        assertTrue(new NodeInterpreter("ab").evaluate(negMoreThenTwo).isMatch());
        assertTrue(new NodeInterpreter("ab").evaluate(maxSingleChars).isMatch());
    }
}
