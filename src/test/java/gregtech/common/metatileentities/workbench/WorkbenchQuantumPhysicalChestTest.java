package gregtech.common.metatileentities.workbench;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.GTUtility;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverScreen;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumExtender;
import gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.Network;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.capability;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ID;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ORIGIN;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.place;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchQuantumPhysicalChestTest {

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
    void directControllerOffersTwoDifferentChestsWithoutRepeatingTheAdjacentOne() {
        Network network = Network.adjacent(true);
        var chest = addChest(network.world, ORIGIN.down(), Items.DIAMOND, 3);
        network.owner.rebuildNetwork();
        var connected = network.scan();
        assertEquals(4, connected.getSlots());
        assertEquals(3, total(connected, Items.DIAMOND));
        assertEquals(3, total(connected, Items.IRON_INGOT));
        assertEquals(-1, connected.getIndexOffset(chest.getCombinedInventory()));
        var storage = TransactionalItemStorage.of(connected);
        try (var tx = Transaction.openOuter()) {
            int diamondSlot = connected.getStackInSlot(0).getItem() == Items.DIAMOND ? 0 : 2;
            assertEquals(3, storage.extract(diamondSlot, 4, tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertTrue(chest.getTypeValue().getStackInSlot(0).isEmpty());
    }

    @Test
    void passThroughCoverOnProxyStillDeduplicatesItsAdjacentChest() {
        Network network = proxyOnlyNetwork();
        var chest = addChest(network.world, ORIGIN.north().down(), Items.DIAMOND, 2);
        network.owner.rebuildNetwork();
        var definition = new CoverDefinition(ID, CoverScreen::new, ItemStack.EMPTY);
        network.proxy.addCover(EnumFacing.SOUTH, definition.createCover(network.proxy, EnumFacing.SOUTH));
        var connected = network.scan();
        assertEquals(4, connected.getSlots());
        assertEquals(2, total(connected, Items.DIAMOND));
        assertEquals(3, total(connected, Items.IRON_INGOT));
        assertEquals(-1, connected.getIndexOffset(chest.getCombinedInventory()));
        assertSame(network.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.SOUTH),
                connected.getBackingHandlers().iterator().next());
    }

    @Test
    void leavesPhysicalChestAccessibleWhenItsControllerLosesPower() {
        Network network = Network.adjacent(true);
        var chest = addChest(network.world, ORIGIN.down(), Items.DIAMOND, 3);
        network.owner.rebuildNetwork();
        var hatch = (MetaTileEntityEnergyHatch) GTUtility.getOnlineMetaTileEntity(network.world, network.ownerPos.up());
        hatch.getTypeValue().removeEnergy(hatch.getTypeValue().getEnergyStored());
        network.owner.update();
        assertFalse(network.owner.isPowered());
        var connected = network.scan();
        assertEquals(2, connected.getSlots());
        assertEquals(0, connected.getIndexOffset(chest.getCombinedInventory()));
        assertEquals(1, connected.extractItem(0, 1, false).getCount());
    }

    @Test
    void filteredNetworkDoesNotHideIndependentlyReachablePhysicalChest() {
        Network network = proxyOnlyNetwork();
        var chest = addChest(network.world, ORIGIN.north().down(), Items.DIAMOND, 2);
        network.owner.rebuildNetwork();
        var definition = new CoverDefinition(ID,
                (id, holder, side) -> new CoverItemFilter(id, holder, side, "", null), ItemStack.EMPTY);
        network.proxy.addCover(EnumFacing.SOUTH, definition.createCover(network.proxy, EnumFacing.SOUTH));
        var connected = network.scan();
        int chestOffset = connected.getIndexOffset(chest.getCombinedInventory());
        assertEquals(4, chestOffset);
        assertTrue(connected.extractItem(0, 1, false).isEmpty());
        assertEquals(Items.DIAMOND, connected.extractItem(chestOffset, 1, false).getItem());
    }

    @Test
    void standaloneChestUsesItsOwnAccessibleInventory() {
        TestWorld world = TestWorld.create();
        var chest = addChest(world, ORIGIN.down(), Items.DIAMOND, 3);
        var connected = IWorkbenchHolder.scanConnectedInventory(world, ORIGIN);
        assertFalse(chest.isConnected());
        assertEquals(2, connected.getSlots());
        assertSame(chest.getCombinedInventory(), connected.getBackingHandlers().iterator().next());
        assertEquals(3, total(connected, Items.DIAMOND));
        assertEquals(1, connected.extractItem(0, 1, false).getCount());
    }

    private static Network proxyOnlyNetwork() {
        var network = new Network(ORIGIN.north(3), ORIGIN.north());
        place(network.world, ORIGIN.north(2), new MetaTileEntityQuantumExtender(ID));
        network.power();
        return network;
    }

    private static MetaTileEntityQuantumChest addChest(TestWorld world, BlockPos pos, Item item, int amount) {
        var chest = place(world, pos, new MetaTileEntityQuantumChest(ID, 1, 10000));
        assertTrue(chest.getTypeValue().insertItem(0, new ItemStack(item, amount), false).isEmpty());
        return chest;
    }

    private static int total(IItemHandler handler, Item item) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.getItem() == item) total += stack.getCount();
        }
        return total;
    }
}
