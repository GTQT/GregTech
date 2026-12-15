package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityNetworkSwitch;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityOpticalRepeater;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityQuantumComputer;
import gregtech.common.wireless.WirelessComputationSavedData;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.ComputationGraphTestSupport;
import gregtech.testutil.ComputationGraphTestSupport.TestCloudHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CloudComputationGraphAndLifecycleTest {

    private static final UUID OWNER = new UUID(0L, 603L);
    private static final BlockPos POS = new BlockPos(4, 64, 4);

    private LongDistanceTestWorld overworld;
    private WirelessComputationServiceImpl service;

    @BeforeEach
    void setUp() {
        overworld = new LongDistanceTestWorld(false);
        overworld.getWorldInfo().setWorldTotalTime(20L);
        service = new WirelessComputationServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
    }

    @AfterEach
    void tearDown() {
        WirelessTeamResolver.removeOverride(OWNER);
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessComputationSavedData.clearInstance();
    }

    @ParameterizedTest
    @CsvSource({ "256,256", "128,128" })
    void scenarioADualDownlinksShareLuvUplinkWithoutSimDoubleCount(int hpcaCwut, int expected) {
        MetaTileEntityHPCA hpca = ComputationGraphTestSupport.hpca(hpcaCwut, false);
        cloud(POS, GTValues.LuV, true, hpca, 0, 1).update();
        TestCloudHatch d1 = cloud(POS.east(), GTValues.IV, false, null, 0, 1);
        TestCloudHatch d2 = cloud(POS.west(), GTValues.IV, false, null, 0, 2);
        MetaTileEntityNetworkSwitch sw = ComputationGraphTestSupport.netSwitch(Arrays.asList(d1, d2));

        assertEquals(expected, sw.requestCWUt(512, true));
        assertEquals(expected, sw.requestCWUt(512, true));
        assertEquals(expected, sw.requestCWUt(512, false));
        assertEquals(0, sw.requestCWUt(512, true));
    }

    @ParameterizedTest
    @CsvSource({ "256,256", "128,128" })
    void scenarioBDualUplinksOnSwitchAndRepeaterShareHpcaBudget(int hpcaCwut, int expected) {
        MetaTileEntityNetworkSwitch sw = ComputationGraphTestSupport.netSwitch(Collections.singletonList(
                ComputationGraphTestSupport.opticalRx(ComputationGraphTestSupport.hpca(hpcaCwut, true), 1)));
        cloud(POS, GTValues.IV, true, sw, 0, 1).update();
        cloud(POS.east(), GTValues.IV, true, sw, 0, 2).update();
        TestCloudHatch luvDown = cloud(POS.south(), GTValues.LuV, false, null, 0, 3);
        assertEquals(expected, luvDown.requestCWUt(256, true));
        assertEquals(expected, luvDown.requestCWUt(256, true));
        assertEquals(expected, luvDown.requestCWUt(256, false));
        assertEquals(0, luvDown.requestCWUt(256, true));

        int ch1 = service.createChannel(OWNER, "Rep");
        MetaTileEntityOpticalRepeater rep = ComputationGraphTestSupport.repeater(Collections.singletonList(
                ComputationGraphTestSupport.opticalRx(ComputationGraphTestSupport.hpca(hpcaCwut, true), 4)));
        assertEquals(expected, rep.requestCWUt(256, true));
        cloud(POS.north(), GTValues.IV, true, rep, ch1, 5).update();
        cloud(POS.west(), GTValues.IV, true, rep, ch1, 6).update();
        TestCloudHatch repDown = cloud(POS.up(), GTValues.LuV, false, null, ch1, 7);
        assertEquals(expected, repDown.requestCWUt(256, true));
        assertEquals(expected, repDown.requestCWUt(256, false));
    }

    @Test
    void quantumComputerSimBudgetMatchesCommitAcrossDualDownlinks() {
        MetaTileEntityQuantumComputer qc = ComputationGraphTestSupport.quantumComputer(128);
        cloud(POS, GTValues.LuV, true, qc, 0, 1).update();
        MetaTileEntityNetworkSwitch sw = ComputationGraphTestSupport.netSwitch(Arrays.asList(
                cloud(POS.east(), GTValues.IV, false, null, 0, 1),
                cloud(POS.west(), GTValues.IV, false, null, 0, 2)));

        assertEquals(128, sw.requestCWUt(256, true));
        assertEquals(128, sw.requestCWUt(256, true));
        assertEquals(128, sw.requestCWUt(256, false));
        assertEquals(0, sw.requestCWUt(256, true));
    }

    @ParameterizedTest
    @CsvSource({ "1,2", "2,1" })
    void mixedOpticalReceiverAndCloudDownlinkMatchInBothOrders(int rxHash, int downHash) {
        cloud(POS, GTValues.IV, true, ComputationGraphTestSupport.hpca(256, true), 0, 1).update();
        cloud(POS.east(), GTValues.IV, true, ComputationGraphTestSupport.hpca(256, true), 0, 2).update();
        TestCloudHatch down = cloud(POS.south(), GTValues.IV, false, null, 0, downHash);
        IOpticalComputationHatch rx = ComputationGraphTestSupport.opticalRx(down, rxHash);
        List<IOpticalComputationHatch> ordered = rxHash < downHash ? Arrays.asList(rx, down) : Arrays.asList(down, rx);
        MetaTileEntityNetworkSwitch sw = ComputationGraphTestSupport.netSwitch(ordered);

        assertEquals(128, sw.requestCWUt(256, true));
        assertEquals(128, sw.requestCWUt(256, true));
        assertEquals(128, sw.requestCWUt(256, false));
        assertEquals(0, sw.requestCWUt(256, true));
    }

    @Test
    void passthroughForwardsSeenAndBreaksMixedLoopWhileKeepingHealthyBranch() {
        TestCloudHatch loopDown = cloud(POS.south(), GTValues.IV, false, null, 0, 1);
        MetaTileEntityPassthroughHatchComputation pass = new TestPassthrough(loopDown);
        MetaTileEntityNetworkSwitch pureLoop = ComputationGraphTestSupport.netSwitch(Collections.singletonList(pass));
        cloud(POS, GTValues.IV, true, pureLoop, 0, 2).update();
        assertEquals(0, loopDown.requestCWUt(128, true));
        assertEquals(0, loopDown.requestCWUt(128, false));
        assertEquals(128, pass.getMaxCWUt(new ArrayList<>()));

        int ch1 = service.createChannel(OWNER, "Mixed");
        TestCloudHatch mixedDown = cloud(POS.north(), GTValues.IV, false, null, ch1, 3);
        MetaTileEntityNetworkSwitch mixed = ComputationGraphTestSupport.netSwitch(Arrays.asList(
                new TestPassthrough(mixedDown),
                ComputationGraphTestSupport.opticalRx(ComputationGraphTestSupport.hpca(128, true), 4)));
        cloud(POS.east(), GTValues.IV, true, mixed, ch1, 5).update();
        assertEquals(128, mixedDown.requestCWUt(256, true));
        assertEquals(128, mixedDown.requestCWUt(256, false));
    }

    @Test
    void unloadedChunkUplinkRejectsStaleGuiChannelSwitch() {
        int ch1 = service.createChannel(OWNER, "Aux");
        TestCloudHatch up = new TestCloudHatch(OWNER, GTValues.IV, true,
                ComputationGraphTestSupport.hpca(256, false), 0, 1);
        LongDistanceTestWorld.Holder holder = overworld.placeMte(POS, up, true);
        up.update();
        assertEquals(1, service.getView(OWNER, 0).getNodeCount());

        Chunk chunk = overworld.chunkAt(POS, true);
        chunk.unloadQueued = true;
        chunk.onUnload();
        holder.onChunkUnload();
        assertTrue(up.isValid());
        assertEquals(0, service.getView(OWNER, 0).getNodeCount());

        up.setChannelId(ch1);
        up.update();
        assertEquals(0, up.getChannelId());
        assertEquals(0, service.getView(OWNER, 0).getNodeCount());
        assertEquals(0, service.getView(OWNER, ch1).getNodeCount());
    }

    private TestCloudHatch cloud(BlockPos pos, int tier, boolean up, MultiblockControllerBase ctrl, int ch, int hash) {
        TestCloudHatch h = new TestCloudHatch(OWNER, tier, up, ctrl, ch, hash);
        overworld.placeMte(pos, h, true);
        return h;
    }

    private static final class TestPassthrough extends MetaTileEntityPassthroughHatchComputation {
        private final IOpticalComputationProvider in;
        TestPassthrough(IOpticalComputationProvider in) {
            super(new ResourceLocation("gregtech", "test_pt"), GTValues.IV);
            this.in = in;
        }
        @Override IOpticalComputationProvider getOpticalNetProvider() { return in; }
    }
}
