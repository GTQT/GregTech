package gregtech.loaders.dungeon;

import gregtech.api.util.GTLog;
import gregtech.api.util.GTStringUtils;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootEntryItem;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import com.google.common.base.Preconditions;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

public final class ChestGenHooks {

    private static final Map<ResourceLocation, List<GTLootEntryItem>> lootEntryItems = new Object2ObjectOpenHashMap<>();
    private static final Map<ResourceLocation, RandomValueRange> rollValues = new Object2ObjectOpenHashMap<>();

    private static final LootCondition[] NO_CONDITIONS = new LootCondition[0];

    private ChestGenHooks() {}

    public static void init() {
        MinecraftForge.EVENT_BUS.register(ChestGenHooks.class);
    }

    @SubscribeEvent
    public static void onWorldLoad(@NotNull LootTableLoadEvent event) {
        LootPool mainPool = event.getTable().getPool("main");
        // noinspection ConstantValue
        if (mainPool == null) return;

        ResourceLocation name = event.getName();
        if (lootEntryItems.containsKey(name)) {
            List<GTLootEntryItem> entryItems = lootEntryItems.get(name);
            for (GTLootEntryItem entry : entryItems) {
                if (ConfigHolder.misc.debug) {
                    GTLog.logger.info("adding {} to lootTable {}", entry, name);
                }

                try {
                    mainPool.addEntry(entry);
                } catch (RuntimeException e) {
                    GTLog.logger.error("Couldn't add {} to lootTable {}: {}", entry, name, e.getMessage());
                }
            }
        }

        if (rollValues.containsKey(name)) {
            RandomValueRange rangeAdd = rollValues.get(name);
            RandomValueRange range = mainPool.getRolls();
            float[] merged = ChestGenHooksHelper.mergeRollBounds(
                    range.getMin(), range.getMax(), rangeAdd.getMin(), rangeAdd.getMax());
            mainPool.setRolls(new RandomValueRange(merged[0], merged[1]));
        }
    }

    public static void addItem(@NotNull ResourceLocation lootTable, @NotNull ItemStack stack, int minAmount,
                               int maxAmount, int weight) {
        boolean stackMissingOrEmpty = stack == null || stack.isEmpty();
        boolean hasRegistryName = !stackMissingOrEmpty && stack.getItem().getRegistryName() != null;
        if (!ChestGenHooksHelper.isValidLootEntry(lootTable != null, stackMissingOrEmpty, hasRegistryName,
                minAmount, maxAmount, weight)) {
            GTLog.logger.error("Invalid loot {} for table {} with weight {} and range {} to {}",
                    stack, lootTable, weight, minAmount, maxAmount);
            return;
        }
        ItemStack template = stack.copy();
        RandomWeightLootFunction lootFunction = new RandomWeightLootFunction(template, minAmount, maxAmount);
        String modid = Objects.requireNonNull(template.getItem().getRegistryName()).getNamespace();
        String entryName = createEntryName(template, modid, weight, lootFunction);
        List<GTLootEntryItem> entries = lootEntryItems.computeIfAbsent(lootTable, k -> new ArrayList<>());
        Set<String> existingNames = new HashSet<>(entries.size());
        for (GTLootEntryItem existing : entries) {
            if (existing.matches(template, weight, minAmount, maxAmount)) return;
            existingNames.add(existing.getEntryName());
        }
        entryName = ChestGenHooksHelper.resolveUniqueEntryName(entryName, existingNames);
        entries.add(new GTLootEntryItem(template, weight, lootFunction, entryName));
    }

    public static void addRolls(ResourceLocation tableLocation, int minAdd, int maxAdd) {
        if (!ChestGenHooksHelper.isValidRollAddition(tableLocation != null, minAdd, maxAdd)) {
            GTLog.logger.error("Invalid roll addition for table {} with range {} to {}",
                    tableLocation, minAdd, maxAdd);
            return;
        }
        RandomValueRange existing = rollValues.get(tableLocation);
        if (existing == null) {
            rollValues.put(tableLocation, new RandomValueRange(minAdd, maxAdd));
        } else {
            float[] merged = ChestGenHooksHelper.mergeRollBounds(
                    existing.getMin(), existing.getMax(), minAdd, maxAdd);
            rollValues.put(tableLocation, new RandomValueRange(merged[0], merged[1]));
        }
    }

    private static final ItemStackHashStrategy HASH_STRATEGY = ItemStackHashStrategy.comparingAllButCount();

    private static @NotNull String createEntryName(@NotNull ItemStack stack, @NotNull String modid, int weight,
                                                   @NotNull RandomWeightLootFunction function) {
        return ChestGenHooksHelper.formatEntryName(HASH_STRATEGY.hashCode(stack), modid, weight,
                function.getMinAmount(), function.getMaxAmount());
    }

    private static class GTLootEntryItem extends LootEntryItem {

        private final ItemStack stack;
        private final int entryWeight;
        private final RandomWeightLootFunction lootFunction;

        public GTLootEntryItem(@NotNull ItemStack stack, int weight, RandomWeightLootFunction lootFunction,
                               @NotNull String entryName) {
            super(stack.getItem(), weight, 1, new LootFunction[] { lootFunction }, NO_CONDITIONS, entryName);
            this.stack = stack;
            this.entryWeight = weight;
            this.lootFunction = lootFunction;
        }

        private boolean matches(ItemStack template, int weight, int minAmount, int maxAmount) {
            return entryWeight == weight && lootFunction.getMinAmount() == minAmount &&
                    lootFunction.getMaxAmount() == maxAmount && HASH_STRATEGY.equals(stack, template);
        }

        @Override
        public @NotNull String toString() {
            return "GTLootEntryItem{name=" + getEntryName() + ", stack=" + GTStringUtils.itemStackToString(stack) + '}';
        }
    }

    static int rollStackSize(Random random, int minAmount, int maxAmount, int stackLimit) {
        return ChestGenHooksHelper.rollStackSize(random, minAmount, maxAmount, stackLimit);
    }

    private static class RandomWeightLootFunction extends LootFunction {

        private final ItemStack stack;
        private final int minAmount;
        private final int maxAmount;

        public RandomWeightLootFunction(@NotNull ItemStack stack, int minAmount, int maxAmount) {
            super(NO_CONDITIONS);
            Preconditions.checkArgument(minAmount <= maxAmount, "minAmount must be <= maxAmount");
            this.stack = stack;
            this.minAmount = minAmount;
            this.maxAmount = maxAmount;
        }

        public int getMinAmount() {
            return minAmount;
        }

        public int getMaxAmount() {
            return maxAmount;
        }

        @Override
        public @NotNull ItemStack apply(@NotNull ItemStack itemStack, @NotNull Random rand,
                                        @NotNull LootContext context) {
            itemStack.setItemDamage(stack.getItemDamage());
            NBTTagCompound tagCompound = stack.getTagCompound();
            if (tagCompound != null) {
                itemStack.setTagCompound(tagCompound.copy());
            }

            itemStack.setCount(rollStackSize(rand, minAmount, maxAmount, stack.getMaxStackSize()));
            return itemStack;
        }
    }
}
