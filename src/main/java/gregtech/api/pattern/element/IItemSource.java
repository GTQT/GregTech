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
        for (Map.Entry<ItemStack, Integer> entry : taken.entrySet()) {
            ItemStack stack = entry.getKey();
            Integer amount = entry.getValue();
            if (stack != null && !stack.isEmpty() && amount != null && amount > 0) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    default boolean takeAll(@NotNull Predicate<ItemStack> predicate, boolean simulate, int count) {
        if (count <= 0) {
            return true;
        }
        if (count == 1) {
            return !takeOne(predicate, simulate).isEmpty();
        }
        long total = sumPositiveAmounts(take(predicate, true, count));
        if (total < count) {
            return false;
        }
        if (!simulate) {
            long drained = sumPositiveAmounts(take(predicate, false, count));
            if (drained < count) {
                throw new IllegalStateException(
                        "ItemSource simulation promised " + total + " items but real drain only returned "
                                + drained + " of " + count);
            }
        }
        return true;
    }

    static long sumPositiveAmounts(@NotNull Map<ItemStack, Integer> map) {
        long total = 0L;
        if (map instanceof Object2IntMap<?> fastMap) {
            for (int amount : fastMap.values()) {
                if (amount > 0) {
                    total += amount;
                }
            }
        } else {
            for (Integer amount : map.values()) {
                if (amount != null && amount > 0) {
                    total += amount;
                }
            }
        }
        return total;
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
        ItemStack target = stack.copy();
        return takeAll(candidate -> itemStacksEqual(target, candidate), simulate, target.getCount());
    }

    @NotNull
    static IItemSource empty() {
        return (predicate, simulate, count) -> Collections.emptyMap();
    }

    @NotNull
    static IItemSource fromPlayer(@NotNull EntityPlayer player) {
        return (predicate, simulate, count) -> {
            Map<ItemStack, Integer> taken = takeFromSlots(player.inventory.mainInventory, predicate, simulate, count);
            if (!simulate && !taken.isEmpty()) {
                player.inventory.markDirty();
            }
            return taken;
        };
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
            if (slot == null || slot.isEmpty() || !predicate.test(slot)) {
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
