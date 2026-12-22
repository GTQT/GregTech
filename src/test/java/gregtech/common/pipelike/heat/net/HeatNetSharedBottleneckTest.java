package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatNetSharedBottleneckTest {

    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();

    @AfterEach
    void clearScheduler() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void branchesSpendTheSharedBudgetIncludingLossesAndChargeTheEntryOnlyOnce() {
        TestConductor entry = pipe(0, 1200, 500);
        TestConductor thin = pipe(1, 1200, 100);
        TestConductor north = pipe(2, 1200, 200, 0.25f);
        TestConductor east = pipe(3, 1200, 200, 0.5f);
        IHeatable first = sink(1200, 30);
        IHeatable second = sink(1200, 100);
        HeatNetHandler handler = handler(entry,
                route(first, 0.75f, entry, thin, thin, north),
                route(second, 0.5f, thin, east));

        assertEquals(100, handler.transferHeat(500, 900));
        verify(first).transferHeat(75, 900);
        verify(second).transferHeat(30, 900);
        assertEquals(400, entry.getRemainingTransferBudget());
        assertEquals(0, thin.getRemainingTransferBudget());
        assertEquals(160, north.getRemainingTransferBudget());
        assertEquals(140, east.getRemainingTransferBudget());
        assertEquals(900, handler.getTemperature());
        assertEquals(RecipeFailureCode.NONE, handler.getLastTransferFailure());

        assertEquals(0, handler.transferHeat(500, 1000));
        assertEquals(RecipeFailureCode.PIPE_THROTTLED, handler.getLastTransferFailure());
        assertEquals(900, handler.getTemperature());
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime() + 1);
        assertEquals(40, handler.transferHeat(40, 900));
        assertEquals(RecipeFailureCode.NONE, handler.getLastTransferFailure());
    }

    @Test
    void aSingleUnderratedSegmentBlocksTheWholePathBeforeOfferingHeat() {
        TestConductor entry = pipe(0, 1200, 500);
        TestConductor thin = pipe(1, 673, 100);
        TestConductor end = pipe(2, 473, 500);
        IHeatable target = sink(1200, 100);
        HeatNetHandler handler = handler(entry, route(target, 0.75f, entry, thin, end));

        assertEquals(0, handler.transferHeat(100, 674));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, handler.getLastTransferFailure());
        verify(target, never()).transferHeat(anyLong(), anyInt());
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, handler.getTemperature());
        assertEquals(500, entry.getRemainingTransferBudget());
        assertEquals(100, thin.getRemainingTransferBudget());
        assertEquals(500, end.getRemainingTransferBudget());
        assertEquals(673, handler.getLastTransferOverheatLimit());
        assertEquals(674, thin.getOverheatWarning().getSourceTemperature());
        assertFalse(end.getOverheatWarning().isActive(world.getTotalWorldTime()));
        assertFalse(entry.getOverheatWarning().isActive(world.getTotalWorldTime()));
    }

    @Test
    void aReceiverOverItsRatingCannotHeatTheNetworkOrSpendAnyBudget() {
        TestConductor entry = pipe(0, 1200, 100);
        TestConductor end = pipe(1, 1200, 100);
        IHeatable target = sink(673, 100);
        HeatNetHandler handler = handler(entry, route(target, 1.0f, end));

        assertEquals(0, handler.transferHeat(100, 873));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, handler.getLastTransferFailure());
        verify(target, never()).transferHeat(anyLong(), anyInt());
        assertEquals(HeatNet.AMBIENT_TEMPERATURE, handler.getTemperature());
        assertEquals(100, entry.getRemainingTransferBudget());
        assertEquals(100, end.getRemainingTransferBudget());
        assertEquals(100, handler.transferHeat(100, 673));
        assertEquals(RecipeFailureCode.NONE, handler.getLastTransferFailure());
        assertEquals(673, handler.getTemperature());
        assertEquals(0, handler.getLastTransferOverheatLimit());
        assertTrue(handler.getOverheatWarning().isActive(world.getTotalWorldTime()));
    }

    @Test
    void brokenOrBlockedBranchesLeaveTheFullBudgetForTheUsableRoute() {
        TestConductor entry = pipe(0, 1000, 100);
        TestConductor stale = pipe(1, 1000, 100);
        stale.invalidate();
        IHeatable skipped = sink(1000, 100);
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "test_heat_input"), GTValues.LV, false);
        HeatContainerHandler receiver = (HeatContainerHandler) hatch.getCapability(
                GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, null);
        world.getWorldInfo().setWorldTotalTime(15L);
        HeatNetHandler handler = handler(entry,
                route(skipped, 1.0f, entry, null, entry),
                route(skipped, 1.0f, entry, stale),
                route(receiver, 1.0f, entry),
                route(sink(1000, 100), 1.0f, entry));

        assertEquals(100, handler.transferHeat(100, 900));
        verify(skipped, never()).transferHeat(anyLong(), anyInt());
        assertEquals(0L, receiver.getHeatStored());
        assertEquals(673, handler.getLastTransferOverheatLimit());
        assertEquals(900, receiver.getOverheatWarning().getSourceTemperature());
        assertEquals(673, receiver.getOverheatWarning().getLimitTemperature());
        assertEquals(20L, receiver.transferHeat(20, 473));
        assertTrue(receiver.getOverheatWarning().isActive(54L));
        assertFalse(receiver.getOverheatWarning().isActive(55L));
        assertEquals(0, entry.getRemainingTransferBudget());
        assertEquals(RecipeFailureCode.NONE, handler.getLastTransferFailure());
    }

    @Test
    void anotherFaceCannotReuseUnsettledFlowInsideAReceiverCallback() {
        TestConductor entry = pipe(0, 1200, 100);
        IHeatable receiver = sink(1200, 100);
        HeatNetHandler first = handler(entry, route(receiver, 1.0f, entry));
        HeatNetHandler other = new HeatNetHandler(first.getNet(), entry, EnumFacing.NORTH);
        when(receiver.transferHeat(80L, 900)).thenAnswer(call -> {
            assertEquals(0, other.transferHeat(40, 900));
            return 80L;
        });

        assertEquals(80, first.transferHeat(80, 900));
        assertEquals(20, other.transferHeat(40, 900));
        assertEquals(0, entry.getRemainingTransferBudget());
        assertEquals(RecipeFailureCode.NONE, other.getLastTransferFailure());
    }

    private TestConductor pipe(int x, int limit, int flow, float... loss) {
        TestConductor pipe = new TestConductor(limit, flow, loss.length == 0 ? 0 : loss[0]);
        world.putTile(new BlockPos(x, 64, 0), pipe);
        return pipe;
    }

    private static IHeatable sink(int limit, long capacity) {
        IHeatable sink = mock(IHeatable.class);
        when(sink.canAcceptHeat()).thenReturn(true);
        when(sink.getMaxTemperature()).thenReturn(limit);
        when(sink.transferHeat(anyLong(), anyInt())).thenAnswer(call -> Math.min(capacity, call.<Long>getArgument(0)));
        return sink;
    }

    static HeatRoutePath route(IHeatable target, float efficiency, TileEntityHeatConductor... pipes) {
        return new HeatRoutePath(EnumFacing.EAST, pipes, pipes.length, efficiency, 100) {
            @Override
            public IHeatable getHandler() {
                return target;
            }
        };
    }

    static HeatNetHandler handler(TestConductor entry, HeatRoutePath... routes) {
        HeatNet net = new HeatNet(WorldHNet.getWorldHNet(entry.getWorld())) {
            @Override
            public List<HeatRoutePath> getNetData(BlockPos pos) {
                return Arrays.asList(routes);
            }
        };
        return new HeatNetHandler(net, entry, EnumFacing.WEST);
    }
}
