package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.BlockRedstoneWire;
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
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchDiagonalComparatorRecallTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }

    @Test
    void diagonalUnloadedChunkAllowsValidDirectComparatorAndOutputsSignal() {
        DiagonalRig rig = new DiagonalRig(new BlockPos(14, 64, 15), new BlockPos(15, 64, 15), false);
        BlockPos compPos = new BlockPos(15, 64, 14);
        TileEntityComparator compTe = rig.placeRealComparator(compPos, EnumFacing.SOUTH);
        assertEquals(0, rig.insertFullStackIntoWest(new BlockPos(13, 64, 15)));
        assertEquals(1, rig.comparatorTicks.getOrDefault(compPos, 0));
        Blocks.UNPOWERED_COMPARATOR.updateTick(rig.world, compPos, rig.world.getBlockState(compPos), new Random(0));
        assertEquals(1, compTe.getOutputSignal());
        assertEquals(0, rig.unloadedDiagonalGets);
        assertEquals(0, rig.otherUnloadedGets);
    }

    @Test
    void diagonalUnloadedChunkAllowsValidTwoHopComparatorBehindStone() {
        DiagonalRig rig = new DiagonalRig(new BlockPos(14, 64, 15), new BlockPos(15, 64, 15), false);
        rig.states.put(new BlockPos(15, 64, 14), Blocks.STONE.getDefaultState());
        BlockPos compPos = new BlockPos(15, 64, 13);
        TileEntityComparator compTe = rig.placeRealComparator(compPos, EnumFacing.SOUTH);
        assertEquals(0, rig.insertFullStackIntoWest(new BlockPos(13, 64, 15)));
        assertEquals(1, rig.comparatorTicks.getOrDefault(compPos, 0));
        Blocks.UNPOWERED_COMPARATOR.updateTick(rig.world, compPos, rig.world.getBlockState(compPos), new Random(0));
        assertEquals(1, compTe.getOutputSignal());
        assertEquals(0, rig.unloadedDiagonalGets);
        assertEquals(0, rig.otherUnloadedGets);
    }

    @Test
    void unpoweredWireAllowsBorderComparatorUpdateWithoutUnloadedLoads() {
        DiagonalRig wireThreeHop = new DiagonalRig(new BlockPos(13, 64, 9), new BlockPos(14, 64, 9), true);
        wireThreeHop.states.put(new BlockPos(14, 64, 8), Blocks.STONE.getDefaultState());
        wireThreeHop.states.put(new BlockPos(15, 64, 8), Blocks.REDSTONE_WIRE.getDefaultState());
        BlockPos wireComp = new BlockPos(14, 64, 7);
        TileEntityComparator compTe = wireThreeHop.placeRealComparator(wireComp, EnumFacing.SOUTH);

        assertEquals(0, wireThreeHop.insertFullStackIntoWest(new BlockPos(12, 64, 9)));
        assertEquals(1, wireThreeHop.comparatorTicks.getOrDefault(wireComp, 0));
        Blocks.UNPOWERED_COMPARATOR.updateTick(wireThreeHop.world, wireComp, wireThreeHop.world.getBlockState(wireComp), new Random(0));
        assertEquals(1, compTe.getOutputSignal());
        assertEquals(0, wireThreeHop.unloadedDiagonalGets + wireThreeHop.otherUnloadedGets);
    }

    @Test
    void poweredRedstoneWireAndUnloadedSideComparatorBlockedSafely() {
        DiagonalRig wireThreeHop = new DiagonalRig(new BlockPos(13, 64, 9), new BlockPos(14, 64, 9), true);
        wireThreeHop.states.put(new BlockPos(14, 64, 8), Blocks.STONE.getDefaultState());
        wireThreeHop.states.put(new BlockPos(15, 64, 8), Blocks.REDSTONE_WIRE.getDefaultState().withProperty(BlockRedstoneWire.POWER, 15));
        BlockPos wireComp = new BlockPos(14, 64, 7);
        wireThreeHop.placeRealComparator(wireComp, EnumFacing.SOUTH);
        assertEquals(0, wireThreeHop.insertFullStackIntoWest(new BlockPos(12, 64, 9)));
        assertEquals(0, wireThreeHop.comparatorTicks.getOrDefault(wireComp, 0));
        assertEquals(0, wireThreeHop.unloadedDiagonalGets + wireThreeHop.otherUnloadedGets);

        DiagonalRig sideBorder = new DiagonalRig(new BlockPos(14, 64, 15), new BlockPos(15, 64, 15), false);
        BlockPos southComp = new BlockPos(15, 64, 16);
        sideBorder.placeRealComparator(southComp, EnumFacing.NORTH);
        assertEquals(0, sideBorder.insertFullStackIntoWest(new BlockPos(13, 64, 15)));
        assertEquals(0, sideBorder.comparatorTicks.getOrDefault(southComp, 0));
        assertEquals(0, sideBorder.unloadedDiagonalGets + sideBorder.otherUnloadedGets);
    }

    @Test
    void floatingComparatorWithoutSupportIsSkippedWithoutUnloadedChunkLoads() {
        DiagonalRig rig = new DiagonalRig(new BlockPos(13, 64, 8), new BlockPos(14, 64, 8), true);
        BlockPos compPos = new BlockPos(14, 64, 7);
        rig.placeRealComparator(compPos, EnumFacing.SOUTH);
        rig.states.put(compPos.down(), Blocks.AIR.getDefaultState());

        assertEquals(0, rig.insertFullStackIntoWest(new BlockPos(12, 64, 8)));
        assertEquals(0, rig.comparatorTicks.getOrDefault(compPos, 0));
        assertEquals(Blocks.UNPOWERED_COMPARATOR, rig.world.getBlockState(compPos).getBlock());
        assertEquals(0, rig.unloadedDiagonalGets + rig.otherUnloadedGets);
    }

    private static final class DiagonalRig {
        final Map<BlockPos, IBlockState> states = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> comparatorTicks = new HashMap<>();
        final BlockPos westPos, eastPos;
        final World world;
        int unloadedDiagonalGets, otherUnloadedGets;

        DiagonalRig(BlockPos westPos, BlockPos eastPos, boolean onlyOriginChunk) {
            this.westPos = westPos;
            this.eastPos = eastPos;
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
                    if (onlyOriginChunk) return x == 0 && z == 0;
                    return (x == 0 && z == 0) || (x == 1 && z == 0) || (x == 0 && z == 1);
                }
                @Override public @NotNull Chunk getChunk(int cx, int cz) {
                    if (cx == 1 && cz == 1) unloadedDiagonalGets++;
                    else if (!isChunkLoaded(cx, cz, false)) otherUnloadedGets++;
                    return null;
                }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                    if (!isChunkLoaded(cx, cz, false)) { getChunk(cx, cz); return Blocks.AIR.getDefaultState(); }
                    IBlockState state = states.get(pos);
                    if (state != null) return state;
                    return pos.getY() < 64 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos);
                    return tiles.get(pos);
                }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {}
                @Override public boolean setBlockState(@NotNull BlockPos pos, @NotNull IBlockState newState, int flags) {
                    states.put(pos.toImmutable(), newState);
                    return true;
                }
                @Override public void updateBlockTick(@NotNull BlockPos pos, @NotNull Block b, int d, int p) {
                    comparatorTicks.merge(pos.toImmutable(), 1, Integer::sum);
                }
                @Override public <T extends Entity> @NotNull List<T> getEntitiesWithinAABB(@NotNull Class<? extends T> c, @NotNull AxisAlignedBB bb, @Nullable Predicate<? super T> f) {
                    return Collections.emptyList();
                }
            };
            placeChest(westPos);
            placeChest(eastPos);
        }

        private void placeChest(BlockPos pos) {
            states.put(pos, Blocks.CHEST.getDefaultState());
            TileEntityChest ch = new TileEntityChest(BlockChest.Type.BASIC);
            ch.setWorld(world); ch.setPos(pos); tiles.put(pos, ch);
        }

        TileEntityComparator placeRealComparator(BlockPos pos, EnumFacing facing) {
            states.put(pos, Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockHorizontal.FACING, facing));
            TileEntityComparator te = new TileEntityComparator();
            te.setWorld(world); te.setPos(pos); tiles.put(pos, te);
            return te;
        }

        int insertFullStackIntoWest(BlockPos scanOrigin) {
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(world, scanOrigin, 24);
            assertEquals(54, scanned.getSlots());
            assertTrue(scanned.insertItem(0, new ItemStack(Items.PAPER, 64), false).isEmpty());
            return unloadedDiagonalGets + otherUnloadedGets;
        }
    }
}
