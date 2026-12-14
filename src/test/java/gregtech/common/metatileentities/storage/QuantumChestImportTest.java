package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumChestImportTest {

    private static final BlockPos POS = new BlockPos(6, 64, 6);

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void trackingChestAcceptsRefillsAfterTheOnlyPhysicalStackWasRemoved(boolean input) {
        try (var world = new QuantumTestWorld()) {
            var server = QuantumStorageTestHarness.newChest();
            var mirror = QuantumStorageTestHarness.newChest();
            var sender = world.place(POS, server);
            var receiver = world.place(POS.east(), mirror);
            var source = input ? server.getImportItems() : server.getExportItems();
            var iron = new ItemStack(Items.IRON_INGOT, 8).setStackDisplayName("Reserved");
            source.setStackInSlot(0, iron.copy());
            world.resetDirtyCounts();
            server.setLocked(true);
            assertEquals(1, world.dirtyCount(POS));
            assertEquals(8, source.extractItem(0, 8, false).getCount());

            receiver.onDataPacket(null, sender.getUpdatePacket());
            mirror.setLocked(true); // Opening the UI sends the same flag again.
            assertEquals(0, world.dirtyCount(POS.east()));
            var serverSlot = new ModularSlot(server.getImportItems(), 0);
            var clientSlot = new ModularSlot(mirror.getImportItems(), 0);
            assertEquals(64, serverSlot.getItemStackLimit(iron));
            assertEquals(64, clientSlot.getItemStackLimit(iron));
            assertEquals(0, clientSlot.getItemStackLimit(new ItemStack(Items.IRON_INGOT)));
        }
    }

    @Test
    void switchingSamplesAndUnlockingSyncEachChangeOnce() {
        try (var world = new QuantumTestWorld()) {
            var server = QuantumStorageTestHarness.newChest();
            var mirror = QuantumStorageTestHarness.newChest();
            var sender = world.place(POS, server);
            var receiver = world.place(POS.east(), mirror);
            var iron = new ItemStack(Items.IRON_INGOT);
            var gold = new ItemStack(Items.GOLD_INGOT);
            server.setLocked(iron);
            receiver.onDataPacket(null, sender.getUpdatePacket());
            assertTrue(mirror.matchesLock(iron));
            world.resetDirtyCounts();
            server.setLocked(gold);
            server.setLocked(gold.copy());
            receiver.onDataPacket(null, sender.getUpdatePacket());
            assertEquals(1, world.dirtyCount(POS));
            assertTrue(mirror.matchesLock(gold));
            assertFalse(mirror.matchesLock(iron));
            server.setLocked(false);
            receiver.onDataPacket(null, sender.getUpdatePacket());
            assertFalse(mirror.isLocked());
            assertTrue(mirror.matchesLock(iron));
            assertEquals(2, world.dirtyCount(POS));
            assertEquals(0, world.dirtyCount(POS.east()));
        }
    }

    @Test
    void explicitEmptyLockReplacesTheSampleInferredFromALegacyFlag() {
        try (var world = new QuantumTestWorld()) {
            var server = QuantumStorageTestHarness.newChest();
            var mirror = QuantumStorageTestHarness.newChest();
            var sender = world.place(POS, server);
            var receiver = world.place(POS.east(), mirror);
            var iron = new ItemStack(Items.IRON_INGOT);
            mirror.getExportItems().setStackInSlot(0, iron.copy());
            var legacy = new PacketBuffer(Unpooled.buffer());
            try {
                legacy.writeBoolean(true);
                mirror.receiveCustomData(GregtechDataCodes.LOCK_FILL, legacy);
            } finally {
                legacy.release();
            }
            assertTrue(mirror.isLocked());
            assertTrue(mirror.matchesLock(iron));
            server.setLocked(iron);
            server.setLocked(false);
            server.setLocked(true);
            receiver.onDataPacket(null, sender.getUpdatePacket());
            mirror.setLocked(true);
            assertTrue(mirror.isLocked());
            assertFalse(server.matchesLock(iron));
            assertFalse(mirror.matchesLock(iron));
        }
    }

    @Test
    void newTrackerGetsSavedLockAfterThePhysicalSlotWasEmptied() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var iron = new ItemStack(Items.IRON_INGOT).setStackDisplayName("Reserved");
            chest.getExportItems().setStackInSlot(0, iron.copy());
            chest.setLocked(true);
            chest.getExportItems().extractItem(0, 1, false);
            var reloaded = QuantumStorageTestHarness.newChest();
            reloaded.readFromNBT(chest.writeToNBT(new NBTTagCompound()));
            var mirror = QuantumStorageTestHarness.newChest();
            var initial = new PacketBuffer(Unpooled.buffer());
            try {
                reloaded.writeInitialSyncData(initial);
                mirror.receiveInitialSyncData(initial);
                assertEquals(0, initial.readableBytes());
            } finally {
                initial.release();
            }
            assertTrue(mirror.matchesLock(iron));
            assertFalse(mirror.matchesLock(new ItemStack(Items.IRON_INGOT)));
        }
    }

    @Test
    void lockBeforeFirstTickCopiesThePendingItemWithItsTags() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var iron = new ItemStack(Items.IRON_INGOT, 8).setStackDisplayName("Pending");
            chest.getImportItems().setStackInSlot(0, iron.copy());
            chest.setLocked(true);
            chest.getImportItems().extractItem(0, 8, false);
            assertTrue(chest.matchesLock(iron));
            assertFalse(chest.matchesLock(new ItemStack(Items.IRON_INGOT)));
            var saved = chest.writeToNBT(new NBTTagCompound());
            assertEquals(1, new ItemStack(saved.getCompoundTag("LockedStack")).getCount());
        }
    }

    @Test
    void directImportUsesEmptyOutputBeforeVoiding() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            int capacity = (int) chest.getMaxStoredItems();
            var storage = chest.getTypeValue();
            storage.insertItem(1, new ItemStack(Items.IRON_INGOT, capacity), false);
            chest.setVoiding(true);
            var input = new ItemStack(Items.IRON_INGOT, 8);
            assertTrue(chest.getImportItems().insertItem(0, input.copy(), true).isEmpty());
            assertTrue(storage.getStackInSlot(0).isEmpty());
            assertTrue(chest.getImportItems().insertItem(0, input.copy(), false).isEmpty());
            assertEquals(capacity, storage.getStackInSlot(1).getCount());
            assertTrue(ItemStack.areItemStacksEqual(input, storage.getStackInSlot(0)));
        }
    }

    @Test
    void missingLockTypeOnReloadUsesPendingInput() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            var iron = new ItemStack(Items.IRON_INGOT, 8);
            chest.getImportItems().setStackInSlot(0, iron.copy());
            NBTTagCompound saved = chest.writeToNBT(new NBTTagCompound());
            saved.setBoolean("IsLocked", true);
            chest.readFromNBT(saved);
            assertTrue(chest.matchesLock(iron));
            assertTrue(ItemStack.areItemStacksEqual(iron, chest.getImportItems().getStackInSlot(0)));
        }
    }
}
