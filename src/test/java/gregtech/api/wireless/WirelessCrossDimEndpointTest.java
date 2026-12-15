package gregtech.api.wireless;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.impl.EnergyContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.covers.CoverWirelessEnergy;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessController;
import gregtech.common.wireless.WirelessEnergyChannel;
import gregtech.common.wireless.WirelessEnergySavedData;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import java.math.BigInteger;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class WirelessCrossDimEndpointTest {

    private static final UUID OWNER = new UUID(0L, 15L);
    private static final BlockPos POS = new BlockPos(12, 64, -34);
    private static final EnumFacing SIDE = EnumFacing.UP;
    private static final CoverDefinition COVER_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_crossdim_cover"),
            (d, v, s) -> new CoverWirelessEnergy(d, v, s, GTValues.LV, false), ItemStack.EMPTY);

    private HeadlessServerWorld overworld, nether;
    private WirelessEnergyServiceImpl service;
    private MarkerMaterialRegistry previousMarkerRegistry;
    private Material previousStone;
    private int channelId;

    @BeforeEach
    void setUp() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        previousStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        overworld = world(0, 100L); nether = world(-1, 200L);
        service = new WirelessEnergyServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        channelId = service.createChannel(OWNER, "Shared");
    }
    @AfterEach
    void tearDown() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        Materials.Stone = previousStone; GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void hatchEndpointsAcrossDimensionsStayDistinctAndConserveEu() {
        EnergyContainerWireless ow = exportHatch(overworld, 1000L), ne = exportHatch(nether, 2000L);
        assertCrossDim("energy_hatch_output", () -> tick(20, ow::update), () -> tick(20, ne::update),
                () -> ne.setEnergyStored(500L));
        assertEquals(0L, ow.getEnergyStored() + ne.getEnergyStored());
        assertEquals(BigInteger.valueOf(3500L), service.getView(OWNER, channelId).getStored());
    }

    @Test
    void coverEndpointsAcrossDimensionsStayDistinctAndConserveEu() {
        EnergyContainerHandler owEu = emitter(overworld, 64L), neEu = emitter(nether, 64L);
        CoverWirelessEnergy ow = outputCover(overworld, owEu), ne = outputCover(nether, neEu);
        assertCrossDim("cover_output", ow::update, ne::update, () -> {});
        assertEquals(32L, owEu.getEnergyStored()); assertEquals(0L, neEu.getEnergyStored());
        assertEquals(BigInteger.valueOf(96L), service.getView(OWNER, channelId).getStored());
    }

    @Test
    void pssControllerEndpointsAcrossDimensionsStayDistinctAndConserveEu() {
        TestPss owPss = new TestPss(900L), nePss = new TestPss(400L);
        TestController ow = new TestController(overworld, owPss, channelId), ne = new TestController(nether, nePss, channelId);
        assertCrossDim("pss_controller", () -> tick(1200, ow::update), () -> tick(1200, ne::update), () -> {});
        assertEquals(600L, owPss.getStoredLong()); assertEquals(600L, nePss.getStoredLong());
        assertEquals(BigInteger.valueOf(100L), service.getView(OWNER, channelId).getStored());
    }

    @Test
    void nbtReloadPreservesCrossDimEndpointsAndMigratesLegacyKeys() {
        tickAll(overworld); tickAll(nether);
        NBTTagList reloaded = WirelessEnergyChannel.readFromNBT(channel().writeToNBT())
                .writeToNBT().getTagList("endpoints", 10);
        assertEquals(6, reloaded.tagCount());
        long pos = POS.toLong();
        String[][] cases = { { "hatch:" + pos, "hatch:0:" + pos, "energy_hatch_output" },
                { "cover:" + pos + ":up", "cover:0:" + pos + ":up", "cover_output" },
                { "pss:" + pos, "pss:0:" + pos, "pss_controller" } };
        for (String[] c : cases) {
            assertEquals(pos, find(reloaded, 0, c[2]).getLong("pos"));
            assertEquals(pos, find(reloaded, -1, c[2]).getLong("pos"));
        }
        WirelessEnergyChannel legacy = new WirelessEnergyChannel(channelId, "Legacy");
        for (String[] c : cases) legacy.touchEndpoint(c[0], c[2], 0, pos, true, false, 42L);
        legacy.touchEndpoint("custom:pump", "fluid", -1, 8L, true, false, 41L);
        NBTTagCompound saved = WirelessEnergySavedData.getInstance().writeToNBT(new NBTTagCompound());
        saved.getTagList("networks", 10).getCompoundTagAt(0).getTagList("channels", 10).set(1, legacy.writeToNBT());
        WirelessEnergySavedData.getInstance().readFromNBT(saved);
        overworld.getWorldInfo().setWorldTotalTime(300L); tickAll(overworld);
        NBTTagList after = endpoints();
        assertEquals(4, after.tagCount());
        for (String[] c : cases) {
            NBTTagCompound tag = find(after, 0, c[2]);
            assertEquals(c[1], tag.getString("key")); assertEquals(300L, tag.getLong("seen"));
        }
        NBTTagCompound custom = find(after, -1, "fluid");
        assertEquals("custom:pump", custom.getString("key")); assertEquals(41L, custom.getLong("seen"));
    }

    private WirelessEnergyChannel channel() { return WirelessEnergySavedData.getInstance().getNetwork(OWNER).getChannel(channelId); }
    private NBTTagList endpoints() { return channel().writeToNBT().getTagList("endpoints", 10); }
    private void tickAll(World w) {
        tick(20, exportHatch(w, 100L)::update); outputCover(w, emitter(w, 64L)).update();
        tick(1200, new TestController(w, new TestPss(600L), channelId)::update);
    }
    private void assertCrossDim(String type, Runnable tickOw, Runnable tickNe, Runnable beforeSecondNe) {
        tickOw.run(); tickNe.run(); assertTwoDims(type, 100L, 200L);
        nether.getWorldInfo().setWorldTotalTime(500L);
        beforeSecondNe.run(); tickNe.run(); assertTwoDims(type, 100L, 500L);
    }
    private void assertTwoDims(String type, long owSeen, long neSeen) {
        NBTTagList list = endpoints(); assertEquals(2, list.tagCount());
        assertEquals(owSeen, find(list, 0, type).getLong("seen"));
        assertEquals(neSeen, find(list, -1, type).getLong("seen"));
    }
    private static HeadlessServerWorld world(int dim, long time) {
        HeadlessServerWorld w = new HeadlessServerWorld();
        w.provider.setDimension(dim); w.getWorldInfo().setWorldTotalTime(time); return w;
    }
    private static NBTTagCompound find(NBTTagList list, int dim, String type) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag.getInteger("dim") == dim && type.equals(tag.getString("type"))) return tag;
        }
        return fail("Missing endpoint dim=" + dim + " type=" + type);
    }
    private static void tick(int n, Runnable r) { for (int i = 0; i < n; i++) r.run(); }
    private EnergyContainerWireless exportHatch(World w, long stored) {
        EnergyContainerWireless h = new EnergyContainerWireless(new TestController(w, null, channelId), true, GTValues.LV, 1, () -> channelId);
        h.setEnergyStored(stored); return h;
    }
    private EnergyContainerHandler emitter(World w, long stored) {
        EnergyContainerHandler h = EnergyContainerHandler.emitterContainer(new TestController(w, null, channelId), 1000L, GTValues.LV, 1L);
        h.setEnergyStored(stored); return h;
    }
    private CoverWirelessEnergy outputCover(World w, EnergyContainerHandler eu) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(w); when(view.getPos()).thenReturn(POS);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, SIDE)).thenReturn(eu);
        CoverWirelessEnergy cover = new CoverWirelessEnergy(COVER_DEF, view, SIDE, GTValues.LV, false);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("channel", channelId); tag.setUniqueId("owner", OWNER);
        cover.readFromNBT(tag); return cover;
    }
    private static final class TestController extends MetaTileEntityWirelessController {
        private final World world; private final MetaTileEntityPowerSubstation pss;
        TestController(World w, MetaTileEntityPowerSubstation p, int ch) { super(new ResourceLocation("gregtech", "test_pss_ctrl"), GTValues.UHV); world = w; pss = p; setChannelId(ch); }
        @Override public World getWorld() { return world; }
        @Override public BlockPos getPos() { return POS; }
        @Override public UUID getOwnerGT() { return OWNER; }
        @Override public void markDirty() {}
        @Override public MetaTileEntityPowerSubstation getPSS() { return pss; }
    }
    private static final class TestPss extends MetaTileEntityPowerSubstation {
        private long stored;
        TestPss(long s) { super(new ResourceLocation("gregtech", "test_pss")); stored = s; }
        @Override public BigInteger getCapacityByBigInteger() { return BigInteger.valueOf(1000L); }
        @Override public BigInteger getStoredByBigInteger() { return BigInteger.valueOf(stored); }
        @Override public long getStoredLong() { return stored; }
        @Override public Map<Integer, Integer> getBatteryTierCounts() { return Collections.singletonMap(GTValues.UHV, 1); }
        @Override public long externalDrain(long a) { long d = Math.min(stored, a); stored -= d; return d; }
        @Override public long externalFill(long a) { long f = Math.min(1000L - stored, a); stored += f; return f; }
    }
}
