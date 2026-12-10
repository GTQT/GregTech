package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchBorderDistinctChestBlockTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll static void bootstrap() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }

    @Test void vanillaBorderChestDoesNotPairWithAdjacentModdedDoubleChest() {
        ChestRig rig = new ChestRig();
        BlockChest modded = new BlockChest(BlockChest.Type.BASIC) {};
        TrackingChest vanilla15 = rig.place(new BlockPos(15, 64, 7), Blocks.CHEST);
        TrackingChest mod14 = rig.place(new BlockPos(14, 64, 7), modded);
        TrackingChest mod13 = rig.place(new BlockPos(13, 64, 7), modded);
        int before = 12;

        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.borderWorld, new BlockPos(15, 64, 6), 24);
        assertEquals(81, scanned.getSlots());
        assertEquals(2, scanned.getBackingHandlers().size());
        assertEquals(81, IWorkbenchHolder.scanConnectedInventories(rig.borderWorld, new BlockPos(14, 64, 6), 24).getSlots());
        assertTrue(scanned.insertItem(0, new ItemStack(Items.PAPER, 5), false).isEmpty());
        assertEquals(0, mod14.dirtyCount + mod13.dirtyCount);
        vanilla15.dirtyCount = 0;
        assertTrue(scanned.insertItem(54, new ItemStack(Items.PAPER, 7), false).isEmpty());
        assertEquals(0, vanilla15.dirtyCount);
        assertEquals(1, mod13.dirtyCount);
        assertEquals(before, count(vanilla15, mod14, mod13));
        assertEquals(0, rig.chunk10Gets);
    }

    @Test void sameModdedChestBlockPairsAtBorderWhileDistinctBlocksStaySeparate() {
        ChestRig rig = new ChestRig();
        BlockChest modded = new BlockChest(BlockChest.Type.BASIC) {};
        TrackingChest west = rig.place(new BlockPos(14, 64, 7), modded);
        TrackingChest east = rig.place(new BlockPos(15, 64, 7), modded);
        ItemHandlerList paired = IWorkbenchHolder.scanConnectedInventories(rig.borderWorld, new BlockPos(15, 64, 6), 24);
        assertEquals(54, paired.getSlots());
        assertEquals(1, paired.getBackingHandlers().size());
        assertTrue(paired.insertItem(27, new ItemStack(Items.PAPER, 6), false).isEmpty());
        assertEquals(1, west.dirtyCount);
        assertEquals(6, count(west, east));

        ChestRig mixed = new ChestRig();
        TrackingChest mix14 = mixed.place(new BlockPos(14, 64, 7), modded);
        TrackingChest mix15 = mixed.place(new BlockPos(15, 64, 7), Blocks.CHEST);
        ItemHandlerList separate = IWorkbenchHolder.scanConnectedInventories(mixed.borderWorld, new BlockPos(15, 64, 6), 24);
        assertEquals(54, separate.getSlots());
        assertEquals(2, separate.getBackingHandlers().size());
        assertTrue(separate.insertItem(0, new ItemStack(Items.PAPER, 4), false).isEmpty());
        assertEquals(0, mix14.dirtyCount);
        mix15.dirtyCount = 0;
        assertTrue(separate.insertItem(27, new ItemStack(Items.PAPER, 3), false).isEmpty());
        assertEquals(0, mix15.dirtyCount);
        assertEquals(7, count(mix14, mix15));
        assertEquals(0, rig.chunk10Gets + mixed.chunk10Gets);
    }

    private static int count(TileEntityChest... chests) {
        int total = 0; for (TileEntityChest c : chests) for (int i = 0; i < c.getSizeInventory(); i++) total += c.getStackInSlot(i).getCount(); return total;
    }

    private static final class TrackingChest extends TileEntityChest {
        int dirtyCount; TrackingChest() { super(BlockChest.Type.BASIC); }
        @Override public void markDirty() { dirtyCount++; super.markDirty(); }
    }

    private static final class ChestRig {
        final Map<BlockPos, Block> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final World borderWorld;
        int chunk10Gets;

        ChestRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.borderWorld = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx == 1 && cz == 0) chunk10Gets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) { getChunk(pos.getX() >> 4, pos.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    return blocks.getOrDefault(pos, Blocks.AIR).getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) { if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos); return tiles.get(pos); }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {}
            };
        }

        TrackingChest place(BlockPos pos, Block block) {
            blocks.put(pos, block);
            TrackingChest ch = new TrackingChest(); ch.setWorld(borderWorld); ch.setPos(pos); tiles.put(pos, ch);
            return ch;
        }
    }
}
