package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.util.DummyContainer;
import gregtech.api.util.GTUtility;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.crafting.GTFluidCraftingIngredient;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.oredict.OreDictionary;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/**
 * Pure inventory, capability routing, fluid-filling, and crafting execution logic for
 * {@link MetaTileEntityAutoWorkbench}, isolated from {@code MetaTileEntity} static initialization.
 */
final class AutoWorkbenchLogic {

    static final int INPUT_SLOT_COUNT = 9;
    static final int OUTPUT_SLOT_OFFSET = INPUT_SLOT_COUNT;
    static final int OUTPUT_SLOT_COUNT = 9;
    static final int RESULT_SLOT = OUTPUT_SLOT_OFFSET + OUTPUT_SLOT_COUNT;
    static final int BENCH_SLOT_COUNT = RESULT_SLOT + 1;
    static final int PHANTOM_SLOT_COUNT = 9;

    private AutoWorkbenchLogic() {}

    static IItemHandlerModifiable createImportHandler(@NotNull IItemHandlerModifiable benchInventory,
                                                      @NotNull IntSupplier modeSupplier) {
        return new BenchImportHandler(benchInventory, modeSupplier);
    }

    static IItemHandlerModifiable createResultHandler(@NotNull IItemHandlerModifiable benchInventory) {
        return new BenchResultHandler(benchInventory);
    }

    static IItemHandler createCombinedItemHandler(@NotNull IItemHandler importHandler,
                                                  @NotNull IItemHandler exportHandler) {
        return new BenchCombinedItemHandler(importHandler, exportHandler);
    }

    @NotNull
    static IItemHandler resolveItemCapability(@Nullable EnumFacing side,
                                              @NotNull EnumFacing outputFacing,
                                              boolean allowInputFromOutputSide,
                                              boolean autoPushingOutput,
                                              @NotNull IItemHandler combinedHandler,
                                              @NotNull IItemHandler exportHandler) {
        if (side == outputFacing && (autoPushingOutput || !allowInputFromOutputSide)) {
            return exportHandler;
        }
        return combinedHandler;
    }

