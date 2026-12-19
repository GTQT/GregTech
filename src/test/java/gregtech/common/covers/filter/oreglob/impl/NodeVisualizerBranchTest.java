package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlobTextBuilder;
import gregtech.api.util.oreglob.OreGlobTextFormatting;
import gregtech.common.covers.filter.oreglob.node.BranchType;
import gregtech.common.covers.filter.oreglob.node.OreGlobNodes;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NodeVisualizerBranchTest {

    private static OreGlobTextBuilder builder() {
        return new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING, "  ");
    }

    @Test
    void groupFormatsPositiveInlineAndNegatedIndented() {
        OreGlobTextBuilder pos = builder();
        new NodeVisualizer(pos, 1, NodeVisualizerTest.XML_STUB).group(OreGlobNodes.empty(), false);
        assertEquals(Arrays.asList("empty"), pos.getLines());

        OreGlobTextBuilder neg = builder();
        new NodeVisualizer(neg, 1, NodeVisualizerTest.XML_STUB).group(
                OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("b", false)), true);
        assertEquals(Arrays.asList("group", "    match:a", "    nextmatch:b"), neg.getLines());
    }

    @Test
    void orAndNorBranchesFormatExactHeadersAndIndentation() {
        OreGlobTextBuilder orB = builder();
        new NodeVisualizer(orB, 1, NodeVisualizerTest.XML_STUB).branch(
                BranchType.OR, Arrays.asList(
                        OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("x", false)),
                        OreGlobNodes.match("b")), false);
        assertEquals(Arrays.asList("or", "  startmatch:a", "    nextmatch:x", "  entrymatch:b"), orB.getLines());

        OreGlobTextBuilder norB = builder();
        new NodeVisualizer(norB, 0, NodeVisualizerTest.XML_STUB).branch(
                BranchType.OR, Arrays.asList(OreGlobNodes.match("a"), OreGlobNodes.match("b")), true);
        assertEquals(Arrays.asList("nor", "startmatch:a", "entrymatch:b"), norB.getLines());
    }

    @Test
    void andAndNandBranchesFormatExactHeadersAndIndentation() {
        OreGlobTextBuilder andB = builder();
        new NodeVisualizer(andB, 1, NodeVisualizerTest.XML_STUB).branch(
                BranchType.AND, Arrays.asList(
                        OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("x", false)),
                        OreGlobNodes.match("b")), false);
        assertEquals(Arrays.asList("and", "  startmatch:a", "    nextmatch:x", "  entrymatch:b"), andB.getLines());

        OreGlobTextBuilder nandB = builder();
        new NodeVisualizer(nandB, 0, NodeVisualizerTest.XML_STUB).branch(
                BranchType.AND, Arrays.asList(OreGlobNodes.match("a"), OreGlobNodes.match("b")), true);
        assertEquals(Arrays.asList("nand", "startmatch:a", "entrymatch:b"), nandB.getLines());
    }

    @Test
    void xorAndXnorBranchesFormatNestedExactIndentation() {
        OreGlobTextBuilder xorB = builder();
        new NodeVisualizer(xorB, 1, NodeVisualizerTest.XML_STUB).branch(
                BranchType.XOR, Arrays.asList(
                        OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("x", false)),
                        OreGlobNodes.match("b"),
                        OreGlobNodes.append(OreGlobNodes.match("c"), OreGlobNodes.match("y", false))), false);
        List<String> expectedXor = Arrays.asList(
                "xor",
                "  entrymatch:a",
                "    nextmatch:x",
                "  entryxor",
                "    entrymatch:b",
                "    entrymatch:c",
                "      nextmatch:y");
        assertEquals(expectedXor, xorB.getLines());

        OreGlobTextBuilder xnorB = builder();
        new NodeVisualizer(xnorB, 0, NodeVisualizerTest.XML_STUB).branch(
                BranchType.XOR, Arrays.asList(OreGlobNodes.match("a"), OreGlobNodes.match("b")), true);
        assertEquals(Arrays.asList("xnor", "entrymatch:a", "entrymatch:b"), xnorB.getLines());
    }

    @Test
    void staticLeafHelpersEmitExpectedStringsWithStubLocalizer() {
        OreGlobTextBuilder b = builder();
        NodeVisualizer.everything(b, NodeVisualizerTest.XML_STUB);
        NodeVisualizer.impossible(b, NodeVisualizerTest.XML_STUB);
        NodeVisualizer.nonempty(b, NodeVisualizerTest.XML_STUB);
        NodeVisualizer.empty(b, NodeVisualizerTest.XML_STUB);
        NodeVisualizer.error(b, NodeVisualizerTest.XML_STUB);
        assertEquals(Arrays.asList("everythingimpossiblenonemptyemptyerror"), b.getLines());
    }
}
