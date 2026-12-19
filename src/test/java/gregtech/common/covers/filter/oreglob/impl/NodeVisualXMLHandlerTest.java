package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlobTextBuilder;
import gregtech.api.util.oreglob.OreGlobTextFormatting;
import gregtech.api.util.oreglob.VisualizationHint;

import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.Test;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeVisualXMLHandlerTest {

    private static String parse(String xml, OreGlobTextFormatting formatting)
            throws ParserConfigurationException, SAXException, IOException {
        OreGlobTextBuilder builder = new OreGlobTextBuilder(formatting);
        SAXParserFactory.newInstance().newSAXParser().parse(
                new ByteArrayInputStream(xml.getBytes("UTF-8")),
                new NodeVisualXMLHandler(builder));
        return String.join("\n", builder.getLines());
    }

    @Test
    void handlesAllStandardTagsAndAvoidsLiteralNullForNoFormatting() throws Exception {
        String xml = "<root><text>a</text><node>b<value>c</value><not>d</not></node>" +
                "<label>e</label><logic>f</logic><error>g</error></root>";
        String plain = parse(xml, OreGlobTextFormatting.NO_FORMATTING);
        String colored = parse(xml, OreGlobTextFormatting.DEFAULT_FORMATTING);

        assertEquals("abcdefg", plain);
        assertFalse(plain.contains("null"));
        assertTrue(colored.contains(TextFormatting.GOLD.toString()));
        assertTrue(colored.contains(TextFormatting.RED.toString()));
    }

    @Test
    void resetsInsteadOfAppendingNullAndInheritsParentFormatting() throws Exception {
        OreGlobTextFormatting partial = hint -> hint == VisualizationHint.LOGIC ? TextFormatting.GOLD : null;
        String switchResult = parse("<root><logic>and</logic><node>x</node><value>y</value></root>", partial);
        String inheritResult = parse("<root><logic>a<value>b</value></logic>c</root>", partial);

        assertFalse(switchResult.contains("null"));
        assertTrue(switchResult.contains(TextFormatting.GOLD + "and"));
        assertTrue(switchResult.contains(TextFormatting.RESET + "x"));
        assertEquals(TextFormatting.GOLD + "ab" + TextFormatting.RESET + "c", inheritResult);
    }

    @Test
    void reportsNestedRootUnknownElementMismatchedEndAndWhitespace() {
        OreGlobTextBuilder builder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING);
        NodeVisualXMLHandler handler = new NodeVisualXMLHandler(builder);
        handler.startElement("", "root", "root", null);
        handler.startElement("", "root", "root", null);
        handler.startElement("", "bogus", "bogus", null);
        handler.endElement("", "text", "text");
        handler.endElement("", "bogus", "bogus");
        handler.ignorableWhitespace("  ".toCharArray(), 0, 2);

        String out = String.join("\n", builder.getLines());
        assertTrue(out.contains("Unknown element: <root>"));
        assertTrue(out.contains("Unknown element: <bogus>"));
        assertTrue(out.contains("Cannot end formatting: <text>"));
        assertTrue(out.endsWith("  "));
    }

    @Test
    void endElementRejectsEveryMismatchedFormattingTag() {
        OreGlobTextBuilder builder = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING);
        NodeVisualXMLHandler handler = new NodeVisualXMLHandler(builder);
        String[] tags = { "text", "node", "value", "not", "label", "logic", "error" };
        handler.startElement("", "node", "node", null);
        handler.characters("a".toCharArray(), 0, 1);
        handler.endElement("", "node", "node");
        handler.characters("b".toCharArray(), 0, 1);
        for (String tag : tags) {
            handler.endElement("", tag, tag);
        }
        handler.startElement("", "node", "node", null);
        handler.endElement("", "text", "text");
        String out = String.join("\n", builder.getLines());
        for (String tag : tags) {
            assertTrue(out.contains("Cannot end formatting: <" + tag + ">"));
        }
    }
}
