package gregtech.common.metatileentities.workbench;

import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.items.toolitem.ToolHelper.CraftingPreview;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.mui.sync.RecipeSyncHandler;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.SnapshotParticipant;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.ConfigHolder;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.crafting.GTFluidCraftingIngredient;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.ShapedOreEnergyTransferRecipe;
import gregtech.common.metatileentities.storage.QuantumWorkbenchInventory;
import gregtech.common.mui.widget.workbench.CraftingInputSlot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.stats.StatList;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.RecipeMatcher;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.wrapper.RangedWrapper;
import net.minecraftforge.oredict.OreIngredient;
import net.minecraftforge.oredict.ShapedOreRecipe;

import com.cleanroommc.modularui.network.NetworkUtils;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

public class CraftingRecipeLogic extends RecipeSyncHandler {

    // client only
    public static final int UPDATE_INGREDIENTS = 1;
    public static final int RESET_INGREDIENTS = 2;
    public static final int SYNC_STACK = 3;

    // server only
    public static final int UPDATE_MATRIX = 0;
    public static final int MAX_SHIFT_CRAFT = 64;

    @FunctionalInterface
    public interface CraftAcceptance {

        boolean canAccept(@NotNull TransactionalItemStorage storage,
                          @NotNull TransactionContext tx,
                          @NotNull ItemStack craftedResult,
                          @NotNull List<ItemStack> remainingOverflow);
    }

    @FunctionalInterface
    private interface CraftPlacement {

        @Nullable List<ItemStack> stage(TransactionalItemStorage storage, TransactionContext tx,
                                        InventoryCrafting realMatrix, ItemStack result,
                                        int[] chosenSlots, NonNullList<ItemStack> remainingItems);
    }

    public static final class ShiftTransferSlot {

        private final IItemHandler handler;
        private final int slotIndex;
        private final int slotStackLimit;
        private final ToIntFunction<ItemStack> itemStackLimit;
        private final Predicate<ItemStack> validator;
        private final Consumer<ItemStack> slotWriter;
        private final boolean unconditionalValidator;

        public ShiftTransferSlot(@NotNull IItemHandler handler,
                                 int slotIndex,
                                 int slotStackLimit,
                                 @NotNull Predicate<ItemStack> validator,
                                 @NotNull Consumer<ItemStack> slotWriter) {
            this(handler, slotIndex, slotStackLimit, stack -> slotStackLimit, validator, slotWriter, false);
        }

        public ShiftTransferSlot(@NotNull IItemHandler handler,
                                 int slotIndex,
                                 int slotStackLimit,
                                 @NotNull ToIntFunction<ItemStack> itemStackLimit,
                                 @NotNull Predicate<ItemStack> validator,
                                 @NotNull Consumer<ItemStack> slotWriter) {
            this(handler, slotIndex, slotStackLimit, itemStackLimit, validator, slotWriter, false);
        }

        public ShiftTransferSlot(@NotNull IItemHandler handler,
                                 int slotIndex,
                                 int slotStackLimit,
                                 @NotNull ToIntFunction<ItemStack> itemStackLimit,
                                 @NotNull Predicate<ItemStack> validator,
                                 @NotNull Consumer<ItemStack> slotWriter,
                                 boolean unconditionalValidator) {
            this.handler = handler;
            this.slotIndex = slotIndex;
            this.slotStackLimit = slotStackLimit;
            this.itemStackLimit = itemStackLimit;
            this.validator = validator;
            this.slotWriter = slotWriter;
            this.unconditionalValidator = unconditionalValidator;
        }

        public int getItemStackLimit(@NotNull ItemStack stack) {
            return Math.max(0, this.itemStackLimit.applyAsInt(stack));
        }

        @NotNull
        public static List<ShiftTransferSlot> fromHandler(@NotNull IItemHandlerModifiable handler) {
            int slots = handler.getSlots();
            List<ShiftTransferSlot> list = new ArrayList<>(slots);
            for (int i = 0; i < slots; i++) {
                int idx = i;
                Consumer<ItemStack> writer = ItemHandlerList.isSlotModifiable(handler, idx) ?
                        stack -> handler.setStackInSlot(idx, stack) :
                        stack -> writeNonModifiableShiftSlot(handler, idx, stack);
                list.add(new ShiftTransferSlot(handler, idx, handler.getSlotLimit(idx),
                        stack -> handler.getSlotLimit(idx), stack -> handler.isItemValid(idx, stack), writer, true));
            }
            return list;
        }

        private static void writeNonModifiableShiftSlot(@NotNull IItemHandler handler, int slot,
                                                        @NotNull ItemStack target) {
            if (target.isEmpty()) {
                return;
            }
            ItemStack current = handler.getStackInSlot(slot);
            ItemStack toInsert;
            if (current.isEmpty()) {
                toInsert = target.copy();
            } else if (ItemHandlerHelper.canItemStacksStack(current, target)) {
                int delta = target.getCount() - current.getCount();
                if (delta <= 0) {
                    return;
                }
                toInsert = GTUtility.copy(delta, target);
            } else {
                GTLog.logger.error(
                        "Refused cross-item shift-transfer write on non-modifiable handler {} at slot {}: current={}, target={}",
                        handler.getClass().getName(), slot, current, target);
                return;
            }
            while (!toInsert.isEmpty()) {
                int before = toInsert.getCount();
                toInsert = handler.insertItem(slot, toInsert, false);
                if (toInsert.getCount() >= before) {
                    GTLog.logger.error(
                            "Non-modifiable shift-transfer handler {} at slot {} refused {}x {}",
                            handler.getClass().getName(), slot, toInsert.getCount(), toInsert);
                    break;
                }
            }
        }
    }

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
    // Craft attempts can update hasIngredients between UI ticks. Compare only against the last sent state.
    private int sentMissingSlots;
    private IItemHandlerModifiable availableHandlers;
    private @Nullable TransactionalItemStorage supplyView;

    // ==================== 库存快照（增量变化检测） ====================
    /** 上一次的库存快照，用于增量比较判断库存是否变化 */
    private ItemStack[] lastSnapshot = new ItemStack[0];
    /** 标记快照是否已被外部操作（如库存结构变化）强制失效 */
    private boolean snapshotDirty = true;
    /** 配方记忆引用，用于在合成网格填充时自动记忆配方 */
    private CraftingRecipeMemory recipeMemory;
    /** 合成链执行中临时禁止自动记忆 */
    private boolean suppressAutoMemorize = false;
    /** 当前整轮合成链事务会话（包含前置步骤、最终合成及输出槽位落盘） */
    private @Nullable CraftingRoundSession activeRound;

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
        if (snapshotDirty || activeRound != null) {
            refreshStackMap();
        }
        IntSet slots = stackLookupMap.get(target);
        if (slots == null) return 0;
        var storage = activeRound == null ? supplyView : activeRound.storage;
        if (storage == null) {
            storage = TransactionalItemStorage.of(availableHandlers);
            supplyView = storage;
        }
        int slotsLimit = storage.getSlots();
        int count = 0;
        for (int slot : slots) {
            if (slot >= 0 && slot < slotsLimit) {
                ItemStack stack = storage.getStackInSlot(slot);
                if (!stack.isEmpty() && this.strategy.equals(stack, target) &&
                        (activeRound != null || !availableHandlers.extractItem(slot, 1, true).isEmpty())) {
                    if (stack.getCount() >= Integer.MAX_VALUE - count) return Integer.MAX_VALUE;
                    count += stack.getCount();
                }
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
        this.supplyView = null;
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
        return performRecipeWithResult(resultAcceptance, currentPlayerInventory());
    }

    public @NotNull ItemStack performRecipeWithResult(@Nullable Predicate<ItemStack> resultAcceptance,
                                                      @Nullable IItemHandler overflowInventory) {
        if (!isRecipeValid()) return ItemStack.EMPTY;
        return consumeRecipeItemsWithResult(resultAcceptance, overflowInventory);
    }

    /**
     * 执行合成链中的一个步骤：临时将指定配方加载到合成网格中，执行合成， 产物放入库存，然后恢复原来的合成网格内容。
     *
     * @param step 合成链步骤
     * @return 是否成功
     */
    public boolean executeChainStep(CraftingChainSolver.ChainStep step) {
        return executeChainStep(step, currentPlayerInventory());
    }

    public boolean executeChainStep(CraftingChainSolver.ChainStep step, @Nullable IItemHandler overflowInventory) {
        // 保存当前合成网格
        ItemStack[] savedGrid = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            savedGrid[i] = craftingMatrix.getStackInSlot(i).copy();
        }
        IRecipe savedRecipe = getCachedRecipe();
        boolean previousSuppress = this.suppressAutoMemorize;

        boolean success = false;
        try {
            // 合成链执行中禁止自动记忆，避免临时网格内容污染记忆列表
            suppressAutoMemorize = true;

            // 加载子配方到合成网格
            for (int i = 0; i < 9; i++) {
                craftingMatrix.setInventorySlotContents(i, step.recipe.getCraftingMatrixSlot(i).copy());
            }
            if (step.matchedRecipe != null && step.matchedRecipe.matches(craftingMatrix, world)) {
                this.craftingResultInventory.setInventorySlotContents(0,
                        step.matchedRecipe.getCraftingResult(craftingMatrix));
                this.cachedRecipeData.setRecipe(step.matchedRecipe);
                this.replaceAttemptMap.clear();
            } else {
                updateCurrentRecipe();
            }

            if (!isRecipeValid()) return false;

            ItemStack actualResult = consumeChainRecipe(overflowInventory);
            if (actualResult.isEmpty()) return false;
            success = true;
        } finally {
            try {
                // 恢复原来的合成网格
                for (int i = 0; i < 9; i++) {
                    craftingMatrix.setInventorySlotContents(i, savedGrid[i]);
                }
                if (savedRecipe != null && savedRecipe.matches(craftingMatrix, world)) {
                    this.craftingResultInventory.setInventorySlotContents(0,
                            savedRecipe.getCraftingResult(craftingMatrix));
                    this.cachedRecipeData.setRecipe(savedRecipe);
                    this.replaceAttemptMap.clear();
                } else {
                    updateCurrentRecipe();
                }
            } finally {
                suppressAutoMemorize = previousSuppress;
                // 恢复后强制刷新
                snapshotDirty = true;
            }
        }

        return success;
    }

    private boolean executeChainStepsInRound(@NotNull List<CraftingChainSolver.ChainStep> chainSteps,
                                             @Nullable IItemHandler overflowInventory, boolean allowStockFallback) {
        for (var step : chainSteps) {
            for (int t = 0; t < step.count; t++) {
                if (executeChainStep(step, overflowInventory)) continue;
                // The target is validated separately. Only a failed composite can strand its prerequisites.
                if (!allowStockFallback || step.hasDependencies) return false;
                break;
            }
        }
        return true;
    }

