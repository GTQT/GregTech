package gregtech.common.covers.filter.oreglob.node;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchDescriptionPropertyTest {

    @Property
    void complementIsInvolutionAndFlipsEmptyAndCompleteness(@ForAll MatchDescription desc) {
        MatchDescription comp = desc.complement();
        assertEquals(desc, comp.complement());
        assertEquals(!desc.canMatchNothing(), comp.canMatchNothing());
        assertEquals(desc.isComplete(), comp.isComplete());
        assertEquals(desc.isIncomplete(), comp.isIncomplete());
        assertTrue(MatchDescription.EVERYTHING.covers(desc));
        assertTrue(desc.covers(MatchDescription.NOTHING));
    }

    @Property
    void orAndXorAreCommutativeWithExactIdentities(@ForAll MatchDescription a, @ForAll MatchDescription b) {
        assertEquals(a.or(b), b.or(a));
        assertEquals(a.and(b), b.and(a));
        assertEquals(a.xor(b), b.xor(a));
        assertEquals(a, a.or(MatchDescription.NOTHING));
        assertEquals(MatchDescription.EVERYTHING, a.or(MatchDescription.EVERYTHING));
        assertEquals(a, a.and(MatchDescription.EVERYTHING));
        assertEquals(MatchDescription.NOTHING, a.and(MatchDescription.NOTHING));
        assertEquals(a, a.xor(MatchDescription.NOTHING));
        assertEquals(a.complement(), a.xor(MatchDescription.EVERYTHING));
        assertEquals(MatchDescription.NOTHING, a.append(MatchDescription.NOTHING));
        assertEquals(a, MatchDescription.EMPTY.append(a));
    }

    @Property
    void completeDescriptionsSatisfySelfXorAndComplementLaws(@ForAll MatchDescription a) {
        if (a.isComplete()) {
            assertEquals(MatchDescription.NOTHING, a.xor(a));
            assertEquals(MatchDescription.EVERYTHING, a.xor(a.complement()));
            assertEquals(MatchDescription.EVERYTHING, a.or(a.complement()));
            assertEquals(MatchDescription.NOTHING, a.and(a.complement()));
            assertTrue(a.covers(a));
        } else {
            assertEquals(MatchDescription.OTHER_EXCLUDING_EMPTY, a.xor(a));
            assertFalse(a.covers(a));
        }
    }

    @Property
    void coversImpliesCanMatchFlagsAreMonotonic(@ForAll MatchDescription sup, @ForAll MatchDescription sub) {
        if (sup.covers(sub)) {
            if (sub.canMatchNothing()) {
                assertTrue(sup.canMatchNothing());
            }
            if (sub.canMatchNonEmpty()) {
                assertTrue(sup.canMatchNonEmpty());
            }
        }
    }
}
