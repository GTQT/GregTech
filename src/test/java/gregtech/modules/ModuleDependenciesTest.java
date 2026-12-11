package gregtech.modules;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleDependenciesTest {

    private final ResourceLocation base = new ResourceLocation("gt:core");
    private final ResourceLocation addon = new ResourceLocation("addon:core");
    private final ResourceLocation feature = new ResourceLocation("addon:feature");
    private final ResourceLocation sibling = new ResourceLocation("other:core");

    @Test
    void unavailableDependenciesPropagateAcrossNamespacesWithoutRemovingNamesakes() {
        Map<ResourceLocation, Set<ResourceLocation>> graph = new LinkedHashMap<>();
        graph.put(feature, Collections.singleton(addon));
        graph.put(addon, Collections.singleton(base));
        graph.put(sibling, Collections.emptySet());
        assertEquals(Collections.singleton(sibling), ModuleDependencies.order(graph));
        assertEquals(3, graph.size());
        graph.put(base, Collections.emptySet());
        assertEquals(Arrays.asList(sibling, base, addon, feature), new ArrayList<>(ModuleDependencies.order(graph)));
    }

    @Test
    void prioritizeNewlyUnblockedEarlierModuleAndRejectCycles() {
        Map<ResourceLocation, Set<ResourceLocation>> graph = new LinkedHashMap<>();
        graph.put(feature, Collections.singleton(base));
        graph.put(base, Collections.emptySet());
        graph.put(sibling, Collections.emptySet());
        assertEquals(Arrays.asList(base, feature, sibling), new ArrayList<>(ModuleDependencies.order(graph)));
        graph.put(base, Collections.singleton(feature));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> ModuleDependencies.order(graph));
        assertTrue(ex.getMessage().contains("addon:feature"));
        assertTrue(ex.getMessage().contains("gt:core"));
    }
}
