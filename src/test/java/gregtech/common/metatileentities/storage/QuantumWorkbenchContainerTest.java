package gregtech.common.metatileentities.storage;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchContainerTest {

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void multipleContainerReturnsStillRequireAValidInsertRoute(boolean allowInsert) {
        try (var world = new QuantumTestWorld()) {
            var controller = QuantumStorageTestHarness.newController();
            var pos = new BlockPos(6, 64, 6);
            world.place(pos, controller);
            world.place(pos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
            for (int i = 1; i <= 2; i++) {
                var chest = QuantumStorageTestHarness.newChest();
                world.place(pos.east(i), chest);
                chest.getExportItems().setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
            }
            controller.onPlacement(null);
            controller.update();
            var access = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            var cover = ItemHandlerTestSupport.wrapWithConveyorCover(access, ConveyorMode.EXPORT, allowInsert ?
                    ManualImportExportMode.UNFILTERED : ManualImportExportMode.DISABLED, null);
            var view = QuantumWorkbenchInventory.combine(Collections.singletonList(cover));
            var storage = TransactionalItemStorage.of(view);
            try (var tx = Transaction.openOuter()) {
                for (int i = 0; i <= 2; i += 2) {
                    assertEquals(Items.MILK_BUCKET, storage.extract(i, 1, tx).getItem());
                    assertEquals(allowInsert, storage.insert(i, new ItemStack(Items.BUCKET), tx).isEmpty());
                }
                if (allowInsert) assertTrue(tx.tryCommit());
            }
            assertEquals(allowInsert ? Items.BUCKET : Items.MILK_BUCKET, view.getStackInSlot(0).getItem());
            assertEquals(allowInsert ? Items.BUCKET : Items.MILK_BUCKET, view.getStackInSlot(2).getItem());
            assertTrue(storage.drainRollbackOverflow().isEmpty());
        }
    }
}