    public @NotNull ItemStack executeChainCraftRound(@NotNull List<CraftingChainSolver.ChainStep> chainSteps,
                                                     @Nullable IItemHandler overflowInventory,
                                                     @Nullable Predicate<ItemStack> resultAcceptance) {
        IItemHandler overflow = overflowInventory != null ? overflowInventory : currentPlayerInventory();
        return executeRound(chainSteps, overflow, () -> performRecipeWithResult(resultAcceptance, overflow));
    }

    public @NotNull ItemStack executeShiftChainRound(@NotNull List<CraftingChainSolver.ChainStep> chainSteps,
                                                     @NotNull List<ShiftTransferSlot> shiftSlots,
                                                     @Nullable IItemHandler overflowInventory,
                                                     @Nullable Predicate<ItemStack> batchLimitCheck) {
        IItemHandler overflow = overflowInventory != null ? overflowInventory : currentPlayerInventory();
        return executeRound(chainSteps, overflow, () -> performShiftCraftStep(shiftSlots, overflow, batchLimitCheck));
    }

    private @NotNull ItemStack executeRound(List<CraftingChainSolver.ChainStep> chainSteps,
                                            @Nullable IItemHandler overflow, Supplier<ItemStack> craftTarget) {
        ItemStack result = tryRound(chainSteps, overflow, craftTarget, true);
        if (result != null) return result;

        result = CraftingChainAlternatives.tryReduced(chainSteps, craftingMatrix,
                steps -> tryRound(steps, overflow, craftTarget, false));
        if (result != null) return result;
        refreshStackMap();
        return canCraftDirectlyInstead() ? craftTarget.get() : ItemStack.EMPTY;
    }

    private @Nullable ItemStack tryRound(List<CraftingChainSolver.ChainStep> chainSteps,
                                        @Nullable IItemHandler overflow, Supplier<ItemStack> craftTarget,
                                        boolean allowStockFallback) {
        EntityPlayer player = currentCraftingPlayer();
        try (CraftingRoundSession session = new CraftingRoundSession()) {
            this.activeRound = session;
            try {
                if (executeChainStepsInRound(chainSteps, overflow, allowStockFallback)) {
                    session.inputsMissing = false;
                    ItemStack crafted = craftTarget.get();
                    if (!crafted.isEmpty()) return session.tryCommit(overflow, player) ? crafted : ItemStack.EMPTY;
                    if (chainSteps.isEmpty() || !(session.inputsMissing || session.placementBlocked)) {
                        return ItemStack.EMPTY;
                    }
                }
            } finally {
                this.activeRound = null;
                this.snapshotDirty = true;
            }
        }
        return null;
    }

    public int performShiftCraftChainBatch(
            @NotNull List<CraftingChainSolver.ChainStep> firstRoundSteps,
            @NotNull List<ShiftTransferSlot> shiftSlots,
            @Nullable IItemHandler overflowInventory,
            @Nullable Supplier<@Nullable List<CraftingChainSolver.ChainStep>> nextRoundStepsSupplier,
            @Nullable Consumer<ItemStack> onCrafted) {
        int totalCrafted = 0;
        int maxOutputAmount = -1;
        for (int round = 0; round < MAX_SHIFT_CRAFT; round++) {
            List<CraftingChainSolver.ChainStep> roundSteps;
            if (round == 0) {
                roundSteps = firstRoundSteps;
            } else {
                if (maxOutputAmount >= 0) {
                    ItemStack preview = this.craftingResultInventory.getStackInSlot(0);
                    if (!preview.isEmpty() && totalCrafted + preview.getCount() > maxOutputAmount) {
                        break;
                    }
                }
                if (nextRoundStepsSupplier == null) {
                    roundSteps = Collections.emptyList();
                } else {
                    roundSteps = nextRoundStepsSupplier.get();
                    if (roundSteps == null) {
                        break;
                    }
                }
            }
            int currentTotal = totalCrafted;
            int amountLimit = maxOutputAmount;
            ItemStack result = executeShiftChainRound(roundSteps, shiftSlots, overflowInventory,
                    res -> amountLimit < 0 || currentTotal + res.getCount() <= amountLimit);
            if (result.isEmpty()) {
                break;
            }
            if (maxOutputAmount < 0) {
                maxOutputAmount = result.getMaxStackSize();
            }
            totalCrafted += result.getCount();
            if (onCrafted != null) {
                onCrafted.accept(result);
            }
            if (totalCrafted >= maxOutputAmount) {
                break;
            }
        }
        return totalCrafted;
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
        return consumeRecipeItemsWithResult(resultAcceptance, currentPlayerInventory());
    }

    protected @NotNull ItemStack consumeRecipeItemsWithResult(@Nullable Predicate<ItemStack> resultAcceptance,
                                                              @Nullable IItemHandler overflowInventory) {
        return consumeRecipe((storage, tx, realMatrix, result, chosenSlots, remainingItems) -> {
            if (!activeRound.placementBlocked && resultAcceptance != null && !resultAcceptance.test(result)) {
                return null;
            }
            activeRound.placementBlocked = false;
            List<ItemStack> overflow = insertRemainingIntoStorage(storage, tx, chosenSlots, remainingItems);
            if (!stageOverflow(resolveExternalStorage(overflowInventory), tx, overflow)) {
                activeRound.placementBlocked = true;
                return null;
            }
            return Collections.emptyList();
        }, null, overflowInventory, true);
    }

    @NotNull ItemStack consumeChainRecipe(@Nullable IItemHandler overflowInventory) {
        IRecipe activeRecipe = getCachedRecipe();
        return consumeRecipe((storage, tx, realMatrix, result, chosenSlots, remainingItems) -> {
            TransactionalItemStorage overflowStorage = resolveExternalStorage(overflowInventory);
            // Always return reusable tools/containers into workbench storage first so neither preferReturns nor the
            // fallback can evict a reusable tool/tank into player inventory outside availableHandlers.
            int limit = Math.min(9, remainingItems.size());
            NonNullList<ItemStack> deferredReturns = NonNullList.withSize(9, ItemStack.EMPTY);
            boolean hasDeferredReturns = false;
            for (int i = 0; i < limit; i++) {
                ItemStack leftover = remainingItems.get(i);
                if (leftover.isEmpty()) continue;
                if (isReusableChainReturn(activeRecipe, realMatrix.getStackInSlot(i), leftover)) {
                    if (!insertIntoStorage(storage, tx, chosenSlots[i], leftover.copy()).isEmpty()) {
                        return null;
                    }
                } else {
                    deferredReturns.set(i, leftover);
                    hasDeferredReturns = true;
                }
            }
            if (hasDeferredReturns) {
                try (Transaction preferReturns = tx.openNested()) {
                    List<ItemStack> overflow = insertRemainingIntoStorage(
                            storage, preferReturns, chosenSlots, deferredReturns);
                    if (insertIntoStorage(storage, preferReturns, -1, result.copy()).isEmpty() &&
                            stageOverflow(overflowStorage, preferReturns, overflow)) {
                        preferReturns.commit();
                        return Collections.emptyList();
                    }
                }
            }
            // If a non-reusable container would have taken the intermediate's last slot, try the player's inventory.
            if (!insertIntoStorage(storage, tx, -1, result.copy()).isEmpty()) return null;
            if (!hasDeferredReturns) {
                return Collections.emptyList();
            }
            List<ItemStack> overflow = insertRemainingIntoStorage(storage, tx, chosenSlots, deferredReturns);
            return stageOverflow(overflowStorage, tx, overflow) ? Collections.emptyList() : null;
        }, null, overflowInventory, false);
    }

    static boolean isReusableChainReturn(@Nullable IRecipe recipe,
                                         @NotNull ItemStack input,
                                         @NotNull ItemStack leftover) {
        if (input.isEmpty() || leftover.isEmpty()) {
            return false;
        }
        if (recipe != null) {
            GTFluidCraftingIngredient fluidIng = CraftingChainSolver.findReusableFluidIngredient(recipe, input);
            if (fluidIng != null) {
                return (input.getItem() instanceof MachineItemBlock &&
                        leftover.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) ||
                        fluidIng.apply(leftover) ||
                        FluidUtil.getFluidContained(GTUtility.copy(1, leftover)) != null;
            }
            Boolean direct = CraftingChainSolver.directReusableClassification(recipe, input);
            if (direct != null) {
                return direct;
            }
        }
        return CraftingChainSolver.isReusableLeftover(input, leftover);
    }

    @Nullable
    private TransactionalItemStorage resolveExternalStorage(@Nullable IItemHandler handler) {
        if (handler == null) {
            return null;
        }
        return this.activeRound != null ?
                this.activeRound.storageFor(handler) : externalStorage(handler);
    }

    private static TransactionalItemStorage externalStorage(IItemHandler handler) {
        return TransactionalItemStorage.of(withoutPlayerSync(handler));
    }

    private static IItemHandler withoutPlayerSync(IItemHandler handler) {
        return handler.getClass() == PlayerMainInvWrapper.class ?
                mainInventory(((PlayerMainInvWrapper) handler).getInventoryPlayer()) : handler;
    }

    private static IItemHandler mainInventory(InventoryPlayer inventory) {
        // PlayerMainInvWrapper re-enters recipe sync during insertion. The output click syncs after the whole batch.
        return new RangedWrapper(new InvWrapper(inventory), 0, inventory.mainInventory.size());
    }

    public @NotNull ItemStack consumeRecipeItemsWithAcceptance(@Nullable CraftAcceptance acceptance,
                                                               @Nullable Consumer<ItemStack> beforeOverflowDelivery,
                                                               @Nullable IItemHandler overflowInventory) {
        return consumeRecipe((storage, tx, realMatrix, result, chosenSlots, remainingItems) -> {
            List<ItemStack> overflow = insertRemainingIntoStorage(storage, tx, chosenSlots, remainingItems);
            return acceptance == null || acceptance.canAccept(storage, tx, result, overflow) ? overflow : null;
        }, beforeOverflowDelivery, overflowInventory, false);
    }

