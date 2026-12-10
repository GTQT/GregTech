package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.items.itemhandlers.FilteredExportItemHandler;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchHeterogeneousSlotMatrixTest {

    private static Capability<IItemHandler> prevCap;
    private static boolean[] prevNea;

    @BeforeAll static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevNea = WorkbenchTestHarness.disableNeaModCheck();
    }

    @AfterAll static void tearDown() {
        WorkbenchTestHarness.restoreNeaModCheck(prevNea);
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test void shulkerBoxRejectsNestingOnPickupAndHotbarSwap() {
        MatrixRig rig = new MatrixRig();
        TrackingShulkerBox shulker = rig.placeShulker(new BlockPos(1, 64, 0));
        shulker.setInventorySlotContents(0, new ItemStack(Items.PAPER, 5));
        shulker.dirtyCount = 0;
        WorkbenchContainer c = rig.openContainer(new BlockPos(0, 64, 0), 2);
        rig.player.inventory.setItemStack(new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1));
        c.slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertEquals(Blocks.PURPLE_SHULKER_BOX, Block.getBlockFromItem(rig.player.inventory.getItemStack().getItem()));
        assertEquals(Items.PAPER, shulker.getStackInSlot(0).getItem());
        assertEquals(5, shulker.getStackInSlot(0).getCount());
        assertEquals(0, shulker.dirtyCount);
        rig.player.inventory.setItemStack(ItemStack.EMPTY);
        rig.player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1));
        c.slotClick(0, 0, ClickType.SWAP, rig.player);
        assertEquals(Blocks.PURPLE_SHULKER_BOX, Block.getBlockFromItem(rig.player.inventory.getStackInSlot(0).getItem()));
        assertEquals(Items.PAPER, shulker.getStackInSlot(0).getItem());
        assertEquals(0, shulker.dirtyCount);
    }

    @Test void shulkerBoxAllowsValidSwapAndPureEmptyDragHover() {
        MatrixRig rig = new MatrixRig();
        TrackingShulkerBox shulker = rig.placeShulker(new BlockPos(1, 64, 0));
        shulker.setInventorySlotContents(0, new ItemStack(Items.PAPER, 5));
        shulker.dirtyCount = 0;
        WorkbenchContainer c = rig.openContainer(new BlockPos(0, 64, 0), 2);
        rig.player.inventory.setItemStack(new ItemStack(Blocks.COBBLESTONE, 4));
        c.slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertEquals(Blocks.COBBLESTONE, Block.getBlockFromItem(shulker.getStackInSlot(0).getItem()));
        assertEquals(4, shulker.getStackInSlot(0).getCount());
        assertEquals(Items.PAPER, rig.player.inventory.getItemStack().getItem());
        assertEquals(5, rig.player.inventory.getItemStack().getCount());
        shulker.dirtyCount = 0;
        rig.player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(1, 1, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(-999, 0, ClickType.PICKUP, rig.player);
        assertEquals(0, shulker.dirtyCount);
        assertTrue(shulker.getStackInSlot(1).isEmpty());
        assertEquals(9, rig.player.inventory.getItemStack().getCount());
    }

    @Test void furnaceRejectsOutputSlotPlacementAndAllowsFuelSwap() {
        MatrixRig rig = new MatrixRig();
        TileEntityFurnace bottom = rig.placeFurnace(new BlockPos(0, 65, 0));
        TileEntityFurnace side = rig.placeFurnace(new BlockPos(1, 64, 0));
        side.setInventorySlotContents(1, new ItemStack(Items.COAL, 4));
        WorkbenchContainer c = rig.openContainer(new BlockPos(0, 64, 0), 3);
        rig.player.inventory.setItemStack(new ItemStack(Blocks.COBBLESTONE, 2));
        c.slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertTrue(bottom.getStackInSlot(2).isEmpty());
        bottom.setInventorySlotContents(2, new ItemStack(Items.IRON_INGOT, 3));
        c.slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertEquals(Items.IRON_INGOT, bottom.getStackInSlot(2).getItem());
        rig.player.inventory.setItemStack(ItemStack.EMPTY);
        rig.player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.COBBLESTONE, 2));
        c.slotClick(0, 0, ClickType.SWAP, rig.player);
        assertEquals(Items.IRON_INGOT, bottom.getStackInSlot(2).getItem());
        rig.player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 2));
        c.slotClick(2, 0, ClickType.PICKUP, rig.player);
        assertEquals(Items.COAL, side.getStackInSlot(1).getItem());
        rig.player.inventory.setItemStack(new ItemStack(Items.BLAZE_ROD, 2));
        c.slotClick(2, 0, ClickType.PICKUP, rig.player);
        assertEquals(Items.BLAZE_ROD, side.getStackInSlot(1).getItem());
        assertEquals(Items.COAL, rig.player.inventory.getItemStack().getItem());
    }

    @Test void customInsertItemSubclassAndCapabilityFlagsEnforced() {
        ItemStackHandler noGold = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return st.getItem() == Items.GOLD_INGOT ? st : super.insertItem(s, st, sim);
            }
        };
        noGold.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        EntityPlayer p = WorkbenchTestHarness.createServerPlayer(null, false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(p, WorkbenchTestHarness.viewSlot(noGold));
        p.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(Items.IRON_INGOT, noGold.getStackInSlot(0).getItem());
        p.inventory.setItemStack(ItemStack.EMPTY);
        p.inventory.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 2));
        c.slotClick(0, 0, ClickType.SWAP, p);
        assertEquals(Items.IRON_INGOT, noGold.getStackInSlot(0).getItem());
        p.inventory.setItemStack(new ItemStack(Items.DIAMOND, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(Items.IRON_INGOT, noGold.getStackInSlot(0).getItem());
        p.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(6, noGold.getStackInSlot(0).getCount());
        assertFalse(ItemHandlerList.hasReadOnlyItemValidity(noGold, 0));
    }

    @Test void hasReadOnlyItemValidityMatchesChestAndWrappersButRejectsSided() {
        MatrixRig rig = new MatrixRig();
        TileEntityShulkerBox shulker = rig.placeTile(new BlockPos(1, 64, 0), Blocks.PURPLE_SHULKER_BOX, new TrackingShulkerBox());
        rig.placeTile(new BlockPos(2, 64, 0), Blocks.CHEST, new TileEntityChest());
        ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(rig.world, new BlockPos(0, 64, 0), 8);
        assertTrue(scanned.hasReadOnlyItemValidity(0));
        assertFalse(scanned.isItemValid(0, new ItemStack(Blocks.PURPLE_SHULKER_BOX)));
        assertTrue(scanned.hasReadOnlyItemValidity(27));
        assertFalse(ItemHandlerList.hasReadOnlyItemValidity(
                shulker.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null), 0));
        ItemHandlerList plain = new ItemHandlerList(new ItemStackHandler(1));
        assertTrue(new InventoryViewHandler(() -> plain, 1, 1).hasReadOnlyItemValidity(0));
        assertTrue(new DualHandler(plain, new FluidTankList(false), false).hasReadOnlyItemValidity(0));
        assertTrue(new ItemContainerSwitchShim(plain).hasReadOnlyItemValidity(0));
        assertTrue(new FilteredExportItemHandler(plain, new ItemFilterContainer(() -> {})).hasReadOnlyItemValidity(0));
        assertFalse(new FilteredExportItemHandler(plain, null).hasReadOnlyItemValidity(0));
    }

    private static final class TrackingShulkerBox extends TileEntityShulkerBox { int dirtyCount; @Override public void markDirty() { dirtyCount++; super.markDirty(); } }

    private static final class MatrixRig {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        final World world;

        MatrixRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos p) { return blocks.getOrDefault(p, Blocks.AIR.getDefaultState()); }
                @Override public TileEntity getTileEntity(@NotNull BlockPos p) { return tiles.get(p); }
                @Override public void markChunkDirty(@NotNull BlockPos p, @NotNull TileEntity te) {}
            };
        }
        <T extends TileEntity> T placeTile(BlockPos p, Block block, T te) {
            te.setWorld(world); te.setPos(p); blocks.put(p, block.getDefaultState()); tiles.put(p, te); return te;
        }
        TrackingShulkerBox placeShulker(BlockPos p) { return placeTile(p, Blocks.PURPLE_SHULKER_BOX, new TrackingShulkerBox()); }
        TileEntityFurnace placeFurnace(BlockPos p) { return placeTile(p, Blocks.FURNACE, new TileEntityFurnace()); }
        WorkbenchContainer openContainer(BlockPos origin, int slotCount) {
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(world, origin, 8);
            InventoryViewHandler view = new InventoryViewHandler(() -> scanned, slotCount, slotCount);
            InventoryViewSlot[] extra = new InventoryViewSlot[slotCount - 1];
            for (int i = 1; i < slotCount; i++) extra[i - 1] = new InventoryViewSlot(view, i);
            return WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, 0), extra);
        }
    }
}
