package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IQuantumStorage.Type;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest;
import gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.TestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.CONTROLLER;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.EAST;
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
class QuantumStorageUnloadQueueAndPlacementTest {

    private final TestWorld world = new TestWorld();

    @AfterEach
    void disposeWorld() {
        world.dispose();
    }

    @Test
    void placingMovedChestRestoresItsOriginalControllerAndSlots() {
        var owner = world.place(CONTROLLER, controller());
        var original = world.place(EAST, chest());
        world.place(CONTROLLER.up(), hatch()).getTypeValue().insertEnergy(2000);
        owner.update();
        var slots = owner.getHandler().getItemDelegate();
        int originalSlots = slots.getSlots();
        assertTrue(originalSlots > 0);
        NBTTagCompound saved = original.writeToNBT(new NBTTagCompound());
        world.remove(EAST);
        assertEquals(0, slots.getSlots());
        var placed = world.place(EAST, chest());
        placed.readFromNBT(saved);
        assertTrue(placed.isConnected());
        placed.onPlacement();
        assertSame(owner, placed.getQuantumController());
        assertEquals(originalSlots, slots.getSlots());
    }

    @Test
    void placingMovedMembersRebindsTheirSavedOwnershipToAnAdjacentController() {
        var first = world.place(CONTROLLER, controller());
        var originalChest = world.place(EAST, chest());
        var originalHatch = world.place(CONTROLLER.up(), hatch());
        originalHatch.getTypeValue().insertEnergy(2000);
        first.update();
        NBTTagCompound savedChest = originalChest.writeToNBT(new NBTTagCompound());
        NBTTagCompound savedHatch = originalHatch.writeToNBT(new NBTTagCompound());
        world.remove(EAST);
        world.remove(CONTROLLER.up());
        BlockPos destination = CONTROLLER.south(6);
        var second = world.place(destination, controller());
        var placedChest = world.place(destination.east(), chest());
        var placedHatch = world.place(destination.up(), hatch());
        placedChest.readFromNBT(savedChest);
        placedHatch.readFromNBT(savedHatch);
        placedChest.onPlacement();
        placedHatch.onPlacement();
        second.update();
        assertSame(second, placedChest.getQuantumController());
        assertSame(second, placedHatch.getQuantumController());
        assertTrue(second.getHandler().getSlots() > 0);
        assertEquals(1, second.getCount(Type.ENERGY));
        assertEquals(0, first.getCount(Type.ITEM));
        assertEquals(0, first.getCount(Type.ENERGY));
    }

    @Test
    void controllerReloadPreservesTheOfflineChestBeforeACompetingControllerCanClaimIt() {
        BlockPos chestPos = new BlockPos(15, 64, 16);
        BlockPos firstPos = chestPos.east();
        var first = world.place(firstPos, controller());
        var second = world.place(chestPos.north(), controller());
        var original = world.place(chestPos, chest());
        first.rebuildNetwork();
        NBTTagCompound savedFirst = first.writeToNBT(new NBTTagCompound());
        NBTTagCompound savedChest = original.writeToNBT(new NBTTagCompound());
        world.unload(chestPos);
        world.unload(firstPos);
        var restored = world.reload(firstPos, controller(), savedFirst);
        assertTrue(restored.containsStorage(chestPos));
        assertNull(restored.getStorage(chestPos));
        assertEquals(0, restored.getEnergyUsage());
        var reloadedChest = world.reload(chestPos, chest(), savedChest);
        second.rebuildNetwork();
        assertSame(restored, reloadedChest.getQuantumController());
        assertSame(reloadedChest, restored.getStorage(chestPos));
        assertFalse(second.containsStorage(chestPos));
    }

    @Test
    void controllerReloadDropsOfflineMembersBeyondAMissingBridge() {
        BlockPos chestPos = EAST;
        BlockPos bridgePos = chestPos.west();
        BlockPos ownerPos = bridgePos.west();
        var owner = world.place(ownerPos, controller());
        world.place(bridgePos, new MetaTileEntityQuantumExtender(id("bridge")));
        world.place(chestPos, chest());
        owner.rebuildNetwork();
        assertTrue(owner.containsStorage(chestPos));
        NBTTagCompound saved = owner.writeToNBT(new NBTTagCompound());
        world.unload(chestPos);
        world.unload(ownerPos);
        var restored = world.reload(ownerPos, controller(), saved);
        assertFalse(restored.containsStorage(chestPos));
        assertFalse(restored.containsStorage(bridgePos));
        assertEquals(0, restored.getEnergyUsage());
    }

    @Test
    void proxyDisconnectionRefreshesTileNeighborsWithoutRedstoneBroadcasts() {
        BlockPos proxyPos = new BlockPos(13, 64, 16);
        BlockPos lampPos = proxyPos.east();
        BlockPos comparatorPos = proxyPos.down();
        BlockPos machinePos = proxyPos.west();
        var owner = world.place(proxyPos.north(2), controller());
        world.place(proxyPos.north(), new MetaTileEntityQuantumExtender(id("bridge")));
        var proxy = world.place(proxyPos, new MetaTileEntityQuantumProxy(id("proxy")));
        world.place(machinePos, chest());
        world.watchPipe(proxyPos.up());
        world.place(comparatorPos, chest());
        world.states.put(lampPos, Blocks.REDSTONE_LAMP.getDefaultState());
        world.states.put(lampPos.east(), Blocks.STONE.getDefaultState());
        world.states.put(comparatorPos, new BlockRedstoneComparator(false) {
            @Override
            public void onNeighborChange(IBlockAccess access, BlockPos pos, BlockPos neighbor) {
                world.notifications.add(pos);
            }
        }.getDefaultState());
        world.states.put(machinePos, new Block(Material.ROCK) {
            @Override
            public void onNeighborChange(IBlockAccess access, BlockPos pos, BlockPos neighbor) {
                world.notifications.add(pos);
            }
        }.getDefaultState());
        owner.rebuildNetwork();
        world.notifications.clear();
        proxy.setDisconnected();
        assertEquals(ImmutableSet.of(machinePos, proxyPos.up()), world.notifications);
    }

    @Test
    void queuedChunksStayOfflineWithoutAnUnloadCancellationFromQuantumLookups() {
        var server = LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld.create();
        var controllerChunk = server.chunk(CONTROLLER);
        var memberChunk = server.chunk(EAST);
        var owner = putInChunk(server, controllerChunk, CONTROLLER, controller());
        var chest = putInChunk(server, memberChunk, EAST, chest());
        var hatch = putInChunk(server, memberChunk, EAST.up(), hatch());
        hatch.getTypeValue().insertEnergy(2000);
        owner.update();
        memberChunk.unloadQueued = true;
        owner.rebuildNetwork();
        assertTrue(memberChunk.unloadQueued);
        assertEquals(0, owner.getHandler().getSlots());
        assertEquals(0, owner.getEnergyUsage());
        memberChunk.unloadQueued = false;
        owner.update();
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
        controllerChunk.unloadQueued = true;
        assertNull(chest.getQuantumController());
        chest.onRemoval();
        memberChunk.getTileEntityMap().remove(EAST);
        assertTrue(controllerChunk.unloadQueued);
        controllerChunk.unloadQueued = false;
        assertEquals(0, owner.getHandler().getSlots());
        controllerChunk.unloadQueued = true;
        putInChunk(server, memberChunk, EAST, chest()).tryFindNetwork();
        chest.onUnload();
        hatch.onUnload();
        assertTrue(controllerChunk.unloadQueued);
    }
}
