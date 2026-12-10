package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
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
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorkbenchDoubleChestBorderPairingTest {

    private static Capability<IItemHandler> previousItemCap;
    private static MTEManager previousMteManager;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) GregTechAPI.mteManager = MTEManager.getInstance();
    }

    @AfterAll
    static void tearDown() {
        GregTechAPI.mteManager = previousMteManager;
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void workbenchFourHoppersAndBorderDoubleChestYields74SlotsAndZeroChunk10Loads() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = borderWorld(tiles, false, chunk10Gets);
        for (int z = 3; z <= 6; z++) placeHopper(tiles, new BlockPos(15, 64, z));
        placeChest(world, tiles, new BlockPos(14, 64, 7), BlockChest.Type.BASIC, Items.DIAMOND);
        placeChest(world, tiles, new BlockPos(15, 64, 7), BlockChest.Type.BASIC, Items.EMERALD);
        BlockPos origin = new BlockPos(15, 64, 2);

        ItemHandlerList wbConnected = scanWorkbench(world, origin).getConnectedInventory();
        assertEquals(74, wbConnected.getSlots());
        assertEquals(Items.DIAMOND, wbConnected.getStackInSlot(20).getItem());
        assertEquals(Items.EMERALD, wbConnected.getStackInSlot(47).getItem());
        assertEquals(74, scanCover(world, origin).getConnectedInventory().getSlots());
        assertEquals(0, chunk10Gets.get());
    }

    @Test
    void borderDoubleChestMatchesVanillaSlotOrderingOnBothHorizontalAxes() {
        BlockPos[][] pairs = {
                { new BlockPos(14, 64, 7), new BlockPos(15, 64, 7), new BlockPos(15, 64, 6) },
                { new BlockPos(15, 64, 7), new BlockPos(15, 64, 8), new BlockPos(14, 64, 8) }
        };
        for (BlockPos[] p : pairs) {
            Map<BlockPos, TileEntity> borderTiles = new HashMap<>(), fullTiles = new HashMap<>();
            AtomicInteger chunk10Gets = new AtomicInteger();
            World border = borderWorld(borderTiles, false, chunk10Gets);
            World loaded = borderWorld(fullTiles, true, new AtomicInteger());
            placeChest(border, borderTiles, p[0], BlockChest.Type.BASIC, Items.APPLE);
            placeChest(border, borderTiles, p[1], BlockChest.Type.BASIC, Items.BREAD);
            TileEntityChest upper = placeChest(loaded, fullTiles, p[0], BlockChest.Type.BASIC, Items.APPLE);
            placeChest(loaded, fullTiles, p[1], BlockChest.Type.BASIC, Items.BREAD);
            IItemHandler vanilla = upper.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH);
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(border, p[2], 24);
            assertEquals(54, scanned.getSlots());
            assertEquals(vanilla.getStackInSlot(0).getItem(), scanned.getStackInSlot(0).getItem());
            assertEquals(vanilla.getStackInSlot(27).getItem(), scanned.getStackInSlot(27).getItem());
            assertEquals(0, chunk10Gets.get());
        }
    }

    @Test
    void visitingBothHalvesInEitherOrderNeverDoubleCountsAndExpandsThroughPartner() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = borderWorld(tiles, false, chunk10Gets);
        placeHopper(tiles, new BlockPos(13, 64, 7));
        placeChest(world, tiles, new BlockPos(14, 64, 7), BlockChest.Type.BASIC, null);
        placeChest(world, tiles, new BlockPos(15, 64, 7), BlockChest.Type.BASIC, null);
        placeHopper(tiles, new BlockPos(15, 64, 8));

        assertEquals(64, IWorkbenchHolder.scanConnectedInventories(world, new BlockPos(14, 64, 6), 40).getSlots());
        assertEquals(64, IWorkbenchHolder.scanConnectedInventories(world, new BlockPos(15, 64, 6), 40).getSlots());
        assertEquals(0, chunk10Gets.get());
    }

    @Test
    void trappedAndNormalChestsAtBorderAreNotPaired() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>(), pairOnly = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = borderWorld(tiles, false, chunk10Gets), pairWorld = borderWorld(pairOnly, false, chunk10Gets);
        for (int z = 3; z <= 6; z++) placeHopper(tiles, new BlockPos(15, 64, z));
        placeChest(world, tiles, new BlockPos(14, 64, 7), BlockChest.Type.BASIC, null);
        placeChest(world, tiles, new BlockPos(15, 64, 7), BlockChest.Type.TRAP, null);
        placeChest(pairWorld, pairOnly, new BlockPos(14, 64, 7), BlockChest.Type.BASIC, null);
        placeChest(pairWorld, pairOnly, new BlockPos(15, 64, 7), BlockChest.Type.TRAP, null);

        assertEquals(47, scanWorkbench(world, new BlockPos(15, 64, 2)).getConnectedInventory().getSlots());
        ItemHandlerList separate = IWorkbenchHolder.scanConnectedInventories(pairWorld, new BlockPos(15, 64, 6), 24);
        assertEquals(54, separate.getSlots());
        assertEquals(2, separate.getBackingHandlers().size());
        assertEquals(0, chunk10Gets.get());
    }

    private static TileEntityChest placeChest(World world, Map<BlockPos, TileEntity> tiles, BlockPos pos,
                                            BlockChest.Type type, @Nullable Item marker) {
        TileEntityChest chest = new TileEntityChest(type);
        chest.setWorld(world);
        chest.setPos(pos);
        tiles.put(pos, chest);
        if (marker != null) chest.setInventorySlotContents(0, new ItemStack(marker, 1));
        return chest;
    }

    private static void placeHopper(Map<BlockPos, TileEntity> tiles, BlockPos pos) {
        ItemStackHandler inv = new ItemStackHandler(5);
        tiles.put(pos, new TileEntity() {
            @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
            @SuppressWarnings("unchecked") @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) inv : null; }
        });
    }

    private static MetaTileEntityWorkbench scanWorkbench(World targetWorld, BlockPos targetPos) {
        MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_double_border"));
        new MetaTileEntityHolder() {
            { setWorld(targetWorld); setPos(targetPos); setRawMetaTileEntity(wb); }
            @Override public @NotNull Block getBlockType() { return Blocks.AIR; }
            @Override public int getBlockMetadata() { return 0; }
        };
        wb.getAvailableHandlers();
        return wb;
    }

    private static CoverCraftingTable scanCover(World world, BlockPos pos) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "ct_double_border"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverableView view = Mockito.mock(CoverableView.class);
        Mockito.when(view.getWorld()).thenReturn(world);
        Mockito.when(view.getPos()).thenReturn(pos);
        CoverCraftingTable cover = new CoverCraftingTable(def, view, EnumFacing.NORTH);
        cover.getAvailableHandlers();
        return cover;
    }

    private static World borderWorld(Map<BlockPos, TileEntity> tiles, boolean chunk10Loaded, AtomicInteger chunk10Gets) {
        EntityPlayer c = ItemHandlerTestSupport.createMinimalPlayer();
        return new World(null, c.world.getWorldInfo(), c.world.provider, c.world.profiler, false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return (x == 0 && z == 0) || (chunk10Loaded && x == 1 && z == 0); }
            @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx == 1 && cz == 0) chunk10Gets.incrementAndGet(); return null; }
            @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                if (!isChunkLoaded(cx, cz, false)) { getChunk(cx, cz); return Blocks.AIR.getDefaultState(); }
                if (tiles.get(pos) instanceof TileEntityChest ch) return ch.getChestType() == BlockChest.Type.TRAP ? Blocks.TRAPPED_CHEST.getDefaultState() : Blocks.CHEST.getDefaultState();
                return Blocks.AIR.getDefaultState();
            }
            @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos);
                return tiles.get(pos);
            }
            @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {}
        };
    }
}
