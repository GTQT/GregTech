package gregtech.common.metatileentities.storage;

import gregtech.api.util.GTTransferUtils;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuantumWorkbenchOutputProxyReturnTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void quantumChestOutputProxyReturnsUninsertedRemainderToBackingChest() {
        ItemStackHandler exportSlot = new ItemStackHandler(1);
        ItemStackHandler virtualSlot = new ItemStackHandler(1);
        exportSlot.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        QuantumWorkbenchInventory.Chest chest = new QuantumWorkbenchInventory.Chest(null, exportSlot, virtualSlot);
        QuantumWorkbenchInventory.Output outputProxy = new QuantumWorkbenchInventory.Output(null, chest);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(outputProxy, target);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportSlot.getStackInSlot(0).getCount());
        assertTrue(virtualSlot.getStackInSlot(0).isEmpty());
    }
}
