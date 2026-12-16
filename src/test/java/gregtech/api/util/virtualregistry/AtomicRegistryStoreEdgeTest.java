package gregtech.api.util.virtualregistry;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtomicRegistryStoreEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void tearDown() {
        VirtualEnderRegistry.endTestSession();
    }

    @Test
    void continuousTransfersAndMetadataEditsRespectBoundedSaveWindows(@TempDir Path dir) {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        for (int t = 0; t < 20; t++) VirtualEnderRegistry.onServerTick();
        VirtualEnderRegistry.awaitPendingIoForTest();
        long initialSubmits = VirtualEnderRegistry.getWriteSubmitCountForTest();

        for (int t = 0; t < 2000; t++) {
            chest.setStackInSlot(0, new ItemStack(Items.STICK, (t % 64) + 1));
            VirtualEnderRegistry.onServerTick();
            if (t == 900 || t == 1805) VirtualEnderRegistry.awaitPendingIoForTest();
        }
        VirtualEnderRegistry.awaitPendingIoForTest();
        long transferSubmits = VirtualEnderRegistry.getWriteSubmitCountForTest() - initialSubmits;
        assertTrue(transferSubmits >= 2 && transferSubmits <= 3, "Expected 2-3 checkpoints, got " + transferSubmits);

        long beforeMeta = VirtualEnderRegistry.getWriteSubmitCountForTest();
        for (int t = 0; t < 300; t++) {
            if (t % 10 == 0) chest.setDescription("edit-" + t);
            VirtualEnderRegistry.onServerTick();
            if (t % 100 == 0) VirtualEnderRegistry.awaitPendingIoForTest();
        }
        VirtualEnderRegistry.awaitPendingIoForTest();
        long metaSubmits = VirtualEnderRegistry.getWriteSubmitCountForTest() - beforeMeta;
        assertTrue(metaSubmits >= 2 && metaSubmits <= 4, "Expected 2-4 meta submits, got " + metaSubmits);
    }

    @Test
    void oversizedCandidateFallsBackToValidBackupAndOversizedWriteFailsWithoutOverwriting(@TempDir Path dir)
            throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").setDescription("ok");
        VirtualEnderRegistry.endTestSession();

        AtomicRegistryStore raw = new AtomicRegistryStore(dir, 1500L);
        assertFalse(raw.load().corrupted);
        NBTTagCompound bigger = buildMultiChestRoot(10);
        byte[] biggerBytes = toBytes(bigger);
        assertThrows(IOException.class, () -> raw.writeNextGeneration(biggerBytes, true));
        raw.writeNextGeneration(biggerBytes, false);
        raw.shutdown(5);

        VirtualEnderRegistry.beginTestSession(dir, 1500L);
        assertFalse(VirtualEnderRegistry.isCorrupted());
        VirtualChest recovered = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        assertNotNull(recovered);
        assertEquals("ok", recovered.getDescription());
    }

    @Test
    void invalidItemRecordAndWrongListTypeRejectCandidateAndRecoverFromBackup(@TempDir Path dir) throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest good = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        good.setDescription("valid-items");
        good.insertItem(0, new ItemStack(Items.DIAMOND, 4), false);
        VirtualEnderRegistry.endTestSession();

        AtomicRegistryStore raw = new AtomicRegistryStore(dir);
        assertFalse(raw.load().corrupted);
        raw.writeNextGeneration(toBytes(buildSingleChestRoot("EILink#00000001", "bad-item", true, false)), true);
        raw.shutdown(5);

        VirtualEnderRegistry.beginTestSession(dir);
        assertFalse(VirtualEnderRegistry.isCorrupted());
        assertEquals("valid-items",
                VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").getDescription());
        VirtualEnderRegistry.endTestSession();

        AtomicRegistryStore raw2 = new AtomicRegistryStore(dir);
        assertFalse(raw2.load().corrupted);
        raw2.writeNextGeneration(toBytes(buildSingleChestRoot("EILink#00000001", "bad-list", false, true)), true);
        raw2.shutdown(5);

        VirtualEnderRegistry.beginTestSession(dir);
        assertFalse(VirtualEnderRegistry.isCorrupted());
        assertEquals("valid-items",
                VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").getDescription());
    }

    @Test
    void offThreadSaveDefersToMainTickAndLowercaseNameCanonicalizes(@TempDir Path dir) {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest c = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000a");
        assertTrue(VirtualEnderRegistry.hasEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A"));
        long beforeMeta = VirtualEnderRegistry.getMetadataRevision();
        c.setDescription("direct-edit");
        assertEquals(beforeMeta + 1L, VirtualEnderRegistry.getMetadataRevision());

        VirtualEnderRegistry.requestWorldSaveForTest(false);
        assertEquals(0L, VirtualEnderRegistry.getWriteSubmitCountForTest());

        VirtualEnderRegistry.onServerTick();
        VirtualEnderRegistry.awaitPendingIoForTest();
        assertEquals(1L, VirtualEnderRegistry.getWriteSubmitCountForTest());
        assertEquals(VirtualEnderRegistry.getMetadataRevision(), VirtualEnderRegistry.getSavedMetadataRevisionForTest());
    }

    private static NBTTagCompound buildMultiChestRoot(int count) {
        NBTTagCompound itemsBucket = new NBTTagCompound();
        for (int i = 1; i <= count; i++) {
            String hex = VirtualEntry.formatColor(i);
            NBTTagCompound chestTag = new VirtualChest().serializeNBT();
            chestTag.setString("color", hex);
            chestTag.setString("description", "desc-" + i);
            itemsBucket.setTag("EILink#" + hex, chestTag);
        }
        NBTTagCompound pub = new NBTTagCompound();
        pub.setTag(EntryTypes.ENDER_ITEM.toString(), itemsBucket);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Public", pub);
        root.setTag("Private", new NBTTagCompound());
        return root;
    }

    private static NBTTagCompound buildSingleChestRoot(String name, String desc, boolean badItemId, boolean wrongList) {
        NBTTagCompound chestTag = new VirtualChest().serializeNBT();
        chestTag.setString("color", name.substring(name.indexOf('#') + 1));
        chestTag.setString("description", desc);
        NBTTagCompound handler = chestTag.getCompoundTag("handler");
        if (badItemId) {
            NBTTagList items = new NBTTagList();
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("Slot", 0);
            entry.setString("id", "gregtech:nonexistent_item_xyz");
            entry.setByte("Count", (byte) 1);
            items.appendTag(entry);
            handler.setTag("Items", items);
        } else if (wrongList) {
            NBTTagList badList = new NBTTagList();
            badList.appendTag(new NBTTagInt(42));
            handler.setTag("Items", badList);
        }
        NBTTagCompound itemsBucket = new NBTTagCompound();
        itemsBucket.setTag(name, chestTag);
        NBTTagCompound pub = new NBTTagCompound();
        pub.setTag(EntryTypes.ENDER_ITEM.toString(), itemsBucket);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Public", pub);
        root.setTag("Private", new NBTTagCompound());
        return root;
    }

    private static byte[] toBytes(NBTTagCompound tag) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(baos)) {
            CompressedStreamTools.write(tag, dos);
        }
        return baos.toByteArray();
    }
}
