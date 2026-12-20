package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.util.BlockInfo;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbilityTrackerAdapterTest {

    @Test
    void blockInfoAndWorldTileAdaptersTrackAndReleaseAndDedupPositions() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            QueuedUnloadTestWorld.TestHolder holder = world.placeMte(
                    new BlockPos(2, 0, 2), new StructureGuardTestSupport.TestAbilityPart());
            BlockInfo hatchInfo = new BlockInfo(Blocks.CHEST.getDefaultState(), holder);
            AbilityPlacementTracker tracker = new AbilityPlacementTracker(
                    Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, new int[]{1, 1}),
                    Collections.emptyList());
            assertTrue(tracker.canPlace(hatchInfo) && tracker.isStillRequired(hatchInfo));
            tracker.record(hatchInfo);
            assertFalse(tracker.canPlace(hatchInfo) || tracker.isStillRequired(hatchInfo));
            tracker.release(hatchInfo);
            assertTrue(tracker.canPlace(hatchInfo));

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(2, 0, 2);
            tracker.recordWorldTile(cursor, holder);
            cursor.setPos(9, 9, 9);
            tracker.recordWorldTile(new BlockPos(2, 0, 2), holder);
            tracker.recordWorldTile(new BlockPos(3, 0, 3), null);
            assertEquals(Integer.valueOf(1), tracker.getAbilityCounts().get(MultiblockAbility.IMPORT_ITEMS));
            assertEquals(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS),
                    AbilityPlacementTracker.getAbilities(holder));
            assertTrue(AbilityPlacementTracker.getAbilities(null).isEmpty());
            assertTrue(AbilityPlacementTracker.getAbilities(new TileEntityChest()).isEmpty());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }
}
