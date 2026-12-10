package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageValidateAndOrphanTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 15);
    private QuantumTestWorld world;

    @BeforeEach
    void setUp() { world = new QuantumTestWorld(); }

    @AfterEach
    void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void holderInvalidateThenValidateRestoresControllerStorageAndEnergyHatch() {
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var hatch = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder[] holders = {
                world.place(CTRL_POS, controller), world.place(CTRL_POS.north(), chest),
                world.place(CTRL_POS.west(), hatch), world.place(CTRL_POS.south(), proxy)
        };
        for (TestHolder holder : holders) {
            holder.getMetaTileEntity().onLoad();
            holder.invalidate();
            holder.validate();
        }
        assertTrue(controller.isQuantumOnline() && chest.isQuantumOnline());
        assertTrue(hatch.isQuantumOnline() && proxy.isQuantumOnline());
        assertTrue(QuantumControllerRegistry.isRegistered(world, controller));

        holders[0].setTimer(0L);
        controller.update();
        assertTrue(controller.isPowered());
        assertTrue(controller.isActiveMember(CTRL_POS.north()) && controller.isActiveMember(CTRL_POS.west()));
        assertTrue(controller.isActiveMember(CTRL_POS.south()));
        assertNotNull(controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
    }

    @Test
    void deadControllerStaysOfflineWhenHolderValidateRuns() {
        var controller = QuantumStorageTestHarness.newController();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        controller.onPlacement(null);
        assertTrue(QuantumControllerRegistry.isRegistered(world, controller));

        controller.onRemoval();
        ctrlHolder.invalidate();
        ctrlHolder.validate();

        assertFalse(controller.isQuantumOnline());
        assertFalse(QuantumControllerRegistry.isRegistered(world, controller));
    }

    @Test
    void rebuildAdoptsOrphanedBranchWhenOldControllerIsLoadedAndGone() {
        BlockPos extPos = CTRL_POS.east();
        BlockPos hatchPos = extPos.east();
        BlockPos newCtrlPos = extPos.north();
        var oldCtrl = QuantumStorageTestHarness.newController();
        var extender = QuantumStorageTestHarness.newExtender();
        var hatch = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        TestHolder oldHolder = world.place(CTRL_POS, oldCtrl);
        world.place(extPos, extender);
        world.place(hatchPos, hatch);
        oldCtrl.onPlacement(null);

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        oldCtrl.onRemoval();
        oldHolder.invalidate();
        world.removeTile(CTRL_POS);

        world.setChunkLoaded(1, 0, true);
        extender.onLoad();
        hatch.onLoad();
        var newCtrl = QuantumStorageTestHarness.newController();
        world.place(newCtrlPos, newCtrl);
        newCtrl.onPlacement(null);

        assertTrue(newCtrl.isActiveMember(extPos));
        assertTrue(newCtrl.isActiveMember(hatchPos));
        assertEquals(newCtrlPos, extender.getControllerPos());
        assertEquals(newCtrlPos, hatch.getControllerPos());
    }

    @Test
    void rebuildSkipsForeignMemberUntilUnloadedOwnerChunkLoadsWithoutController() {
        BlockPos extPos = CTRL_POS.east();
        BlockPos otherCtrlPos = extPos.north();
        var ownerCtrl = QuantumStorageTestHarness.newController();
        var otherCtrl = QuantumStorageTestHarness.newController();
        var extender = QuantumStorageTestHarness.newExtender();
        world.place(CTRL_POS, ownerCtrl);
        world.place(extPos, extender);
        ownerCtrl.onPlacement(null);
        TestHolder otherHolder = world.place(otherCtrlPos, otherCtrl);
        otherCtrl.onPlacement(null);
        assertFalse(otherCtrl.isActiveMember(extPos));
        assertEquals(CTRL_POS, extender.getControllerPos());

        world.fireChunkUnload(0, 0);
        world.setChunkLoaded(0, 0, false);
        world.failOnUnloadedAccess = true;
        otherCtrl.rebuildNetwork();
        assertFalse(otherCtrl.isActiveMember(extPos));

        world.removeTile(CTRL_POS);
        world.fireChunkLoad(0, 0);
        otherHolder.setTimer(1L);
        otherCtrl.update();
        assertTrue(otherCtrl.isActiveMember(extPos));
        assertEquals(otherCtrlPos, extender.getControllerPos());
    }

    @Test
    void controllerAndProxyItemCapabilitiesAreNotModifiable() {
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.north(), chest);
        world.place(CTRL_POS.south(), proxy);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        IItemHandler ctrlItems = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IItemHandler proxyItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlItems);
        assertNotNull(proxyItems);
        assertFalse(ctrlItems instanceof IItemHandlerModifiable);
        assertFalse(proxyItems instanceof IItemHandlerModifiable);
        assertTrue(ctrlItems.insertItem(1, new ItemStack(Items.IRON_INGOT, 12), false).isEmpty());
        assertEquals(12, proxyItems.extractItem(1, 12, false).getCount());
        assertEquals(ctrlItems.getSlots(), controller.getHandler().getItemDelegate().getSlots());

        world.fireChunkUnload(0, 0);
        assertEquals(0, ctrlItems.getSlots());
        assertEquals(0, controller.getHandler().getItemDelegate().getSlots());
    }
}
