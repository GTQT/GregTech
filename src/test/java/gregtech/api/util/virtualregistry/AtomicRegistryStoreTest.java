package gregtech.api.util.virtualregistry;

import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtomicRegistryStoreTest {

    private static final UUID OWNER = new UUID(10L, 20L);

    @BeforeAll static void bootstrap() { Bootstrap.register(); }
    @AfterEach void tearDown() { VirtualEnderRegistry.endTestSession(); }

    @Test
    void twoGenerationWritesAlternateSlotsAndReloadLatest(@TempDir Path dir) {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        chest.setDescription("iron-line");
        chest.insertItem(0, new ItemStack(Items.IRON_INGOT, 12), false);
        VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_FLUID, "EFLink#00123456")
                .fill(new FluidStack(FluidRegistry.WATER, 2500), true);
        VirtualEnderRegistry.endTestSession();
        assertTrue(Files.exists(dir.resolve(AtomicRegistryStore.PRIMARY_FILE_NAME)));
        assertFalse(Files.exists(dir.resolve(AtomicRegistryStore.BACKUP_FILE_NAME)));

        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest reloaded = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        VirtualTank reloadedTank = VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_FLUID, "EFLink#00123456");
        assertNotNull(reloaded);
        assertEquals("iron-line", reloaded.getDescription());
        assertEquals(12, reloaded.getStackInSlot(0).getCount());
        assertNotNull(reloadedTank);
        assertEquals(2500, reloadedTank.getFluidAmount());
        VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#00000001",
                reloaded.getEntryId(), reloaded.getDescriptionRevision(), "iron-main");
        VirtualEnderRegistry.endTestSession();

        assertTrue(Files.exists(dir.resolve(AtomicRegistryStore.BACKUP_FILE_NAME)));
        VirtualEnderRegistry.beginTestSession(dir);
        assertEquals("iron-main",
                VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").getDescription());
    }

    @Test
    void recoversFromBackupWhenPrimaryTruncatedAndReplacesCorruptSlotNext(@TempDir Path dir) throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A").setDescription("gen1");
        VirtualEnderRegistry.endTestSession();
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest gen2 = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A");
        assertNotNull(gen2);
        VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#0000000A",
                gen2.getEntryId(), gen2.getDescriptionRevision(), "gen2");
        VirtualEnderRegistry.endTestSession();
        Path primary = dir.resolve(AtomicRegistryStore.PRIMARY_FILE_NAME);
        Path backup = dir.resolve(AtomicRegistryStore.BACKUP_FILE_NAME);
        byte[] backupBefore = Files.readAllBytes(backup);
        Files.write(primary, new byte[0]);
        VirtualEnderRegistry.beginTestSession(dir);
        assertFalse(VirtualEnderRegistry.isCorrupted());
        VirtualChest recovered = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A");
        assertNotNull(recovered);
        assertEquals("gen2", recovered.getDescription());
        VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#0000000A",
                recovered.getEntryId(), recovered.getDescriptionRevision(), "gen3");
        VirtualEnderRegistry.endTestSession();
        assertArrayEquals(backupBefore, Files.readAllBytes(backup));
        assertTrue(Files.size(primary) > 24);
        VirtualEnderRegistry.beginTestSession(dir);
        assertEquals("gen3",
                VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A").getDescription());
    }

    @Test
    void bothFilesCorruptEntersFailClosedFaultStateAndRefusesEmptyOverwrite(@TempDir Path dir) throws IOException {
        Path primary = dir.resolve(AtomicRegistryStore.PRIMARY_FILE_NAME);
        Path backup = dir.resolve(AtomicRegistryStore.BACKUP_FILE_NAME);
        byte[] corruptA = new byte[] { 1, 2, 3, 4 };
        byte[] corruptB = new byte[] { 5, 6, 7, 8, 9 };
        Files.write(primary, corruptA);
        Files.write(backup, corruptB);

        VirtualEnderRegistry.beginTestSession(dir);
        assertTrue(VirtualEnderRegistry.isCorrupted());
        assertFalse(VirtualEnderRegistry.isServerSessionActive(null));
        assertThrows(IllegalStateException.class,
                () -> VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001"));
        for (int i = 0; i < 120; i++) {
            VirtualEnderRegistry.onServerTick();
        }
        VirtualEnderRegistry.endTestSession();

        assertArrayEquals(corruptA, Files.readAllBytes(primary));
        assertArrayEquals(corruptB, Files.readAllBytes(backup));
    }

    @Test
    void rejectsMalformedNbtStructureAndFallsBackToValidBackup(@TempDir Path dir) throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001")
                .setDescription("good-gen1");
        VirtualEnderRegistry.endTestSession();

        AtomicRegistryStore rawStore = new AtomicRegistryStore(dir);
        assertFalse(rawStore.load().corrupted);
        NBTTagCompound badRoot = new NBTTagCompound();
        NBTTagCompound pub = new NBTTagCompound();
        NBTTagCompound items = new NBTTagCompound();
        NBTTagCompound badChest = new VirtualChest(8).serializeNBT();
        badChest.setString("color", "00000001");
        items.setTag("EILink#00000001", badChest);
        pub.setTag(EntryTypes.ENDER_ITEM.toString(), items);
        badRoot.setTag("Public", pub);
        badRoot.setTag("Private", new NBTTagCompound());
        rawStore.writeNextGeneration(toUncompressedBytes(badRoot));
        rawStore.shutdown(5);

        VirtualEnderRegistry.beginTestSession(dir);
        assertFalse(VirtualEnderRegistry.isCorrupted());
        assertEquals("good-gen1", VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001")
                .getDescription());
    }

    @Test
    void debounceMaxWaitAndContentCeilingScheduleWithoutIdleWrites(@TempDir Path dir) throws Exception {
        VirtualEnderRegistry.beginTestSession(dir);
        for (int i = 0; i < 1000; i++) VirtualEnderRegistry.onServerTick();
        assertEquals(0L, maxGenerationOnDisk(dir));

        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000002");
        for (int i = 0; i < 19; i++) VirtualEnderRegistry.onServerTick();
        assertEquals(0L, maxGenerationOnDisk(dir));

        VirtualEnderRegistry.onServerTick();
        assertEquals(1L, awaitGenerationOnDisk(dir, 1L));

        chest.insertItem(0, new ItemStack(Items.STICK, 3), false);
        for (int i = 0; i < 899; i++) VirtualEnderRegistry.onServerTick();
        assertEquals(1L, maxGenerationOnDisk(dir));

        VirtualEnderRegistry.onServerTick();
        assertEquals(2L, awaitGenerationOnDisk(dir, 2L));
    }

    static long maxGenerationOnDisk(Path dir) throws IOException {
        return Math.max(readGeneration(dir.resolve(AtomicRegistryStore.PRIMARY_FILE_NAME)),
                readGeneration(dir.resolve(AtomicRegistryStore.BACKUP_FILE_NAME)));
    }

    static long awaitGenerationOnDisk(Path dir, long targetGen) throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (System.nanoTime() < deadline) {
            long gen = maxGenerationOnDisk(dir);
            if (gen >= targetGen) return gen;
            Thread.sleep(5L);
        }
        return maxGenerationOnDisk(dir);
    }

    private static long readGeneration(Path file) throws IOException {
        if (!Files.exists(file) || Files.size(file) < 24) return 0L;
        return ByteBuffer.wrap(Files.readAllBytes(file), 8, 8).getLong();
    }

    static byte[] toUncompressedBytes(NBTTagCompound tag) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(baos)) { CompressedStreamTools.write(tag, dos); }
        return baos.toByteArray();
    }
}
