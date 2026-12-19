package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobNodesAppendTest {

    @Test
    void appendShortCircuitsEmptyAndNothingAndRejectsZeroVarargs() {
        OreGlobNode match = OreGlobNodes.match("ingot");
        assertThrows(IllegalArgumentException.class, OreGlobNodes::append);
        assertTrue(OreGlobNodes.append(OreGlobNodes.nothing(), match).is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.append(match, OreGlobNodes.nothing()).is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.append(match, OreGlobNodes.empty()).isStructurallyEqualTo(match));
        assertTrue(OreGlobNodes.append(OreGlobNodes.empty(), match).isStructurallyEqualTo(match));
        assertTrue(OreGlobNodes.append(match).isStructurallyEqualTo(match));
    }

    @Test
    void appendMergesPositiveAndSingleCharNegatedMatchNodes() {
        OreGlobNode merged = OreGlobNodes.append(OreGlobNodes.match("in"), OreGlobNodes.match("got"));
        assertTrue(merged instanceof MatchNode && ((MatchNode) merged).match.equals("ingot"));

        OreGlobNode diffCase = OreGlobNodes.append(OreGlobNodes.match("in", true), OreGlobNodes.match("got", false));
        assertNotNull(diffCase.getNext());

        OreGlobNode mixedNeg = OreGlobNodes.append(OreGlobNodes.not(OreGlobNodes.match("a")), OreGlobNodes.match("b"));
        assertNotNull(mixedNeg.getNext());

        OreGlobNode sameNegChar = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.match("a")), OreGlobNodes.not(OreGlobNodes.match("A")));
        assertTrue(sameNegChar instanceof MatchNode && sameNegChar.isNegated());
        assertNull(sameNegChar.getNext());

        OreGlobNode diffNegChar = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.match("a")), OreGlobNodes.not(OreGlobNodes.match("b")),
                OreGlobNodes.match("z"));
        assertTrue(diffNegChar instanceof BranchNode);
        assertNotNull(diffNegChar.getNext());
    }

    @Test
    void appendNegatedMultiCharPreservesTailNode() {
        OreGlobNode multiNoTail = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.match("ab")), OreGlobNodes.not(OreGlobNodes.match("cd")));
        assertTrue(multiNoTail.is(MatchDescription.EVERYTHING));
        assertNull(multiNoTail.getNext());

        OreGlobNode multiWithTail = OreGlobNodes.append(
                OreGlobNodes.not(OreGlobNodes.match("ab")), OreGlobNodes.not(OreGlobNodes.match("cd")),
                OreGlobNodes.match("z"));
        assertTrue(multiWithTail instanceof EverythingNode);
        assertNotNull(multiWithTail.getNext());
        assertTrue(multiWithTail.getNext().isPropertyEqualTo(OreGlobNodes.match("z")));
    }

    @Test
    void appendMergesAnyCharWithEverythingAndNonempty() {
        assertTrue(OreGlobNodes.append(new AnyCharNode(0, false), OreGlobNodes.everything())
                .is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.append(new AnyCharNode(1, false), OreGlobNodes.everything())
                .is(MatchDescription.NONEMPTY));
        AnyCharNode twoStar = (AnyCharNode) OreGlobNodes.append(new AnyCharNode(2, false), OreGlobNodes.everything());
        assertTrue(twoStar.more && twoStar.amount == 2);
        AnyCharNode twoMoreStar = (AnyCharNode) OreGlobNodes.append(new AnyCharNode(2, true), OreGlobNodes.everything());
        assertTrue(twoMoreStar.more && twoMoreStar.amount == 2);

        assertTrue(OreGlobNodes.append(new AnyCharNode(0, false), OreGlobNodes.nonempty())
                .is(MatchDescription.NONEMPTY));
        AnyCharNode fixedPlusNonEmpty = (AnyCharNode) OreGlobNodes.append(
                new AnyCharNode(2, false), OreGlobNodes.nonempty());
        assertTrue(fixedPlusNonEmpty.more && fixedPlusNonEmpty.amount == 3);
        AnyCharNode morePlusNonEmpty = (AnyCharNode) OreGlobNodes.append(
                new AnyCharNode(2, true), OreGlobNodes.nonempty());
        assertTrue(morePlusNonEmpty.more && morePlusNonEmpty.amount == 3);
    }

    @Test
    void appendMergesConsecutiveAnyCharNodesAndKeepsNegatedSeparate() {
        assertTrue(OreGlobNodes.append(new AnyCharNode(0, false), new AnyCharNode(0, false))
                .is(MatchDescription.EMPTY));
        assertTrue(OreGlobNodes.append(new AnyCharNode(0, false), new AnyCharNode(0, true))
                .is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.append(new AnyCharNode(1, false), new AnyCharNode(0, true))
                .is(MatchDescription.NONEMPTY));
        AnyCharNode combined = (AnyCharNode) OreGlobNodes.append(new AnyCharNode(2, false), new AnyCharNode(3, true));
        assertEquals(5, combined.amount);
        assertTrue(combined.more);

        OreGlobNode negChar = OreGlobNodes.not(new AnyCharNode(2, false));
        OreGlobNode negAppended = OreGlobNodes.append(negChar, OreGlobNodes.everything());
        assertFalse(negAppended.is(MatchDescription.EVERYTHING));
        assertNotNull(negAppended.getNext());
    }
}
