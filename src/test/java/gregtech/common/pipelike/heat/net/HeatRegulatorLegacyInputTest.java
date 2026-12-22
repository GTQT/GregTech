package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.util.TaskScheduler;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorLegacyInputTest {

    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private MetaTileEntityHeatHatch hatch;
    private HeatContainerHandler input;

    @BeforeEach
    void setUp() {
        hatch = placeHeatHatch(world, new BlockPos(8, 64, 8), SOUTH, false);
        input = container(hatch);
        input.setSideInputCondition(side -> side == NORTH || side == EAST);
    }

    @AfterEach
    void tearDown() {
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void unsidedCallsStayUsableWhenOnlyNonFrontPortsAcceptHeat() {
        IHeatable legacy = input;
        assertTrue(input.canAcceptHeat());
        assertFalse(input.canAcceptHeat(SOUTH));
        assertEquals(0, input.receiveHeat(10, 600, 673, SOUTH, true));
        assertEquals(0, input.receiveHeat(10, 600, 673, SOUTH, false));
        assertEquals(2, input.receiveHeat(2, 600, 673, true));
        assertEquals(0, input.getHeatStored());
        assertEquals(2, input.receiveHeat(2, 600, 673, false));
        assertEquals(3, input.receiveHeat(3, 600, 673, null, false));
        assertEquals(4, legacy.transferHeat(4, 600));
        assertEquals(5, input.receiveHeat(5, 600, 673, NORTH, false));
        assertEquals(14, input.getHeatStored());
    }

    @Test
    void unsidedCallsStillShareTheFrontCoverAndItsFractionalCredit() {
        CoverHeatRegulator cover = attachRealRegulator(hatch, SOUTH, 3);
        assertEquals(0.25, input.receiveHeat(0.25, 600, 673, false));
        cover.setWorkingEnabled(false);
        assertEquals(0, input.receiveHeat(0.75, 600, 673, null, false));
        assertEquals(0, input.transferHeat(2, 600));
        cover.setWorkingEnabled(true);
        assertEquals(0.75, input.receiveHeat(0.75, 600, 673, null, false));
        assertEquals(2, input.transferHeat(8, 600));
        assertEquals(0, input.receiveHeat(1, 600, 673, false));
        assertEquals(1, input.receiveHeat(1, 600, 673, EAST, false));
        assertEquals(3, cover.getLastPassedHu(0));
        assertEquals(4, input.getHeatStored());
    }
}
