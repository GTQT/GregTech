package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.GTLog;
import gregtech.api.util.oreglob.OreGlobTextBuilder;
import gregtech.api.util.oreglob.OreGlobTextFormatting;
import gregtech.common.covers.filter.oreglob.node.OreGlobNodes;

import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

class NodeVisualizerTest {

    static final BiFunction<String, Object[], String> XML_STUB = (key, args) -> {
        String suffix = key.substring(key.lastIndexOf('.') + 1);
        if (key.endsWith(".not")) {
            suffix = key.substring(key.lastIndexOf('.', key.length() - 5) + 1);
        }
        return args.length == 1 ? "<node>" + suffix + ":<value>" + args[0] + "</value></node>" :
                "<node>" + suffix + "</node>";
    };

    private static String render(int indent, Consumer<NodeVisualizer> action) {
        OreGlobTextBuilder builder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
        action.accept(new NodeVisualizer(builder, indent, XML_STUB));
        return String.join("\n", builder.getLines());
    }

    @Test
    void sanitizeEscapesXmlAndRespectsExactCodepointBoundaries() {
        assertNull(NodeVisualizer.sanitize(null));
        assertEquals("plain", NodeVisualizer.sanitize("plain"));
        assertEquals("&lt;a&gt;&amp;b", NodeVisualizer.sanitize("<a>&b"));
        assertEquals("abcdef", NodeVisualizer.sanitize("abc\0def"));
        assertEquals("a&lt;b\tc\nd\re", NodeVisualizer.sanitize("a<b\tc\nd\re\u0007"));
        assertEquals(" ", NodeVisualizer.sanitize("\u001F \u0000"));
        assertEquals("\uD7FF\uE000\uFFFD", NodeVisualizer.sanitize("\uD7FF\uE000\uFFFD\uFFFE"));
        assertEquals("\uD800\uDC00\uDBFF\uDFFF", NodeVisualizer.sanitize("\uD800\uDC00\uDBFF\uDFFF"));
    }

    @Test
    void visitsMatchCharsAndCharsOrMoreWithExactText() {
        assertEquals("match:a&b\n  nextmatch:c", render(1, v -> v.visit(
                OreGlobNodes.append(OreGlobNodes.match("a&b"), OreGlobNodes.match("c", false)))));
        assertEquals("match:z", render(0, v -> v.match("z", true, false)));
        assertEquals("match.not:x", render(0, v -> v.match("x", false, true)));
        assertEquals("char", render(0, v -> v.chars(1, false)));
        assertEquals("char.not", render(0, v -> v.chars(1, true)));
        assertEquals("chars:3", render(0, v -> v.chars(3, false)));
        assertEquals("chars.not:3", render(0, v -> v.chars(3, true)));
        assertEquals("chars_or_more:2", render(0, v -> v.charsOrMore(2, false)));
        assertEquals("chars_or_more.not:2", render(0, v -> v.charsOrMore(2, true)));
    }

    @Test
    void visitsExactLeavesAndOreGlobReturnValues() {
        OreGlobTextBuilder impBuilder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
        assertSame(impBuilder, ImpossibleOreGlob.getInstance().visualize(impBuilder, XML_STUB));
        assertEquals(Arrays.asList("impossible"), impBuilder.getLines());

        OreGlobTextBuilder nodeBuilder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
        assertSame(nodeBuilder, new NodeOreGlob(OreGlobNodes.everything()).visualize(nodeBuilder, XML_STUB));
        assertEquals(Arrays.asList("everything"), nodeBuilder.getLines());

        assertEquals("everything", render(0, NodeVisualizer::everything));
        assertEquals("nonempty", render(0, NodeVisualizer::nonempty));
        assertEquals("empty", render(1, NodeVisualizer::empty));
        assertEquals("error", render(0, NodeVisualizer::error));
        assertEquals("impossible", render(0, NodeVisualizer::nothing));
    }

    @Test
    void invalidXmlFallsBackToRawLocalizerString() {
        Logger prev = GTLog.logger;
        GTLog.logger = mock(Logger.class);
        try {
            OreGlobTextBuilder fb = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
            new NodeVisualizer(fb, (k, a) -> "<broken").everything();
            assertEquals(Arrays.asList("<broken"), fb.getLines());
        } finally {
            GTLog.logger = prev;
        }
    }
}
