package gregtech.common.wireless;

import gregtech.common.command.wireless.CommandWirelessCleanup;
import gregtech.common.command.wireless.CommandWirelessComputeCleanup;
import gregtech.common.command.wireless.CommandWirelessJoin;
import gregtech.common.command.wireless.CommandWirelessLeave;
import gregtech.common.command.wireless.CommandWirelessSet;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class WirelessPersistenceEdgeTest {

    private static final UUID NET_ID = new UUID(0L, 5201L);

    @AfterEach
    void tearDown() {
        WorldEvent.Unload unload = new WorldEvent.Unload(new LongDistanceTestWorld(false));
        if (WirelessEnergyServiceImpl.getInstance() != null) WirelessEnergyServiceImpl.getInstance().onWorldUnload(unload);
        if (WirelessComputationServiceImpl.getInstance() != null) WirelessComputationServiceImpl.getInstance().onWorldUnload(unload);
        WirelessEnergySavedData.clearInstance();
        WirelessComputationSavedData.clearInstance();
        WirelessTeamResolver.clearOverrides();
    }

    @Test
    void structuralMutationsMarkEnergyAndComputationNetworksDirty() {
        WirelessEnergyNetwork eNet = new WirelessEnergyNetwork(NET_ID, "E");
        assertFalse(eNet.checkAndClearDirty());
        eNet.setNetworkName("E2");
        assertTrue(eNet.checkAndClearDirty());
        assertFalse(eNet.checkAndClearDirty());
        WirelessEnergyChannel eAux = eNet.createChannel("Aux");
        assertTrue(eNet.checkAndClearDirty());
        assertTrue(eNet.deleteChannel(eAux.getChannelId()));
        assertTrue(eNet.checkAndClearDirty());

        WirelessComputationNetwork cNet = new WirelessComputationNetwork(NET_ID, "C");
        assertFalse(cNet.checkAndClearDirty());
        cNet.setNetworkName("C2");
        assertTrue(cNet.checkAndClearDirty());
        WirelessComputationChannel cAux = cNet.createChannel("Aux");
        assertTrue(cNet.checkAndClearDirty());
        assertTrue(cNet.deleteChannel(cAux.getChannelId()));
        assertTrue(cNet.checkAndClearDirty());
        assertFalse(cNet.checkAndClearDirty());
    }

    @Test
    void saveFailureKeepsDirtyForRetryAndSubsequentSaveSucceeds(@TempDir Path dir) throws IOException {
        Path eDat = dir.resolve(WirelessEnergySavedData.DATA_NAME + ".dat");
        Path cDat = dir.resolve(WirelessComputationSavedData.DATA_NAME + ".dat");
        WirelessEnergySavedData energy = WirelessEnergySavedData.loadFromDisk(eDat, null);
        WirelessComputationSavedData compute = WirelessComputationSavedData.loadFromDisk(cDat);
        assertTrue(energy.isDirty());
        assertFalse(compute.isDirty());
        compute.getOrCreateNetwork(NET_ID, "C").createChannel("Extra");
        compute.flushDirtyNetworks();
        assertTrue(compute.isDirty());

        Path eTmpBlocker = Files.createDirectory(WirelessSavedDataStore.tempPath(eDat));
        Path cTmpBlocker = Files.createDirectory(WirelessSavedDataStore.tempPath(cDat));
        assertFalse(energy.saveToDiskIfDirty());
        assertFalse(compute.saveToDiskIfDirty());
        assertTrue(energy.isDirty());
        assertTrue(compute.isDirty());
        assertTrue(Files.isDirectory(eTmpBlocker));
        assertTrue(Files.isDirectory(cTmpBlocker));

        Files.delete(eTmpBlocker); Files.delete(cTmpBlocker);
        assertTrue(energy.flushAndSaveToDisk()); assertTrue(compute.flushAndSaveToDisk());
        assertFalse(energy.flushAndSaveToDisk()); assertFalse(compute.flushAndSaveToDisk());
        assertFalse(energy.isDirty()); assertFalse(compute.isDirty());
    }

    @Test
    void energyInMemoryWorldSaveFlushesDirectDirtyFlagsAndRespectsFilters() throws Exception {
        assertTrue(WirelessEnergyServiceImpl.class.getMethod("onWorldSave", WorldEvent.Save.class)
                .isAnnotationPresent(SubscribeEvent.class));
        LongDistanceTestWorld overworld = new LongDistanceTestWorld(false);
        LongDistanceTestWorld nether = new LongDistanceTestWorld(false);
        nether.provider.setDimension(-1);
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        SpyEnergyData spy = new SpyEnergyData();
        overworld.setData(WirelessEnergySavedData.DATA_NAME, spy);

        WirelessEnergyServiceImpl es = new WirelessEnergyServiceImpl();
        es.onWorldSave(new WorldEvent.Save(overworld));
        es.onWorldLoad(new WorldEvent.Load(overworld));
        spy.getOrCreateNetwork(NET_ID, "E").getDefaultChannel().setName("MidE");
        es.onWorldSave(new WorldEvent.Save(remote));
        es.onWorldSave(new WorldEvent.Save(nether));
        assertEquals(0, spy.dirtyCalls);
        es.onWorldSave(new WorldEvent.Save(overworld));
        assertEquals(1, spy.dirtyCalls);
        es.onWorldUnload(new WorldEvent.Unload(overworld));
    }

    @Test
    void computationInMemoryWorldSaveFlushesDirectDirtyFlagsAndRespectsFilters() throws Exception {
        assertTrue(WirelessComputationServiceImpl.class.getMethod("onWorldSave", WorldEvent.Save.class)
                .isAnnotationPresent(SubscribeEvent.class));
        LongDistanceTestWorld overworld = new LongDistanceTestWorld(false);
        LongDistanceTestWorld nether = new LongDistanceTestWorld(false);
        nether.provider.setDimension(-1);
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        SpyComputeData spy = new SpyComputeData();
        overworld.setData(WirelessComputationSavedData.DATA_NAME, spy);

        WirelessComputationServiceImpl cs = new WirelessComputationServiceImpl();
        cs.onWorldSave(new WorldEvent.Save(overworld));
        cs.onWorldLoad(new WorldEvent.Load(overworld));
        spy.getOrCreateNetwork(NET_ID, "C").getChannel(0).setName("MidC");
        cs.onWorldSave(new WorldEvent.Save(remote));
        cs.onWorldSave(new WorldEvent.Save(nether));
        assertEquals(0, spy.dirtyCalls);
        cs.onWorldSave(new WorldEvent.Save(overworld));
        assertEquals(1, spy.dirtyCalls);
        cs.onWorldUnload(new WorldEvent.Unload(overworld));
    }

    @Test
    void commandsRejectUnloadedAndCorruptProtectedSavedData(@TempDir Path dir) throws IOException {
        ICommandSender sender = mock(ICommandSender.class);
        assertThrows(CommandException.class, () -> new CommandWirelessJoin().execute(null, sender, new String[] { "a", "b" }));
        assertThrows(CommandException.class, () -> new CommandWirelessLeave().execute(null, sender, new String[] { "a" }));

        Path eDat = dir.resolve(WirelessEnergySavedData.DATA_NAME + ".dat");
        Path cDat = dir.resolve(WirelessComputationSavedData.DATA_NAME + ".dat");
        Files.write(eDat, new byte[] { 1, 2, 3 });
        Files.write(cDat, new byte[] { 4, 5, 6 });
        WirelessEnergySavedData eCorrupt = WirelessEnergySavedData.loadFromDisk(eDat, null);
        WirelessComputationSavedData cCorrupt = WirelessComputationSavedData.loadFromDisk(cDat);
        assertTrue(eCorrupt.isCorruptProtected());
        assertTrue(cCorrupt.isCorruptProtected());

        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        assertFalse(WirelessEnergySavedData.loadOrCreate(remote).isCorruptProtected());
        assertFalse(WirelessComputationSavedData.loadOrCreate(remote).isCorruptProtected());
        LongDistanceTestWorld w = new LongDistanceTestWorld(false);
        w.setData(WirelessEnergySavedData.DATA_NAME, eCorrupt);
        w.setData(WirelessComputationSavedData.DATA_NAME, cCorrupt);
        assertSame(eCorrupt, WirelessEnergySavedData.loadOrCreate(w));
        assertSame(cCorrupt, WirelessComputationSavedData.loadOrCreate(w));

        assertThrows(CommandException.class, () -> new CommandWirelessJoin().execute(null, sender, new String[] { "a", "b" }));
        assertThrows(CommandException.class, () -> new CommandWirelessLeave().execute(null, sender, new String[] { "a" }));
        assertThrows(CommandException.class, () -> new CommandWirelessCleanup().execute(null, sender, new String[0]));
        assertThrows(CommandException.class, () -> new CommandWirelessComputeCleanup().execute(null, sender, new String[0]));
        assertThrows(CommandException.class, () -> new CommandWirelessSet().execute(null, sender, new String[] { "100" }));
    }

    private static final class SpyEnergyData extends WirelessEnergySavedData {
        int dirtyCalls;

        @Override
        public void markDirty() {
            dirtyCalls++;
            setDirty(true);
        }
    }

    private static final class SpyComputeData extends WirelessComputationSavedData {
        int dirtyCalls;

        @Override
        public void markDirty() {
            dirtyCalls++;
            setDirty(true);
        }
    }
}