    static boolean applyTemplateDamageWorkaround(@NotNull IItemHandler templateInventory) {
        boolean changed = false;
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            ItemStack template = templateInventory.getStackInSlot(i);
            if (template.isEmpty() || !template.getItem().hasContainerItem(template)) {
                continue;
            }
            if (template.getItem() instanceof IGTTool) {
                if (template.getMetadata() != OreDictionary.WILDCARD_VALUE && template.getItemDamage() > 0) {
                    template.setItemDamage(0);
                    changed = true;
                }
            } else if (template.isItemStackDamageable() &&
                    template.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
                template.setItemDamage(OreDictionary.WILDCARD_VALUE);
                changed = true;
            }
        }
        return changed;
    }

    @Nullable
    static IRecipe findMatchingModeZeroRecipe(@NotNull IItemHandler templateInventory,
                                              @NotNull Function<InventoryCrafting, IRecipe> recipeFinder) {
        InventoryCrafting matrix = buildTemplateMatrix(templateInventory);
        if (matrix == null) {
            return null;
        }
        IRecipe matched = recipeFinder.apply(matrix);
        if (matched != null || !resetWildcardDamage(matrix)) {
            return matched;
        }
        return recipeFinder.apply(matrix);
    }

    @NotNull
    static ItemStack resolveModeZeroOutput(@Nullable IRecipe modeZeroRecipe,
                                           @NotNull IItemHandler templateInventory,
                                           @Nullable World world) {
        if (modeZeroRecipe == null) {
            return ItemStack.EMPTY;
        }
        InventoryCrafting matrix = buildTemplateMatrix(templateInventory);
        if (matrix == null) {
            return ItemStack.EMPTY;
        }
        if (modeZeroRecipe.matches(matrix, world)) {
            ItemStack direct = modeZeroRecipe.getCraftingResult(matrix);
            if (!direct.isEmpty()) {
                return direct;
            }
        }
        if (!resetWildcardDamage(matrix) || !modeZeroRecipe.matches(matrix, world)) {
            return ItemStack.EMPTY;
        }
        return modeZeroRecipe.getCraftingResult(matrix);
    }

    @Nullable
    private static InventoryCrafting buildTemplateMatrix(@NotNull IItemHandler templateInventory) {
        InventoryCrafting matrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        boolean hasAny = false;
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            ItemStack stack = templateInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                hasAny = true;
                matrix.setInventorySlotContents(i, GTUtility.copy(1, stack));
            }
        }
        return hasAny ? matrix : null;
    }

    private static boolean resetWildcardDamage(@NotNull InventoryCrafting matrix) {
        boolean reset = false;
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            ItemStack stack = matrix.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                stack.setItemDamage(0);
                reset = true;
            }
        }
        return reset;
    }

    @NotNull
    static Ingredient[] mapModeZeroIngredients(@Nullable IRecipe recipe, @NotNull IItemHandler templateInventory) {
        Ingredient[] mapped = new Ingredient[PHANTOM_SLOT_COUNT];
        if (recipe == null) {
            return mapped;
        }
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            return mapped;
        }
        if (recipe instanceof IShapedRecipe shaped &&
                tryMapShapedIngredients(shaped, templateInventory, mapped)) {
            return mapped;
        }
        mapShapelessIngredients(ingredients, templateInventory, mapped);
        return mapped;
    }

    private static boolean tryMapShapedIngredients(@NotNull IShapedRecipe shaped,
                                                   @NotNull IItemHandler templateInventory,
                                                   @NotNull Ingredient[] outMapped) {
        int width = shaped.getRecipeWidth();
        int height = shaped.getRecipeHeight();
        NonNullList<Ingredient> ingredients = shaped.getIngredients();
        for (int startX = 0; startX <= 3 - width; startX++) {
            for (int startY = 0; startY <= 3 - height; startY++) {
                if (matchesShapedPlacement(ingredients, width, height, startX, startY, false,
                        templateInventory, outMapped)) {
                    return true;
                }
                if (width > 1 && matchesShapedPlacement(ingredients, width, height, startX, startY, true,
                        templateInventory, outMapped)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesShapedPlacement(@NotNull NonNullList<Ingredient> ingredients,
                                                  int width, int height, int startX, int startY, boolean mirror,
                                                  @NotNull IItemHandler templateInventory,
                                                  @NotNull Ingredient[] outMapped) {
        Arrays.fill(outMapped, null);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                int slot = x + y * 3;
                ItemStack tmpl = templateInventory.getStackInSlot(slot);
                int subX = x - startX;
                int subY = y - startY;
                Ingredient ing = Ingredient.EMPTY;
                if (subX >= 0 && subY >= 0 && subX < width && subY < height) {
                    int ingX = mirror ? (width - 1 - subX) : subX;
                    ing = ingredients.get(ingX + subY * width);
                }
                if (ing == Ingredient.EMPTY) {
                    if (!tmpl.isEmpty()) {
                        return false;
                    }
                } else {
                    if (tmpl.isEmpty() || !ingredientMatchesTemplate(ing, tmpl)) {
                        return false;
                    }
                    outMapped[slot] = ing;
                }
            }
        }
        return true;
    }

    private static void mapShapelessIngredients(@NotNull NonNullList<Ingredient> ingredients,
                                                @NotNull IItemHandler templateInventory,
                                                @NotNull Ingredient[] outMapped) {
        Arrays.fill(outMapped, null);
        boolean[] used = new boolean[ingredients.size()];
        for (int slot = 0; slot < PHANTOM_SLOT_COUNT; slot++) {
            ItemStack tmpl = templateInventory.getStackInSlot(slot);
            if (tmpl.isEmpty()) {
                continue;
            }
            for (int k = 0; k < ingredients.size(); k++) {
                Ingredient ing = ingredients.get(k);
                if (!used[k] && ing != Ingredient.EMPTY && ingredientMatchesTemplate(ing, tmpl)) {
                    used[k] = true;
                    outMapped[slot] = ing;
                    break;
                }
            }
        }
    }

    private static boolean ingredientMatchesTemplate(@NotNull Ingredient ing, @NotNull ItemStack template) {
        if (ing.apply(template)) {
            return true;
        }
        if (template.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            ItemStack zeroed = GTUtility.copy(1, template);
            zeroed.setItemDamage(0);
            return ing.apply(zeroed);
        }
        return false;
    }

    static int resolveRequiredFluidAmount(@Nullable IRecipe modeZeroRecipe,
                                          @NotNull IItemHandler templateInventory,
                                          @NotNull FluidStack tankFluid) {
        int required = 0;
        if (modeZeroRecipe != null) {
            for (Ingredient ing : modeZeroRecipe.getIngredients()) {
                if (ing instanceof GTFluidCraftingIngredient fluidIng) {
                    FluidStack req = fluidIng.getFluidStack();
                    if (req != null && req.isFluidEqual(tankFluid)) {
                        required = Math.max(required, req.amount);
                    }
                }
            }
        }
        if (required > 0) {
            return required;
        }
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            ItemStack tmpl = templateInventory.getStackInSlot(i);
            if (tmpl.isEmpty()) {
                continue;
            }
            IFluidHandlerItem handler = GTUtility.copy(1, tmpl)
                    .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            FluidStack drained = handler != null ?
                    handler.drain(new FluidStack(tankFluid, Integer.MAX_VALUE), false) : null;
            if (drained != null && drained.isFluidEqual(tankFluid)) {
                required = Math.max(required, drained.amount);
            }
        }
        return required;
    }

    static void fillFluidContainers(@NotNull IItemHandlerModifiable benchInventory,
                                    @NotNull FluidTank tank,
                                    int mode,
                                    @Nullable IRecipe modeZeroRecipe,
                                    @NotNull IItemHandler templateInventory) {
        FluidStack initialFluid = tank.getFluid();
        if (initialFluid == null || initialFluid.amount <= 0) {
            return;
        }
        int requiredAmount = mode == 0 ?
                resolveRequiredFluidAmount(modeZeroRecipe, templateInventory, initialFluid) : 0;

        for (int i = 0; i < RESULT_SLOT; i++) {
            FluidStack tankFluid = tank.getFluid();
            if (tankFluid == null || tankFluid.amount <= 0) {
                return;
            }
            ItemStack input = benchInventory.getStackInSlot(i);
            if (input.isEmpty()) {
                continue;
            }
            ItemStack single = GTUtility.copy(1, input);
            IFluidHandlerItem handler = single.getCapability(
                    CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (handler == null) {
                continue;
            }
            int filled = tryFillFluidItem(handler, tankFluid, requiredAmount);
            if (filled <= 0) {
                continue;
            }
            ItemStack filledContainer = handler.getContainer();
            if (filledContainer.isEmpty()) {
                continue;
            }
            if (mode == 0 && modeZeroRecipe instanceof FluidReplaceRecipe fr &&
                    !fr.canReplaceContainer(filledContainer)) {
                continue;
            }
            placeFilledContainer(benchInventory, tank, i, input, filled, filledContainer);
        }
    }

    private static int tryFillFluidItem(@NotNull IFluidHandlerItem handler,
                                        @NotNull FluidStack tankFluid,
                                        int requiredAmount) {
        if (requiredAmount <= 0) {
            return handler.fill(tankFluid.copy(), true);
        }
        FluidStack existing = handler.drain(new FluidStack(tankFluid, Integer.MAX_VALUE), false);
        int existingAmount = existing == null ? 0 : existing.amount;
        if (existingAmount >= requiredAmount) {
            return 0;
        }
        int needed = requiredAmount - existingAmount;
        if (tankFluid.amount < needed) {
            return 0;
        }
        int filled = handler.fill(new FluidStack(tankFluid, needed), true);
        if (filled <= 0 && tankFluid.amount > needed) {
            filled = handler.fill(tankFluid.copy(), true);
        }
        return filled;
    }

    private static void placeFilledContainer(@NotNull IItemHandlerModifiable benchInventory,
                                             @NotNull FluidTank tank,
                                             int sourceSlot,
                                             @NotNull ItemStack input,
                                             int filledAmount,
                                             @NotNull ItemStack filledContainer) {
        for (int j = 0; j < INPUT_SLOT_COUNT; j++) {
            if (j == sourceSlot) {
                if (input.getCount() > 1) {
                    continue;
                }
                tank.drain(filledAmount, true);
                benchInventory.setStackInSlot(sourceSlot, filledContainer);
                return;
            }
            ItemStack target = benchInventory.getStackInSlot(j);
            if (target.isEmpty()) {
                tank.drain(filledAmount, true);
                shrinkSlot(benchInventory, sourceSlot, 1);
                benchInventory.setStackInSlot(j, filledContainer);
                return;
            }
            if (areStacksEqual(filledContainer, target) &&
                    target.getCount() + filledContainer.getCount() <= filledContainer.getMaxStackSize()) {
                tank.drain(filledAmount, true);
                shrinkSlot(benchInventory, sourceSlot, 1);
                ItemStack merged = target.copy();
                merged.grow(filledContainer.getCount());
                benchInventory.setStackInSlot(j, merged);
                return;
            }
        }
    }

    static boolean matchesPhantomTemplateOrEmptyContainer(@Nullable ItemStack stack,
                                                          @NotNull IItemHandler templateInventory) {
        if (stack == null || stack.isEmpty()) {
            return true;
        }
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            ItemStack template = templateInventory.getStackInSlot(i);
            if (template.isEmpty()) {
                continue;
            }
            if (areStacksEqual(template, stack) ||
                    areStacksEqual(getContainerForFilledItem(template), stack)) {
                return true;
            }
        }
        return false;
    }

    static boolean isValidForModeZeroGrid(@Nullable ItemStack stack,
                                          @NotNull IItemHandler templateInventory,
                                          @NotNull Ingredient[] slotIngredients) {
        return isValidForModeZeroGrid(stack, templateInventory, slotIngredients, null);
    }

    static boolean isValidForModeZeroGrid(@Nullable ItemStack stack,
                                          @NotNull IItemHandler templateInventory,
                                          @NotNull Ingredient[] slotIngredients,
                                          @Nullable IRecipe modeZeroRecipe) {
        if (matchesPhantomTemplateOrEmptyContainer(stack, templateInventory)) {
            return true;
        }
        ItemStack single = GTUtility.copy(1, stack);
        FluidReplaceRecipe fluidReplace = modeZeroRecipe instanceof FluidReplaceRecipe fr ? fr : null;
        for (int i = 0; i < PHANTOM_SLOT_COUNT; i++) {
            Ingredient ing = slotIngredients[i];
            if (ing == null) {
                continue;
            }
            if (ing.apply(single) && (fluidReplace == null ||
                    !single.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null) ||
                    fluidReplace.canReplaceContainer(single))) {
                return true;
            }
            if (ing instanceof GTFluidCraftingIngredient fluidIng &&
                    canContainerAcceptFluid(single, fluidIng.getFluidStack(), fluidReplace)) {
                return true;
            }
        }
        return false;
    }

    private static boolean canContainerAcceptFluid(@NotNull ItemStack single,
                                                   @Nullable FluidStack requiredFluid,
                                                   @Nullable FluidReplaceRecipe fluidReplace) {
        if (requiredFluid == null || !GTFluidCraftingIngredient.hasSupportedContainer(single)) {
            return false;
        }
        IFluidHandlerItem handler = GTUtility.copy(1, single)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null) {
            return false;
        }
        if (fluidReplace != null) {
            FluidStack existing = handler.drain(new FluidStack(requiredFluid, Integer.MAX_VALUE), false);
            int existingAmount = existing == null ? 0 : existing.amount;
            if (existingAmount >= requiredFluid.amount) {
                return false;
            }
            int needed = requiredFluid.amount - existingAmount;
            return handler.fill(new FluidStack(requiredFluid, needed), true) > 0 &&
                    fluidReplace.canReplaceContainer(handler.getContainer());
        }
        return handler.fill(requiredFluid.copy(), false) > 0;
    }

    @NotNull
    static ItemStack tryExecuteCraft(@NotNull IItemHandlerModifiable benchInventory,
                                     int mode,
                                     @NotNull ItemStack[] recipeGrid,
                                     @Nullable Ingredient[] modeZeroIngredients,
                                     @Nullable IRecipe matchedRecipe,
                                     @Nullable World world,
                                     @NotNull ItemStack fallbackOutput,
                                     @NotNull UnaryOperator<ItemStack> outputUnifier) {
        if (!benchInventory.getStackInSlot(RESULT_SLOT).isEmpty()) {
            return ItemStack.EMPTY;
        }

        int[] remainingCounts = new int[RESULT_SLOT];
        for (int j = 0; j < RESULT_SLOT; j++) {
            remainingCounts[j] = benchInventory.getStackInSlot(j).getCount();
        }

        int[] chosenSlots = new int[9];
        Arrays.fill(chosenSlots, -1);
        InventoryCrafting realMatrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        boolean hasAnyIngredient = false;

        for (int i = 8; i >= 0; i--) {
            ItemStack req = recipeGrid[i];
            Ingredient ing = (mode == 0 && modeZeroIngredients != null) ? modeZeroIngredients[i] : null;
            boolean reqEmpty = req == null || req.isEmpty();
            if (reqEmpty && ing == null) {
                continue;
            }
            hasAnyIngredient = true;
            for (int j = RESULT_SLOT - 1; j >= 0; j--) {
                if (remainingCounts[j] <= 0) {
                    continue;
                }
                ItemStack single = GTUtility.copy(1, benchInventory.getStackInSlot(j));
                if (matchesSlotIngredient(mode, req, ing, single, matchedRecipe)) {
                    remainingCounts[j]--;
                    chosenSlots[i] = j;
                    realMatrix.setInventorySlotContents(i, single);
                    break;
                }
            }
            if (chosenSlots[i] < 0) {
                return ItemStack.EMPTY;
            }
        }

        if (!hasAnyIngredient) {
            return ItemStack.EMPTY;
        }

        ItemStack finalOutput;
        List<ItemStack> remainingToStore = new ArrayList<>();
        if (matchedRecipe != null) {
            if (!matchedRecipe.matches(realMatrix, world)) {
                return ItemStack.EMPTY;
            }
            ItemStack crafted = matchedRecipe.getCraftingResult(realMatrix);
            if (crafted.isEmpty()) {
                return ItemStack.EMPTY;
            }
            finalOutput = outputUnifier.apply(crafted);
            NonNullList<ItemStack> rawRemaining = matchedRecipe.getRemainingItems(realMatrix);
            for (ItemStack rem : rawRemaining) {
                if (!rem.isEmpty() &&
                        (!rem.isItemStackDamageable() || rem.getItemDamage() <= rem.getMaxDamage())) {
                    remainingToStore.add(rem.copy());
                }
            }
        } else {
            if (fallbackOutput.isEmpty()) {
                return ItemStack.EMPTY;
            }
            finalOutput = outputUnifier.apply(fallbackOutput.copy());
        }

        ItemStack[] simReturnSlots = new ItemStack[OUTPUT_SLOT_COUNT];
        for (int k = 0; k < OUTPUT_SLOT_COUNT; k++) {
            int benchSlot = OUTPUT_SLOT_OFFSET + k;
            int leftCount = remainingCounts[benchSlot];
            simReturnSlots[k] = leftCount <= 0 ? ItemStack.EMPTY :
                    GTUtility.copy(leftCount, benchInventory.getStackInSlot(benchSlot));
        }

        for (ItemStack ret : remainingToStore) {
            if (!insertIntoReturnArray(simReturnSlots, benchInventory, ret)) {
                return ItemStack.EMPTY;
            }
        }

        for (int i = 8; i >= 0; i--) {
            int slot = chosenSlots[i];
            if (slot >= 0 && slot < OUTPUT_SLOT_OFFSET) {
                shrinkSlot(benchInventory, slot, 1);
            }
        }
        for (int k = 0; k < OUTPUT_SLOT_COUNT; k++) {
            benchInventory.setStackInSlot(OUTPUT_SLOT_OFFSET + k, simReturnSlots[k]);
        }
        benchInventory.setStackInSlot(RESULT_SLOT, finalOutput.copy());
        return finalOutput;
    }

    private static boolean matchesSlotIngredient(int mode,
                                                 @Nullable ItemStack required,
                                                 @Nullable Ingredient ingredient,
                                                 @NotNull ItemStack singleCandidate,
                                                 @Nullable IRecipe matchedRecipe) {
        if (mode != 8 && singleCandidate.getItem().hasContainerItem(singleCandidate) &&
                singleCandidate.getItem() instanceof IGTTool &&
                !CraftingRecipeLogic.hasSufficientToolDurability(singleCandidate, 1)) {
            return false;
        }
        if (matchedRecipe instanceof FluidReplaceRecipe fr &&
                singleCandidate.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null) &&
                !fr.canReplaceContainer(singleCandidate)) {
            return false;
        }
        if (mode == 8 && Objects.requireNonNull(required).getItemDamage() != singleCandidate.getItemDamage()) {
            return false;
        }
        if (mode == 0 && ingredient != null && ingredient.apply(singleCandidate)) {
            return true;
        }
        return areStacksEqual(required, singleCandidate);
    }

    private static boolean insertIntoReturnArray(@NotNull ItemStack[] simReturnSlots,
                                                 @NotNull IItemHandler benchInventory,
                                                 @NotNull ItemStack toInsert) {
        ItemStack rem = toInsert.copy();
        for (int k = 0; k < OUTPUT_SLOT_COUNT; k++) {
            ItemStack existing = simReturnSlots[k];
            if (!existing.isEmpty() && areStacksEqual(existing, rem)) {
                int limit = Math.min(benchInventory.getSlotLimit(OUTPUT_SLOT_OFFSET + k), existing.getMaxStackSize());
                int room = limit - existing.getCount();
                if (room > 0) {
                    int add = Math.min(room, rem.getCount());
                    existing.grow(add);
                    rem.shrink(add);
                    if (rem.isEmpty()) {
                        return true;
                    }
                }
            }
        }
        for (int k = 0; k < OUTPUT_SLOT_COUNT; k++) {
            if (simReturnSlots[k].isEmpty()) {
                int limit = Math.min(benchInventory.getSlotLimit(OUTPUT_SLOT_OFFSET + k), rem.getMaxStackSize());
                if (limit > 0) {
                    int put = Math.min(limit, rem.getCount());
                    simReturnSlots[k] = GTUtility.copy(put, rem);
                    rem.shrink(put);
                    if (rem.isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @NotNull
    static InventoryCrafting toCraftingMatrix(@NotNull ItemStack[] grid) {
        InventoryCrafting inventory = new InventoryCrafting(new DummyContainer(), 3, 3);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = grid[i];
            inventory.setInventorySlotContents(i, stack == null || stack.isEmpty() ?
                    ItemStack.EMPTY : GTUtility.copy(1, stack));
        }
        return inventory;
    }

    static boolean areStacksEqual(@Nullable ItemStack a, @Nullable ItemStack b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.getItem() != b.getItem()) {
            return false;
        }
        if (a.getItem() instanceof IGTTool) {
            return areGTToolStacksEqual(a, b);
        }
        int damageA = a.getItemDamage();
        int damageB = b.getItemDamage();
        if (damageA != damageB && damageA != OreDictionary.WILDCARD_VALUE &&
                damageB != OreDictionary.WILDCARD_VALUE) {
            return false;
        }
        return ItemStack.areItemStackTagsEqual(a, b);
    }

    private static boolean areGTToolStacksEqual(@NotNull ItemStack a, @NotNull ItemStack b) {
        int metaA = a.getMetadata();
        int metaB = b.getMetadata();
        if (metaA != metaB && metaA != OreDictionary.WILDCARD_VALUE &&
                metaB != OreDictionary.WILDCARD_VALUE) {
            return false;
        }
        return Objects.equals(normalizeGTToolTag(a.getTagCompound()), normalizeGTToolTag(b.getTagCompound()));
    }

    @Nullable
    private static NBTTagCompound normalizeGTToolTag(@Nullable NBTTagCompound tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        NBTTagCompound copy = tag.copy();
        if (copy.hasKey(ToolHelper.TOOL_TAG_KEY, Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound toolTag = copy.getCompoundTag(ToolHelper.TOOL_TAG_KEY);
            toolTag.removeTag(ToolHelper.DURABILITY_KEY);
            toolTag.removeTag(ToolHelper.LAST_CRAFTING_USE_KEY);
            if (toolTag.isEmpty()) {
                copy.removeTag(ToolHelper.TOOL_TAG_KEY);
            }
        }
        copy.removeTag(ToolHelper.CHARGE_KEY);
        return copy.isEmpty() ? null : copy;
    }

    @NotNull
    static ItemStack getContainerForFilledItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        IFluidHandlerItem handler = GTUtility.copy(1, stack)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null) {
            return ItemStack.EMPTY;
        }
        FluidStack drained = handler.drain(Integer.MAX_VALUE, true);
        if (drained == null || drained.amount == 0) {
            return ItemStack.EMPTY;
        }
        return handler.getContainer();
    }

    static void shrinkSlot(@NotNull IItemHandlerModifiable inventory, int slot, int amount) {
        ItemStack stack = inventory.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return;
        }
        ItemStack updated = stack.copy();
        updated.shrink(amount);
        inventory.setStackInSlot(slot, updated.isEmpty() ? ItemStack.EMPTY : updated);
    }

    static final class RecipeLookupCache {

        private final ItemStack[] cachedGrid = new ItemStack[9];
        private boolean valid = false;
        private @Nullable IRecipe matchedRecipe;
        private ItemStack output = ItemStack.EMPTY;

        @NotNull
        ItemStack findOutput(@NotNull ItemStack[] recipe,
                             @NotNull Function<InventoryCrafting, IRecipe> recipeFinder) {
            if (!resolve(recipe, recipeFinder)) {
                return ItemStack.EMPTY;
            }
            return output;
        }

        @Nullable
        IRecipe findRecipe(@NotNull ItemStack[] recipe,
                           @NotNull Function<InventoryCrafting, IRecipe> recipeFinder) {
            if (!resolve(recipe, recipeFinder)) {
                return null;
            }
            return matchedRecipe;
        }

        private boolean resolve(@NotNull ItemStack[] recipe,
                                @NotNull Function<InventoryCrafting, IRecipe> recipeFinder) {
            boolean empty = true;
            for (ItemStack stack : recipe) {
                if (stack != null && !stack.isEmpty()) {
                    empty = false;
                    break;
                }
            }
            if (empty) {
                return false;
            }
            if (valid && gridMatchesCache(recipe)) {
                return true;
            }
            InventoryCrafting inventory = toCraftingMatrix(recipe);
            matchedRecipe = recipeFinder.apply(inventory);
            output = matchedRecipe == null ? ItemStack.EMPTY : matchedRecipe.getCraftingResult(inventory);
            for (int i = 0; i < 9; i++) {
                ItemStack s = recipe[i];
                cachedGrid[i] = s == null || s.isEmpty() ? ItemStack.EMPTY : s.copy();
            }
            valid = true;
            return true;
        }

        private boolean gridMatchesCache(@NotNull ItemStack[] recipe) {
            for (int i = 0; i < 9; i++) {
                ItemStack cached = cachedGrid[i];
                ItemStack current = recipe[i];
                boolean cachedEmpty = cached.isEmpty();
                boolean currentEmpty = current == null || current.isEmpty();
                if (cachedEmpty != currentEmpty) {
                    return false;
                }
                if (!cachedEmpty && !ItemStack.areItemStacksEqual(cached, current)) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class BenchImportHandler implements IItemHandlerModifiable {

        private final IItemHandlerModifiable benchInventory;
        private final IntSupplier modeSupplier;

        BenchImportHandler(@NotNull IItemHandlerModifiable benchInventory, @NotNull IntSupplier modeSupplier) {
            this.benchInventory = benchInventory;
            this.modeSupplier = modeSupplier;
        }

        @Override
        public int getSlots() {
            return RESULT_SLOT;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return isValidSlot(slot) ? benchInventory.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            int maxInsertSlot = modeSupplier.getAsInt() == 0 ? INPUT_SLOT_COUNT : RESULT_SLOT;
            if (slot < 0 || slot >= maxInsertSlot) {
                return stack;
            }
            return benchInventory.insertItem(slot, stack, simulate);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (modeSupplier.getAsInt() != 0 || slot < INPUT_SLOT_COUNT || slot >= RESULT_SLOT) {
                return ItemStack.EMPTY;
            }
            return benchInventory.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return isValidSlot(slot) ? benchInventory.getSlotLimit(slot) : 0;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (isValidSlot(slot)) {
                benchInventory.setStackInSlot(slot, stack);
            }
        }

        private static boolean isValidSlot(int slot) {
            return slot >= 0 && slot < RESULT_SLOT;
        }
    }

    private static final class BenchResultHandler implements IItemHandlerModifiable {

        private final IItemHandlerModifiable benchInventory;

        BenchResultHandler(@NotNull IItemHandlerModifiable benchInventory) {
            this.benchInventory = benchInventory;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? benchInventory.getStackInSlot(RESULT_SLOT) : ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 0 ? benchInventory.extractItem(RESULT_SLOT, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == 0 ? benchInventory.getSlotLimit(RESULT_SLOT) : 0;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (slot == 0) {
                benchInventory.setStackInSlot(RESULT_SLOT, stack);
            }
        }
    }

    private static final class BenchCombinedItemHandler implements IItemHandler {

        private final IItemHandler importHandler;
        private final IItemHandler exportHandler;

        BenchCombinedItemHandler(@NotNull IItemHandler importHandler, @NotNull IItemHandler exportHandler) {
            this.importHandler = importHandler;
            this.exportHandler = exportHandler;
        }

        @Override
        public int getSlots() {
            return importHandler.getSlots() + exportHandler.getSlots();
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            int importSlots = importHandler.getSlots();
            if (slot < 0) {
                return ItemStack.EMPTY;
            }
            return slot < importSlots ? importHandler.getStackInSlot(slot) :
                    exportHandler.getStackInSlot(slot - importSlots);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            int importSlots = importHandler.getSlots();
            if (slot < 0) {
                return stack;
            }
            return slot < importSlots ? importHandler.insertItem(slot, stack, simulate) :
                    exportHandler.insertItem(slot - importSlots, stack, simulate);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            int importSlots = importHandler.getSlots();
            if (slot < 0) {
                return ItemStack.EMPTY;
            }
            return slot < importSlots ? importHandler.extractItem(slot, amount, simulate) :
                    exportHandler.extractItem(slot - importSlots, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            int importSlots = importHandler.getSlots();
            if (slot < 0) {
                return 0;
            }
            return slot < importSlots ? importHandler.getSlotLimit(slot) :
                    exportHandler.getSlotLimit(slot - importSlots);
        }
    }
}
