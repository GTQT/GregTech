package gregtech.common;

import gregtech.common.ToolEventHandlersHelper.VajraAction;
import gregtech.common.ToolEventHandlersHelper.VajraMiningSession;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolEventHandlersHelperTest {

    @Test
    void brokenToolChargeAnvilCombineAndBreakStageHandleBoundariesAndOverflow() {
        assertEquals(0L, ToolEventHandlersHelper.computeBrokenToolTransferCharge(-5L, 100L));
        assertEquals(0L, ToolEventHandlersHelper.computeBrokenToolTransferCharge(50L, 0L));
        assertEquals(40L, ToolEventHandlersHelper.computeBrokenToolTransferCharge(40L, 100L));
        assertEquals(100L, ToolEventHandlersHelper.computeBrokenToolTransferCharge(250L, 100L));

        assertFalse(ToolEventHandlersHelper.shouldCancelAnvilCombine(false, false, true, true));
        assertFalse(ToolEventHandlersHelper.shouldCancelAnvilCombine(true, true, false, false));
        assertTrue(ToolEventHandlersHelper.shouldCancelAnvilCombine(true, false, false, false));
        assertTrue(ToolEventHandlersHelper.shouldCancelAnvilCombine(true, true, true, false));
        assertTrue(ToolEventHandlersHelper.shouldCancelAnvilCombine(true, true, false, true));

        assertEquals(9, ToolEventHandlersHelper.computeVajraBreakStage(1, 0));
        assertEquals(1, ToolEventHandlersHelper.computeVajraBreakStage(0, 100));
        assertEquals(4, ToolEventHandlersHelper.computeVajraBreakStage(300_000_000, 600_000_000));
        assertEquals(9, ToolEventHandlersHelper.computeVajraBreakStage(200, 100));
    }

    @Test
    void vajraClickHandlesInstantBreakSessionReuseReplacementAndImmutablePos() {
        Map<UUID, VajraMiningSession> sessions = new HashMap<>();
        UUID player = new UUID(1L, 2L);
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 64, 2);

        VajraAction started = ToolEventHandlersHelper.handleVajraClick(sessions, player, mutable, 0, 10);
        assertEquals(ToolEventHandlersHelper.ACTION_SESSION_STARTED, started.type);
        assertNull(started.previousPos);
        mutable.setPos(99, 99, 99);
        assertEquals(new BlockPos(1, 64, 2), sessions.get(player).pos);

        VajraAction kept = ToolEventHandlersHelper.handleVajraClick(sessions, player, new BlockPos(1, 64, 2), 0, 10);
        assertEquals(ToolEventHandlersHelper.ACTION_SESSION_KEPT, kept.type);

        VajraAction replaced = ToolEventHandlersHelper.handleVajraClick(sessions, player, new BlockPos(2, 64, 2), 0, 10);
        assertEquals(ToolEventHandlersHelper.ACTION_SESSION_STARTED, replaced.type);
        assertEquals(new BlockPos(1, 64, 2), replaced.previousPos);

        VajraAction instant = ToolEventHandlersHelper.handleVajraClick(sessions, player, new BlockPos(3, 64, 2), 0, 0);
        assertEquals(ToolEventHandlersHelper.ACTION_INSTANT_BREAK, instant.type);
        assertEquals(new BlockPos(2, 64, 2), instant.previousPos);
        assertTrue(sessions.isEmpty());

        VajraAction cleanInstant = ToolEventHandlersHelper.handleVajraClick(sessions, player, new BlockPos(4, 64, 2), 0, 0);
        assertNull(cleanInstant.previousPos);
    }

    @Test
    void vajraTickAdvancesDeduplicatesStageAndCompletesSession() {
        Map<UUID, VajraMiningSession> sessions = new HashMap<>();
        UUID player = new UUID(3L, 4L);
        BlockPos target = new BlockPos(5, 70, 5);
        assertEquals(ToolEventHandlersHelper.ACTION_NONE,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true).type);

        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 4);
        VajraAction t1 = ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true);
        assertEquals(ToolEventHandlersHelper.ACTION_STAGE_UPDATED, t1.type);
        assertEquals(2, t1.stage);
        VajraAction t2 = ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true);
        assertEquals(ToolEventHandlersHelper.ACTION_STAGE_UPDATED, t2.type);
        assertEquals(4, t2.stage);
        VajraAction t3 = ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true);
        assertEquals(ToolEventHandlersHelper.ACTION_STAGE_UPDATED, t3.type);
        assertEquals(6, t3.stage);
        VajraAction t4 = ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true);
        assertEquals(ToolEventHandlersHelper.ACTION_COMPLETED, t4.type);
        assertEquals(target, t4.pos);
        assertTrue(sessions.isEmpty());
    }

    @Test
    void vajraTickSuppressesDuplicateStageAndCancelsOnDimUnloadAirUnequipOrLogout() {
        Map<UUID, VajraMiningSession> sessions = new HashMap<>();
        UUID player = new UUID(5L, 6L);
        BlockPos target = new BlockPos(0, 64, 0);

        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 20);
        assertEquals(ToolEventHandlersHelper.ACTION_STAGE_UPDATED,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true).type);
        assertEquals(ToolEventHandlersHelper.ACTION_NONE,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, true).type);

        assertEquals(ToolEventHandlersHelper.ACTION_CANCELLED,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 1, true, false, true).type);
        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 20);
        assertEquals(ToolEventHandlersHelper.ACTION_CANCELLED,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, false, false, true).type);
        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 20);
        assertEquals(ToolEventHandlersHelper.ACTION_CANCELLED,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, true, true).type);
        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 20);
        assertEquals(ToolEventHandlersHelper.ACTION_CANCELLED,
                ToolEventHandlersHelper.tickVajraSession(sessions, player, 0, true, false, false).type);

        ToolEventHandlersHelper.handleVajraClick(sessions, player, target, 0, 20);
        assertNotNull(ToolEventHandlersHelper.clearVajraSession(sessions, player));
        assertNull(ToolEventHandlersHelper.clearVajraSession(sessions, player));
    }

    @Test
    void gridOverlayDecisionsAndColorMathCoverAllBranches() {
        assertTrue(ToolEventHandlersHelper.shouldRenderPipeSneakGrid(true, true, false, false));
        assertTrue(ToolEventHandlersHelper.shouldRenderPipeSneakGrid(true, false, true, false));
        assertTrue(ToolEventHandlersHelper.shouldRenderPipeSneakGrid(true, false, false, true));
        assertFalse(ToolEventHandlersHelper.shouldRenderPipeSneakGrid(true, false, false, false));
        assertFalse(ToolEventHandlersHelper.shouldRenderPipeSneakGrid(false, true, true, true));

        assertTrue(ToolEventHandlersHelper.shouldRenderPipeScrewdriverGrid(true, true));
        assertFalse(ToolEventHandlersHelper.shouldRenderPipeScrewdriverGrid(true, false));
        assertFalse(ToolEventHandlersHelper.shouldRenderPipeScrewdriverGrid(false, true));

        assertTrue(ToolEventHandlersHelper.shouldRenderMteSneakCoverGrid(true, true, true));
        assertFalse(ToolEventHandlersHelper.shouldRenderMteSneakCoverGrid(false, true, true));
        assertFalse(ToolEventHandlersHelper.shouldRenderMteSneakCoverGrid(true, false, true));
        assertFalse(ToolEventHandlersHelper.shouldRenderMteSneakCoverGrid(true, true, false));

        assertEquals(1.0f, ToolEventHandlersHelper.rgbChannelFloat(0xFF8000, 16), 1e-6f);
        assertEquals(128.0f / 255.0f, ToolEventHandlersHelper.rgbChannelFloat(0xFF8000, 8), 1e-6f);
        assertEquals(0.0f, ToolEventHandlersHelper.rgbChannelFloat(0xFF8000, 0), 1e-6f);
        assertEquals(0.5f, ToolEventHandlersHelper.computePulseColor(0.5f, 0.4f), 1e-6f);
        assertEquals(1.0f, ToolEventHandlersHelper.computePulseColor(0.9f, 0.7f), 1e-6f);
    }
}
