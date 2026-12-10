package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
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
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchBorderDoubleChestGuardTest {

    private static Capability<IItemHandler> prevCap;
    private static boolean[] prevNea;
    private static MTEManager prevMte;

    @BeforeAll static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); prevNea = WorkbenchTestHarness.disableNeaModCheck();
        prevMte = GregTechAPI.mteManager; if (GregTechAPI.mteManager == null) GregTechAPI.mteManager = MTEManager.getInstance();
    }
    @AfterAll static void tearDown() {
        GregTechAPI.mteManager = prevMte; WorkbenchTestHarness.restoreNeaModCheck(prevNea); ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test void breakingWestHalfAfterScanRejectsBrokenHalfAndKeepsEastHalfLive() {
        TestRig rig = new TestRig();
        rig.east.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 4));
        ItemHandlerList connected = rig.scanWorkbench();
        int before = count(rig.west, rig.east) + 9;
        rig.breakChest(rig.westPos, rig.west);

        ItemStack rejected = assertBrokenSlot(connected, 20, rig.west);
        assertTrue(ItemHandlerList.isSlotModifiable(connected, 47));
        assertEquals(64, connected.getSlotLimit(47));
        assertTrue(connected.isItemValid(48, new ItemStack(Items.PAPER)));
        assertTrue(connected.insertItem(48, rejected, false).isEmpty());
        ItemStack extracted = connected.extractItem(47, 2, false);
        assertEquals(2, extracted.getCount());
        assertEquals(before, count(rig.west, rig.east) + extracted.getCount());
        assertEquals(0, rig.chunk10Gets);
    }

    @Test void breakingEastHalfAndReplacingWestHalfRejectsBothStaleHalves() {
        TestRig rig = new TestRig();
        rig.west.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3));
        ItemHandlerList connected = rig.scanWorkbench();
        int before = count(rig.west, rig.east) + 9;
        rig.breakChest(rig.eastPos, rig.east);
        assertBrokenSlot(connected, 47, rig.east);
        assertTrue(ItemHandlerList.isSlotModifiable(connected, 20));
        assertEquals(3, connected.getStackInSlot(20).getCount());

        TrackingChest replacement = rig.placeChest(rig.westPos);
        assertFalse(rig.west.isInvalid());
        ItemStack rem = assertBrokenSlot(connected, 20, replacement);
        assertEquals(3, rig.west.getStackInSlot(0).getCount());
        assertEquals(before, count(rig.west, rig.east, replacement) + rem.getCount());
        assertEquals(0, rig.chunk10Gets);
    }

    @Test void eastHalfMutationsNotifyWestPartnerWithoutUnloadedChunkLoads() {
        TestRig rig = new TestRig();
        rig.east.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 64));
        ItemHandlerList connected = rig.scanWorkbench();
        rig.west.dirtyCount = 0; rig.chunkDirtyCalls.clear(); rig.neighborCalls = 0;
        int before = count(rig.west, rig.east) + 11;

        assertTrue(connected.insertItem(48, new ItemStack(Items.PAPER, 9), true).isEmpty());
        assertEquals(64, connected.extractItem(47, 64, true).getCount());
        assertEquals(9, connected.insertItem(47, new ItemStack(Items.PAPER, 9), false).getCount());
        assertTrue(connected.extractItem(48, 0, false).isEmpty());
        assertEquals(0, rig.west.dirtyCount + rig.chunkDirtyCalls.getOrDefault(rig.westPos, 0) + rig.neighborCalls);

        assertTrue(connected.insertItem(48, new ItemStack(Items.PAPER, 9), false).isEmpty());
        ItemStack taken = connected.extractItem(48, 9, false);
        connected.setStackInSlot(48, new ItemStack(Items.PAPER, 2));
        assertEquals(0, rig.west.dirtyCount);
        assertEquals(3, rig.chunkDirtyCalls.getOrDefault(rig.westPos, 0)); assertEquals(3, rig.neighborCalls);
        assertEquals(before, count(rig.west, rig.east) + taken.getCount()); assertEquals(0, rig.chunk10Gets);
    }

    @Test void openWorkbenchGuiAndDirectBoundsChecksPreserveConservation() {
        TestRig rig = new TestRig();
        ItemHandlerList connected = rig.scanWorkbench();
        IItemHandler border = connected.getBackingHandlers().stream().filter(h -> h.getSlots() == 54).findFirst().get();
        assertFalse(((ISlotModifiableHandler) border).isSlotModifiable(-1) || ((ISlotModifiableHandler) border).isSlotModifiable(54));
        assertEquals(0, border.getSlotLimit(-1) + border.getSlotLimit(54));
        assertTrue(border.getStackInSlot(-1).isEmpty() && border.getStackInSlot(54).isEmpty());
        assertFalse(border.isItemValid(-1, new ItemStack(Items.PAPER)) || border.isItemValid(54, new ItemStack(Items.PAPER)));
        InventoryViewHandler view = new InventoryViewHandler(() -> connected, 74, 9);
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, 20), new InventoryViewSlot(view, 47));
        player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        int before = count(rig.west, rig.east) + 9;
        rig.breakChest(rig.westPos, rig.west);
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(9, player.inventory.getItemStack().getCount());
        container.slotClick(1, 0, ClickType.PICKUP, player);
        assertTrue(player.inventory.getItemStack().isEmpty());
        assertEquals(9, rig.east.getStackInSlot(0).getCount());
        assertEquals(0, rig.chunkDirtyCalls.getOrDefault(rig.westPos, 0) + rig.neighborCalls + rig.chunk10Gets);
        assertEquals(before, count(rig.west, rig.east) + player.inventory.getItemStack().getCount());
    }

    private static ItemStack assertBrokenSlot(IItemHandlerModifiable h, int slot, TileEntityChest chest) {
        assertFalse(ItemHandlerList.isSlotModifiable(h, slot) || h.isItemValid(slot, new ItemStack(Items.PAPER)));
        assertTrue(h.getStackInSlot(slot).isEmpty() && h.extractItem(slot, 4, false).isEmpty());
        assertEquals(0, h.getSlotLimit(slot));
        ItemStack rem = h.insertItem(slot, new ItemStack(Items.PAPER, 9), false);
        assertEquals(9, rem.getCount());
        h.setStackInSlot(slot, new ItemStack(Items.PAPER, 9));
        assertTrue(chest.isEmpty());
        return rem;
    }

    private static int count(TileEntityChest... chests) {
        int total = 0; for (TileEntityChest c : chests) for (int i = 0; i < c.getSizeInventory(); i++) total += c.getStackInSlot(i).getCount(); return total;
    }

    private static final class TrackingChest extends TileEntityChest {
        int dirtyCount; TrackingChest() { super(BlockChest.Type.BASIC); }
        @Override public void markDirty() { dirtyCount++; super.markDirty(); }
    }

    private static final class TestRig {
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final Map<BlockPos, Integer> chunkDirtyCalls = new HashMap<>();
        final BlockPos westPos = new BlockPos(14, 64, 7), eastPos = new BlockPos(15, 64, 7), probePos = new BlockPos(14, 64, 6);
        final World borderWorld;
        final TrackingChest west, east;
        int chunk10Gets, neighborCalls;

        TestRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            Block probe = new Block(Material.CIRCUITS) { @Override public void onNeighborChange(@NotNull IBlockAccess w, @NotNull BlockPos p, @NotNull BlockPos n) { if (n.equals(westPos)) neighborCalls++; } };
            this.borderWorld = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx == 1 && cz == 0) chunk10Gets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos p) {
                    if (!isChunkLoaded(p.getX() >> 4, p.getZ() >> 4, false)) { getChunk(p.getX() >> 4, p.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    return p.equals(probePos) ? probe.getDefaultState() : (tiles.get(p) instanceof TileEntityChest ? Blocks.CHEST.getDefaultState() : Blocks.AIR.getDefaultState());
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos p) { if (!isChunkLoaded(p.getX() >> 4, p.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + p); return tiles.get(p); }
                @Override public void markChunkDirty(@NotNull BlockPos p, @NotNull TileEntity te) { chunkDirtyCalls.merge(p.toImmutable(), 1, Integer::sum); }
            };
            for (int z = 3; z <= 6; z++) { ItemStackHandler inv = new ItemStackHandler(5); tiles.put(new BlockPos(15, 64, z), new TileEntity() {
                @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
                @SuppressWarnings("unchecked") @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) inv : null; }
            }); }
            this.west = placeChest(westPos); this.east = placeChest(eastPos);
        }

        TrackingChest placeChest(BlockPos pos) { TrackingChest ch = new TrackingChest(); ch.setWorld(borderWorld); ch.setPos(pos); tiles.put(pos, ch); return ch; }
        void breakChest(BlockPos pos, TrackingChest chest) { chest.invalidate(); tiles.remove(pos); }
        ItemHandlerList scanWorkbench() {
            MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_guard"));
            new MetaTileEntityHolder() { { setWorld(borderWorld); setPos(new BlockPos(15, 64, 2)); setRawMetaTileEntity(wb); } @Override public @NotNull Block getBlockType() { return Blocks.AIR; } @Override public int getBlockMetadata() { return 0; } };
            wb.getAvailableHandlers(); assertEquals(74, wb.getConnectedInventory().getSlots()); return wb.getConnectedInventory();
        }
    }
}
