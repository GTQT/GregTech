package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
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

class WorkbenchPartnerComparatorSafetyTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }

    @Test
    void partnerNotificationSkipsUnloadedTwoHopAcrossStoneAndNotifiesDirectComparator() {
        ComparatorRig rig = new ComparatorRig();
        rig.blocks.put(new BlockPos(15, 64, 15), Blocks.STONE);
        BlockPos directCompPos = new BlockPos(14, 64, 14);
        rig.placeComparatorProbe(directCompPos);

        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(13, 64, 14), 24);
        assertEquals(54, scanned.getSlots());
        assertTrue(scanned.insertItem(0, new ItemStack(Items.PAPER, 1), false).isEmpty());
        assertEquals(1, rig.west.getStackInSlot(0).getCount());
        assertEquals(0, rig.chunk10Requests);
        assertEquals(0, rig.chunk01Requests);
        assertEquals(1, rig.chunkDirtyCalls.getOrDefault(rig.eastPos, 0));
        assertEquals(1, rig.neighborCalls.getOrDefault(directCompPos, 0));
    }

    @Test
    void partnerNotificationReachesLoadedTwoHopComparatorBehindStoneWithZeroUnloadedLoads() {
        ComparatorRig rig = new ComparatorRig();
        rig.blocks.put(new BlockPos(15, 64, 15), Blocks.STONE);
        rig.blocks.put(new BlockPos(14, 64, 14), Blocks.STONE);
        BlockPos twoHopCompPos = new BlockPos(14, 64, 13);
        rig.placeComparatorProbe(twoHopCompPos);

        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(13, 64, 14), 24);
        assertEquals(54, scanned.getSlots());
        assertTrue(scanned.insertItem(0, new ItemStack(Items.PAPER, 1), false).isEmpty());
        assertEquals(1, rig.neighborCalls.getOrDefault(twoHopCompPos, 0));
        assertEquals(1, scanned.extractItem(0, 1, false).getCount());
        assertEquals(2, rig.neighborCalls.getOrDefault(twoHopCompPos, 0));
        assertEquals(2, rig.chunkDirtyCalls.getOrDefault(rig.eastPos, 0));
        assertEquals(0, rig.chunk10Requests);
        assertEquals(0, rig.chunk01Requests);
    }

    private static final class ComparatorRig {
        final Map<BlockPos, Block> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> chunkDirtyCalls = new HashMap<>();
        final Map<BlockPos, Integer> neighborCalls = new HashMap<>();
        final BlockPos westPos = new BlockPos(13, 64, 15), eastPos = new BlockPos(14, 64, 15);
        final World world;
        final TileEntityChest west, east;
        int chunk10Requests, chunk01Requests;

        ComparatorRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int cx, int cz, boolean allowEmpty) { return cx == 0 && cz == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) {
                    if (cx == 1 && cz == 0) chunk10Requests++;
                    if (cx == 0 && cz == 1) chunk01Requests++;
                    return null;
                }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                    if (!isChunkLoaded(cx, cz, false)) { getChunk(cx, cz); return Blocks.AIR.getDefaultState(); }
                    return blocks.getOrDefault(pos, Blocks.AIR).getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos);
                    return tiles.get(pos);
                }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {
                    chunkDirtyCalls.merge(pos.toImmutable(), 1, Integer::sum);
                }
            };
            this.west = placeChest(westPos);
            this.east = placeChest(eastPos);
        }

        private TileEntityChest placeChest(BlockPos pos) {
            blocks.put(pos, Blocks.CHEST);
            TileEntityChest chest = new TileEntityChest(BlockChest.Type.BASIC);
            chest.setWorld(world);
            chest.setPos(pos);
            tiles.put(pos, chest);
            return chest;
        }

        void placeComparatorProbe(BlockPos pos) {
            blocks.put(pos, new Block(Material.CIRCUITS) {
                @Override public boolean getWeakChanges(@NotNull IBlockAccess w, @NotNull BlockPos p) { return true; }
                @Override public void onNeighborChange(@NotNull IBlockAccess w, @NotNull BlockPos p, @NotNull BlockPos n) {
                    if (p.getY() == n.getY() && n.equals(eastPos)) neighborCalls.merge(p.toImmutable(), 1, Integer::sum);
                }
            });
        }
    }
}
