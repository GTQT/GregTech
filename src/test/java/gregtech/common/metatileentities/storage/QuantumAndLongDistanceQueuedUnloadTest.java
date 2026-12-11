package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.BlockLongDistancePipe;
import gregtech.api.pipenet.longdist.ILDEndpoint;
import gregtech.api.pipenet.longdist.ILDNetworkPart;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld.TestHolder;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumAndLongDistanceQueuedUnloadTest {

    private CapabilityScope capScope;
    private QueuedUnloadTestWorld world;

    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new QueuedUnloadTestWorld();
    }

    @AfterEach
    void tearDown() {
        QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(world));
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void quantumColdLookupScanProxyAndPowerDrawPreserveQueuedUnload() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos chestPos = new BlockPos(16, 64, 8);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(14, 64, 8), proxy);
        world.placeMte(chestPos, QuantumStorageTestHarness.newChest());
        world.placeMte(new BlockPos(16, 64, 9), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controller.onPlacement(null);
        controller.update();
        IItemHandler proxyCap = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
        assertNotNull(proxyCap);
        assertEquals(2, proxyCap.getSlots());

        Chunk remoteChunk = world.queueUnload(chestPos);
        assertTrue(proxyCap.getStackInSlot(0).isEmpty() && proxyCap.getStackInSlot(1).isEmpty());
        assertEquals(2, proxyCap.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
        ctrlHolder.timer = 10L;
        controller.update();
        controller.rebuildNetwork();
        assertEquals(0, proxyCap.getSlots());
        assertTrue(remoteChunk.unloadQueued);

        Chunk ctrlChunk = world.queueUnload(ctrlPos);
        assertNull(QuantumControllerRegistry.resolveController(proxy, null, r -> {}));
        assertTrue(ctrlChunk.unloadQueued);
    }

    @Test
    void registryMarksDirtyDuringControllerQueuedUnloadAndRebuildsOnRecovery() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos chestPos = new BlockPos(16, 64, 8);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(14, 64, 8), proxy);
        world.placeMte(new BlockPos(15, 64, 9), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controller.onPlacement(null);
        controller.update();
        assertNull(proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP));

        Chunk ctrlChunk = world.queueUnload(ctrlPos);
        world.placeMte(chestPos, QuantumStorageTestHarness.newChest());
        QuantumControllerRegistry.markDirtyAround(world, chestPos);
        assertTrue(ctrlChunk.unloadQueued);
        world.clearQueuedUnload(ctrlPos);
        ctrlHolder.timer = 10L;
        controller.update();
        IItemHandler proxyCap = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
        assertNotNull(proxyCap);
        assertEquals(2, proxyCap.getSlots());
    }

    @Test
    void rescuedPendingUnloadMemberChunkReconnectsOnNextControllerPoll() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos chestPos = new BlockPos(16, 64, 8);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(14, 64, 8), proxy);
        world.placeMte(new BlockPos(15, 64, 9), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.placeMte(chestPos, QuantumStorageTestHarness.newChest());
        controller.onPlacement(null);
        controller.update();
        IItemHandler proxyCap = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
        assertNotNull(proxyCap);
        assertEquals(2, proxyCap.getSlots());

        Chunk memberChunk = world.queueUnload(chestPos);
        controller.rebuildNetwork();
        assertEquals(0, proxyCap.getSlots());
        ctrlHolder.timer = 10L;
        controller.update();
        assertTrue(memberChunk.unloadQueued);
        world.clearQueuedUnload(chestPos);
        ctrlHolder.timer = 20L;
        controller.update();
        assertEquals(2, proxyCap.getSlots());
    }

    @Test
    void persistentAndDormantChunksStayOnlineAndAvoidSpuriousRequeue() {
        BlockPos hatchPos = new BlockPos(8, 64, 8);
        MetaTileEntityEnergyHatch hatch = QuantumStorageTestHarness.newEnergyHatch(1_000L);
        world.placeMte(hatchPos, hatch);
        world.markPersistent(hatchPos);
        world.queueUnload(hatchPos);
        assertTrue(hatch.isQuantumOnline());
        assertEquals(1_000L, hatch.getEnergyContainer().getEnergyStored());

        BlockPos dormantPos = new BlockPos(32, 64, 8);
        Chunk dormantChunk = world.chunkAt(dormantPos);
        dormantChunk.unloadQueued = true;
        assertFalse(ChunkUnloadChecks.isUnloadQueued(world, dormantPos));
        assertSame(dormantChunk, ChunkUnloadChecks.getActiveProviderChunk(world, world.serverChunks, 2, 0));
        BlockLongDistancePipe pipe = new BlockLongDistancePipe(LDItemPipeType.INSTANCE);
        world.putState(dormantPos, pipe.getDefaultState());
        world.putState(dormantPos.east(), pipe.getDefaultState());
        pipe.onBlockPlacedBy(world, dormantPos, pipe.getDefaultState(), null, ItemStack.EMPTY);
        assertFalse(world.serverChunks.droppedChunks.contains(ChunkPos.asLong(2, 0)));
    }

    @Test
    void longDistanceEndpointAndTwoHopPipePlacementPreserveQueuedUnload() {
        BlockPos posIn = new BlockPos(2, 64, 8);
        BlockPos posOut = new BlockPos(15, 64, 8);
        BlockPos twoHopPos = new BlockPos(16, 64, 8);
        var epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ld_in"));
        var epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ld_out"));
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(world);
        for (int x = posIn.getX() + 1; x < posOut.getX(); x++) net.onPlacePipe(new BlockPos(x, 64, 8));
        world.placeMte(posIn, epIn);
        epIn.setFrontFacing(EnumFacing.WEST);
        world.placeMte(posOut, epOut);
        epOut.setFrontFacing(EnumFacing.WEST);
        world.putTile(twoHopPos, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(1)));

        IItemHandler liveCap = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertTrue(liveCap.insertItem(0, new ItemStack(Items.COAL, 1), false).isEmpty());
        Chunk twoHopChunk = world.queueUnload(twoHopPos);
        assertEquals(0, liveCap.getSlots());
        assertNull(ILDNetworkPart.tryGet(world, twoHopPos));
        assertNull(ILDEndpoint.tryGet(world, twoHopPos));
        BlockLongDistancePipe pipeBlock = new BlockLongDistancePipe(LDItemPipeType.INSTANCE);
        pipeBlock.onBlockPlacedBy(world, new BlockPos(14, 64, 8), pipeBlock.getDefaultState(), null, ItemStack.EMPTY);
        assertTrue(twoHopChunk.unloadQueued);
    }
}
