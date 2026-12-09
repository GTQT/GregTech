package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.util.TaskScheduler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.hatch;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageTopologyAndPendingTest {

    static final BlockPos ORIGIN = new BlockPos(15, 64, 15);
    static final BlockPos BRIDGE = ORIGIN.east();
    static final BlockPos FAR = BRIDGE.south();

    private final TestWorld world = TestWorld.create();

    @AfterEach
    void disposeWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void controllerReloadRetainsChestUntilTheMissingBridgeIsConfirmed() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        bridge(BRIDGE);
        var chest = putInChunk(world, world.chunk(FAR), FAR, chest());
        chest.getTypeValue().insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
        power(world, owner);
        NBTTagCompound saved = owner.writeToNBT(new NBTTagCompound());
        world.chunk(BRIDGE).markLoaded(false);
        world.chunk(BRIDGE).getTileEntityMap().remove(BRIDGE);
        owner.onUnload();
        var restored = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        restored.readFromNBT(saved);
        restored.onLoad();
        assertTrue(restored.containsStorage(FAR));
        assertTrue(restored.getHandler().extractItem(0, 1, false).isEmpty());
        world.chunk(BRIDGE).markLoaded(true);
        assertTrue(restored.getHandler().extractItem(0, 1, false).isEmpty());
        assertFalse(restored.containsStorage(FAR));
        assertNull(chest.getControllerPos());
        assertEquals(3, chest.getTypeValue().getStackInSlot(0).getCount());
    }

    @Test
    void queuedBridgeKeepsFarChunkOwnershipAndRestoresActiveSlotsWithoutCallbacks() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        bridge(BRIDGE);
        var chest = putInChunk(world, world.chunk(FAR), FAR, chest());
        power(world, owner);
        var cached = owner.getHandler().getItemDelegate();
        int slots = cached.getSlots();
        assertTrue(slots > 0);

        world.chunk(BRIDGE).unloadQueued = true;
        assertFalse(owner.isActiveStorage(FAR));
        assertTrue(owner.containsStorage(FAR));
        assertEquals(ORIGIN, chest.getControllerPos());
        assertEquals(0, cached.getSlots());
        assertTrue(world.chunk(BRIDGE).unloadQueued);

        world.chunk(BRIDGE).unloadQueued = false;
        assertSame(chest, owner.getStorage(FAR));
        assertEquals(slots, cached.getSlots());
    }

    @Test
    void newlyPlacedChestPrefersReachableControllerToInactiveExtender() {
        var disconnected = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        bridge(BRIDGE);
        bridge(FAR);
        disconnected.rebuildNetwork();
        world.chunk(BRIDGE).unloadQueued = true;
        BlockPos newChestPos = FAR.south();
        BlockPos reachablePos = newChestPos.east();
        var reachable = putInChunk(world, world.chunk(reachablePos), reachablePos, controller());
        var chest = putInChunk(world, world.chunk(newChestPos), newChestPos, chest());
        chest.onPlacement();

        assertSame(reachable, chest.getQuantumController());
        assertTrue(disconnected.containsStorage(FAR));
        assertFalse(disconnected.containsStorage(newChestPos));
        assertTrue(world.chunk(BRIDGE).unloadQueued);
    }

    @Test
    void directQueuedControllerBindsChestAfterCancellation() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        power(world, owner);
        var queued = world.chunk(ORIGIN);
        queued.unloadQueued = true;
        var chest = putInChunk(world, world.chunk(BRIDGE), BRIDGE, chest());
        chest.onPlacement();

        assertFalse(chest.isConnected());
        assertTrue(queued.unloadQueued);
        queued.unloadQueued = false;
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
        assertSame(owner, chest.getQuantumController());
    }

    @Test
    void queuedControllerBindsChestThroughOnlineExtendersAfterCancellation() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        for (int x = 16; x <= 20; x++) bridge(new BlockPos(x, ORIGIN.getY(), ORIGIN.getZ()));
        power(world, owner);
        var queued = world.chunk(ORIGIN);
        queued.unloadQueued = true;
        BlockPos chestPos = ORIGIN.east(6);
        var chest = putInChunk(world, world.chunk(chestPos), chestPos, chest());
        chest.onPlacement();

        assertFalse(chest.isConnected());
        assertTrue(queued.unloadQueued);
        queued.unloadQueued = false;
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
        assertSame(owner, chest.getQuantumController());
    }

    @Test
    void queuedExtenderRegistersPendingChestForItsOnlineController() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        bridge(BRIDGE);
        power(world, owner);
        var queued = world.chunk(BRIDGE);
        queued.unloadQueued = true;
        var chest = putInChunk(world, world.chunk(FAR), FAR, chest());
        chest.onPlacement();

        assertFalse(chest.isConnected());
        assertTrue(queued.unloadQueued);
        queued.unloadQueued = false;
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
        assertSame(owner, chest.getQuantumController());
    }

    @Test
    void controllerLoadingBeforeTheBridgeCallbackKeepsItsDormantMembers() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        var bridge = bridge(BRIDGE);
        var chest = putInChunk(world, world.chunk(FAR), FAR, chest());
        power(world, owner);
        world.chunk(BRIDGE).markLoaded(false);
        bridge.onUnload();
        owner.onUnload();
        world.chunk(BRIDGE).markLoaded(true);
        owner.onLoad();

        assertTrue(owner.containsStorage(FAR));
        assertNull(owner.getStorage(FAR));
        bridge.onLoad();
        assertSame(chest, owner.getStorage(FAR));
        assertSame(owner, chest.getQuantumController());
    }

    private MetaTileEntityQuantumExtender bridge(BlockPos pos) {
        return putInChunk(world, world.chunk(pos), pos, new MetaTileEntityQuantumExtender(id("bridge")));
    }

    static void power(TestWorld world, MetaTileEntityQuantumStorageController owner) {
        BlockPos pos = owner.getPos().up();
        putInChunk(world, world.chunk(pos), pos, hatch()).getTypeValue().insertEnergy(2000);
        owner.update();
        assertTrue(owner.isPowered());
    }
}
