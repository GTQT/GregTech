package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import static gregtech.common.covers.filter.oreglob.node.MatchDescription.EMPTY;
import static gregtech.common.covers.filter.oreglob.node.MatchDescription.EVERYTHING;
import static gregtech.common.covers.filter.oreglob.node.MatchDescription.NONEMPTY;
import static gregtech.common.covers.filter.oreglob.node.MatchDescription.NOTHING;
import static gregtech.common.covers.filter.oreglob.node.MatchDescription.OTHER_EXCLUDING_EMPTY;
import static gregtech.common.covers.filter.oreglob.node.MatchDescription.OTHER_INCLUDING_EMPTY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchDescriptionTest {

    private static final MatchDescription[] ALL = {
            EVERYTHING, NOTHING, NONEMPTY, EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY
    };

    @Test
    void predicatesAndComplementMatchExactFlags() {
        assertTrue(EVERYTHING.canMatchNonEmpty() && EVERYTHING.canMatchNothing() && EVERYTHING.isComplete());
        assertTrue(!NOTHING.canMatchNonEmpty() && !NOTHING.canMatchNothing() && NOTHING.isComplete());
        assertTrue(NONEMPTY.canMatchNonEmpty() && !NONEMPTY.canMatchNothing() && NONEMPTY.isComplete());
        assertTrue(!EMPTY.canMatchNonEmpty() && EMPTY.canMatchNothing() && EMPTY.isComplete());
        assertTrue(OTHER_EXCLUDING_EMPTY.canMatchNonEmpty() && !OTHER_EXCLUDING_EMPTY.canMatchNothing());
        assertTrue(OTHER_EXCLUDING_EMPTY.isIncomplete() && !OTHER_EXCLUDING_EMPTY.isComplete());
        assertTrue(OTHER_INCLUDING_EMPTY.canMatchNonEmpty() && OTHER_INCLUDING_EMPTY.canMatchNothing());
        assertTrue(OTHER_INCLUDING_EMPTY.isIncomplete() && !OTHER_INCLUDING_EMPTY.isComplete());

        assertEquals(NOTHING, EVERYTHING.complement());
        assertEquals(EVERYTHING, NOTHING.complement());
        assertEquals(EMPTY, NONEMPTY.complement());
        assertEquals(NONEMPTY, EMPTY.complement());
        assertEquals(OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY.complement());
        assertEquals(OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY.complement());
    }

    @Test
    void coversTableMatchesCompleteAndIncompleteSemantics() {
        for (MatchDescription d : ALL) {
            assertTrue(EVERYTHING.covers(d));
            assertEquals(d == NOTHING, NOTHING.covers(d));
            assertEquals(d == NOTHING, OTHER_EXCLUDING_EMPTY.covers(d));
            assertEquals(!d.canMatchNothing(), NONEMPTY.covers(d));
            assertEquals(!d.canMatchNonEmpty(), EMPTY.covers(d));
            assertEquals(!d.canMatchNonEmpty(), OTHER_INCLUDING_EMPTY.covers(d));
        }
        assertFalse(EMPTY.covers(NONEMPTY));
        assertFalse(NONEMPTY.covers(EMPTY));
    }

    @Test
    void appendTableCoversAllSixBySixPairs() {
        MatchDescription[][] expected = {
                { EVERYTHING, NOTHING, NONEMPTY, EVERYTHING, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { NOTHING, NOTHING, NOTHING, NOTHING, NOTHING, NOTHING },
                { NONEMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, NONEMPTY, OTHER_EXCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY },
                { EVERYTHING, NOTHING, NONEMPTY, EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { OTHER_EXCLUDING_EMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY,
                        OTHER_EXCLUDING_EMPTY },
                { OTHER_INCLUDING_EMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY,
                        OTHER_INCLUDING_EMPTY }
        };
        for (int i = 0; i < ALL.length; i++) {
            for (int j = 0; j < ALL.length; j++) {
                assertEquals(expected[i][j], ALL[i].append(ALL[j]), ALL[i] + " append " + ALL[j]);
            }
        }
    }

    @Test
    void orTableCoversAllSixBySixPairs() {
        MatchDescription[][] expected = {
                { EVERYTHING, EVERYTHING, EVERYTHING, EVERYTHING, EVERYTHING, EVERYTHING },
                { EVERYTHING, NOTHING, NONEMPTY, EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { EVERYTHING, NONEMPTY, NONEMPTY, EVERYTHING, NONEMPTY, EVERYTHING },
                { EVERYTHING, EMPTY, EVERYTHING, EMPTY, OTHER_INCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { EVERYTHING, OTHER_EXCLUDING_EMPTY, NONEMPTY, OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY,
                        OTHER_INCLUDING_EMPTY },
                { EVERYTHING, OTHER_INCLUDING_EMPTY, EVERYTHING, OTHER_INCLUDING_EMPTY, OTHER_INCLUDING_EMPTY,
                        OTHER_INCLUDING_EMPTY }
        };
        for (int i = 0; i < ALL.length; i++) {
            for (int j = 0; j < ALL.length; j++) {
                assertEquals(expected[i][j], ALL[i].or(ALL[j]), ALL[i] + " or " + ALL[j]);
            }
        }
    }

    @Test
    void andTableCoversAllSixBySixPairs() {
        MatchDescription[][] expected = {
                { EVERYTHING, NOTHING, NONEMPTY, EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { NOTHING, NOTHING, NOTHING, NOTHING, NOTHING, NOTHING },
                { NONEMPTY, NOTHING, NONEMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY },
                { EMPTY, NOTHING, NOTHING, EMPTY, NOTHING, EMPTY },
                { OTHER_EXCLUDING_EMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, NOTHING, OTHER_EXCLUDING_EMPTY,
                        OTHER_EXCLUDING_EMPTY },
                { OTHER_INCLUDING_EMPTY, NOTHING, OTHER_EXCLUDING_EMPTY, EMPTY, OTHER_EXCLUDING_EMPTY,
                        OTHER_INCLUDING_EMPTY }
        };
        for (int i = 0; i < ALL.length; i++) {
            for (int j = 0; j < ALL.length; j++) {
                assertEquals(expected[i][j], ALL[i].and(ALL[j]), ALL[i] + " and " + ALL[j]);
            }
        }
    }

    @Test
    void xorTableCoversAllSixBySixPairs() {
        MatchDescription[][] expected = {
                { NOTHING, EVERYTHING, EMPTY, NONEMPTY, OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY },
                { EVERYTHING, NOTHING, NONEMPTY, EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { EMPTY, NONEMPTY, NOTHING, EVERYTHING, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { NONEMPTY, EMPTY, EVERYTHING, NOTHING, OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY },
                { OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY,
                        OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY },
                { OTHER_EXCLUDING_EMPTY, OTHER_INCLUDING_EMPTY, OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY,
                        OTHER_INCLUDING_EMPTY, OTHER_EXCLUDING_EMPTY }
        };
        for (int i = 0; i < ALL.length; i++) {
            for (int j = 0; j < ALL.length; j++) {
                assertEquals(expected[i][j], ALL[i].xor(ALL[j]), ALL[i] + " xor " + ALL[j]);
            }
        }
    }
}
