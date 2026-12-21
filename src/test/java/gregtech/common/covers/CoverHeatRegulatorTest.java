package gregtech.common.covers;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IHeatable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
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
        assertEquals(80L, cover.filterHeatOffer(80L, 673, 10L, false));
        assertEquals(40L, cover.filterHeatOffer(80L, 673, 10L, true));
        assertEquals(40L, cover.filterHeatOffer(80L, 673, 10L, false));
        assertEquals(0L, cover.filterHeatOffer(10L, 673, 10L, false));

        assertEquals(120L, cover.getRemainingQuota(11L));
        assertEquals(100L, cover.filterHeatOffer(100L, 673, 11L, false));
        assertEquals(20L, cover.getRemainingQuota(11L));
        assertEquals(0L, cover.filterHeatOffer(50L, 292, 11L, false));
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
        BlockPos p1 = new BlockPos(1, 64, 0);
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
        assertTrue(cover.canPipePassThrough());
        assertEquals(0L, cover.filterHeatOffer(100L, 673, 1L, false));
        assertSame(cachedBefore, net.getNetData(p0));
        assertSame(sourcePipe, net.getNetData(p0).get(0).getPath()[0]);
    }

    @Test
    @SuppressWarnings("unchecked")
    void persistsClampedSetpointsAcrossNbtAndInitialSyncWithoutSpoofingUnderlyingCapability() {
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

            cover.setMaxFluxHuPerTick(250L);
            cover.setMaxAllowedTargetTempK(750);
            cover.setWorkingEnabled(false);

            NBTTagCompound tag = new NBTTagCompound();
            cover.writeToNBT(tag);
            CoverHeatRegulator fromNbt = new CoverHeatRegulator(DEFINITION, hatch, hatch.getFrontFacing());
            fromNbt.readFromNBT(tag);
            assertFalse(fromNbt.isWorkingEnabled());
            assertEquals(250L, fromNbt.getMaxFluxHuPerTick());
            assertEquals(750, fromNbt.getMaxAllowedTargetTempK());

            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            cover.writeInitialSyncData(buf);
            CoverHeatRegulator fromSync = new CoverHeatRegulator(DEFINITION, hatch, hatch.getFrontFacing());
            fromSync.readInitialSyncData(buf);
            assertFalse(fromSync.isWorkingEnabled());
            assertEquals(250L, fromSync.getMaxFluxHuPerTick());
            assertEquals(750, fromSync.getMaxAllowedTargetTempK());

            IHeatable raw = mock(IHeatable.class);
            assertSame(raw, cover.getCapability( mock(Capability.class), raw));
            assertSame(cover, cover.getCapability(ctrlCap, null));
        } finally {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrl;
        }
    }
}
