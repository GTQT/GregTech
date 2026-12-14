package gregtech.common.metatileentities.workbench;

import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.items.IDyeableItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ToolHelper.CraftingPreview;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.FluidStackHashStrategy;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.crafting.DyeableRecipes;
import gregtech.common.crafting.GTFluidCraftingIngredient;
import gregtech.common.crafting.ToolHeadReplaceRecipe;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.RecipeRepairItem;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
        /** True when earlier steps were planned specifically to supply this step. */
        boolean hasDependencies;
        boolean hasConsumableDependencies;
        int depth;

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
        return solve(targetRecipe, allRecipes, availableHandlers,
                matrix -> CraftingManager.findMatchingRecipe(matrix, world), countItemFunc);
    }

    ChainResult solve(MemorizedRecipe targetRecipe, List<MemorizedRecipe> allRecipes,
                      Function<InventoryCrafting, IRecipe> findRecipe, ToIntFunction<ItemStack> countItemFunc) {
        return solve(targetRecipe, allRecipes, null, findRecipe, countItemFunc);
    }

    ChainResult solve(MemorizedRecipe targetRecipe, List<MemorizedRecipe> allRecipes,
                      @Nullable IItemHandlerModifiable availableHandlers,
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
        Map<FluidKey, FluidPool> fluidLedger = new LinkedHashMap<>(2);

        boolean resolved = resolveRecipe(targetRecipe, 1, availableHandlers, allRecipes, findRecipe,
                steps, missingItems, visiting, outputIndex, availableCache, fluidLedger, countItemFunc);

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
                                  @Nullable IItemHandlerModifiable availableHandlers,
                                  List<MemorizedRecipe> allRecipes,
                                  Function<InventoryCrafting, IRecipe> findRecipe,
                                  List<ChainStep> steps,
                                  Object2IntLinkedOpenCustomHashMap<ItemStack> missingItems,
                                  Set<MemorizedRecipe> visiting,
                                  Map<ItemStack, MemorizedRecipe> outputIndex,
                                  Object2IntOpenCustomHashMap<ItemStack> availableCache,
                                  Map<FluidKey, FluidPool> fluidLedger,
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
            int start = steps.size();
            int outputCount = output.getCount();
            int timesToCraft = 1 + (requiredCount - 1) / outputCount;
            NonNullList<ItemStack> remainingItems = null;
            var consumables = createMissingItemsMap();
            Object2IntOpenCustomHashMap<ItemStack> reusableTools = null;
            Map<FluidKey, FluidSlotDemand> fluidDemands = null;

            for (int i = 0; i < 9; i++) {
                ItemStack ingredient = recipe.getCraftingMatrixSlot(i);
                if (ingredient.isEmpty()) continue;

                GTFluidCraftingIngredient fluidIng = findReusableFluidIngredient(matchedRecipe, ingredient);
                if (fluidIng != null) {
                    if (fluidDemands == null) {
                        fluidDemands = new LinkedHashMap<>(2);
                    }
                    FluidKey key = new FluidKey(fluidIng.getFluidStack());
                    FluidSlotDemand demand = fluidDemands.get(key);
                    if (demand == null) {
                        if (availableHandlers == null && remainingItems == null) {
                            remainingItems = remainingItemsWithoutPlayer(matchedRecipe, tempMatrix);
                        }
                        ItemStack slotLeftover = (availableHandlers == null && remainingItems != null &&
                                i < remainingItems.size()) ? remainingItems.get(i) : ItemStack.EMPTY;
                        demand = new FluidSlotDemand(fluidIng, GTUtility.copy(1, ingredient), slotLeftover);
                        fluidDemands.put(key, demand);
                    }
                    demand.slotsInGrid++;
                    continue;
                }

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
                if (subRecipe == null || !resolveRecipe(subRecipe, deficit, availableHandlers, allRecipes, findRecipe,
                        steps, missingItems, visiting, outputIndex, availableCache, fluidLedger, countItemFunc)) {
                    addMissing(missingItems, ingredient, deficit);
                }
            }

            if (fluidDemands != null) {
                for (Map.Entry<FluidKey, FluidSlotDemand> entry : fluidDemands.entrySet()) {
                    resolveFluidDemand(entry.getKey(), entry.getValue(), timesToCraft, availableHandlers, allRecipes,
                            findRecipe, steps, missingItems, visiting, outputIndex, availableCache, fluidLedger,
                            countItemFunc);
                }
            }

            boolean hasConsumableDependencies = steps.size() > start;
            if (reusableTools != null) {
                for (var tool : reusableTools.object2IntEntrySet()) {
                    ItemStack ingredient = tool.getKey();
                    int deficit = tool.getIntValue() -
                            availableCount(availableCache, ingredient, countItemFunc);
                    if (deficit <= 0) continue;
                    MemorizedRecipe subRecipe = outputIndex.get(ingredient);
                    if (subRecipe == null || !resolveRecipe(subRecipe, deficit, availableHandlers, allRecipes,
                            findRecipe, steps, missingItems, visiting, outputIndex, availableCache, fluidLedger,
                            countItemFunc)) {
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
            var step = new ChainStep(recipe, matchedRecipe, timesToCraft);
            step.hasDependencies = steps.size() > start;
            step.hasConsumableDependencies = hasConsumableDependencies;
            step.depth = visiting.size() - 2; // Direct inputs have depth zero.
            steps.add(step);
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
        return CraftingPreview.forPlayer(ForgeHooks.getCraftingPlayer()).remainingItems(matchedRecipe, tempMatrix);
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

    static @Nullable GTFluidCraftingIngredient findReusableFluidIngredient(@NotNull IRecipe matchedRecipe,
                                                                           @NotNull ItemStack ingredient) {
        if (!GTFluidCraftingIngredient.isReusableInRecipe(matchedRecipe, ingredient)) {
            return null;
        }
        for (Ingredient ing : matchedRecipe.getIngredients()) {
            if (ing instanceof GTFluidCraftingIngredient fluidIng && fluidIng.apply(ingredient)) {
                return fluidIng;
            }
        }
        return null;
    }

    static int countDrainableMb(@NotNull GTFluidCraftingIngredient fluidIng, @NotNull ItemStack stack) {
        FluidStack required = fluidIng.getFluidStack();
        if (required == null || required.amount <= 0 || !fluidIng.apply(stack)) {
            return 0;
        }
        ItemStack single = GTUtility.copy(1, stack);
        IFluidHandlerItem handler = single.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null) {
            return 0;
        }
        FluidStack drained = handler.drain(new FluidStack(required, Integer.MAX_VALUE), false);
        return (drained != null && drained.isFluidEqual(required) && drained.amount >= required.amount) ?
                drained.amount : 0;
    }

    static int countContainerDoses(@NotNull GTFluidCraftingIngredient fluidIng, @NotNull ItemStack stack) {
        FluidStack required = fluidIng.getFluidStack();
        int mb = countDrainableMb(fluidIng, stack);
        return (required != null && required.amount > 0 && mb >= required.amount) ? mb / required.amount : 0;
    }

    static int countAvailableFluidMb(@NotNull FluidStack fluidType, @NotNull ItemStack stack) {
        if (stack.isEmpty() || !GTFluidCraftingIngredient.hasSupportedContainer(stack)) {
            return 0;
        }
        ItemStack single = GTUtility.copy(1, stack);
        IFluidHandlerItem handler = single.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null) {
            return 0;
        }
        FluidStack drained = handler.drain(new FluidStack(fluidType, Integer.MAX_VALUE), false);
        return (drained != null && drained.isFluidEqual(fluidType) && drained.amount > 0) ? drained.amount : 0;
    }

    private static @Nullable MemorizedRecipe findMatchingFluidSubRecipe(
            @NotNull GTFluidCraftingIngredient fluidIng, @NotNull List<MemorizedRecipe> allRecipes) {
        for (MemorizedRecipe candidate : allRecipes) {
            if (candidate != null && fluidIng.apply(candidate.getRecipeResult())) {
                return candidate;
            }
        }
        return null;
    }

    private void resolveFluidDemand(FluidKey key, FluidSlotDemand demand, int timesToCraft,
                                    @Nullable IItemHandlerModifiable availableHandlers,
                                    List<MemorizedRecipe> allRecipes,
                                    Function<InventoryCrafting, IRecipe> findRecipe,
                                    List<ChainStep> steps,
                                    Object2IntLinkedOpenCustomHashMap<ItemStack> missingItems,
                                    Set<MemorizedRecipe> visiting,
                                    Map<ItemStack, MemorizedRecipe> outputIndex,
                                    Object2IntOpenCustomHashMap<ItemStack> availableCache,
                                    Map<FluidKey, FluidPool> fluidLedger,
                                    ToIntFunction<ItemStack> countItemFunc) {
        FluidStack requiredFluid = demand.fluidIng.getFluidStack();
        int doseMb = requiredFluid.amount;
        FluidPool pool = fluidLedger.get(key);
        if (pool == null) {
            pool = new FluidPool();
            if (availableHandlers != null) {
                var supply = TransactionalItemStorage.of(availableHandlers);
                for (int slot = 0; slot < supply.getSlots(); slot++) {
                    ItemStack stack = supply.getStackInSlot(slot);
                    if (stack.isEmpty()) continue;
                    int containerMb = countAvailableFluidMb(requiredFluid, stack);
                    if (containerMb > 0 && !availableHandlers.extractItem(slot, 1, true).isEmpty()) {
                        pool.add(stack.getCount(), containerMb);
                    }
                }
            } else {
                int count = availableCount(availableCache, demand.representative, countItemFunc);
                if (count > 0) {
                    int repMb = countDrainableMb(demand.fluidIng, demand.representative);
                    if (repMb >= doseMb && !demand.firstDrainLeftover.isEmpty() &&
                            demand.fluidIng.apply(demand.firstDrainLeftover) && repMb < doseMb * 2) {
                        repMb = doseMb * 2;
                    }
                    if (repMb >= doseMb) {
                        pool.add(count, repMb);
                        updateAvailable(availableCache, demand.representative, -count);
                    }
                }
            }
            fluidLedger.put(key, pool);
        }

        FluidPool.Deduction deduction = pool.deduct(demand.slotsInGrid, timesToCraft, doseMb);
        if (deduction.deficitDoses <= 0) return;

        MemorizedRecipe subRecipe = findMatchingFluidSubRecipe(demand.fluidIng, allRecipes);
        int dosesPerSubItem = subRecipe != null ? countContainerDoses(demand.fluidIng, subRecipe.getRecipeResult()) : 0;
        int subResultMb = subRecipe != null ? countDrainableMb(demand.fluidIng, subRecipe.getRecipeResult()) : 0;
        if (subRecipe == null || dosesPerSubItem <= 0 || subResultMb < doseMb) {
            addMissing(missingItems, demand.representative, deduction.deficitDoses);
            return;
        }

        int subItemsNeeded = Math.max(1 + (deduction.deficitDoses - 1) / dosesPerSubItem,
                deduction.maxMissingInRound);
        int prevStepsSize = steps.size();
        if (!resolveRecipe(subRecipe, subItemsNeeded, availableHandlers, allRecipes, findRecipe,
                steps, missingItems, visiting, outputIndex, availableCache, fluidLedger, countItemFunc)) {
            addMissing(missingItems, demand.representative, deduction.deficitDoses);
            return;
        }

        int subCrafts = steps.size() > prevStepsSize ? steps.get(steps.size() - 1).count : 1;
        int actualSubCount = subRecipe.getRecipeResult().isEmpty() ? subItemsNeeded :
                boundedCount((long) subCrafts * Math.max(1, subRecipe.getRecipeResult().getCount()));
        int craftedContainers = Math.max(subItemsNeeded, actualSubCount);
        FluidPool added = new FluidPool();
        added.add(craftedContainers, subResultMb);
        if (deduction.missingRounds != null) {
            for (int r = 0; r < deduction.missingRounds.size(); r += 2) {
                added.deduct(deduction.missingRounds.getInt(r), deduction.missingRounds.getInt(r + 1), doseMb);
            }
        }
        pool.addAll(added);
    }

    private static final class FluidKey {

        private static final FluidStackHashStrategy STRATEGY = FluidStackHashStrategy.comparingAllButAmount();
        private final FluidStack template;

        FluidKey(@NotNull FluidStack template) {
            this.template = template;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof FluidKey other && STRATEGY.equals(this.template, other.template);
        }

        @Override
        public int hashCode() {
            return STRATEGY.hashCode(this.template);
        }
    }

    private static final class FluidSlotDemand {

        final GTFluidCraftingIngredient fluidIng;
        final ItemStack representative;
        final ItemStack firstDrainLeftover;
        int slotsInGrid;

        FluidSlotDemand(GTFluidCraftingIngredient fluidIng, ItemStack representative, ItemStack firstDrainLeftover) {
            this.fluidIng = fluidIng;
            this.representative = representative;
            this.firstDrainLeftover = firstDrainLeftover;
        }
    }

    private static final class FluidPool {

        static final class Deduction {

            int deficitDoses;
            int maxMissingInRound;
            @Nullable IntArrayList missingRounds;
        }

        private final List<int[]> batches = new ArrayList<>(2);

        void add(int itemCount, int mbPerContainer) {
            if (itemCount <= 0 || mbPerContainer <= 0) return;
            for (int[] batch : batches) {
                if (batch[1] == mbPerContainer) {
                    batch[0] = boundedCount((long) batch[0] + itemCount);
                    return;
                }
            }
            batches.add(new int[] { itemCount, mbPerContainer });
        }

        void addAll(@NotNull FluidPool other) {
            for (int[] batch : other.batches) {
                add(batch[0], batch[1]);
            }
        }

        Deduction deduct(int slotsInGrid, int timesToCraft, int doseMb) {
            Deduction result = new Deduction();
            if (slotsInGrid <= 0 || timesToCraft <= 0) return result;
            int round = 0;
            while (round < timesToCraft) {
                batches.removeIf(b -> b[0] <= 0 || b[1] <= 0);
                batches.sort((a, b) -> Integer.compare(b[1], a[1]));
                long qualifying = 0;
                for (int[] batch : batches) {
                    if (batch[1] < doseMb) break;
                    qualifying += batch[0];
                }
                if (qualifying == 0) {
                    int remainingRounds = timesToCraft - round;
                    addDeficit(result, slotsInGrid, remainingRounds);
                    break;
                }
                int[] top = batches.get(0);
                if (top[0] >= slotsInGrid) {
                    int bulkRounds = Math.min(timesToCraft - round, top[0] / slotsInGrid);
                    top[0] -= bulkRounds * slotsInGrid;
                    if (top[1] - doseMb > 0) {
                        add(bulkRounds * slotsInGrid, top[1] - doseMb);
                    }
                    round += bulkRounds;
                    continue;
                }
                int needed = slotsInGrid;
                List<int[]> remainders = null;
                for (int[] batch : batches) {
                    if (needed <= 0 || batch[1] < doseMb) break;
                    int take = Math.min(needed, batch[0]);
                    if (take <= 0) continue;
                    batch[0] -= take;
                    needed -= take;
                    int remMb = batch[1] - doseMb;
                    if (remMb > 0) {
                        if (remainders == null) remainders = new ArrayList<>(2);
                        remainders.add(new int[] { take, remMb });
                    }
                }
                if (remainders != null) {
                    for (int[] rem : remainders) {
                        add(rem[0], rem[1]);
                    }
                }
                if (needed > 0) {
                    addDeficit(result, needed, 1);
                }
                round++;
            }
            return result;
        }

        private static void addDeficit(Deduction result, int slotsMissing, int rounds) {
            result.deficitDoses = boundedCount((long) result.deficitDoses + (long) slotsMissing * rounds);
            result.maxMissingInRound = Math.max(result.maxMissingInRound, slotsMissing);
            if (result.missingRounds == null) {
                result.missingRounds = new IntArrayList(4);
            }
            result.missingRounds.add(slotsMissing);
            result.missingRounds.add(rounds);
        }
    }
}
