package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.heat.ThermalPriority;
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

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatNetPriorityFairnessTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private MetaTileEntityHeatHatch emitter;
    private HeatContainerHandler source;

    @BeforeEach
    void prepare() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        source = container(emitter).enableSensibleHeat(4);
        source.setHeatStored(2048);
    }

    @AfterEach
    void restore() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void distantAndAdjacentHatchesShareTheTrunkAcrossTicks() {
        HeatContainerHandler near = container(placeHeatHatch(world, HUB.north(), SOUTH, false));
        HeatContainerHandler far = container(placeHeatHatch(world, HUB.east(2), WEST, false));
        TestConductor trunk = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        TestConductor branch = placeConductor(world, HUB.east(), 100, WEST, EAST);
        for (int tick = 1; tick <= 5; tick++) {
            world.getWorldInfo().setWorldTotalTime(tick);
            source.update();
            assertEquals((tick - 1) * 50, near.getHeatStored());
            HeatNet.settleWorld(world);
            assertEquals(tick * 50, near.getHeatStored());
            assertEquals(tick * 50, far.getHeatStored());
            assertEquals(0, trunk.remainingTransferHu());
            assertEquals(50, branch.remainingTransferHu());
            assertEquals(2048, source.getHeatStored() + near.getHeatStored() + far.getHeatStored());
        }
    }

    @Test
    void changingTheBoilerPriorityTakesEffectWithoutRebuildingRoutes() {
        PriorityHatch boiler = new PriorityHatch();
        boiler.setFrontFacing(SOUTH);
        world.placeMte(HUB.north(), boiler);
        HeatContainerHandler far = container(placeHeatHatch(world, HUB.east(2), WEST, false));
        placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        placeConductor(world, HUB.east(), 100, WEST, EAST);
        HeatNet net = WorldHNet.getWorldHNet(world).getNetFromPos(HUB);
        List<HeatRoutePath> cached = net.getNetData(HUB);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(100, far.getHeatStored());
        assertEquals(0, container(boiler).getHeatStored());
        boiler.priority = ThermalPriority.ACTIVE_PROCESS;
        world.getWorldInfo().setWorldTotalTime(1);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(100, far.getHeatStored());
        assertEquals(100, container(boiler).getHeatStored());
        assertSame(cached, net.getNetData(HUB));
    }

    @Test
    void twoSourcesReserveOnePipeOnceBeforeEitherSourceIsDebited() {
        HeatContainerHandler second = container(placeHeatHatch(world, HUB.north(), SOUTH, true)).enableSensibleHeat(4);
        second.setHeatStored(2048);
        HeatContainerHandler sink = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        second.update();
        source.update();
        assertEquals(0, sink.getHeatStored());
        HeatNet.settleWorld(world);
        assertEquals(1998, second.getHeatStored());
        assertEquals(1998, source.getHeatStored());
        assertEquals(100, sink.getHeatStored());
        assertEquals(0, pipe.remainingTransferHu());
    }

    @Test
    void everyRegulatorChargesOnlyDeliveredFlowAndInternalConsumptionIsFree() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, HUB.east(), WEST, false);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        Regulator out = install(emitter, EAST, 50);
        Regulator inlet = install(pipe.getCoverableImplementation(), WEST, 40);
        Regulator outlet = install(pipe.getCoverableImplementation(), EAST, 30);
        Regulator in = install(hatch, WEST, 20);
        assertEquals(20, container(hatch).receiveHeat(100, 673, 673, true));
        assertEquals(0, in.spent);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(2028, source.getHeatStored());
        assertEquals(20, container(hatch).getHeatStored());
        assertEquals(80, pipe.remainingTransferHu());
        assertEquals(5, container(hatch).tryConsumeHeat(5, 293, false));
        for (Regulator cover : new Regulator[] { out, inlet, outlet, in }) assertEquals(20, cover.spent);
    }

    @Test
    void loadRefreshesStalePropertiesAndEachSegmentChargesOnlyItsOwnInput() {
        HeatContainerHandler sink = container(placeHeatHatch(world, HUB.east(2), WEST, false));
        TestConductor trunk = placeConductor(world, HUB, 100, WEST, EAST);
        TestConductor branch = placeConductor(world, HUB.east(), 80, WEST, EAST);
        HeatNet net = WorldHNet.getWorldHNet(world).getNetFromPos(HUB);
        net.getNetData(HUB);
        net.getNodeAt(HUB).data.setMaxTemperature(473).setHeatTransfer(1);
        trunk.getNodeData().setHeatLossPerBlock(0.25f);
        branch.getNodeData().setHeatLossPerBlock(0.5f);
        trunk.onLoad();
        branch.onLoad();
        assertEquals(trunk.getNodeData(), net.getNodeAt(HUB).data);
        assertEquals(branch.getNodeData(), net.getNodeAt(HUB.east()).data);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(1948, source.getHeatStored());
        assertEquals(0, trunk.remainingTransferHu());
        assertEquals(5, branch.remainingTransferHu());
        assertEquals(37.5, sink.getSensibleHeatLedger().storedHu());
    }

    private static HeatContainerHandler container(MetaTileEntityHeatHatch hatch) {
        return (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
    }

    static final class PriorityHatch extends MetaTileEntityHeatHatch {
        ThermalPriority priority = ThermalPriority.WASTE_HEAT;
        PriorityHatch() { super(new ResourceLocation("gregtech", "test_priority_hatch"), GTValues.LV, false); }
        @Override public ThermalPriority getThermalPriority() { return priority; }
    }

    static Regulator install(CoverHolder holder, EnumFacing side, long quota) {
        CoverDefinition definition = new CoverDefinition(new ResourceLocation("gregtech", "test_heat_regulator"),
                Regulator::new, ItemStack.EMPTY);
        Regulator cover = new Regulator(definition, holder, side);
        cover.quota = quota;
        cover.setWorkingEnabled(false);
        holder.addCover(side, cover);
        return cover;
    }

    static final class Regulator extends CoverShutter implements IHeatRegulatorCover {
        long quota;
        long spent;
        int limitK = 673;
        Regulator(CoverDefinition definition, CoverableView view, EnumFacing side) { super(definition, view, side); }
        @Override public int getMaxAllowedTargetTempK() { return limitK; }
        @Override
        public long filterHeatOffer(long offeredHu, int sourceTempK, long worldTick, boolean simulate) {
            long accepted = Math.min(quota - spent, offeredHu);
            if (!simulate) spent += accepted;
            return accepted;
        }
    }
}
