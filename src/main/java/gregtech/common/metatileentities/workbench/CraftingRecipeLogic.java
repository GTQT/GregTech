package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.mui.sync.RecipeSyncHandler;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.ConfigHolder;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.crafting.ShapedOreEnergyTransferRecipe;
import gregtech.common.mui.widget.workbench.CraftingInputSlot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.network.NetworkUtils;
import it.unimi.dsi.fastutil.ints.Int2BooleanArrayMap;
import it.unimi.dsi.fastutil.ints.Int2BooleanMap;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.transfer.RecipeTransferErrorInternal;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.function.Predicate;

public class CraftingRecipeLogic extends RecipeSyncHandler {

    // client only
    public static final int UPDATE_INGREDIENTS = 1;
    public static final int RESET_INGREDIENTS = 2;
    public static final int SYNC_STACK = 3;

    // server only
    public static final int UPDATE_MATRIX = 0;

    private final World world;
    private final ItemStackHashStrategy strategy = CraftingChainSolver.ITEM_STRATEGY;
    /**
     * Used to lookup a list of slots for a given stack filled by {@link CraftingRecipeLogic#refreshStackMap()}
     **/
    private final Map<ItemStack, IntSet> stackLookupMap = new Object2ObjectOpenCustomHashMap<>(this.strategy);
    private final Int2IntMap compactedIndexes = new Int2IntArrayMap(9);
    private final Int2IntMap slotMap = new Int2IntArrayMap();
    private final Int2ObjectMap<Object2BooleanMap<ItemStack>> replaceAttemptMap = new Int2ObjectArrayMap<>();
    private final InventoryCrafting craftingMatrix;
    private final IInventory craftingResultInventory = new InventoryCraftResult();
    private final CachedRecipeData cachedRecipeData;
    private final CraftingInputSlot[] inputSlots = new CraftingInputSlot[9];
    private IItemHandlerModifiable availableHandlers;

    // ==================== 库存快照（增量变化检测） ====================
    /** 上一次的库存快照，用于增量比较判断库存是否变化 */
    private ItemStack[] lastSnapshot = new ItemStack[0];
    /** 标记快照是否已被外部操作（如库存结构变化）强制失效 */
    private boolean snapshotDirty = true;
    /** 配方记忆引用，用于在合成网格填充时自动记忆配方 */
    private CraftingRecipeMemory recipeMemory;
    /** 合成链执行中临时禁止自动记忆 */
    private boolean suppressAutoMemorize = false;

    public CraftingRecipeLogic(World world, IItemHandlerModifiable handlers, IItemHandlerModifiable craftingMatrix) {
        this.world = world;
        this.availableHandlers = handlers;
        this.craftingMatrix = wrapHandler(craftingMatrix);
        this.cachedRecipeData = new CachedRecipeData();
    }

    public static InventoryCrafting wrapHandler(IItemHandlerModifiable handler) {
        return new InventoryCrafting(new DummyContainer(), 3, 3) {

            @Override
            public ItemStack getStackInRowAndColumn(int row, int column) {
                int index = row + (3 * column);
                return handler.getStackInSlot(index);
            }

            @Override
            public ItemStack getStackInSlot(int index) {
                return handler.getStackInSlot(index);
            }

            @Override
            public void setInventorySlotContents(int index, ItemStack stack) {
                handler.setStackInSlot(index, GTUtility.copy(1, stack));
            }
        };
    }

    public IInventory getCraftingResultInventory() {
        return craftingResultInventory;
    }

    public InventoryCrafting getCraftingMatrix() {
        return this.craftingMatrix;
    }

    public IItemHandlerModifiable getAvailableHandlers() {
        return this.availableHandlers;
    }

