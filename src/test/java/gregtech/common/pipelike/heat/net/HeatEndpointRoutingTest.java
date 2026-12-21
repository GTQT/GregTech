package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverShutter;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatEndpointRoutingTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private HeatContainerHandler source;

    @BeforeEach
    void placeSource() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        source = container(placeHeatHatch(world, HUB.west(), EAST, true));
    }

    @AfterEach
    void restore() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void facingAnAlreadyOpenArmRestoresDeliveryAfterOnlyTheSourceWasCached() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, HUB.east(), EAST, false);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        source.setHeatStored(80L);
        source.setTemperature(473);
        source.update();
        HeatNet.settleWorld(world);
        List<HeatRoutePath> routes = net().getNetData(HUB);
        assertEquals(1, routes.size());
        assertSame(source, routes.get(0).getHandler());
        assertEquals(80L, source.getHeatStored());
        assertEquals(0L, container(sink).getHeatStored());

        sink.setFrontFacing(WEST);
        assertTrue(pipe.isConnected(EAST));
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(80L, container(sink).getHeatStored());
        assertEquals(312, container(sink).getTemperature());
        assertEquals(0L, container(sink).getUsableHeat(473));
        assertEquals(0L, source.getHeatStored());
    }

    @Test
    void rotatingAnotherSinkRefreshesANonEmptyWorkingBranch() {
        HeatContainerHandler first = container(placeHeatHatch(world, HUB.north(), SOUTH, false));
        MetaTileEntityHeatHatch second = placeHeatHatch(world, HUB.east(), EAST, false);
        TestConductor pipe = placeConductor(world, HUB, 1000, WEST, NORTH, EAST);
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        long firstLimit = first.getMaxInputHeatFlow();
        assertEquals(firstLimit, inlet.transferHeat(firstLimit, 473));
        assertEquals(firstLimit, first.getHeatStored());
        assertEquals(2, net().getNetData(HUB).size());
        assertEquals(0L, container(second).getHeatStored());

        second.setFrontFacing(WEST);
        assertEquals(40L, inlet.transferHeat(40L, 473));
        assertEquals(3, net().getNetData(HUB).size());
        assertEquals(firstLimit, first.getHeatStored());
        assertEquals(40L, container(second).getHeatStored());
        long remaining = pipe.getRemainingTransferBudget();
        assertEquals(0L, inlet.transferHeat(40L, 300));
        assertEquals(remaining, pipe.getRemainingTransferBudget());
    }

    @Test
    void redstoneKeepsRoutesAndRotationKeepsTheSpentTickBudget() {
        placeHeatHatch(world, HUB.north(), SOUTH, false);
        MetaTileEntityHeatHatch second = placeHeatHatch(world, HUB.east(), EAST, false);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(75L, inlet.transferHeat(75L, 473));
        List<HeatRoutePath> cached = net().getNetData(HUB);
        for (int signal = 0; signal < 16; signal++) {
            second.setOutputRedstoneSignal(WEST, signal);
            assertSame(cached, net().getNetData(HUB));
        }
        second.setFrontFacing(EAST);
        assertSame(cached, net().getNetData(HUB));
        second.setFrontFacing(WEST);
        assertEquals(3, net().getNetData(HUB).size());
        assertEquals(25L, pipe.getRemainingTransferBudget());
        assertEquals(25L, inlet.transferHeat(100L, 473));
        assertEquals(0L, pipe.getRemainingTransferBudget());
    }

    @Test
    void shutterOnTheEndpointSideBlocksThenRestoresTheCachedRoute() {
        HeatContainerHandler sink = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(2, net().getNetData(HUB).size());
        CoverShutter shutter = installShutter(pipe.getCoverableImplementation(), EAST);
        assertEquals(1, net().getNetData(HUB).size());
        assertEquals(0L, inlet.transferHeat(40L, 473));
        assertTrue(pipe.isConnected(EAST));
        shutter.setWorkingEnabled(false);
        assertEquals(40L, inlet.transferHeat(40L, 473));
        assertEquals(40L, sink.getHeatStored());
    }

    @Test
    void eitherEndOfAnInternalLinkCanBlockAndReopenThePath() {
        HeatContainerHandler sink = container(placeHeatHatch(world, HUB.east(2), WEST, false));
        TestConductor left = placeConductor(world, HUB, 100, WEST, EAST);
        TestConductor right = placeConductor(world, HUB.east(), 100, WEST, EAST);
        IHeatable inlet = left.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(2, net().getNetData(HUB).size());
        CoverShutter near = installShutter(left.getCoverableImplementation(), EAST);
        assertEquals(0L, inlet.transferHeat(40L, 473));
        near.setWorkingEnabled(false);
        assertEquals(40L, inlet.transferHeat(40L, 473));
        CoverShutter far = installShutter(right.getCoverableImplementation(), WEST);
        assertEquals(0L, inlet.transferHeat(40L, 473));
        far.setWorkingEnabled(false);
        assertEquals(40L, inlet.transferHeat(40L, 473));
        assertEquals(80L, sink.getHeatStored());
    }

    @Test
    void machineCoverAttachmentToggleAndRemovalRefreshTheAdjacentPipe() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, HUB.east(), WEST, false);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        assertEquals(2, net().getNetData(HUB).size());
        CoverShutter shutter = installShutter(hatch, WEST);
        assertEquals(1, net().getNetData(HUB).size());
        shutter.setWorkingEnabled(false);
        assertEquals(2, net().getNetData(HUB).size());
        shutter.setWorkingEnabled(true);
        assertEquals(1, net().getNetData(HUB).size());
        hatch.removeCover(WEST);
        assertTrue(pipe.isConnected(EAST));
        assertEquals(2, net().getNetData(HUB).size());
    }

    private HeatNet net() {
        return WorldHNet.getWorldHNet(world).getNetFromPos(HUB);
    }

    private static HeatContainerHandler container(MetaTileEntityHeatHatch hatch) {
        return (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
    }

    private static CoverShutter installShutter(CoverHolder holder, EnumFacing side) {
        CoverDefinition definition = new CoverDefinition(new ResourceLocation("gregtech", "heat_route_shutter"),
                CoverShutter::new, ItemStack.EMPTY);
        CoverShutter shutter = new CoverShutter(definition, holder, side);
        holder.addCover(side, shutter);
        return shutter;
    }
}