    private @NotNull ItemStack consumeRecipe(CraftPlacement placement,
                                             @Nullable Consumer<ItemStack> beforeOverflowDelivery,
                                             @Nullable IItemHandler overflowInventory, boolean retryContainers) {
        if (this.activeRound != null) {
            return consumeRecipeInRound(this.activeRound, placement, beforeOverflowDelivery, retryContainers);
        }
        EntityPlayer player = currentCraftingPlayer();
        try (CraftingRoundSession session = new CraftingRoundSession()) {
            this.activeRound = session;
            try {
                ItemStack actualResult = consumeRecipeInRound(session, placement, beforeOverflowDelivery, retryContainers);
                if (actualResult.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                return session.tryCommit(overflowInventory, player) ? actualResult : ItemStack.EMPTY;
            } finally {
                this.activeRound = null;
                this.snapshotDirty = true;
            }
        }
    }

    private @NotNull ItemStack consumeRecipeInRound(@NotNull CraftingRoundSession session,
                                                    @NotNull CraftPlacement placement,
                                                    @Nullable Consumer<ItemStack> beforeOverflowDelivery,
                                                    boolean retryContainers) {
        IRecipe recipe = getCachedRecipe();
        if (recipe == null) return ItemStack.EMPTY;
        refreshStackMap();

        int[] chosenSlots = new int[9];
        Arrays.fill(chosenSlots, -1);
        InventoryCrafting realMatrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        TransactionalItemStorage storage = session.storage;

        try (Transaction stepTx = session.outerTx.openNested()) {
            int choice;
            try (Transaction plan = stepTx.openNested()) {
                if (!simulateRecipePlan(storage, plan, recipe, realMatrix, chosenSlots, session.preview == null) ||
                        !hasAnyChosenSlot(chosenSlots) || !recipe.matches(realMatrix, this.world)) {
                    session.inputsMissing = true;
                    return ItemStack.EMPTY;
                }
                alignShapelessToolbelts(recipe, realMatrix);
                choice = retryContainers ? containerChoice(recipe, realMatrix) : -1;
                if (choice < 0) plan.commit();
            }

            ItemStack expected = choice < 0 ? ItemStack.EMPTY : realMatrix.getStackInSlot(choice).copy();
            int flexible = 0;
            if (choice >= 0) {
                for (int i = 0; i < chosenSlots.length; i++) {
                    if (chosenSlots[i] < 0) continue;
                    if (ItemStack.areItemStacksEqual(expected, realMatrix.getStackInSlot(i))) {
                        flexible |= 1 << i;
                        continue;
                    }
                    ItemStack input = storage.extract(chosenSlots[i], 1, stepTx);
                    if (!ItemStack.areItemStacksEqual(input, realMatrix.getStackInSlot(i))) return ItemStack.EMPTY;
                }
            }
            session.inputsMissing = false;
            session.placementBlocked = false;
            ItemStack actualResult = recipe.getCraftingResult(realMatrix);
            if (actualResult.isEmpty()) {
                return ItemStack.EMPTY;
            }

            NonNullList<ItemStack> remainders = session.preview == null ? recipe.getRemainingItems(realMatrix) :
                    session.preview.remainingItems(recipe, realMatrix);
            List<ItemStack> remainingOverflow = choice < 0 ?
                    placement.stage(storage, stepTx, realMatrix, actualResult, chosenSlots, remainders) :
                    placeWithContainerSource(placement, stepTx, realMatrix, actualResult, chosenSlots, remainders,
                            flexible, expected);
            if (remainingOverflow == null) {
                return ItemStack.EMPTY;
            }

            stepTx.commit();
            if (beforeOverflowDelivery != null || !remainingOverflow.isEmpty()) {
                session.postCommitActions.add(
                        new PendingPostCommit(beforeOverflowDelivery, actualResult.copy(), remainingOverflow));
            }
            this.snapshotDirty = true;
            return actualResult;
        }
    }

    private int containerChoice(IRecipe recipe, InventoryCrafting matrix) {
        int choice = -1;
        int fluid = -1;
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            ItemStack input = matrix.getStackInSlot(i);
            // Matching selects a tool on the extracted belt. Keep that exact plan and its selected tool.
            if (input.getItem() instanceof ItemGTToolbelt) return -1;
            if (choice >= 0 || input.isEmpty()) continue;
            IntSet sources = stackLookupMap.get(input);
            if (sources == null || sources.size() < 2) continue;
            // Keep the original bucket priority. GT fluid recipes can also return a drained stack.
            if (input.getItem().getContainerItem() != null) {
                choice = i;
            } else if (fluid < 0 && GTFluidCraftingIngredient.isReusableInRecipe(recipe, input)) {
                fluid = i;
            }
        }
        return choice >= 0 ? choice : fluid;
    }

    private @Nullable List<ItemStack> placeWithContainerSource(CraftPlacement placement, TransactionContext tx,
                                                               InventoryCrafting matrix, ItemStack result,
                                                               int[] slots, NonNullList<ItemStack> returns,
                                                               int flexible, ItemStack expected) {
        TransactionalItemStorage storage = activeRound.storage;
        int index = Integer.numberOfTrailingZeros(flexible);
        int[] sources = stackLookupMap.get(expected).toIntArray();
        int[] original = slots.clone();
        for (int start = -1; start < sources.length; start++) {
            if (start == 0) {
                sources = equivalentSources(storage, tx, expected, sources);
                if (sources.length == 0) break;
            }
            try (Transaction trial = tx.openNested()) {
                if (!reserveContainers(storage, trial, slots, flexible, expected, sources, start)) {
                    if (start < 0) return null;
                    continue;
                }
                if (start >= 0) {
                    if (Arrays.equals(original, slots)) continue;
                    try (Transaction check = trial.openNested()) {
                        if (!storage.insert(slots[index], returns.get(index), check).isEmpty()) continue;
                    }
                }
                var overflow = placement.stage(storage, trial, matrix, result, slots, returns);
                if (overflow != null) {
                    trial.commit();
                    activeRound.placementBlocked = false;
                    return overflow;
                }
                // Limit full placement to the original plan and the first viable return route.
                if (start >= 0 || !activeRound.placementBlocked || index >= returns.size() ||
                        returns.get(index).isEmpty()) {
                    return null;
                }
            }
        }
        return null;
    }

    private static int[] equivalentSources(TransactionalItemStorage storage, TransactionContext tx,
                                           ItemStack expected, int[] sources) {
        int count = 0;
        for (int source : sources) {
            try (Transaction check = tx.openNested()) {
                if (ItemStack.areItemStacksEqual(expected, storage.extract(source, 1, check))) {
                    sources[count++] = source;
                }
            }
        }
        return Arrays.copyOf(sources, count);
    }

    private static boolean reserveContainers(TransactionalItemStorage storage, TransactionContext tx,
                                             int[] slots, int flexible, ItemStack expected, int[] sources, int start) {
        int cursor = start;
        for (int i = 0; i < slots.length; i++) {
            if ((flexible & (1 << i)) == 0) continue;
            if (start >= 0) slots[i] = sources[cursor];
            if (!ItemStack.areItemStacksEqual(expected, storage.extract(slots[i], 1, tx))) return false;
            if (start >= 0 && storage.getStackInSlot(slots[i]).isEmpty()) {
                cursor = (cursor + 1) % sources.length;
            }
        }
        return true;
    }

    private void drainStorageRollbackOverflow(@NotNull TransactionalItemStorage targetStorage,
                                              @Nullable IItemHandler overflowInventory,
                                              @Nullable EntityPlayer player) {
        for (ItemStack overflow : targetStorage.drainRollbackOverflow()) {
            // A voiding cover can advertise empty slots. Check the storage and its actual free space.
            ItemStack rem = overflow.copy();
            for (int slot = 0; slot < availableHandlers.getSlots() && !rem.isEmpty(); slot++) {
                if (!ItemHandlerList.hasReturnStorage(availableHandlers, slot)) continue;
                ItemStack current = availableHandlers.getStackInSlot(slot);
                if (!current.isEmpty() && !ItemHandlerHelper.canItemStacksStack(current, rem)) continue;
                int room = availableHandlers.getSlotLimit(slot) - current.getCount();
                if (room <= 0) continue;
                int amount = Math.min(room, rem.getCount());
                ItemStack refused = availableHandlers.insertItem(slot, GTUtility.copy(amount, rem), false);
                rem.shrink(amount - refused.getCount());
            }
            if (!rem.isEmpty()) {
                deliverOverflow(overflowInventory, player, rem);
            }
        }
    }

    private static final class PendingPostCommit {

        final @Nullable Consumer<ItemStack> beforeOverflowDelivery;
        final ItemStack craftedResultCopy;
        final List<ItemStack> remainingOverflow;

        PendingPostCommit(@Nullable Consumer<ItemStack> beforeOverflowDelivery,
                          @NotNull ItemStack craftedResultCopy,
                          @NotNull List<ItemStack> remainingOverflow) {
            this.beforeOverflowDelivery = beforeOverflowDelivery;
            this.craftedResultCopy = craftedResultCopy;
            this.remainingOverflow = remainingOverflow;
        }
    }

    private final class CraftingRoundSession implements AutoCloseable {

        final Transaction outerTx;
        final TransactionalItemStorage storage;
        final Map<IItemHandler, TransactionalItemStorage> externalStorages = new IdentityHashMap<>(2);
        final List<PendingPostCommit> postCommitActions = new ArrayList<>(2);
        boolean placementBlocked;
        boolean inputsMissing;
        @Nullable CraftingPreview preview;

        CraftingRoundSession() {
            this.outerTx = Transaction.openOuter();
            this.storage = TransactionalItemStorage.of(CraftingRecipeLogic.this.availableHandlers);
        }

        @Nullable
        TransactionalItemStorage storageFor(@Nullable IItemHandler handler) {
            if (handler == null) {
                return null;
            }
            if (handler == CraftingRecipeLogic.this.availableHandlers) {
                return this.storage;
            }
            return this.externalStorages.computeIfAbsent(handler, CraftingRecipeLogic::externalStorage);
        }

        boolean tryCommit(@Nullable IItemHandler overflowInventory, @Nullable EntityPlayer player) {
            if (!this.outerTx.tryCommit()) {
                drainStorageRollbackOverflow(this.storage, overflowInventory, player);
                for (TransactionalItemStorage ext : this.externalStorages.values()) {
                    drainStorageRollbackOverflow(ext, overflowInventory, player);
                }
                CraftingRecipeLogic.this.snapshotDirty = true;
                return false;
            }
            for (PendingPostCommit pending : this.postCommitActions) {
                if (pending.beforeOverflowDelivery != null) {
                    pending.beforeOverflowDelivery.accept(pending.craftedResultCopy);
                }
                for (ItemStack leftover : pending.remainingOverflow) {
                    deliverOverflow(overflowInventory, player, leftover);
                }
            }
            CraftingRecipeLogic.this.snapshotDirty = true;
            return true;
        }

        @Override
        public void close() {
            this.outerTx.close();
        }
    }

