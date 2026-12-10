package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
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

class WorkbenchDragHoverPurityAndSwapTest {

    private static Capability<IItemHandler> prevCap;
    private static boolean[] prevNea;

    @BeforeAll
    static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevNea = WorkbenchTestHarness.disableNeaModCheck();
    }

    @AfterAll
    static void tearDown() {
        WorkbenchTestHarness.restoreNeaModCheck(prevNea);
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void quickCraftHoverAndCancelOnEmptyAndPartialBorderSlotsEmitsZeroSideEffects() {
        DragRig rig = new DragRig();
        rig.east.setInventorySlotContents(1, new ItemStack(Items.PAPER, 5));
        WorkbenchContainer container = rig.openContainer(27, 28);
        rig.resetCounters();
        rig.player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));

        container.slotClick(-999, 0, ClickType.QUICK_CRAFT, rig.player);
        container.slotClick(0, 1, ClickType.QUICK_CRAFT, rig.player);
        container.slotClick(1, 1, ClickType.QUICK_CRAFT, rig.player);
        assertEquals(64, container.getSlot(0).getItemStackLimit(new ItemStack(Items.PAPER)));
        assertEquals(64, container.getSlot(1).getItemStackLimit(new ItemStack(Items.PAPER)));
        container.slotClick(-999, 0, ClickType.PICKUP, rig.player);

        assertEquals(0, rig.west.dirtyCount + rig.east.dirtyCount + rig.neighborCalls);
        assertEquals(0, rig.chunkDirtyCalls.size() + rig.chunk10Gets);
        assertEquals(9, rig.player.inventory.getItemStack().getCount());
        assertTrue(rig.east.getStackInSlot(0).isEmpty());
        assertEquals(5, rig.east.getStackInSlot(1).getCount());
    }

    @Test
    void quickCraftCommitOnBorderDoubleChestNotifiesPartnerAndConservesItems() {
        DragRig rig = new DragRig();
        rig.east.setInventorySlotContents(1, new ItemStack(Items.PAPER, 5));
        WorkbenchContainer container = rig.openContainer(27, 28);
        rig.resetCounters();
        rig.player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        int before = 9 + count(rig.west, rig.east);

        container.slotClick(-999, 0, ClickType.QUICK_CRAFT, rig.player);
        container.slotClick(0, 1, ClickType.QUICK_CRAFT, rig.player);
        container.slotClick(1, 1, ClickType.QUICK_CRAFT, rig.player);
        container.slotClick(-999, 2, ClickType.QUICK_CRAFT, rig.player);

        assertEquals(2, rig.chunkDirtyCalls.getOrDefault(rig.westPos, 0));
        assertEquals(2, rig.neighborCalls);
        assertEquals(4, rig.east.getStackInSlot(0).getCount());
        assertEquals(9, rig.east.getStackInSlot(1).getCount());
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertEquals(before, count(rig.west, rig.east) + rig.player.inventory.getItemStack().getCount());
        assertEquals(0, rig.chunk10Gets);
    }

    @Test
    void pickupClickSwapsDistinctStacksOnBorderDoubleChest() {
        DragRig rig = new DragRig();
        rig.east.setInventorySlotContents(0, new ItemStack(Blocks.STONE, 64));
        WorkbenchContainer container = rig.openContainer(27, 28);
        rig.resetCounters();
        rig.player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));

        int before = 9 + count(rig.west, rig.east);
        container.slotClick(0, 0, ClickType.PICKUP, rig.player);

        assertEquals(Items.PAPER, rig.east.getStackInSlot(0).getItem());
        assertEquals(9, rig.east.getStackInSlot(0).getCount());
        assertEquals(new ItemStack(Blocks.STONE).getItem(), rig.player.inventory.getItemStack().getItem());
        assertEquals(64, rig.player.inventory.getItemStack().getCount());
        assertEquals(before, count(rig.west, rig.east) + rig.player.inventory.getItemStack().getCount());
        assertEquals(1, rig.east.dirtyCount);
        assertEquals(1, rig.chunkDirtyCalls.getOrDefault(rig.westPos, 0));
        assertEquals(1, rig.neighborCalls);
        assertEquals(0, rig.chunk10Gets);
    }

    private static int count(TileEntityChest... chests) {
        int total = 0;
        for (TileEntityChest c : chests) for (int i = 0; i < c.getSizeInventory(); i++) total += c.getStackInSlot(i).getCount();
        return total;
    }

    private static final class TrackingChest extends TileEntityChest {
        int dirtyCount;
        TrackingChest() { super(BlockChest.Type.BASIC); }
        @Override public void markDirty() { dirtyCount++; super.markDirty(); }
    }

    private static final class DragRig {
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> chunkDirtyCalls = new HashMap<>();
        final BlockPos westPos = new BlockPos(14, 64, 7), eastPos = new BlockPos(15, 64, 7), probePos = new BlockPos(14, 64, 6);
        final TrackingChest west, east;
        final EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        final World borderWorld;
        int chunk10Gets, neighborCalls;

        DragRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            Block probe = new Block(Material.CIRCUITS) {
                @Override public void onNeighborChange(@NotNull IBlockAccess w, @NotNull BlockPos p, @NotNull BlockPos n) {
                    if (n.equals(westPos)) neighborCalls++;
                }
            };
            this.borderWorld = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx == 1 && cz == 0) chunk10Gets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) { getChunk(pos.getX() >> 4, pos.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    if (pos.equals(probePos)) return probe.getDefaultState();
                    return tiles.get(pos) instanceof TileEntityChest ? Blocks.CHEST.getDefaultState() : Blocks.AIR.getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) { if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos); return tiles.get(pos); }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) { chunkDirtyCalls.merge(pos.toImmutable(), 1, Integer::sum); }
            };
            this.west = placeChest(westPos);
            this.east = placeChest(eastPos);
        }

        private TrackingChest placeChest(BlockPos pos) { TrackingChest ch = new TrackingChest(); ch.setWorld(borderWorld); ch.setPos(pos); tiles.put(pos, ch); return ch; }

        WorkbenchContainer openContainer(int slotA, int slotB) {
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(borderWorld, new BlockPos(15, 64, 6), 24);
            assertEquals(54, scanned.getSlots());
            InventoryViewHandler view = new InventoryViewHandler(() -> scanned, 54, 9);
            return WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, slotA), new InventoryViewSlot(view, slotB));
        }

        void resetCounters() { west.dirtyCount = 0; east.dirtyCount = 0; chunkDirtyCalls.clear(); neighborCalls = 0; }
    }
}
