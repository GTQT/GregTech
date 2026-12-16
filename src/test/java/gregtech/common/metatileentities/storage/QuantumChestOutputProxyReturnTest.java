package gregtech.common.metatileentities.storage;

import gregtech.api.util.GTTransferUtils;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumChestOutputProxyReturnTest {

    private static final BlockPos POS = new BlockPos(6, 64, 6);

    @Test
    void quantumChestOutputProxyReturnsUninsertedRemainderToBackingChest() {
        try (var world = new QuantumTestWorld()) {
            var chest = QuantumStorageTestHarness.newChest();
            world.place(POS, chest);
            chest.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

            GTTransferUtils.moveInventoryItems(chest.getOutputItemInventory(), target);

            assertEquals(4, target.getStackInSlot(0).getCount());
            assertEquals(4, chest.getExportItems().getStackInSlot(0).getCount());
            assertTrue(chest.getCombinedInventory().getStackInSlot(1).isEmpty());
        }
    }
}
