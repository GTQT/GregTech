package gregtech.api.wireless;

import gregtech.common.wireless.WirelessSavedDataStore;
import gregtech.common.wireless.WirelessSavedDataStore.LoadOutcome;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WirelessSavedDataStorePublicApiTest {

    @Test
    void firstSaveLoadsTheOriginalPayload(@TempDir Path directory) throws IOException {
        Path primary = directory.resolve("state.dat");
        LoadOutcome absent = WirelessSavedDataStore.load(primary);
        assertEquals(WirelessSavedDataStore.STATUS_ABSENT, absent.getStatus());
        assertNull(absent.getData());

        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("revision", 1);
        WirelessSavedDataStore.saveAtomic(primary, payload);
        LoadOutcome loaded = WirelessSavedDataStore.load(primary);
        assertEquals(WirelessSavedDataStore.STATUS_LOADED_PRIMARY, loaded.getStatus());
        assertEquals(payload, loaded.getData());
        assertNull(loaded.getPrimaryError());
        assertNull(loaded.getBackupError());
    }

    @Test
    void corruptPrimaryRecoversThePreviousRevision(@TempDir Path directory) throws IOException {
        Path primary = directory.resolve("state.dat");
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("revision", 1);
        WirelessSavedDataStore.saveAtomic(primary, payload);
        payload.setInteger("revision", 2);
        WirelessSavedDataStore.saveAtomic(primary, payload);
        Files.write(primary, new byte[] { 1, 2, 3 });

        LoadOutcome recovered = WirelessSavedDataStore.load(primary);
        assertEquals(WirelessSavedDataStore.STATUS_RECOVERED_BACKUP, recovered.getStatus());
        assertNotNull(recovered.getData());
        assertEquals(1, recovered.getData().getInteger("revision"));
        assertNotNull(recovered.getPrimaryError());
        assertNull(recovered.getBackupError());
    }

    @Test
    void twoCorruptCopiesReturnNoDataAndPreserveBothFiles(@TempDir Path directory) throws IOException {
        Path primary = directory.resolve("state.dat");
        Path backup = WirelessSavedDataStore.backupPath(primary);
        assertEquals(directory.resolve("state.dat.bak"), backup);
        byte[] badPrimary = { 1, 2, 3 };
        byte[] badBackup = { 4, 5, 6 };
        Files.write(primary, badPrimary);
        Files.write(backup, badBackup);

        LoadOutcome corrupt = WirelessSavedDataStore.load(primary);
        assertEquals(WirelessSavedDataStore.STATUS_CORRUPT, corrupt.getStatus());
        assertNull(corrupt.getData());
        assertNotNull(corrupt.getPrimaryError());
        assertNotNull(corrupt.getBackupError());
        assertArrayEquals(badPrimary, Files.readAllBytes(primary));
        assertArrayEquals(badBackup, Files.readAllBytes(backup));
    }
}
