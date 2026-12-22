package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorGateTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload event = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(event);
        TaskScheduler.onWorldUnload(event);
    }

    @Test
    void pipeFaceReadsWorldPowerAndKeepsItsRemainingQuota() {
        placeHeatHatch(world, HUB.east(), WEST, false);
        HeatConductorTestSupport.TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        CoverHeatRegulator cover = attachRealRegulator(pipe.getCoverableImplementation(), WEST, 10);
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(0, inlet.transferHeat(10, 600));
        world.putState(HUB.west(), Blocks.REDSTONE_BLOCK.getDefaultState());
        pipe.getCoverableImplementation().updateInputRedstoneSignals();
        assertEquals(4, inlet.transferHeat(4, 600));
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertEquals(0, inlet.transferHeat(10, 600));
        world.putState(HUB.west(), Blocks.AIR.getDefaultState());
        pipe.getCoverableImplementation().updateInputRedstoneSignals();
        assertEquals(6, inlet.transferHeat(10, 600));
        assertEquals(10, cover.getLastPassedHu(0));
        assertFalse(pipe.supportsTicking());
    }

    @Test
    void closingAfterFirstBranchRejectsPrepaidRemainderOnSecondCommit() {
        MetaTileEntityHeatHatch emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        HeatContainerHandler source = container(emitter).enableSensibleHeat(4);
        source.setHeatStored(2048);
        HeatContainerHandler near = container(placeHeatHatch(world, HUB.north(), SOUTH, false));
        HeatContainerHandler far = container(placeHeatHatch(world, HUB.east(), WEST, false));
        placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_trip_regulator"),
                CoverHeatRegulator::new, ItemStack.EMPTY);
        CoverHeatRegulator cover = new CoverHeatRegulator(def, emitter, EAST) {
            @Override
            public void commitHeatOffer(long chargeHu, double passedHu, int sourceTempK, long worldTick) {
                super.commitHeatOffer(chargeHu, passedHu, sourceTempK, worldTick);
                setWorkingEnabled(false);
            }
        };
        cover.setMaxFluxHuPerTick(1);
        emitter.addCover(EAST, cover);
        source.update();
        HeatNet.settleWorld(world);
        assertFalse(cover.isPassAllowed());
        assertEquals(0.5, cover.getLastPassedHu(0));
        assertEquals(0.5, near.getSensibleHeatLedger().storedHu() + far.getSensibleHeatLedger().storedHu());
        assertEquals(2047.5, source.getSensibleHeatLedger().storedHu());
    }

    @Test
    void faceAwareEntryHonorsLegacyStorageOverrideOnlyWhileFrontGateIsOpen() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, HUB, WEST, false);
        LegacyStorage storage = new LegacyStorage(sink);
        CoverHeatRegulator cover = attachRealRegulator(sink, WEST, 10);
        assertEquals(0.5, storage.receiveHeat(1, 600, 673, WEST, true));
        assertEquals(0.5, storage.receiveHeat(1, 600, 673, WEST, false));
        assertEquals(2, storage.calls);
        assertEquals(0.5, cover.getLastPassedHu(0));
        assertEquals(9, cover.getRemainingQuota(0));
        cover.setWorkingEnabled(false);
        assertEquals(0, storage.receiveHeat(1, 600, 673, WEST, false));
        cover.setWorkingEnabled(true);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(0, storage.receiveHeat(1, 600, 673, WEST, true));
        assertEquals(0, storage.receiveHeat(1, 600, 673, WEST, false));
        assertEquals(2, storage.calls);
        cover.setRedstoneMode(RedstoneMode.IGNORE);
        assertEquals(0.5, storage.receiveHeat(1, 600, 673, WEST, false));
        assertEquals(3, storage.calls);
        assertEquals(1, cover.getLastPassedHu(0));
        assertEquals(9, cover.getRemainingQuota(0));
    }

    @Test
    void legacyCallsOnAnOrdinaryHatchShareQuotaWithExplicitFrontFace() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, HUB, WEST, false);
        HeatContainerHandler input = container(sink);
        CoverHeatRegulator cover = attachRealRegulator(sink, WEST, 5);
        assertEquals(3, input.receiveHeat(3, 600, 673, false));
        assertEquals(2, input.receiveHeat(8, 600, 673, WEST, true));
        assertEquals(2, input.receiveHeat(8, 600, 673, WEST, false));
        assertEquals(0, input.receiveHeat(1, 600, 673, false));
        assertEquals(5, input.getHeatStored());
        assertEquals(5, cover.getLastPassedHu(0));
        assertEquals(0, cover.getRemainingQuota(0));
    }

    @Test
    void explicitSideCannotBypassAClosedFrontOnlyHatch() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, HUB, WEST, false);
        HeatContainerHandler input = container(sink);
        CoverHeatRegulator cover = attachRealRegulator(sink, WEST, 5);
        cover.setWorkingEnabled(false);
        assertEquals(0, input.receiveHeat(1, 600, 673, EAST, true));
        assertEquals(0, input.receiveHeat(1, 600, 673, EAST, false));
        assertEquals(0, input.receiveHeat(1, 600, 673, null, false));
        assertEquals(0, input.getHeatStored());
        cover.setWorkingEnabled(true);
        assertEquals(1, input.receiveHeat(1, 600, 673, null, false));
    }

    @Test
    void replacingTheCoverOrAdvancingTheTickDiscardsFractionalCredit() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, HUB, WEST, false);
        HeatContainerHandler input = container(sink);
        CoverHeatRegulator first = attachRealRegulator(sink, WEST, 1);
        assertEquals(0.25, input.receiveHeat(0.25, 600, 673, WEST, false));
        sink.removeCover(WEST);
        CoverHeatRegulator second = attachRealRegulator(sink, WEST, 1);
        assertEquals(0.5, input.receiveHeat(0.5, 600, 673, WEST, false));
        assertEquals(0, second.getRemainingQuota(0));
        assertEquals(0.25, first.getLastPassedHu(0));
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(1, input.receiveHeat(2, 600, 673, WEST, true));
        assertEquals(1, input.receiveHeat(2, 600, 673, WEST, false));
        assertEquals(1, second.getLastPassedHu(1));
        assertEquals(1.75, input.getSensibleHeatLedger().storedHu());
    }

    private static final class LegacyStorage extends HeatContainerHandler {

        int calls;
        boolean prepaid;

        LegacyStorage(MetaTileEntityHeatHatch owner) {
            super(owner, 0, AMBIENT_TEMPERATURE, 0, 0);
        }

        @Override
        public boolean canAcceptHeat() {
            return true;
        }

        @Override
        public double receiveHeat(double offered, double sourceK, int limitK, boolean simulate) {
            calls++;
            if (!simulate) {
                HeatNetHandler.filter(getRegulator(WEST), prepaid ? 0 : 1, (int) sourceK, 0, false);
                prepaid = !prepaid;
            }
            return Math.min(0.5, offered);
        }
    }
}
