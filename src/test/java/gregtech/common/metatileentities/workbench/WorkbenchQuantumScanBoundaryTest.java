package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.IQuantumController;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumExtender;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.capability;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ID;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ORIGIN;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.place;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.putInventory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchQuantumScanBoundaryTest {

    private Capability<IItemHandler> previousItemCapability;

    @BeforeEach
    void installCapability() {
        previousItemCapability = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = capability();
    }

    @AfterEach
    void restoreCapability() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previousItemCapability;
    }

    @Test
    void coverWorkbenchCountsThreeItemsOnceWithAnActualFilterOnTheProxy() {
        var network = WorkbenchQuantumDeduplicationTest.Network.adjacent(true);
        var filter = new CoverDefinition(ID,
                (definition, holder, side) -> new CoverItemFilter(definition, holder, side, "", null),
                ItemStack.EMPTY);
        network.proxy.addCover(EnumFacing.SOUTH, filter.createCover(network.proxy, EnumFacing.SOUTH));
        var host = place(network.world, ORIGIN, new MetaTileEntityWorkbench(ID));
        var definition = new CoverDefinition(ID, CoverCraftingTable::new, ItemStack.EMPTY);
        var workbench = new CoverCraftingTable(definition, host, EnumFacing.UP);

        int total = 0;
        var connected = workbench.getAvailableHandlers();
        for (int slot = 0; slot < connected.getSlots(); slot++) total += connected.getStackInSlot(slot).getCount();
        assertEquals(3, total);
        assertEquals(2, workbench.getConnectedInventory().getSlots());
        assertEquals(1, workbench.getConnectedInventory().extractItem(0, 1, false).getCount());
    }

    @Test
    void whenOnlyFilteredProxyIsReachableItKeepsItsTransferRestrictions() {
        var network = new WorkbenchQuantumDeduplicationTest.Network(ORIGIN.north(3), ORIGIN.north());
        place(network.world, ORIGIN.north(2), new MetaTileEntityQuantumExtender(ID));
        network.power();
        var definition = new CoverDefinition(ID,
                (id, holder, side) -> new CoverItemFilter(id, holder, side, "", null), ItemStack.EMPTY);
        var filter = (CoverItemFilter) definition.createCover(network.proxy, EnumFacing.SOUTH);
        network.proxy.addCover(EnumFacing.SOUTH, filter);
        var connected = network.scan();

        assertEquals(2, connected.getSlots());
        assertTrue(connected.extractItem(0, 1, false).isEmpty());
        filter.setFilterMode(ItemFilterMode.FILTER_EXTRACT);
        var item = new ItemStack(Items.IRON_INGOT);
        assertSame(item, connected.insertItem(0, item, false));
        assertEquals(3, network.owner.getHandler().getStackInSlot(0).getCount());
    }

    @Test
    void treatsDistinctViewsOfALegacyThirdPartyControllerAsOnline() {
        var legacy = new MetaTileEntityQuantumStorageController(ID) {
            @Override
            public Object getInventoryIdentity() { return null; }
        };
        var network = new WorkbenchQuantumDeduplicationTest.Network(ORIGIN.north(3), ORIGIN.north(), legacy);
        place(network.world, ORIGIN.north(2), new MetaTileEntityQuantumExtender(ID));
        network.power();
        var capability = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        var south = (IQuantumController.InventoryView) network.proxy.getCapability(capability, EnumFacing.SOUTH);
        var east = (IQuantumController.InventoryView) network.proxy.getCapability(capability, EnumFacing.EAST);
        assertNotNull(south.getInventoryIdentity());
        assertSame(south.getInventoryIdentity(), south.getInventoryIdentity());
        assertNotSame(south.getInventoryIdentity(), east.getInventoryIdentity());
        assertEquals(3, network.scan().getStackInSlot(0).getCount());
    }

    @Test
    void queuedChunkIsNotReactivatedOrTraversedByTheScan() {
        TestWorld world = TestWorld.create();
        BlockPos origin = new BlockPos(15, 64, 8);
        putInventory(world, origin.west(), new ItemStackHandler(1));
        putInventory(world, origin.east(), new ItemStackHandler(1));
        putInventory(world, origin.east(2), new ItemStackHandler(1));
        var queued = world.chunk(origin.east());
        queued.unloadQueued = true;
        assertEquals(1, IWorkbenchHolder.scanConnectedInventory(world, origin).getSlots());
        assertTrue(queued.unloadQueued);
        queued.unloadQueued = false;
        assertEquals(3, IWorkbenchHolder.scanConnectedInventory(world, origin).getSlots());
    }

    @Test
    void scanStopsAfterTwentyFourPositionsAndKeepsFacingOrder() {
        TestWorld world = TestWorld.create();
        BlockPos end = ORIGIN.east(4);
        for (int i = 1; i <= 4; i++) putInventory(world, ORIGIN.east(i), inventory(i));
        putInventory(world, end.down(), inventory(5));
        putInventory(world, end.up(), inventory(6));
        putInventory(world, end.north(), inventory(7));
        putInventory(world, end.south(), inventory(8));
        var connected = IWorkbenchHolder.scanConnectedInventory(world, ORIGIN);
        assertEquals(7, connected.getSlots());
        for (int i = 0; i < 7; i++) assertEquals(i + 1, connected.getStackInSlot(i).getCount());
    }

    private static IItemHandler inventory(int count) {
        var items = new ItemStackHandler(1);
        items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, count));
        return items;
    }
}
