package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static gregtech.common.metatileentities.workbench.CraftingChainSolverAndMemoryTest.recipe;
import static gregtech.common.metatileentities.workbench.CraftingChainSolverAndMemoryTest.template;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CraftingChainPlannerStrengthTest {

    @BeforeAll
    static void initializeVanillaItems() { AutoWorkbenchFluidReplaceTest.setUpClass(); }

    @AfterAll
    static void tearDownFixtures() { AutoWorkbenchFluidReplaceTest.tearDownClass(); }

    @Test
    void sharesOnlyTheActualSurplusOfMultiOutputIntermediateCrafts() {
        var grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(Items.BRICK));
        for (int i = 1; i <= 3; i++) grid.setStackInSlot(i, new ItemStack(Items.STICK));
        var target = MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(grid), new ItemStack(Items.PAPER));
        MemorizedRecipe clay = template(Items.COAL, Items.CLAY_BALL, 1), brick = template(Items.CLAY_BALL, Items.BRICK, 4);
        MemorizedRecipe stick = template(Items.CLAY_BALL, Items.STICK, 1);
        IRecipe makeClay = recipe(new ItemStack(Items.CLAY_BALL, 3)), makeBrick = recipe(Items.BRICK);
        IRecipe makeStick = recipe(Items.STICK), finish = recipe(Items.PAPER);

        var result = new CraftingChainSolver().solve(target, Arrays.asList(clay, brick, stick), matrix -> {
            var input = matrix.getStackInSlot(0).getItem();
            if (input == Items.COAL) return makeClay;
            if (input == Items.CLAY_BALL) return matrix.getStackInSlot(3).isEmpty() ? makeStick : makeBrick;
            return finish;
        }, stack -> stack.getItem() == Items.COAL ? 3 : 0);
        assertTrue(result.canExecute);
        assertEquals(Arrays.asList(2, 1, 1, 3, 1),
                result.steps.stream().map(step -> step.count).collect(Collectors.toList()));
        assertSame(makeClay, result.steps.get(2).matchedRecipe);
        assertSame(finish, result.steps.get(4).matchedRecipe);
    }

    @Test
    void returnedPaperWithDifferentNbtCannotBeCountedAsReusableInput() {
        var target = template(Items.CLAY_BALL, Items.BRICK, 2);
        var intermediate = template(Items.PAPER, Items.CLAY_BALL, 1);
        var modifiedPaper = new ItemStack(Items.PAPER);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("processed", true);
        modifiedPaper.setTagCompound(tag);
        var makeClay = recipe(Items.CLAY_BALL, modifiedPaper);
        var finish = recipe(Items.BRICK);
        var result = new CraftingChainSolver().solve(target, Collections.singletonList(intermediate),
                matrix -> matrix.getStackInSlot(0).getItem() == Items.PAPER ? makeClay : finish,
                input -> input.getItem() == Items.PAPER ? 1 : 0);
        assertFalse(result.canExecute);
        assertEquals(Integer.valueOf(1), result.missingItems.get(new ItemStack(Items.PAPER)));
    }

    @Test
    void loadingReplacesCachedMemoryAndPreservesBothLockedSlotPositions() {
        var grid = new ItemStackHandler(9);
        var saved = new CraftingRecipeMemory(11, grid);
        saved.notifyRecipePerformed(grid, new ItemStack(Items.PAPER));
        saved.notifyRecipePerformed(grid, new ItemStack(Items.PAPER));
        assertTrue(saved.toggleRecipeLock(0));
        saved.notifyRecipePerformed(grid, new ItemStack(Items.STICK));
        assertTrue(saved.toggleRecipeLock(0));
        assertEquals(2, saved.getLockedRecipeSlots());

        var target = new CraftingRecipeMemory(11, grid);
        target.notifyRecipePerformed(grid, new ItemStack(Items.COAL));
        assertEquals(1, target.getAllRecipes().size());
        target.deserializeNBT(saved.serializeNBT());
        assertEquals(2, target.getAllRecipes().size());
        assertSame(Items.STICK, target.getRecipeOutputAtIndex(target.getLockedRecipeIndex(0)).getItem());
        assertSame(Items.PAPER, target.getRecipeOutputAtIndex(target.getLockedRecipeIndex(1)).getItem());
        assertEquals(2, target.getRecipeAtIndex(10).timesUsed);
        assertNull(target.getRecipeAtIndex(0));
        assertNull(target.getRecipeAtIndex(11));
    }

    @Test
    void loadingIgnoresEntriesOutsideCapacityAndNormalizesValidTemporarySlot() {
        var grid = new ItemStackHandler(9);
        var memory = new CraftingRecipeMemory(2, grid);
        memory.notifyRecipePerformed(grid, new ItemStack(Items.PAPER));
        NBTTagCompound serialized = memory.serializeNBT();
        var list = serialized.getTagList("Memory", 10);
        var valid = list.getCompoundTagAt(0);
        var invalid = valid.copy();
        invalid.setInteger("Slot", 2);
        list.appendTag(invalid);
        valid.setInteger("Slot", 1);
        memory.deserializeNBT(serialized);
        assertFalse(memory.hasRecipe(1));
        assertSame(Items.PAPER, memory.getRecipeOutputAtIndex(0).getItem());
        assertEquals(1, memory.getAllRecipes().size());
    }

    @Test
    void reportsMissingReusableToolsWhenNoToolRecipeExistsAndReusesAvailableOnes() {
        var target = template(Items.IRON_PICKAXE, Items.CLAY_BALL, 3);
        IRecipe finish = recipe(Items.CLAY_BALL, new ItemStack(Items.IRON_PICKAXE, 1, 1),
                new ItemStack(Items.IRON_PICKAXE, 1, 1), new ItemStack(Items.IRON_PICKAXE, 1, 1));
        var solver = new CraftingChainSolver();
        var missing = solver.solve(target, Collections.emptyList(), matrix -> finish, item -> 1);
        assertFalse(missing.canExecute);
        assertEquals(Integer.valueOf(2), missing.missingItems.get(new ItemStack(Items.IRON_PICKAXE)));

        var satisfied = solver.solve(target, Collections.emptyList(), matrix -> finish, item -> 3);
        assertTrue(satisfied.canExecute);
        assertTrue(satisfied.missingItems.isEmpty());
        assertFalse(CraftingChainSolver.isReusableLeftover(new ItemStack(Items.DYE, 1, 1),
                new ItemStack(Items.DYE, 1, 2)));
        assertFalse(CraftingChainSolver.isReusableLeftover(new ItemStack(Items.PAPER), ItemStack.EMPTY));
    }

    @Test
    void deductsSharedInventoryReservesSurplusAndReusesCraftedToolAndMultiTank() {
        var grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(Items.BRICK));
        grid.setStackInSlot(1, new ItemStack(Items.STICK));
        grid.setStackInSlot(2, new ItemStack(Items.IRON_INGOT));
        var target = MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(grid), new ItemStack(Items.PAPER));
        MemorizedRecipe brick = template(Items.CLAY_BALL, Items.BRICK, 1), stick = template(Items.CLAY_BALL, Items.STICK, 2);
        MemorizedRecipe clay = template(Items.COAL, Items.CLAY_BALL, 1), toolRec = template(Items.IRON_INGOT, Items.IRON_PICKAXE, 1);
        ItemStack wornPick = new ItemStack(Items.IRON_PICKAXE, 1, 1);
        IRecipe makeClay = recipe(new ItemStack(Items.CLAY_BALL, 3)), makeTool = recipe(Items.IRON_PICKAXE);
        IRecipe makeBrick = recipe(Items.BRICK, ItemStack.EMPTY, wornPick);
        IRecipe makeStick = recipe(Items.STICK, ItemStack.EMPTY, ItemStack.EMPTY, wornPick);
        brick.getCraftingMatrix().setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
        stick.getCraftingMatrix().setStackInSlot(2, new ItemStack(Items.IRON_PICKAXE));
        Function<InventoryCrafting, IRecipe> matcher = m -> {
            Item first = m.getStackInSlot(0).getItem();
            if (first == Items.COAL) return makeClay;
            if (first == Items.IRON_INGOT) return makeTool;
            return first == Items.CLAY_BALL ? (m.getStackInSlot(2).isEmpty() ? makeBrick : makeStick) : recipe(Items.PAPER);
        };
        var recipes = Arrays.asList(brick, stick, clay, toolRec);
        assertFalse(new CraftingChainSolver().solve(target, recipes, matcher,
                s -> s.getItem() == Items.COAL || s.getItem() == Items.IRON_INGOT ? 1 : 0).canExecute);
        var res = new CraftingChainSolver().solve(target, recipes, matcher,
                s -> s.getItem() == Items.COAL ? 1 : (s.getItem() == Items.IRON_INGOT ? 2 : 0));
        assertTrue(res.canExecute);
        assertEquals(5, res.steps.size());
    }

    @Test
    void multiTankAndBrokenToolAndPlainMapComparisonHonorExactBoundaries() {
        ItemStack tankA = AutoWorkbenchFluidReplaceTest.multiTankWith(
                AutoWorkbenchFluidReplaceTest.water, 2_000, AutoWorkbenchFluidReplaceTest.lava, 1_000);
        ItemStack tankB = AutoWorkbenchFluidReplaceTest.multiTankWith(
                AutoWorkbenchFluidReplaceTest.water, 1_000, null, 0);
        IRecipe gtFluid = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "chain_mt_test"),
                new ItemStack(Items.STICK), "F", 'F', tankB);
        assertEquals(Boolean.TRUE, CraftingChainSolver.directReusableClassification(gtFluid, tankA));
        assertTrue(CraftingChainSolver.isReusableLeftover(tankB,
                AutoWorkbenchFluidReplaceTest.multiTankWith(null, 0, null, 0)));
        Item brokenTool = Mockito.mock(Item.class, Mockito.withSettings().useConstructor()
                .defaultAnswer(Mockito.CALLS_REAL_METHODS).extraInterfaces(IGTTool.class));
        Mockito.doReturn(false).when(brokenTool).hasContainerItem(Mockito.any());
        assertEquals(Boolean.FALSE, CraftingChainSolver.directReusableClassification(gtFluid, new ItemStack(brokenTool)));
        var fast = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(fast, new ItemStack(Items.IRON_INGOT), 2);
        Map<ItemStack, Integer> plain = new LinkedHashMap<>();
        plain.put(new ItemStack(Items.GOLD_INGOT), 2);
        assertFalse(CraftingChainSolver.missingMapsEqual(fast, plain));
    }
}