    public @NotNull ItemStack performShiftCraftStep(@NotNull List<ShiftTransferSlot> shiftSlots,
                                                    @Nullable IItemHandler overflowInventory,
                                                    @Nullable Predicate<ItemStack> batchLimitCheck) {
        if (!isRecipeValid()) return ItemStack.EMPTY;
        return consumeRecipe((storage, tx, realMatrix, result, chosenSlots, remainingItems) -> {
            if (batchLimitCheck != null && !batchLimitCheck.test(result)) return null;
            List<ItemStack> overflow = insertRemainingIntoStorage(storage, tx, chosenSlots, remainingItems);
            EntityPlayer player = currentCraftingPlayer();
            if (player != null && isWorldMutatingMapResult(result)) {
                return stageDeferredMutatingMapCraft(storage, tx, shiftSlots, overflowInventory,
                        player, result, overflow) ? Collections.emptyList() : null;
            }
            if (!canAcceptShiftCraft(storage, tx, shiftSlots, overflowInventory, result, overflow)) {
                activeRound.placementBlocked = true;
                return null;
            }
            if (player != null) {
                var stat = StatList.getCraftStats(result.getItem());
                int amount = result.getCount();
                result.getItem().onCreated(result, player.world, player);
                tx.addOuterCloseCallback(outcome -> {
                    if (outcome.wasCommitted()) player.addStat(stat, amount);
                });
            }
            return stageShiftCraft(storage, tx, shiftSlots, overflowInventory, result, overflow) ?
                    Collections.emptyList() : null;
        }, null, overflowInventory, false);
    }

