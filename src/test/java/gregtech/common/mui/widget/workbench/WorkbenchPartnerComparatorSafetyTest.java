package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityComparator;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import com.google.common.base.Predicate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchPartnerComparatorSafetyTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }

    @Test
    void realBorderComparatorsDoNotTriggerUnloadedChunkLoads() {
        ComparatorRig northBorder = new ComparatorRig(new BlockPos(14, 64, 0), new BlockPos(15, 64, 0));
        northBorder.placeRealComparator(new BlockPos(15, 64, 1), EnumFacing.NORTH);
        assertEquals(0, northBorder.insertIntoWestAndGetUnloaded(new BlockPos(13, 64, 0)));
        assertEquals(1, northBorder.chunkDirtyCalls.getOrDefault(northBorder.eastPos, 0));

        ComparatorRig eastBorder = new ComparatorRig(new BlockPos(13, 64, 0), new BlockPos(14, 64, 0));
        eastBorder.placeRealComparator(new BlockPos(15, 64, 0), EnumFacing.WEST);
        assertEquals(0, eastBorder.insertIntoWestAndGetUnloaded(new BlockPos(12, 64, 0)));
        assertEquals(1, eastBorder.chunkDirtyCalls.getOrDefault(eastBorder.eastPos, 0));

        ComparatorRig southStone = new ComparatorRig(new BlockPos(13, 64, 15), new BlockPos(14, 64, 15));
        southStone.states.put(new BlockPos(15, 64, 15), Blocks.STONE.getDefaultState());
        southStone.placeRealComparator(new BlockPos(14, 64, 14), EnumFacing.SOUTH);
        assertEquals(0, southStone.insertIntoWestAndGetUnloaded(new BlockPos(13, 64, 14)));
        assertEquals(1, southStone.chunkDirtyCalls.getOrDefault(southStone.eastPos, 0));

        ComparatorRig fiveHopBorder = new ComparatorRig(new BlockPos(11, 64, 8), new BlockPos(12, 64, 8));
        fiveHopBorder.states.put(new BlockPos(13, 64, 8), Blocks.STONE.getDefaultState());
        fiveHopBorder.placeRealComparator(new BlockPos(14, 64, 8), EnumFacing.EAST);
        fiveHopBorder.states.put(new BlockPos(15, 64, 8), Blocks.STONE.getDefaultState());
        assertEquals(0, fiveHopBorder.insertIntoWestAndGetUnloaded(new BlockPos(10, 64, 8)));
        assertEquals(1, fiveHopBorder.chunkDirtyCalls.getOrDefault(fiveHopBorder.eastPos, 0));
    }

    @Test
    void realLoadedDirectAndTwoHopComparatorsBehindStoneFireWithoutUnloadedLoads() {
        ComparatorRig directRig = new ComparatorRig(new BlockPos(13, 64, 14), new BlockPos(14, 64, 14));
        directRig.states.put(new BlockPos(15, 64, 14), Blocks.STONE.getDefaultState());
        BlockPos directComp = new BlockPos(14, 64, 13);
        directRig.placeRealComparator(directComp, EnumFacing.SOUTH);
        assertEquals(0, directRig.insertIntoWestAndGetUnloaded(new BlockPos(13, 64, 13)));
        assertEquals(1, directRig.comparatorTicks.getOrDefault(directComp, 0));

        ComparatorRig twoHopRig = new ComparatorRig(new BlockPos(13, 64, 14), new BlockPos(14, 64, 14));
        twoHopRig.states.put(new BlockPos(15, 64, 14), Blocks.STONE.getDefaultState());
        twoHopRig.states.put(new BlockPos(14, 64, 13), Blocks.STONE.getDefaultState());
        BlockPos twoHopComp = new BlockPos(14, 64, 12);
        twoHopRig.placeRealComparator(twoHopComp, EnumFacing.SOUTH);
        assertEquals(0, twoHopRig.insertIntoWestAndGetUnloaded(new BlockPos(13, 64, 13)));
        assertEquals(1, twoHopRig.comparatorTicks.getOrDefault(twoHopComp, 0));
    }

    @Test
    void interiorPartnerNotificationCallsVanillaMarkDirtyDirectly() {
        ComparatorRig interior = new ComparatorRig(new BlockPos(8, 64, 8), new BlockPos(9, 64, 8));
        BlockPos compPos = new BlockPos(9, 64, 7);
        interior.placeRealComparator(compPos, EnumFacing.SOUTH);
        assertEquals(0, interior.insertIntoWestAndGetUnloaded(new BlockPos(7, 64, 8)));
        assertEquals(2, interior.west.dirtyCount);
        assertEquals(1, interior.east.dirtyCount);
        assertEquals(1, interior.comparatorTicks.getOrDefault(compPos, 0));
        assertEquals(1, interior.west.getStackInSlot(0).getCount());
    }

    private static final class TrackingChest extends TileEntityChest {
        int dirtyCount;
        TrackingChest() { super(BlockChest.Type.BASIC); }
        @Override public void markDirty() { dirtyCount++; super.markDirty(); }
    }

    private static final class ComparatorRig {
        final Map<BlockPos, IBlockState> states = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> chunkDirtyCalls = new HashMap<>();
        final Map<BlockPos, Integer> comparatorTicks = new HashMap<>();
        final BlockPos westPos, eastPos;
        final World world;
        final TrackingChest west, east;
        int unloadedGets;

        ComparatorRig(BlockPos westPos, BlockPos eastPos) {
            this.westPos = westPos;
            this.eastPos = eastPos;
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx != 0 || cz != 0) unloadedGets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                    if (!isChunkLoaded(cx, cz, false)) { getChunk(cx, cz); return Blocks.AIR.getDefaultState(); }
                    return pos.getY() < 64 ? Blocks.STONE.getDefaultState() : states.getOrDefault(pos, Blocks.AIR.getDefaultState());
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos);
                    return tiles.get(pos);
                }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) { chunkDirtyCalls.merge(pos.toImmutable(), 1, Integer::sum); }
                @Override public void updateBlockTick(@NotNull BlockPos pos, @NotNull Block b, int d, int p) { comparatorTicks.merge(pos.toImmutable(), 1, Integer::sum); }
                @Override public <T extends Entity> @NotNull List<T> getEntitiesWithinAABB(@NotNull Class<? extends T> c, @NotNull AxisAlignedBB bb, @Nullable Predicate<? super T> f) { return Collections.emptyList(); }
            };
            this.west = placeChest(westPos);
            this.east = placeChest(eastPos);
        }

        private TrackingChest placeChest(BlockPos pos) {
            states.put(pos, Blocks.CHEST.getDefaultState());
            TrackingChest ch = new TrackingChest(); ch.setWorld(world); ch.setPos(pos); tiles.put(pos, ch); return ch;
        }

        void placeRealComparator(BlockPos pos, EnumFacing facing) {
            states.put(pos, Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockHorizontal.FACING, facing));
            TileEntityComparator te = new TileEntityComparator(); te.setWorld(world); te.setPos(pos); tiles.put(pos, te);
        }

        int insertIntoWestAndGetUnloaded(BlockPos scanOrigin) {
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(world, scanOrigin, 24);
            assertEquals(54, scanned.getSlots());
            assertTrue(scanned.insertItem(0, new ItemStack(Items.PAPER, 1), false).isEmpty());
            return unloadedGets;
        }
    }
}
