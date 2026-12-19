package gregtech.common.inventory.itemsource;

import gregtech.common.inventory.IItemInfo;

import net.minecraft.item.ItemStack;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

public class NetworkItemInfo implements IItemInfo {

    private final ItemStack itemStack;
    private int totalItemAmount = 0;
    private final Object2IntMap<ItemSource> inventories = new Object2IntOpenHashMap<>();

    public NetworkItemInfo(ItemStack itemStack) {
        this.itemStack = itemStack;
    }

    @Override
    public int getTotalItemAmount() {
        return totalItemAmount;
    }

    @Override
    public ItemStack getItemStack() {
        return itemStack;
    }

    void addToSource(ItemSource itemSource, int amount) {
        if (amount <= 0) return;
        int prev = inventories.getInt(itemSource);
        inventories.put(itemSource, saturatingAdd(prev, amount));
        totalItemAmount = saturatingAdd(totalItemAmount, amount);
    }

    void removeFromSource(ItemSource itemSource, int amount) {
        if (amount <= 0) return;
        if (inventories.containsKey(itemSource)) {
            int value = inventories.getInt(itemSource);
            if (amount >= value) {
                inventories.removeInt(itemSource);
            } else {
                inventories.put(itemSource, value - amount);
            }
        }
        totalItemAmount = Math.max(0, totalItemAmount - amount);
        if (totalItemAmount == 0) {
            inventories.removeInt(itemSource);
        }
    }

    private static int saturatingAdd(int a, int b) {
        long sum = (long) a + b;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }
}
