package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchSourceTest {

    private static final BlockPos POS = new BlockPos(6, 64, 6);

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void onlyEquivalentMilkCanReplaceABlockedSource(boolean matching) {
        try (var world = new QuantumTestWorld()) {
            var full = QuantumStorageTestHarness.newChest();
            var spare = QuantumStorageTestHarness.newChest();
            world.place(POS, full);
            world.place(POS.east(), spare);
            full.getTypeValue().insertItem(1, new ItemStack(Items.MILK_BUCKET, 2), false);
            var other = new ItemStack(Items.MILK_BUCKET);
            if (!matching) other.setStackDisplayName("Different milk");
            spare.getTypeValue().insertItem(0, other.copy(), false);
            var view = QuantumWorkbenchInventory.combine(Arrays.asList(full.getTypeValue(), spare.getTypeValue()));
            var logic = QuantumWorkbenchTestSupport.recipe(view, Items.MILK_BUCKET);
            var calls = new AtomicInteger();
            world.resetDirtyCounts();
            var result = logic.performRecipeWithResult(stack -> calls.incrementAndGet() == 1, null);
            assertEquals(matching, !result.isEmpty());
            assertEquals(1, calls.get());
            assertEquals(0, world.dirtyCount(POS));
            assertEquals(2, full.getTypeValue().getStackInSlot(1).getCount());
            var expected = matching ? new ItemStack(Items.BUCKET) : other;
            assertTrue(ItemStack.areItemStacksEqual(expected, spare.getTypeValue().getStackInSlot(0)));
            if (!matching) assertEquals(0, world.dirtyCount(POS.east()));
        }
    }
}
