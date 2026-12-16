package gregtech.api.util.virtualregistry;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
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

import static gregtech.api.util.virtualregistry.AtomicRegistryStoreTest.awaitGenerationOnDisk;
import static gregtech.api.util.virtualregistry.AtomicRegistryStoreTest.maxGenerationOnDisk;
import static gregtech.api.util.virtualregistry.AtomicRegistryStoreTest.toUncompressedBytes;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtomicRegistryStoreEdgeTest {

    @BeforeAll static void bootstrap() { Bootstrap.register(); }
    @AfterEach void tearDown() { VirtualEnderRegistry.endTestSession(); }

    @Test
    void continuousTransfersAndMetadataEditsRespectBoundedSaveWindows(@TempDir Path dir) throws Exception {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        for (int t = 0; t < 20; t++) VirtualEnderRegistry.onServerTick();
        long genAfterCreate = awaitGenerationOnDisk(dir, 1L);

        for (int t = 0; t < 2000; t++) {
            chest.setStackInSlot(0, new ItemStack(Items.STICK, (t % 64) + 1));
            VirtualEnderRegistry.onServerTick();
            if (t == 900) awaitGenerationOnDisk(dir, genAfterCreate + 1L);
            if (t == 1805) awaitGenerationOnDisk(dir, genAfterCreate + 2L);
        }
        long transferGens = maxGenerationOnDisk(dir) - genAfterCreate;
        assertTrue(transferGens >= 2 && transferGens <= 3, "Expected 2-3 checkpoints, got " + transferGens);

        long beforeMeta = maxGenerationOnDisk(dir);
        for (int t = 0; t < 300; t++) {
            if (t % 10 == 0) chest.setDescription("edit-" + t);
            VirtualEnderRegistry.onServerTick();
            if (t == 100) awaitGenerationOnDisk(dir, beforeMeta + 1L);
            if (t == 210) awaitGenerationOnDisk(dir, beforeMeta + 2L);
        }
        long metaGens = maxGenerationOnDisk(dir) - beforeMeta;
        assertTrue(metaGens >= 2 && metaGens <= 4, "Expected 2-4 meta submits, got " + metaGens);
    }

    @Test
    void oversizedAndDeepNbtCandidatesFallBackToValidBackupAndRejectOversizedWrites(@TempDir Path dir)
            throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").setDescription("ok");
        VirtualEnderRegistry.endTestSession();

        byte[] biggerBytes = toUncompressedBytes(buildMultiChestRoot(10));
        AtomicRegistryStore tight = new AtomicRegistryStore(dir, 1500L);
        assertFalse(tight.load().corrupted);
        assertThrows(IOException.class, () -> tight.writeNextGeneration(biggerBytes));
        tight.shutdown(5);

        AtomicRegistryStore generous = new AtomicRegistryStore(dir, 100_000L);
        assertFalse(generous.load().corrupted);
        generous.writeNextGeneration(biggerBytes);
        generous.shutdown(5);

        AtomicRegistryStore tightReload = new AtomicRegistryStore(dir, 1500L);
        AtomicRegistryStore.LoadResult res = tightReload.load();
        tightReload.shutdown(5);
        assertFalse(res.corrupted);
        assertEquals("ok", res.registries.get(null).getEntry(EntryTypes.ENDER_ITEM, "EILink#00000001").getDescription());

        byte[] deepBytes = buildDeepNbtBytes(520);
        AtomicRegistryStore checkDepth = new AtomicRegistryStore(dir);
        assertFalse(checkDepth.load().corrupted);
        assertThrows(IOException.class, () -> checkDepth.writeNextGeneration(deepBytes));
        checkDepth.shutdown(5);
    }

    @Test
    void invalidItemRecordNonByteCountAndWrongListTypeRecoverFromBackup(@TempDir Path dir) throws IOException {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest good = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        good.setDescription("valid-items");
        good.insertItem(0, new ItemStack(Items.DIAMOND, 4), false);
        VirtualEnderRegistry.endTestSession();

        for (int mode = 0; mode < 3; mode++) {
            AtomicRegistryStore raw = new AtomicRegistryStore(dir);
            assertFalse(raw.load().corrupted);
            raw.writeNextGeneration(toUncompressedBytes(buildCorruptChestRoot("EILink#00000001", mode)));
            raw.shutdown(5);

            VirtualEnderRegistry.beginTestSession(dir);
            assertFalse(VirtualEnderRegistry.isCorrupted());
            assertEquals("valid-items",
                    VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001").getDescription());
            VirtualEnderRegistry.endTestSession();
        }
    }

    @Test
    void lowercaseNameCanonicalizesAndDirectDescriptionTriggersSave(@TempDir Path dir) throws Exception {
        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest c = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000a");
        assertTrue(VirtualEnderRegistry.hasEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A"));
        for (int i = 0; i < 20; i++) VirtualEnderRegistry.onServerTick();
        assertEquals(1L, awaitGenerationOnDisk(dir, 1L));

        c.setDescription("direct-edit");
        for (int i = 0; i < 20; i++) VirtualEnderRegistry.onServerTick();
        assertEquals(2L, awaitGenerationOnDisk(dir, 2L));
        VirtualEnderRegistry.endTestSession();

        VirtualEnderRegistry.beginTestSession(dir);
        VirtualChest reloaded = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#0000000A");
        assertNotNull(reloaded);
        assertEquals("direct-edit", reloaded.getDescription());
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
        return wrapPublicItems(itemsBucket);
    }

    private static NBTTagCompound buildCorruptChestRoot(String name, int mode) {
        NBTTagCompound chestTag = new VirtualChest().serializeNBT();
        chestTag.setString("color", name.substring(name.indexOf('#') + 1));
        NBTTagCompound handler = chestTag.getCompoundTag("handler");
        if (mode == 0 || mode == 1) {
            NBTTagList items = new NBTTagList();
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("Slot", 0);
            entry.setString("id", mode == 0 ? "gregtech:nonexistent_item_xyz" : "minecraft:diamond");
            if (mode == 0) entry.setByte("Count", (byte) 1);
            else entry.setInteger("Count", 257);
            items.appendTag(entry);
            handler.setTag("Items", items);
        } else {
            NBTTagList badList = new NBTTagList();
            badList.appendTag(new NBTTagInt(42));
            handler.setTag("Items", badList);
        }
        NBTTagCompound itemsBucket = new NBTTagCompound();
        itemsBucket.setTag(name, chestTag);
        return wrapPublicItems(itemsBucket);
    }

    private static NBTTagCompound wrapPublicItems(NBTTagCompound itemsBucket) {
        NBTTagCompound pub = new NBTTagCompound();
        pub.setTag(EntryTypes.ENDER_ITEM.toString(), itemsBucket);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Public", pub);
        root.setTag("Private", new NBTTagCompound());
        return root;
    }

    private static byte[] buildDeepNbtBytes(int depth) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(baos)) {
            dos.writeByte(10);
            dos.writeUTF("");
            for (int i = 0; i < depth; i++) {
                dos.writeByte(10);
                dos.writeUTF("n");
            }
            for (int i = 0; i <= depth; i++) dos.writeByte(0);
        }
        return baos.toByteArray();
    }
}
