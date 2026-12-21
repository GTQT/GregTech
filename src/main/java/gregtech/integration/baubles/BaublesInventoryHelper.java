package gregtech.integration.baubles;

import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntFunction;

final class BaublesInventoryHelper {

    private BaublesInventoryHelper() {}

    static int totalSize(int baublesSlots, int playerSlots) {
        return Math.max(0, baublesSlots) + Math.max(0, playerSlots);
    }

    static boolean isBaubleSlot(int index, int baublesSlots) {
        return index >= 0 && index < baublesSlots;
    }

    static int toPlayerSlot(int index, int baublesSlots, int playerSlots) {
        int safeBaubles = Math.max(0, baublesSlots);
        int playerIndex = index - safeBaubles;
        return playerIndex >= 0 && playerIndex < playerSlots ? playerIndex : -1;
    }

    static boolean isInventoryEmpty(int baublesSlots, @NotNull IntFunction<ItemStack> baubleSlotGetter,
                                    boolean playerInventoryEmpty) {
        if (!playerInventoryEmpty) {
            return false;
        }
        for (int i = 0; i < baublesSlots; i++) {
            ItemStack stack = baubleSlotGetter.apply(i);
            if (stack != null && !stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    static boolean shouldTickWornStack(@Nullable ItemStack stack, @Nullable Object wearer) {
        return stack != null && !stack.isEmpty() && wearer != null;
    }
}
