package gregtech.common.covers.filter.oreglob.node;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreGlobLeafNodesTest {

    @Test
    void anyCharNodeVisitsAndChecksEqualityAndDescription() {
        List<String> calls = new ArrayList<>();
        NodeVisitor visitor = recordingVisitor(calls);
        AnyCharNode fixed = new AnyCharNode(3, false);
        AnyCharNode more = new AnyCharNode(2, true);
        more.setNegated(true);

        fixed.visit(visitor);
        more.visit(visitor);
        assertEquals("chars(3,false)", calls.get(0));
        assertEquals("charsOrMore(2,true)", calls.get(1));
        assertTrue(fixed.isPropertyEqualTo(new AnyCharNode(3, false)));
        assertFalse(fixed.isPropertyEqualTo(new AnyCharNode(2, false)));
        assertFalse(fixed.isPropertyEqualTo(new AnyCharNode(3, true)));
        assertFalse(fixed.isPropertyEqualTo(new EmptyNode()));
        assertEquals(MatchDescription.OTHER_EXCLUDING_EMPTY, fixed.getMatchDescription());
        assertEquals(MatchDescription.OTHER_INCLUDING_EMPTY, more.getMatchDescription());
    }

    @Test
    void emptyAndEverythingNodesVisitAndDescribeBothPolarities() {
        List<String> calls = new ArrayList<>();
        NodeVisitor visitor = recordingVisitor(calls);
        EmptyNode empty = new EmptyNode();
        EmptyNode nonempty = new EmptyNode();
        nonempty.setNegated(true);
        EverythingNode all = new EverythingNode();
        EverythingNode none = new EverythingNode();
        none.setNegated(true);

        empty.visit(visitor);
        nonempty.visit(visitor);
        all.visit(visitor);
        none.visit(visitor);
        assertEquals("[empty, nonempty, everything, nothing]", calls.toString());
        assertEquals(MatchDescription.EMPTY, empty.getMatchDescription());
        assertEquals(MatchDescription.NONEMPTY, nonempty.getMatchDescription());
        assertEquals(MatchDescription.EVERYTHING, all.getMatchDescription());
        assertEquals(MatchDescription.NOTHING, none.getMatchDescription());
        assertFalse(empty.isPropertyEqualTo(all));
        assertTrue(all.isPropertyEqualTo(new EverythingNode()));
        assertFalse(all.isPropertyEqualTo(empty));
    }

    @Test
    void errorNodeIgnoresNegationInStructuralEquality() {
        List<String> calls = new ArrayList<>();
        ErrorNode err = new ErrorNode();
        ErrorNode negErr = new ErrorNode();
        negErr.setNegated(true);

        err.visit(recordingVisitor(calls));
        assertEquals("[error]", calls.toString());
        assertEquals(MatchDescription.NOTHING, err.getMatchDescription());
        assertTrue(err.isStructurallyEqualTo(err));
        assertTrue(err.isStructurallyEqualTo(negErr));
        assertTrue(err.isPropertyEqualTo(new ErrorNode()));
        assertFalse(err.isPropertyEqualTo(new EmptyNode()));
        assertFalse(err.isStructurallyEqualTo(new EmptyNode()));
        ErrorNode withNext = new ErrorNode();
        withNext.setNext(new MatchNode("a", true));
        assertFalse(err.isStructurallyEqualTo(withNext));
    }

    @Test
    void matchNodeAndGroupNodeCheckEqualityCaseAndDescriptions() {
        List<String> calls = new ArrayList<>();
        NodeVisitor visitor = recordingVisitor(calls);
        MatchNode ci = new MatchNode("ab", true);
        MatchNode cs = new MatchNode("ab", false);
        cs.setNegated(true);
        GroupNode group = new GroupNode(ci);
        GroupNode negGroup = new GroupNode(ci);
        negGroup.setNegated(true);

        ci.visit(visitor);
        group.visit(visitor);
        assertEquals("match(ab,true,false)", calls.get(0));
        assertEquals("group(false)", calls.get(1));
        assertTrue(ci.isPropertyEqualTo(new MatchNode("AB", true)));
        assertFalse(cs.isPropertyEqualTo(new MatchNode("AB", false)));
        assertTrue(cs.isPropertyEqualTo(new MatchNode("ab", false)));
        assertFalse(ci.isPropertyEqualTo(new EmptyNode()));
        assertEquals(2, ci.getMatchLength());
        assertTrue(ci.isMatchEquals(new MatchNode("AB", false)));
        assertFalse(cs.isMatchEquals(new MatchNode("AB", false)));
        assertEquals(MatchDescription.OTHER_EXCLUDING_EMPTY, group.getMatchDescription());
        assertEquals(MatchDescription.OTHER_INCLUDING_EMPTY, negGroup.getMatchDescription());
        assertTrue(group.isPropertyEqualTo(new GroupNode(new MatchNode("AB", true))));
        assertFalse(group.isPropertyEqualTo(new EmptyNode()));
        assertFalse(group.isPropertyEqualTo(new GroupNode(new EmptyNode())));
    }

    private static NodeVisitor recordingVisitor(List<String> calls) {
        return new NodeVisitor.Base() {
            @Override
            public void match(String match, boolean ignoreCase, boolean not) {
                calls.add("match(" + match + "," + ignoreCase + "," + not + ")");
            }

            @Override
            public void chars(int amount, boolean not) {
                calls.add("chars(" + amount + "," + not + ")");
            }

            @Override
            public void charsOrMore(int amount, boolean not) {
                calls.add("charsOrMore(" + amount + "," + not + ")");
            }

            @Override
            public void group(OreGlobNode node, boolean not) {
                calls.add("group(" + not + ")");
            }

            @Override
            public void everything() {
                calls.add("everything");
            }

            @Override
            public void nothing() {
                calls.add("nothing");
            }

            @Override
            public void nonempty() {
                calls.add("nonempty");
            }

            @Override
            public void empty() {
                calls.add("empty");
            }

            @Override
            public void error() {
                calls.add("error");
            }
        };
    }
}
