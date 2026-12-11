package gregtech.common.metatileentities.storage;

import gregtech.api.recipes.ingredients.GTRecipeInput;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

final class LockedSafeUnlock {

    private LockedSafeUnlock() {}

    static int insertionAllowance(GTRecipeInput[] requirements, IItemHandler inventory, ItemStack candidate) {
        if (candidate.isEmpty()) return 0;
        for (GTRecipeInput requirement : requirements) {
            if (requirement.acceptsStack(candidate)) return remaining(requirement, inventory);
        }
        return 0;
    }

    static boolean hasRequiredItems(GTRecipeInput[] requirements, IItemHandler inventory) {
        for (GTRecipeInput requirement : requirements) {
            if (remaining(requirement, inventory) > 0) return false;
        }
        return true;
    }

    private static int remaining(GTRecipeInput requirement, IItemHandler inventory) {
        int remaining = requirement.getAmount();
        for (int slot = 0; slot < inventory.getSlots() && remaining > 0; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty() && requirement.acceptsStack(stack)) remaining -= stack.getCount();
        }
        return Math.max(0, remaining);
    }
}
