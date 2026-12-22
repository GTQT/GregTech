package gregtech.common.covers;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IHeatable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatRoutePath;
import gregtech.common.pipelike.heat.net.WorldHNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class CoverHeatRegulatorTest {

    private static final CoverDefinition DEFINITION = new CoverDefinition(
            new ResourceLocation("gregtech", "heat.regulator"), CoverHeatRegulator::new, ItemStack.EMPTY);

    @Test
    void simulationNeverConsumesQuotaWhileSameTickCommitsShareBudgetAndResetNextTick() {
        CoverableView host = mock(CoverableView.class);
        CoverHeatRegulator cover = new CoverHeatRegulator(DEFINITION, host, EnumFacing.NORTH);
        cover.setMaxFluxHuPerTick(120L);
        cover.setMaxAllowedTargetTempK(900);

        assertEquals(120L, cover.filterHeatOffer(200L, 673, 10L, true));
        assertEquals(120L, cover.getRemainingQuota(10L));
        assertEquals(0.0, cover.getLastPassedHu(10L));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(10L));
        assertEquals(80L, cover.filterHeatOffer(80L, 673, 10L, false));
        assertEquals(40L, cover.filterHeatOffer(80L, 673, 10L, true));
        assertEquals(80.0, cover.getLastPassedHu(10L));
        assertEquals(ThermalStatus.PASSING, cover.getThermalStatus(10L));
        assertEquals(40L, cover.filterHeatOffer(80L, 673, 10L, false));
        assertEquals(ThermalStatus.FLUX_CAPPED, cover.getThermalStatus(10L));
        assertEquals(0L, cover.filterHeatOffer(10L, 673, 10L, false));

        assertEquals(0.0, cover.getLastPassedHu(9L));
        assertEquals(120.0, cover.getLastPassedHu(10L));
        assertEquals(120.0, cover.getLastPassedHu(11L));
        assertEquals(120L, cover.getRemainingQuota(11L));
        assertEquals(100L, cover.filterHeatOffer(100L, 673, 11L, false));
        assertEquals(20L, cover.getRemainingQuota(11L));
        assertEquals(0L, cover.filterHeatOffer(50L, 292, 11L, false));
        assertEquals(100.0, cover.getLastPassedHu(12L));
        assertEquals(0.0, cover.getLastPassedHu(13L));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(13L));
    }

    @Test
    void attachesOnlyToHeatCapableFacesOnHatchesAndConductorsWithoutPromotingPipeToTicking() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos pipePos = new BlockPos(0, 64, 0);
        TestConductor pipe = HeatConductorTestSupport.placeConductor(world, pipePos, 100, EnumFacing.EAST);
        MetaTileEntityHeatHatch hatch = HeatConductorTestSupport.placeHeatHatch(
                world, pipePos.east(), EnumFacing.WEST, false);

        CoverHeatRegulator pipeCover = new CoverHeatRegulator(
                DEFINITION, pipe.getCoverableImplementation(), EnumFacing.EAST);
        assertTrue(pipeCover.canAttach(pipe.getCoverableImplementation(), EnumFacing.EAST));
        assertTrue(pipeCover.canAttach(pipe.getCoverableImplementation(), EnumFacing.UP));
        pipe.getCoverableImplementation().addCover(EnumFacing.EAST, pipeCover);
        assertFalse(pipe.supportsTicking());
        assertSame(pipeCover, pipe.getCoverableImplementation().getCoverAtSide(EnumFacing.EAST));

        CoverHeatRegulator hatchCover = new CoverHeatRegulator(DEFINITION, hatch, EnumFacing.WEST);
        assertTrue(hatchCover.canAttach(hatch, EnumFacing.WEST));
        assertFalse(hatchCover.canAttach(hatch, EnumFacing.EAST));
    }

    @Test
    void setpointAndEnableChangesPreservePipePassThroughAndCachedRouteList() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = p0.east();
        TestConductor sourcePipe = HeatConductorTestSupport.placeConductor(world, p0, 100, EnumFacing.EAST);
        TestConductor targetPipe = HeatConductorTestSupport.placeConductor(
                world, p1, 100, EnumFacing.WEST, EnumFacing.EAST);
        HeatConductorTestSupport.placeHeatHatch(world, p1.east(), EnumFacing.WEST, false);
        CoverHeatRegulator cover = new CoverHeatRegulator(
                DEFINITION, targetPipe.getCoverableImplementation(), EnumFacing.EAST);
        targetPipe.getCoverableImplementation().addCover(EnumFacing.EAST, cover);
        HeatNet net = WorldHNet.getWorldHNet(world).getNetFromPos(p0);
        List<HeatRoutePath> cachedBefore = net.getNetData(p0);
        assertEquals(1, cachedBefore.size());

        cover.setMaxFluxHuPerTick(0L);
        cover.setMaxAllowedTargetTempK(500);
        cover.setWorkingEnabled(false);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        cover.onRedstoneInputSignalChange(15);
        cover.setRedstoneMode(RedstoneMode.LOW);
        cover.onRedstoneInputSignalChange(0);
        assertFalse(targetPipe.supportsTicking());
        assertTrue(cover.canPipePassThrough());
        assertEquals(0L, cover.filterHeatOffer(100L, 673, 1L, false));
        assertSame(cachedBefore, net.getNetData(p0));
        assertSame(sourcePipe, net.getNetData(p0).get(0).getPath()[0]);
    }

    @Test
    void preservesModeAndIndependentSetpointsAcrossNbtAndInitialSync() {
        CoverableView host = mock(CoverableView.class);
        CoverHeatRegulator cover = new CoverHeatRegulator(DEFINITION, host, EnumFacing.NORTH);
        cover.setMaxFluxHuPerTick(250L);
        cover.setMaxAllowedTargetTempK(750);
        cover.setWorkingEnabled(false);
        cover.setRedstoneMode(RedstoneMode.LOW);
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertTrue(tag.hasKey("RedstoneMode"));
        CoverHeatRegulator fromNbt = new CoverHeatRegulator(DEFINITION, host, EnumFacing.NORTH);
        fromNbt.readFromNBT(tag);
        assertSettings(fromNbt);

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            fromNbt.writeInitialSyncData(buf);
            CoverHeatRegulator fromSync = new CoverHeatRegulator(DEFINITION, host, EnumFacing.NORTH);
            fromSync.readInitialSyncData(buf);
            assertSettings(fromSync);
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    private static void assertSettings(CoverHeatRegulator cover) {
        assertFalse(cover.isWorkingEnabled());
        assertEquals(250L, cover.getMaxFluxHuPerTick());
        assertEquals(750, cover.getMaxAllowedTargetTempK());
        assertEquals(RedstoneMode.LOW, cover.getRedstoneMode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void clampsSetpointsWithoutSpoofingUnderlyingCapability() {
        Capability<IControllable> prevCtrl = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        try {
            Capability<IControllable> ctrlCap = mock(Capability.class, CALLS_REAL_METHODS);
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = ctrlCap;
            MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                    new ResourceLocation("gregtech", "test_reg_hatch"), GTValues.LV, false);
            CoverHeatRegulator cover = new CoverHeatRegulator(DEFINITION, hatch, hatch.getFrontFacing());
            cover.setMaxFluxHuPerTick(-50L);
            cover.setMaxAllowedTargetTempK(100);
            assertEquals(0L, cover.getMaxFluxHuPerTick());
            assertEquals(293, cover.getMaxAllowedTargetTempK());

            IHeatable raw = mock(IHeatable.class);
            assertSame(raw, cover.getCapability(mock(Capability.class), raw));
            assertSame(cover, cover.getCapability(ctrlCap, null));
        } finally {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrl;
        }
    }
}
