package gregtech.common.covers.filter.oreglob.impl;

import gregtech.api.util.oreglob.OreGlob;
import gregtech.api.util.oreglob.OreGlobCompileResult;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.util.Arrays;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class NodeInterpreterPropertyTest {

    private static final BiFunction<String, Object[], String> STUB = (k, a) -> k + Arrays.toString(a);

    private static OreGlob compile(String expr) {
        return new OreGlobParser(expr, false, STUB).compile().getInstance();
    }

    @Property(tries = 100)
    void booleanOperatorsAgreeWithJavaLogic(
            @ForAll("patterns") String p1,
            @ForAll("patterns") String p2,
            @ForAll("inputs") String input) {
        boolean m1 = compile(p1).matches(input);
        boolean m2 = compile(p2).matches(input);

        assertEquals(m1 || m2, compile("(" + p1 + ")|(" + p2 + ")").matches(input));
        assertEquals(m1 && m2, compile("(" + p1 + ")&(" + p2 + ")").matches(input));
        assertEquals(m1 ^ m2, compile("(" + p1 + ")^(" + p2 + ")").matches(input));
        assertEquals(!m1, compile("!(" + p1 + ")").matches(input));
    }

    @Property(tries = 100)
    void doubleNegationAndDeMorganLawsHold(
            @ForAll("patterns") String p1,
            @ForAll("patterns") String p2,
            @ForAll("inputs") String input) {
        assertEquals(compile(p1).matches(input), compile("!!(" + p1 + ")").matches(input));
        assertEquals(
                compile("!((" + p1 + ")|(" + p2 + "))").matches(input),
                compile("(!(" + p1 + "))&(!(" + p2 + "))").matches(input));
        assertEquals(
                compile("!((" + p1 + ")&(" + p2 + "))").matches(input),
                compile("(!(" + p1 + "))|(!(" + p2 + "))").matches(input));
    }

    @Property(tries = 150)
    void parserNeverThrowsOnArbitrarySymbolStrings(@ForAll("rawExprs") String expr) {
        OreGlobCompileResult result = new OreGlobParser(expr, false, STUB).compile();
        OreGlob glob = result.getInstance();
        assertNotNull(glob);
        boolean matchesEmpty = glob.matches("");
        boolean matchesAb = glob.matches("ab");
        if (result.hasError()) {
            assertEquals(ImpossibleOreGlob.getInstance(), glob);
            assertEquals(false, matchesEmpty || matchesAb);
        }
    }

    @Provide
    Arbitrary<String> patterns() {
        return Arbitraries.of("a", "b", "ab", "a*", "*b", "?", "??", "a?b", "*");
    }

    @Provide
    Arbitrary<String> inputs() {
        return Arbitraries.strings().withChars('a', 'b', 'c').ofMinLength(0).ofMaxLength(5);
    }

    @Provide
    Arbitrary<String> rawExprs() {
        return Arbitraries.strings().withChars('a', '$', '\\', '(', ')', '*', '?', '!', '|', '&', '^', ' ')
                .ofMinLength(0).ofMaxLength(16);
    }
}
