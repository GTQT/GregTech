package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityOpticalRepeater;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityQuantumComputer;
import gregtech.common.pipelike.optical.net.OpticalNetHandler;
import gregtech.common.pipelike.optical.net.OpticalPipeNet;
import gregtech.common.pipelike.optical.net.OpticalRoutePath;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.common.wireless.ComputationTickBudget;
import gregtech.common.wireless.WirelessComputationSavedData;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.ComputationGraphTestSupport;
import gregtech.testutil.ComputationGraphTestSupport.TestCloudHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class OpticalCableAndHatchBudgetTest {

    private static final UUID OWNER = new UUID(0L, 604L);
    private static final BlockPos POS = new BlockPos(8, 64, 8);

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
    @CsvSource({ "128,6,128", "256,5,128", "256,6,256" })
    void opticalCableAndHatchCapDualUplinksAcrossRepeater(int cableMax, int rxTier, int expected) {
        MetaTileEntityHPCA hpca = ComputationGraphTestSupport.hpca(512, true);
        TestOpticalHatch tx = new TestOpticalHatch(GTValues.LuV, true, hpca, null);
        OpticalNetHandler cable = cable(cableMax, tx);
        TestOpticalHatch rx = new TestOpticalHatch(rxTier, false, hpca, cable);
        MetaTileEntityOpticalRepeater rep = ComputationGraphTestSupport.repeater(Collections.singletonList(rx));
        cloud(POS, GTValues.IV, true, rep, 1).update();
        cloud(POS.east(), GTValues.IV, true, rep, 2).update();
        TestCloudHatch down = cloud(POS.south(), GTValues.LuV, false, null, 3);

        assertEquals(expected, down.requestCWUt(256, true));
        assertEquals(expected, down.requestCWUt(256, true));
        assertEquals(expected, down.requestCWUt(256, false));
        assertEquals(512 - expected, hpca.requestCWUt(512, true));

        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(expected, down.requestCWUt(256, false));
        assertEquals(512 - 2 * expected, hpca.requestCWUt(512, true));
    }

    @Test
    void opticalHatchesCapBeforeForwardingWithoutWastingHpca() {
        MetaTileEntityHPCA hpcaA = ComputationGraphTestSupport.hpca(512, true);
        OpticalNetHandler cableA = cable(256, new TestOpticalHatch(GTValues.LuV, true, hpcaA, null));
        TestOpticalHatch rxIv = new TestOpticalHatch(GTValues.IV, false, hpcaA, cableA);
        assertEquals(128, rxIv.requestCWUt(256, false));
        assertEquals(384, hpcaA.requestCWUt(512, true));

        MetaTileEntityHPCA hpcaB = ComputationGraphTestSupport.hpca(512, true);
        OpticalNetHandler cableB = cable(256, new TestOpticalHatch(GTValues.IV, true, hpcaB, null));
        TestOpticalHatch rxLuv = new TestOpticalHatch(GTValues.LuV, false, hpcaB, cableB);
        assertEquals(128, rxLuv.requestCWUt(256, false));
        assertEquals(384, hpcaB.requestCWUt(512, true));
    }

    @Test
    void weakSimulateSeenUsesReferenceIdentityNotEqualsAcrossBudgetHpcaAndQc() {
        IOpticalComputationProvider marker = mock(IOpticalComputationProvider.class);
        Collection<IOpticalComputationProvider> seenA = new ArrayList<>(Collections.singletonList(marker));
        Collection<IOpticalComputationProvider> seenB = new ArrayList<>(Collections.singletonList(marker));
        assertEquals(seenA, seenB);
        assertNotSame(seenA, seenB);

        ComputationTickBudget budget = new ComputationTickBudget();
        assertEquals(128, budget.remaining(128, true, seenA, 10L));
        budget.record(128, true);
        assertEquals(0, budget.remaining(128, true, seenA, 10L));
        assertEquals(128, budget.remaining(128, true, seenB, 10L));
        budget.clearSimulate();
        assertEquals(128, budget.remaining(128, true, seenB, 10L));

        MetaTileEntityHPCA hpca = ComputationGraphTestSupport.hpca(128, true);
        assertEquals(128, hpca.requestCWUt(128, true, seenA));
        assertEquals(0, hpca.requestCWUt(128, true, seenA));
        assertEquals(128, hpca.requestCWUt(128, true, seenB));

        MetaTileEntityQuantumComputer qc = ComputationGraphTestSupport.quantumComputer(128);
        assertEquals(128, qc.requestCWUt(128, true, seenA));
        assertEquals(0, qc.requestCWUt(128, true, seenA));
        assertEquals(128, qc.requestCWUt(128, true, seenB));
    }

    private TestCloudHatch cloud(BlockPos pos, int tier, boolean up, MultiblockControllerBase ctrl, int hash) {
        TestCloudHatch h = new TestCloudHatch(OWNER, tier, up, ctrl, 0, hash);
        overworld.placeMte(pos, h, true);
        return h;
    }

    private OpticalNetHandler cable(int maxCwut, IOpticalComputationProvider tx) {
        TestPipe pipe = new TestPipe(maxCwut);
        pipe.setWorld(overworld);
        pipe.setPos(POS.up());
        OpticalRoutePath route = new TestRoute(pipe, tx);
        OpticalPipeNet net = new TestPipeNet(route);
        return new OpticalNetHandler(net, pipe, EnumFacing.NORTH);
    }

    private static final class TestOpticalHatch extends MetaTileEntityComputationHatch {
        private final MultiblockControllerBase ctrl;
        private final IOpticalComputationProvider netProvider;

        TestOpticalHatch(int tier, boolean tx, MultiblockControllerBase ctrl, IOpticalComputationProvider netProvider) {
            super(new ResourceLocation("gregtech", "test_opt_" + tx + "_" + tier), tier, tx);
            this.ctrl = ctrl;
            this.netProvider = netProvider;
        }

        @Override public MultiblockControllerBase getController() { return ctrl; }
        @Override @Nullable IOpticalComputationProvider getOpticalNetProvider() { return netProvider; }
    }

    private static final class TestPipe extends TileEntityOpticalPipe {
        private final OpticalCableProperties props;
        TestPipe(int maxCwut) { this.props = new OpticalCableProperties(maxCwut, 64); }
        @Override public OpticalCableProperties getOpticalProperties() { return props; }
    }

    private static final class TestRoute extends OpticalRoutePath {
        private final IOpticalComputationProvider tx;
        TestRoute(TileEntityOpticalPipe pipe, IOpticalComputationProvider tx) {
            super(pipe, EnumFacing.SOUTH, 1, Kind.COMPUTATION);
            this.tx = tx;
        }
        @Override public IOpticalComputationProvider getComputationHatch() { return tx; }
    }

    private static final class TestPipeNet extends OpticalPipeNet {
        private final OpticalRoutePath route;
        TestPipeNet(OpticalRoutePath route) { super(null); this.route = route; }
        @Override public OpticalRoutePath getNetData(BlockPos pos, EnumFacing facing, OpticalRoutePath.Kind kind) {
            return kind == OpticalRoutePath.Kind.COMPUTATION ? route : null;
        }
    }
}
