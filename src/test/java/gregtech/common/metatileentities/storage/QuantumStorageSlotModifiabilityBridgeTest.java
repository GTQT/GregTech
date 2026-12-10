package gregtech.common.metatileentities.storage;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageSlotModifiabilityBridgeTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);

    @Test
    void dualHandlerReportsModifiabilityAndReversibilityAcrossStates() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            NetworkFixture net = setupNetwork(world, false, false);
            DualHandler dual = net.controller.getHandler();

            assertTrue(dual.isSlotModifiable(0));
            assertFalse(dual.isSlotModifiable(1));
            assertTrue(dual.isSlotInsertReversible(0) && dual.isSlotInsertReversible(1));
            assertTrue(ItemHandlerList.isSlotInsertReversible(dual, 0));
            assertTrue(ItemHandlerList.isSlotInsertReversible(dual, 1));

            net.chestA.setVoiding(true);
            assertTrue(dual.isSlotInsertReversible(0));
            assertFalse(dual.isSlotInsertReversible(1));

            world.fireChunkUnload(0, 0);
            assertFalse(dual.isSlotModifiable(0) || dual.isSlotModifiable(1));
            assertFalse(dual.isSlotInsertReversible(0) || dual.isSlotInsertReversible(1));
            assertEquals(0, dual.checkEmptiedSlotValidity(0, new ItemStack(Items.DIAMOND)));

            world.fireChunkUnload(1, 0);
            IItemHandler direct = net.chestA.getCombinedInventory();
            assertFalse(ItemHandlerList.isSlotModifiable(direct, 0));
            assertFalse(ItemHandlerList.isSlotInsertReversible(direct, 0));
            assertFalse(ItemHandlerList.isSlotInsertReversible(direct, 1));
        }
    }

    @Test
    void guardedCapabilitiesForwardReversibilityWithoutModifiability() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            NetworkFixture net = setupNetwork(world, false, false);
            IItemHandler ctrlCap = net.controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            IItemHandler proxyCap = net.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            assertNotNull(ctrlCap);
            assertNotNull(proxyCap);

            for (IItemHandler cap : new IItemHandler[] { ctrlCap, proxyCap }) {
                assertFalse(cap instanceof IItemHandlerModifiable);
                ISlotModifiableHandler sm = assertInstanceOf(ISlotModifiableHandler.class, cap);
                assertFalse(sm.isSlotModifiable(0) || sm.isSlotModifiable(1));
                assertEquals(0, sm.checkEmptiedSlotValidity(0, new ItemStack(Items.DIAMOND)));
                assertTrue(sm.isSlotInsertReversible(0) && sm.isSlotInsertReversible(1));
                assertTrue(ItemHandlerList.isSlotInsertReversible(cap, 1));
            }

            net.chestA.setVoiding(true);
            assertTrue(ItemHandlerList.isSlotInsertReversible(ctrlCap, 0));
            assertTrue(ItemHandlerList.isSlotInsertReversible(proxyCap, 0));
            assertFalse(ItemHandlerList.isSlotInsertReversible(ctrlCap, 1));
            assertFalse(ItemHandlerList.isSlotInsertReversible(proxyCap, 1));

            world.fireChunkUnload(0, 0);
            assertFalse(ItemHandlerList.isSlotInsertReversible(ctrlCap, 0));
            assertFalse(ItemHandlerList.isSlotInsertReversible(proxyCap, 0));
        }
    }

    @Test
    void transactionalCommitIntoTwoEmptyNonVoidingChestsSucceedsAcrossAllHandles() {
        verifyTwoChestTransfer(false, true,
                net -> net.controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        verifyTwoChestTransfer(false, true,
                net -> net.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        verifyTwoChestTransfer(false, true, net -> net.controller.getHandler());
    }

    @Test
    void transactionalCommitIntoTwoEmptyVoidingChestsFailsClosedAndConservesSource() {
        verifyTwoChestTransfer(true, false,
                net -> net.controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        verifyTwoChestTransfer(true, false,
                net -> net.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        verifyTwoChestTransfer(true, false, net -> net.controller.getHandler());
    }

    private static void verifyTwoChestTransfer(boolean voiding, boolean expectCommit,
                                               Function<NetworkFixture, IItemHandler> targetResolver) {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            NetworkFixture net = setupNetwork(world, voiding, true);
            IItemHandler target = targetResolver.apply(net);
            assertNotNull(target);
            assertEquals(4, target.getSlots());

            ItemStackHandler source = new ItemStackHandler(2);
            source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            source.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 7));
            TransactionalItemStorage srcTx = TransactionalItemStorage.of(source);
            TransactionalItemStorage dstTx = TransactionalItemStorage.of(target);

            try (Transaction tx = Transaction.openOuter()) {
                ItemStack diamonds = srcTx.extract(0, 5, tx);
                ItemStack gold = srcTx.extract(1, 7, tx);
                assertEquals(5, diamonds.getCount());
                assertEquals(7, gold.getCount());
                assertTrue(dstTx.insert(1, diamonds, tx).isEmpty());
                assertTrue(dstTx.insert(3, gold, tx).isEmpty());
                assertEquals(expectCommit, tx.tryCommit());
            }

            int storedTotal = net.chestA.getCombinedInventory().getStackInSlot(1).getCount()
                    + net.chestB.getCombinedInventory().getStackInSlot(1).getCount();
            if (expectCommit) {
                assertTrue(source.getStackInSlot(0).isEmpty() && source.getStackInSlot(1).isEmpty());
                assertEquals(5, target.getStackInSlot(1).getCount());
                assertEquals(7, target.getStackInSlot(3).getCount());
                assertEquals(12, storedTotal);
            } else {
                assertEquals(5, source.getStackInSlot(0).getCount());
                assertEquals(7, source.getStackInSlot(1).getCount());
                assertEquals(0, storedTotal);
            }
        }
    }

    private static NetworkFixture setupNetwork(QuantumTestWorld world, boolean voiding, boolean twoChests) {
        MetaTileEntityQuantumStorageController controller = QuantumStorageTestHarness.newController();
        MetaTileEntityQuantumProxy proxy = QuantumStorageTestHarness.newProxy();
        MetaTileEntityQuantumChest chestA = QuantumStorageTestHarness.newChest();
        MetaTileEntityQuantumChest chestB = twoChests ? QuantumStorageTestHarness.newChest() : null;

        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), proxy);
        world.place(CTRL_POS.east(), chestA);
        chestA.setVoiding(voiding);
        if (chestB != null) {
            world.place(CTRL_POS.north(), chestB);
            chestB.setVoiding(voiding);
        }
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        return new NetworkFixture(controller, proxy, chestA, chestB);
    }

    private static final class NetworkFixture {
        final MetaTileEntityQuantumStorageController controller;
        final MetaTileEntityQuantumProxy proxy;
        final MetaTileEntityQuantumChest chestA;
        final MetaTileEntityQuantumChest chestB;

        NetworkFixture(MetaTileEntityQuantumStorageController controller, MetaTileEntityQuantumProxy proxy,
                       MetaTileEntityQuantumChest chestA, MetaTileEntityQuantumChest chestB) {
            this.controller = controller;
            this.proxy = proxy;
            this.chestA = chestA;
            this.chestB = chestB;
        }
    }
}
