package gregtech.api.pattern.element;

import gregtech.api.util.ItemStackHashStrategy;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Item drain used by survival structure construction.
 */
public interface IItemSource {

    @NotNull
    Map<ItemStack, Integer> take(@NotNull Predicate<ItemStack> predicate, boolean simulate, int count);

    @NotNull
    default ItemStack takeOne(@NotNull Predicate<ItemStack> predicate, boolean simulate) {
        Map<ItemStack, Integer> taken = take(predicate, simulate, 1);
        return taken.isEmpty() ? ItemStack.EMPTY : taken.keySet().iterator().next();
    }

    default boolean takeAll(@NotNull Predicate<ItemStack> predicate, boolean simulate, int count) {
        if (count <= 0) {
            return true;
        }
        if (count == 1) {
            return !takeOne(predicate, simulate).isEmpty();
        }
        Map<ItemStack, Integer> available = take(predicate, true, count);
        int total = 0;
        if (available instanceof Object2IntMap<?> fastMap) {
            for (int amount : fastMap.values()) {
                total += amount;
            }
        } else {
            for (Integer amount : available.values()) {
                if (amount != null) {
                    total += amount;
                }
            }
        }
        if (total < count) {
            return false;
        }
        if (!simulate) {
            take(predicate, false, count);
        }
        return true;
    }

    default boolean takeOne(@NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot take an empty item stack");
        }
        ItemStack one = stack.copy();
        one.setCount(1);
        return !takeOne(candidate -> itemStacksEqual(one, candidate), simulate).isEmpty();
    }

    default boolean takeAll(@NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot take an empty item stack");
        }
        return takeAll(candidate -> itemStacksEqual(stack, candidate), simulate, stack.getCount());
    }

    @NotNull
    static IItemSource empty() {
        return (predicate, simulate, count) -> Collections.emptyMap();
    }

    @NotNull
    static IItemSource fromPlayer(@NotNull EntityPlayer player) {
        return (predicate, simulate, count) ->
                takeFromSlots(player.inventory.mainInventory, predicate, simulate, count);
    }

    @NotNull
    static Map<ItemStack, Integer> takeFromSlots(@NotNull List<ItemStack> slots,
                                                 @NotNull Predicate<ItemStack> predicate,
                                                 boolean simulate,
                                                 int count) {
        if (count <= 0) {
            return Collections.emptyMap();
        }
        Object2IntLinkedOpenCustomHashMap<ItemStack> result = new Object2IntLinkedOpenCustomHashMap<>(
                ItemStackHashStrategy.comparingAllButCount());
        int remaining = count;
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            ItemStack slot = slots.get(i);
            if (slot.isEmpty() || !predicate.test(slot)) {
                continue;
            }
            int taken = Math.min(remaining, slot.getCount());
            ItemStack key = slot.copy();
            key.setCount(1);
            result.addTo(key, taken);
            if (!simulate) {
                slot.shrink(taken);
                if (slot.isEmpty()) {
                    slots.set(i, ItemStack.EMPTY);
                }
            }
            remaining -= taken;
        }
        return result;
    }

    static boolean itemStacksEqual(@NotNull ItemStack expected, @NotNull ItemStack actual) {
        return !expected.isEmpty()
                && !actual.isEmpty()
                && ItemStack.areItemsEqual(expected, actual)
                && ItemStack.areItemStackTagsEqual(expected, actual);
    }
}
