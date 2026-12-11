package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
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
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorkbenchChestBorderScanTest {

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
    void realTileEntityChestAtChunkBorderUsesSingleHandlerWithoutLoadingChunk10() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = chunkWorld(tiles, false, chunk10Gets);
        placeChest(world, tiles, new BlockPos(15, 64, 0));
        BlockPos origin = new BlockPos(14, 64, 0);

        MetaTileEntityWorkbench wb = scanWorkbench(world, origin);
        assertEquals(27, wb.getConnectedInventory().getSlots());
        assertEquals(0, chunk10Gets.get());

        CoverCraftingTable cover = scanCover(world, origin);
        assertEquals(27, cover.getConnectedInventory().getSlots());
        assertEquals(0, chunk10Gets.get());
    }

    @Test
    void doubleChestAlongBorderZUsesTwoSingleHandlersWithoutLoadingChunk10() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = chunkWorld(tiles, false, chunk10Gets);
        placeChest(world, tiles, new BlockPos(15, 64, 0));
        placeChest(world, tiles, new BlockPos(15, 64, 1));
        BlockPos origin = new BlockPos(14, 64, 0);

        assertEquals(54, scanWorkbench(world, origin).getConnectedInventory().getSlots());
        assertEquals(54, scanCover(world, origin).getConnectedInventory().getSlots());
        assertEquals(0, chunk10Gets.get());
    }

    @Test
    void doubleChestSpanningLoadedEdgeAndBorderAvoidsDoubleCountingAndChunkLoad() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = chunkWorld(tiles, false, chunk10Gets);
        placeChest(world, tiles, new BlockPos(14, 64, 0));
        placeChest(world, tiles, new BlockPos(15, 64, 0));

        assertEquals(54, scanWorkbench(world, new BlockPos(13, 64, 0)).getConnectedInventory().getSlots());
        assertEquals(54, scanWorkbench(world, new BlockPos(15, 64, 1)).getConnectedInventory().getSlots());
        assertEquals(54, scanCover(world, new BlockPos(15, 64, 1)).getConnectedInventory().getSlots());
        assertEquals(0, chunk10Gets.get());
    }

    @Test
    void fullyLoadedDoubleChestDeduplicatesTo54Slots() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        AtomicInteger chunk10Gets = new AtomicInteger();
        World world = chunkWorld(tiles, true, chunk10Gets);
        placeChest(world, tiles, new BlockPos(14, 64, 0));
        placeChest(world, tiles, new BlockPos(15, 64, 0));

        assertEquals(54, scanWorkbench(world, new BlockPos(13, 64, 0)).getConnectedInventory().getSlots());
        assertEquals(54, scanCover(world, new BlockPos(13, 64, 0)).getConnectedInventory().getSlots());
    }

    private static void placeChest(World world, Map<BlockPos, TileEntity> tiles, BlockPos pos) {
        TileEntityChest chest = new TileEntityChest(BlockChest.Type.BASIC);
        chest.setWorld(world);
        chest.setPos(pos);
        tiles.put(pos, chest);
    }

    private static MetaTileEntityWorkbench scanWorkbench(World targetWorld, BlockPos targetPos) {
        MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_chest_border"));
        new MetaTileEntityHolder() {
            { setWorld(targetWorld); setPos(targetPos); setRawMetaTileEntity(wb); }
            @Override public @NotNull Block getBlockType() { return Blocks.AIR; }
            @Override public int getBlockMetadata() { return 0; }
        };
        wb.getAvailableHandlers();
        return wb;
    }

    private static CoverCraftingTable scanCover(World world, BlockPos pos) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "ct_chest_border"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverableView view = Mockito.mock(CoverableView.class);
        Mockito.when(view.getWorld()).thenReturn(world);
        Mockito.when(view.getPos()).thenReturn(pos);
        CoverCraftingTable cover = new CoverCraftingTable(def, view, EnumFacing.NORTH);
        cover.getAvailableHandlers();
        return cover;
    }

    private static World chunkWorld(Map<BlockPos, TileEntity> tiles, boolean chunk10Loaded,
                                    AtomicInteger chunk10Gets) {
        EntityPlayer c = ItemHandlerTestSupport.createMinimalPlayer();
        return new World(null, c.world.getWorldInfo(), c.world.provider, c.world.profiler, false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
                return (x == 0 && z == 0) || (chunk10Loaded && x == 1 && z == 0);
            }
            @Override public @NotNull Chunk getChunk(int cx, int cz) {
                if (cx == 1 && cz == 0) chunk10Gets.incrementAndGet();
                return null;
            }
            @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                if (!isChunkLoaded(cx, cz, false)) {
                    getChunk(cx, cz);
                    return Blocks.AIR.getDefaultState();
                }
                return tiles.get(pos) instanceof TileEntityChest
                        ? Blocks.CHEST.getDefaultState() : Blocks.AIR.getDefaultState();
            }
            @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) {
                    throw new AssertionError("Unloaded tile query: " + pos);
                }
                return tiles.get(pos);
            }
        };
    }
}
