package gregtech.common.metatileentities.workbench;

import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.items.IDyeableItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.crafting.DyeableRecipes;
import gregtech.common.crafting.GTFluidCraftingIngredient;
import gregtech.common.crafting.ToolHeadReplaceRecipe;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.RecipeRepairItem;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * 合成链求解器。
 * 从目标配方出发，递归查找记忆配方中可以提供中间产物的配方，
 * 构建拓扑排序的执行计划。
 */
public class CraftingChainSolver {

    public static final ItemStackHashStrategy ITEM_STRATEGY = ItemStackHashStrategy.builder()
            .compareItem(true)
            .compareMetadata(true)
            .build();

    static boolean isReusableIngredient(@NotNull IRecipe matchedRecipe, @NotNull ItemStack ingredient) {
        if (ingredient.isEmpty() || GTFluidCraftingIngredient.isConsumedByRecipe(matchedRecipe, ingredient)) {
            return false;
        }
        return ingredient.getItem().hasContainerItem(ingredient) ||
                GTFluidCraftingIngredient.isReusableInRecipe(matchedRecipe, ingredient);
    }

    public static Object2IntLinkedOpenCustomHashMap<ItemStack> createMissingItemsMap() {
        return new Object2IntLinkedOpenCustomHashMap<>(ITEM_STRATEGY);
    }

