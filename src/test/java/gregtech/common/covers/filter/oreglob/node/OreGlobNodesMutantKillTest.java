package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobNodesMutantKillTest {

    @Test
    void orAndXorLoopIndicesSurviveRemovalsFollowedByMoreNodes() {
        OreGlobNode orRes = OreGlobNodes.or(new ArrayList<>(Arrays.asList(
                OreGlobNodes.nonempty(), OreGlobNodes.match("a"), OreGlobNodes.match("b"))));
        assertEquals(MatchDescription.NONEMPTY, orRes.getMatchDescription());
        assertFalse(orRes instanceof BranchNode);

        OreGlobNode andRes = OreGlobNodes.and(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.everything(), OreGlobNodes.nonempty())));
        assertTrue(andRes instanceof MatchNode);

        OreGlobNode xorNothing = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.nothing(), OreGlobNodes.nothing())));
        assertTrue(xorNothing instanceof MatchNode);

        OreGlobNode xorEverything = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.everything(), OreGlobNodes.everything())));
        assertFalse(xorEverything.isNegated());
        assertTrue(xorEverything instanceof MatchNode);

        OreGlobNode xorComplement = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.empty(), OreGlobNodes.nonempty(), OreGlobNodes.nothing())));
        assertTrue(xorComplement.isNegated());
        assertTrue(xorComplement instanceof MatchNode);
    }

    @Test
    void appendPreservesAndResetsNextPointersForMatchNodes() {
        OreGlobNode m1 = OreGlobNodes.match("a");
        OreGlobNode m2 = OreGlobNodes.match("b");
        OreGlobNode tail = OreGlobNodes.match("z");
        m2.setNext(tail);
        OreGlobNode joined = OreGlobNodes.append(m1, m2);
        assertEquals(MatchDescription.OTHER_EXCLUDING_EMPTY, joined.getMatchDescription());
        assertSame(tail, joined.getNext());

        OreGlobNode nm1 = OreGlobNodes.not(OreGlobNodes.match("a"));
        OreGlobNode nm2 = OreGlobNodes.not(OreGlobNodes.match("a"));
        nm2.setNext(tail);
        assertSame(tail, OreGlobNodes.append(nm1, nm2).getNext());

        OreGlobNode dx1 = OreGlobNodes.not(OreGlobNodes.match("x"));
        OreGlobNode dx2 = OreGlobNodes.not(OreGlobNodes.match("y"));
        dx2.setNext(tail);
        OreGlobNode merged = OreGlobNodes.append(dx1, dx2);
        assertSame(tail, merged.getNext());
        assertNull(dx1.getNext());
        assertNull(dx2.getNext());
    }

    @Test
    void appendAnyCharNodesResetsOrTransfersTail() {
        OreGlobNode tail = OreGlobNodes.match("z");
        OreGlobNode c1 = OreGlobNodes.chars(2, false);
        c1.setNext(tail);
        OreGlobNode all = OreGlobNodes.append(c1, OreGlobNodes.everything());
        assertNull(all.getNext());

        OreGlobNode c2 = OreGlobNodes.chars(2, true);
        c2.setNext(tail);
        OreGlobNode nonEmpty = OreGlobNodes.append(c2, OreGlobNodes.nonempty());
        assertNull(nonEmpty.getNext());

        OreGlobNode c3 = OreGlobNodes.chars(2, false);
        OreGlobNode c4 = OreGlobNodes.chars(3, false);
        c4.setNext(tail);
        OreGlobNode combined = OreGlobNodes.append(c3, c4);
        assertEquals(5, ((AnyCharNode) combined).amount);
        assertSame(tail, combined.getNext());
    }

    @Test
    void emptyNodeEqualityAndStaticStructuralMismatchReturnExpectedBooleans() {
        OreGlobNode empty = OreGlobNodes.empty();
        assertTrue(empty.isPropertyEqualTo(OreGlobNodes.empty()));
        assertFalse(empty.isPropertyEqualTo(OreGlobNodes.everything()));
        assertTrue(OreGlobNode.isStructurallyEqualTo(null, empty));
        assertTrue(OreGlobNode.isStructurallyEqualTo(empty, null));
        assertTrue(OreGlobNode.isStructurallyEqualTo(OreGlobNodes.match("a"), OreGlobNodes.match("a")));
        assertFalse(OreGlobNode.isStructurallyEqualTo(OreGlobNodes.match("a"), OreGlobNodes.match("b")));
    }
}
