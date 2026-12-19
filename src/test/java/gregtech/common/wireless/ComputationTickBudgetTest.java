package gregtech.common.wireless;

import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComputationTickBudgetTest {

    private LongDistanceTestWorld overworld;
    private WirelessComputationServiceImpl service;

    @AfterEach
    void tearDown() {
        if (service != null && overworld != null) {
            service.onWorldUnload(new WorldEvent.Unload(overworld));
        }
        WirelessComputationSavedData.clearInstance();
        service = null;
        overworld = null;
    }

    @Test
    void currentTickUsesActiveServiceTickAndFallsBackToWorldOrZero() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        world.getWorldInfo().setWorldTotalTime(42L);
        assertEquals(0L, ComputationTickBudget.currentTick(null));
        assertEquals(42L, ComputationTickBudget.currentTick(world));

        overworld = new LongDistanceTestWorld(false);
        service = new WirelessComputationServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));

        assertEquals(3L, ComputationTickBudget.currentTick(null));
        assertEquals(3L, ComputationTickBudget.currentTick(world));
    }

    @Test
    void remainingResetsRealAllocationOnTickChangeAndClampsAtZero() {
        ComputationTickBudget budget = new ComputationTickBudget();
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();

        assertEquals(100, budget.remaining(100, false, seen, 10L));
        budget.record(60, false);
        assertEquals(40, budget.remaining(100, false, seen, 10L));
        assertEquals(0, budget.remaining(50, false, seen, 10L));
        assertEquals(0, budget.remaining(-5, false, seen, 10L));

        assertEquals(100, budget.remaining(100, false, seen, 11L));
        assertEquals(0, budget.remaining(-1, false, seen, 11L));
    }

    @Test
    void remainingSimulateScopesTrackingBySeenIdentityAndTick() {
        ComputationTickBudget budget = new ComputationTickBudget();
        Collection<IOpticalComputationProvider> seenA = new ArrayList<>();
        Collection<IOpticalComputationProvider> seenB = new ArrayList<>();

        assertEquals(100, budget.remaining(100, true, seenA, 5L));
        budget.record(30, true);
        assertEquals(70, budget.remaining(100, true, seenA, 5L));
        assertEquals(100, budget.remaining(100, false, seenA, 5L));

        budget.record(20, false);
        assertEquals(50, budget.remaining(100, true, seenA, 5L));
        assertEquals(80, budget.remaining(100, true, seenB, 5L));
        assertEquals(100, budget.remaining(100, true, seenA, 6L));
    }

    @Test
    void remainingFromAvailableHandlesRealClampingAndSimulateResets() {
        ComputationTickBudget budget = new ComputationTickBudget();
        Collection<IOpticalComputationProvider> seenA = new ArrayList<>();
        Collection<IOpticalComputationProvider> seenB = new ArrayList<>();

        assertEquals(0, budget.remainingFromAvailable(-10, false, seenA, 1L));
        assertEquals(80, budget.remainingFromAvailable(80, false, seenA, 1L));

        assertEquals(80, budget.remainingFromAvailable(80, true, seenA, 1L));
        budget.record(50, true);
        assertEquals(30, budget.remainingFromAvailable(80, true, seenA, 1L));
        assertEquals(0, budget.remainingFromAvailable(40, true, seenA, 1L));
        assertEquals(80, budget.remainingFromAvailable(80, false, seenA, 1L));

        assertEquals(80, budget.remainingFromAvailable(80, true, seenB, 1L));
        budget.record(15, true);
        assertEquals(80, budget.remainingFromAvailable(80, true, seenB, 2L));
    }

    @Test
    void recordIgnoresNonPositiveAmountsAndClearSimulatePreservesRealUsage() {
        ComputationTickBudget budget = new ComputationTickBudget();
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();

        assertEquals(100, budget.remaining(100, true, seen, 7L));
        budget.record(20, false);
        budget.record(30, true);
        budget.record(0, false);
        budget.record(-5, false);
        budget.record(0, true);
        budget.record(-5, true);

        assertEquals(80, budget.remaining(100, false, seen, 7L));
        assertEquals(50, budget.remaining(100, true, seen, 7L));

        budget.clearSimulate();
        assertEquals(80, budget.remaining(100, true, seen, 7L));
        assertEquals(80, budget.remaining(100, false, seen, 7L));
    }
}
