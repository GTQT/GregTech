package gregtech.modules;

import net.minecraft.util.ResourceLocation;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleDependenciesPropertyTest {

    private static ResourceLocation id(String name) {
        return new ResourceLocation("gt", name);
    }

    @Test
    void handlesEmptySelfCycleDiamondAndDependentTailOfCycle() {
        assertTrue(ModuleDependencies.order(Collections.emptyMap()).isEmpty());
        Map<ResourceLocation, Set<ResourceLocation>> self = new LinkedHashMap<>();
        self.put(id("a"), Collections.singleton(id("a")));
        assertThrows(IllegalStateException.class, () -> ModuleDependencies.order(self));

        Map<ResourceLocation, Set<ResourceLocation>> diamond = new LinkedHashMap<>();
        diamond.put(id("d"), new HashSet<>(Arrays.asList(id("b"), id("c"))));
        diamond.put(id("b"), Collections.singleton(id("a")));
        diamond.put(id("c"), Collections.singleton(id("a")));
        diamond.put(id("a"), Collections.emptySet());
        assertEquals(Arrays.asList(id("a"), id("b"), id("c"), id("d")),
                new ArrayList<>(ModuleDependencies.order(diamond)));

        Map<ResourceLocation, Set<ResourceLocation>> cycleTail = new LinkedHashMap<>();
        cycleTail.put(id("x"), Collections.singleton(id("y")));
        cycleTail.put(id("y"), Collections.singleton(id("x")));
        cycleTail.put(id("z"), Collections.singleton(id("x")));
        assertThrows(IllegalStateException.class, () -> ModuleDependencies.order(cycleTail));
    }

    @Property
    void randomDagsProduceValidDeterministicTopologicalOrderAndPreserveInput(
            @ForAll("randomDag") Map<ResourceLocation, Set<ResourceLocation>> graph) {
        Map<ResourceLocation, Set<ResourceLocation>> snapshot = new LinkedHashMap<>(graph);
        Set<ResourceLocation> first = ModuleDependencies.order(graph);
        Set<ResourceLocation> second = ModuleDependencies.order(graph);
        assertEquals(snapshot, graph);
        assertEquals(new ArrayList<>(first), new ArrayList<>(second));
        Map<ResourceLocation, Integer> pos = new HashMap<>();
        int i = 0;
        for (ResourceLocation node : first) pos.put(node, i++);
        for (ResourceLocation node : first) {
            for (ResourceLocation dep : graph.get(node)) {
                assertTrue(pos.get(dep) < pos.get(node));
            }
        }
    }

    @Property
    void randomGraphWithGuaranteedCycleAlwaysThrows(@ForAll @IntRange(min = 2, max = 6) int size) {
        Map<ResourceLocation, Set<ResourceLocation>> cyclic = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            cyclic.put(id("n" + i), Collections.singleton(id("n" + ((i + 1) % size))));
        }
        assertThrows(IllegalStateException.class, () -> ModuleDependencies.order(cyclic));
    }

    @Provide
    Arbitrary<Map<ResourceLocation, Set<ResourceLocation>>> randomDag() {
        return Arbitraries.integers().between(0, 8).flatMap(size ->
                Arbitraries.longs().map(seed -> {
                    Map<ResourceLocation, Set<ResourceLocation>> graph = new LinkedHashMap<>();
                    java.util.Random rng = new java.util.Random(seed);
                    for (int i = 0; i < size; i++) {
                        Set<ResourceLocation> deps = new HashSet<>();
                        for (int j = 0; j < i; j++) {
                            if (rng.nextInt(3) == 0) deps.add(id("m" + j));
                        }
                        if (rng.nextInt(10) == 0) deps.add(id("missing"));
                        graph.put(id("m" + i), deps);
                    }
                    return graph;
                }));
    }
}
