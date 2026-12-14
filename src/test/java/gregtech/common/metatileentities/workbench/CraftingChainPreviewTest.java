package gregtech.common.metatileentities.workbench;

import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainPreviewTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void returnedBucketCanSupplyAnOtherwiseMissingTargetIngredient() {
        var milk = new ItemStack(Items.MILK_BUCKET);
        var stick = new ItemStack(Items.STICK);
        var bucket = new ItemStack(Items.BUCKET);
        var out = new ItemStack(Items.DIAMOND);
        var leaf = stepOf(shapeless(stick, Ingredient.fromItem(Items.MILK_BUCKET)), stick, milk);
        var target = shapeless(out, Ingredient.fromItem(Items.STICK), Ingredient.fromItem(Items.BUCKET));
        var steps = Arrays.asList(leaf, stepOf(target, out, stick, bucket));
        var plan = new CraftingChainSolver.ChainResult(steps, Collections.singletonMap(bucket, 1), false);
        var inventory = matrixOf(milk);
        var logic = logicWithCached(inventory, matrixOf(stick, bucket), target);
        logic.refreshStackMap();
        assertFalse(logic.missingTargetIngredient(plan));
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
        assertTrue(ItemStack.areItemStacksEqual(milk, inventory.getStackInSlot(0)));
    }

    @Test
    void refreshedStockCanSupplyAnAlternativeEvenWhenTheDisplayedInputIsAbsent() {
        var stock = matrixOf(new ItemStack(Items.COAL));
        var out = new ItemStack(Items.DIAMOND);
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var leaf = stepOf(shapeless(stick, Ingredient.fromItem(Items.COAL)), stick, new ItemStack(Items.COAL));
        var recipe = shapeless(out, Ingredient.fromItem(Items.STICK),
                Ingredient.fromItems(Items.IRON_INGOT, Items.GOLD_INGOT));
        var steps = Arrays.asList(leaf, stepOf(recipe, out, stick, iron));
        var plan = new CraftingChainSolver.ChainResult(steps, Collections.singletonMap(iron, 1), false);
        var logic = logicWithCached(stock, matrixOf(stick, iron), recipe);
        logic.refreshStackMap();
        assertTrue(logic.missingTargetIngredient(plan));
        stock.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT));
        logic.refreshStackMap();
        assertFalse(logic.missingTargetIngredient(plan));
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
    }

    @Test
    void incompatiblePairAfterMakingStickCanUseReedsInstead() {
        var red = new ItemStack(Items.COAL);
        var blue = new ItemStack(Items.COAL);
        red.getOrCreateSubCompound("test").setString("color", "red");
        blue.getOrCreateSubCompound("test").setString("color", "blue");
        var stick = new ItemStack(Items.STICK);
        var result = new ItemStack(Items.DIAMOND);
        var coal = Ingredient.fromItem(Items.COAL);
        var makeStick = shapeless(stick, coal);
        var target = new ShapelessRecipes("", result, NonNullList.from(Ingredient.EMPTY,
                coal, coal, Ingredient.fromItems(Items.STICK, Items.REEDS))) {
            @Override
            public boolean matches(@NotNull InventoryCrafting matrix, World world) {
                return super.matches(matrix, world) &&
                        ItemStack.areItemStackTagsEqual(matrix.getStackInSlot(0), matrix.getStackInSlot(1));
            }
        };
        var inventory = matrixOf(red, red, blue, new ItemStack(Items.REEDS));
        var logic = logicWithCached(inventory, matrixOf(red, red, stick), target);
        var plan = new CraftingChainSolver().solve(MemorizedRecipe.createVirtual(logic.getCraftingMatrix(), result),
                Collections.singletonList(stepOf(makeStick, stick, red).recipe), inventory,
                grid -> makeStick.matches(grid, null) ? makeStick : target, logic::countItemInInventory);

        assertTrue(plan.canExecute);
        assertEquals(2, plan.steps.size());
        var crafted = logic.executeChainCraftRound(plan.steps.subList(0, 1), null, null);
        assertTrue(ItemStack.areItemStacksEqual(result, crafted));
        assertTrue(inventory.getStackInSlot(0).isEmpty());
        assertTrue(inventory.getStackInSlot(1).isEmpty());
        assertTrue(ItemStack.areItemStacksEqual(blue, inventory.getStackInSlot(2)));
        assertTrue(inventory.getStackInSlot(3).isEmpty());
    }

    @Test
    void missingEveryLeafDoesNotRescanOrRetryTheSameEmptyStock() {
        var reads = new AtomicInteger();
        var inventory = new ItemStackHandler(50) {
            @Override
            public @NotNull ItemStack getStackInSlot(int slot) {
                reads.incrementAndGet();
                return super.getStackInSlot(slot);
            }
        };
        var plan = missingPlan(inventory);
        var logic = new CraftingRecipeLogic(null, inventory, new ItemStackHandler(9));
        assertFalse(plan.canExecute);
        assertEquals(4, plan.steps.size());
        reads.set(0);
        assertFalse(logic.trySubstituteChain(plan, null).canExecute);
        assertTrue(reads.get() <= inventory.getSlots(), "Repeated preview reads: " + reads.get());

        inventory.setStackInSlot(0, new ItemStack(Items.COAL, 4));
        inventory.setStackInSlot(1, new ItemStack(Items.EMERALD, 4));
        inventory.setStackInSlot(2, new ItemStack(Items.GOLD_INGOT));
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
        assertEquals(4, inventory.getStackInSlot(0).getCount());
        assertEquals(4, inventory.getStackInSlot(1).getCount());
        assertEquals(1, inventory.getStackInSlot(2).getCount());
    }

    private static CraftingChainSolver.ChainResult missingPlan(ItemStackHandler inventory) {
        var stick = new ItemStack(Items.STICK);
        var apple = new ItemStack(Items.APPLE);
        var bread = new ItemStack(Items.BREAD);
        var out = new ItemStack(Items.DIAMOND);
        var a = Ingredient.fromItem(Items.STICK);
        var b = Ingredient.fromItem(Items.APPLE);
        var target = shapeless(out, a, a, a, a, b, b, b, b, Ingredient.fromItem(Items.BREAD));
        var logic = logicWithCached(inventory, matrixOf(stick, stick, stick, stick, apple, apple, apple, apple, bread),
                target);
        var leaves = Arrays.asList(
                stepOf(shapeless(stick, Ingredient.fromItem(Items.COAL)), stick, new ItemStack(Items.COAL)),
                stepOf(shapeless(apple, Ingredient.fromItem(Items.EMERALD)), apple, new ItemStack(Items.EMERALD)),
                stepOf(shapeless(bread, Ingredient.fromItem(Items.GOLD_INGOT)), bread, new ItemStack(Items.GOLD_INGOT)));
        return new CraftingChainSolver().solve(MemorizedRecipe.createVirtual(logic.getCraftingMatrix(), out),
                Arrays.asList(leaves.get(0).recipe, leaves.get(1).recipe, leaves.get(2).recipe), inventory,
                grid -> leaves.stream().map(step -> step.matchedRecipe).filter(r -> r.matches(grid, null))
                        .findFirst().orElse(target), logic::countItemInInventory);
    }

    @Test
    void removingParentDoesNotRepeatOrLeaveOrphansOfItsDiscardedSubtree() {
        var stick = new ItemStack(Items.STICK);
        var apple = new ItemStack(Items.APPLE);
        var bread = new ItemStack(Items.BREAD);
        var a = Ingredient.fromItem(Items.STICK);
        var leaf = stepOf(shapeless(stick, Ingredient.fromItem(Items.COAL)), stick, new ItemStack(Items.COAL));
        var parent = stepOf(shapeless(apple, a, a, a, a), apple, stick, stick, stick, stick);
        var other = stepOf(shapeless(bread, Ingredient.fromItem(Items.EMERALD)), bread, new ItemStack(Items.EMERALD));
        var out = new ItemStack(Items.DIAMOND);
        var target = shapeless(out, Ingredient.fromItem(Items.APPLE), Ingredient.fromItem(Items.BREAD));
        var grid = CraftingRecipeLogic.wrapHandler(matrixOf(apple, bread));
        var input = Arrays.asList(leaf, parent, other);
        var plan = new CraftingChainSolver().solve(MemorizedRecipe.createVirtual(grid, out),
                Arrays.asList(leaf.recipe, parent.recipe, other.recipe), new ItemStackHandler(9),
                matrix -> input.stream().map(step -> step.matchedRecipe).filter(r -> r.matches(matrix, null))
                        .findFirst().orElse(target), stack -> 0);
        assertEquals(4, plan.steps.size());
        var tried = new HashSet<String>();
        CraftingChainAlternatives.tryReduced(plan.steps.subList(0, 3), grid, steps -> {
            var signature = new StringBuilder();
            for (var step : steps) signature.append(step.recipe.getRecipeResult().getItem()).append(step.count);
            assertTrue(tried.add(signature.toString()));
            assertTrue(steps.stream().noneMatch(step -> step.recipe == leaf.recipe) ||
                    steps.stream().anyMatch(step -> step.recipe == parent.recipe));
            return null;
        });
        assertTrue(tried.contains(Items.BREAD.toString() + 1));
    }
}
