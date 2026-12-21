package gregtech.api.event;

import gregtech.common.event.BlockChangeEventHelper;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiEventsAndBlockChangeTest {

    @Test
    void highTierEventStartsFalseAndStaysEnabledOnceSet() {
        HighTierEvent event = new HighTierEvent();
        assertFalse(event.isHighTier());
        event.enableHighTier();
        assertTrue(event.isHighTier());
        event.enableHighTier();
        assertTrue(event.isHighTier());
    }

    @Test
    void materialInfoEventIsNonCancelableEvent() {
        MaterialInfoEvent event = new MaterialInfoEvent();
        assertNotNull(event);
        assertFalse(event.isCancelable());
    }

    @Test
    void blockChangeHelperFiltersServerWorldAndAsyncStartup() {
        assertTrue(BlockChangeEventHelper.shouldProcessServerWorld(false));
        assertFalse(BlockChangeEventHelper.shouldProcessServerWorld(true));

        assertTrue(BlockChangeEventHelper.shouldStartAsyncChecker(false, true));
        assertFalse(BlockChangeEventHelper.shouldStartAsyncChecker(false, false));
        assertFalse(BlockChangeEventHelper.shouldStartAsyncChecker(true, true));
        assertFalse(BlockChangeEventHelper.shouldStartAsyncChecker(true, false));
    }

    @Test
    void dispatchNeighborNotifyPropagatesOnlyWhenSourceAffected() {
        BlockPos source = new BlockPos(10, 64, -5);
        List<EnumFacing> sides = Arrays.asList(EnumFacing.UP, EnumFacing.NORTH, EnumFacing.EAST);

        List<BlockPos> ignoredVisits = new ArrayList<>();
        int none = BlockChangeEventHelper.dispatchNeighborNotify(source, sides, pos -> {
            ignoredVisits.add(pos);
            return false;
        });
        assertEquals(0, none);
        assertEquals(1, ignoredVisits.size());
        assertEquals(source, ignoredVisits.get(0));

        List<BlockPos> affectedVisits = new ArrayList<>();
        int count = BlockChangeEventHelper.dispatchNeighborNotify(source, sides, pos -> {
            affectedVisits.add(pos);
            return true;
        });
        assertEquals(4, count);
        assertEquals(Arrays.asList(
                source, source.offset(EnumFacing.UP), source.offset(EnumFacing.NORTH), source.offset(EnumFacing.EAST)),
                affectedVisits);
    }

    @Test
    void selectServerTickActionMapsRunningAndPhase() {
        assertEquals(BlockChangeEventHelper.TICK_ACTION_NONE,
                BlockChangeEventHelper.selectServerTickAction(false, true));
        assertEquals(BlockChangeEventHelper.TICK_ACTION_NONE,
                BlockChangeEventHelper.selectServerTickAction(false, false));
        assertEquals(BlockChangeEventHelper.TICK_ACTION_PREPARE,
                BlockChangeEventHelper.selectServerTickAction(true, true));
        assertEquals(BlockChangeEventHelper.TICK_ACTION_PROCESS,
                BlockChangeEventHelper.selectServerTickAction(true, false));
    }
}
