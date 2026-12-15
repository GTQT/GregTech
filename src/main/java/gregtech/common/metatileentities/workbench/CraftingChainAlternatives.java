package gregtech.common.metatileentities.workbench;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.OreIngredient;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;

import static gregtech.common.metatileentities.workbench.CraftingRecipeLogic.MAX_SHIFT_CRAFT;

final class CraftingChainAlternatives {

    private CraftingChainAlternatives() {}

    // Preview only. In execution order, a step can use stock or earlier products.
    static boolean missingTargetIngredient(List<ChainStep> steps, Map<ItemStack, IntSet> stock,
                                           ItemStack[] snapshot) {
        return missingTargetIngredient(steps, stock, snapshot, null);
    }

    static boolean missingTargetIngredient(List<ChainStep> steps, Map<ItemStack, IntSet> stock,
                                           ItemStack[] snapshot, @Nullable IntBinaryOperator slotSupply) {
        if (steps.isEmpty()) return false;
        List<Ingredient> allInputs = new ArrayList<>();
        for (ChainStep step : steps) {
            var recipe = step.matchedRecipe;
            Class<?> type = recipe.getClass();
            if (type != ShapedRecipes.class && type != ShapelessRecipes.class &&
                    type != ShapedOreRecipe.class && type != ShapelessOreRecipe.class &&
                    type != GTShapedOreRecipe.class && type != GTShapelessOreRecipe.class) return false;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient == Ingredient.EMPTY) continue;
                if (ingredient.getClass() != Ingredient.class && ingredient.getClass() != OreIngredient.class) {
                    return false;
                }
                allInputs.add(ingredient);
            }
        }
        List<ItemStack> products = new ArrayList<>();
        List<Ingredient> priorInputs = new ArrayList<>();
        for (int i = 0; i < steps.size(); ++i) {
            var recipe = steps.get(i).matchedRecipe;
            boolean target = i == steps.size() - 1;
            var stepIngredients = recipe.getIngredients();
            boolean reachable = true;
            for (int j = 0; j < stepIngredients.size(); j++) {
                Ingredient ingredient = stepIngredients.get(j);
                if (ingredient == Ingredient.EMPTY || seenBefore(stepIngredients, j, ingredient)) continue;
                int demand = countOccurrences(stepIngredients, j, ingredient);
                if (reachable && !supplied(ingredient, demand, products, stock, snapshot, slotSupply)) {
                    if (target) return !canReturnContainer(priorInputs, products, stock, snapshot, allInputs);
                    if (!canReturnContainer(priorInputs, products, stock, snapshot, allInputs)) {
                        reachable = false;
                    }
                }
            }
            if (!target) {
                for (Ingredient ingredient : stepIngredients) {
                    if (ingredient != Ingredient.EMPTY) priorInputs.add(ingredient);
                }
                if (reachable) {
                    var product = recipe.getRecipeOutput();
                    if (product.getItem() instanceof ItemGTToolbelt) return false;
                    products.add(product);
                }
            }
        }
        return false;
    }

    private static boolean seenBefore(List<Ingredient> ingredients, int index, Ingredient target) {
        for (int i = 0; i < index; i++) {
            if (ingredients.get(i) == target) return true;
        }
        return false;
    }

    private static int countOccurrences(List<Ingredient> ingredients, int start, Ingredient target) {
        int count = 0;
        for (int i = start; i < ingredients.size(); i++) {
            if (ingredients.get(i) == target) count++;
        }
        return count;
    }

    private static boolean supplied(Ingredient ingredient, int demand, List<ItemStack> products,
                                    Map<ItemStack, IntSet> stock, ItemStack[] snapshot,
                                    @Nullable IntBinaryOperator slotSupply) {
        for (ItemStack product : products) {
            if (ingredient.apply(product)) return true;
        }
        return countStock(ingredient, stock, snapshot, demand, slotSupply) >= demand;
    }

    private static int countStock(Ingredient ingredient, Map<ItemStack, IntSet> stock,
                                  ItemStack[] snapshot, int limit, @Nullable IntBinaryOperator slotSupply) {
        int total = countStockPass(ingredient, stock, snapshot, limit, null);
        if (total == 0 || total >= limit || slotSupply == null) return total;
        return countStockPass(ingredient, stock, snapshot, limit, slotSupply);
    }

    private static int countStockPass(Ingredient ingredient, Map<ItemStack, IntSet> stock,
                                      ItemStack[] snapshot, int limit, @Nullable IntBinaryOperator slotSupply) {
        int total = 0;
        for (var entry : stock.entrySet()) {
            ItemStack key = entry.getKey();
            if (ingredient instanceof OreIngredient && key.getItem() instanceof ItemGTToolbelt belt) {
                for (int slot : entry.getValue()) {
                    ItemStack stack = snapshot[slot];
                    if (belt.supportsIngredient(stack, ingredient) || ingredient.apply(stack)) {
                        int count = slotSupply == null ? stack.getCount() :
                                Math.max(stack.getCount(), slotSupply.applyAsInt(slot, limit));
                        if (count >= limit - total) return limit;
                        total += count;
                    }
                }
            } else if (ingredient.apply(key)) {
                for (int slot : entry.getValue()) {
                    ItemStack stack = snapshot[slot];
                    int count = slotSupply == null ? stack.getCount() :
                            Math.max(stack.getCount(), slotSupply.applyAsInt(slot, limit));
                    if (count >= limit - total) return limit;
                    total += count;
                }
            }
        }
        return total;
    }

    private static boolean matches(Ingredient ingredient, Map.Entry<ItemStack, IntSet> group, ItemStack[] snapshot) {
        // OreIngredientMixin may select a tool. Check supportsIngredient before apply on each belt slot.
        if (ingredient instanceof OreIngredient && group.getKey().getItem() instanceof ItemGTToolbelt belt) {
            for (int slot : group.getValue()) {
                ItemStack stack = snapshot[slot];
                if (belt.supportsIngredient(stack, ingredient) || ingredient.apply(stack)) return true;
            }
            return false;
        }
        return ingredient.apply(group.getKey());
    }

    // A remainder can supply a missing input, even through an intermediate. Check each stack, including every belt.
    private static boolean canReturnContainer(List<Ingredient> inputs, List<ItemStack> products,
                                              Map<ItemStack, IntSet> stock, ItemStack[] snapshot,
                                              List<Ingredient> allInputs) {
        for (Ingredient input : inputs) {
            for (ItemStack product : products) {
                if (input.apply(product) && mayReturn(product, allInputs)) return true;
            }
            for (var entry : stock.entrySet()) {
                if (!matches(input, entry, snapshot)) continue;
                for (int slot : entry.getValue()) {
                    if (mayReturn(snapshot[slot], allInputs)) return true;
                }
            }
        }
        return false;
    }

    private static boolean mayReturn(ItemStack stack, List<Ingredient> allInputs) {
        if (stack.getItem() instanceof ItemGTToolbelt belt) {
            if (belt != ToolItems.TOOLBELT) return true;
            // Ore matching may select a different slot. A broken tool can also leave a new item inside the belt.
            for (int i = 0, slots = belt.getSlotCount(stack); i < slots; i++) {
                var tool = belt.getToolInSlot(stack, i);
                if (!tool.isEmpty() && mayReturnItem(tool, allInputs)) return true;
            }
            return false;
        }
        return mayReturnItem(stack, allInputs);
    }

    private static boolean mayReturnItem(ItemStack stack, List<Ingredient> allInputs) {
        if (onlyWears(stack)) return false;
        ItemStack broken = knownBrokenReturn(stack);
        if (broken != null) {
            if (broken.isEmpty()) return false;
            for (Ingredient input : allInputs) {
                if (input.apply(broken)) return true;
            }
            return false;
        }
        var single = stack.copy();
        single.setCount(1);
        return single.getItem().hasContainerItem(single);
    }

    private static @Nullable ItemStack knownBrokenReturn(ItemStack stack) {
        if (!(stack.getItem() instanceof IGTTool tool)) return null;
        if (tool == ToolItems.DRILL_LV || tool == ToolItems.CHAINSAW_LV || tool == ToolItems.WRENCH_LV ||
                tool == ToolItems.BUZZSAW_LV || tool == ToolItems.SCREWDRIVER_LV ||
                tool == ToolItems.WIRECUTTER_LV || tool == ToolItems.MOTORIZED_PESTLE_LV ||
                tool == ToolItems.HARD_HAMMER_LV || tool == ToolItems.TREE_TAP_LV ||
                tool == ToolItems.TRIMMER_LV) {
            return powerUnit(MetaItems.POWER_UNIT_LV);
        }
        if (tool == ToolItems.DRILL_MV || tool == ToolItems.HARD_HAMMER_MV) {
            return powerUnit(MetaItems.POWER_UNIT_MV);
        }
        if (tool == ToolItems.DRILL_HV || tool == ToolItems.CHAINSAW_HV || tool == ToolItems.WRENCH_HV ||
                tool == ToolItems.BUZZSAW_HV || tool == ToolItems.SCREWDRIVER_HV ||
                tool == ToolItems.WIRECUTTER_HV || tool == ToolItems.MOTORIZED_PESTLE_HV ||
                tool == ToolItems.HARD_HAMMER_HV || tool == ToolItems.TREE_TAP_HV ||
                tool == ToolItems.TRIMMER_HV) {
            return powerUnit(MetaItems.POWER_UNIT_HV);
        }
        if (tool == ToolItems.DRILL_EV || tool == ToolItems.HARD_HAMMER_EV) {
            return powerUnit(MetaItems.POWER_UNIT_EV);
        }
        if (tool == ToolItems.DRILL_IV || tool == ToolItems.CHAINSAW_IV || tool == ToolItems.WRENCH_IV ||
                tool == ToolItems.BUZZSAW_IV || tool == ToolItems.SCREWDRIVER_IV ||
                tool == ToolItems.WIRECUTTER_IV || tool == ToolItems.MOTORIZED_PESTLE_IV ||
                tool == ToolItems.HARD_HAMMER_IV || tool == ToolItems.TREE_TAP_IV ||
                tool == ToolItems.TRIMMER_IV) {
            return powerUnit(MetaItems.POWER_UNIT_IV);
        }
        return null;
    }

    private static @Nullable ItemStack powerUnit(@Nullable MetaItem<?>.MetaValueItem item) {
        return item == null ? null : item.getStackForm();
    }

    // Only known wear-only tools qualify. Add-ons can return items on breakage even without a motor.
    private static boolean onlyWears(ItemStack stack) {
        if (!(stack.getItem() instanceof IGTTool tool)) return false;
        return tool == ToolItems.SAW || tool == ToolItems.HARD_HAMMER || tool == ToolItems.SOFT_MALLET ||
                tool == ToolItems.WRENCH || tool == ToolItems.FILE || tool == ToolItems.SCREWDRIVER ||
                tool == ToolItems.WIRE_CUTTER || tool == ToolItems.CROWBAR || tool == ToolItems.MORTAR ||
                tool == ToolItems.KNIFE || tool == ToolItems.BUTCHERY_KNIFE || tool == ToolItems.SHEARS ||
                tool == ToolItems.PLUNGER || tool == ToolItems.COMBINATION_WRENCH || tool == ToolItems.PINCERS ||
                tool == ToolItems.BENDING_CYLINDER || tool == ToolItems.BENDING_CYLINDER_SMALL ||
                tool == ToolItems.UNIVERSAL_SPADE || tool == ToolItems.FLINT_AND_STEEL || tool == ToolItems.TREE_TAP ||
                tool == ToolItems.SWORD || tool == ToolItems.PICKAXE || tool == ToolItems.SHOVEL ||
                tool == ToolItems.AXE || tool == ToolItems.DOUBLE_AXE || tool == ToolItems.HOE ||
                tool == ToolItems.MINING_HAMMER || tool == ToolItems.SPADE || tool == ToolItems.SCYTHE ||
                tool == ToolItems.CLUB || tool == ToolItems.MULTITOOL_CLOSED || tool == ToolItems.MULTITOOL_SAW ||
                tool == ToolItems.MULTITOOL_CUTTER || tool == ToolItems.MULTITOOL_FILE ||
                tool == ToolItems.MULTITOOL_KNIFE || tool == ToolItems.MULTITOOL_SCREWDRIVER;
    }

    /** Only a null result requests a different plan. Rejected output or a failed commit is terminal. */
    static <T> @Nullable T tryReduced(List<ChainStep> steps, InventoryCrafting target, Function<List<ChainStep>, T> retry) {
        if (steps.isEmpty()) return null;
        int n = steps.size();
        long budget = MAX_SHIFT_CRAFT;
        boolean nested = false;
        for (ChainStep step : steps) {
            budget -= step.count;
            nested |= step.depth > 0;
        }
        if (n <= 9 && budget > 0) {
            long fullCost = MAX_SHIFT_CRAFT - budget;
            var tried = new LongOpenHashSet();
            int[] counts = new int[n];
            // Give each branch a chance before enumerating combinations of the first few batches.
            for (int variant = 0; variant < 2 * n + MAX_SHIFT_CRAFT && budget > 0; variant++) {
                int digits = variant < 2 * n ? 0 : variant - 2 * n + 1;
                for (int i = 0; i < n; i++) {
                    ChainStep step = steps.get(i);
                    int choices = step.hasConsumableDependencies ? 2 : step.count + 1;
                    int choice = digits % choices;
                    digits /= choices;
                    if (variant == i) choice = 1;
                    if (variant == n + i && choices > 2) choice = choices - 1;
                    counts[i] = choice == 0 ? step.count : choice == 1 ? 0 : choices - choice;
                }
                if (digits != 0) break;
                pruneUnused(steps, counts, target);
                int work = 0;
                long key = 0;
                boolean rootsOnly = nested;
                for (int i = 0; i < n; i++) {
                    work += counts[i];
                    key = (key << 6) | counts[i];
                    if (counts[i] != (steps.get(i).depth == 0 ? steps.get(i).count : 0)) rootsOnly = false;
                }
                if (work == 0 || work > budget || work == fullCost || !tried.add(key)) continue;
                if (rootsOnly) nested = false;
                budget -= work;
                var remaining = new ArrayList<ChainStep>(n);
                for (int i = 0; i < n; i++) {
                    if (counts[i] > 0) remaining.add(partialBatch(steps.get(i), counts[i]));
                }
                T result = retry.apply(remaining);
                if (result != null) return result;
            }
        }
        // Preserve the direct-input fallback even for plans outside the combinatorial search bound.
        if (nested) {
            var direct = new ArrayList<ChainStep>();
            for (ChainStep step : steps) {
                if (step.depth == 0) direct.add(step);
            }
            if (!direct.isEmpty()) return retry.apply(direct);
        }
        return null;
    }

    /** Post-order makes the next shallower node the parent. Surplus and tools can also feed a later branch. */
    private static void pruneUnused(List<ChainStep> steps, int[] counts, InventoryCrafting target) {
        for (int i = steps.size() - 2; i >= 0; i--) {
            ChainStep step = steps.get(i);
            if (counts[i] == 0 || step.depth == 0) continue;
            int parent = i + 1;
            while (parent < steps.size() && steps.get(parent).depth >= step.depth) parent++;
            if (parent < steps.size() && counts[parent] == 0 &&
                    !neededLater(step.recipe.getRecipeResult(), steps, counts, parent + 1, target)) {
                counts[i] = 0;
            }
        }
    }

    private static boolean neededLater(ItemStack output, List<ChainStep> steps, int[] counts, int start,
                                       InventoryCrafting target) {
        for (int i = start; i <= steps.size(); i++) {
            if (i < steps.size() && counts[i] == 0) continue;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack input = i == steps.size() ? target.getStackInSlot(slot) :
                        steps.get(i).recipe.getCraftingMatrixSlot(slot);
                if (CraftingChainSolver.ITEM_STRATEGY.equals(output, input)) return true;
            }
        }
        return false;
    }

    static ChainStep partialBatch(ChainStep step, int count) {
        if (count == step.count) return step;
        var partial = new ChainStep(step.recipe, step.matchedRecipe, count);
        partial.depth = step.depth;
        partial.hasDependencies = step.hasDependencies;
        partial.hasConsumableDependencies = step.hasConsumableDependencies;
        return partial;
    }
}
