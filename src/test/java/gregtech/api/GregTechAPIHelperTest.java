package gregtech.api;

import gregtech.api.util.GTControlledRegistry;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GregTechAPIHelperTest {

    @Test
    void putPatternsStoresCountAndDisposesReplacedNonNullElements() {
        Map<String, String[]> cache = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        List<String> disposed = new ArrayList<>();

        String[] first = { "p1", null, "p2" };
        GregTechAPIHelper.putPatterns(cache, counts, "ebf", first, disposed::add);
        assertSame(first, cache.get("ebf"));
        assertEquals(3, GregTechAPIHelper.getPatternCount(counts, "ebf"));
        assertTrue(disposed.isEmpty());

        String[] second = { "p3" };
        GregTechAPIHelper.putPatterns(cache, counts, "ebf", second, disposed::add);
        assertSame(second, cache.get("ebf"));
        assertEquals(1, GregTechAPIHelper.getPatternCount(counts, "ebf"));
        assertEquals(Arrays.asList("p1", "p2"), disposed);
    }

    @Test
    void putPatternsDoesNotDisposeSameReferenceAndRejectsNullInputs() {
        Map<String, String[]> cache = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        List<String> disposed = new ArrayList<>();
        String[] patterns = { "only" };

        GregTechAPIHelper.putPatterns(cache, counts, "k", patterns, disposed::add);
        GregTechAPIHelper.putPatterns(cache, counts, "k", patterns, disposed::add);
        assertTrue(disposed.isEmpty());

        assertThrows(NullPointerException.class,
                () -> GregTechAPIHelper.putPatterns(cache, counts, null, patterns, disposed::add));
        assertThrows(NullPointerException.class,
                () -> GregTechAPIHelper.putPatterns(cache, counts, "k", null, disposed::add));
        assertThrows(NullPointerException.class,
                () -> GregTechAPIHelper.putPatterns(cache, counts, "k", patterns, null));
        assertEquals(1, GregTechAPIHelper.getPatternCount(counts, "k"));
    }

    @Test
    void removePatternsIfMatchPreservesCountAndOnlyRemovesExpectedReference() {
        Map<String, String[]> cache = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        String[] active = { "a", "b" };
        String[] stale = { "a", "b" };

        assertEquals(0, GregTechAPIHelper.getPatternCount(counts, "missing"));
        GregTechAPIHelper.putPatterns(cache, counts, "k", active, s -> {});
        assertFalse(GregTechAPIHelper.removePatternsIfMatch(cache, "k", stale));
        assertSame(active, cache.get("k"));

        assertTrue(GregTechAPIHelper.removePatternsIfMatch(cache, "k", active));
        assertNull(cache.get("k"));
        assertEquals(2, GregTechAPIHelper.getPatternCount(counts, "k"));
    }

    @Test
    void highTierGuardAndResolutionEnforceSingleInitAndLogicalOr() {
        GregTechAPIHelper.ensureHighTierNotInitialized(false);
        assertThrows(IllegalStateException.class,
                () -> GregTechAPIHelper.ensureHighTierNotInitialized(true));

        assertFalse(GregTechAPIHelper.resolveHighTier(false, false));
        assertTrue(GregTechAPIHelper.resolveHighTier(true, false));
        assertTrue(GregTechAPIHelper.resolveHighTier(false, true));
        assertTrue(GregTechAPIHelper.resolveHighTier(true, true));
    }

    @Test
    void registerEventRegistersToProvidedRegistryAndIgnoresNullRegistry() {
        GTControlledRegistry<ResourceLocation, String> registry = new GTControlledRegistry<>(16);
        GregTechAPI.RegisterEvent<String> event = new GregTechAPI.RegisterEvent<>(registry, String.class);
        ResourceLocation key = new ResourceLocation("gregtech", "sample");
        event.register(3, key, "value");

        assertEquals(String.class, event.getGenericType());
        assertEquals("value", registry.getObject(key));
        assertEquals(3, registry.getIDForObject("value"));

        GregTechAPI.RegisterEvent<String> nullEvent = new GregTechAPI.RegisterEvent<>(null, String.class);
        nullEvent.register(1, key, "ignored");
        nullEvent.register(2, "ignored_key", "ignored");
        assertEquals(0, GregTechAPI.getPatternCount(new ResourceLocation("gregtech", "unregistered_test_key")));
    }
}