    private static final ClassValue<Boolean> DIRECT_UNCONDITIONAL_MAP_HANDLER = new ClassValue<>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type == ItemStackHandler.class || type == PlayerMainInvWrapper.class) {
                return Boolean.TRUE;
            }
            if (GTItemStackHandler.class.isAssignableFrom(type)) {
                return declaresSameMethod(type, GTItemStackHandler.class, "insertItem", int.class, ItemStack.class,
                        boolean.class) &&
                        declaresSameMethod(type, ItemStackHandler.class, "isItemValid", int.class, ItemStack.class) &&
                        declaresSameMethod(type, GTItemStackHandler.class, "setStackInSlot", int.class,
                                ItemStack.class) &&
                        declaresSameMethod(type, ItemStackHandler.class, "getSlotLimit", int.class) &&
                        declaresSameDeclaredMethod(type, ItemStackHandler.class, "getStackLimit", int.class,
                                ItemStack.class);
            }
            return Boolean.FALSE;
        }
    };

    private static boolean declaresSameMethod(Class<?> type, Class<?> expectedOwner, String name,
                                              Class<?>... params) {
        try {
            return type.getMethod(name, params).getDeclaringClass() == expectedOwner;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static boolean declaresSameDeclaredMethod(Class<?> type, Class<?> expectedOwner, String name,
                                                      Class<?>... params) {
        for (Class<?> cur = type; cur != null; cur = cur.getSuperclass()) {
            try {
                cur.getDeclaredMethod(name, params);
                return cur == expectedOwner;
            } catch (NoSuchMethodException e) {
                continue;
            }
        }
        return false;
    }

    private static boolean isWorldMutatingMapResult(@NotNull ItemStack result) {
        if (result.isEmpty() || result.getItem() != Items.FILLED_MAP) {
            return false;
        }
        NBTTagCompound tag = result.getTagCompound();
        return tag != null && (tag.hasKey("map_scale_direction", Constants.NBT.TAG_ANY_NUMERIC) ||
                tag.getBoolean("map_tracking_position"));
    }

    private static boolean isUnconditionalDirectMapHandler(@Nullable IItemHandler handler) {
        if (handler == null || !DIRECT_UNCONDITIONAL_MAP_HANDLER.get(handler.getClass())) {
            return false;
        }
        return !(handler instanceof GTItemStackHandler gt) || gt.getAllowSameItemInsert();
    }

    private static final class ResolvedDirectTarget {

        final IItemHandler sourceHandler;
        final IItemHandlerModifiable handler;
        final int slot;

        ResolvedDirectTarget(IItemHandler sourceHandler, IItemHandlerModifiable handler, int slot) {
            this.sourceHandler = sourceHandler;
            this.handler = handler;
            this.slot = slot;
        }
    }

    private static @Nullable ResolvedDirectTarget resolveDirectMapTarget(@Nullable IItemHandler handler, int slot) {
        IItemHandler current = handler;
        int currentSlot = slot;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            if (currentSlot < 0 || currentSlot >= current.getSlots()) {
                return null;
            }
            if (current.getClass() == ItemHandlerList.class || QuantumWorkbenchInventory.isStaticScanList(current)) {
                ItemHandlerList list = (ItemHandlerList) current;
                IItemHandler next = null;
                int nextSlot = -1;
                for (IItemHandler child : list.getBackingHandlers()) {
                    int offset = list.getIndexOffset(child);
                    int count = list.getSlotCount(child);
                    if (offset >= 0 && currentSlot >= offset && currentSlot < offset + count) {
                        next = child;
                        nextSlot = currentSlot - offset;
                        break;
                    }
                }
                if (next == null || next == current) {
                    return null;
                }
                current = next;
                currentSlot = nextSlot;
                continue;
            }
            if (!isUnconditionalDirectMapHandler(current)) {
                return null;
            }
            return new ResolvedDirectTarget(current, (IItemHandlerModifiable) withoutPlayerSync(current), currentSlot);
        }
        return null;
    }

    private boolean stageDeferredMutatingMapCraft(TransactionalItemStorage storage, TransactionContext tx,
                                                  List<ShiftTransferSlot> shiftSlots,
                                                  @Nullable IItemHandler overflowInventory,
                                                  EntityPlayer player, ItemStack result,
                                                  List<ItemStack> remainingOverflow) {
        TransactionalItemStorage overflowStorage = resolveExternalStorage(overflowInventory);
        if (!stageOverflow(overflowStorage, tx, remainingOverflow)) {
            activeRound.placementBlocked = true;
            return false;
        }
        ResolvedDirectTarget chosen = null;
        for (ShiftTransferSlot slot : shiftSlots) {
            if (!slot.unconditionalValidator || !slot.validator.test(result)) {
                continue;
            }
            if (Math.min(slot.getItemStackLimit(result), result.getMaxStackSize()) < result.getCount()) {
                continue;
            }
            ResolvedDirectTarget target = resolveDirectMapTarget(slot.handler, slot.slotIndex);
            if (target == null) {
                continue;
            }
            int offset = resolveHandlerOffset(this.availableHandlers, slot.handler);
            TransactionalItemStorage slotStorage;
            int storageSlotIdx;
            if (offset >= 0) {
                slotStorage = storage;
                storageSlotIdx = offset + slot.slotIndex;
            } else if (slot.handler == overflowInventory && overflowStorage != null) {
                slotStorage = overflowStorage;
                storageSlotIdx = slot.slotIndex;
            } else {
                slotStorage = this.activeRound.storageFor(slot.handler);
                storageSlotIdx = slot.slotIndex;
            }
            if (slotStorage != null && slotStorage.getStackInSlot(storageSlotIdx).isEmpty()) {
                chosen = target;
                break;
            }
        }
        if (chosen == null) {
            activeRound.placementBlocked = true;
            return false;
        }
        new DeferredMapSlotReservation(chosen.sourceHandler, chosen.handler, chosen.slot, player, result)
                .updateSnapshots(tx);
        var stat = StatList.getCraftStats(result.getItem());
        int amount = result.getCount();
        tx.addOuterCloseCallback(outcome -> {
            if (outcome.wasCommitted()) player.addStat(stat, amount);
        });
        return true;
    }

    private static final class DeferredMapSlotReservation extends SnapshotParticipant<Boolean> {

        private final IItemHandler sourceHandler;
        private final IItemHandlerModifiable target;
        private final int slot;
        private final EntityPlayer player;
        private final ItemStack result;

        DeferredMapSlotReservation(IItemHandler sourceHandler, IItemHandlerModifiable target, int slot,
                                   EntityPlayer player, ItemStack result) {
            this.sourceHandler = sourceHandler;
            this.target = target;
            this.slot = slot;
            this.player = player;
            this.result = result;
        }

        @Override
        protected @NotNull Boolean createSnapshot() {
            return Boolean.TRUE;
        }

        @Override
        protected void readSnapshot(@NotNull Boolean snapshot) {}

        @Override
        protected int countOpaqueFinalWrites() {
            return 1;
        }

        @Override
        protected boolean tryFinalCommit() {
            if (!isUnconditionalDirectMapHandler(sourceHandler) ||
                    slot < 0 || slot >= target.getSlots() || !target.getStackInSlot(slot).isEmpty()) {
                return false;
            }
            int cap = Math.min(target.getSlotLimit(slot), result.getMaxStackSize());
            if (cap < result.getCount() || !target.isItemValid(slot, result) ||
                    !target.insertItem(slot, result.copy(), true).isEmpty()) {
                return false;
            }
            result.getItem().onCreated(result, player.world, player);
            target.setStackInSlot(slot, result.copy());
            return true;
        }
    }

    public int performShiftCraftBatch(@NotNull List<ShiftTransferSlot> shiftSlots,
                                      @Nullable IItemHandler overflowInventory,
                                      @Nullable BooleanSupplier beforeNextRound,
                                      @Nullable Consumer<ItemStack> onCrafted) {
        int totalCrafted = 0;
        int maxOutputAmount = -1;
        for (int round = 0; round < MAX_SHIFT_CRAFT; round++) {
            if (round > 0) {
                if (maxOutputAmount >= 0) {
                    ItemStack preview = this.craftingResultInventory.getStackInSlot(0);
                    if (!preview.isEmpty() && totalCrafted + preview.getCount() > maxOutputAmount) {
                        break;
                    }
                }
                if (beforeNextRound != null && !beforeNextRound.getAsBoolean()) {
                    break;
                }
            }
            int currentTotal = totalCrafted;
            int amountLimit = maxOutputAmount;
            ItemStack result = performShiftCraftStep(shiftSlots, overflowInventory,
                    res -> amountLimit < 0 || currentTotal + res.getCount() <= amountLimit);
            if (result.isEmpty()) {
                break;
            }
            if (maxOutputAmount < 0) {
                maxOutputAmount = result.getMaxStackSize();
            }
            totalCrafted += result.getCount();
            if (onCrafted != null) {
                onCrafted.accept(result);
            }
            if (totalCrafted >= maxOutputAmount) {
                break;
            }
        }
        return totalCrafted;
    }

    public boolean canAcceptShiftCraft(@NotNull TransactionalItemStorage storage,
                                       @NotNull TransactionContext tx,
                                       @NotNull List<ShiftTransferSlot> shiftSlots,
                                       @Nullable IItemHandler overflowInventory,
                                       @NotNull ItemStack craftedResult,
                                       @NotNull List<ItemStack> remainingOverflow) {
        try (Transaction probe = tx.openNested()) {
            return stageShiftCraft(storage, probe, shiftSlots, overflowInventory, craftedResult, remainingOverflow);
        }
    }

    public boolean canAcceptFinalShiftOutput(@NotNull List<ShiftTransferSlot> shiftSlots,
                                             @Nullable IItemHandler overflowInventory,
                                             @NotNull ItemStack finalOutput) {
        if (finalOutput.isEmpty()) {
            return false;
        }
        IRecipe recipe = getCachedRecipe();
        refreshStackMap();
        TransactionalItemStorage storage = TransactionalItemStorage.of(this.availableHandlers);
        EntityPlayer player = currentCraftingPlayer();
        try (Transaction probe = Transaction.openOuter()) {
            if (recipe != null) {
                InventoryCrafting tempMatrix = null;
                NonNullList<ItemStack> remainingItems = null;
                compactedIndexes.clear();
                int next = 0;
                for (int i = 0; i < 9; i++) {
                    ItemStack matrixStack = craftingMatrix.getStackInSlot(i);
                    if (matrixStack.isEmpty()) {
                        continue;
                    }
                    compactedIndexes.put(i, next++);
                    Boolean direct = CraftingChainSolver.directReusableClassification(recipe, matrixStack);
                    boolean leavesItemInSlot;
                    if (direct != null) {
                        leavesItemInSlot = direct;
                    } else {
                        if (remainingItems == null) {
                            tempMatrix = new InventoryCrafting(new DummyContainer(), 3, 3);
                            for (int s = 0; s < 9; s++) {
                                ItemStack slotStack = craftingMatrix.getStackInSlot(s);
                                tempMatrix.setInventorySlotContents(s,
                                        slotStack.isEmpty() ? ItemStack.EMPTY : slotStack.copy());
                            }
                            remainingItems = CraftingChainSolver.remainingItemsWithoutPlayer(recipe, tempMatrix);
                        }
                        leavesItemInSlot = i < remainingItems.size() && !remainingItems.get(i).isEmpty();
                    }
                    if (leavesItemInSlot) {
                        continue;
                    }
                    ItemStack chosen = pickFromStorage(storage, probe, recipe, i, matrixStack, player, null, true);
                    if (chosen.isEmpty()) {
                        ItemStack sub = findSubstitute(i, matrixStack, storage, probe, player);
                        if (!sub.isEmpty()) {
                            pickFromStorage(storage, probe, recipe, i, sub, player, null, true);
                        }
                    }
                }
            }
            return stageShiftCraft(storage, probe, shiftSlots, overflowInventory, finalOutput,
                    Collections.emptyList());
        }
    }

    private boolean stageShiftCraft(TransactionalItemStorage storage, TransactionContext tx,
                                    List<ShiftTransferSlot> shiftSlots, @Nullable IItemHandler overflowInventory,
                                    ItemStack craftedResult, List<ItemStack> remainingOverflow) {
        TransactionalItemStorage overflowStorage = resolveExternalStorage(overflowInventory);
        Map<IItemHandler, TransactionalItemStorage> extraStorages = null;
        ItemStack pendingResult = craftedResult.copy();
        for (int pass = 0; pass < 2 && !pendingResult.isEmpty(); pass++) {
            boolean emptyPass = (pass == 1);
            for (ShiftTransferSlot slot : shiftSlots) {
                if (!slot.validator.test(pendingResult)) {
                    continue;
                }
                TransactionalItemStorage slotStorage;
                int slotIdx;
                int offset = resolveHandlerOffset(this.availableHandlers, slot.handler);
                if (offset >= 0) {
                    slotStorage = storage;
                    slotIdx = offset + slot.slotIndex;
                } else if (slot.handler == overflowInventory && overflowStorage != null) {
                    slotStorage = overflowStorage;
                    slotIdx = slot.slotIndex;
                } else if (this.activeRound != null) {
                    slotStorage = this.activeRound.storageFor(slot.handler);
                    slotIdx = slot.slotIndex;
                } else {
                    if (extraStorages == null) {
                        extraStorages = new IdentityHashMap<>(2);
                    }
                    slotStorage = extraStorages.computeIfAbsent(slot.handler, CraftingRecipeLogic::externalStorage);
                    slotIdx = slot.slotIndex;
                }
                ItemStack existing = slotStorage.getStackInSlot(slotIdx);
                if (emptyPass != existing.isEmpty()) {
                    continue;
                }
                if (!emptyPass && !ItemHandlerHelper.canItemStacksStack(pendingResult, existing)) {
                    continue;
                }
                int maxSize = slot.getItemStackLimit(pendingResult);
                int room = maxSize - existing.getCount();
                if (room <= 0) {
                    continue;
                }
                int tryCount = Math.min(room, pendingResult.getCount());
                ItemStack rem = slotStorage.insert(slotIdx, GTUtility.copy(tryCount, pendingResult), tx);
                int inserted = tryCount - rem.getCount();
                if (inserted > 0) {
                    pendingResult.shrink(inserted);
                    if (pendingResult.isEmpty()) {
                        break;
                    }
                }
            }
        }
        return pendingResult.isEmpty() && stageOverflow(overflowStorage, tx, remainingOverflow);
    }

    private static boolean stageOverflow(@Nullable TransactionalItemStorage storage, TransactionContext tx,
                                         List<ItemStack> overflow) {
        for (ItemStack stack : overflow) {
            if (storage == null || !insertIntoStorage(storage, tx, -1, stack.copy()).isEmpty()) return false;
        }
        return true;
    }

    private @Nullable IItemHandler currentPlayerInventory() {
        EntityPlayer player = currentCraftingPlayer();
        return player == null ? null : mainInventory(player.inventory);
    }

    public static boolean transferToShiftSlots(@NotNull List<ShiftTransferSlot> shiftSlots,
                                               @NotNull ItemStack fromStack) {
        if (fromStack.isEmpty()) {
            return true;
        }
        for (int pass = 0; pass < 2 && !fromStack.isEmpty(); pass++) {
            boolean emptyPass = (pass == 1);
            for (ShiftTransferSlot toSlot : shiftSlots) {
                if (!toSlot.validator.test(fromStack)) {
                    continue;
                }
                ItemStack toStack = toSlot.handler.getStackInSlot(toSlot.slotIndex).copy();
                if (emptyPass != toStack.isEmpty()) {
                    continue;
                }
                int maxSize = Math.min(toSlot.getItemStackLimit(fromStack), fromStack.getMaxStackSize());
                if (!emptyPass) {
                    if (!ItemHandlerHelper.canItemStacksStack(fromStack, toStack)) {
                        continue;
                    }
                    int room = maxSize - toStack.getCount();
                    if (room <= 0) {
                        continue;
                    }
                    int move = capShiftTransferMove(toSlot, fromStack, Math.min(room, fromStack.getCount()));
                    if (move <= 0) {
                        continue;
                    }
                    fromStack.shrink(move);
                    toStack.grow(move);
                    toSlot.slotWriter.accept(toStack);
                } else {
                    int move = capShiftTransferMove(toSlot, fromStack, Math.min(maxSize, fromStack.getCount()));
                    if (move <= 0) {
                        continue;
                    }
                    ItemStack moved = fromStack.splitStack(move);
                    toSlot.slotWriter.accept(moved);
                }
                if (fromStack.isEmpty()) {
                    return true;
                }
            }
        }
        return fromStack.isEmpty();
    }

    private static int capShiftTransferMove(@NotNull ShiftTransferSlot toSlot, @NotNull ItemStack fromStack, int move) {
        if (move <= 0 || ItemHandlerList.hasReadOnlyItemValidity(toSlot.handler, toSlot.slotIndex)) {
            return move;
        }
        ItemStack remainder = toSlot.handler.insertItem(toSlot.slotIndex, GTUtility.copy(move, fromStack), true);
        return Math.max(0, move - remainder.getCount());
    }

    public static int resolveHandlerOffset(@NotNull IItemHandler root, @NotNull IItemHandler target) {
        if (root == target) {
            return 0;
        }
        if (root instanceof ItemHandlerList list) {
            int direct = list.getIndexOffset(target);
            if (direct >= 0) {
                return direct;
            }
            for (IItemHandler child : list.getBackingHandlers()) {
                if (child instanceof ItemHandlerList) {
                    int nested = resolveHandlerOffset(child, target);
                    if (nested >= 0) {
                        return list.getIndexOffset(child) + nested;
                    }
                }
            }
        }
        return -1;
    }

    public static @NotNull ItemStack insertIntoStorage(@NotNull TransactionalItemStorage storage,
                                                       @NotNull TransactionContext tx,
                                                       int preferredSlot,
                                                       @NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack rem = stack;
        int slots = storage.getSlots();
        if (preferredSlot >= 0 && preferredSlot < slots) {
            rem = storage.insert(preferredSlot, rem, tx);
            if (rem.isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        for (int i = 0; i < slots; i++) {
            ItemStack existing = storage.getStackInSlot(i);
            if (!existing.isEmpty() && ItemHandlerHelper.canItemStacksStack(rem, existing)) {
                rem = storage.insert(i, rem, tx);
                if (rem.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        for (int i = 0; i < slots; i++) {
            if (storage.getStackInSlot(i).isEmpty()) {
                rem = storage.insert(i, rem, tx);
                if (rem.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        return rem;
    }

    public static boolean canAcceptAllInHandler(@Nullable IItemHandler handler,
                                                @Nullable TransactionContext parentTx,
                                                @NotNull List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return true;
        }
        if (handler == null) {
            return false;
        }
        TransactionalItemStorage targetStorage = externalStorage(handler);
        try (Transaction probe = Transaction.openNested(parentTx)) {
            for (ItemStack stack : stacks) {
                if (!insertIntoStorage(targetStorage, probe, -1, stack.copy()).isEmpty()) {
                    return false;
                }
            }
            return true;
        }
    }

    private static @NotNull List<ItemStack> insertRemainingIntoStorage(@NotNull TransactionalItemStorage storage,
                                                                       @NotNull TransactionContext tx,
                                                                       @NotNull int[] chosenSlots,
                                                                       @NotNull NonNullList<ItemStack> remainingItems) {
        List<ItemStack> overflow = Collections.emptyList();
        int limit = Math.min(9, remainingItems.size());
        for (int i = 0; i < limit; i++) {
            ItemStack leftover = remainingItems.get(i);
            if (leftover.isEmpty()) continue;
            ItemStack rem = insertIntoStorage(storage, tx, chosenSlots[i], leftover.copy());
            if (!rem.isEmpty()) {
                if (overflow.isEmpty()) {
                    overflow = new ArrayList<>(2);
                }
                overflow.add(rem);
            }
        }
        return overflow;
    }

    private static void deliverOverflow(@Nullable IItemHandler overflowInventory,
                                        @Nullable EntityPlayer player,
                                        @NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack rem = overflowInventory != null ?
                GTTransferUtils.insertItem(withoutPlayerSync(overflowInventory), stack.copy(), false) : stack;
        if (!rem.isEmpty()) {
            giveOrDropToPlayer(player, rem);
        }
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
                                       boolean updateSlots) {
        compactedIndexes.clear();
        EntityPlayer player = currentCraftingPlayer();
        int[] slotChoice = outChosenSlots != null ? outChosenSlots : new int[9];
        int next = 0;
        for (int i = 0; i < 9; i++) {
            if (!craftingMatrix.getStackInSlot(i).isEmpty()) {
                compactedIndexes.put(i, next++);
            }
        }

        boolean allMatched = true;
        boolean usedToolbelt = false;
        boolean failedBeforeToolbelt = false;
        boolean[] greedyMatched = new boolean[9];
        try (Transaction greedyTx = tx.openNested()) {
            for (int i = 0; i < 9; i++) {
                ItemStack matrixStack = craftingMatrix.getStackInSlot(i);
                if (matrixStack.isEmpty()) {
                    greedyMatched[i] = true;
                    continue;
                }

                ItemStack chosen = pickFromStorage(storage, greedyTx, recipe, i, matrixStack, player, slotChoice, true);
                if (chosen.isEmpty()) {
                    int[] subSlot = { -1 };
                    ItemStack substitute = findSubstitute(i, matrixStack, storage, greedyTx, player, true, subSlot);
                    if (!substitute.isEmpty()) {
                        chosen = subSlot[0] >= 0 ?
                                extractSpecificSlot(storage, greedyTx, recipe, i, subSlot[0], player, slotChoice) :
                                pickFromStorage(storage, greedyTx, recipe, i, substitute, player, slotChoice, true);
                    }
                }

                boolean matched = !chosen.isEmpty();
                greedyMatched[i] = matched;
                if (matched) {
                    if (chosen.getItem() instanceof ItemGTToolbelt) usedToolbelt = true;
                    if (outRealMatrix != null) {
                        outRealMatrix.setInventorySlotContents(i, chosen);
                    }
                } else {
                    allMatched = false;
                    if (!usedToolbelt) failedBeforeToolbelt = true;
                    if (!updateSlots) break;
                }
            }
            if (allMatched) {
                if (updateSlots) applyInputSlotMatches(greedyMatched);
                greedyTx.commit();
                return true;
            }
        }

        if (usedToolbelt && !failedBeforeToolbelt) {
            clearPlanOutputs(outRealMatrix, outChosenSlots);
            if (retryWithToolbeltAssignment(storage, tx, recipe, player, outRealMatrix, slotChoice, updateSlots)) {
                return true;
            }
            clearPlanOutputs(outRealMatrix, outChosenSlots);
        }
        if (updateSlots) applyInputSlotMatches(greedyMatched);
        return false;
    }

    private void applyInputSlotMatches(boolean[] matched) {
        for (int i = 0; i < 9; i++) {
            CraftingInputSlot inputSlot = this.inputSlots[i];
            if (inputSlot != null) inputSlot.hasIngredients = matched[i];
        }
    }

    private static void clearPlanOutputs(@Nullable InventoryCrafting outRealMatrix, @Nullable int[] outChosenSlots) {
        if (outRealMatrix != null) {
            for (int i = 0; i < 9; i++) outRealMatrix.setInventorySlotContents(i, ItemStack.EMPTY);
        }
        if (outChosenSlots != null) Arrays.fill(outChosenSlots, -1);
    }

    private boolean retryWithToolbeltAssignment(@NotNull TransactionalItemStorage storage,
                                                @NotNull TransactionContext tx,
                                                @NotNull IRecipe recipe,
                                                @Nullable EntityPlayer player,
                                                @Nullable InventoryCrafting outRealMatrix,
                                                @NotNull int[] slotChoice,
                                                boolean updateSlots) {
        try (Transaction retryTx = tx.openNested()) {
            boolean[] matched = new boolean[9];
            int[] remainingSlots = new int[9];
            int remCount = 0;
            for (int i = 0; i < 9; i++) {
                ItemStack matrixStack = craftingMatrix.getStackInSlot(i);
                if (matrixStack.isEmpty()) {
                    matched[i] = true;
                    continue;
                }
                ItemStack chosen = ItemStack.EMPTY;
                if (!(matrixStack.getItem() instanceof ItemGTToolbelt)) {
                    chosen = pickFromStorage(storage, retryTx, recipe, i, matrixStack, player, slotChoice, true);
                }
                if (chosen.isEmpty()) {
                    ItemStack sub = findSubstitute(i, matrixStack, storage, retryTx, player, false, null);
                    if (!sub.isEmpty()) {
                        chosen = pickFromStorage(storage, retryTx, recipe, i, sub, player, slotChoice, true);
                    }
                }
                if (!chosen.isEmpty()) {
                    matched[i] = true;
                    if (outRealMatrix != null) outRealMatrix.setInventorySlotContents(i, chosen);
                } else {
                    remainingSlots[remCount++] = i;
                }
            }
            if (remCount == 0) {
                if (updateSlots) applyInputSlotMatches(matched);
                retryTx.commit();
                return true;
            }

            IntArrayList beltSlots = new IntArrayList();
            for (var entry : stackLookupMap.entrySet()) {
                if (entry.getKey().getItem() instanceof ItemGTToolbelt) {
                    beltSlots.addAll(entry.getValue());
                }
            }
            int beltCount = beltSlots.size();
            if (beltCount < remCount) return false;

            ItemStack previousResult = recipe.getCraftingResult(craftingMatrix);
            boolean[][] compat = new boolean[remCount][beltCount];
            for (int r = 0; r < remCount; r++) {
                int craftingSlot = remainingSlots[r];
                ItemStack savedTemplate = craftingMatrix.getStackInSlot(craftingSlot).copy();
                for (int b = 0; b < beltCount; b++) {
                    int invSlot = beltSlots.getInt(b);
                    try (Transaction probe = retryTx.openNested()) {
                        ItemStack extracted = storage.extract(invSlot, 1, probe);
                        if (extracted.isEmpty() || !(extracted.getItem() instanceof ItemGTToolbelt) ||
                                !validateExtractedCandidate(recipe, craftingSlot, invSlot, extracted, player, false)) {
                            continue;
                        }
                        craftingMatrix.setInventorySlotContents(craftingSlot, extracted);
                        try {
                            configureWorkbenchToolbelt(craftingMatrix.getStackInSlot(craftingSlot));
                            ItemStack newResult = recipe.getCraftingResult(craftingMatrix);
                            boolean gridMatches = cachedRecipeData.getRecipe() != null ?
                                    cachedRecipeData.matches(craftingMatrix, world) :
                                    recipe.matches(craftingMatrix, world);
                            compat[r][b] = (gridMatches && ItemStack.areItemStacksEqual(newResult, previousResult)) ||
                                    recipe instanceof ShapedOreEnergyTransferRecipe;
                        } finally {
                            craftingMatrix.setInventorySlotContents(craftingSlot, savedTemplate);
                        }
                    }
                }
            }

            int[] beltOwner = new int[beltCount];
            Arrays.fill(beltOwner, -1);
            int[] slotToBelt = new int[remCount];
            Arrays.fill(slotToBelt, -1);
            for (int r = 0; r < remCount; r++) {
                boolean[] visited = new boolean[beltCount];
                if (!augmentBeltMatch(r, compat, visited, beltOwner, slotToBelt)) return false;
            }

            for (int r = 0; r < remCount; r++) {
                int craftingSlot = remainingSlots[r];
                int invSlot = beltSlots.getInt(slotToBelt[r]);
                ItemStack extracted = storage.extract(invSlot, 1, retryTx);
                if (extracted.isEmpty() ||
                        !validateExtractedCandidate(recipe, craftingSlot, invSlot, extracted, player, true)) {
                    return false;
                }
                slotChoice[craftingSlot] = invSlot;
                if (outRealMatrix != null) outRealMatrix.setInventorySlotContents(craftingSlot, extracted);
                matched[craftingSlot] = true;
            }
            if (updateSlots) applyInputSlotMatches(matched);
            retryTx.commit();
            return true;
        }
    }

    private static boolean augmentBeltMatch(int r, boolean[][] compat, boolean[] visited,
                                            int[] beltOwner, int[] slotToBelt) {
        for (int b = 0; b < beltOwner.length; b++) {
            if (!compat[r][b] || visited[b]) continue;
            visited[b] = true;
            if (beltOwner[b] == -1 || augmentBeltMatch(beltOwner[b], compat, visited, beltOwner, slotToBelt)) {
                beltOwner[b] = r;
                slotToBelt[r] = b;
                return true;
            }
        }
        return false;
    }

    private static void alignShapelessToolbelts(@NotNull IRecipe recipe, @NotNull InventoryCrafting realMatrix) {
        if (recipe instanceof IShapedRecipe) return;
        int size = realMatrix.getSizeInventory();
        boolean hasBelt = false;
        for (int i = 0; i < size; i++) {
            if (realMatrix.getStackInSlot(i).getItem() instanceof ItemGTToolbelt) {
                hasBelt = true;
                break;
            }
        }
        if (!hasBelt) return;

        List<ItemStack> nonEmptyStacks = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ItemStack stack = realMatrix.getStackInSlot(i);
            if (!stack.isEmpty()) nonEmptyStacks.add(stack);
        }
        List<Ingredient> nonEmptyIngredients = new ArrayList<>(recipe.getIngredients().size());
        for (Ingredient ing : recipe.getIngredients()) {
            if (ing != Ingredient.EMPTY) nonEmptyIngredients.add(ing);
        }
        if (nonEmptyStacks.size() != nonEmptyIngredients.size()) return;

        int[] matches = RecipeMatcher.findMatches(nonEmptyStacks, nonEmptyIngredients);
        if (matches == null) return;
        for (int k = 0; k < matches.length; k++) {
            ItemStack stack = nonEmptyStacks.get(k);
            if (stack.getItem() instanceof ItemGTToolbelt toolbelt) {
                toolbelt.setOnCraftIngredient(stack, nonEmptyIngredients.get(matches[k]));
            }
        }
    }

    private @NotNull ItemStack extractSpecificSlot(@NotNull TransactionalItemStorage storage,
                                                   @NotNull TransactionContext tx,
                                                   @NotNull IRecipe recipe,
                                                   int craftingIndex, int invSlot,
                                                   @Nullable EntityPlayer player,
                                                   @Nullable int[] chosenSlots) {
        try (Transaction probe = tx.openNested()) {
            ItemStack extracted = storage.extract(invSlot, 1, probe);
            if (extracted.isEmpty() ||
                    !validateExtractedCandidate(recipe, craftingIndex, invSlot, extracted, player, true)) {
                return ItemStack.EMPTY;
            }
            probe.commit();
            if (chosenSlots != null) chosenSlots[craftingIndex] = invSlot;
            return extracted;
        }
    }

    private @NotNull ItemStack pickFromStorage(@NotNull TransactionalItemStorage storage,
                                               @NotNull TransactionContext tx,
                                               @NotNull IRecipe recipe,
                                               int craftingIndex, @NotNull ItemStack target,
                                               @Nullable EntityPlayer player, @Nullable int[] chosenSlots,
                                               boolean deduct) {
        return pickFromStorage(storage, tx, recipe, craftingIndex, target, player, chosenSlots, deduct,
                this.stackLookupMap);
    }

    private @NotNull ItemStack pickFromStorage(@NotNull TransactionalItemStorage storage,
                                               @NotNull TransactionContext tx,
                                               @NotNull IRecipe recipe,
                                               int craftingIndex, @NotNull ItemStack target,
                                               @Nullable EntityPlayer player, @Nullable int[] chosenSlots,
                                               boolean deduct,
                                               @NotNull Map<ItemStack, IntSet> lookupMap) {
        IntSet candidateSlots = lookupMap.get(target);
        if (candidateSlots == null || candidateSlots.isEmpty()) return ItemStack.EMPTY;
        IntArrayList fallbackSlots = null;
        for (int invSlot : candidateSlots) {
            try (Transaction probe = tx.openNested()) {
                ItemStack extracted = storage.extract(invSlot, 1, probe);
                if (extracted.isEmpty()) continue;
                if (!ItemStack.areItemStackTagsEqual(extracted, target)) {
                    if (fallbackSlots == null) {
                        fallbackSlots = new IntArrayList(Math.min(candidateSlots.size(), 8));
                    }
                    fallbackSlots.add(invSlot);
                    continue;
                }
                if (!validateExtractedCandidate(recipe, craftingIndex, invSlot, extracted, player, deduct)) continue;
                if (deduct) {
                    probe.commit();
                    if (chosenSlots != null) chosenSlots[craftingIndex] = invSlot;
                }
                return extracted;
            }
        }
        if (fallbackSlots == null) return ItemStack.EMPTY;
        for (int i = 0; i < fallbackSlots.size(); i++) {
            int invSlot = fallbackSlots.getInt(i);
            try (Transaction probe = tx.openNested()) {
                ItemStack extracted = storage.extract(invSlot, 1, probe);
                if (extracted.isEmpty()) continue;
                if (!validateExtractedCandidate(recipe, craftingIndex, invSlot, extracted, player, deduct)) continue;
                if (deduct) {
                    probe.commit();
                    if (chosenSlots != null) chosenSlots[craftingIndex] = invSlot;
                }
                return extracted;
            }
        }
        return ItemStack.EMPTY;
    }

    private static final Predicate<ItemStack> SURVIVAL_TOOL_FILTER = tool -> hasSufficientToolDurability(tool, 1);

    private boolean isCreativePreview() {
        return activeRound != null && activeRound.preview != null ? activeRound.preview == CraftingPreview.CREATIVE :
                CraftingPreview.forPlayer(currentCraftingPlayer()) == CraftingPreview.CREATIVE;
    }

    private void configureWorkbenchToolbelt(@NotNull ItemStack stack) {
        if (stack.getItem() instanceof ItemGTToolbelt toolbelt) {
            toolbelt.configureCraftingSelection(stack, isCreativePreview() ? null : SURVIVAL_TOOL_FILTER, true);
        }
    }

    private boolean validateExtractedCandidate(@NotNull IRecipe recipe, int craftingIndex, int invSlot,
                                               @NotNull ItemStack extracted, @Nullable EntityPlayer player,
                                               boolean deduct) {
        boolean isToolbelt = extracted.getItem() instanceof ItemGTToolbelt;
        if (isToolbelt) {
            configureWorkbenchToolbelt(extracted);
            ItemGTToolbelt.setCraftingSlot(-1, null);
        }
        try {
            return isCandidateValid(recipe, craftingIndex, extracted, 1);
        } finally {
            if (isToolbelt) {
                ItemGTToolbelt.setCraftingSlot(-1, null);
            }
        }
    }

    private boolean isCandidateValid(@NotNull IRecipe recipe, int craftingIndex, @NotNull ItemStack candidate,
                                     int uses) {
        if (candidate.isEmpty()) return false;
        if (recipe instanceof IShapedRecipe && compactedIndexes.containsKey(craftingIndex)) {
            if (!cachedRecipeData.canIngredientApply(compactedIndexes.get(craftingIndex), candidate)) return false;
        } else if (recipe.getIngredients().stream().noneMatch(ing -> ing != Ingredient.EMPTY && ing.apply(candidate))) {
            return false;
        }
        if (recipe instanceof FluidReplaceRecipe fluidReplace) {
            IFluidHandlerItem cap = candidate.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (cap != null && !fluidReplace.canReplaceContainer(candidate)) return false;
        }
        if (!(candidate.getItem().hasContainerItem(candidate) && candidate.getItem() instanceof IGTTool) ||
                hasSufficientToolDurability(candidate, uses)) return true;
        return isCreativePreview();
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
        if (player.capabilities.isCreativeMode) {
            toGive = GTTransferUtils.insertItem(mainInventory(player.inventory), toGive, false);
        } else {
            player.inventory.addItemStackToInventory(toGive);
        }
        if (!toGive.isEmpty()) player.dropItem(toGive, false);
    }

    private Map<ItemStack, IntSet> buildLookupMap(@NotNull TransactionalItemStorage storage) {
        int slots = storage.getSlots();
        Map<ItemStack, IntSet> map = new Object2ObjectOpenCustomHashMap<>(this.strategy);
        for (int i = 0; i < slots; i++) {
            ItemStack curStack = storage.getStackInSlot(i);
            if (curStack.isEmpty()) continue;
            IntSet slotSet = map.get(curStack);
            if (slotSet == null) {
                map.put(GTUtility.copy(1, curStack), slotSet = new IntArraySet());
            }
            slotSet.add(i);
        }
        return map;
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
        TransactionContext current = Transaction.getCurrentUnsafe();
        boolean inActiveTx = current != null && activeRound != null && !activeRound.outerTx.isClosed();
        if (current == null && snapshotDirty) {
            refreshStackMap();
        }
        TransactionalItemStorage storage = inActiveTx ? activeRound.storage :
                TransactionalItemStorage.of(availableHandlers);
        Map<ItemStack, IntSet> lookupMap = inActiveTx ? buildLookupMap(storage) : this.stackLookupMap;
        try (Transaction probe = Transaction.openNested(current)) {
            ItemStack sub = findSubstitute(craftingIndex, stack, storage, probe, currentCraftingPlayer(), true, null,
                    lookupMap);
            if (sub.getItem() instanceof ItemGTToolbelt toolbelt) {
                toolbelt.configureCraftingSelection(sub, null, false);
            }
            return sub;
        }
    }

    private ItemStack findSubstitute(int craftingIndex, ItemStack stack,
                                     @Nullable TransactionalItemStorage storage,
                                     @Nullable TransactionContext tx,
                                     @Nullable EntityPlayer player) {
        return findSubstitute(craftingIndex, stack, storage, tx, player, true, null, this.stackLookupMap);
    }

    private ItemStack findSubstitute(int craftingIndex, ItemStack stack,
                                     @Nullable TransactionalItemStorage storage,
                                     @Nullable TransactionContext tx,
                                     @Nullable EntityPlayer player,
                                     boolean allowToolbelt,
                                     int @Nullable [] outMatchedSlot) {
        return findSubstitute(craftingIndex, stack, storage, tx, player, allowToolbelt, outMatchedSlot,
                this.stackLookupMap);
    }

    private ItemStack findSubstitute(int craftingIndex, ItemStack stack,
                                     @Nullable TransactionalItemStorage storage,
                                     @Nullable TransactionContext tx,
                                     @Nullable EntityPlayer player,
                                     boolean allowToolbelt,
                                     int @Nullable [] outMatchedSlot,
                                     @NotNull Map<ItemStack, IntSet> lookupMap) {
        Object2BooleanMap<ItemStack> map = replaceAttemptMap.computeIfAbsent(craftingIndex,
                (m) -> new Object2BooleanOpenCustomHashMap<>(ItemStackHashStrategy.comparingAllButCount()));

        ItemStack substitute = ItemStack.EMPTY;

        var recipe = getCachedRecipe();
        if (recipe == null) return ItemStack.EMPTY;
        int index = compactedIndexes.get(craftingIndex);

        // 遍历 lookupMap 的物品类型集合而非所有库存槽位，减少重复检查
        for (var entry : lookupMap.entrySet()) {
            var itemStack = entry.getKey();
            if (itemStack.isEmpty() || this.strategy.equals(itemStack, stack)) continue;
            if (!allowToolbelt && itemStack.getItem() instanceof ItemGTToolbelt) continue;
            if (canSkipSubstituteGroup(recipe, craftingIndex, index, itemStack)) continue;

            if (storage != null && tx != null && itemStack.getItem() instanceof ItemGTToolbelt) {
                ItemStack previousResult = recipe.getCraftingResult(craftingMatrix);
                for (int invSlot : entry.getValue()) {
                    try (Transaction probe = tx.openNested()) {
                        ItemStack candidate = storage.extract(invSlot, 1, probe);
                        if (candidate.isEmpty() || !(candidate.getItem() instanceof ItemGTToolbelt) ||
                                !validateExtractedCandidate(recipe, craftingIndex, invSlot, candidate, player, false)) {
                            continue;
                        }
                        craftingMatrix.setInventorySlotContents(craftingIndex, candidate);
                        try {
                            ItemStack matrixCandidate = craftingMatrix.getStackInSlot(craftingIndex);
                            configureWorkbenchToolbelt(matrixCandidate);
                            var newResult = recipe.getCraftingResult(craftingMatrix);
                            if ((cachedRecipeData.matches(craftingMatrix, world) &&
                                    ItemStack.areItemStacksEqual(newResult, previousResult)) ||
                                    recipe instanceof ShapedOreEnergyTransferRecipe) {
                                if (outMatchedSlot != null) outMatchedSlot[0] = invSlot;
                                return matrixCandidate;
                            }
                        } finally {
                            craftingMatrix.setInventorySlotContents(craftingIndex, stack);
                        }
                    }
                }
                continue;
            }

            ItemStack candidate = (storage != null && tx != null) ?
                    pickFromStorage(storage, tx, recipe, craftingIndex, itemStack, player, null, false, lookupMap) :
                    itemStack;
            if (candidate.isEmpty()) continue;

            boolean isToolbelt = candidate.getItem() instanceof ItemGTToolbelt;
            if (isToolbelt) {
                if (candidate == itemStack) {
                    candidate = candidate.copy();
                }
                configureWorkbenchToolbelt(candidate);
            }
            boolean cacheable = !isToolbelt;
            boolean matchedPreviously = false;
            if (cacheable && map.containsKey(candidate)) {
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
                    if (cacheable) map.put(GTUtility.copy(1, candidate), false);
                    continue;
                }
            }

            ItemStack previousResult = recipe.getCraftingResult(craftingMatrix);

            craftingMatrix.setInventorySlotContents(craftingIndex, candidate);
            if (isToolbelt) {
                configureWorkbenchToolbelt(craftingMatrix.getStackInSlot(craftingIndex));
            }
            var newResult = recipe.getCraftingResult(craftingMatrix);
            if ((cachedRecipeData.matches(craftingMatrix, world) &&
                    ItemStack.areItemStacksEqual(newResult, previousResult)) ||
                    recipe instanceof ShapedOreEnergyTransferRecipe) {
                craftingMatrix.setInventorySlotContents(craftingIndex, stack);
                if (cacheable) map.put(GTUtility.copy(1, candidate), true);
                substitute = candidate;
                break;
            }
            if (cacheable) map.put(GTUtility.copy(1, candidate), false);
            craftingMatrix.setInventorySlotContents(craftingIndex, stack);
        }
        return substitute;
    }

    private boolean canSkipSubstituteGroup(@NotNull IRecipe recipe, int craftingIndex, int compactedIndex,
                                           @NotNull ItemStack key) {
        if (key.getItem() instanceof ItemGTToolbelt) return false;
        if (recipe instanceof IShapedRecipe) {
            Class<?> type = recipe.getClass();
            if (type != ShapedRecipes.class && type != ShapedOreRecipe.class && type != GTShapedOreRecipe.class) {
                return false;
            }
            if (!compactedIndexes.containsKey(craftingIndex)) return false;
            Ingredient ing = getCompactedIngredient(recipe, compactedIndex);
            if (ing == null || (ing.getClass() != Ingredient.class && ing.getClass() != OreIngredient.class)) {
                return false;
            }
            return !ing.apply(key);
        }
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) return false;
        for (Ingredient ing : ingredients) {
            if (ing == Ingredient.EMPTY) continue;
            if (ing.getClass() != Ingredient.class && ing.getClass() != OreIngredient.class) {
                return false;
            }
            if (ing.apply(key)) return false;
        }
        return true;
    }

    private static @Nullable Ingredient getCompactedIngredient(@NotNull IRecipe recipe, int compactedIndex) {
        if (compactedIndex < 0) return null;
        int seen = 0;
        for (Ingredient ing : recipe.getIngredients()) {
            if (ing == Ingredient.EMPTY) continue;
            if (seen == compactedIndex) return ing;
            seen++;
        }
        return null;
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
            sentMissingSlots = 0;
            syncToClient(RESET_INGREDIENTS);
            return;
        }

        refreshStackMap();
        probeInputs(true, null);
        int missing = 0;
        for (int slot = 0; slot < inputSlots.length; slot++) {
            if (inputSlots[slot] != null && !inputSlots[slot].hasIngredients) missing |= 1 << slot;
        }
        int changed = (init ? 0 : sentMissingSlots) ^ missing;
        if (changed != 0) {
            int current = missing;
            syncToClient(UPDATE_INGREDIENTS, buffer -> {
                buffer.writeByte(Integer.bitCount(changed));
                for (int bits = changed; bits != 0; bits &= bits - 1) {
                    int slot = Integer.numberOfTrailingZeros(bits);
                    buffer.writeByte(slot);
                    buffer.writeBoolean((current & (1 << slot)) == 0);
                }
            });
        }
        sentMissingSlots = missing;
    }

    public boolean missingTargetIngredient(CraftingChainSolver.ChainResult plan) {
        return activeRound == null && !snapshotDirty &&
                CraftingChainAlternatives.missingTargetIngredient(plan.steps, stackLookupMap, lastSnapshot,
                        this::slotSupplyCount);
    }

    private int slotSupplyCount(int slot, int demand) {
        if (slot < 0 || slot >= lastSnapshot.length) return 0;
        ItemStack snap = lastSnapshot[slot];
        int best = snap.getCount();
        if (best >= demand) return best;
        var storage = supplyView;
        if (storage == null) {
            storage = TransactionalItemStorage.of(availableHandlers);
            supplyView = storage;
        }
        if (slot < storage.getSlots()) {
            ItemStack live = storage.getStackInSlot(slot);
            if (!live.isEmpty() && this.strategy.equals(live, snap)) {
                best = Math.max(best, live.getCount());
                if (best >= demand) return best;
            }
        }
        if (slot < availableHandlers.getSlots()) {
            ItemStack sim = availableHandlers.extractItem(slot, demand, true);
            if (!sim.isEmpty() && this.strategy.equals(sim, snap)) {
                best = Math.max(best, sim.getCount());
            }
        }
        return best;
    }

    public boolean canCraftDirectlyInstead() {
        InventoryCrafting inputs = new InventoryCrafting(new DummyContainer(), 3, 3);
        if (!probeInputs(false, inputs) || !cachedRecipeData.matches(inputs, world)) return false;
        for (int i = 0; i < 9; i++) {
            if (!strategy.equals(craftingMatrix.getStackInSlot(i), inputs.getStackInSlot(i))) return true;
        }
        return false;
    }

    public CraftingChainSolver.ChainResult trySubstituteChain(CraftingChainSolver.ChainResult plan,
                                                             @Nullable IItemHandler overflow) {
        var steps = plan.steps;
        if (steps.size() < 2) return plan;
        var target = steps.get(steps.size() - 1);
        var dependencies = steps.subList(0, steps.size() - 1);
        var mode = CraftingPreview.forPlayer(currentCraftingPlayer());
        EntityPlayer player = ForgeHooks.getCraftingPlayer();
        ForgeHooks.setCraftingPlayer(null);
        try {
            var probe = new CraftingRecipeLogic(world, availableHandlers, new ItemStackHandler(9));
            var result = probe.previewChain(dependencies, target, overflow, mode, plan);
            if (result == null) {
                result = CraftingChainAlternatives.tryReduced(dependencies, craftingMatrix,
                        rest -> probe.previewChain(rest, target, overflow, mode, null));
            }
            return result == null ? plan : result;
        } finally {
            ForgeHooks.setCraftingPlayer(player);
        }
    }

    private @Nullable CraftingChainSolver.ChainResult previewChain(
            List<CraftingChainSolver.ChainStep> steps, CraftingChainSolver.ChainStep target,
            @Nullable IItemHandler overflow, CraftingPreview mode,
            @Nullable CraftingChainSolver.ChainResult noProgress) {
        try (CraftingRoundSession session = new CraftingRoundSession()) {
            activeRound = session;
            snapshotDirty = true;
            session.preview = mode;
            int budget = MAX_SHIFT_CRAFT;
            List<CraftingChainSolver.ChainStep> selected = new ArrayList<>(steps.size() + 1);
            for (int i = 0; i <= steps.size(); i++) {
                var step = i == steps.size() ? target : steps.get(i);
                for (int slot = 0; slot < 9; slot++) {
                    craftingMatrix.setInventorySlotContents(slot, step.recipe.getCraftingMatrixSlot(slot));
                }
                cachedRecipeData.setRecipe(step.matchedRecipe);
                replaceAttemptMap.clear();
                if (!isRecipeValid()) return null;
                if (i == steps.size()) {
                    // No input changed. Removing or reducing these failed steps cannot enable another one.
                    if (selected.isEmpty()) return noProgress;
                    refreshStackMap();
                    var inputs = new InventoryCrafting(new DummyContainer(), 3, 3);
                    if (!probeInputs(false, inputs) || !step.matchedRecipe.matches(inputs, world)) return null;
                    selected.add(step);
                    return new CraftingChainSolver.ChainResult(selected, Collections.emptyMap(), true);
                }
                int made = 0;
                while (made < step.count) {
                    if (budget-- == 0) return null;
                    if (consumeChainRecipe(overflow).isEmpty()) break;
                    made++;
                }
                if (made == step.count) {
                    selected.add(step);
                } else {
                    if (step.hasDependencies && (made > 0 ||
                            !selected.isEmpty() && selected.get(selected.size() - 1).depth > step.depth)) return null;
                    if (made > 0) selected.add(CraftingChainAlternatives.partialBatch(step, made));
                }
            }
            return null;
        } finally {
            activeRound = null;
        }
    }

    private boolean probeInputs(boolean updateSlots, @Nullable InventoryCrafting inputs) {
        IRecipe recipe = getCachedRecipe();
        if (recipe == null) return false;
        if (this.activeRound != null) {
            try (Transaction probe = this.activeRound.outerTx.openNested()) {
                return simulateRecipePlan(this.activeRound.storage, probe, recipe, inputs, null, updateSlots);
            }
        }
        TransactionalItemStorage storage = TransactionalItemStorage.of(availableHandlers);
        try (Transaction tx = Transaction.openOuter()) {
            return simulateRecipePlan(storage, tx, recipe, inputs, null, updateSlots);
        }
    }

    /**
     * Searches available handlers and adds the stack and slots the stack lookup map. 使用增量变化检测：通过快照比较判断库存是否变化，未变化时跳过重建。
     */
    public void refreshStackMap() {
        if (this.activeRound != null) {
            // A failed preview step discarded its nested transaction. Reuse the index until a step succeeds.
            if (activeRound.preview != null && !snapshotDirty) return;
            TransactionalItemStorage liveStorage = this.activeRound.storage;
            int liveSlots = liveStorage.getSlots();
            stackLookupMap.clear();
            for (int i = 0; i < liveSlots; i++) {
                ItemStack curStack = liveStorage.getStackInSlot(i);
                if (curStack.isEmpty()) continue;
                IntSet slotSet = stackLookupMap.get(curStack);
                if (slotSet == null) {
                    stackLookupMap.put(GTUtility.copy(1, curStack), slotSet = new IntArraySet());
                }
                slotSet.add(i);
            }
            this.snapshotDirty = activeRound.preview == null;
            return;
        }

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
