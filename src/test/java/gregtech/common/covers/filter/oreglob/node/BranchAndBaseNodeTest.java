package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BranchAndBaseNodeTest {

    @Test
    void branchNodeVisitsSingleAsGroupAndMultipleAsBranch() {
        List<String> calls = new ArrayList<>();
        NodeVisitor visitor = new NodeVisitor.Base() {
            @Override
            public void group(OreGlobNode node, boolean not) {
                calls.add("group:" + not);
            }

            @Override
            public void branch(BranchType type, List<OreGlobNode> nodes, boolean not) {
                calls.add(type + ":" + nodes.size() + ":" + not);
            }
        };

        BranchNode single = new BranchNode(BranchType.OR, Collections.singletonList(OreGlobNodes.empty()));
        BranchNode multi = new BranchNode(BranchType.XOR, Arrays.asList(OreGlobNodes.match("a"), OreGlobNodes.match("b")));
        multi.setNegated(true);
        single.visit(visitor);
        multi.visit(visitor);

        assertEquals(Arrays.asList("group:false", "XOR:2:true"), calls);
    }

    @Test
    void branchNodeComputesMatchDescriptionForAllSizesTypesAndNegation() {
        BranchNode emptyAnd = new BranchNode(BranchType.AND, Collections.emptyList());
        BranchNode emptyOr = new BranchNode(BranchType.OR, Collections.emptyList());
        BranchNode single = new BranchNode(BranchType.OR, Collections.singletonList(OreGlobNodes.empty()));
        BranchNode orNode = new BranchNode(BranchType.OR, Arrays.asList(OreGlobNodes.empty(), OreGlobNodes.nonempty()));
        BranchNode andNode = new BranchNode(BranchType.AND, Arrays.asList(OreGlobNodes.empty(), OreGlobNodes.nonempty()));
        BranchNode xorNode = new BranchNode(BranchType.XOR, Arrays.asList(OreGlobNodes.empty(), OreGlobNodes.empty()));
        BranchNode negXor = new BranchNode(BranchType.XOR, Arrays.asList(OreGlobNodes.empty(), OreGlobNodes.nonempty()));
        negXor.setNegated(true);

        assertEquals(MatchDescription.EVERYTHING, emptyAnd.getMatchDescription());
        assertEquals(MatchDescription.NOTHING, emptyOr.getMatchDescription());
        assertEquals(MatchDescription.EMPTY, single.getMatchDescription());
        assertEquals(MatchDescription.EVERYTHING, orNode.getMatchDescription());
        assertEquals(MatchDescription.NOTHING, andNode.getMatchDescription());
        assertEquals(MatchDescription.NOTHING, xorNode.getMatchDescription());
        assertEquals(MatchDescription.NOTHING, negXor.getMatchDescription());
    }

    @Test
    void branchNodePropertyEqualityIgnoresOrderAndRejectsMismatches() {
        OreGlobNode a = OreGlobNodes.match("a");
        OreGlobNode b = OreGlobNodes.match("b");
        OreGlobNode c = OreGlobNodes.match("c");
        BranchNode ab = new BranchNode(BranchType.OR, Arrays.asList(a, b));
        BranchNode ba = new BranchNode(BranchType.OR, Arrays.asList(b, a));
        BranchNode ac = new BranchNode(BranchType.OR, Arrays.asList(a, c));
        BranchNode aa = new BranchNode(BranchType.OR, Arrays.asList(a, a));
        BranchNode andAb = new BranchNode(BranchType.AND, Arrays.asList(a, b));
        BranchNode oneA = new BranchNode(BranchType.OR, Collections.singletonList(a));

        assertTrue(ab.isPropertyEqualTo(ba));
        assertFalse(ab.isPropertyEqualTo(ac));
        assertFalse(ab.isPropertyEqualTo(aa));
        assertFalse(aa.isPropertyEqualTo(ab));
        assertFalse(ab.isPropertyEqualTo(andAb));
        assertFalse(ab.isPropertyEqualTo(oneA));
        assertFalse(ab.isPropertyEqualTo(a));
    }

    @Test
    void baseNodeHandlesNullStructuralChecksAndCacheInvalidation() {
        OreGlobNode empty = OreGlobNodes.empty();
        OreGlobNode match = OreGlobNodes.match("iron");
        OreGlobNode otherMatch = OreGlobNodes.match("iron");

        assertTrue(OreGlobNode.isStructurallyEqualTo(null, null));
        assertTrue(OreGlobNode.isStructurallyEqualTo(null, empty));
        assertFalse(OreGlobNode.isStructurallyEqualTo(null, match));
        assertTrue(OreGlobNode.isStructurallyEqualTo(empty, null));
        assertFalse(OreGlobNode.isStructurallyEqualTo(match, null));
        assertTrue(match.isStructurallyEqualTo(match));
        assertTrue(OreGlobNode.isStructurallyEqualTo(match, otherMatch));

        assertTrue(match.is(MatchDescription.OTHER_EXCLUDING_EMPTY));
        match.setNegated(true);
        assertFalse(match.isStructurallyEqualTo(otherMatch));
        assertTrue(match.is(MatchDescription.OTHER_INCLUDING_EMPTY));

        match.setNext(OreGlobNodes.nothing());
        assertTrue(match.hasNext());
        assertTrue(match.is(MatchDescription.NOTHING));
        match.setNext(OreGlobNodes.nothing());
        assertTrue(match.is(MatchDescription.NOTHING));
    }
}
