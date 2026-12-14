package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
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

import static gregtech.common.metatileentities.workbench.CraftingRecipeLogic.MAX_SHIFT_CRAFT;

/** Bounded alternatives for both the missing-item preview and an actual crafting round. */
final class CraftingChainAlternatives {

    private CraftingChainAlternatives() {}

    // An upper bound for preview only. Ignore counts and permissions and allow every intermediate output.
    static boolean missingTargetIngredient(List<ChainStep> steps, Map<ItemStack, IntSet> stock,
                                           ItemStack[] snapshot) {
        if (steps.isEmpty()) return false;
        List<ItemStack> products = new ArrayList<>();
        List<Ingredient> inputs = new ArrayList<>();
        for (int i = 0; i < steps.size(); ++i) {
            var recipe = steps.get(i).matchedRecipe;
            Class<?> type = recipe.getClass();
            if (type != ShapedRecipes.class && type != ShapelessRecipes.class &&
                    type != ShapedOreRecipe.class && type != ShapelessOreRecipe.class &&
                    type != GTShapedOreRecipe.class && type != GTShapelessOreRecipe.class) return false;
            boolean target = i == steps.size() - 1;
            if (!target) {
                var product = recipe.getRecipeOutput();
                if (product.getItem() instanceof ItemGTToolbelt) return false;
                products.add(product);
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient == Ingredient.EMPTY) continue;
                if (ingredient.getClass() != Ingredient.class && ingredient.getClass() != OreIngredient.class) {
                    return false;
                }
                if (!target) {
                    inputs.add(ingredient);
                } else if (products.stream().noneMatch(ingredient::apply) &&
                        stock.entrySet().stream().noneMatch(entry -> matches(ingredient, entry, snapshot))) {
                    return !canReturnContainer(inputs, products, stock, snapshot);
                }
            }
        }
        return false;
    }

    private static boolean matches(Ingredient ingredient, Map.Entry<ItemStack, IntSet> group, ItemStack[] snapshot) {
        // OreIngredientMixin may select a tool. Check all belts before testing the representative stack.
        if (ingredient instanceof OreIngredient && group.getKey().getItem() instanceof ItemGTToolbelt belt) {
            for (int slot : group.getValue()) {
                if (belt.supportsIngredient(snapshot[slot], ingredient)) return true;
            }
        }
        return ingredient.apply(group.getKey());
    }

    // A returned container can itself be the missing ingredient. Check individual tags within each stock group.
    private static boolean canReturnContainer(List<Ingredient> inputs, List<ItemStack> products,
                                              Map<ItemStack, IntSet> stock, ItemStack[] snapshot) {
        for (Ingredient input : inputs) {
            for (ItemStack product : products) {
                if (input.apply(product) && mayReturn(product)) return true;
            }
            for (var entry : stock.entrySet()) {
                if (!matches(input, entry, snapshot)) continue;
                if (entry.getKey().getItem() instanceof ItemGTToolbelt) return true;
                for (int slot : entry.getValue()) {
                    if (mayReturn(snapshot[slot])) return true;
                }
            }
        }
        return false;
    }

    private static boolean mayReturn(ItemStack stack) {
        var single = stack.copy();
        single.setCount(1);
        return single.getItem().hasContainerItem(single);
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
                    // At most nine counts, each smaller than the 64-step budget.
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
