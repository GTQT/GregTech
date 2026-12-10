package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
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
import net.minecraft.item.Item;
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
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchSlotSwapAndQueryPurityTest {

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
    void fullStackSwapAndSmallSlotLimitRightClickDoNotFailOrInvert() {
        ItemStackHandler chest = new ItemStackHandler(2);
        chest.setStackInSlot(0, new ItemStack(Blocks.STONE, 64));
        chest.setStackInSlot(1, new ItemStack(Items.ENDER_PEARL, 16));
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.STONE, 16));
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.ENDER_PEARL, 4));
        InventoryViewHandler view = new InventoryViewHandler(() -> new ItemHandlerList(chest), 2, 2);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player,
                new InventoryViewSlot(view, 0), new InventoryViewSlot(view, 1));

        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(16, chest.getStackInSlot(0).getCount());
        assertEquals(64, player.inventory.getStackInSlot(0).getCount());
        container.slotClick(1, 1, ClickType.SWAP, player);
        assertEquals(4, chest.getStackInSlot(1).getCount());
        assertEquals(16, player.inventory.getStackInSlot(1).getCount());

        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Blocks.STONE, 1));
        player.inventory.setItemStack(new ItemStack(Blocks.STONE, 10));
        WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(single)).slotClick(0, 1, ClickType.PICKUP, player);
        assertEquals(1, single.getStackInSlot(0).getCount());
        assertEquals(10, player.inventory.getItemStack().getCount());
    }

    @Test
    void crossItemQuickMoveAndRejectedPickupEmitZeroSideEffects() {
        BorderRig rig = new BorderRig(new BlockPos(14, 64, 7), new BlockPos(15, 64, 7));
        for (int i = 0; i < 10; i++) rig.east.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 10));
        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(15, 64, 6), 24);
        InventoryViewHandler view = new InventoryViewHandler(() -> scanned, 54, 9);
        InventoryViewSlot[] extra = new InventoryViewSlot[9];
        for (int i = 0; i < 9; i++) extra[i] = new InventoryViewSlot(view, 28 + i);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(rig.player, new InventoryViewSlot(view, 27), extra);
        rig.reset();
        rig.player.inventory.setInventorySlotContents(0, new ItemStack(Items.PAPER, 4));

        container.slotClick(10, 0, ClickType.QUICK_MOVE, rig.player);
        assertEquals(4, rig.player.inventory.getStackInSlot(0).getCount());
        assertEquals(0, rig.west.dirtyCount + rig.east.dirtyCount + rig.chunkDirtyCalls.size() + rig.neighborCalls);

        AtomicInteger changes = new AtomicInteger();
        ItemStackHandler ironOnly = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int s, @NotNull ItemStack st) { return st.getItem() == Items.IRON_INGOT; }
            @Override protected void onContentsChanged(int s) { changes.incrementAndGet(); }
        };
        ironOnly.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        changes.set(0);
        rig.player.inventory.setItemStack(new ItemStack(Item.getItemFromBlock(Blocks.DIRT), 4));
        WorkbenchTestHarness.createContainer(rig.player, WorkbenchTestHarness.viewSlot(ironOnly)).slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertEquals(0, changes.get());
        assertEquals(Items.IRON_INGOT, ironOnly.getStackInSlot(0).getItem());
    }

    @Test
    void readOnlyCrossItemQueriesAcrossStoneBorderTriggerZeroChunkLoadsAndZeroDirty() {
        BorderRig rig = new BorderRig(new BlockPos(13, 64, 15), new BlockPos(14, 64, 15));
        rig.blocks.put(new BlockPos(15, 64, 15), Blocks.STONE);
        rig.east.setInventorySlotContents(0, new ItemStack(Blocks.STONE, 10));
        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(13, 64, 14), 24);
        InventoryViewSlot slot = new InventoryViewSlot(new InventoryViewHandler(() -> scanned, 54, 9), 27);
        rig.reset();

        assertTrue(slot.isItemValid(new ItemStack(Items.PAPER)));
        assertEquals(64, slot.getItemStackLimit(new ItemStack(Items.PAPER)));
        assertEquals(0, rig.west.dirtyCount + rig.east.dirtyCount + rig.chunkDirtyCalls.size() + rig.unloadedGets);
    }

    private static final class TrackingChest extends TileEntityChest {
        int dirtyCount;
        TrackingChest() { super(BlockChest.Type.BASIC); }
        @Override public void markDirty() { dirtyCount++; super.markDirty(); }
    }

    private static final class BorderRig {
        final Map<BlockPos, Block> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> chunkDirtyCalls = new HashMap<>();
        final BlockPos westPos, eastPos, probePos = new BlockPos(14, 64, 6);
        final TrackingChest west, east;
        final EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        final World world;
        int unloadedGets, neighborCalls;

        BorderRig(BlockPos westPos, BlockPos eastPos) {
            this.westPos = westPos; this.eastPos = eastPos;
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            Block probe = new Block(Material.CIRCUITS) { @Override public void onNeighborChange(@NotNull IBlockAccess w, @NotNull BlockPos p, @NotNull BlockPos n) { if (n.equals(westPos)) neighborCalls++; } };
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx != 0 || cz != 0) unloadedGets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos p) {
                    if (!isChunkLoaded(p.getX() >> 4, p.getZ() >> 4, false)) { getChunk(p.getX() >> 4, p.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    if (p.equals(probePos)) return probe.getDefaultState();
                    return blocks.getOrDefault(p, tiles.get(p) instanceof TileEntityChest ? Blocks.CHEST : Blocks.AIR).getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos p) { if (!isChunkLoaded(p.getX() >> 4, p.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + p); return tiles.get(p); }
                @Override public void markChunkDirty(@NotNull BlockPos p, @NotNull TileEntity te) { chunkDirtyCalls.merge(p.toImmutable(), 1, Integer::sum); }
            };
            this.west = placeChest(westPos); this.east = placeChest(eastPos);
        }

        private TrackingChest placeChest(BlockPos p) { TrackingChest ch = new TrackingChest(); ch.setWorld(world); ch.setPos(p); tiles.put(p, ch); return ch; }
        void reset() { west.dirtyCount = 0; east.dirtyCount = 0; chunkDirtyCalls.clear(); neighborCalls = 0; unloadedGets = 0; }
    }
}
