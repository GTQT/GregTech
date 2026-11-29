package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureDependencyFailFastTest {

    @Test
    void compilerPropagatesConditionAndElementExceptionsFailFast() {
        IStructureElement<?> throwingElement = Mockito.mock(IStructureElement.class);
        when(throwingElement.hasExplicitIncrementalContract()).thenReturn(true);
        when(throwingElement.getIncrementalSupport()).thenThrow(new IllegalStateException("broken element"));
        MultiPiecePattern badElementPattern = singlePiecePattern("core", throwingElement, null);
        assertThrows(IllegalStateException.class, () -> StructureDependencyCompiler.compile(badElementPattern));

        IStructureElement<?> validElement = incrementalElement();
        StructureCondition<?> throwingCondition = Mockito.mock(StructureCondition.class);
        when(throwingCondition.dependencies()).thenThrow(new IllegalStateException("broken condition"));
        MultiPiecePattern badConditionPattern = singlePiecePattern("core", validElement, throwingCondition);
        assertThrows(IllegalStateException.class, () -> StructureDependencyCompiler.compile(badConditionPattern));
    }

    @Test
    void compilerFallsBackCleanlyForOpaqueContracts() {
        IStructureElement<?> opaqueElement = Mockito.mock(IStructureElement.class);
        when(opaqueElement.hasExplicitIncrementalContract()).thenReturn(true);
        when(opaqueElement.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.OPAQUE);
        StructureEligibilityPlan plan = StructureDependencyCompiler.compile(
                singlePiecePattern("core", opaqueElement, null));

        assertFalse(plan.isEligible());
        assertEquals(StructureIncrementalFallbackReason.OPAQUE_ELEMENT, plan.getFallbackReason());
    }

    @Test
    void externalDependencySnapshotPropagatesErrorsAndDiffsValues() {
        StructureExternalDependencyKey<Integer> throwingKey = StructureExternalDependencyKey.create(
                "gt:broken", ignored -> { throw new IllegalStateException("boom"); }, Integer::equals);
        assertThrows(IllegalStateException.class,
                () -> StructureExternalDependencySnapshot.capture(Collections.singletonList(throwingKey), null));

        int[] state = { 1 };
        StructureExternalDependencyKey<Integer> tierKey = StructureExternalDependencyKey.create(
                "gt:tier", ignored -> state[0], Integer::equals);
        StructureExternalDependencySnapshot first = StructureExternalDependencySnapshot.capture(
                Collections.singletonList(tierKey), null);
        StructureExternalDependencySnapshot same = StructureExternalDependencySnapshot.capture(
                Collections.singletonList(tierKey), null);
        state[0] = 2;
        StructureExternalDependencySnapshot changed = StructureExternalDependencySnapshot.capture(
                Collections.singletonList(tierKey), null);

        assertTrue(same.isEquivalentTo(first));
        assertFalse(changed.isEquivalentTo(first));
        assertEquals(Collections.singleton(tierKey), changed.changedKeys(first));
    }

    @Test
    void externalAndPieceKeysHonorEqualsAndHashCodeContract() {
        StructureExternalDependencyKey<Integer> extA = StructureExternalDependencyKey.create(
                "gt:mode", ignored -> 1, Integer::equals);
        StructureExternalDependencyKey<Integer> extB = StructureExternalDependencyKey.create(
                "gt:mode", ignored -> 2, Integer::equals);
        assertEquals(extA, extB);
        assertEquals(extA.hashCode(), extB.hashCode());

        StructurePieceKey pieceA = StructurePieceKey.of("ring");
        StructurePieceKey pieceB = StructurePieceKey.of("ring");
        assertEquals(pieceA, pieceB);
        assertEquals(pieceA.hashCode(), pieceB.hashCode());
        assertNotEquals(pieceA, StructurePieceKey.of("core"));
    }

    private static IStructureElement<?> incrementalElement() {
        IStructureElement<?> element = Mockito.mock(IStructureElement.class);
        when(element.hasExplicitIncrementalContract()).thenReturn(true);
        when(element.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.TYPED_CONTRIBUTION);
        when(element.getDependencies()).thenReturn(Collections.emptySet());
        return element;
    }

    private static MultiPiecePattern singlePiecePattern(String name, IStructureElement<?> element,
                                                        StructureCondition<?> condition) {
        IStructureElement<?>[][][] grid = new IStructureElement<?>[][][] { { { element } } };
        RelativeDirection[] dirs = new RelativeDirection[] {
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK
        };
        PieceTemplate template = new PieceTemplate(grid, dirs, new int[][] { { 1, 1 } },
                null, new int[] { 0, 0, 0, 0, 0 }, null);
        StructurePiece piece = new StructurePiece(name, template, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, condition);
        return new MultiPiecePattern(Arrays.asList(piece));
    }
}
