package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.util.TaskScheduler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.BRIDGE;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.ORIGIN;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.power;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageDeferredTopologyTest {

    private static final BlockPos TAIL = ORIGIN.east(7);
    private static final BlockPos DESTINATION = TAIL.south();

    private final TestWorld world = TestWorld.create();

    @AfterEach
    void disposeWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void bindsPendingChestWhenItsChunkReturnsAfterTheController() {
        var owner = extenderLine();
        var origin = world.chunk(ORIGIN);
        var destination = world.chunk(DESTINATION);
        origin.unloadQueued = true;
        var chest = putInChunk(world, destination, DESTINATION, chest());
        chest.onPlacement();
        assertFalse(chest.isConnected());
        assertTrue(origin.unloadQueued);

        destination.unloadQueued = true;
        origin.unloadQueued = false;
        owner.update();
        assertFalse(owner.containsStorage(DESTINATION));
        assertTrue(destination.unloadQueued);

        destination.unloadQueued = false;
        owner.update();
        assertEquals(ORIGIN, chest.getControllerPos());
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
    }

    @Test
    void chestLoadTriggersDiscoveryAfterTheControllerHasRefreshedTheChunk() {
        var owner = extenderLine();
        var origin = world.chunk(ORIGIN);
        var destination = world.chunk(DESTINATION);
        origin.unloadQueued = true;
        var chest = putInChunk(world, destination, DESTINATION, chest());
        chest.onPlacement();
        var savedChest = chest.writeToNBT(new NBTTagCompound());
        var savedOwner = owner.writeToNBT(new NBTTagCompound());
        destination.markLoaded(false);
        chest.onUnload();
        destination.getTileEntityMap().remove(DESTINATION);
        origin.markLoaded(false);
        owner.onUnload();

        origin.unloadQueued = false;
        origin.markLoaded(true);
        var restored = putInChunk(world, origin, ORIGIN, controller());
        restored.readFromNBT(savedOwner);
        restored.onLoad();
        destination.markLoaded(true);
        restored.update();
        assertFalse(restored.containsStorage(DESTINATION));

        var reloadedChest = putInChunk(world, destination, DESTINATION, chest());
        reloadedChest.readFromNBT(savedChest);
        reloadedChest.onLoad();
        assertEquals(ORIGIN, reloadedChest.getControllerPos());
        assertSame(reloadedChest, restored.getStorage(DESTINATION));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void reclaimsExtenderAfterItsOldControllerStopsClaimingIt(boolean replacementPresent) {
        var owner = extenderLine();
        var tail = owner.getStorage(TAIL);
        var bridge = world.chunk(BRIDGE);
        var origin = world.chunk(ORIGIN);
        bridge.unloadQueued = true;
        owner.onRemoval();
        origin.getTileEntityMap().remove(ORIGIN);
        if (replacementPresent) putInChunk(world, origin, ORIGIN, controller());
        assertEquals(ORIGIN, tail.getControllerPos());

        origin.unloadQueued = true;
        var next = putInChunk(world, world.chunk(DESTINATION), DESTINATION, controller());
        next.onPlacement();
        assertTrue(bridge.unloadQueued);
        assertFalse(next.containsStorage(TAIL));
        bridge.unloadQueued = false;
        next.update();
        assertTrue(origin.unloadQueued);
        assertFalse(next.containsStorage(TAIL));
        assertEquals(ORIGIN, tail.getControllerPos());

        origin.unloadQueued = false;
        next.update();
        assertSame(tail, next.getStorage(TAIL));
        assertEquals(DESTINATION, tail.getControllerPos());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void keepsAnExtenderReservedForItsExistingController(boolean ownerQueued) {
        var owner = extenderLine();
        var tail = owner.getStorage(TAIL);
        var origin = world.chunk(ORIGIN);
        origin.unloadQueued = ownerQueued;
        var next = putInChunk(world, world.chunk(DESTINATION), DESTINATION, controller());

        next.onPlacement();
        assertEquals(ownerQueued, origin.unloadQueued);
        assertNull(next.getStorage(TAIL));
        origin.unloadQueued = false;
        next.update();
        assertNull(next.getStorage(TAIL));
        assertTrue(owner.containsStorage(TAIL));
        assertEquals(ORIGIN, tail.getControllerPos());
    }

    private MetaTileEntityQuantumStorageController extenderLine() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        for (int x = BRIDGE.getX(); x <= TAIL.getX(); x++) {
            var position = new BlockPos(x, TAIL.getY(), TAIL.getZ());
            putInChunk(world, world.chunk(position), position, new MetaTileEntityQuantumExtender(id("bridge")));
        }
        power(world, owner);
        return owner;
    }
}
