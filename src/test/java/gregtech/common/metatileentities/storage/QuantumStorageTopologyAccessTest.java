package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.pipelike.laser.BlockLaserPipe;
import gregtech.common.pipelike.laser.LaserPipeProperties;
import gregtech.common.pipelike.laser.LaserPipeType;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.BRIDGE;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.FAR;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.ORIGIN;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.power;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.withCapabilities;
import static gregtech.testutil.OnlineTileTestFixtures.installChunkWithState;
import static gregtech.testutil.OnlineTileTestFixtures.tickWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageTopologyAccessTest {

    private final TestWorld world = TestWorld.create();

    @AfterEach
    void disposeWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void cachedProxyOperationsCloseWhenOnlyTheMiddleBridgeQueuesForUnload() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        var proxy = putInChunk(world, world.chunk(FAR), FAR, new MetaTileEntityQuantumProxy(id("proxy")));
        var chest = putInChunk(world, world.chunk(ORIGIN), ORIGIN.west(), chest());
        var tank = putInChunk(world, world.chunk(ORIGIN), ORIGIN.north(),
                new MetaTileEntityQuantumTank(id("tank"), 1, 10000));
        var bridge = world.chunk(BRIDGE);
        putInChunk(world, bridge, BRIDGE, new MetaTileEntityQuantumExtender(id("bridge")));
        power(world, owner);
        chest.getTypeValue().insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
        withCapabilities(() -> {
            var items = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            var fluids = proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
            FluidStack water = new FluidStack(FluidRegistry.WATER, 500);
            bridge.unloadQueued = true;
            assertTrue(items.extractItem(0, 1, false).isEmpty());
            assertTrue(bridge.unloadQueued);
            bridge.unloadQueued = false;
            assertEquals(1, items.extractItem(0, 1, false).getCount());
            bridge.unloadQueued = true;
            assertEquals(0, fluids.fill(water, true));
            assertEquals(0, tank.getTypeValue().getFluidAmount());
            assertTrue(bridge.unloadQueued);
            bridge.unloadQueued = false;
            assertEquals(500, fluids.fill(water, true));
            assertEquals(500, tank.getTypeValue().getFluidAmount());
        });
    }

    @Test
    void nonGt6PipeRefreshesItsConnectionDuringAProxyNotification() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        var pipe = placeItemPipe(FAR.east());
        var proxy = putInChunk(world, world.chunk(FAR), FAR, new MetaTileEntityQuantumProxy(id("proxy")));
        putInChunk(world, world.chunk(ORIGIN), ORIGIN.west(), chest());
        putInChunk(world, world.chunk(BRIDGE), BRIDGE, new MetaTileEntityQuantumExtender(id("bridge")));
        withCapabilities(() -> {
            boolean previous = ConfigHolder.machines.gt6StylePipesCables;
            ConfigHolder.machines.gt6StylePipesCables = false;
            try {
                power(world, owner);
                assertTrue(pipe.isConnected(EnumFacing.WEST));
                var bridge = world.chunk(BRIDGE);
                bridge.unloadQueued = true;
                assertFalse(owner.isActiveStorage(FAR));
                assertFalse(pipe.isConnected(EnumFacing.WEST));
                assertTrue(bridge.unloadQueued);
                bridge.unloadQueued = false;
                assertSame(proxy, owner.getStorage(FAR));
                assertTrue(pipe.isConnected(EnumFacing.WEST));
            } finally {
                ConfigHolder.machines.gt6StylePipesCables = previous;
            }
        });
    }

    @Test
    void chestPlacedDuringWorldTileTickBindsBeforeItsPendingHolderIsFlushed() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        Chunk destination = installChunkWithState(world, BRIDGE, Blocks.FURNACE.getDefaultState());
        power(world, owner);
        var chest = chest();
        var pending = new PendingHolder(chest);
        tickWith(world, ORIGIN.up(2), () -> {
            world.setTileEntity(BRIDGE, pending);
            assertNull(destination.getTileEntity(BRIDGE, Chunk.EnumCreateEntityType.CHECK));
            chest.onPlacement();
            assertSame(chest, owner.getStorage(BRIDGE));
            assertSame(owner, chest.getQuantumController());
        });
        assertSame(pending, destination.getTileEntity(BRIDGE, Chunk.EnumCreateEntityType.CHECK));
        assertEquals(chest.getTypeValue().getSlots(), owner.getHandler().getSlots());
    }

    private TileEntityLaserPipe placeItemPipe(BlockPos pos) {
        var block = new BlockLaserPipe(LaserPipeType.NORMAL) {
            @Override
            public boolean canPipeConnectToBlock(IPipeTile<LaserPipeType, LaserPipeProperties> self, EnumFacing side,
                                                 TileEntity tile) {
                return tile != null && tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                        side.getOpposite()) != null;
            }
        };
        Chunk chunk = installChunkWithState(world, pos, block.getDefaultState());
        chunk.setBlockState(FAR, Blocks.STONE.getDefaultState());
        var pipe = new TileEntityLaserPipe();
        pipe.setWorld(world);
        pipe.setPos(pos);
        chunk.getTileEntityMap().put(pos, pipe);
        return pipe;
    }

    private static final class PendingHolder extends MetaTileEntityHolder {

        private PendingHolder(MetaTileEntityQuantumChest chest) {
            setRawMetaTileEntity(chest);
        }
    }
}
