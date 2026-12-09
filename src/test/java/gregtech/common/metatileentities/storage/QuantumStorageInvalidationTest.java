package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.power;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.CONTROLLER;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.EAST;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.hatch;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static gregtech.testutil.OnlineTileTestFixtures.installChunkWithState;
import static gregtech.testutil.OnlineTileTestFixtures.tickWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageInvalidationTest {

    private final TestWorld world = TestWorld.create();
    private final Chunk destination = installChunkWithState(world, EAST, Blocks.FURNACE.getDefaultState());

    @AfterEach
    void disposeWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void overwritingPendingChestRetiresItsCachedSlots(boolean queueController) {
        var owner = poweredController();
        var ownerChunk = world.chunk(CONTROLLER);
        var oldChest = putInChunk(world, destination, EAST, chest());
        TileEntity pending = destination.getTileEntityMap().remove(EAST);
        var cached = owner.getHandler().getItemDelegate();
        tickWith(world, CONTROLLER.up(2), () -> {
            world.setTileEntity(EAST, pending);
            oldChest.onPlacement();
            assertTrue(cached.getSlots() > 0);
            ownerChunk.unloadQueued = queueController;
            world.setTileEntity(EAST, new TileEntityFurnace());
        });

        assertEquals(queueController, ownerChunk.unloadQueued);
        assertTrue(pending.isInvalid());
        ownerChunk.unloadQueued = false;
        assertEquals(5, cached.insertItem(0, new ItemStack(Items.DIAMOND, 5), false).getCount());
        assertTrue(oldChest.getTypeValue().getStackInSlot(0).isEmpty());
    }

    @Test
    void overwritingRegisteredChestRetiresItsCachedSlots() {
        var oldChest = putInChunk(world, destination, EAST, chest());
        var owner = poweredController();
        var cached = owner.getHandler().getItemDelegate();
        assertTrue(cached.getSlots() > 0);

        world.setTileEntity(EAST, new TileEntityFurnace());

        assertFalse(oldChest.isValid());
        assertEquals(5, cached.insertItem(0, new ItemStack(Items.DIAMOND, 5), false).getCount());
        assertTrue(oldChest.getTypeValue().getStackInSlot(0).isEmpty());
    }

    @Test
    void overwritingPendingChestRetiresItsSlotsBeforeTheRegisteredChestInvalidates() {
        var registered = putInChunk(world, destination, EAST, chest());
        var owner = poweredController();
        var pending = putInChunk(world, destination, EAST, chest());
        destination.getTileEntityMap().put(EAST, holder(registered));
        var cached = owner.getHandler().getItemDelegate();
        tickWith(world, CONTROLLER.up(2), () -> {
            world.setTileEntity(EAST, holder(pending));
            pending.onPlacement();
            assertSame(pending, owner.getStorage(EAST));
            assertTrue(cached.getSlots() > 0);

            world.setTileEntity(EAST, new TileEntityFurnace());

            assertTrue(registered.isValid());
            assertFalse(pending.isValid());
            assertEquals(5, cached.insertItem(0, new ItemStack(Items.DIAMOND, 5), false).getCount());
            assertTrue(pending.getTypeValue().getStackInSlot(0).isEmpty());
        });
    }

    @Test
    void overwritingEnergyHatchStopsDrawingItsStoredEnergy() {
        var owner = putInChunk(world, world.chunk(CONTROLLER), CONTROLLER, controller());
        var energy = putInChunk(world, destination, EAST, hatch()).getTypeValue();
        energy.insertEnergy(2000);
        owner.update();
        assertTrue(owner.isPowered());
        long remaining = energy.getEnergyStored();

        world.setTileEntity(EAST, new TileEntityFurnace());
        owner.update();

        assertFalse(owner.isPowered());
        assertEquals(remaining, energy.getEnergyStored());
    }

    @Test
    void sameHolderIsUsableAfterChunkReregistrationWithoutOnLoad() {
        var chest = putInChunk(world, destination, EAST, chest());
        var owner = poweredController();
        var cached = owner.getHandler().getItemDelegate();
        assertTrue(cached.getSlots() > 0);

        destination.addTileEntity(EAST, holder(chest));

        assertTrue(chest.isQuantumOnline());
        assertSame(chest, owner.getStorage(EAST));
        assertTrue(cached.insertItem(0, new ItemStack(Items.DIAMOND, 5), false).isEmpty());
        assertEquals(5, chest.getTypeValue().getStackInSlot(0).getCount());
    }

    @Test
    void invalidatingOldHolderLeavesReplacementTankViewUsable() {
        var oldTank = putInChunk(world, destination, EAST, new MetaTileEntityQuantumTank(id("old_tank"), 1, 10000));
        var owner = poweredController();
        var replacement = putInChunk(world, destination, EAST,
                new MetaTileEntityQuantumTank(id("replacement_tank"), 1, 10000));
        replacement.onLoad();
        assertSame(replacement, owner.getStorage(EAST));
        var cachedTank = owner.getHandler().getFluidDelegate().getTankAt(0);

        holder(oldTank).invalidate();

        assertEquals(500, cachedTank.fill(new FluidStack(FluidRegistry.WATER, 500), true));
        assertEquals(500, replacement.getTypeValue().getFluidAmount());
        assertEquals(0, oldTank.getTypeValue().getFluidAmount());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void onlyInputEnergyHatchJoinsWhenLoadedWithoutAnOwner(boolean export) {
        var owner = poweredController();
        var hatch = putInChunk(world, destination, EAST,
                new MetaTileEntityEnergyHatch(id("unbound_hatch"), 2, 2, export));
        TileEntity unbound = destination.getTileEntityMap().remove(EAST);
        assertFalse(hatch.isConnected());

        world.setTileEntity(EAST, unbound);

        assertEquals(!export, hatch.isConnected());
        assertEquals(!export, owner.isActiveStorage(EAST));
    }

    private MetaTileEntityQuantumStorageController poweredController() {
        var owner = putInChunk(world, world.chunk(CONTROLLER), CONTROLLER, controller());
        power(world, owner);
        return owner;
    }

    private static TileEntity holder(MetaTileEntity member) {
        return (TileEntity) member.getHolder();
    }
}
