package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureCompiler;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureDependencyCompilerExtraTest {

    private static final RelativeDirection[] DIRS = {
            RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK
    };

    private static IStructureElement<?> okCenter() {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.isCenter()).thenReturn(true);
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        when(el.hasExplicitIncrementalContract()).thenReturn(true);
        when(el.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(el.getDependencies()).thenReturn(Collections.emptySet());
        return el;
    }

    private static PieceTemplate singleTemplate() {
        return new PieceTemplateCompiler(DIRS[0], DIRS[1], DIRS[2])
                .aisle("S").whereElement('S', okCenter()).buildPieceTemplate();
    }

    @Test
    void compilerRejectsNullAndEmptyConditionDependencies() {
        StructureCondition<Object> nullDeps = new StructureCondition<Object>() {
            @Override public boolean test(StructureActivationContext<Object> ctx) { return true; }
            @Override public Set<StructureDependency> dependencies() { return null; }
        };
        StructurePiece pNull = new StructurePiece("core", singleTemplate(), Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, nullDeps);
        StructureEligibilityPlan nullPlan = StructureDependencyCompiler.compile(new MultiPiecePattern(Collections.singletonList(pNull)));
        assertEquals(StructureIncrementalFallbackReason.OPAQUE_CONDITION, nullPlan.getFallbackReason());
        assertTrue(nullPlan.getFallbackDetail().contains("null dependencies"));
        assertTrue(nullPlan.describe().contains("fallback=OPAQUE_CONDITION"));
        StructurePiece pEmpty = new StructurePiece("core", singleTemplate(), Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, ctx -> true);
        StructureEligibilityPlan emptyPlan = StructureDependencyCompiler.compile(new MultiPiecePattern(Collections.singletonList(pEmpty)));
        assertEquals(StructureIncrementalFallbackReason.OPAQUE_CONDITION, emptyPlan.getFallbackReason());
        assertTrue(emptyPlan.describeFallback().contains("declares no typed dependencies"));
    }

    @Test
    void compilerRejectsNullUnknownAndBackwardDependenciesAndKeepsFirstFallback() {
        StructureCondition<Object> badDeps = new StructureCondition<Object>() {
            @Override public boolean test(StructureActivationContext<Object> ctx) { return true; }
            @Override public Set<StructureDependency> dependencies() {
                Set<StructureDependency> set = new HashSet<>();
                set.add(null);
                set.add(StructureDependency.piece("ghost", PieceDependencyAspect.CENTER));
                return set;
            }
        };
        StructurePiece p0 = new StructurePiece("a", singleTemplate(),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, badDeps);
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Collections.singletonList(p0)));
        assertEquals(StructureIncrementalFallbackReason.UNKNOWN_DEPENDENCY, plan.getFallbackReason());
        assertEquals(2, plan.getDiagnostics().size());

        StructurePiece self = new StructurePiece("self", singleTemplate(),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                StructureCondition.withDependencies(ctx -> true,
                        StructureDependency.piece("self", PieceDependencyAspect.ACTIVATION)));
        StructureEligibilityPlan cyclePlan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Collections.singletonList(self)));
        assertEquals(StructureIncrementalFallbackReason.DEPENDENCY_CYCLE, cyclePlan.getFallbackReason());
        assertTrue(cyclePlan.describe().contains("DEPENDENCY_CYCLE"));
    }

    @Test
    void compilerTracksDynamicOffsetAndDynamicRepeatGroupAnchors() {
        StructurePiece anchor = new StructurePiece("anchor", singleTemplate(),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        DynamicOffsetPiece dynOff = new DynamicOffsetPiece("cap", singleTemplate(),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null, "anchor", new int[]{0, 1, 0});
        DynamicRepeatGroupPiece dynRep = new DynamicRepeatGroupPiece("wing", singleTemplate(),
                Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null,
                new int[]{0}, new int[][]{{1, 2}}, new int[]{1}, null, new int[]{0, 0, 0},
                StructureCompiler.SearchStrategy.SLIDING_1D, "cap", new int[]{1, 0, 0});
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Arrays.asList(anchor, dynOff, dynRep)));
        assertTrue(plan.isEligible());
        assertEquals(2, plan.getGraph().getEdges().size());
        assertEquals(Arrays.asList("anchor", "cap", "wing"),
                Arrays.asList(plan.getGraph().dependentClosure(Collections.singleton("anchor"))
                        .toArray(new String[0])));
    }

    @Test
    void compilerRejectsNullOpaqueNoContractAndNullDepsElements() {
        IStructureElement<?> center = okCenter();
        PieceTemplate withNull = new PieceTemplate(new IStructureElement<?>[][][]{{{center, null}}},
                DIRS, new int[][]{{1, 1}}, null, null, null);
        assertElementFallback(withNull, "null element");

        IStructureElement<?> noContract = Mockito.mock(IStructureElement.class);
        when(noContract.compile()).thenAnswer(inv -> CompiledStructureElement.compile(noContract));
        assertElementFallback(pairTemplate(center, noContract), "without an explicit");

        IStructureElement<?> nullSupport = Mockito.mock(IStructureElement.class);
        when(nullSupport.compile()).thenAnswer(inv -> CompiledStructureElement.compile(nullSupport));
        when(nullSupport.hasExplicitIncrementalContract()).thenReturn(true);
        when(nullSupport.getIncrementalSupport()).thenReturn(null);
        assertElementFallback(pairTemplate(center, nullSupport), "null incremental support");

        IStructureElement<?> opaque = Mockito.mock(IStructureElement.class);
        when(opaque.compile()).thenAnswer(inv -> CompiledStructureElement.compile(opaque));
        when(opaque.hasExplicitIncrementalContract()).thenReturn(true);
        when(opaque.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.OPAQUE);
        assertElementFallback(pairTemplate(center, opaque), "opaque element");

        IStructureElement<?> nullDeps = Mockito.mock(IStructureElement.class);
        when(nullDeps.compile()).thenAnswer(inv -> CompiledStructureElement.compile(nullDeps));
        when(nullDeps.hasExplicitIncrementalContract()).thenReturn(true);
        when(nullDeps.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(nullDeps.getDependencies()).thenReturn(null);
        assertElementFallback(pairTemplate(center, nullDeps), "null dependencies");
    }

    private static PieceTemplate pairTemplate(IStructureElement<?> center, IStructureElement<?> second) {
        return new PieceTemplateCompiler(DIRS[0], DIRS[1], DIRS[2])
                .aisle("SX").whereElement('S', center).whereElement('X', second).buildPieceTemplate();
    }

    private static void assertElementFallback(PieceTemplate tpl, String expectedDetail) {
        StructurePiece p = new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                new MultiPiecePattern(Collections.singletonList(p)));
        assertFalse(plan.isEligible());
        assertEquals(StructureIncrementalFallbackReason.OPAQUE_ELEMENT, plan.getFallbackReason());
        assertTrue(plan.getFallbackDetail().contains(expectedDetail));
    }

    @Test
    void structureDependencyFactoriesAndValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> StructureDependency.piece("", PieceDependencyAspect.CENTER));
        assertThrows(IllegalArgumentException.class,
                () -> StructureDependency.piece(null, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class,
                () -> StructureDependency.external(null, Collections.emptyList()));
        assertEquals(EnumSet.of(PieceDependencyAspect.ANY_RESULT), StructureDependency.piece("core").getAspects());
        StructureDependency pDefault = StructureDependency.piece("core", Collections.emptyList());
        assertEquals("core", pDefault.getPieceName());
        assertEquals("piece:core[ANY_RESULT]", pDefault.toString());
        assertEquals("", StructureDependency.piece("core", null, Collections.singleton(PieceDependencyAspect.CENTER)).getReason());
        StructureExternalDependencyKey<String> k1 = StructureExternalDependencyKey.create("test:e1", c -> "a", String::equals);
        assertEquals(EnumSet.of(PieceDependencyAspect.CONTROLLER_STATE), StructureDependency.external(k1).getAspects());
        assertEquals("external:test:e1[CONTROLLER_STATE]", StructureDependency.external(k1, Collections.emptyList()).toString());
        assertEquals("", StructureDependency.external(k1, null, Collections.singleton(PieceDependencyAspect.CONTROLLER_STATE)).getReason());
    }

    @Test
    void structureDependencyEqualsAndHashCodeDistinguishAllFields() {
        StructureExternalDependencyKey<String> k1 = StructureExternalDependencyKey.create("test:e1", c -> "a", String::equals);
        StructureExternalDependencyKey<String> k2 = StructureExternalDependencyKey.create("test:e2", c -> "b", String::equals);
        StructureDependency p1 = StructureDependency.piece("core", Collections.emptyList());
        StructureDependency p2 = StructureDependency.piece("core", "alt", Collections.singleton(PieceDependencyAspect.ANY_RESULT));
        StructureDependency e1 = StructureDependency.external(k1, Collections.emptyList());
        StructureDependency e1Copy = StructureDependency.external(k1, Collections.emptyList());
        assertEquals(e1, e1);
        assertEquals(e1, e1Copy);
        assertEquals(e1.hashCode(), e1Copy.hashCode());
        assertNotEquals(e1, "other");
        assertNotEquals(e1, p1);
        assertNotEquals(e1, StructureDependency.external(k2, Collections.emptyList()));
        assertNotEquals(e1, StructureDependency.external(k1, "alt", Collections.singleton(PieceDependencyAspect.CONTROLLER_STATE)));
        assertNotEquals(p1, p2);
        assertNotEquals(p1, StructureDependency.piece("other", Collections.emptyList()));
    }
}
