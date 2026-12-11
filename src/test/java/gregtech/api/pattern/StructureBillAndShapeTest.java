package gregtech.api.pattern;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureBillAndShapeTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void chiralShapeKeepsItsRoofAndDepthWhenBaked() {
        var marker = Blocks.GOLD_BLOCK.getDefaultState();
        var front = Blocks.IRON_BLOCK.getDefaultState();
        var roof = Blocks.DIAMOND_BLOCK.getDefaultState();
        BlockInfo[][][] shape = MultiblockShapeInfo.builder(RelativeDirection.RIGHT, RelativeDirection.UP,
                RelativeDirection.BACK)
                .aisle("F.", "R.")
                .aisle("..", ".G")
                .where('G', marker).where('F', front).where('R', roof)
                .build().getBlocks();
        assertSame(front, shape[1][1][1].getBlockState());
        assertSame(roof, shape[1][0][1].getBlockState());
        assertSame(marker, shape[0][0][0].getBlockState());
        assertThrows(IllegalArgumentException.class, () -> MultiblockShapeInfo.builder(
                RelativeDirection.LEFT, RelativeDirection.RIGHT, RelativeDirection.UP));
    }

    @Test
    void billMergesOnlyMatchingItemMetadataAndNbtAndRetainsOwnedCopies() {
        ItemStack original = new ItemStack(Items.PAPER, 24);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Variant", "a");
        original.setTagCompound(tag);
        StructureBuildResult first = StructureBuildResult.builder().recordRequiredItem(original, 3).build();
        StructureBuildResult merged = StructureBuildResult.builder().merge(first)
                .recordRequiredItem(original, 5).recordRequiredItem(new ItemStack(Items.PAPER), 2)
                .recordRequiredItem(ItemStack.EMPTY, 4).build();
        tag.setString("Variant", "b");
        var entries = merged.getRequiredItems();
        assertEquals(2, entries.size());
        assertEquals(8, entries.get(0).getCount());
        assertEquals(1, entries.get(0).getStack().getCount());
        assertEquals("a", entries.get(0).getStack().getTagCompound().getString("Variant"));
        assertEquals(2, entries.get(1).getCount());
    }

    @Test
    void attemptedBuildCanCompleteWithoutPlacingAlreadyValidCells() {
        var empty = StructureBuildResult.empty();
        assertFalse(empty.isAttempted());
        assertFalse(empty.hasPlacements());
        assertFalse(empty.isComplete());

        var traversal = StructureBuildResult.builder().recordAttemptedTraversal().recordInactivePiece().build();
        assertEquals(1, traversal.getAttemptedTraversals());
        assertEquals(1, traversal.getInactivePieces());
        assertTrue(traversal.isAttempted());
        assertTrue(traversal.isComplete());

        var validCell = StructureBuildResult.builder().recordVisitedCell().recordExistingCell().build();
        assertEquals(1, validCell.getVisitedCells());
        assertEquals(1, validCell.getExistingCells());
        assertTrue(validCell.isAttempted());
        assertTrue(validCell.isComplete());
        assertEquals(0, validCell.getPlacementBudget());
        assertFalse(validCell.hasBlockedCells());
        assertFalse(validCell.requiresResume());
    }

    @Test
    void placementBudgetDistinguishesWaitingPartialAndCompletedBuilds() {
        var builder = StructureBuildResult.builder().recordAttemptedTraversal()
                .recordPlacementBudget().recordPlacementBudget();
        var waiting = builder.build();
        var partial = builder.recordPlacedCell().build();
        var complete = builder.recordPlacedCell().build();

        assertTrue(waiting.requiresResume());
        assertFalse(waiting.hasPartialPlacement());
        assertEquals(2, partial.getPlacementBudget());
        assertEquals(1, partial.getPlacedCells());
        assertEquals(1, partial.getRemainingPlacementBudget());
        assertTrue(partial.hasPlacements());
        assertTrue(partial.hasPartialPlacement());
        assertTrue(partial.hasBlockedCells());
        assertFalse(partial.isComplete());
        assertTrue(partial.describeCounts().contains("remainingPlacementBudget=1"));
        assertTrue(partial.toString().contains("placedCells=1"));

        assertEquals(0, complete.getRemainingPlacementBudget());
        assertFalse(complete.hasPartialPlacement());
        assertFalse(complete.requiresResume());
        assertFalse(complete.hasBlockedCells());
        assertTrue(complete.isComplete());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("blockers")
    void eachBlockerPreventsCompletionEvenWhenBudgetIsExhausted(String reason,
                                                               Consumer<StructureBuildResult.Builder> record,
                                                               ToIntFunction<StructureBuildResult> count) {
        var builder = StructureBuildResult.builder().recordAttemptedTraversal()
                .recordPlacementBudget().recordPlacedCell();
        record.accept(builder);
        var result = StructureBuildResult.builder().merge(builder.build()).build();
        assertEquals(1, count.applyAsInt(result), reason);
        assertEquals(0, result.getRemainingPlacementBudget());
        assertFalse(result.requiresResume());
        assertTrue(result.hasBlockedCells(), reason);
        assertFalse(result.isComplete(), reason);
    }

    private static Stream<Arguments> blockers() {
        return Stream.of(
                blocker("missing candidate", StructureBuildResult.Builder::recordMissingCandidateCell,
                        StructureBuildResult::getMissingCandidateCells),
                blocker("ability limit", StructureBuildResult.Builder::recordAbilityLimitBlockedCell,
                        StructureBuildResult::getAbilityLimitBlockedCells),
                blocker("skipped hatch", StructureBuildResult.Builder::recordSkippedHatchCell,
                        StructureBuildResult::getSkippedHatchCells),
                blocker("unavailable item", StructureBuildResult.Builder::recordUnavailableItemCell,
                        StructureBuildResult::getUnavailableItemCells),
                blocker("placement failure", StructureBuildResult.Builder::recordPlacementFailureCell,
                        StructureBuildResult::getPlacementFailureCells),
                blocker("invalid piece", StructureBuildResult.Builder::recordInvalidPieceRequest,
                        StructureBuildResult::getInvalidPieceRequests));
    }

    private static Arguments blocker(String reason, Consumer<StructureBuildResult.Builder> record,
                                     ToIntFunction<StructureBuildResult> count) {
        return Arguments.of(reason, record, count);
    }

    @Test
    void mergeKeepsConsumedMissingAndRoleItemsSeparate() {
        ItemStack paper = new ItemStack(Items.PAPER);
        var first = StructureBuildResult.builder()
                .recordConsumedItem(paper).recordMissingItem(new ItemStack(Items.BOOK), 2)
                .recordRoleItem("input", paper).recordRoleItem("", paper).build();
        var result = StructureBuildResult.builder().merge(first)
                .recordConsumedItem(paper, 2).recordMissingItem(new ItemStack(Items.BOOK))
                .recordRoleItem("input", paper).recordRoleItem("output", paper)
                .recordRoleItem("unused", ItemStack.EMPTY).build();

        assertEquals(1, result.getConsumedItems().size());
        assertEquals(3, result.getConsumedItems().get(0).getCount());
        assertSame(Items.PAPER, result.getConsumedItems().get(0).getStack().getItem());
        assertEquals(1, result.getMissingItems().size());
        assertEquals(3, result.getMissingItems().get(0).getCount());
        assertSame(Items.BOOK, result.getMissingItems().get(0).getStack().getItem());
        assertEquals(2, result.getRoleItems().size());
        assertEquals(2, result.getRoleItems().get("input").get(0).getCount());
        assertEquals(1, result.getRoleItems().get("output").get(0).getCount());
        assertThrows(UnsupportedOperationException.class, result.getRoleItems()::clear);
    }
}
