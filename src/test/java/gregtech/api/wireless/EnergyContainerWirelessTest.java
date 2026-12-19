package gregtech.api.wireless;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessController;
import gregtech.common.wireless.WirelessEnergySavedData;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigInteger;
import java.util.UUID;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerWirelessTest {

    private static final UUID OWNER = new UUID(0L, 42L);
    private static final BlockPos POS = new BlockPos(4, 65, -9);

    private HeadlessServerWorld overworld;
    private WirelessEnergyServiceImpl service;
    private MarkerMaterialRegistry previousMarkerRegistry;
    private Material previousStone;

    @BeforeEach
    void setUp() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        previousStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        overworld = new HeadlessServerWorld();
        service = new WirelessEnergyServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
    }

    @AfterEach
    void tearDown() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessTeamResolver.clearOverrides();
        WirelessEnergySavedData.clearInstance();
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void constructorStartsTimerFromWorldTimeOrZeroWhenWorldIsNull() {
        TestHatchHost host = new TestHatchHost(null, OWNER);
        EnergyContainerWireless nullWorldHatch = new EnergyContainerWireless(host, false, GTValues.V[GTValues.LV], 1L, () -> 0);
        host.world = overworld;
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless syncedHatch = hatch(overworld, OWNER, false, () -> 0);
        service.insert(OWNER, 0, 50_000L, TransferContext.ADMIN);

        syncedHatch.update();
        assertEquals(GTValues.V[GTValues.LV] * 320L, syncedHatch.getEnergyStored());
        for (int i = 0; i < 19; i++) nullWorldHatch.update();
        assertEquals(0L, nullWorldHatch.getEnergyStored());
        nullWorldHatch.update();
        assertEquals(GTValues.V[GTValues.LV] * 320L, nullWorldHatch.getEnergyStored());
    }

    @Test
    void importContainerPullsNeededEnergyAndReportsZeroInsertable() {
        service.insert(OWNER, 0, 20_000L, TransferContext.ADMIN);
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless hatch = hatch(overworld, OWNER, false, () -> 0);
        hatch.setEnergyStored(1_000L);

        assertEquals(0L, hatch.getEnergyCanBeInserted());
        hatch.update();
        assertEquals(hatch.getEnergyCapacity(), hatch.getEnergyStored());
        assertEquals(BigInteger.valueOf(20_000L - (hatch.getEnergyCapacity() - 1_000L)),
                service.getView(OWNER, 0).getStored());
    }

    @Test
    void importContainerSkipsTransferWhenFullOrNetworkHasNoEnergy() {
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless full = hatch(overworld, OWNER, false, () -> 0);
        full.setEnergyStored(full.getEnergyCapacity());
        EnergyContainerWireless emptyNet = hatch(overworld, OWNER, false, () -> 0);

        full.update();
        emptyNet.update();
        assertEquals(full.getEnergyCapacity(), full.getEnergyStored());
        assertEquals(0L, emptyNet.getEnergyStored());
        assertEquals(BigInteger.ZERO, service.getView(OWNER, 0).getStored());
    }

    @Test
    void exportContainerPushesStoredEnergyAndSkipsWhenEmpty() {
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless full = hatch(overworld, OWNER, true, () -> 0);
        full.setEnergyStored(2_500L);
        EnergyContainerWireless empty = hatch(overworld, OWNER, true, () -> 0);

        assertEquals(full.getEnergyCapacity() - 2_500L, full.getEnergyCanBeInserted());
        full.update();
        empty.update();
        assertEquals(0L, full.getEnergyStored());
        assertEquals(0L, empty.getEnergyStored());
        assertEquals(BigInteger.valueOf(2_500L), service.getView(OWNER, 0).getStored());
    }

    @Test
    void exportContainerKeepsEnergyStoredWhenTargetChannelIsMissing() {
        service.createChannel(OWNER, "Aux");
        service.deleteChannel(OWNER, 0);
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless hatch = hatch(overworld, OWNER, true, () -> 0);
        hatch.setEnergyStored(1_200L);

        hatch.update();
        assertEquals(1_200L, hatch.getEnergyStored());
    }

    @Test
    void updateNoOpsOnRemoteWorldNullOwnerOrStoppedService() {
        service.insert(OWNER, 0, 5_000L, TransferContext.ADMIN);
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        remote.getWorldInfo().setWorldTotalTime(19L);
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless remoteHatch = hatch(remote, OWNER, false, () -> 0);
        EnergyContainerWireless ownerlessHatch = hatch(overworld, null, false, () -> 0);
        EnergyContainerWireless offlineHatch = hatch(overworld, OWNER, false, () -> 0);

        remoteHatch.update();
        ownerlessHatch.update();
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        offlineHatch.update();
        assertEquals(0L, remoteHatch.getEnergyStored());
        assertEquals(0L, ownerlessHatch.getEnergyStored());
        assertEquals(0L, offlineHatch.getEnergyStored());
    }

    @Test
    void channelSelectionClampsNegativeFallsBackWhenMissingAndUsesExistingChannel() {
        int auxId = service.createChannel(OWNER, "Aux");
        service.insert(OWNER, 0, 1_000L, TransferContext.ADMIN);
        service.insert(OWNER, auxId, 2_000L, TransferContext.ADMIN);
        overworld.getWorldInfo().setWorldTotalTime(19L);
        EnergyContainerWireless negative = hatch(overworld, OWNER, false, () -> -5);
        EnergyContainerWireless missing = hatch(overworld, OWNER, false, () -> 99);
        EnergyContainerWireless existing = hatch(overworld, OWNER, false, () -> auxId);

        negative.update();
        service.insert(OWNER, 0, 500L, TransferContext.ADMIN);
        missing.update();
        existing.update();
        assertEquals(1_000L, negative.getEnergyStored());
        assertEquals(500L, missing.getEnergyStored());
        assertEquals(2_000L, existing.getEnergyStored());
    }

    private static EnergyContainerWireless hatch(World world, UUID owner, boolean export, IntSupplier channel) {
        return new EnergyContainerWireless(new TestHatchHost(world, owner), export, GTValues.V[GTValues.LV], 1L, channel);
    }

    private static final class TestHatchHost extends MetaTileEntityWirelessController {

        private World world;
        private final UUID owner;

        TestHatchHost(World world, UUID owner) {
            super(new ResourceLocation("gregtech", "test_energy_hatch_host"), GTValues.LV);
            this.world = world;
            this.owner = owner;
        }

        @Override public World getWorld() { return world; }
        @Override public BlockPos getPos() { return POS; }
        @Override public UUID getOwnerGT() { return owner; }
        @Override public void markDirty() {}
    }
}
