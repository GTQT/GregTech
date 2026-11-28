package gregtech.common.items.behaviors;

import gregtech.common.items.behaviors.ScrapBoxBehavior.WeightedEntry;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScrapBoxPrizeSelectionTest {

    @Test
    void selectWeighted_retainsWeightsOfDuplicateEntries() {
        List<WeightedEntry<String>> entries = Arrays.asList(
                new WeightedEntry<>("EMPTY", 10.0),
                new WeightedEntry<>("EMPTY", 15.0),
                new WeightedEntry<>("DIAMOND", 5.0));

        assertEquals("EMPTY", ScrapBoxBehavior.selectWeighted(entries, 5.0, "FALLBACK"));
        assertEquals("EMPTY", ScrapBoxBehavior.selectWeighted(entries, 24.99, "FALLBACK"));
        assertEquals("DIAMOND", ScrapBoxBehavior.selectWeighted(entries, 25.01, "FALLBACK"));
        assertEquals("DIAMOND", ScrapBoxBehavior.selectWeighted(entries, 30.0, "FALLBACK"));
    }

    @Test
    void selectWeighted_respectsInclusiveCumulativeBoundaries() {
        List<WeightedEntry<String>> entries = Arrays.asList(
                new WeightedEntry<>("A", 1.5),
                new WeightedEntry<>("B", 2.5),
                new WeightedEntry<>("C", 6.0));

        assertEquals("A", ScrapBoxBehavior.selectWeighted(entries, 0.0, "FALLBACK"));
        assertEquals("A", ScrapBoxBehavior.selectWeighted(entries, 1.5, "FALLBACK"));
        assertEquals("B", ScrapBoxBehavior.selectWeighted(entries, 1.5001, "FALLBACK"));
        assertEquals("B", ScrapBoxBehavior.selectWeighted(entries, 4.0, "FALLBACK"));
        assertEquals("C", ScrapBoxBehavior.selectWeighted(entries, 10.0, "FALLBACK"));
    }

    @Test
    void selectWeighted_returnsFallbackWhenRollExceedsTotalWeightOrEmpty() {
        List<WeightedEntry<String>> entries = Collections.singletonList(new WeightedEntry<>("A", 2.0));

        assertEquals("FALLBACK", ScrapBoxBehavior.selectWeighted(entries, 2.01, "FALLBACK"));
        assertEquals("FALLBACK", ScrapBoxBehavior.selectWeighted(Collections.emptyList(), 0.0, "FALLBACK"));
    }
}
