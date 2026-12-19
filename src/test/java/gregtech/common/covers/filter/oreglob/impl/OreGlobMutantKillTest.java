package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlobCompileResult;
import gregtech.api.util.oreglob.OreGlobTextBuilder;
import gregtech.api.util.oreglob.OreGlobTextFormatting;
import gregtech.common.covers.filter.oreglob.node.BranchType;
import gregtech.common.covers.filter.oreglob.node.OreGlobNode;
import gregtech.common.covers.filter.oreglob.node.OreGlobNodes;

import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobMutantKillTest {

    private static final BiFunction<String, Object[], String> STUB = (k, a) -> k + Arrays.toString(a);

    private static OreGlobCompileResult compile(String expr) {
        return new OreGlobParser(expr, true, STUB).compile();
    }

    @Test
    void parserHandlesMaxBmpCharWarningFlagsReportLengthAndUnexpectedClose() {
        OreGlobCompileResult maxBmp = compile("a\uFFFFb");
        assertFalse(maxBmp.hasError());
        assertTrue(maxBmp.getInstance().matches("a\uFFFFb"));

        assertEquals(0, compile("!a b").getReports().length);
        assertEquals(0, compile("a!b").getReports().length);

        OreGlobCompileResult consecutive = compile("!(a)!bc|d");
        OreGlobCompileResult.Report warn = Arrays.stream(consecutive.getReports())
                .filter(r -> r.getMessage().contains("consecutive_negation"))
                .findFirst().orElseThrow(AssertionError::new);
        assertEquals(4, warn.getStart());
        assertEquals(1, warn.getLength());

        OreGlobCompileResult extraClose = compile(")");
        assertTrue(extraClose.hasError());
        assertEquals(1, extraClose.getReports().length);
    }

    @Test
    void interpreterComputesNonZeroMinInputStateAndNegatedCharBounds() {
        OreGlobNode afterPrefix = OreGlobNodes.append(
                OreGlobNodes.match("ab", false),
                OreGlobNodes.not(OreGlobNodes.chars(2, false)));
        assertTrue(new NodeInterpreter("ab").evaluate(afterPrefix).isMatch());
        assertFalse(new NodeInterpreter("abcd").evaluate(afterPrefix).isMatch());
        assertTrue(new NodeInterpreter("abc").evaluate(afterPrefix).isMatch());
        assertTrue(new NodeInterpreter("abcde").evaluate(afterPrefix).isMatch());

        OreGlobNode afterPrefixOrMore = OreGlobNodes.append(
                OreGlobNodes.match("ab", false),
                OreGlobNodes.not(OreGlobNodes.chars(2, true)));
        assertTrue(new NodeInterpreter("abc").evaluate(afterPrefixOrMore).isMatch());
        assertFalse(new NodeInterpreter("abcd").evaluate(afterPrefixOrMore).isMatch());

        OreGlobNode afterPrefixAll = OreGlobNodes.append(
                OreGlobNodes.match("ab", false),
                OreGlobNodes.not(OreGlobNodes.match("cd", false)));
        assertFalse(new NodeInterpreter("abcd").evaluate(afterPrefixAll).isMatch());
        assertTrue(new NodeInterpreter("abxy").evaluate(afterPrefixAll).isMatch());

        OreGlobNode multiState = OreGlobNodes.append(
                OreGlobNodes.or(OreGlobNodes.match("a", false), OreGlobNodes.match("abc", false)),
                OreGlobNodes.not(OreGlobNodes.chars(2, false)));
        assertFalse(new NodeInterpreter("abcde").evaluate(multiState).isMatch());
    }

    @Test
    void nodeVisualizerIndentsThreeWayXorAndXmlHandlerAppliesErrorFormatting()
            throws ParserConfigurationException, SAXException, IOException {
        OreGlobTextBuilder xorBuilder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
        OreGlobNode bChain = OreGlobNodes.append(OreGlobNodes.match("b"), OreGlobNodes.everything());
        OreGlobNode cChain = OreGlobNodes.append(OreGlobNodes.match("c"), OreGlobNodes.everything());
        OreGlobNode dChain = OreGlobNodes.append(OreGlobNodes.match("d"), OreGlobNodes.everything());
        new NodeVisualizer(xorBuilder, 0, STUB).branch(BranchType.XOR,
                Arrays.asList(OreGlobNodes.match("a"), bChain, cChain, dChain), false);
        String xorText = String.join("\n", xorBuilder.getLines());
        assertTrue(xorText.contains("\n    cover.ore_dictionary_filter.preview.next[]"), xorText);
        assertTrue(xorText.contains("\n      cover.ore_dictionary_filter.preview.next[]"), xorText);

        OreGlobTextBuilder errBuilder = new OreGlobTextBuilder(OreGlobTextFormatting.DEFAULT_FORMATTING);
        SAXParserFactory.newInstance().newSAXParser().parse(
                new InputSource(new StringReader("<root><bogus>x</bogus></root>")),
                new NodeVisualXMLHandler(errBuilder));
        String rendered = errBuilder.getStringBuilder().toString();
        assertTrue(rendered.contains(TextFormatting.RED + "** Unknown element: <bogus> **"), rendered);
    }
}
