package gregtech.api.util;

import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.OUTPUT;
import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.capability;
import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.createLine;
import static gregtech.testutil.OnlineTileTestFixtures.installChunkWithState;
import static gregtech.testutil.OnlineTileTestFixtures.tickWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class OnlineTileEntityQueryTest {

    private static final BlockPos TARGET = OUTPUT.south();
    private static final ResourceLocation ENDPOINT_ID = new ResourceLocation("gregtech", "online_tile_entity_test");

    private final TestWorld world = TestWorld.create();

    @Test
    void missingTileEntityIsNeverCreated() {
        Chunk chunk = installChunkWithState(world, TARGET, Blocks.FURNACE.getDefaultState());
        IBlockState state = chunk.getBlockState(TARGET);
        assertTrue(state.getBlock().hasTileEntity(state));
        assertNull(readChunk(chunk));
        assertNull(GTUtility.getOnlineTileEntity(world, TARGET));
        assertNull(readChunk(chunk));
        chunk.onTick(false);
        assertNull(readChunk(chunk));
    }

    @Test
    void cachedLongDistanceHandlerWritesToThePendingReplacement() {
        Chunk chunk = installChunkWithState(world, TARGET, Blocks.FURNACE.getDefaultState());
        Capability<IItemHandler> previous = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = capability();
        try {
            var input = new MetaTileEntityLDItemEndpoint(ENDPOINT_ID);
            createLine(world, input, new MetaTileEntityLDItemEndpoint(ENDPOINT_ID));
            var old = new InventoryTile();
            var replacement = new InventoryTile();
            chunk.addTileEntity(TARGET, old);
            IItemHandler cached = input.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH);
            assertEquals(1, cached.getSlots());
            ItemStack stack = new ItemStack(Items.DIAMOND, 5);
            tickWith(world, TARGET.west(), () -> {
                world.setTileEntity(TARGET, replacement);
                assertSame(old, readChunk(chunk));
                assertSame(replacement, GTUtility.getOnlineTileEntity(world, TARGET));
                assertTrue(cached.insertItem(0, stack, false).isEmpty());
            });
            assertTrue(old.inventory.getStackInSlot(0).isEmpty());
            assertEquals(5, replacement.inventory.getStackInSlot(0).getCount());
        } finally {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previous;
        }
    }

    @Test
    void onLoadSeesThePendingTileEntityBeforeChunkRegistration() {
        Chunk chunk = installChunkWithState(world, TARGET, Blocks.FURNACE.getDefaultState());
        var old = new TileEntity() {};
        var replacement = new TileEntity() {

            private TileEntity observedOnLoad;

            @Override
            public void onLoad() {
                assertSame(old, readChunk(chunk));
                observedOnLoad = GTUtility.getOnlineTileEntity(world, TARGET);
            }
        };
        chunk.addTileEntity(TARGET, old);
        tickWith(world, TARGET.west(), () -> world.setTileEntity(TARGET, replacement));
        assertSame(replacement, replacement.observedOnLoad);
        assertSame(replacement, readChunk(chunk));
    }

    @Test
    void pendingTileEntityDoesNotCancelQueuedUnload() {
        Chunk chunk = installChunkWithState(world, TARGET, Blocks.FURNACE.getDefaultState());
        var replacement = new TileEntity() {};
        tickWith(world, TARGET.west(), () -> {
            world.setTileEntity(TARGET, replacement);
            chunk.unloadQueued = true;
            assertNull(GTUtility.getOnlineTileEntity(world, TARGET));
            assertTrue(chunk.unloadQueued);
        });
        assertSame(replacement, readChunk(chunk));
    }

    private static TileEntity readChunk(Chunk chunk) {
        return chunk.getTileEntity(TARGET, Chunk.EnumCreateEntityType.CHECK);
    }

    private static final class InventoryTile extends TileEntity {

        private final ItemStackHandler inventory = new ItemStackHandler(1);

        @Override
        public <T> T getCapability(Capability<T> requested, EnumFacing facing) {
            return requested == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(inventory) : null;
        }
    }
}
