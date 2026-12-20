package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureOperationRequestTest {

    @Test
    void checkSnapshotPreviewAndIterateEnforceRequiredFieldsAndFreezePos() {
        StructureOrientation orient = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(2, 3, 4);
        StructureOperationRequest snap = StructureOperationRequest.snapshotCheck(access, cursor, orient, null);
        cursor.setPos(9, 9, 9);
        assertEquals(new BlockPos(2, 3, 4), snap.requireControllerPos());
        assertSame(access, snap.requireSnapshot());
        assertSame(orient, snap.requireOrientation());
        assertEquals(StructureOperationRequest.Kind.SNAPSHOT_CHECK, snap.getKind());
        assertThrows(IllegalStateException.class, snap::requireWorld);
        assertThrows(IllegalStateException.class, snap::requireController);
        assertThrows(IllegalStateException.class, snap::requirePlayer);
        assertThrows(IllegalStateException.class, snap::requireRepetitions);
        assertThrows(IllegalStateException.class, snap::requireAbilityTracker);
        assertThrows(IllegalArgumentException.class, snap::requireBuildKind);
        assertThrows(IllegalArgumentException.class,
                () -> snap.requireKind(StructureOperationRequest.Kind.CHECK));
        assertFalse(snap.doRandomCheck());
    }

    @Test
    void previewFactoriesResolveToolingPieceAndGuardMissingFields() {
        Map<String, Integer> nullPiece = new HashMap<>();
        nullPiece.put("structure_piece", null);
        StructureOperationRequest multi = StructureOperationRequest.previewMultiPiece(nullPiece, null);
        assertEquals(0, multi.getPieceIndex());
        StructureOperationRequest cumNull = StructureOperationRequest.previewMultiPieceCumulative(null, null);
        assertFalse(cumNull.isCumulativeToolingPieceSelection());
        StructureOperationRequest cum = StructureOperationRequest.previewMultiPieceCumulative(nullPiece, null, 2);
        assertTrue(cum.isCumulativeToolingPieceSelection());
        assertEquals(2, cum.getPieceIndex());
        assertThrows(IllegalStateException.class, cum::requireSnapshot);
        assertThrows(IllegalStateException.class, cum::requireControllerPos);
        assertThrows(IllegalStateException.class, cum::requireOrientation);
        assertFalse(StructureOperationRequest.isNoHatch(null));
        assertTrue(StructureOperationRequest.isNoHatch(Collections.singletonMap("no_hatch", 1)));

        int[] reps = new int[]{2, 3};
        StructureOperationRequest preview = StructureOperationRequest.preview(reps, null);
        reps[0] = 9;
        assertArrayEquals(new int[]{2, 3}, preview.requireRepetitions());
        assertEquals(StructureOperationRequest.Kind.PREVIEW, preview.getKind());
    }

    @Test
    void buildHintAndOverridesFactoriesWorkWithTestControllerAndPlayer() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            StructureGuardTestSupport.TestController ctrl =
                    StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
            StructureGuardTestSupport.TestPlayer surv = StructureGuardTestSupport.createPlayer(world, false, false, true);
            StructureGuardTestSupport.TestPlayer crea = StructureGuardTestSupport.createPlayer(world, false, true, true);
            StructureOrientation orient = StructureOrientation.fromController(ctrl);
            AbilityPlacementTracker tracker = new AbilityPlacementTracker(
                    Collections.emptyMap(), Collections.emptyList());
            assertEquals(StructureOperationRequest.Kind.SURVIVAL_BUILD,
                    StructureOperationRequest.build(surv, ctrl, orient, null, ItemStack.EMPTY).getKind());
            assertEquals(StructureOperationRequest.Kind.CREATIVE_BUILD,
                    StructureOperationRequest.build(crea, ctrl, orient, null, ItemStack.EMPTY).getKind());
            assertEquals(StructureOperationRequest.Kind.CREATIVE_BUILD,
                    StructureOperationRequest.buildPiece(1, crea, ctrl, orient, null, ItemStack.EMPTY).getKind());
            assertEquals(StructureOperationRequest.Kind.SURVIVAL_BUILD,
                    StructureOperationRequest.buildPiece(1, surv, ctrl, orient, null, ItemStack.EMPTY).getKind());
            assertSame(tracker, StructureOperationRequest.creativeBuildPiece(
                    1, crea, ctrl, orient, null, tracker).requireAbilityTracker());
            assertSame(tracker, StructureOperationRequest.survivalBuildPiece(
                    1, surv, ctrl, orient, null, tracker, ItemStack.EMPTY).requireAbilityTracker());
            assertEquals(StructureOperationRequest.Kind.ITERATE,
                    StructureOperationRequest.iterate(world, BlockPos.ORIGIN, orient).getKind());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void hintOverridesFilterEmptyAndNullEntriesAndPreserveTriggerStack() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            StructureGuardTestSupport.TestController ctrl =
                    StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
            StructureGuardTestSupport.TestPlayer surv = StructureGuardTestSupport.createPlayer(world, false, false, true);
            StructureOrientation orient = StructureOrientation.fromController(ctrl);
            Map<BlockPos, ItemStack> raw = new HashMap<>();
            raw.put(null, new ItemStack(Items.IRON_INGOT));
            raw.put(BlockPos.ORIGIN, ItemStack.EMPTY);
            StructureOperationRequest filtered = StructureOperationRequest.hint(
                    surv, ctrl, orient, null, new ItemStack(Items.STICK, 2))
                    .withNetworkStock(false).withCellOverrides(raw);
            assertFalse(filtered.isNetworkStock());
            assertTrue(filtered.getCellOverrides().isEmpty());
            assertTrue(filtered.withCellOverrides(null).getCellOverrides().isEmpty());
            StructureOperationRequest withItem = filtered.withCellOverrides(Collections.singletonMap(
                    new BlockPos.MutableBlockPos(1, 0, 0), new ItemStack(Items.IRON_INGOT, 5)));
            assertEquals(1, withItem.getCellOverrides().get(new BlockPos(1, 0, 0)).getCount());
            assertEquals(2, withItem.requireTriggerStack().getCount());
            assertTrue(StructureOperationRequest.check(world, BlockPos.ORIGIN, orient, true, ctrl).doRandomCheck());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }
}
