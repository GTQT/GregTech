package gregtech.common.metatileentities.workbench;

import gregtech.api.modules.IModuleManager;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainSolverAndMemoryTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void filledContainersAreConsumedForEachIntermediateCraft() {
        var finalRecipe = template(Items.CLAY_BALL, Items.GOLD_INGOT, 2);
        var intermediate = template(Items.WATER_BUCKET, Items.CLAY_BALL, 1);
        IRecipe finish = recipe(Items.GOLD_INGOT, ItemStack.EMPTY);
        IRecipe processWater = recipe(Items.CLAY_BALL, new ItemStack(Items.BUCKET));
        var solver = new CraftingChainSolver();
        var missing = solver.solve(finalRecipe, Collections.singletonList(intermediate),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.CLAY_BALL ? finish : processWater,
                stack -> stack.getItem() == Items.WATER_BUCKET ? 1 : 0);
        assertFalse(missing.canExecute);
        assertEquals(Integer.valueOf(1), missing.missingItems.get(new ItemStack(Items.WATER_BUCKET)));
        var complete = solver.solve(finalRecipe, Collections.singletonList(intermediate),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.CLAY_BALL ? finish : processWater,
                stack -> stack.getItem() == Items.WATER_BUCKET ? 2 : 0);
        assertTrue(complete.canExecute);
        assertSame(processWater, complete.steps.get(0).matchedRecipe);
        assertEquals(2, complete.steps.get(0).count);
        assertSame(finish, complete.steps.get(1).matchedRecipe);
    }

    @Test
    void missingRootRecipeDoesNotProduceAnExecutablePlan() {
        var target = template(Items.IRON_INGOT, Items.IRON_NUGGET, 1);
        var result = new CraftingChainSolver().solve(target, Collections.emptyList(), matrix -> null, item -> 64);
        assertFalse(result.canExecute);
        assertTrue(result.missingItems.isEmpty());
        assertTrue(result.steps.isEmpty());
    }

    @Test
    void rejectsCycleAndReportsTheFirstUnobtainableInput() {
        var first = template(Items.GOLD_INGOT, Items.IRON_INGOT, 1);
        var second = template(Items.IRON_INGOT, Items.GOLD_INGOT, 1);
        IRecipe makeIron = recipe(Items.IRON_INGOT);
        IRecipe makeGold = recipe(Items.GOLD_INGOT);
        var result = new CraftingChainSolver().solve(first, Arrays.asList(null, first, second),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.GOLD_INGOT ? makeIron : makeGold,
                item -> 0);
        assertFalse(result.canExecute);
        assertEquals(Collections.singletonList(1), new ArrayList<>(result.missingItems.values()));
        assertTrue(result.missingItems.containsKey(new ItemStack(Items.IRON_INGOT)));
        assertEquals(2, result.steps.size());
    }

    @Test
    void rejectsIntermediateWhoseMatchingRecipeProducesNoItem() {
        var target = template(Items.CLAY_BALL, Items.BRICK, 1);
        var intermediate = template(Items.FLINT, Items.CLAY_BALL, 1);
        IRecipe finish = recipe(Items.BRICK);
        IRecipe empty = Mockito.mock(IRecipe.class);
        Mockito.when(empty.getCraftingResult(Mockito.any())).thenReturn(ItemStack.EMPTY);
        var result = new CraftingChainSolver().solve(target, Collections.singletonList(intermediate),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.CLAY_BALL ? finish : empty,
                item -> 0);
        assertFalse(result.canExecute);
        assertEquals(Integer.valueOf(1), result.missingItems.get(new ItemStack(Items.CLAY_BALL)));
        assertSame(finish, result.steps.get(0).matchedRecipe);
        assertEquals(1, result.steps.size());
    }

    @Test
    void craftsMissingReusableToolForTwoSimultaneousToolSlots() {
        var target = template(Items.IRON_PICKAXE, Items.CLAY_BALL, 2);
        var tool = template(Items.IRON_INGOT, Items.IRON_PICKAXE, 1);
        IRecipe makeTool = recipe(Items.IRON_PICKAXE);
        IRecipe finish = recipe(Items.CLAY_BALL, new ItemStack(Items.IRON_PICKAXE, 1, 1),
                new ItemStack(Items.IRON_PICKAXE, 1, 2));
        var result = new CraftingChainSolver().solve(target, Collections.singletonList(tool),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.IRON_INGOT ? makeTool : finish,
                item -> 1);
        assertTrue(result.canExecute);
        assertEquals(2, result.steps.size());
        assertSame(makeTool, result.steps.get(0).matchedRecipe);
        assertEquals(1, result.steps.get(0).count);
        assertSame(finish, result.steps.get(1).matchedRecipe);
    }

    @Test
    void returnedIdenticalItemStillNeedsOneCopyPerOccupiedSlot() {
        var target = template(Items.PAPER, Items.STRING, 2);
        IRecipe finish = recipe(Items.STRING, new ItemStack(Items.PAPER), new ItemStack(Items.PAPER));
        var solver = new CraftingChainSolver();
        var oneCopy = solver.solve(target, Collections.emptyList(), matrix -> finish, item -> 1);
        assertFalse(oneCopy.canExecute);
        assertEquals(Integer.valueOf(1), oneCopy.missingItems.get(new ItemStack(Items.PAPER)));
        var twoCopies = solver.solve(target, Collections.emptyList(), matrix -> finish, item -> 2);
        assertTrue(twoCopies.canExecute);
        assertTrue(twoCopies.missingItems.isEmpty());
        assertEquals(1, twoCopies.steps.size());
    }

    @Test
    void saturatedDemandRemainsPositiveAcrossDeeplyNestedRecipes() {
        Item[] tier = { Items.STICK, Items.PAPER, Items.COAL, Items.CLAY_BALL, Items.BRICK, Items.BONE,
                Items.STRING, Items.APPLE, Items.GOLD_NUGGET, Items.IRON_NUGGET, Items.GHAST_TEAR, Items.DIAMOND };
        var templates = new ArrayList<MemorizedRecipe>();
        var matches = new IdentityHashMap<Item, IRecipe>();
        for (int i = 0; i < tier.length - 1; i++) {
            templates.add(template(tier[i], tier[i + 1], 9));
            matches.put(tier[i], recipe(tier[i + 1]));
        }
        var result = new CraftingChainSolver().solve(templates.get(templates.size() - 1), templates,
                matrix -> matches.get(matrix.getStackInSlot(0).getItem()), item -> 0);
        assertFalse(result.canExecute);
        assertEquals(1, result.missingItems.size());
        assertEquals(Integer.valueOf(Integer.MAX_VALUE), result.missingItems.get(new ItemStack(Items.STICK)));
        assertEquals(templates.size(), result.steps.size());
        assertTrue(result.steps.stream().allMatch(step -> step.count > 0));
    }

    @Test
    void lockAndUnlockKeepOriginalGridAndRememberItAcrossNbt() {
        ItemStackHandler grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var memory = new CraftingRecipeMemory(100, grid);
        var result = new ItemStack(Items.IRON_NUGGET);
        memory.notifyRecipePerformed(grid, result);
        int initialVersion = memory.getRecipeVersion();
        assertTrue(memory.toggleRecipeLock(0));
        int lockedIndex = memory.getLockedRecipeIndex(0);
        assertTrue(memory.getRecipeAtIndex(lockedIndex).isRecipeLocked());
        assertTrue(memory.toggleRecipeLock(lockedIndex));
        grid.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        memory.notifyRecipePerformed(grid, result);

        var restored = new CraftingRecipeMemory(100, grid);
        restored.deserializeNBT(memory.serializeNBT());
        assertEquals(initialVersion + 3, memory.getRecipeVersion());
        assertFalse(restored.getRecipeAtIndex(0).isRecipeLocked());
        assertSame(Items.IRON_INGOT, restored.getRecipeAtIndex(0).getCraftingMatrixSlot(0).getItem());
        assertEquals(1, restored.getAllRecipes().size());
    }

    static MemorizedRecipe template(Item input, Item output, int occupiedSlots) {
        ItemStackHandler grid = new ItemStackHandler(9);
        for (int i = 0; i < occupiedSlots; i++) grid.setStackInSlot(i, new ItemStack(input));
        return MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(grid), new ItemStack(output));
    }

    static IRecipe recipe(Item output, ItemStack... remainingItems) {
        return recipe(new ItemStack(output), remainingItems);
    }

    static IRecipe recipe(ItemStack output, ItemStack... remainingItems) {
        IRecipe recipe = Mockito.mock(IRecipe.class);
        NonNullList<ItemStack> remainders = NonNullList.from(ItemStack.EMPTY, remainingItems);
        Mockito.when(recipe.getCraftingResult(Mockito.any())).thenReturn(output);
        Mockito.when(recipe.getRemainingItems(Mockito.any())).thenReturn(remainders);
        return recipe;
    }
}
