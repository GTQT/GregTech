package gregtech.api.recipes.dynamic;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicRecipeMapTest {

    @Test
    void firstSelectionHonorsPriorityTieBreakAndSkipsNullAndRejections() {
        DynamicRecipeMap<String, Integer, String> map = new DynamicRecipeMap<>();
        map.add("k", recipe("low", 1, 1, c -> true, c -> "low"));
        map.add("k", recipe("reject", 10, 1, c -> true, c -> {
            throw new DynamicRecipeRejection("tier too low");
        }));
        map.add("k", recipe("null-skip", 5, 1, c -> true, c -> null));
        map.add("k", recipe("first-tie", 3, 1, c -> true, c -> "first"));
        map.add("k", recipe("second-tie", 3, 1, c -> true, c -> "second"));

        DynamicRecipeMap.Lookup<String> lookup = map.lookup("k", 42);
        assertTrue(lookup.isPresent());
        assertEquals("first", lookup.result());
        assertEquals(3, lookup.matched());
        assertEquals(Collections.singletonList("reject: tier too low"), lookup.rejections());
        assertEquals("reject: tier too low", lookup.rejectionSummary());
    }

    @Test
    void allSelectionCollectsEveryResolvedResultAndDiagnostics() {
        DynamicRecipeMap<String, Integer, String> map = new DynamicRecipeMap<>(DynamicRecipeMap.Selection.ALL);
        map.add("k", recipe("skip-cond", 5, 1, c -> c > 10, c -> "never"));
        map.add("k", recipe("a", 4, 1, c -> true, c -> "A"));
        map.add("k", recipe("bad", 3, 1, c -> true, c -> {
            throw new DynamicRecipeRejection("invalid genome");
        }));
        map.add("k", recipe("b", 2, 1, c -> true, c -> "B"));

        DynamicRecipeMap.Lookup<String> lookup = map.lookup("k", 5);
        assertEquals(Arrays.asList("A", "B"), lookup.results());
        assertEquals(3, lookup.matched());
        assertEquals("bad: invalid genome", lookup.rejectionSummary());
    }

    @Test
    void weightedSelectionSkipsNonPositiveWeightAndRetriesOnRejection() {
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>(DynamicRecipeMap.Selection.WEIGHTED);
        map.add("k", recipe("zero", 0, 0, c -> true, c -> "zero"));
        map.add("k", recipe("bad", 0, 5, c -> true, c -> {
            throw new DynamicRecipeRejection("blocked");
        }));
        map.add("k", recipe("good", 0, 5, c -> true, c -> "ok"));

        DynamicRecipeMap.Lookup<String> lookup = map.lookup("k", "ctx",
                DynamicRecipeMap.Selection.WEIGHTED, new Random(0L));
        assertEquals("ok", lookup.result());
        assertEquals(2, lookup.matched());
    }

    @Test
    void emptyAndUnmatchedLookupsReuseEmptySingleton() {
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>();
        map.add("k", c -> false, c -> "nope");

        DynamicRecipeMap.Lookup<String> missing = map.lookup("absent", "ctx");
        DynamicRecipeMap.Lookup<String> unmatched = map.lookup("k", "ctx");
        assertSame(missing, unmatched);
        assertFalse(missing.isPresent());
        assertNull(missing.result());
        assertEquals(0, missing.matched());
        assertTrue(missing.rejections().isEmpty());
    }

    @Test
    void addIsIdempotentAndRemoveClearCandidatesWork() {
        DynamicRecipeMap<String, Integer, String> map = new DynamicRecipeMap<>();
        DynamicRecipe<Integer, String> r1 = recipe("r1", 2, 1, c -> c > 0, c -> "one");
        DynamicRecipe<Integer, String> r2 = recipe("r2", 5, 1, c -> c > 0, c -> "two");

        map.add("k", r1);
        map.add("k", r1);
        map.add("k", r2);
        assertEquals(2, map.size());
        assertEquals(Arrays.asList(r2, r1), map.candidates("k", 1));

        assertTrue(map.remove("k", r2));
        assertFalse(map.remove("k", r2));
        assertEquals(1, map.size());

        map.clear("k");
        assertTrue(map.isEmpty());
        assertTrue(map.candidates("k", 1).isEmpty());
    }

    private static <C, R> DynamicRecipe<C, R> recipe(String id, int priority, int weight,
                                                     java.util.function.Predicate<C> matches,
                                                     java.util.function.Function<C, R> resolver) {
        return new DynamicRecipe<C, R>() {
            @Override
            public boolean matches(@NotNull C context) {
                return matches.test(context);
            }

            @Override
            public R resolve(@NotNull C context) {
                return resolver.apply(context);
            }

            @Override
            public int priority() {
                return priority;
            }

            @Override
            public int weight() {
                return weight;
            }

            @Override
            @NotNull
            public String id() {
                return id;
            }
        };
    }
}
