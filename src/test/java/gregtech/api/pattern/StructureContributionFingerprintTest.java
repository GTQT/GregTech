package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.StructureContribution.Requirement;
import gregtech.api.pattern.StructureContribution.RequirementScope;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureContributionFingerprintTest {

    @Test
    void requirementUsesValueSemanticsIgnoringErrorFactories() {
        Requirement a = new Requirement(MultiblockAbility.IMPORT_ITEMS, 1, 4,
                RequirementScope.STRUCTURE, PatternError::new, PatternError::new);
        Requirement b = new Requirement(MultiblockAbility.IMPORT_ITEMS, 1, 4,
                RequirementScope.STRUCTURE, null, null);
        Requirement differentMax = new Requirement(MultiblockAbility.IMPORT_ITEMS, 1, 5,
                RequirementScope.STRUCTURE, null, null);
        Requirement differentScope = new Requirement(MultiblockAbility.IMPORT_ITEMS, 1, 4,
                RequirementScope.PIECE, null, null);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, differentMax);
        assertNotEquals(a, differentScope);
    }

    @Test
    void contributionKeyEqualsByIdAndSchemaOnly() {
        StructureContributionKey<Integer, Integer> uniformA = StructureContributionKey.uniform("gt:coil_tier");
        StructureContributionKey<Integer, Integer> uniformB = StructureContributionKey.uniform("gt:coil_tier");
        StructureContributionKey<Integer, Integer> sumSameId = StructureContributionKey.sum("gt:coil_tier");

        assertEquals(uniformA, uniformB);
        assertEquals(uniformA.hashCode(), uniformB.hashCode());
        assertNotEquals(uniformA, sumSameId);
    }

    @Test
    void pieceResultFingerprintIsStableAcrossFreshRequirementsAndUses64Bits() {
        StructurePiece piece = minimalPiece("core");
        PieceEvaluationResult first = matchedResult(piece, 2, 1, 4);
        PieceEvaluationResult second = matchedResult(piece, 2, 1, 4);
        PieceEvaluationResult changed = matchedResult(piece, 3, 1, 4);

        assertEquals(first.getSemanticFingerprint(), second.getSemanticFingerprint());
        assertEquals(first.getAspectFingerprint(PieceDependencyAspect.CONTRIBUTION_VALUE),
                second.getAspectFingerprint(PieceDependencyAspect.CONTRIBUTION_VALUE));
        assertTrue(first.semanticallyEquals(second));
        assertTrue(first.aspectEquals(second, PieceDependencyAspect.CONTRIBUTION_VALUE));
        assertFalse(first.aspectEquals(changed, PieceDependencyAspect.CONTRIBUTION_VALUE));
        assertNotEquals(0L, PieceEvaluationResult.mix64(1L) >>> 32);
    }

    @Test
    void foldCacheHitsForSemanticallyEqualRebuildsAndMissesOnChange() {
        StructurePiece piece = minimalPiece("core");
        MultiPiecePattern pattern = new MultiPiecePattern(Collections.singletonList(piece));
        StructureResultTable firstTable = StructureResultTable.builder(pattern)
                .add(matchedResult(piece, 2, 1, 4)).build();
        StructureAggregateFolder.Result firstFold = StructureAggregateFolder.fold(pattern, firstTable);
        CommittedStructureGraph cache = CommittedStructureGraph.create(
                firstTable, firstFold,
                StructurePositionIndex.fromResultTable(pattern, firstTable),
                new PieceRuntimes(pattern).capturePublication(),
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                StructureExternalDependencySnapshot.capture(Collections.emptyList(), null));

        StructureResultTable equivalentTable = StructureResultTable.builder(pattern)
                .add(matchedResult(piece, 2, 1, 4)).build();
        StructureAggregateFolder.Result cachedHit = StructureAggregateFolder.fold(pattern, equivalentTable, cache);
        assertSame(firstFold, cachedHit);

        StructureResultTable modifiedTable = StructureResultTable.builder(pattern)
                .add(matchedResult(piece, 3, 1, 4)).build();
        StructureAggregateFolder.Result cacheMiss = StructureAggregateFolder.fold(pattern, modifiedTable, cache);
        assertNotSame(firstFold, cacheMiss);
    }

    private static StructurePiece minimalPiece(String name) {
        IStructureElement<?> elem = Mockito.mock(IStructureElement.class);
        IStructureElement<?>[][][] grid = new IStructureElement<?>[][][] { { { elem } } };
        RelativeDirection[] dirs = new RelativeDirection[] {
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK
        };
        PieceTemplate template = new PieceTemplate(grid, dirs, new int[][] { { 1, 1 } },
                null, new int[] { 0, 0, 0, 0, 0 }, null);
        return new StructurePiece(name, template, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, null);
    }

    private static PieceEvaluationResult matchedResult(StructurePiece piece, int tier, int minReq, int maxReq) {
        StructureContribution.Builder builder = StructureContribution.builder();
        builder.declare("casing", new Requirement(null, minReq, maxReq, RequirementScope.STRUCTURE,
                PatternError::new, PatternError::new));
        builder.increment("casing");
        builder.emit(StructureContributionKey.uniform("gt:coil_tier"), tier);
        LongOpenHashSet positions = new LongOpenHashSet();
        positions.add(BlockPos.ORIGIN.toLong());
        return PieceEvaluationResult.activeMatched(
                piece, BlockPos.ORIGIN, new int[] { 1 }, positions, positions, builder.build());
    }
}
