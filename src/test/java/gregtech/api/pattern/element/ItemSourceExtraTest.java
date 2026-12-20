package gregtech.api.pattern.element;

import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ItemSourceExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void takeOneAndTakeAllHandleEmptyZeroAndInvalidEntries() {
        IItemSource source = Mockito.mock(IItemSource.class, Mockito.CALLS_REAL_METHODS);
        Map<ItemStack, Integer> badMap = new HashMap<>();
        badMap.put(null, 2);
        badMap.put(ItemStack.EMPTY, 2);
        badMap.put(new ItemStack(Items.IRON_INGOT, 1), null);
        badMap.put(new ItemStack(Items.GOLD_INGOT, 1), 0);
        when(source.take(any(), eq(true), eq(1))).thenReturn(badMap);

        assertTrue(source.takeOne(s -> true, true).isEmpty());
        assertTrue(source.takeAll(s -> true, false, 0));
        assertTrue(source.takeAll(s -> true, false, -2));
        assertFalse(source.takeAll(s -> true, true, 1));
        assertThrows(IllegalArgumentException.class, () -> source.takeOne(ItemStack.EMPTY, true));
        assertThrows(IllegalArgumentException.class, () -> source.takeAll(ItemStack.EMPTY, true));
    }

    @Test
    void takeAllSimulateAndSingleItemOverloadsMatchExactMetaAndNbt() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        ItemStack tagged = iron.copy();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("k", 7);
        tagged.setTagCompound(tag);

        List<ItemStack> slots = Arrays.asList(
                null,
                ItemStack.EMPTY,
                new ItemStack(Items.GOLD_INGOT, 2),
                tagged,
                new ItemStack(Items.IRON_INGOT, 3));
        IItemSource source = (predicate, simulate, count) ->
                IItemSource.takeFromSlots(slots, predicate, simulate, count);

        assertTrue(source.takeAll(s -> s.getItem() == Items.IRON_INGOT, true, 4));
        assertEquals(3, slots.get(4).getCount());
        ItemStack probe = tagged.copy();
        assertTrue(source.takeOne(probe, false));
        assertTrue(slots.get(3).isEmpty());
        assertFalse(source.takeOne(probe, false));
        assertTrue(IItemSource.takeFromSlots(slots, s -> true, false, 0).isEmpty());
        assertTrue(IItemSource.takeFromSlots(slots, s -> true, false, -1).isEmpty());
    }

    @Test
    void sumPositiveAmountsAndItemStacksEqualHandleBoundaries() {
        Object2IntOpenHashMap<ItemStack> fast = new Object2IntOpenHashMap<>();
        fast.put(new ItemStack(Items.DIAMOND, 1), -3);
        fast.put(new ItemStack(Items.EMERALD, 1), 5);
        assertEquals(5L, IItemSource.sumPositiveAmounts(fast));

        Map<ItemStack, Integer> plain = new HashMap<>();
        plain.put(new ItemStack(Items.DIAMOND, 1), null);
        plain.put(new ItemStack(Items.EMERALD, 1), 0);
        plain.put(new ItemStack(Items.IRON_INGOT, 1), 4);
        assertEquals(4L, IItemSource.sumPositiveAmounts(plain));

        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        ItemStack tagged = iron.copy();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("a", "b");
        tagged.setTagCompound(tag);
        assertFalse(IItemSource.itemStacksEqual(ItemStack.EMPTY, iron));
        assertFalse(IItemSource.itemStacksEqual(iron, ItemStack.EMPTY));
        assertFalse(IItemSource.itemStacksEqual(iron, new ItemStack(Items.GOLD_INGOT, 1)));
        assertFalse(IItemSource.itemStacksEqual(iron, tagged));
        assertTrue(IItemSource.itemStacksEqual(iron, new ItemStack(Items.IRON_INGOT, 2)));
        assertTrue(IItemSource.itemStacksEqual(tagged, tagged.copy()));
    }

    @Test
    void fromPlayerSkipsMarkDirtyOnSimulateOrEmptyDrain() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 2));
        IItemSource playerSrc = IItemSource.fromPlayer(player);
        assertEquals(Collections.emptyMap(), playerSrc.take(s -> false, false, 1));
        assertEquals(1, playerSrc.take(s -> true, true, 1).size());
        assertEquals(2, player.inventory.getStackInSlot(0).getCount());
        Map<ItemStack, Integer> taken = playerSrc.take(s -> true, false, 1);
        assertEquals(1, taken.size());
        assertEquals(1, taken.keySet().iterator().next().getCount());
        assertEquals(1, player.inventory.getStackInSlot(0).getCount());
    }

    @Test
    void takeOneReturnsSingleCountStackEvenWhenSourceReturnsMultiple() {
        ItemStack probe = new ItemStack(Items.IRON_INGOT, 5);
        int[] requestedCount = new int[1];
        IItemSource source = (predicate, simulate, count) -> {
            assertTrue(predicate.test(new ItemStack(Items.IRON_INGOT, 1)));
            assertFalse(predicate.test(new ItemStack(Items.GOLD_INGOT, 1)));
            requestedCount[0] = count;
            return Collections.singletonMap(new ItemStack(Items.IRON_INGOT, 1), 1);
        };
        assertTrue(source.takeOne(probe, true));
        assertEquals(1, requestedCount[0]);
    }
}
