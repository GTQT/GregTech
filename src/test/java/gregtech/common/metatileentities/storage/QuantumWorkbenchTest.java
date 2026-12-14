package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.Cover;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static gregtech.common.metatileentities.storage.QuantumWorkbenchTestSupport.recipe;
import static gregtech.testutil.ItemHandlerTestSupport.filterCover;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchTest {

    private static final BlockPos CTRL = new BlockPos(6, 64, 6);
    private static final BlockPos ORIGIN = CTRL.south();
    private static final BlockPos CHEST = CTRL.up(2);
    private QuantumTestWorld world;
    private MetaTileEntityQuantumStorageController controller;
    private MetaTileEntityQuantumChest chest;
    private MetaTileEntityQuantumProxy proxy;
    private Cover westCover;

    @BeforeEach
    void setUp() {
        world = new QuantumTestWorld();
        controller = QuantumStorageTestHarness.newController();
        chest = QuantumStorageTestHarness.newChest();
        // Supply the attached cover without sending a placement packet to a non-existent client.
        proxy = new MetaTileEntityQuantumProxy(new ResourceLocation("gregtech", "test_proxy")) {
            @Override public Cover getCoverAtSide(EnumFacing side) {
                return side == EnumFacing.WEST ? westCover : super.getCoverAtSide(side);
            }
        };
        var holder = world.place(CTRL, controller);
        world.place(CTRL.up(), QuantumStorageTestHarness.newExtender());
        world.place(CHEST, chest);
        world.place(CTRL.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL.east(), proxy);
        controller.onPlacement(null);
        holder.setTimer(0);
        controller.update();
        assertTrue(controller.isPowered());
    }

    @AfterEach
    void tearDown() {
        world.close();
    }

    @Test
    void twoFilteredEntrancesShareOneReservationAndKeepTraversing() {
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.IRON_INGOT));
        westCover = filterCover(ItemFilterMode.FILTER_EXTRACT, Items.IRON_INGOT);
        var buffer = new MetaTileEntityBuffer(new ResourceLocation("gregtech", "behind_proxy"), 1);
        world.place(CTRL.east(2), buffer);
        buffer.getExportItems().setStackInSlot(0, new ItemStack(Items.COAL));
        var source = chest.getCombinedInventory();
        source.insertItem(1, new ItemStack(Items.IRON_INGOT), false);
        var connected = IWorkbenchHolder.scanConnectedInventories(world, ORIGIN, 24);
        var logic = recipe(connected, Items.IRON_INGOT, Items.IRON_INGOT);
        world.resetDirtyCounts();

        assertEquals(1, logic.countItemInInventory(new ItemStack(Items.COAL)));
        int preview = logic.countItemInInventory(new ItemStack(Items.IRON_INGOT));
        assertTrue(logic.performRecipeWithResult(null, null).isEmpty());
        assertAll(() -> assertFalse(logic.attemptMatchRecipe()), () -> assertEquals(1, preview),
                () -> assertEquals(1, source.getStackInSlot(1).getCount()),
                () -> assertEquals(0, world.dirtyCount(CHEST)));
        source.insertItem(1, new ItemStack(Items.IRON_INGOT), false);
        world.resetDirtyCounts();
        assertEquals(Items.GOLD_INGOT, logic.performRecipeWithResult(null, null).getItem());
        assertTrue(logic.attemptMatchRecipe());
        assertEquals(1, world.dirtyCount(CHEST));
        assertTrue(source.getStackInSlot(1).isEmpty());
    }

    @Test
    void disconnectRevokesOnlyTheProxyPermissionEvenWithTheInventoryStillVisible() {
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.COAL));
        westCover = filterCover(ItemFilterMode.FILTER_EXTRACT, Items.IRON_INGOT);
        var source = chest.getCombinedInventory();
        source.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false);
        var path = IWorkbenchHolder.scanConnectedInventories(world, ORIGIN, 24);
        var logic = recipe(path, Items.IRON_INGOT);
        assertEquals(Items.GOLD_INGOT, logic.performRecipeWithResult(null, null).getItem());
        proxy.setDisconnected();
        world.resetDirtyCounts();
        assertTrue(logic.performRecipeWithResult(null, null).isEmpty());
        assertFalse(logic.attemptMatchRecipe());
        assertTrue(path.extractItem(0, 1, false).isEmpty());
        assertEquals(1, source.getStackInSlot(0).getCount());
        assertEquals(0, logic.countItemInInventory(new ItemStack(Items.IRON_INGOT)));
        assertEquals(0, world.dirtyCount(CHEST));
    }

    @Test
    void filteredProxyReturnsStillRequireALiveInsertRoute() {
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_INSERT, Items.STICK));
        westCover = filterCover(ItemFilterMode.FILTER_INSERT, Items.COAL);
        var path = IWorkbenchHolder.scanConnectedInventories(world, ORIGIN, 24);
        assertTrue(path.hasReturnStorage(1));
        assertFalse(path.isSlotInsertReversible(1));
        var coal = new ItemStack(Items.COAL);
        assertTrue(path.insertItem(1, coal.copy(), false).isEmpty());
        proxy.setDisconnected();
        assertEquals(1, path.insertItem(1, coal, false).getCount());
        assertEquals(1, chest.getCombinedInventory().getStackInSlot(1).getCount());
        chest.setVoiding(true);
        assertFalse(path.hasReturnStorage(1));
    }

    @ParameterizedTest
    @CsvSource({ "false,0", "true,1", "false,1", "true,0" })
    void lateShortageLeavesOneWaySourceAndCursorUntouched(boolean conveyor, int slot) {
        var bench = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "test_bench"));
        world.place(ORIGIN, bench);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(4, new ItemStack(Items.STICK));
        var player = ItemHandlerTestSupport.createMinimalPlayer();
        var cursor = new ItemStack(Items.GOLD_INGOT, 2).setStackDisplayName("reserved");
        player.inventory.setItemStack(cursor.copy());
        var source = chest.getCombinedInventory();
        var original = new ItemStack(Items.IRON_INGOT, 3);
        assertTrue(source.insertItem(slot, original.copy(), false).isEmpty());
        var access = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.REDSTONE));
        westCover = conveyor ? ItemHandlerTestSupport.conveyorCover(ConveyorMode.EXPORT,
                ManualImportExportMode.DISABLED, null) : filterCover(ItemFilterMode.FILTER_EXTRACT, Items.IRON_INGOT);
        var path = IWorkbenchHolder.scanConnectedInventories(world, ORIGIN, 24);
        assertEquals(1, path.insertItem(slot, new ItemStack(Items.IRON_INGOT), true).getCount());
        var late = new LateShortage();
        var logic = recipe(new ItemHandlerList(internal, path, late), Items.STICK, Items.IRON_INGOT, Items.COAL);
        world.resetDirtyCounts();
        var result = logic.consumeRecipeItemsWithAcceptance(null, player.inventory::setItemStack, null);
        assertTrue(result.isEmpty() && late.attempted);
        assertEquals(1, late.getStackInSlot(0).getCount());
        assertTrue(ItemStack.areItemStacksEqual(cursor, player.inventory.getItemStack()));
        assertEquals(Items.STICK, internal.getStackInSlot(4).getItem());
        assertEquals(7, count(source) + count(internal) + count(late) + player.inventory.getItemStack().getCount());
        assertTrue(ItemStack.areItemStacksEqual(original, source.getStackInSlot(slot)));
        assertTrue(ItemStack.areItemStacksEqual(original, access.getStackInSlot(slot)));
        assertWorkbenchClean(internal);
    }

    private void assertWorkbenchClean(IItemHandler internal) {
        assertEquals(1, count(internal));
        assertAll(
                () -> assertEquals(0, world.dirtyCount(CHEST)), () -> assertEquals(0, world.dirtyCount(ORIGIN)),
                () -> assertEquals(0, world.dirtyCount(CTRL)), () -> assertEquals(0, world.dirtyCount(CTRL.east())));
    }

    private static final class LateShortage extends ItemStackHandler {

        boolean attempted;

        LateShortage() {
            super(1);
            setStackInSlot(0, new ItemStack(Items.COAL));
        }

        @Override public ItemStack extractItem(int i, int n, boolean simulate) {
            if (simulate) return super.extractItem(i, n, true);
            attempted = true;
            return ItemStack.EMPTY;
        }
    }

    private static int count(IItemHandler handler) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) total += handler.getStackInSlot(i).getCount();
        return total;
    }
}
