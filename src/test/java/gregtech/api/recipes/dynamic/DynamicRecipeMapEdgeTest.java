package gregtech.api.recipes.dynamic;

import gregtech.api.recipes.dynamic.DynamicRecipeMap.Lookup;
import gregtech.api.recipes.dynamic.DynamicRecipeMap.Selection;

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

class DynamicRecipeMapEdgeTest {

    @Test
    void defaultsAndRejectionConstructorsWork() {
        DynamicRecipe<String, String> def = DynamicRecipe.of(s -> s.equals("ok"), s -> "res");
        assertEquals("anonymous", def.id());
        assertEquals(0, def.priority());
        assertEquals(1, def.weight());
        assertTrue(def.matches("ok"));

        DynamicRecipe<String, String> anon = ctx -> ctx;
        assertTrue(anon.matches("any"));
        assertTrue(anon.id().contains("DynamicRecipeMapEdgeTest"));

        Throwable cause = new IllegalStateException("root");
        DynamicRecipeRejection rej = new DynamicRecipeRejection("bad", cause);
        assertEquals("bad", rej.reason());
        assertSame(cause, rej.getCause());
        assertEquals(0, rej.getStackTrace().length);
    }

    @Test
    void mapSelectionKeysSizeRemoveAndClearWork() {
        DynamicRecipe<String, String> def = DynamicRecipe.of(s -> s.equals("ok"), s -> "res");
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>(Selection.ALL);
        assertEquals(Selection.ALL, map.getSelection());
        map.setSelection(Selection.FIRST);
        assertEquals(Selection.FIRST, map.getSelection());
        assertTrue(map.isEmpty());
        map.add("k", s -> true, s -> "v");
        assertFalse(map.isEmpty());
        assertEquals(1, map.size());
        assertEquals(Collections.singleton("k"), map.keys());
        assertFalse(map.remove("missing", def));
        assertFalse(map.remove("k", def));
        map.add("k", def);
        assertEquals(2, map.size());
        assertTrue(map.remove("k", def));
        assertEquals(1, map.size());
        map.clear();
        assertTrue(map.isEmpty());
    }

    @Test
    void weightedSelectionCoversOverflowRoundingNullFallbackAndRejections() {
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>(Selection.WEIGHTED);
        DynamicRecipe<String, String> heavy = new DynamicRecipe<String, String>() {
            @Override public String resolve(@NotNull String c) { throw new DynamicRecipeRejection("no"); }
            @Override public int weight() { return Integer.MAX_VALUE; }
            @Override public @NotNull String id() { return "heavy"; }
        };
        DynamicRecipe<String, String> tail = new DynamicRecipe<String, String>() {
            @Override public String resolve(@NotNull String c) { return "tail"; }
            @Override public int weight() { return 10; }
        };
        map.add("k", heavy);
        map.add("k", tail);
        Random edge = new Random(0L) {
            @Override public double nextDouble() { return 1.0; }
        };
        Lookup<String> hit = map.lookup("k", "c", Selection.WEIGHTED, edge);
        assertEquals("tail", hit.result());
        assertEquals(2, hit.matched());

        map.clear();
        map.add("k", DynamicRecipe.of("r", c -> true, c -> { throw new DynamicRecipeRejection("rej"); }));
        map.add("k", DynamicRecipe.of("n", c -> true, c -> null));
        Lookup<String> miss = map.lookup("k", "c", Selection.WEIGHTED, null);
        assertNull(miss.result());
        assertEquals(2, miss.matched());
        assertEquals(Collections.singletonList("r: rej"), miss.rejections());
    }

    private static DynamicRecipe<String, String> weighted(String id, int weight, String out) {
        return new DynamicRecipe<String, String>() {
            @Override public @NotNull String id() { return id; }
            @Override public int weight() { return weight; }
            @Override public String resolve(@NotNull String c) { return out; }
        };
    }

    @Test
    void weightedSelectionMatchesExactRollBoundariesAcrossThreeCandidates() {
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>(Selection.WEIGHTED);
        map.add("k", weighted("a", 10, "A"));
        map.add("k", weighted("b", 20, "B"));
        map.add("k", weighted("c", 30, "C"));
        int[] rolls = { 0, 9, 10, 29, 30, 59 };
        String[] expected = { "A", "A", "B", "B", "C", "C" };
        for (int i = 0; i < rolls.length; i++) {
            int fixed = rolls[i];
            Random rng = new Random(0L) {
                @Override public int nextInt(int bound) {
                    assertEquals(60, bound);
                    return fixed;
                }
            };
            assertEquals(expected[i], map.find("k", "c", Selection.WEIGHTED, rng));
        }
    }

    @Test
    void allSelectionHandlesNoMatchesAndAllNullOrRejected() {
        DynamicRecipeMap<String, String, String> map = new DynamicRecipeMap<>();
        map.add("k", DynamicRecipe.of("skip", c -> false, c -> "x"));
        assertTrue(map.findAll("k", "c").isEmpty());
        assertEquals(0, map.lookup("k", "c", Selection.ALL, null).matched());

        map.add("k", DynamicRecipe.of("null", c -> true, c -> null));
        map.add("k", DynamicRecipe.of("rej", c -> true, c -> { throw new DynamicRecipeRejection("nope"); }));
        Lookup<String> all = map.lookup("k", "c", Selection.ALL, null);
        assertFalse(all.isPresent());
        assertEquals(2, all.matched());
        assertEquals("rej: nope", all.rejectionSummary());

        map.add("k", DynamicRecipe.of("ok", c -> true, c -> "win"));
        assertEquals(Arrays.asList("win"), map.findAll("k", "c"));
    }
}
