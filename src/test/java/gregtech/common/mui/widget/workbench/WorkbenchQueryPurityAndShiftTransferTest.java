package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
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
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchQueryPurityAndShiftTransferTest {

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

    @Test void activeFurnacePreservesCookTimeAndZeroDirtyOnQuickMoveAndFullHover() {
        PurityRig rig = new PurityRig();
        TrackingFurnace furnace = rig.placeTile(new BlockPos(0, 63, 0), Blocks.FURNACE, new TrackingFurnace());
        TileEntityChest chest = rig.placeTile(new BlockPos(1, 64, 0), Blocks.CHEST, new TileEntityChest());
        furnace.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT, 10));
        furnace.setField(2, 150);
        furnace.dirtyCount = 0;
        WorkbenchContainer c = rig.openContainer(new BlockPos(0, 64, 0), 2);
        rig.player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.COBBLESTONE, 1));
        c.slotClick(2, 0, ClickType.QUICK_MOVE, rig.player);
        assertEquals(150, furnace.getField(2));
        assertEquals(0, furnace.dirtyCount);
        assertEquals(1, chest.getStackInSlot(0).getCount());

        furnace.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT, 64));
        furnace.setField(2, 150);
        furnace.dirtyCount = 0;
        rig.player.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 9));
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(0, 1, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(-999, 0, ClickType.PICKUP, rig.player);
        assertEquals(150, furnace.getField(2));
        assertEquals(0, furnace.dirtyCount);
    }

    @Test void borderShulkerBoxQueriesAndRejectedOpsEmitZeroDirtyAndZeroUnloadedLoads() {
        PurityRig rig = new PurityRig();
        TrackingShulker shulker = rig.placeTile(new BlockPos(14, 64, 8), Blocks.PURPLE_SHULKER_BOX, new TrackingShulker());
        rig.blocks.put(new BlockPos(15, 64, 8), Blocks.STONE.getDefaultState());
        shulker.setInventorySlotContents(0, new ItemStack(Items.PAPER, 5));
        shulker.setInventorySlotContents(1, new ItemStack(Items.PAPER, 64));
        WorkbenchContainer c = rig.openContainer(new BlockPos(13, 64, 8), 3);
        shulker.dirtyCount = 0;
        rig.unloadedGets = 0;

        rig.player.inventory.setItemStack(new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1));
        c.slotClick(0, 0, ClickType.PICKUP, rig.player);
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1)));
        rig.player.inventory.setItemStack(ItemStack.EMPTY);
        rig.player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1));
        c.slotClick(0, 0, ClickType.SWAP, rig.player);
        c.slotClick(3, 0, ClickType.QUICK_MOVE, rig.player);
        rig.player.inventory.setItemStack(new ItemStack(Items.PAPER, 9));
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(1, 1, ClickType.QUICK_CRAFT, rig.player);
        c.slotClick(-999, 0, ClickType.PICKUP, rig.player);
        assertEquals(0, shulker.dirtyCount + rig.unloadedGets);
    }

    @Test void dispenserGTItemStackAndSingleHandlerEmitZeroCallbacksOnOccupiedQuery() {
        AtomicInteger dispDirty = new AtomicInteger();
        InvWrapper dispenser = new InvWrapper(new TileEntityDispenser() {
            @Override public void markDirty() { dispDirty.incrementAndGet(); }
        });
        dispenser.setStackInSlot(0, new ItemStack(Items.ARROW, 5));
        dispDirty.set(0);
        InventoryViewSlot dispSlot = WorkbenchTestHarness.viewSlot(dispenser);
        assertTrue(dispSlot.isItemValid(new ItemStack(Items.PAPER)));
        assertEquals(64, dispSlot.getItemStackLimit(new ItemStack(Items.PAPER)));
        assertEquals(0, dispDirty.get());

        GTItemStackHandler gt = new GTItemStackHandler(null, 2);
        gt.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        gt.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 5));
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(gt, 0));
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(new NotifiableItemStackHandler(null, 1, null, false), 0));
        gt.setAllowSameItemInsert(false);
        assertFalse(ItemHandlerList.hasReadOnlyItemValidity(gt, 0));
        InventoryViewSlot gtSlot = WorkbenchTestHarness.viewSlot(gt);
        assertFalse(gtSlot.isItemValid(new ItemStack(Items.GOLD_INGOT)));
        assertTrue(gtSlot.isItemValid(new ItemStack(Items.DIAMOND)));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(gt, 0, new ItemStack(Items.GOLD_INGOT)));
    }

    @Test void singleHandlerAndShiftTransferSlotEnforceInsertRestrictionsWithoutBypass() {
        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Blocks.STONE, 1));
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(single, 0));
        assertTrue(WorkbenchTestHarness.viewSlot(single).isItemValid(new ItemStack(Blocks.STONE, 10)));

        TileEntityShulkerBox rawShulker = new TileEntityShulkerBox();
        IItemHandler rawWrapper = rawShulker.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
        assertFalse(CraftingRecipeLogic.transferToShiftSlots(
                ShiftTransferSlot.fromHandler((IItemHandlerModifiable) rawWrapper),
                new ItemStack(Blocks.PURPLE_SHULKER_BOX, 1)));
        assertTrue(rawShulker.getStackInSlot(0).isEmpty());

        ItemStackHandler noGold = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return st.getItem() == Items.GOLD_INGOT ? st : super.insertItem(s, st, sim);
            }
        };
        assertFalse(CraftingRecipeLogic.transferToShiftSlots(
                ShiftTransferSlot.fromHandler(noGold), new ItemStack(Items.GOLD_INGOT, 4)));
        assertTrue(noGold.getStackInSlot(0).isEmpty());
    }

    private static final class TrackingFurnace extends TileEntityFurnace { int dirtyCount; @Override public void markDirty() { dirtyCount++; super.markDirty(); } }
    private static final class TrackingShulker extends TileEntityShulkerBox { int dirtyCount; @Override public void markDirty() { dirtyCount++; super.markDirty(); } }

    private static final class PurityRig {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        final EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        final World world;
        int unloadedGets;

        PurityRig() {
            World base = ItemHandlerTestSupport.createMinimalPlayer().world;
            this.world = new World(null, base.getWorldInfo(), base.provider, base.profiler, false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
                @Override public @NotNull Chunk getChunk(int cx, int cz) { if (cx != 0 || cz != 0) unloadedGets++; return null; }
                @Override public @NotNull IBlockState getBlockState(@NotNull BlockPos p) {
                    if (!isChunkLoaded(p.getX() >> 4, p.getZ() >> 4, false)) { getChunk(p.getX() >> 4, p.getZ() >> 4); return Blocks.AIR.getDefaultState(); }
                    return blocks.getOrDefault(p, Blocks.AIR.getDefaultState());
                }
                @Override public TileEntity getTileEntity(@NotNull BlockPos p) { return tiles.get(p); }
                @Override public void markChunkDirty(@NotNull BlockPos p, @NotNull TileEntity te) {}
            };
        }
        <T extends TileEntity> T placeTile(BlockPos p, Block block, T te) {
            te.setWorld(world); te.setPos(p); blocks.put(p, block.getDefaultState()); tiles.put(p, te); return te;
        }
        WorkbenchContainer openContainer(BlockPos origin, int slots) {
            ItemHandlerList scanned = IWorkbenchHolder.scanConnectedInventories(world, origin, 8);
            InventoryViewHandler view = new InventoryViewHandler(() -> scanned, slots, slots);
            InventoryViewSlot[] extra = new InventoryViewSlot[slots - 1];
            for (int i = 1; i < slots; i++) extra[i - 1] = new InventoryViewSlot(view, i);
            return WorkbenchTestHarness.createContainer(player, new InventoryViewSlot(view, 0), extra);
        }
    }
}
