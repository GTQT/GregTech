package gregtech.api.pattern.element;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ItemSourceMergeTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void mergesIdenticalStacksAcrossSlotsAndPreservesMetaAndNbtSeparation() {
        ItemStack tagged = new ItemStack(Items.IRON_INGOT, 3);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("tag", "special");
        tagged.setTagCompound(nbt);

        List<ItemStack> slots = Arrays.asList(
                new ItemStack(Items.IRON_INGOT, 2),
                new ItemStack(Items.IRON_INGOT, 5),
                new ItemStack(Items.DYE, 4, 1),
                new ItemStack(Items.DYE, 2, 2),
                tagged);

        Map<ItemStack, Integer> taken = IItemSource.takeFromSlots(slots, stack -> true, false, 15);
        assertEquals(4, taken.size());
        assertEquals(Integer.valueOf(7), taken.get(new ItemStack(Items.IRON_INGOT, 1)));
        assertEquals(Integer.valueOf(4), taken.get(new ItemStack(Items.DYE, 1, 1)));
        assertEquals(Integer.valueOf(2), taken.get(new ItemStack(Items.DYE, 1, 2)));
        assertEquals(Integer.valueOf(2), taken.get(tagged));
        assertTrue(slots.get(0).isEmpty());
        assertEquals(1, slots.get(4).getCount());
    }

    @Test
    void simulateDoesNotMutateInventoryAndKeysAreIsolatedFromSlots() {
        ItemStack first = new ItemStack(Items.GOLD_INGOT, 6);
        List<ItemStack> slots = Arrays.asList(first, new ItemStack(Items.GOLD_INGOT, 4));

        Map<ItemStack, Integer> simulated = IItemSource.takeFromSlots(slots, stack -> true, true, 8);
        assertEquals(1, simulated.size());
        assertEquals(Integer.valueOf(8), simulated.values().iterator().next());
        assertEquals(6, first.getCount());
        assertEquals(1, simulated.keySet().iterator().next().getCount());
    }

    @Test
    void takeAllRespectsExactAvailabilityViaNarrowInterface() {
        List<ItemStack> slots = Arrays.asList(new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.DIAMOND, 2));
        IItemSource source = Mockito.mock(IItemSource.class, Mockito.CALLS_REAL_METHODS);
        when(source.take(any(), eq(true), eq(5)))
                .thenAnswer(inv -> IItemSource.takeFromSlots(slots, inv.getArgument(0), true, 5));
        when(source.take(any(), eq(true), eq(4)))
                .thenAnswer(inv -> IItemSource.takeFromSlots(slots, inv.getArgument(0), true, 4));
        when(source.take(any(), eq(false), eq(4)))
                .thenAnswer(inv -> IItemSource.takeFromSlots(slots, inv.getArgument(0), false, 4));

        assertFalse(source.takeAll(stack -> true, false, 5));
        assertEquals(2, slots.get(0).getCount());
        assertTrue(source.takeAll(stack -> true, false, 4));
        assertTrue(slots.get(0).isEmpty());
        assertTrue(slots.get(1).isEmpty());
    }
}
