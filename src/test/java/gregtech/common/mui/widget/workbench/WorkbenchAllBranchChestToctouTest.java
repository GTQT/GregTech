package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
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
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchAllBranchChestToctouTest {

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

    @Test void innerFirstDoubleChestBreakWestRejectsGuiWriteAndConservesItems() {
        ToctouRig rig = new ToctouRig();
        for (int z = 3; z <= 6; z++) rig.placeHopper(new BlockPos(14, 64, z));
        TileEntityChest west = rig.placeChest(new BlockPos(14, 64, 7)), east = rig.placeChest(new BlockPos(15, 64, 7));
        ItemHandlerList connected = rig.scanWorkbench(new BlockPos(14, 64, 2), 74);
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        InventoryViewHandler view = new InventoryViewHandler(() -> connected, 74, 9);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, 20), new InventoryViewSlot(view, 47));
        player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        int before = 9 + count(west, east);

        rig.breakChest(new BlockPos(14, 64, 7), west);
        assertEquals(0, connected.getSlotLimit(20));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(9, player.inventory.getItemStack().getCount());
        assertTrue(west.isEmpty());
        container.slotClick(1, 0, ClickType.PICKUP, player);
        assertTrue(player.inventory.getItemStack().isEmpty());
        assertEquals(9, east.getStackInSlot(0).getCount());
        assertEquals(before, count(west, east) + player.inventory.getItemStack().getCount()); assertEquals(0, rig.chunk10Gets);
    }

    @Test void innerFirstDoubleChestBreakEastAvoidsSlotLimitNpeAndRejectsGuiWrite() {
        ToctouRig rig = new ToctouRig();
        for (int z = 3; z <= 6; z++) rig.placeHopper(new BlockPos(14, 64, z));
        TileEntityChest west = rig.placeChest(new BlockPos(14, 64, 7)), east = rig.placeChest(new BlockPos(15, 64, 7));
        ItemHandlerList connected = rig.scanWorkbench(new BlockPos(14, 64, 2), 74);
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        InventoryViewHandler view = new InventoryViewHandler(() -> connected, 74, 9);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, 47), new InventoryViewSlot(view, 20));
        player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        int before = 9 + count(west, east);

        rig.breakChest(new BlockPos(15, 64, 7), east);
        assertEquals(0, connected.getSlotLimit(47));
        assertFalse(ItemHandlerList.isSlotModifiable(connected, 47) || connected.isItemValid(47, new ItemStack(Items.PAPER)));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(9, player.inventory.getItemStack().getCount());
        assertTrue(east.isEmpty());
        container.slotClick(1, 0, ClickType.PICKUP, player);
        assertTrue(player.inventory.getItemStack().isEmpty());
        assertEquals(9, west.getStackInSlot(0).getCount());
        assertEquals(before, count(west, east) + player.inventory.getItemStack().getCount()); assertEquals(0, rig.chunk10Gets);
    }

    @Test void borderAndInnerSingleChestBreakRejectsGuiWriteAndConservesItems() {
        BlockPos[][] cases = { { new BlockPos(15, 64, 7), new BlockPos(15, 64, 6) }, { new BlockPos(14, 64, 7), new BlockPos(14, 64, 6) } };
        for (BlockPos[] c : cases) {
            ToctouRig rig = new ToctouRig();
            TileEntityChest chest = rig.placeChest(c[0]);
            ItemHandlerList connected = rig.scanWorkbench(c[1], 27);
            EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
            WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(connected));
            player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
            rig.breakChest(c[0], chest);

            assertEquals(0, connected.getSlotLimit(0));
            assertFalse(ItemHandlerList.isSlotModifiable(connected, 0));
            container.slotClick(0, 0, ClickType.PICKUP, player);
            assertEquals(9, player.inventory.getItemStack().getCount());
            assertTrue(chest.isEmpty());
            assertEquals(9, count(chest) + player.inventory.getItemStack().getCount()); assertEquals(0, rig.chunk10Gets);
        }
    }

    @Test void customModdedChestCapabilityPassesThroughUnwrapped() {
        ToctouRig rig = new ToctouRig();
        ItemStackHandler customCap = new ItemStackHandler(5);
        TileEntityChest modded = new TileEntityChest(BlockChest.Type.BASIC) {
            @SuppressWarnings("unchecked") @Nullable @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing facing) {
                return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) customCap : super.getCapability(cap, facing);
            }
        };
        BlockPos pos = new BlockPos(14, 64, 7);
        modded.setWorld(rig.borderWorld); modded.setPos(pos); rig.tiles.put(pos, modded);
        assertSame(customCap, IWorkbenchHolder.resolveChestHandler(rig.borderWorld, pos, modded, EnumFacing.NORTH, new HashSet<>()));
    }

    private static int count(TileEntityChest... chests) {
        int total = 0; for (TileEntityChest c : chests) for (int i = 0; i < c.getSizeInventory(); i++) total += c.getStackInSlot(i).getCount(); return total;
    }

    private static final class ToctouRig {
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final World borderWorld;
        int chunk10Gets;

        ToctouRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.borderWorld = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx == 1 && cz == 0) chunk10Gets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) { getChunk(pos.getX() >> 4, pos.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    return tiles.get(pos) instanceof TileEntityChest ? Blocks.CHEST.getDefaultState() : Blocks.AIR.getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) { if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos); return tiles.get(pos); }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {}
            };
        }

        TileEntityChest placeChest(BlockPos pos) { TileEntityChest ch = new TileEntityChest(BlockChest.Type.BASIC); ch.setWorld(borderWorld); ch.setPos(pos); tiles.put(pos, ch); return ch; }
        void breakChest(BlockPos pos, TileEntityChest ch) { ch.invalidate(); tiles.remove(pos); }
        void placeHopper(BlockPos pos) {
            ItemStackHandler inv = new ItemStackHandler(5);
            tiles.put(pos, new TileEntity() {
                @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
                @SuppressWarnings("unchecked") @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) inv : null; }
            });
        }

        ItemHandlerList scanWorkbench(BlockPos origin, int expectedSlots) {
            MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_toctou"));
            new MetaTileEntityHolder() { { setWorld(borderWorld); setPos(origin); setRawMetaTileEntity(wb); } @Override public @NotNull Block getBlockType() { return Blocks.AIR; } @Override public int getBlockMetadata() { return 0; } };
            wb.getAvailableHandlers();
            assertEquals(expectedSlots, wb.getConnectedInventory().getSlots());
            return wb.getConnectedInventory();
        }
    }
}
