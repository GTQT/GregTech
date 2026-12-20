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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    @Test
    void takeOneSkipsZeroAndEmptyEntriesAndTakeAllThrowsOnShortage() {
        IItemSource source = Mockito.mock(IItemSource.class, Mockito.CALLS_REAL_METHODS);
        Map<ItemStack, Integer> simMap = new HashMap<>();
        simMap.put(ItemStack.EMPTY, 3);
        simMap.put(new ItemStack(Items.GOLD_INGOT, 1), 0);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        simMap.put(iron, 2);
        when(source.take(any(), eq(true), eq(1))).thenReturn(simMap);
        when(source.take(any(), eq(false), eq(1))).thenReturn(Collections.singletonMap(iron, 1));
        assertEquals(Items.IRON_INGOT, source.takeOne(s -> true, false).getItem());

        IItemSource shortSource = Mockito.mock(IItemSource.class, Mockito.CALLS_REAL_METHODS);
        Object2IntOpenHashMap<ItemStack> full = new Object2IntOpenHashMap<>();
        full.put(iron, 3);
        when(shortSource.take(any(), eq(true), eq(3))).thenReturn(full);
        when(shortSource.take(any(), eq(false), eq(3))).thenReturn(Collections.singletonMap(iron, 2));
        assertThrows(IllegalStateException.class, () -> shortSource.takeAll(s -> true, false, 3));
    }

    @Test
    void emptyAndNullSlotsAndFromPlayerWorkCleanly() {
        assertTrue(IItemSource.empty().take(s -> true, true, 5).isEmpty());
        List<ItemStack> slots = Arrays.asList(null, new ItemStack(Items.EMERALD, 2));
        assertEquals(1, IItemSource.takeFromSlots(slots, s -> true, true, 1).size());

        ItemStack input = new ItemStack(Items.EMERALD, 2);
        IItemSource spy = Mockito.mock(IItemSource.class, Mockito.CALLS_REAL_METHODS);
        when(spy.take(any(), eq(true), eq(2))).thenAnswer(inv -> {
            assertNotSame(input, inv.getArgument(0) == null ? input : null);
            return Collections.singletonMap(input.copy(), 2);
        });
        assertTrue(spy.takeAll(input, true));

        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3));
        assertEquals(2, IItemSource.fromPlayer(player).take(s -> s.getItem() == Items.DIAMOND, false, 2)
                .values().iterator().next().intValue());
    }
}
