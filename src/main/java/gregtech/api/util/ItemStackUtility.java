package gregtech.api.util;

import net.minecraft.item.ItemStack;

public class ItemStackUtility {

    public static ItemStack setStack(ItemStack itemstack, int amount) {
        if (itemstack == null || itemstack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        itemstack.setCount(amount);
        return itemstack;
    }

}
