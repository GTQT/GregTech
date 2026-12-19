package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobNodesBranchTest {

    @Test
    void factoryMethodsSimplifyTrivialInputs() {
        assertTrue(OreGlobNodes.match("") instanceof EmptyNode);
        assertTrue(OreGlobNodes.match("x") instanceof MatchNode);
        assertTrue(OreGlobNodes.chars(0, false) instanceof EmptyNode);
        assertTrue(OreGlobNodes.chars(0, true) instanceof EverythingNode);
        assertTrue(OreGlobNodes.chars(1, true).is(MatchDescription.NONEMPTY));
        assertTrue(OreGlobNodes.chars(2, false) instanceof AnyCharNode);
        assertTrue(OreGlobNodes.group(OreGlobNodes.empty()) instanceof GroupNode);
        assertTrue(OreGlobNodes.error() instanceof ErrorNode);
        assertTrue(OreGlobNodes.nothing().is(MatchDescription.NOTHING));

        OreGlobNode seq = OreGlobNodes.append(OreGlobNodes.match("a"), OreGlobNodes.match("b", false));
        OreGlobNode negSeq = OreGlobNodes.not(seq);
        assertTrue(negSeq instanceof GroupNode && negSeq.isNegated());
        assertTrue(OreGlobNodes.isNegatedMatch(OreGlobNodes.not(OreGlobNodes.match("a"))));
        assertFalse(OreGlobNodes.isNegatedMatch(OreGlobNodes.match("a")));
        assertFalse(OreGlobNodes.isNegatedMatch(OreGlobNodes.nothing()));
    }

    @Test
    void orSimplifiesShortCircuitsCoverageAndSizeCases() {
        assertTrue(OreGlobNodes.or().is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.or(OreGlobNodes.match("a")).isPropertyEqualTo(OreGlobNodes.match("a")));
        assertTrue(OreGlobNodes.or(OreGlobNodes.match("a"), OreGlobNodes.everything()).is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.or(OreGlobNodes.empty(), OreGlobNodes.nothing()).is(MatchDescription.EMPTY));
        assertTrue(OreGlobNodes.or(OreGlobNodes.match("a"), OreGlobNodes.nonempty()).is(MatchDescription.NONEMPTY));
        assertTrue(OreGlobNodes.or(OreGlobNodes.nonempty(), OreGlobNodes.empty()).is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.or(OreGlobNodes.match("a"), OreGlobNodes.match("b")) instanceof BranchNode);
    }

    @Test
    void andSimplifiesShortCircuitsCoverageAndSizeCases() {
        assertTrue(OreGlobNodes.and().is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.and(OreGlobNodes.match("a")).isPropertyEqualTo(OreGlobNodes.match("a")));
        assertTrue(OreGlobNodes.and(OreGlobNodes.match("a"), OreGlobNodes.nothing()).is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.and(OreGlobNodes.empty(), OreGlobNodes.everything()).is(MatchDescription.EMPTY));
        assertTrue(OreGlobNodes.and(OreGlobNodes.match("a"), OreGlobNodes.nonempty())
                .is(MatchDescription.OTHER_EXCLUDING_EMPTY));
        assertTrue(OreGlobNodes.and(OreGlobNodes.empty(), OreGlobNodes.nonempty()).is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.and(OreGlobNodes.match("a"), OreGlobNodes.match("b")) instanceof BranchNode);
    }

    @Test
    void xorHandlesRedundantCancelAndComplementWithoutSkippingElements() {
        assertTrue(OreGlobNodes.xor().is(MatchDescription.NOTHING));
        assertTrue(OreGlobNodes.xor(OreGlobNodes.everything()).is(MatchDescription.EVERYTHING));
        assertTrue(OreGlobNodes.xor(OreGlobNodes.nothing(), OreGlobNodes.empty()).is(MatchDescription.EMPTY));
        assertTrue(OreGlobNodes.xor(OreGlobNodes.everything(), OreGlobNodes.empty()).is(MatchDescription.NONEMPTY));

        OreGlobNode canceledThenNothing = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.empty(), OreGlobNodes.empty(), OreGlobNodes.nothing())));
        assertTrue(canceledThenNothing.isPropertyEqualTo(OreGlobNodes.match("a")));
        assertFalse(canceledThenNothing.isNegated());

        OreGlobNode twoPairs = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.empty(), OreGlobNodes.empty(), OreGlobNodes.nonempty(), OreGlobNodes.nonempty())));
        assertTrue(twoPairs.is(MatchDescription.NOTHING));

        OreGlobNode compAndMatch = OreGlobNodes.xor(new ArrayList<>(Arrays.asList(
                OreGlobNodes.match("a"), OreGlobNodes.empty(), OreGlobNodes.match("b"), OreGlobNodes.nonempty())));
        assertTrue(compAndMatch instanceof BranchNode);
        assertTrue(compAndMatch.isNegated());
        assertEquals(2, ((BranchNode) compAndMatch).expressions.size());
    }
}