    /**
     * 利用 stackLookupMap 索引快速统计库存中指定物品的总数量。 时间复杂度 O(匹配的 slot 数) 而非 O(全部 slot 数)。
     */
    public int countItemInInventory(ItemStack target) {
        if (target.isEmpty()) return 0;
        IntSet slots = stackLookupMap.get(target);
        if (slots == null) return 0;
        int count = 0;
        for (int slot : slots) {
            ItemStack stack = availableHandlers.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public void setRecipeMemory(CraftingRecipeMemory memory) {
        this.recipeMemory = memory;
    }

    public void updateSlotMap(int offset, int slot) {
        slotMap.put(offset + slot, slotMap.size());
    }

    public void clearSlotMap() {
        slotMap.clear();
    }

    public void updateInventory(IItemHandlerModifiable handler) {
        this.availableHandlers = handler;
        // 库存结构变化时清空替代品缓存并强制快照失效
        this.replaceAttemptMap.clear();
        this.snapshotDirty = true;
    }

    public void clearCraftingGrid() {
        fillCraftingGrid(Collections.emptyMap());
    }

    public void fillCraftingGrid(Map<Integer, ItemStack> ingredients) {
        for (int i = 0; i < craftingMatrix.getSizeInventory(); i++) {
            craftingMatrix.setInventorySlotContents(i, ingredients.getOrDefault(i, ItemStack.EMPTY));
        }
        syncMatrix();
        updateCurrentRecipe();
    }

    public void setInputSlot(CraftingInputSlot slot, int index) {
        this.inputSlots[index] = slot;
    }

    public boolean performRecipe() {
        return !performRecipeWithResult(null).isEmpty();
    }

    public @NotNull ItemStack performRecipeWithResult(@Nullable Predicate<ItemStack> resultAcceptance) {
        if (!isRecipeValid()) return ItemStack.EMPTY;
        // Chain crafting temporarily swaps the crafting matrix, so recompute inputs right before consuming.
        snapshotDirty = true;
        updateInputSlots();
        return attemptMatchRecipe() ? consumeRecipeItemsWithResult(resultAcceptance) : ItemStack.EMPTY;
    }

    /**
     * 执行合成链中的一个步骤：临时将指定配方加载到合成网格中，执行合成， 产物放入库存，然后恢复原来的合成网格内容。
     *
     * @param step 合成链步骤
     * @return 是否成功
     */
    public boolean executeChainStep(CraftingChainSolver.ChainStep step) {
        // 保存当前合成网格
        ItemStack[] savedGrid = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            savedGrid[i] = craftingMatrix.getStackInSlot(i).copy();
        }

        boolean success = false;
        try {
            // 合成链执行中禁止自动记忆，避免临时网格内容污染记忆列表
            suppressAutoMemorize = true;

            // 加载子配方到合成网格
            for (int i = 0; i < 9; i++) {
                craftingMatrix.setInventorySlotContents(i, step.recipe.getCraftingMatrixSlot(i).copy());
            }
            updateCurrentRecipe();

            if (!isRecipeValid()) return false;

            // 强制刷新 stackLookupMap 与槽位原料状态
            snapshotDirty = true;
            updateInputSlots();

            ItemStack actualResult = consumeRecipeItemsWithResult(
                    res -> GTTransferUtils.insertItem(availableHandlers, res.copy(), true).isEmpty());
            if (actualResult.isEmpty()) return false;

            ItemStack remainder = GTTransferUtils.insertItem(availableHandlers, actualResult.copy(), false);
            if (!remainder.isEmpty()) {
                giveOrDropToPlayer(currentCraftingPlayer(), remainder);
            }
            success = true;
        } finally {
            // 恢复原来的合成网格
            for (int i = 0; i < 9; i++) {
                craftingMatrix.setInventorySlotContents(i, savedGrid[i]);
            }
            suppressAutoMemorize = false;
            updateCurrentRecipe();
            // 恢复后强制刷新
            snapshotDirty = true;
        }

        return success;
    }

    public boolean isRecipeValid() {
        return cachedRecipeData.getRecipe() != null && cachedRecipeData.matches(craftingMatrix, this.world);
    }

    /**
     * Attempts to match the crafting matrix against all connected inventories
     *
     * @return true if all items matched
     */
    public boolean attemptMatchRecipe() {
        for (CraftingInputSlot slot : this.inputSlots) {
            if (slot != null && !slot.hasIngredients) {
                return false;
            }
        }
        return true;
    }

    protected boolean consumeRecipeItems() {
        return !consumeRecipeItemsWithResult(null).isEmpty();
    }

    protected @NotNull ItemStack consumeRecipeItemsWithResult(@Nullable Predicate<ItemStack> resultAcceptance) {
        IRecipe recipe = getCachedRecipe();
        if (recipe == null) return ItemStack.EMPTY;
        refreshStackMap();

        int[] chosenSlots = new int[9];
        Arrays.fill(chosenSlots, -1);
        InventoryCrafting realMatrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        EntityPlayer player = currentCraftingPlayer();
        TransactionalItemStorage storage = TransactionalItemStorage.of(availableHandlers);

        ItemStack actualResult;
        try (Transaction tx = Transaction.openOuter()) {
            if (!simulateRecipePlan(storage, tx, recipe, realMatrix, chosenSlots, null) ||
                    !hasAnyChosenSlot(chosenSlots) || !recipe.matches(realMatrix, this.world)) {
                return ItemStack.EMPTY;
            }

            actualResult = recipe.getCraftingResult(realMatrix);
            if (actualResult.isEmpty() || (resultAcceptance != null && !resultAcceptance.test(actualResult))) {
                return ItemStack.EMPTY;
            }

            if (!tx.tryCommit()) {
                for (ItemStack overflow : storage.drainRollbackOverflow()) {
                    ItemStack rem = GTTransferUtils.insertItem(availableHandlers, overflow, false);
                    if (!rem.isEmpty()) {
                        giveOrDropToPlayer(player, rem);
                    }
                }
                snapshotDirty = true;
                return ItemStack.EMPTY;
            }
        }

        NonNullList<ItemStack> remainingItems = recipe.getRemainingItems(realMatrix);
        for (int i = 0; i < Math.min(9, remainingItems.size()); i++) {
            ItemStack leftover = remainingItems.get(i);
            if (leftover.isEmpty()) continue;
            leftover = leftover.copy();
            if (chosenSlots[i] >= 0) leftover = availableHandlers.insertItem(chosenSlots[i], leftover, false);
            if (!leftover.isEmpty()) leftover = GTTransferUtils.insertItem(availableHandlers, leftover, false);
            if (!leftover.isEmpty()) giveOrDropToPlayer(player, leftover);
        }

        snapshotDirty = true;
        return actualResult;
    }

    private static boolean hasAnyChosenSlot(int[] chosenSlots) {
        for (int slot : chosenSlots) {
            if (slot >= 0) return true;
        }
        return false;
    }

    /**
     * 在事务性存储 {@link TransactionalItemStorage} 上逐格扣除原料，统一 GUI 预览模拟与实际合成扣料规划。
     */
    private boolean simulateRecipePlan(@NotNull TransactionalItemStorage storage,
                                       @NotNull TransactionContext tx,
                                       @NotNull IRecipe recipe,
                                       @Nullable InventoryCrafting outRealMatrix,
                                       @Nullable int[] outChosenSlots,
                                       @Nullable Int2BooleanMap outSlotChanges) {
        compactedIndexes.clear();
        EntityPlayer player = currentCraftingPlayer();
        int[] slotChoice = outChosenSlots != null ? outChosenSlots : new int[9];
        int next = 0;
        boolean allMatched = true;

        for (int i = 0; i < 9; i++) {
            CraftingInputSlot inputSlot = this.inputSlots[i];
            ItemStack matrixStack = craftingMatrix.getStackInSlot(i);
            if (matrixStack.isEmpty()) {
                if (outSlotChanges != null && inputSlot != null && !inputSlot.hasIngredients) {
                    inputSlot.hasIngredients = true;
                    outSlotChanges.put(i, true);
                }
                continue;
            }

            compactedIndexes.put(i, next++);
            ItemStack chosen = pickFromStorage(storage, tx, recipe, i, matrixStack, player, slotChoice, true);
            if (chosen.isEmpty()) {
                ItemStack substitute = findSubstitute(i, matrixStack, storage, tx, player);
                if (!substitute.isEmpty()) {
                    chosen = pickFromStorage(storage, tx, recipe, i, substitute, player, slotChoice, true);
                }
            }

            boolean matched = !chosen.isEmpty();
            if (!matched) {
                allMatched = false;
            }
            if (outSlotChanges != null && inputSlot != null) {
                boolean had = inputSlot.hasIngredients;
                inputSlot.hasIngredients = matched;
                if (had != matched) {
                    outSlotChanges.put(i, matched);
                }
            }
            if (matched) {
                if (outRealMatrix != null) {
                    outRealMatrix.setInventorySlotContents(i, chosen);
                }
            } else if (outSlotChanges == null) {
                return false;
            }
        }
        return allMatched;
    }

    private @NotNull ItemStack pickFromStorage(@NotNull TransactionalItemStorage storage,
                                               @NotNull TransactionContext tx,
                                               @NotNull IRecipe recipe,
                                               int craftingIndex, @NotNull ItemStack target,
                                               @Nullable EntityPlayer player, @Nullable int[] chosenSlots,
                                               boolean deduct) {
        IntSet candidateSlots = stackLookupMap.get(target);
        if (candidateSlots == null || candidateSlots.isEmpty()) return ItemStack.EMPTY;
        for (int pass = 0; pass < 2; pass++) {
            boolean requireExactTag = (pass == 0);
            for (int invSlot : candidateSlots) {
                try (Transaction probe = tx.openNested()) {
                    ItemStack extracted = storage.extract(invSlot, 1, probe);
                    if (extracted.isEmpty()) continue;
                    if (requireExactTag && !ItemStack.areItemStackTagsEqual(extracted, target)) continue;
                    boolean isToolbelt = extracted.getItem() instanceof ItemGTToolbelt;
                    if (isToolbelt) {
                        if (deduct && player instanceof EntityPlayerMP mp && slotMap.containsKey(invSlot)) {
                            ItemGTToolbelt.setCraftingSlot(slotMap.get(invSlot), mp);
                        } else {
                            ItemGTToolbelt.setCraftingSlot(-1, null);
                        }
                    }
                    boolean valid;
                    try {
                        valid = isCandidateValid(recipe, craftingIndex, extracted, 1);
                    } finally {
                        if (isToolbelt) {
                            ItemGTToolbelt.setCraftingSlot(-1, null);
                        }
                    }
                    if (!valid) continue;
                    if (deduct) {
                        probe.commit();
                        if (chosenSlots != null) chosenSlots[craftingIndex] = invSlot;
                    }
                    return extracted;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private boolean isCandidateValid(@NotNull IRecipe recipe, int craftingIndex, @NotNull ItemStack candidate,
                                     int uses) {
        if (candidate.isEmpty()) return false;
        if (recipe instanceof IShapedRecipe && compactedIndexes.containsKey(craftingIndex)) {
            if (!cachedRecipeData.canIngredientApply(compactedIndexes.get(craftingIndex), candidate)) return false;
        } else if (recipe.getIngredients().stream().noneMatch(ing -> ing != Ingredient.EMPTY && ing.apply(candidate))) {
            return false;
        }
        if (recipe instanceof FluidReplaceRecipe) {
            IFluidHandlerItem cap = candidate.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            FluidStack fluid = cap != null ? cap.drain(Integer.MAX_VALUE, false) : null;
            if (fluid != null && fluid.amount != 1000) return false;
        }
        return !(candidate.getItem().hasContainerItem(candidate) && candidate.getItem() instanceof IGTTool) ||
                hasSufficientToolDurability(candidate, uses);
    }

    static boolean hasSufficientToolDurability(@NotNull ItemStack stack, int craftUses) {
        if (craftUses <= 0 || !(stack.getItem() instanceof IGTTool tool)) return true;
        if (stack.getItem() instanceof ItemGTToolbelt toolbelt) {
            ItemStack selected = toolbelt.getSelectedTool(stack);
            return selected.isEmpty() || !(selected.getItem() instanceof IGTTool) ||
                    hasSufficientToolDurability(selected, craftUses);
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.getBoolean(ToolHelper.UNBREAKABLE_KEY)) return true;
        int damagePerCraft = tool.getToolStats().getToolDamagePerCraft(stack);
        if (damagePerCraft <= 0) return true;
        long totalDamageNeeded = (long) damagePerCraft * craftUses;
        if (tool.isElectric()) {
            IElectricItem electricItem = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            if (electricItem != null &&
                    electricItem.getCharge() >= totalDamageNeeded * ConfigHolder.machines.energyUsageMultiplier) {
                return true;
            }
        }
        return (long) stack.getMaxDamage() - stack.getItemDamage() + 1L >= totalDamageNeeded;
    }

    @Nullable
    private EntityPlayer currentCraftingPlayer() {
        EntityPlayer hookPlayer = ForgeHooks.getCraftingPlayer();
        if (hookPlayer != null) return hookPlayer;
        return isValid() && getSyncManager() != null ? getSyncManager().getPlayer() : null;
    }

    public static void giveOrDropToPlayer(@Nullable EntityPlayer player, @NotNull ItemStack stack) {
        if (player == null || stack.isEmpty()) return;
        ItemStack toGive = stack.copy();
        if (!player.inventory.addItemStackToInventory(toGive) && !toGive.isEmpty()) {
            player.dropItem(toGive, false);
        }
    }

    /**
     * <p>
     * Searches through all connected inventories for a replacement stack that can be used in the recipe
     * </p>
     *
     * @param craftingIndex Index of the current crafting slot
     * @param stack         The stack to find a substitute for
     * @return a valid replacement stack, or {@link ItemStack#EMPTY} if no valid replacements exist
     */
    public ItemStack findSubstitute(int craftingIndex, ItemStack stack) {
        return findSubstitute(craftingIndex, stack, null, null, currentCraftingPlayer());
    }

    private ItemStack findSubstitute(int craftingIndex, ItemStack stack,
                                     @Nullable TransactionalItemStorage storage,
                                     @Nullable TransactionContext tx,
                                     @Nullable EntityPlayer player) {
        Object2BooleanMap<ItemStack> map = replaceAttemptMap.computeIfAbsent(craftingIndex,
                (m) -> new Object2BooleanOpenCustomHashMap<>(ItemStackHashStrategy.comparingAllButCount()));

        ItemStack substitute = ItemStack.EMPTY;

        var recipe = getCachedRecipe();
        if (recipe == null) return ItemStack.EMPTY;
        int index = compactedIndexes.get(craftingIndex);

        // 遍历 stackLookupMap 的物品类型集合而非所有库存槽位，减少重复检查
        for (var entry : stackLookupMap.entrySet()) {
            var itemStack = entry.getKey();
            if (itemStack.isEmpty() || this.strategy.equals(itemStack, stack)) continue;

            ItemStack candidate = (storage != null && tx != null) ?
                    pickFromStorage(storage, tx, recipe, craftingIndex, itemStack, player, null, false) : itemStack;
            if (candidate.isEmpty()) continue;

            boolean matchedPreviously = false;
            if (map.containsKey(candidate)) {
                if (map.getBoolean(candidate)) {
                    matchedPreviously = true;
                } else {
                    // 已确认不匹配，跳过
                    continue;
                }
            }

            if (!matchedPreviously) {
                boolean matched = false;
                if (!(recipe instanceof IShapedRecipe)) {
                    for (Ingredient ing : recipe.getIngredients()) {
                        if (ing.apply(candidate)) {
                            matched = true;
                            break;
                        }
                    }
                } else {
                    matched = cachedRecipeData.canIngredientApply(index, candidate);
                }
                if (!matched) {
                    map.put(GTUtility.copy(1, candidate), false);
                    continue;
                }
            }

            ItemStack previousResult = recipe.getCraftingResult(craftingMatrix);

            craftingMatrix.setInventorySlotContents(craftingIndex, candidate);
            var newResult = recipe.getCraftingResult(craftingMatrix);
            if ((cachedRecipeData.matches(craftingMatrix, world) &&
                    ItemStack.areItemStacksEqual(newResult, previousResult)) ||
                    recipe instanceof ShapedOreEnergyTransferRecipe) {
                craftingMatrix.setInventorySlotContents(craftingIndex, stack);
                map.put(GTUtility.copy(1, candidate), true);
                substitute = candidate;
                break;
            }
            map.put(GTUtility.copy(1, candidate), false);
            craftingMatrix.setInventorySlotContents(craftingIndex, stack);
        }
        return substitute;
    }

    public void updateCurrentRecipe() {
        // Fast-path: avoid global recipe scan when the 3x3 matrix is empty.
        if (isCraftingMatrixEmpty()) {
            if (this.cachedRecipeData.getRecipe() != null ||
                    !this.craftingResultInventory.getStackInSlot(0).isEmpty()) {
                this.craftingResultInventory.setInventorySlotContents(0, ItemStack.EMPTY);
                this.cachedRecipeData.setRecipe(null);
                this.replaceAttemptMap.clear();
            }
            return;
        }

        if (!cachedRecipeData.matches(craftingMatrix, world)) {
            IRecipe newRecipe = CraftingManager.findMatchingRecipe(craftingMatrix, world);
            ItemStack resultStack = ItemStack.EMPTY;
            if (newRecipe != null) {
                resultStack = newRecipe.getCraftingResult(craftingMatrix);
            }
            this.craftingResultInventory.setInventorySlotContents(0, resultStack);
            this.cachedRecipeData.setRecipe(newRecipe);
            // 配方变化时清空替代品缓存，防止内存泄漏和缓存过期
            this.replaceAttemptMap.clear();
            // 合成网格填充时自动记忆配方（无需等到合成成功）
            if (recipeMemory != null && !resultStack.isEmpty() && !suppressAutoMemorize && isValid()) {
                recipeMemory.notifyRecipePerformed(craftingMatrix, resultStack);
            }
        }
    }

    private boolean isCraftingMatrixEmpty() {
        for (int i = 0; i < craftingMatrix.getSizeInventory(); i++) {
            if (!craftingMatrix.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public IRecipe getCachedRecipe() {
        return this.cachedRecipeData.getRecipe();
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        var recipe = getCachedRecipe();
        if (recipe == null) {
            var prevRecipe = cachedRecipeData.getPreviousRecipe();
            if (prevRecipe == null) return;
            cachedRecipeData.setRecipe(null);
            for (CraftingInputSlot inputSlot : this.inputSlots) {
                inputSlot.hasIngredients = true;
            }
            syncToClient(RESET_INGREDIENTS);
            return;
        }

        Int2BooleanMap map = updateInputSlots();

        // only sync when something has changed
        if (!map.isEmpty()) {
            syncToClient(UPDATE_INGREDIENTS, buffer -> {
                buffer.writeByte(map.size());
                for (var set : map.entrySet()) {
                    buffer.writeByte(set.getKey());
                    buffer.writeBoolean(set.getValue());
                }
            });
        }
    }

    /**
     * Updates each input slot for if a valid item exists for that slot
     *
     * @return a map of slots that has changed since last time, if any
     */
    private Int2BooleanMap updateInputSlots() {
        refreshStackMap();
        Int2BooleanMap map = new Int2BooleanArrayMap();
        IRecipe recipe = getCachedRecipe();
        if (recipe == null) return map;
        TransactionalItemStorage storage = TransactionalItemStorage.of(availableHandlers);
        try (Transaction tx = Transaction.openOuter()) {
            simulateRecipePlan(storage, tx, recipe, null, null, map);
        }
        return map;
    }

    /**
     * Searches available handlers and adds the stack and slots the stack lookup map. 使用增量变化检测：通过快照比较判断库存是否变化，未变化时跳过重建。
     */
    public void refreshStackMap() {
        int slots = this.availableHandlers.getSlots();

        // 检查库存是否发生了变化
        boolean changed = snapshotDirty;
        if (!changed) {
            if (lastSnapshot.length != slots) {
                changed = true;
            } else {
                for (int i = 0; i < slots; i++) {
                    ItemStack current = this.availableHandlers.getStackInSlot(i);
                    ItemStack last = lastSnapshot[i];
                    // 快速路径：两者都为空时跳过昂贵的 areItemStacksEqual 比较
                    if (current.isEmpty() && last.isEmpty()) continue;
                    if (!ItemStack.areItemStacksEqual(current, last)) {
                        changed = true;
                        break;
                    }
                }
            }
        }

        if (!changed) return;

        // 库存发生了变化，更新快照并重建 stackLookupMap
        snapshotDirty = false;
        if (lastSnapshot.length != slots) {
            lastSnapshot = new ItemStack[slots];
        }

        stackLookupMap.clear();
        for (int i = 0; i < slots; i++) {
            var curStack = this.availableHandlers.getStackInSlot(i);
            lastSnapshot[i] = curStack.isEmpty() ? ItemStack.EMPTY : curStack.copy();
            if (curStack.isEmpty()) continue;

            IntSet slotSet;
            if (stackLookupMap.containsKey(curStack)) {
                slotSet = stackLookupMap.get(curStack);
            } else {
                stackLookupMap.put(GTUtility.copy(1, curStack), slotSet = new IntArraySet());
            }
            slotSet.add(i);
        }
    }

    public void writeMatrix(PacketBuffer buffer) {
        buffer.writeVarInt(craftingMatrix.getSizeInventory());
        for (int i = 0; i < craftingMatrix.getSizeInventory(); i++) {
            NetworkUtils.writeItemStack(buffer, craftingMatrix.getStackInSlot(i));
        }
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) {
        if (id == UPDATE_INGREDIENTS) {
            int size = buf.readByte();
            for (int i = 0; i < size; i++) {
                this.inputSlots[buf.readByte()].hasIngredients = buf.readBoolean();
            }
        } else if (id == SYNC_STACK) {
            getSyncManager().setCursorItem(NetworkUtils.readItemStack(buf));
        } else if (id == RESET_INGREDIENTS) {
            for (CraftingInputSlot inputSlot : this.inputSlots) {
                inputSlot.hasIngredients = true;
            }
        }
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (id == UPDATE_MATRIX) {
            int size = buf.readVarInt();
            for (int i = 0; i < size; i++) {
                this.craftingMatrix.setInventorySlotContents(i, NetworkUtils.readItemStack(buf));
            }
            this.updateCurrentRecipe();
        }
    }

    public void syncMatrix() {
        if (getSyncManager().isClient())
            syncToServer(UPDATE_MATRIX, this::writeMatrix);
    }

    // TODO: extract my recipe transfer into a dedicated branch and improve it.
    @Override
    public IRecipeTransferError receiveRecipe(@NotNull IRecipeLayout recipeLayout, boolean maxTransfer,
                                              boolean simulate) {
        if (!recipeLayout.getRecipeCategory().getUid().equals("minecraft.crafting")) {
            return RecipeTransferErrorInternal.INSTANCE;
        }

        if (simulate) {
            // todo highlighting in JEI?
            return null;
        }

        var matrix = extractMatrix(recipeLayout.getItemStacks());
        fillCraftingGrid(matrix);
        // 内嵌子面板（覆盖板）没有页签控制器，这里不能强转
        if (getSyncManager().getSyncHandler("page_controller:0") instanceof PagedWidgetSyncHandler pageController) {
            pageController.setPage(0);
        }
        return null;
    }

    private Int2ObjectMap<ItemStack> extractMatrix(IGuiItemStackGroup stackGroup) {
        var ingredients = stackGroup.getGuiIngredients();
        Int2ObjectMap<ItemStack> matrix = new Int2ObjectArrayMap<>(9);
        for (var slot : ingredients.keySet()) {
            if (slot != 0) {
                var ing = ingredients.get(slot).getDisplayedIngredient();
                if (ing == null) continue;
                matrix.put(slot - 1, ingredients.get(slot).getDisplayedIngredient());
            }
        }
        return matrix;
    }
}
