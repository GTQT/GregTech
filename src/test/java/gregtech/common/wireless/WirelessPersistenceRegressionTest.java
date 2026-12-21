package gregtech.common.wireless;

import gregtech.api.util.world.DummySaveHandler;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.profiler.Profiler;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessPersistenceRegressionTest {

    private static final UUID OWNER = new UUID(0L, 4101L);
    private static final UUID PLAYER = new UUID(0L, 4102L);
    private static final UUID OTHER = new UUID(0L, 4103L);

    @AfterEach
    void tearDown() {
        WorldEvent.Unload unload = new WorldEvent.Unload(new HeadlessServerWorld());
        if (WirelessEnergyServiceImpl.getInstance() != null) WirelessEnergyServiceImpl.getInstance().onWorldUnload(unload);
        if (WirelessComputationServiceImpl.getInstance() != null) WirelessComputationServiceImpl.getInstance().onWorldUnload(unload);
        WirelessEnergySavedData.clearInstance(); WirelessComputationSavedData.clearInstance(); WirelessTeamResolver.clearOverrides();
    }

    @Test
    void corruptEnergyDatSkipsLegacyMigrationPreservesFileAndFailsClosed(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve(WirelessEnergySavedData.DATA_NAME + ".dat");
        byte[] corrupt = new byte[] { 0x1f, (byte) 0x8b, 0x08, 0x00, 0x42 };
        Files.write(dat, corrupt);
        World world = dirWorld(dir, false, 0);
        seedLegacyEnergy(world, OWNER, 9999L);
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(world));
        WirelessEnergySavedData data = WirelessEnergySavedData.getInstance();
        assertTrue(data.isCorruptProtected());
        assertTrue(data.getAllNetworks().isEmpty());
        assertEquals(TransferResult.Status.NO_NETWORK, service.insert(OWNER, 0, 500L, TransferContext.ADMIN).getStatus());
        data.markDirty(); data.setDirty(true); data.flushDirtyNetworks();
        assertFalse(data.isDirty() || data.saveToDiskIfDirty() || data.flushAndSaveToDisk());
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        service.onWorldSave(new WorldEvent.Save(world)); service.onWorldUnload(new WorldEvent.Unload(world));
        assertArrayEquals(corrupt, Files.readAllBytes(dat));
    }

    @Test
    void corruptComputationDatPreservesFileAndFailsClosed(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve(WirelessComputationSavedData.DATA_NAME + ".dat");
        byte[] corrupt = new byte[] { 0x1f, (byte) 0x8b, 0x08, 0x7f };
        Files.write(dat, corrupt);
        World world = dirWorld(dir, false, 0);
        WirelessComputationServiceImpl service = new WirelessComputationServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(world));
        WirelessComputationSavedData data = WirelessComputationSavedData.getInstance();
        assertTrue(data.isCorruptProtected());
        assertEquals(-1, service.createChannel(OWNER, "Blocked"));
        assertFalse(service.unregisterProviderFromNetwork(OWNER, 0, "k", null));
        data.markDirty(); data.setDirty(true); data.flushDirtyNetworks();
        assertFalse(data.isDirty() || data.saveToDiskIfDirty() || data.flushAndSaveToDisk());
        service.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        service.onWorldSave(new WorldEvent.Save(world)); service.onWorldUnload(new WorldEvent.Unload(world));
        assertArrayEquals(corrupt, Files.readAllBytes(dat));
    }

    @Test
    void energyAndComputationRecoverFromBackupAndHealPrimaryOnSave(@TempDir Path dir) throws IOException {
        Path eDat = dir.resolve(WirelessEnergySavedData.DATA_NAME + ".dat");
        Path cDat = dir.resolve(WirelessComputationSavedData.DATA_NAME + ".dat");
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        saveTwoGenerations(dir);
        Files.write(eDat, new byte[] { 9, 8, 7 });
        Files.write(cDat, new byte[] { 6, 5, 4 });
        World w = dirWorld(dir, false, 0);
        WirelessEnergyServiceImpl es = new WirelessEnergyServiceImpl();
        WirelessComputationServiceImpl cs = new WirelessComputationServiceImpl();
        es.onWorldLoad(new WorldEvent.Load(w)); cs.onWorldLoad(new WorldEvent.Load(w));
        assertEquals(BigInteger.valueOf(100L), es.getView(OWNER, 0).getStored());
        assertEquals("Comp1", cs.getView(OWNER, 1).getNetworkName());
        assertTrue(WirelessEnergySavedData.getInstance().isDirty() && WirelessComputationSavedData.getInstance().isDirty());
        es.onWorldSave(new WorldEvent.Save(w)); cs.onWorldSave(new WorldEvent.Save(w));
        assertEquals(WirelessSavedDataStore.STATUS_LOADED_PRIMARY, WirelessSavedDataStore.load(eDat).status);
        assertEquals(WirelessSavedDataStore.STATUS_LOADED_PRIMARY, WirelessSavedDataStore.load(cDat).status);
        es.onWorldUnload(new WorldEvent.Unload(w)); cs.onWorldUnload(new WorldEvent.Unload(w));
    }

    @Test
    void midTickMutationsAndOverridesSaveViaWorldSaveWithoutDuplicateWrites(@TempDir Path dir) {
        World w1 = dirWorld(dir, false, 0);
        WirelessEnergyServiceImpl es = new WirelessEnergyServiceImpl();
        es.onWorldLoad(new WorldEvent.Load(w1));
        WirelessTeamResolver.setOverride(OWNER, OWNER); WirelessTeamResolver.setOverride(PLAYER, OWNER);
        es.insert(OWNER, 0, 750L, TransferContext.ADMIN);
        WirelessEnergySavedData.getInstance().getNetwork(OWNER).createChannel("MidTick");
        es.onWorldSave(new WorldEvent.Save(w1));
        assertFalse(WirelessEnergySavedData.getInstance().isDirty());
        assertFalse(WirelessEnergySavedData.getInstance().saveToDiskIfDirty());
        es.onWorldUnload(new WorldEvent.Unload(w1));
        World w2 = dirWorld(dir, false, 0);
        es.onWorldLoad(new WorldEvent.Load(w2));
        assertEquals(BigInteger.valueOf(750L), es.getView(OWNER, 0).getStored());
        assertEquals("MidTick", es.getView(OWNER, 1).getNetworkName());
        assertEquals(OWNER, WirelessTeamResolver.getOverrides().get(PLAYER));
        WirelessTeamResolver.setOverride(PLAYER, OTHER);
        assertTrue(WirelessTeamResolver.removeOverride(PLAYER));
        es.onWorldSave(new WorldEvent.Save(w2)); es.onWorldUnload(new WorldEvent.Unload(w2));
        World w3 = dirWorld(dir, false, 0); es.onWorldLoad(new WorldEvent.Load(w3));
        assertFalse(WirelessTeamResolver.getOverrides().containsKey(PLAYER));
        es.onWorldUnload(new WorldEvent.Unload(w3));
    }

    @Test
    void absentWorldMigratesLegacyAndReloadsPrimaryComputation(@TempDir Path dir) {
        World overworld = dirWorld(dir, false, 0);
        seedLegacyEnergy(overworld, OWNER, 4200L);
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        WirelessEnergyServiceImpl es = new WirelessEnergyServiceImpl();
        WirelessComputationServiceImpl cs = new WirelessComputationServiceImpl();
        es.onWorldLoad(new WorldEvent.Load(overworld)); cs.onWorldLoad(new WorldEvent.Load(overworld));
        assertSame(WirelessEnergySavedData.getInstance(), WirelessEnergySavedData.loadOrCreate(overworld));
        assertSame(WirelessComputationSavedData.getInstance(), WirelessComputationSavedData.loadOrCreate(overworld));
        assertEquals(BigInteger.valueOf(4200L), WirelessEnergySavedData.getInstance().getNetwork(OWNER).getStored());
        cs.createChannel(OWNER, "One"); cs.createChannel(OWNER, "Two");
        es.onWorldSave(new WorldEvent.Save(dirWorld(dir, true, 0)));
        es.onWorldSave(new WorldEvent.Save(dirWorld(dir, false, -1)));
        assertTrue(WirelessEnergySavedData.getInstance().isDirty());
        es.onWorldSave(new WorldEvent.Save(overworld)); cs.onWorldSave(new WorldEvent.Save(overworld));
        es.onWorldUnload(new WorldEvent.Unload(overworld)); cs.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        World reload = dirWorld(dir, false, 0);
        cs.onWorldLoad(new WorldEvent.Load(reload));
        assertEquals("Two", cs.getView(OWNER, 2).getNetworkName());
        cs.onWorldUnload(new WorldEvent.Unload(reload));
    }

    private static void saveTwoGenerations(Path dir) {
        World w = dirWorld(dir, false, 0);
        WirelessEnergyServiceImpl es = new WirelessEnergyServiceImpl();
        WirelessComputationServiceImpl cs = new WirelessComputationServiceImpl();
        es.onWorldLoad(new WorldEvent.Load(w)); cs.onWorldLoad(new WorldEvent.Load(w));
        es.insert(OWNER, 0, 100L, TransferContext.ADMIN); cs.createChannel(OWNER, "Comp1");
        es.onWorldSave(new WorldEvent.Save(w)); cs.onWorldSave(new WorldEvent.Save(w));
        es.insert(OWNER, 0, 200L, TransferContext.ADMIN); cs.createChannel(OWNER, "Comp2");
        es.onWorldSave(new WorldEvent.Save(w)); cs.onWorldSave(new WorldEvent.Save(w));
        es.onWorldUnload(new WorldEvent.Unload(w)); cs.onWorldUnload(new WorldEvent.Unload(w));
    }

    private static void seedLegacyEnergy(World world, UUID id, long amount) {
        NBTTagCompound e = new NBTTagCompound();
        e.setString("uuid", id.toString()); e.setByteArray("energy", BigInteger.valueOf(amount).toByteArray());
        NBTTagList list = new NBTTagList(); list.appendTag(e);
        NBTTagCompound root = new NBTTagCompound(); root.setTag("GlobalEnergyList", list);
        WirelessEnergySavedData.LegacyGlobalEnergySavedData l = new WirelessEnergySavedData.LegacyGlobalEnergySavedData();
        l.readFromNBT(root); world.getMapStorage().setData("GregTech_WirelessEUWorldSavedData", l);
    }

    private static World dirWorld(Path dir, boolean remote, int dim) {
        ISaveHandler h = new DummySaveHandler() {
            @NotNull @Override public File getMapFileFromName(@NotNull String n) { return dir.resolve(n + ".dat").toFile(); }
        };
        WorldProviderSurface p = new WorldProviderSurface(); p.setDimension(dim);
        return new World(h, new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "t"),
                p, new Profiler(), remote) {
            { this.mapStorage = new MapStorage(h); }
            @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
    }
}