    public static boolean missingMapsEqual(Map<ItemStack, Integer> a, Map<ItemStack, Integer> b) {
        if (a.size() != b.size()) return false;
        if (a.isEmpty()) return true;
        if (b instanceof Object2IntLinkedOpenCustomHashMap<?> fastB && fastB.strategy() == ITEM_STRATEGY) {
            for (Map.Entry<ItemStack, Integer> entry : a.entrySet()) {
                if (!fastB.containsKey(entry.getKey()) || fastB.getInt(entry.getKey()) != entry.getValue()) {
                    return false;
                }
            }
            return true;
        }
        for (Map.Entry<ItemStack, Integer> entryA : a.entrySet()) {
            boolean found = false;
            for (Map.Entry<ItemStack, Integer> entryB : b.entrySet()) {
                if (ITEM_STRATEGY.equals(entryA.getKey(), entryB.getKey())) {
                    found = entryA.getValue().equals(entryB.getValue());
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    /**
     * 合成链中的一个步骤。
     */
    public static class ChainStep {

        /** 该步骤使用的配方（记忆配方的合成网格快照） */
        public final MemorizedRecipe recipe;
        /** 该配方的 IRecipe 匹配结果 */
        public final IRecipe matchedRecipe;
        /** 需要执行的次数 */
        public int count;

        public ChainStep(MemorizedRecipe recipe, IRecipe matchedRecipe, int count) {
            this.recipe = recipe;
            this.matchedRecipe = matchedRecipe;
            this.count = count;
        }
    }

    /**
     * 合成链求解结果。
     */
    public static class ChainResult {

        /** 按拓扑序排列的执行步骤（从底层到顶层） */
        public final List<ChainStep> steps;
        /** 缺失的基础材料列表（物品→需要数量） */
        public final Map<ItemStack, Integer> missingItems;
        /** 是否所有材料都可用 */
        public final boolean canExecute;

        public ChainResult(List<ChainStep> steps, Map<ItemStack, Integer> missingItems, boolean canExecute) {
            this.steps = steps;
            this.missingItems = missingItems;
            this.canExecute = canExecute;
        }
    }

    /**
     * 从目标配方出发，求解完整的合成链。
     *
     * @param targetRecipe      目标配方（当前合成网格中的配方）
     * @param allRecipes        所有可用的记忆配方（临时 + 锁定）
     * @param availableHandlers 可用的物品库存
     * @param world             世界实例
     * @param countItemFunc     利用 stackLookupMap 索引快速统计库存中物品数量的函数
     * @return 合成链求解结果
     */
    public ChainResult solve(MemorizedRecipe targetRecipe, List<MemorizedRecipe> allRecipes,
                             IItemHandlerModifiable availableHandlers, World world,
                             ToIntFunction<ItemStack> countItemFunc) {
        return solve(targetRecipe, allRecipes, matrix -> CraftingManager.findMatchingRecipe(matrix, world),
                countItemFunc);
    }

    ChainResult solve(MemorizedRecipe targetRecipe, List<MemorizedRecipe> allRecipes,
                      Function<InventoryCrafting, IRecipe> findRecipe, ToIntFunction<ItemStack> countItemFunc) {
        List<ChainStep> steps = new ArrayList<>();
        Object2IntLinkedOpenCustomHashMap<ItemStack> missingItems = createMissingItemsMap();
        // 使用 identity-based Set 防止循环引用（兼容虚拟配方的 index=-1）
        Set<MemorizedRecipe> visiting = Collections.newSetFromMap(new IdentityHashMap<>());

        // 预建 output→recipe 索引，将 findRecipeProducing 从 O(N) 降为 O(1)
        Map<ItemStack, MemorizedRecipe> outputIndex = new Object2ObjectOpenCustomHashMap<>(ITEM_STRATEGY);
        for (MemorizedRecipe recipe : allRecipes) {
            if (recipe != null) {
                outputIndex.putIfAbsent(GTUtility.copy(1, recipe.getRecipeResult()), recipe);
            }
        }

        // 预建库存可用数量缓存，同物品只扫描一次
        Object2IntOpenCustomHashMap<ItemStack> availableCache = new Object2IntOpenCustomHashMap<>(ITEM_STRATEGY);

        boolean resolved = resolveRecipe(targetRecipe, 1, findRecipe,
                steps, missingItems, visiting, outputIndex, availableCache, countItemFunc);

        boolean canExecute = resolved && missingItems.isEmpty();
        return new ChainResult(steps, missingItems, canExecute);
    }

    /**
     * 递归求解一个配方的所有依赖。
     * availableCache 在求解过程中会被修改：预定材料时扣除、子配方产出时增加。
     *
     * @return true 如果配方成功求解（matchedRecipe 有效），false 如果配方无效
     */
    private boolean resolveRecipe(MemorizedRecipe recipe, int requiredCount,
                                  Function<InventoryCrafting, IRecipe> findRecipe,
                                  List<ChainStep> steps,
                                  Object2IntLinkedOpenCustomHashMap<ItemStack> missingItems,
                                  Set<MemorizedRecipe> visiting,
                                  Map<ItemStack, MemorizedRecipe> outputIndex,
                                  Object2IntOpenCustomHashMap<ItemStack> availableCache,
                                  ToIntFunction<ItemStack> countItemFunc) {
        if (visiting.contains(recipe)) return false;

        // 构建该配方的临时合成网格
        InventoryCrafting tempMatrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        for (int i = 0; i < 9; i++) {
            ItemStack slotStack = recipe.getCraftingMatrixSlot(i);
            tempMatrix.setInventorySlotContents(i, slotStack.isEmpty() ? ItemStack.EMPTY : slotStack.copy());
        }

        // 查找匹配的 IRecipe
        IRecipe matchedRecipe = findRecipe.apply(tempMatrix);
        if (matchedRecipe == null) return false;

        // 计算该配方的产出数量和需要的执行次数
        ItemStack output = matchedRecipe.getCraftingResult(tempMatrix);
        if (output.isEmpty()) return false;

        visiting.add(recipe);
        try {
            int outputCount = output.getCount();
            int timesToCraft = 1 + (requiredCount - 1) / outputCount;
            NonNullList<ItemStack> remainingItems = null;
            var consumables = createMissingItemsMap();
            Object2IntOpenCustomHashMap<ItemStack> reusableTools = null;

            for (int i = 0; i < 9; i++) {
                ItemStack ingredient = recipe.getCraftingMatrixSlot(i);
                if (ingredient.isEmpty()) continue;

                Boolean directReusable = directReusableClassification(matchedRecipe, ingredient);
                boolean reusable;
                if (directReusable != null) {
                    reusable = directReusable;
                } else {
                    if (remainingItems == null) {
                        remainingItems = remainingItemsWithoutPlayer(matchedRecipe, tempMatrix);
                    }
                    reusable = i < remainingItems.size() && isReusableLeftover(ingredient, remainingItems.get(i));
                }
                if (reusable) {
                    if (reusableTools == null) reusableTools = new Object2IntOpenCustomHashMap<>(ITEM_STRATEGY);
                    reusableTools.addTo(GTUtility.copy(1, ingredient), 1);
                } else {
                    consumables.addTo(GTUtility.copy(1, ingredient), 1);
                }
            }

            for (var consumable : consumables.object2IntEntrySet()) {
                ItemStack ingredient = consumable.getKey();
                // The crafting matrix consumes one item per occupied slot per execution.
                int required = boundedCount((long) consumable.getIntValue() * timesToCraft);
                int available = availableCount(availableCache, ingredient, countItemFunc);
                int fromInventory = Math.min(available, required);
                if (fromInventory > 0) {
                    updateAvailable(availableCache, ingredient, -fromInventory);
                }

                int deficit = required - fromInventory;
                if (deficit <= 0) continue;

                MemorizedRecipe subRecipe = outputIndex.get(ingredient);
                if (subRecipe == null || !resolveRecipe(subRecipe, deficit, findRecipe,
                        steps, missingItems, visiting, outputIndex, availableCache, countItemFunc)) {
                    addMissing(missingItems, ingredient, deficit);
                }
            }

            if (reusableTools != null) {
                for (var tool : reusableTools.object2IntEntrySet()) {
                    ItemStack ingredient = tool.getKey();
                    int deficit = tool.getIntValue() -
                            availableCount(availableCache, ingredient, countItemFunc);
                    if (deficit <= 0) continue;
                    MemorizedRecipe subRecipe = outputIndex.get(ingredient);
                    if (subRecipe == null || !resolveRecipe(subRecipe, deficit, findRecipe,
                            steps, missingItems, visiting, outputIndex, availableCache, countItemFunc)) {
                        addMissing(missingItems, ingredient, deficit);
                    } else {
                        updateAvailable(availableCache, ingredient, deficit);
                    }
                }
            }

            // 子配方产出的中间产品加入可用缓存
            int surplus = boundedCount((long) outputCount * timesToCraft - requiredCount);
            if (surplus > 0) {
                updateAvailable(availableCache, output, surplus);
            }

            // 后序添加（子配方在前，父配方在后 → 拓扑序）
            steps.add(new ChainStep(recipe, matchedRecipe, timesToCraft));
            return true;
        } finally {
            visiting.remove(recipe);
        }
    }

    /**
     * 更新 availableCache 中某种物品的可用数量。
     * delta 为正数表示增加（子配方产出），负数表示扣除（预定材料）。
     */
    private void updateAvailable(Object2IntOpenCustomHashMap<ItemStack> availableCache, ItemStack stack, int delta) {
        int current = availableCache.getInt(stack);
        availableCache.put(GTUtility.copy(1, stack), boundedCount((long) current + delta));
    }

    /**
     * 将缺失材料累加到缺失列表中。
     */
    static void addMissing(Object2IntLinkedOpenCustomHashMap<ItemStack> missingItems, ItemStack stack, int amount) {
        missingItems.put(GTUtility.copy(1, stack), boundedCount((long) missingItems.getInt(stack) + amount));
    }

    private static int availableCount(Object2IntOpenCustomHashMap<ItemStack> counts, ItemStack ingredient,
                                      ToIntFunction<ItemStack> countItem) {
        if (counts.containsKey(ingredient)) return counts.getInt(ingredient);
        int count = countItem.applyAsInt(ingredient);
        counts.put(GTUtility.copy(1, ingredient), count);
        return count;
    }

    static int boundedCount(long count) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, count));
    }

    static @Nullable Boolean directReusableClassification(@NotNull IRecipe matchedRecipe,
                                                          @NotNull ItemStack ingredient) {
        if (GTFluidCraftingIngredient.isConsumedByRecipe(matchedRecipe, ingredient) ||
                matchedRecipe instanceof RecipeRepairItem ||
                matchedRecipe instanceof ToolHeadReplaceRecipe ||
                (matchedRecipe instanceof DyeableRecipes &&
                        ingredient.getItem() instanceof IDyeableItem dyeable &&
                        !dyeable.shouldGetContainerItem())) {
            return Boolean.FALSE;
        }
        if (ingredient.getItem() instanceof MachineItemBlock &&
                GTFluidCraftingIngredient.isReusableInRecipe(matchedRecipe, ingredient)) {
            return Boolean.TRUE;
        }
        if (ingredient.getItem() instanceof IGTTool) {
            return ingredient.getItem().hasContainerItem(ingredient);
        }
        return null;
    }

    static @NotNull NonNullList<ItemStack> remainingItemsWithoutPlayer(@NotNull IRecipe matchedRecipe,
                                                                       @NotNull InventoryCrafting tempMatrix) {
        EntityPlayer savedPlayer = ForgeHooks.getCraftingPlayer();
        ForgeHooks.setCraftingPlayer(null);
        try {
            return matchedRecipe.getRemainingItems(tempMatrix);
        } finally {
            ForgeHooks.setCraftingPlayer(savedPlayer);
        }
    }

    static boolean isReusableLeftover(@NotNull ItemStack ingredient, @NotNull ItemStack leftover) {
        if (leftover.isEmpty() || ingredient.getItem() != leftover.getItem()) {
            return false;
        }
        if (ingredient.isItemStackDamageable()) {
            return true;
        }
        if (ingredient.getItem() instanceof MachineItemBlock &&
                ingredient.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return true;
        }
        return ItemStack.areItemsEqual(ingredient, leftover) &&
                ItemStack.areItemStackTagsEqual(ingredient, leftover);
    }
}
