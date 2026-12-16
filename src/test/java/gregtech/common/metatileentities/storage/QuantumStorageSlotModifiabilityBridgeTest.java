package gregtech.common.metatileentities.storage;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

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
            NetworkFixture net = setupNetwork(world, false);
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
            NetworkFixture net = setupNetwork(world, false);
            IItemHandler ctrlCap = net.controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            IItemHandler proxyCap = net.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            assertNotNull(ctrlCap);
            assertNotNull(proxyCap);

            for (IItemHandler cap : new IItemHandler[] { ctrlCap, proxyCap }) {
                assertFalse(cap instanceof IItemHandlerModifiable);
                ISlotModifiableHandler sm = assertInstanceOf(ISlotModifiableHandler.class, cap);
                assertFalse(sm.isSlotModifiable(0) || sm.isSlotModifiable(1));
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
    void dualQuantumChestsExposeFourSlotsAcrossAllHandlesInNormalAndVoidingModes() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            NetworkFixture net = setupNetwork(world, true);
            for (boolean voiding : new boolean[] { false, true }) {
                net.chestA.setVoiding(voiding);
                net.chestB.setVoiding(voiding);
                IItemHandler[] handles = {
                        net.controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null),
                        net.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null),
                        net.controller.getHandler()
                };
                for (IItemHandler target : handles) {
                    assertNotNull(target);
                    assertEquals(4, target.getSlots());
                    assertEquals(!voiding, ItemHandlerList.isSlotInsertReversible(target, 1));
                    assertEquals(!voiding, ItemHandlerList.isSlotInsertReversible(target, 3));
                }
            }
        }
    }

    private static NetworkFixture setupNetwork(QuantumTestWorld world, boolean twoChests) {
        MetaTileEntityQuantumStorageController controller = QuantumStorageTestHarness.newController();
        MetaTileEntityQuantumProxy proxy = QuantumStorageTestHarness.newProxy();
        MetaTileEntityQuantumChest chestA = QuantumStorageTestHarness.newChest();
        MetaTileEntityQuantumChest chestB = twoChests ? QuantumStorageTestHarness.newChest() : null;

        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), proxy);
        world.place(CTRL_POS.east(), chestA);
        chestA.setVoiding(false);
        if (chestB != null) {
            world.place(CTRL_POS.north(), chestB);
            chestB.setVoiding(false);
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
