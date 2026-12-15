package gregtech.common.mui.widget.workbench;

import gregtech.client.utils.RenderUtil;
import gregtech.common.metatileentities.workbench.CraftingChainSolver;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.integration.recipeviewer.RecipeViewerIngredientProvider;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public class CraftingOutputSlot extends Widget<CraftingOutputSlot> implements Interactable,
                                                                              RecipeViewerIngredientProvider {

    private static final int MOUSE_CLICK = 2;
    private static final int SYNC_CHAIN_MISSING = 6;
    private final CraftingSlotSH syncHandler;

    public CraftingOutputSlot(IntSyncValue amountCrafted, IWorkbenchHolder workbench) {
        this.syncHandler = new CraftingSlotSH(amountCrafted, workbench);
        setSyncHandler(this.syncHandler);
        tooltipAutoUpdate(true);
        tooltipBuilder(tooltip -> {
            if (!isSynced()) return;
            ItemStack stack = this.syncHandler.getOutputStack();
            if (stack.isEmpty()) return;
            tooltip.addFromItem(stack);
            // 合成链缺失材料提示
            var missing = this.syncHandler.getClientMissingItems();
            if (!missing.isEmpty()) {
                tooltip.addLine(IKey.EMPTY);
                tooltip.addLine(IKey.lang("gregtech.workbench.chain_missing_header").style(TextFormatting.GOLD));
                for (var entry : missing.entrySet()) {
                    String itemName = entry.getKey().getDisplayName();
                    int count = entry.getValue();
                    tooltip.addLine(IKey.str(TextFormatting.RED + "  " + itemName + " x" + count));
                }
            }
        });
    }

    @Override
    public boolean isValidSyncHandler(SyncHandler syncHandler) {
        return syncHandler instanceof CraftingSlotSH;
    }

    @Override
    public @NotNull Result onMousePressed(int mouseButton) {
        MouseData mouseData = MouseData.create(mouseButton);
        // if there's a valid recipe, then the output slot should not be empty
        if (!getIngredient().isEmpty())
            this.syncHandler.syncToServer(MOUSE_CLICK, mouseData::writeToPacket);
        return Result.SUCCESS;
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        ItemStack itemstack = this.syncHandler.getOutputStack();
        RenderUtil.drawItemStack(itemstack, 1, 1, true);
        RenderUtil.handleSlotOverlay(this, widgetTheme);
    }

    @Override
    public void drawForeground(ModularGuiContext context) {
        RichTooltip tooltip = getTooltip();
        if (tooltip != null && isHoveringFor(tooltip.getShowUpTimer())) {
            tooltip.draw(getContext(), this.syncHandler.getOutputStack());
        }
    }

    @Override
    public @NotNull ItemStack getIngredient() {
        return this.syncHandler.getOutputStack();
    }

    protected static class CraftingSlotSH extends SyncHandler {

        private final IWorkbenchHolder workbench;
        private final CraftingRecipeLogic recipeLogic;
        private final CraftingOutputMS slot;
        private final CraftingChainSolver chainSolver = new CraftingChainSolver();

        private final List<ModularSlot> shiftClickSlots = new ArrayList<>();
        private boolean shiftSlotsCollected;

        // ==================== 合成链缺失材料同步 ====================
        private static final int CHAIN_SOLVE_INTERVAL = 10;
        /** 服务端：上一次同步的缺失材料缓存，用于变化检测 */
        private Map<ItemStack, Integer> cachedMissingItems = Collections.emptyMap();
        /** 客户端：从服务端同步过来的缺失材料列表 */
        @SideOnly(Side.CLIENT)
        private Map<ItemStack, Integer> clientMissingItems;
        /** 节流计数器：距离上次求解的 tick 数 */
        private int tickSinceLastSolve = CHAIN_SOLVE_INTERVAL;
        /** 上次求解时的配方版本号 */
        private int lastRecipeVersion = -1;

        public CraftingSlotSH(IntSyncValue amountCrafted, IWorkbenchHolder workbench) {
            this.workbench = workbench;
            this.slot = new CraftingOutputMS(amountCrafted, workbench);
            this.recipeLogic = slot.recipeLogic;
        }

        @Override
        public void init(String key, PanelSyncManager syncManager) {
            super.init(key, syncManager);
            this.shiftClickSlots.clear();
            this.shiftSlotsCollected = false;
        }

        private void ensureShiftClickSlotsCollected() {
            if (this.shiftSlotsCollected) {
                return;
            }
            PanelSyncManager syncManager = getSyncManager();
            if (syncManager == null) {
                return;
            }
            this.shiftSlotsCollected = true;
            syncManager.getSlotGroups().stream()
                    .filter(SlotGroup::allowShiftTransfer)
                    .sorted(Comparator.comparingInt(SlotGroup::getShiftClickPriority))
                    .forEach(slotGroup -> {
                        for (Slot slot : slotGroup.getSlots()) {
                            if (slot instanceof ModularSlot modularSlot) {
                                this.shiftClickSlots.add(modularSlot);
                            }
                        }
                    });
        }

        @Override
        public void detectAndSendChanges(boolean init) {
            // 节流：配方版本变化时立即求解，否则最多每 CHAIN_SOLVE_INTERVAL tick 求解一次
            int currentVersion = this.slot.recipeMemory.getRecipeVersion();
            boolean versionChanged = currentVersion != lastRecipeVersion;
            tickSinceLastSolve++;

            if (!init && !versionChanged && tickSinceLastSolve < CHAIN_SOLVE_INTERVAL) {
                return;
            }

            lastRecipeVersion = currentVersion;
            tickSinceLastSolve = 0;

            Map<ItemStack, Integer> currentMissing = solveChainMissingItems();
            if (init || !CraftingChainSolver.missingMapsEqual(cachedMissingItems, currentMissing)) {
                cachedMissingItems = currentMissing;
                syncToClient(SYNC_CHAIN_MISSING, buf -> {
                    buf.writeVarInt(currentMissing.size());
                    for (var entry : currentMissing.entrySet()) {
                        NetworkUtils.writeItemStack(buf, entry.getKey());
                        buf.writeVarInt(entry.getValue());
                    }
                });
            }
        }

        /**
         * 求解合成链并返回缺失材料 Map（不执行任何合成）。
         */
        private Map<ItemStack, Integer> solveChainMissingItems() {
            if (!recipeLogic.isRecipeValid()) return Collections.emptyMap();

            if (this.slot.recipeMemory.getAllRecipes().isEmpty()) return Collections.emptyMap();
            var result = solveChainResult(true);
            return result == null ? Collections.emptyMap() : result.missingItems;
        }

        /**
         * 获取客户端缓存的合成链缺失材料（仅客户端调用）。
         */
        @SideOnly(Side.CLIENT)
        public Map<ItemStack, Integer> getClientMissingItems() {
            return clientMissingItems != null ? clientMissingItems : Collections.emptyMap();
        }

        @Override
        public void readOnServer(int id, PacketBuffer buf) {
            if (id == MOUSE_CLICK) {
                EntityPlayer player = getSyncManager().getPlayer();
                ForgeHooks.setCraftingPlayer(player);
                try {
                    var data = MouseData.readPacket(buf);

                    if (!workbench.refreshConnectedInventoryForClick()) {
                        return;
                    }
                    ensureShiftClickSlotsCollected();
                    refreshShiftViewHandlers();
                    var availableHandlers = workbench.getAvailableHandlers();
                    if (recipeLogic.getAvailableHandlers() != availableHandlers) {
                        recipeLogic.updateInventory(availableHandlers);
                    }
                    if (!recipeLogic.isRecipeValid() || (!data.shift && !this.slot.canTakeStack(player))) return;
                    var chainResult = solveChainResult(false);
                    if (chainResult == null || !chainResult.canExecute) {
                        return;
                    }

                    var chainSteps = solveChainDependencies(chainResult);
                    IItemHandler playerHandler = resolvePlayerInventoryHandler(player);
                    if (data.shift) {
                        List<CraftingRecipeLogic.ShiftTransferSlot> shiftSlots = buildShiftTransferSlots();
                        recipeLogic.performShiftCraftChainBatch(chainSteps, shiftSlots, playerHandler, () -> {
                            var loopChainResult = solveChainResult(false);
                            if (loopChainResult == null || !loopChainResult.canExecute) {
                                return null;
                            }
                            return solveChainDependencies(loopChainResult);
                        }, crafted -> handleItemCraft(crafted, player));
                    } else {
                        ItemStack craftedResult = recipeLogic.executeChainCraftRound(
                                chainSteps, playerHandler, res -> canTakeResultOnCursor(player, res));
                        if (!craftedResult.isEmpty()) {
                            handleItemCraft(craftedResult, player, true);
                        }
                    }
                } finally {
                    ForgeHooks.setCraftingPlayer(null);
                }
                // A following vanilla click can update the slot cache with set-slot packets suppressed.
                player.openContainer.detectAndSendChanges();
                if (player.openContainer instanceof WorkbenchContainer container) {
                    container.armCraftSync(player);
                }
            }
        }

        /**
         * 求解合成链，返回前置步骤列表（不包含目标配方本身）。
         * 此方法只做求解，不执行任何合成，结果可在 shift 连续合成中复用。
         */
        @Nullable
        private CraftingChainSolver.ChainResult solveChainResult(boolean preview) {
            var currentRecipe = createCurrentRecipe();
            if (currentRecipe == null) return null;
            recipeLogic.refreshStackMap();
            var result = chainSolver.solve(
                    currentRecipe, this.slot.recipeMemory.getAllRecipes(),
                    recipeLogic.getAvailableHandlers(),
                    getSyncManager().getPlayer().world,
                    recipeLogic::countItemInInventory);
            if (result.canExecute || result.missingItems.isEmpty()) return result;
            if (preview && recipeLogic.missingTargetIngredient(result)) return result;

            if (result.steps.size() > 1) {
                var inventory = resolvePlayerInventoryHandler(getSyncManager().getPlayer());
                var chain = recipeLogic.trySubstituteChain(result, inventory);
                if (chain.canExecute) return chain;
            }
            if (recipeLogic.canCraftDirectlyInstead()) {
                return new CraftingChainSolver.ChainResult(Collections.emptyList(), Collections.emptyMap(), true);
            }
            return result;
        }

        private List<CraftingChainSolver.ChainStep> solveChainDependencies(CraftingChainSolver.ChainResult result) {
            if (result.steps.size() <= 1) return Collections.emptyList();

            // Exclude the last step (the target recipe itself), keep only dependency steps.
            return result.steps.subList(0, result.steps.size() - 1);
        }

        /**
         * 根据当前合成网格内容创建一个虚拟 MemorizedRecipe。
         */
        @Nullable
        private CraftingRecipeMemory.MemorizedRecipe createCurrentRecipe() {
            ItemStack outputStack = getOutputStack();
            if (outputStack.isEmpty()) return null;

            var recipe = CraftingRecipeMemory.MemorizedRecipe.createVirtual(
                    recipeLogic.getCraftingMatrix(), outputStack);
            return recipe;
        }

        private void refreshShiftViewHandlers() {
            Set<InventoryViewHandler> refreshed = null;
            for (ModularSlot toSlot : this.shiftClickSlots) {
                if (!toSlot.isEnabled() || toSlot.isPhantom()) {
                    continue;
                }
                IItemHandler handler = toSlot.getItemHandler();
                if (handler instanceof InventoryViewHandler viewHandler) {
                    if (refreshed == null) {
                        refreshed = Collections.newSetFromMap(new IdentityHashMap<>());
                    }
                    if (refreshed.add(viewHandler)) {
                        viewHandler.refreshStructureIfSizeChanged();
                    }
                }
            }
        }

        private List<CraftingRecipeLogic.ShiftTransferSlot> buildShiftTransferSlots() {
            return CraftingOutputSlot.buildShiftTransferSlots(this.shiftClickSlots,
                    this.workbench.getConnectedInventory());
        }

        @Nullable
        private IItemHandler resolvePlayerInventoryHandler(@Nullable EntityPlayer player) {
            for (ModularSlot toSlot : this.shiftClickSlots) {
                if (ModularSlot.isPlayerSlot(toSlot)) {
                    return toSlot.getItemHandler();
                }
            }
            return player != null ? new PlayerMainInvWrapper(player.inventory) : null;
        }

        private static boolean canTakeResultOnCursor(@NotNull EntityPlayer player, @NotNull ItemStack craftedResult) {
            if (craftedResult.isEmpty()) {
                return false;
            }
            ItemStack curStack = player.inventory.getItemStack();
            if (curStack.isEmpty()) {
                return true;
            }
            return ItemHandlerHelper.canItemStacksStack(curStack, craftedResult) &&
                    curStack.getCount() + craftedResult.getCount() <= craftedResult.getMaxStackSize();
        }

        private boolean insertStack(ItemStack fromStack, ModularSlot toSlot, boolean simulate) {
            ItemStack toStack = toSlot.getStack().copy();
            int maxSize = Math.min(toSlot.getItemStackLimit(fromStack), fromStack.getMaxStackSize());
            if (ItemHandlerHelper.canItemStacksStack(fromStack, toStack)) {
                int room = maxSize - toStack.getCount();
                if (room <= 0) return false;
                int move = Math.min(room, fromStack.getCount());
                fromStack.shrink(move);
                if (!simulate) {
                    toStack.grow(move);
                    toSlot.putStack(toStack);
                }
                return fromStack.isEmpty();
            } else if (toStack.isEmpty()) {
                int move = Math.min(maxSize, fromStack.getCount());
                if (move <= 0) return false;
                ItemStack moved = fromStack.splitStack(move);
                if (!simulate) {
                    toSlot.putStack(moved);
                }
                return fromStack.isEmpty();
            }
            return false;
        }

        public boolean quickTransfer(ItemStack fromStack, boolean simulate) {
            if (fromStack.isEmpty()) return true;
            ensureShiftClickSlotsCollected();
            ItemStack target = simulate ? fromStack.copy() : fromStack;
            List<ModularSlot> emptySlots = new ArrayList<>();
            for (ModularSlot toSlot : this.shiftClickSlots) {
                if (toSlot.isEnabled() && !toSlot.isPhantom() && toSlot.isItemValid(target)) {
                    if (toSlot.getStack().isEmpty()) {
                        emptySlots.add(toSlot);
                        continue;
                    }
                    if (insertStack(target, toSlot, simulate)) return true;
                }
            }
            for (ModularSlot emptySlot : emptySlots) {
                if (insertStack(target, emptySlot, simulate)) return true;
            }
            return target.isEmpty();
        }

        @Override
        public void readOnClient(int id, PacketBuffer buf) {
            if (id == SYNC_CHAIN_MISSING) {
                int size = buf.readVarInt();
                Object2IntLinkedOpenCustomHashMap<ItemStack> missing = CraftingChainSolver.createMissingItemsMap();
                for (int i = 0; i < size; i++) {
                    ItemStack stack = NetworkUtils.readItemStack(buf);
                    int count = buf.readVarInt();
                    missing.put(stack, count);
                }
                clientMissingItems = missing;
            }
        }

        private void deliverResultToCursor(@NotNull EntityPlayer player, @NotNull ItemStack craftedResult) {
            if (!canTakeResultOnCursor(player, craftedResult)) {
                CraftingRecipeLogic.giveOrDropToPlayer(player, craftedResult);
                return;
            }
            ItemStack curStack = player.inventory.getItemStack();
            ItemStack toSync = craftedResult.copy();
            if (!curStack.isEmpty()) {
                int combined = curStack.getCount() + craftedResult.getCount();
                toSync.setCount(Math.min(combined, craftedResult.getMaxStackSize()));
            }
            // Authoritatively updates player.inventory.setItemStack on server and sends one-way S2C cursor sync.
            getSyncManager().setCursorItem(toSync);
        }

        public ItemStack getOutputStack() {
            return slot.getStack();
        }

        public void handleItemCraft(ItemStack craftedStack, EntityPlayer player) {
            handleItemCraft(craftedStack, player, false, false);
        }

        private void handleItemCraft(ItemStack craftedStack, EntityPlayer player, boolean toCursor) {
            handleItemCraft(craftedStack, player, toCursor, true);
        }

        private void handleItemCraft(ItemStack craftedStack, EntityPlayer player, boolean toCursor,
                                     boolean invokeOnCrafting) {
            if (invokeOnCrafting) {
                craftedStack.onCrafting(player.world, player, 1);
            }
            if (toCursor) deliverResultToCursor(player, craftedStack);

            var inventoryCrafting = recipeLogic.getCraftingMatrix();

            // if we're not simulated, fire the event, unlock recipe and add crafted items, and play sounds
            FMLCommonHandler.instance().firePlayerCraftingEvent(player, craftedStack, inventoryCrafting);

            var cachedRecipe = recipeLogic.getCachedRecipe();
            if (cachedRecipe != null) {
                if (!cachedRecipe.isDynamic()) {
                    player.unlockRecipes(Lists.newArrayList(cachedRecipe));
                }
                ItemStack resultStack = cachedRecipe.getCraftingResult(inventoryCrafting);
                this.slot.notifyRecipePerformed(resultStack);
            }
        }
    }

    private static final class DefaultSlotFilterHolder {

        static final Predicate<ItemStack> DEFAULT = new ModularSlot(new ItemStackHandler(1), 0).getFilter();
        static final Predicate<ItemStack> RESET = new ModularSlot(new ItemStackHandler(1), 0).filter(null).getFilter();
    }

    private static boolean hasNoCustomFilter(@NotNull ModularSlot toSlot) {
        if (!toSlot.isCanPut()) {
            return false;
        }
        Predicate<ItemStack> filter = toSlot.getFilter();
        return filter == DefaultSlotFilterHolder.DEFAULT || filter == DefaultSlotFilterHolder.RESET;
    }

    public static List<CraftingRecipeLogic.ShiftTransferSlot> buildShiftTransferSlots(
            @NotNull List<ModularSlot> shiftClickSlots,
            @Nullable IItemHandler connected) {
        List<CraftingRecipeLogic.ShiftTransferSlot> targets = new ArrayList<>(shiftClickSlots.size());
        for (ModularSlot toSlot : shiftClickSlots) {
            if (!toSlot.isEnabled() || toSlot.isPhantom()) {
                continue;
            }
            IItemHandler handler = toSlot.getItemHandler();
            int slotIndex = toSlot.getSlotIndex();
            if (handler instanceof InventoryViewHandler viewHandler) {
                int backingSlot = viewHandler.getBackingSlot(slotIndex);
                if (backingSlot < 0 || connected == null || backingSlot >= connected.getSlots()) {
                    continue;
                }
                boolean unconditional = !viewHandler.isInteractionLocked() &&
                        (toSlot.getClass() == InventoryViewSlot.class || toSlot.getClass() == ModularSlot.class) &&
                        hasNoCustomFilter(toSlot);
                targets.add(new CraftingRecipeLogic.ShiftTransferSlot(
                        connected,
                        backingSlot,
                        connected.getSlotLimit(backingSlot),
                        stack -> connected.getSlotLimit(backingSlot),
                        stack -> toSlot.isCanPut() && !stack.isEmpty() &&
                                toSlot.getFilter().test(stack) &&
                                backingSlot < connected.getSlots() &&
                                connected.isItemValid(backingSlot, stack),
                        toSlot::putStack,
                        unconditional));
                continue;
            }
            if (handler == null || slotIndex < 0 || slotIndex >= handler.getSlots()) {
                continue;
            }
            // Avoid Forge SlotItemHandler.getItemStackLimit / isItemValid destructive setStackInSlot(EMPTY) probes on
            // plain ModularSlot while still honoring custom ModularSlot subclasses that override those hooks.
            boolean plainModularSlot = toSlot.getClass() == ModularSlot.class;
            ToIntFunction<ItemStack> limitFunc = plainModularSlot ?
                    stack -> toSlot.isIgnoreMaxStackSize() ?
                            toSlot.getSlotStackLimit() :
                            Math.min(toSlot.getSlotStackLimit(), stack.getMaxStackSize()) :
                    toSlot::getItemStackLimit;
            Predicate<ItemStack> validator = plainModularSlot ?
                    stack -> toSlot.isCanPut() && !stack.isEmpty() &&
                            toSlot.getFilter().test(stack) &&
                            slotIndex < handler.getSlots() &&
                            handler.isItemValid(slotIndex, stack) :
                    toSlot::isItemValid;
            targets.add(new CraftingRecipeLogic.ShiftTransferSlot(
                    handler, slotIndex, toSlot.getSlotStackLimit(), limitFunc,
                    validator, toSlot::putStack, plainModularSlot && hasNoCustomFilter(toSlot)));
        }
        return targets;
    }

    protected static class CraftingOutputMS extends ModularSlot {

        private final IntSyncValue amountCrafted;
        private final CraftingRecipeLogic recipeLogic;
        private final CraftingRecipeMemory recipeMemory;
        private final IItemHandler craftingGrid;

        public CraftingOutputMS(IntSyncValue amountCrafted, IWorkbenchHolder workbench) {
            super(new InventoryWrapper(
                    workbench.getCraftingRecipeLogic().getCraftingResultInventory(),
                    workbench.getCraftingRecipeLogic()), 0);
            this.amountCrafted = amountCrafted;
            this.recipeLogic = workbench.getCraftingRecipeLogic();
            this.recipeMemory = workbench.getRecipeMemory();
            this.craftingGrid = workbench.getCraftingGrid();
        }

        @Override
        public boolean canTakeStack(EntityPlayer playerIn) {
            ItemStack curStack = playerIn.inventory.getItemStack();
            if (curStack.isEmpty()) return true;

            ItemStack outStack = getStack();
            if (ItemHandlerHelper.canItemStacksStack(curStack, outStack)) {
                int combined = curStack.getCount() + outStack.getCount();
                return combined <= outStack.getMaxStackSize();
            } else {
                return false;
            }
        }

        public void notifyRecipePerformed(ItemStack stack) {
            this.amountCrafted.setValue(this.amountCrafted.getValue() + stack.getCount(), true, true);
            this.recipeMemory.notifyRecipePerformed(this.craftingGrid, stack);
        }

        @Override
        public void putStack(@NotNull ItemStack stack) {
            super.putStack(getStack());
        }

        @Override
        public @NotNull ItemStack decrStackSize(int amount) {
            return getStack();
        }
    }

    private static class InventoryWrapper implements IItemHandlerModifiable {

        private final IInventory inventory;
        private final CraftingRecipeLogic recipeLogic;

        private InventoryWrapper(IInventory inventory, CraftingRecipeLogic recipeLogic) {
            this.inventory = inventory;
            this.recipeLogic = recipeLogic;
        }

        @Override
        public int getSlots() {
            return inventory.getSizeInventory();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return inventory.getStackInSlot(slot).copy();
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return inventory.getStackInSlot(slot);
        }

        @Override
        public int getSlotLimit(int slot) {
            return inventory.getInventoryStackLimit();
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (!recipeLogic.isRecipeValid()) {
                inventory.setInventorySlotContents(slot, ItemStack.EMPTY);
            }

            if (!stack.isEmpty())
                inventory.setInventorySlotContents(slot, stack);
        }
    }
}
