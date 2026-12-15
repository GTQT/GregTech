package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.wireless.WirelessComputationView;
import gregtech.common.wireless.WirelessComputationSavedData;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CloudComputationHatchTest {

    private static final UUID OWNER = new UUID(0L, 602L);
    private static final BlockPos POS = new BlockPos(12, 64, -34);
    private LongDistanceTestWorld overworld, nether;
    private WirelessComputationServiceImpl service;

    @BeforeEach
    void setUp() {
        overworld = world(0, 20L);
        nether = world(-1, 20L);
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

    @Test
    void crossDimUplinksAtSamePosStayDistinct() {
        TestHatch ow = hatch(overworld, POS, GTValues.IV, true, hpca(256), 0);
        TestHatch ne = hatch(nether, POS, GTValues.LuV, true, hpca(256), 0);
        ow.update(); ne.update();
        WirelessComputationView view = service.getView(OWNER, 0);
        assertEquals(2, view.getNodeCount()); assertEquals(384, view.getMaxCWUt());
        ow.onRemoval();
        WirelessComputationView remaining = service.getView(OWNER, 0);
        assertEquals(1, remaining.getNodeCount()); assertEquals(256, remaining.getMaxCWUt());
    }

    @Test
    void channelSwitchAndDelayedCleanupRespectRegisteredIdentity() {
        int ch1 = service.createChannel(OWNER, "Secondary");
        TestController ctrlA = hpca(256);
        TestHatch oldHatch = hatch(overworld, POS, GTValues.IV, true, ctrlA, 0);
        oldHatch.update(); oldHatch.setChannelId(ch1);
        assertEquals(0, service.getView(OWNER, 0).getNodeCount());
        assertEquals(1, service.getView(OWNER, ch1).getNodeCount());
        TestHatch newHatch = hatch(overworld, POS, GTValues.LuV, true, hpca(256), ch1);
        newHatch.update();
        ctrlA.formed = false; oldHatch.onRemoval(); oldHatch.update();
        assertEquals(1, service.getView(OWNER, ch1).getNodeCount());
        assertEquals(256, service.getView(OWNER, ch1).getMaxCWUt());
        newHatch.removeFromMultiBlock(null);
        assertEquals(0, service.getView(OWNER, ch1).getNodeCount());
    }

    @ParameterizedTest
    @CsvSource({ "5,5,5,128,128,128,0,128", "6,5,5,128,128,128,128,256",
            "5,6,5,256,0,128,0,128", "6,5,5,256,128,128,128,256" })
    void decisivePerTickBudgetsCapBeforeForwarding(int upTier, int d1Tier, int d2Tier,
                                                   int req1, int req2, int exp1, int exp2, int expHpca) {
        TestController hpca = hpca(256);
        hatch(overworld, POS, upTier, true, hpca, 0).update();
        TestHatch down1 = hatch(overworld, POS.east(), d1Tier, false, null, 0);
        TestHatch down2 = hatch(nether, POS.west(), d2Tier, false, null, 0);
        assertEquals(exp1, down1.requestCWUt(req1, true)); assertEquals(0, hpca.allocated);
        assertEquals(exp1, down1.requestCWUt(req1, false));
        assertEquals(exp2, req2 == 0 ? 0 : down2.requestCWUt(req2, false));
        assertEquals(expHpca, hpca.allocated);
        hpca.allocated = 0; service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        assertEquals(exp1, down1.requestCWUt(req1, false));
    }

    @Test
    void idleUplinkCannotLendQuotaAndChannelSwitchPreservesBudget() {
        TestController hpcaB = hpca(256);
        hatch(overworld, POS, GTValues.IV, true, hpca(0), 0).update();
        hatch(overworld, POS.east(), GTValues.IV, true, hpcaB, 0).update();
        assertEquals(128, hatch(overworld, POS.south(), GTValues.LuV, false, null, 0).requestCWUt(256, false));
        int ch1 = service.createChannel(OWNER, "Alt");
        hatch(overworld, POS.north(), GTValues.LuV, true, hpca(256), ch1).update();
        hpcaB.allocated = 0;
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        TestHatch ivDown = hatch(overworld, POS.west(), GTValues.IV, false, null, 0);
        assertEquals(100, ivDown.requestCWUt(100, false));
        ivDown.setChannelId(ch1);
        assertEquals(28, ivDown.requestCWUt(100, false));
    }

    @Test
    void seenGuardsSupportRootCallsNetworkSwitchAggregationAndCycles() {
        int ch1 = service.createChannel(OWNER, "Net1"), ch2 = service.createChannel(OWNER, "Loop");
        TestHatch up0 = hatch(overworld, POS, GTValues.IV, true, hpca(256), 0);
        up0.update();
        hatch(overworld, POS.east(), GTValues.IV, true, hpca(256), ch1).update();
        assertEquals(128, up0.requestCWUt(128, true));
        TestHatch down0 = hatch(overworld, POS.south(), GTValues.IV, false, null, 0);
        TestHatch down1 = hatch(overworld, POS.north(), GTValues.IV, false, null, ch1);
        assertEquals(128, down0.requestCWUt(128, true));
        Collection<IOpticalComputationProvider> shared = new ArrayList<>();
        assertTrue(down0.canBridge(new ArrayList<>(shared)) && down1.canBridge(new ArrayList<>(shared)));
        assertEquals(256, down0.requestCWUt(256, false, shared) + down1.requestCWUt(128, false, shared));
        TestHatch loopDown = hatch(overworld, POS.up(), GTValues.IV, false, null, ch2);
        hatch(overworld, POS.down(), GTValues.IV, true, new TestController(0, loopDown), ch2).update();
        assertEquals(0, loopDown.requestCWUt(128, false));
    }

    @Test
    void clientOnlyMethodsCarrySideOnlyAnnotation() throws NoSuchMethodException {
        Method render = MetaTileEntityCloudComputationHatch.class.getDeclaredMethod(
                "renderMetaTileEntity", CCRenderState.class, Matrix4.class, IVertexOperation[].class);
        Method info = MetaTileEntityCloudComputationHatch.class.getDeclaredMethod(
                "addInformation", ItemStack.class, World.class, List.class, boolean.class);
        SideOnly r = render.getAnnotation(SideOnly.class), i = info.getAnnotation(SideOnly.class);
        assertNotNull(r); assertNotNull(i); assertEquals(Side.CLIENT, r.value()); assertEquals(Side.CLIENT, i.value());
    }

    private static LongDistanceTestWorld world(int dim, long time) {
        LongDistanceTestWorld w = new LongDistanceTestWorld(false);
        w.provider.setDimension(dim); w.getWorldInfo().setWorldTotalTime(time); return w;
    }
    private static TestController hpca(int maxCwut) { return new TestController(maxCwut, null); }
    private static TestHatch hatch(LongDistanceTestWorld w, BlockPos p, int t, boolean up, TestController c, int ch) {
        TestHatch h = new TestHatch(t, up, c, ch);
        w.placeMte(p, h, true);
        return h;
    }

    private static final class TestHatch extends MetaTileEntityCloudComputationHatch {
        private final MultiblockControllerBase ctrl;
        TestHatch(int t, boolean up, MultiblockControllerBase c, int ch) {
            super(new ResourceLocation("gregtech", "test_cloud_" + up + "_" + t), t, up);
            setChannelId(ch); this.ctrl = c;
        }
        @Override public UUID getOwnerGT() { return OWNER; }
        @Override public MultiblockControllerBase getController() { return ctrl; }
        @Override public void markDirty() {}
    }

    private static final class TestController extends MultiblockControllerBase implements IOpticalComputationProvider {
        private final int max; private final IOpticalComputationProvider del; boolean formed = true; int allocated;
        TestController(int max, IOpticalComputationProvider del) {
            super(new ResourceLocation("gregtech", "test_compute_ctrl")); this.max = max; this.del = del;
        }
        @Override public boolean isStructureFormed() { return formed; }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
        @Override public int requestCWUt(int cwut, boolean sim, @NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this); if (del != null) return del.requestCWUt(cwut, sim, seen);
            int s = Math.min(cwut, Math.max(0, max - allocated)); if (!sim) allocated += s; return s;
        }
        @Override public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this); return del != null ? del.getMaxCWUt(seen) : max;
        }
        @Override public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this); return del == null || del.canBridge(seen);
        }
    }
}
