package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.HeatNetPriorityFairnessTest.PriorityHatch;
import gregtech.common.pipelike.heat.net.HeatNetPriorityFairnessTest.Regulator;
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

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.common.pipelike.heat.net.HeatNetPriorityFairnessTest.install;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorBoundaryTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private MetaTileEntityHeatHatch emitter;
    private HeatContainerHandler source;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        source = container(emitter).enableSensibleHeat(4);
        source.setHeatStored(2048);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload event = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(event);
        TaskScheduler.onWorldUnload(event);
    }

    @Test
    void setpointCannotHideAnOverheatedInletOrChargeItsQuota() {
        HeatContainerHandler input = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        pipe.getNodeData().setMaxTemperature(573);
        CoverHeatRegulator cover = attachRealRegulator(emitter, EAST, 100);
        cover.setMaxAllowedTargetTempK(473);
        settleTick(0L);
        HeatNetHandler inlet = (HeatNetHandler) pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, inlet.getLastTransferFailure());
        assertEquals(673, pipe.getOverheatWarning().getSourceTemperature());
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, cover.getThermalStatus(0));
        assertEquals(100, cover.getRemainingQuota(0));
        assertEquals(0, input.getHeatStored());
        assertEquals(2048, source.getHeatStored());
        assertEquals(100, pipe.remainingTransferHu());
    }

    @Test
    void receiverRatingPrecedesDirectSourceAndReceiverSetpoints() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, HUB, WEST, false);
        HeatContainerHandler input = container(hatch);
        input.setMaxTemperature(573);
        CoverHeatRegulator cover = attachRealRegulator(hatch, WEST, 100);
        cover.setMaxAllowedTargetTempK(373);
        settleTick(0L);
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, input.getLastThermalFailure());
        assertEquals(673, input.getLastOverheatAttemptTemperature());
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, cover.getThermalStatus(0));
        assertEquals(100, cover.getRemainingQuota(0));
        assertEquals(0, input.getHeatStored());
        assertEquals(2048, source.getHeatStored());
    }

    @Test
    void internalPipeFacesLimitTheirLocalFlowAndFinalTemperature() {
        HeatContainerHandler input = container(placeHeatHatch(world, HUB.east(2), WEST, false));
        TestConductor trunk = placeConductor(world, HUB, 100, WEST, EAST);
        TestConductor branch = placeConductor(world, HUB.east(), 100, WEST, EAST);
        trunk.getNodeData().setHeatLossPerBlock(0.25f);
        Regulator out = install(trunk.getCoverableImplementation(), EAST, 40);
        Regulator in = install(branch.getCoverableImplementation(), WEST, 36);
        in.limitK = 473;
        SensibleHeatLedger ledger = input.getSensibleHeatLedger();
        double ceiling = SensibleHeatLedger.maximumHu(ledger.spec(), 473);
        input.changeHeatExact(ceiling - 30);
        settleTick(0L);
        assertEquals(2008, source.getHeatStored());
        assertEquals(30, out.spent);
        assertEquals(30, in.spent);
        assertEquals(ceiling, ledger.storedHu());
        assertTrue(ledger.temperatureK() <= 473);
        assertEquals(60, trunk.remainingTransferHu());
        assertEquals(70, branch.remainingTransferHu());
    }

    @Test
    void aSingleHuQuotaCanFeedTwoFractionalBranchesInOneTick() {
        HeatContainerHandler near = container(placeHeatHatch(world, HUB.north(), SOUTH, false));
        HeatContainerHandler far = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        Regulator cover = install(emitter, EAST, 1);
        settleTick(0L);
        assertEquals(0.5, near.getSensibleHeatLedger().storedHu());
        assertEquals(0.5, far.getSensibleHeatLedger().storedHu());
        assertEquals(2047, source.getHeatStored());
        assertEquals(1, cover.spent);
        assertEquals(99, pipe.remainingTransferHu());
    }

    @Test
    void multiSourceManifoldSharesFaceFourRegulatorQuotaAndTempCapWithoutStrandingSpillover() {
        HeatContainerHandler second = container(placeHeatHatch(world, HUB.south(), NORTH, true)).enableSensibleHeat(4);
        second.setHeatStored(2048);
        attachRealRegulator(emitter, EAST, 40L);
        attachRealRegulator(second.getMetaTileEntity(), NORTH, 40L);
        PriorityHatch active = placeSink(HUB.north(), SOUTH, ThermalPriority.ACTIVE_PROCESS);
        PriorityHatch boiler = placeSink(HUB.east(), EAST, ThermalPriority.WASTE_HEAT);
        placeConductor(world, HUB, 200, WEST, SOUTH, NORTH, EAST);
        CoverHeatRegulator reg = attachRealRegulator(active, SOUTH, 30L);
        settleTick(1L, second);
        assertEquals(2033L, source.getHeatStored());
        assertEquals(2033L, second.getHeatStored());
        assertEquals(30L, container(active).getHeatStored());
        boiler.setFrontFacing(WEST);
        settleTick(2L, second);
        assertEquals(60L, container(active).getHeatStored());
        assertEquals(50L, container(boiler).getHeatStored());
        assertEquals(1993L, source.getHeatStored());
        assertEquals(1993L, second.getHeatStored());

        reg.setMaxFluxHuPerTick(400L);
        reg.setMaxAllowedTargetTempK(473);
        SensibleHeatLedger activeLedger = container(active).getSensibleHeatLedger();
        double ceiling = SensibleHeatLedger.maximumHu(activeLedger.spec(), 473);
        container(active).changeHeatExact((ceiling - 30.0) - activeLedger.storedHu());
        settleTick(3L, second);
        assertEquals(ceiling, activeLedger.storedHu(), 1e-9);
        assertEquals(100.0, container(boiler).getSensibleHeatLedger().storedHu(), 1e-9);
    }

    private void settleTick(long tick, HeatContainerHandler... others) {
        world.getWorldInfo().setWorldTotalTime(tick);
        source.update();
        for (HeatContainerHandler other : others) other.update();
        HeatNet.settleWorld(world);
    }

    private PriorityHatch placeSink(BlockPos pos, EnumFacing facing, ThermalPriority priority) {
        PriorityHatch sink = new PriorityHatch();
        sink.priority = priority;
        sink.setFrontFacing(facing);
        world.placeMte(pos, sink);
        return sink;
    }

    static CoverHeatRegulator attachRealRegulator(CoverHolder holder, EnumFacing side, long fluxHuPerTick) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_real_reg"),
                CoverHeatRegulator::new, ItemStack.EMPTY);
        CoverHeatRegulator reg = new CoverHeatRegulator(def, holder, side);
        reg.setMaxFluxHuPerTick(fluxHuPerTick);
        holder.addCover(side, reg);
        return reg;
    }

    static HeatContainerHandler container(MetaTileEntityHeatHatch hatch) {
        return (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
    }
}
