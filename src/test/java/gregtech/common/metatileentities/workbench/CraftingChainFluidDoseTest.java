package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainResult;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CraftingChainFluidDoseTest {

    private static Item largeFluidCell;

    @BeforeAll
    static void setUpClass() {
        AutoWorkbenchFluidReplaceTest.setUpClass();
        largeFluidCell = new Item() {
            { setMaxStackSize(16); }
            @Override public boolean hasContainerItem(@NotNull ItemStack stack) { return true; }
            @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                            @Nullable NBTTagCompound nbt) {
                return new GTFluidHandlerItemStack(stack, 8_000);
            }
        };
    }

    @AfterAll
    static void tearDownClass() {
        AutoWorkbenchFluidReplaceTest.tearDownClass();
    }

    @Test
    void fluidDoseRequiresAnExtractableContainer() {
        ItemStack cell = cellWith(FluidRegistry.WATER, 1_000);
        var output = new ItemStack(Items.CLAY_BALL);
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "water_access_test"),
                output, "F", 'F', cell);
        var target = stepOf(recipe, output, cell).recipe;
        var blocked = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };
        blocked.setStackInSlot(0, cell.copy());
        var solver = new CraftingChainSolver();
        assertFalse(solver.solve(target, Collections.emptyList(), blocked, m -> recipe, s -> 0).canExecute);
        assertTrue(solver.solve(target, Collections.emptyList(), matrixOf(cell), m -> recipe, s -> 0).canExecute);
    }

    @Test
    void fluidDoseLedgerPlansAndExecutesTwoPaperCraftsFromSingleTwoBucketCell() {
        ItemStack cell1k = cellWith(FluidRegistry.WATER, 1_000), cell2k = cellWith(FluidRegistry.WATER, 2_000);
        IRecipe makePaper = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "paper_dose_test"),
                new ItemStack(Items.PAPER, 2), "RWF",
                'R', new ItemStack(Items.REEDS), 'W', new ItemStack(Items.REEDS), 'F', cell1k);
        IRecipe makeBook = shapeless(new ItemStack(Items.BOOK), Ingredient.fromItem(Items.PAPER),
                Ingredient.fromItem(Items.PAPER), Ingredient.fromItem(Items.PAPER),
                Ingredient.fromItem(Items.LEATHER));
        MemorizedRecipe paperMem = stepOf(makePaper, new ItemStack(Items.PAPER, 2),
                new ItemStack(Items.REEDS), new ItemStack(Items.REEDS), cell2k).recipe;
        ItemStackHandler grid = matrixOf(new ItemStack(Items.PAPER), new ItemStack(Items.PAPER),
                new ItemStack(Items.PAPER), new ItemStack(Items.LEATHER));
        MemorizedRecipe bookTarget = MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(grid), new ItemStack(Items.BOOK));
        ItemStackHandler inv = new ItemStackHandler(4), playerOverflow = new ItemStackHandler(2);
        inv.setStackInSlot(0, cell2k.copy());
        inv.setStackInSlot(1, new ItemStack(Items.REEDS, 4));
        inv.setStackInSlot(2, new ItemStack(Items.LEATHER, 1));

        CraftingRecipeLogic logic = logicWithCached(inv, grid, makeBook);
        CraftingChainSolver solver = new CraftingChainSolver();
        ChainResult solved = solver.solve(bookTarget, Collections.singletonList(paperMem), inv,
                m -> m.getStackInSlot(0).getItem() == Items.REEDS ? makePaper : makeBook,
                logic::countItemInInventory);
        assertTrue(solved.canExecute);
        assertTrue(solver.solve(bookTarget, Collections.singletonList(paperMem),
                m -> m.getStackInSlot(0).getItem() == Items.REEDS ? makePaper : makeBook,
                logic::countItemInInventory).canExecute);

        ItemStack book = logic.executeChainCraftRound(
                Collections.singletonList(solved.steps.get(0)), playerOverflow, null);
        assertSame(Items.BOOK, book.getItem());
        assertEquals(1, logic.countItemInInventory(new ItemStack(Items.PAPER)));
    }

    @Test
    void fluidDoseLedgerRejectsInsufficientDosesOrContainersAndResolvesFluidSubRecipe() {
        ItemStack cell1k = cellWith(FluidRegistry.WATER, 1_000), cell2k = cellWith(FluidRegistry.WATER, 2_000);
        IRecipe makePaper = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "paper_1k_test"),
                new ItemStack(Items.PAPER, 2), "RWF",
                'R', new ItemStack(Items.REEDS), 'W', new ItemStack(Items.REEDS), 'F', cell1k);
        IRecipe makeBook = shapeless(new ItemStack(Items.BOOK), Ingredient.fromItem(Items.PAPER),
                Ingredient.fromItem(Items.PAPER), Ingredient.fromItem(Items.PAPER));
        MemorizedRecipe paperMem1k = stepOf(makePaper, new ItemStack(Items.PAPER, 2),
                new ItemStack(Items.REEDS), new ItemStack(Items.REEDS), cell1k).recipe;
        MemorizedRecipe bookTarget = stepOf(makeBook, new ItemStack(Items.BOOK),
                new ItemStack(Items.PAPER), new ItemStack(Items.PAPER), new ItemStack(Items.PAPER)).recipe;
        ItemStackHandler oneBucketInv = new ItemStackHandler(2);
        oneBucketInv.setStackInSlot(0, cell1k.copy());
        oneBucketInv.setStackInSlot(1, new ItemStack(Items.REEDS, 4));
        CraftingChainSolver solver = new CraftingChainSolver();
        assertFalse(solver.solve(bookTarget, Collections.singletonList(paperMem1k), oneBucketInv,
                m -> m.getStackInSlot(0).getItem() == Items.REEDS ? makePaper : makeBook,
                s -> s.getItem() == Items.REEDS ? 4 : (s.getItem() == largeFluidCell ? 1 : 0)).canExecute);

        IRecipe twoWater = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "two_water_test"),
                new ItemStack(Items.CLAY_BALL), "FF", 'F', cell1k);
        IRecipe fillCell = shapeless(cell2k.copy(), Ingredient.fromItem(Items.SNOWBALL));
        MemorizedRecipe twoTarget = stepOf(twoWater, new ItemStack(Items.CLAY_BALL), cell1k, cell1k).recipe;
        MemorizedRecipe sub = stepOf(fillCell, cell2k, new ItemStack(Items.SNOWBALL)).recipe;
        ItemStackHandler twoInv = new ItemStackHandler(2);
        twoInv.setStackInSlot(0, cell2k.copy());
        assertFalse(solver.solve(twoTarget, Collections.emptyList(), twoInv, m -> twoWater, s -> 0).canExecute);
        twoInv.setStackInSlot(1, new ItemStack(Items.SNOWBALL, 1));
        assertTrue(solver.solve(twoTarget, Collections.singletonList(sub), twoInv,
                m -> m.getStackInSlot(0).getItem() == Items.SNOWBALL ? fillCell : twoWater,
                s -> s.getItem() == Items.SNOWBALL ? 1 : 0).canExecute);
    }

    @Test
    void fluidDoseLedgerTracksSequentialDepletionAcrossStepsAndDistinguishesFluids() {
        ItemStack water1k = cellWith(FluidRegistry.WATER, 1_000), water2k = cellWith(FluidRegistry.WATER, 2_000);
        ItemStack lava1k = cellWith(FluidRegistry.LAVA, 1_000);
        IRecipe stepWaterA = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "water_step_a"),
                new ItemStack(Items.CLAY_BALL), "AF", 'A', new ItemStack(Items.FLINT), 'F', water1k);
        IRecipe stepWaterB = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "water_step_b"),
                new ItemStack(Items.BRICK), "BF", 'B', new ItemStack(Items.COAL), 'F', water1k);
        IRecipe stepLava = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "lava_step"),
                new ItemStack(Items.GOLD_INGOT), "CF", 'C', new ItemStack(Items.CLAY_BALL), 'F', lava1k);
        IRecipe finish = shapeless(new ItemStack(Items.DIAMOND),
                Ingredient.fromItem(Items.GOLD_INGOT), Ingredient.fromItem(Items.BRICK));
        MemorizedRecipe memA = stepOf(stepWaterA, new ItemStack(Items.CLAY_BALL), new ItemStack(Items.FLINT), water2k).recipe;
        MemorizedRecipe memB = stepOf(stepWaterB, new ItemStack(Items.BRICK), new ItemStack(Items.COAL), water2k).recipe;
        MemorizedRecipe memLava = stepOf(stepLava, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.CLAY_BALL), lava1k).recipe;
        MemorizedRecipe root = stepOf(finish, new ItemStack(Items.DIAMOND), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.BRICK)).recipe;
        ItemStackHandler inv = new ItemStackHandler(4);
        inv.setStackInSlot(0, water2k.copy());
        inv.setStackInSlot(1, new ItemStack(Items.FLINT, 1));
        inv.setStackInSlot(2, new ItemStack(Items.COAL, 1));
        CraftingChainSolver solver = new CraftingChainSolver();
        java.util.List<MemorizedRecipe> all = java.util.Arrays.asList(memA, memB, memLava);
        java.util.function.Function<net.minecraft.inventory.InventoryCrafting, IRecipe> find = m -> {
            Item first = m.getStackInSlot(0).getItem();
            if (first == Items.FLINT) return stepWaterA;
            if (first == Items.COAL) return stepWaterB;
            return first == Items.CLAY_BALL ? stepLava : finish;
        };
        java.util.function.ToIntFunction<ItemStack> count = s ->
                s.getItem() == Items.FLINT || s.getItem() == Items.COAL ? 1 : 0;
        assertFalse(solver.solve(root, all, inv, find, count).canExecute);
        inv.setStackInSlot(3, lava1k.copy());
        assertTrue(solver.solve(root, all, inv, find, count).canExecute);
        inv.setStackInSlot(0, water1k.copy());
        assertFalse(solver.solve(root, all, inv, find, count).canExecute);
    }

    private static ItemStack cellWith(Fluid fluid, int amount) {
        ItemStack stack = new ItemStack(largeFluidCell);
        stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(fluid, amount), true);
        return stack;
    }
}
