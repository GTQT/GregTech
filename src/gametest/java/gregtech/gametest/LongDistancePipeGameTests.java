package gregtech.gametest;

import gregtech.api.pipenet.longdist.ILDEndpoint;
import gregtech.api.pipenet.longdist.ILDNetworkPart;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.concurrent.atomic.AtomicBoolean;

public final class LongDistancePipeGameTests {

    private static final int SHAFT_HEIGHT = 52;

    @GTGameTest(batch = "world")
    public static void longDistancePipeRespectsQueuedUnloadActualUnloadAndReloadRecovery(GTGameTestHelper test) {
        WorldServer world = test.world();
        BlockPos inputRel = new BlockPos(14, 0, 8);
        BlockPos outputRel = new BlockPos(16, SHAFT_HEIGHT, 8);
        BlockPos chestRel = outputRel.up();

        placeItemPipeline(test, new BlockPos(15, 0, 8), new BlockPos(16, 0, 8), SHAFT_HEIGHT);
        MetaTileEntityLDItemEndpoint input = test.placeMTE(inputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = test.placeMTE(outputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.DOWN);
        test.setBlock(chestRel, Blocks.CHEST.getDefaultState());

        BlockPos inputAbs = test.absolute(inputRel);
        BlockPos outputAbs = test.absolute(outputRel);
        int remoteChunkX = outputAbs.getX() >> 4;
        int remoteChunkZ = outputAbs.getZ() >> 4;
        long remoteChunkKey = ChunkPos.asLong(remoteChunkX, remoteChunkZ);
        ChunkProviderServer chunkProvider = world.getChunkProvider();

        // T0: Baseline online linking and cross-chunk item transfer.
        test.assertTrue(input.isInput(), "Input endpoint must detect INPUT role");
        test.assertTrue(output.isOutput(), "Output endpoint must detect OUTPUT role");
        test.assertEquals(output, input.getLink(), "Endpoints must link across the chunk boundary");
        test.assertEquals(output, ILDNetworkPart.tryGet(world, outputAbs), "Loaded output part must resolve");
        IItemHandler linkedHandler = input.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                EnumFacing.WEST);
        test.assertTrue(linkedHandler != null, "Input endpoint must expose item capability on front face");
        test.assertTrue(linkedHandler.insertItem(0, new ItemStack(Items.DIAMOND), false).isEmpty(),
                "Baseline transfer through long-distance item pipe failed");
        TileEntityChest initialChest = (TileEntityChest) test.tile(chestRel);
        test.assertEquals(Items.DIAMOND, initialChest.getStackInSlot(0).getItem(),
                "Baseline diamond did not reach destination chest");

        // T1: Queued unload on the same tick must keep unloadQueued=true and treat remote endpoint as offline.
        test.runAtTick(1, () -> {
            test.unloadChunk(outputRel);
            Chunk queued = chunkProvider.loadedChunks.get(remoteChunkKey);
            test.assertTrue(queued != null && queued.unloadQueued, "Remote chunk must be queued for unload at T1");
            test.assertEquals(null, input.getLink(), "Queued-unload endpoint must be treated as offline");
            test.assertEquals(null, ILDNetworkPart.tryGet(world, outputAbs),
                    "ILDNetworkPart.tryGet must treat queued-unload block as offline");
            test.assertEquals(null, ILDEndpoint.tryGet(world, outputAbs),
                    "ILDEndpoint.tryGet must treat queued-unload endpoint as offline");
            LongDistanceNetwork network = LongDistanceNetwork.get(world, inputAbs);
            test.assertTrue(network != null, "Saved network must remain registered during queued unload");
            network.getOtherEndpoint(input);
            ItemStack rejected = linkedHandler.insertItem(0, new ItemStack(Items.GOLD_INGOT), false);
            test.assertEquals(1, rejected.getCount(), "Transfer must be rejected while remote chunk is queued to unload");
            Chunk stillQueued = chunkProvider.loadedChunks.get(remoteChunkKey);
            test.assertTrue(stillQueued != null && stillQueued.unloadQueued,
                    "Long-distance pipe queries cleared Chunk.unloadQueued at T1");
        });

        AtomicBoolean reloaded = new AtomicBoolean();
        test.succeedWhen(() -> {
            if (!reloaded.get()) {
                // Wait until ChunkProviderServer completes the queued unload (T2).
                if (world.isBlockLoaded(outputAbs, false)) return false;
                test.assertEquals(null, input.getLink(), "Unloaded endpoint must remain offline at T2");
                test.assertEquals(null, ILDNetworkPart.tryGet(world, outputAbs),
                        "ILDNetworkPart.tryGet must return null when unloaded at T2");
                test.assertEquals(null, ILDEndpoint.tryGet(world, outputAbs),
                        "ILDEndpoint.tryGet must return null when unloaded at T2");
                LongDistanceNetwork network = LongDistanceNetwork.get(world, inputAbs);
                test.assertTrue(network != null, "Network must persist while remote chunk is unloaded at T2");
                test.assertEquals(null, network.getOtherEndpoint(input),
                        "Network must drop unloaded endpoint reference at T2");
                ItemStack rejected = linkedHandler.insertItem(0, new ItemStack(Items.EMERALD), false);
                test.assertEquals(1, rejected.getCount(), "Transfer must fail while remote chunk is unloaded at T2");
                test.assertTrue(!world.isBlockLoaded(outputAbs, false),
                        "Long-distance pipe lookup or transfer reloaded the unloaded remote chunk at T2");

                // Flush vanilla AnvilChunkLoader's background IO thread before reloading so
                // writeNextIO() cannot race chunksToSave.remove() against RegionFileCache read.
                try {
                    ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    test.fail("Interrupted while waiting for unloaded chunk save before T3 reload");
                }
                world.getChunk(remoteChunkX, remoteChunkZ);
                reloaded.set(true);
                return false;
            }

            // T3: After reload, endpoint reconnects and cached capability resumes transfer into persisted chest.
            test.assertTrue(world.isBlockLoaded(outputAbs, false), "Remote chunk must be loaded at T3");
            ILDEndpoint restoredOutput = ILDEndpoint.tryGet(world, outputAbs);
            test.assertTrue(restoredOutput != null && restoredOutput.isOutput(),
                    "Reloaded remote endpoint must recover OUTPUT role at T3");
            test.assertEquals(restoredOutput, ILDNetworkPart.tryGet(world, outputAbs),
                    "ILDNetworkPart.tryGet must resolve reloaded endpoint at T3");
            test.assertEquals(restoredOutput, input.getLink(),
                    "Input endpoint must reconnect to reloaded output endpoint at T3");
            test.assertTrue(linkedHandler.insertItem(1, new ItemStack(Items.IRON_INGOT), false).isEmpty(),
                    "Cached handler failed to resume item transfer after remote reload at T3");
            TileEntityChest restoredChest = (TileEntityChest) test.tile(chestRel);
            test.assertEquals(Items.DIAMOND, restoredChest.getStackInSlot(0).getItem(),
                    "Persisted baseline item was lost across chunk unload/reload");
            test.assertEquals(Items.IRON_INGOT, restoredChest.getStackInSlot(1).getItem(),
                    "Post-reload transferred iron ingot did not reach destination chest at T3");
            return true;
        });
    }

    private static void placeItemPipeline(GTGameTestHelper test, BlockPos localPipeRel, BlockPos shaftBaseRel,
                                          int shaftHeight) {
        IBlockState pipeState = MetaBlocks.LD_ITEM_PIPE.getDefaultState();
        placePipeBlock(test, localPipeRel, pipeState);
        for (int dy = 0; dy < shaftHeight; dy++) {
            placePipeBlock(test, shaftBaseRel.up(dy), pipeState);
        }
    }

    private static void placePipeBlock(GTGameTestHelper test, BlockPos relative, IBlockState pipeState) {
        test.setBlock(relative, pipeState);
        MetaBlocks.LD_ITEM_PIPE.onBlockPlacedBy(test.world(), test.absolute(relative), pipeState,
                FakePlayerFactory.getMinecraft(test.world()), new ItemStack(MetaBlocks.LD_ITEM_PIPE));
    }
}
