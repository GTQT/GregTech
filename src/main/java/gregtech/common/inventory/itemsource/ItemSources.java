package gregtech.common.inventory.itemsource;

import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.inventory.IItemInfo;
import gregtech.common.inventory.IItemList;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenCustomHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ItemSources implements IItemList {

    protected final World world;
    protected final List<ItemSource> handlerInfoList = new ArrayList<>();
    protected final Map<ItemStack, NetworkItemInfo> itemInfoMap = new Object2ObjectLinkedOpenCustomHashMap<>(
            ItemStackHashStrategy.comparingAllButCount());
    private final Comparator<ItemSource> comparator = Comparator.comparing(ItemSource::getPriority);
    private final Set<ItemStack> storedItemsView = Collections.unmodifiableSet(itemInfoMap.keySet());

    public ItemSources(World world) {
        this.world = world;
    }

    public World getWorld() {
        return world;
    }

    @Override
    public Set<ItemStack> getStoredItems() {
        return storedItemsView;
    }

    @Nullable
    @Override
    public IItemInfo getItemInfo(ItemStack stack) {
        return itemInfoMap.get(stack);
    }

    public void update() {
        itemInfoMap.clear();
        this.handlerInfoList.forEach(is -> {
            is.computeItemHandler();
            is.update();
        });
        this.handlerInfoList.forEach(source -> {
            source.getStoredItems().forEach((stack, amount) -> {
                if (stack.isEmpty() || amount <= 0) return;
                NetworkItemInfo itemInfo = itemInfoMap.get(stack);
                if (itemInfo == null) {
                    ItemStack key = stack.copy();
                    key.setCount(1);
                    itemInfo = new NetworkItemInfo(key);
                    itemInfoMap.put(key, itemInfo);
                }
                itemInfo.addToSource(source, amount);
            });
        });
    }

    @Override
    public int insertItem(ItemStack itemStack, int amount, boolean simulate, InsertMode insertMode) {
        if (amount <= 0 || itemStack.isEmpty()) return 0;
        Object2IntMap<ItemSource> itemSourceMap = new Object2IntOpenHashMap<>();
        int amountToInsert = amount;
        if (insertMode == InsertMode.HIGHEST_PRIORITY) {
            for (ItemSource itemSource : handlerInfoList) {
                int inserted = itemSource.insertItem(itemStack, amountToInsert, simulate, itemSourceMap);
                amountToInsert -= inserted;
                if (amountToInsert <= 0) break;
            }
        } else {
            for (int i = handlerInfoList.size() - 1; i >= 0; i--) {
                ItemSource itemSource = handlerInfoList.get(i);
                int inserted = itemSource.insertItem(itemStack, amountToInsert, simulate, itemSourceMap);
                amountToInsert -= inserted;
                if (amountToInsert <= 0) break;
            }
        }
        if (!simulate) {
            ItemStack key = null;
            for (ItemSource itemSource : handlerInfoList) {
                int inserted = itemSourceMap.getInt(itemSource);
                if (inserted > 0) {
                    if (key == null) {
                        key = itemStack.copy();
                        key.setCount(1);
                    }
                    itemInfoMap.computeIfAbsent(key, NetworkItemInfo::new).addToSource(itemSource, inserted);
                }
            }
        }
        return amount - amountToInsert;
    }

    @Override
    public int extractItem(ItemStack itemStack, int amount, boolean simulate) {
        if (amount <= 0 || itemStack.isEmpty()) return 0;
        Object2IntMap<ItemSource> itemSourceMap = new Object2IntOpenHashMap<>();
        int totalExtracted = 0;
        for (ItemSource itemSource : handlerInfoList) {
            NetworkItemInfo info = itemInfoMap.get(itemStack);
            if (info != null && info.getTotalItemAmount() > 0) {
                int extractedAmount = itemSource.extractItem(itemStack, amount, simulate, itemSourceMap);
                amount -= extractedAmount;
                totalExtracted += extractedAmount;
                if (!simulate && extractedAmount > 0) {
                    info.removeFromSource(itemSource, extractedAmount);
                }
            }
            if (amount <= 0) break;
        }
        return totalExtracted;
    }

    public void notifyPriorityUpdated() {
        this.handlerInfoList.sort(comparator);
    }

    public void addItemHandler(ItemSource handlerInfo) {
        if (!handlerInfoList.contains(handlerInfo)) {
            this.handlerInfoList.add(handlerInfo);
            handlerInfo.computeItemHandler();
            notifyPriorityUpdated();
        }
    }
}
