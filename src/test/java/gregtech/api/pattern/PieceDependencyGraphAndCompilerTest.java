package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PieceDependencyGraphAndCompilerTest {

    @Property(tries = 100)
    void forwardEdgesRemainAcyclicAndClosureReachesDescendants(
            @ForAll @IntRange(min = 2, max = 6) int n) {
        String[] names = new String[n];
        for (int i = 0; i < n; i++) names[i] = "p" + i;
        PieceDependencyGraph.Builder builder = PieceDependencyGraph.builder(Arrays.asList(names));
        for (int i = 0; i < n - 1; i++) {
            builder.addEdge(names[i], names[i + 1], EnumSet.of(PieceDependencyAspect.CENTER), "chain");
        }
        PieceDependencyGraph graph = builder.build();
        assertNull(graph.findCycleDescription());
        assertEquals(n, graph.dependentClosure(Collections.singletonList("p0")).size());
        assertEquals(1, graph.dependentClosure(Collections.singletonList(names[n - 1])).size());
    }

    @Test
    void graphRejectsEmptyAspectsUnknownPiecesAndDetectsCycles() {
        PieceDependencyGraph.Builder builder = PieceDependencyGraph.builder(Arrays.asList("p", "a", "b"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.addEdge("a", "b", EnumSet.noneOf(PieceDependencyAspect.class), "empty"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.addEdge("missing", "b", EnumSet.of(PieceDependencyAspect.CENTER), "bad-src"));
        assertThrows(IllegalArgumentException.class,
                () -> builder.addEdge("a", "missing", EnumSet.of(PieceDependencyAspect.CENTER), "bad-dst"));
        builder.addEdge("p", "a", EnumSet.of(PieceDependencyAspect.ACTIVATION), "pa");
        builder.addEdge("a", "b", EnumSet.of(PieceDependencyAspect.CENTER), "ab");
        builder.addEdge("b", "a", EnumSet.of(PieceDependencyAspect.CENTER), "ba");
        assertEquals("a -> b -> a", builder.build().findCycleDescription());
    }

    @Test
    void graphAccessorsClosureDiamondAndDescribeWork() {
        PieceDependencyGraph empty = PieceDependencyGraph.builder(Collections.singletonList("solo")).build();
        assertEquals("pieces=[solo], edges=[]", empty.describe());
        assertTrue(empty.getOutgoingEdges("missing").isEmpty());
        assertTrue(empty.getIncomingEdges("missing").isEmpty());
        assertNull(empty.getOrdinal("missing"));

        PieceDependencyGraph graph = PieceDependencyGraph.builder(Arrays.asList("a", "b", "c", "d"))
                .addEdge("a", "b", EnumSet.of(PieceDependencyAspect.CENTER), "ab")
                .addEdge("a", "c", EnumSet.of(PieceDependencyAspect.REPETITIONS), "ac")
                .addEdge("b", "d", EnumSet.of(PieceDependencyAspect.ACTIVATION), "bd")
                .addEdge("c", "d", EnumSet.of(PieceDependencyAspect.ANY_RESULT), "cd")
                .build();
        assertGraphShape(graph);
    }

    private static void assertGraphShape(PieceDependencyGraph graph) {
        assertEquals(4, graph.getNodeCount());
        assertEquals(Arrays.asList("a", "b", "c", "d"), graph.getPieceNames());
        assertEquals(4, graph.getEdges().size());
        assertEquals(Integer.valueOf(2), graph.getOrdinal("c"));
        assertEquals(2, graph.getIncomingEdges("d").size());

        PieceDependencyGraph.Edge edge = graph.getEdges().get(0);
        assertEquals(0, edge.getSourceOrdinal());
        assertEquals(1, edge.getTargetOrdinal());
        assertEquals("a", edge.getSourcePiece());
        assertEquals("b", edge.getTargetPiece());
        assertEquals(EnumSet.of(PieceDependencyAspect.CENTER), edge.getAspects());
        assertEquals("ab", edge.getReason());
        assertTrue(edge.describe().contains("a -> b aspects=[CENTER] reason=ab"));

        Set<String> closure = graph.dependentClosure(Arrays.asList("missing", "a", "a"));
        assertEquals(new LinkedHashSet<>(Arrays.asList("a", "b", "c", "d")), closure);
        assertTrue(graph.describe().contains("; a -> c"));
        assertNotNull(graph.describe());
    }

    @Test
    void compilerDetectsExternalKeyIdCollisionAndDeduplicatesSharedElements() {
        StructureExternalDependencyKey<String> k1 = StructureExternalDependencyKey.create(
                "test:dup", c -> "a", String::equals);
        StructureExternalDependencyKey<String> k2 = StructureExternalDependencyKey.create(
                "test:dup", c -> "b", String::equals);
        IStructureElement<?> center = contractElement(true, StructureIncrementalSupport.TYPED_CONTRIBUTION,
                Collections.singleton(StructureDependency.external(k1)));
        IStructureElement<?> second = contractElement(false, StructureIncrementalSupport.TYPED_CONTRIBUTION,
                Collections.singleton(StructureDependency.external(k2)));

        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("SSX").whereElement('S', center).whereElement('X', second).buildPieceTemplate();
        StructurePiece p = new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Collections.singletonList(p)));
        assertFalse(plan.isEligible());
        assertEquals(StructureIncrementalFallbackReason.UNKNOWN_EXTERNAL_DEPENDENCY, plan.getFallbackReason());
        assertTrue(plan.describeFallback().contains("test:dup"));
    }

    @Test
    void compilerHandlesReusedExternalKeyAndEligiblePlanDescribe() {
        StructureExternalDependencyKey<String> shared = StructureExternalDependencyKey.create(
                "test:shared", c -> "v", String::equals);
        IStructureElement<?> center = contractElement(true, StructureIncrementalSupport.TYPED_CONTRIBUTION,
                Collections.singleton(StructureDependency.external(shared)));
        IStructureElement<?> other = contractElement(false, StructureIncrementalSupport.TYPED_CONTRIBUTION,
                Collections.singleton(StructureDependency.external(shared)));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("SX").whereElement('S', center).whereElement('X', other).buildPieceTemplate();
        StructurePiece p = new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Collections.singletonList(p)));
        assertTrue(plan.isEligible());
        assertEquals(Collections.singleton(shared), plan.getExternalDependencies());
        assertEquals(Collections.singleton("core"), plan.getExternalDependencyRoots(shared));
        assertTrue(plan.getExternalDependencyRoots(
                StructureExternalDependencyKey.create("test:absent", c -> "x", String::equals)).isEmpty());
        assertEquals(Collections.singleton("core"),
                plan.rootsForExternalDependencyChanges(Collections.singleton(shared)));
        assertEquals("eligible", plan.describeFallback());
        assertTrue(plan.describe().startsWith("eligible=true, externalDependencies="));
        assertEquals(1, plan.getGraph().getNodeCount());
        assertEquals(2, plan.getDiagnostics().size());
        assertEquals("v", plan.snapshotExternalDependencies(null).get(shared));
    }

    private static IStructureElement<?> contractElement(boolean center,
                                                        StructureIncrementalSupport support,
                                                        Set<StructureDependency> deps) {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.isCenter()).thenReturn(center);
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        when(el.hasExplicitIncrementalContract()).thenReturn(true);
        when(el.getIncrementalSupport()).thenReturn(support);
        when(el.getDependencies()).thenReturn(deps);
        return el;
    }
}
