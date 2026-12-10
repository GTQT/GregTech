package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.BlockChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchBorderChestSubclassAndSizeTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void borderChestSubclassOverridingGetCapabilityUsesCustomCapabilityInsteadOfBorderFallback() {
        BorderWorldRig rig = new BorderWorldRig();
        BlockPos borderPos = new BlockPos(15, 64, 7);
        ItemStackHandler northCap = new ItemStackHandler(5);
        ItemStackHandler southCap = new ItemStackHandler(9);
        TileEntityChest customBorderChest = new TileEntityChest(BlockChest.Type.BASIC) {
            @SuppressWarnings("unchecked") @Nullable @Override
            public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing facing) {
                if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
                    return (T) (facing == EnumFacing.NORTH ? northCap : southCap);
                }
                return super.getCapability(cap, facing);
            }
        };
        rig.placeChest(borderPos, customBorderChest);
        assertSame(northCap, IWorkbenchHolder.resolveChestHandler(
                rig.world, borderPos, customBorderChest, EnumFacing.NORTH, new HashSet<>()));
        assertSame(southCap, IWorkbenchHolder.resolveChestHandler(
                rig.world, borderPos, customBorderChest, EnumFacing.SOUTH, new HashSet<>()));

        TileEntityChest vanillaSub = new TileEntityChest(BlockChest.Type.BASIC) {
            @Override public void markDirty() { super.markDirty(); }
        };
        rig.placeChest(borderPos, vanillaSub);
        IItemHandler guarded = IWorkbenchHolder.resolveChestHandler(
                rig.world, borderPos, vanillaSub, EnumFacing.NORTH, new HashSet<>());
        assertNotSame(vanillaSub.getSingleChestHandler(), guarded);
        assertEquals(27, guarded.getSlots());
        assertEquals(0, rig.unloadedGets);
    }

    @Test
    void non27DoubleChestComputesActualUpperAndLowerSlotCountsAndRoutesBothHalves() {
        BorderWorldRig rig = new BorderWorldRig();
        BlockPos westPos = new BlockPos(14, 64, 7);
        BlockPos eastPos = new BlockPos(15, 64, 7);
        SizedChest upper = rig.placeChest(westPos, new SizedChest(54));
        SizedChest lower = rig.placeChest(eastPos, new SizedChest(36));

        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(15, 64, 6), 8);
        assertEquals(90, scanned.getSlots());

        assertTrue(scanned.insertItem(53, new ItemStack(Items.DIAMOND, 4), false).isEmpty());
        assertTrue(scanned.insertItem(54, new ItemStack(Items.EMERALD, 7), false).isEmpty());
        assertTrue(scanned.insertItem(89, new ItemStack(Items.GOLD_INGOT, 3), false).isEmpty());

        assertEquals(4, upper.getStackInSlot(53).getCount());
        assertEquals(7, lower.getStackInSlot(0).getCount());
        assertEquals(3, lower.getStackInSlot(35).getCount());
        assertEquals(0, scanned.getSlotLimit(90));
        assertFalse(scanned.isItemValid(90, new ItemStack(Items.PAPER)));
        assertFalse(ItemHandlerList.isSlotModifiable(scanned, 90));
        assertEquals(0, rig.unloadedGets);
    }

    private static final class SizedChest extends TileEntityChest {

        private final NonNullList<ItemStack> sized;

        SizedChest(int size) {
            super(BlockChest.Type.BASIC);
            this.sized = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        @Override public int getSizeInventory() { return sized.size(); }
        @Override protected @NotNull NonNullList<ItemStack> getItems() { return sized; }
    }

    private static final class BorderWorldRig {

        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final World world;
        int unloadedGets;

        BorderWorldRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx != 0 || cz != 0) unloadedGets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) {
                        getChunk(pos.getX() >> 4, pos.getZ() >> 4);
                        return Blocks.AIR.getDefaultState();
                    }
                    return tiles.get(pos) instanceof TileEntityChest ? Blocks.CHEST.getDefaultState() : Blocks.AIR.getDefaultState();
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos pos) {
                    if (!isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, false)) throw new AssertionError("Unloaded: " + pos);
                    return tiles.get(pos);
                }
                @Override public void markChunkDirty(@NotNull BlockPos pos, @NotNull TileEntity te) {}
            };
        }

        <T extends TileEntityChest> T placeChest(BlockPos pos, T chest) {
            chest.setWorld(world);
            chest.setPos(pos);
            tiles.put(pos, chest);
            return chest;
        }
    }
}
