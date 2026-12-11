package gregtech.common.metatileentities.workbench;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainRemainingSpaceTest {

    @BeforeAll
    static void bootstrap() { Bootstrap.register(); }

    @Test
    void executeChainStepRejectsWhenReturnedContainerWouldStealLastSlotFromIntermediate() {
        Item filledCell = createStackableContainerItem(null), emptyCell = new Item().setMaxStackSize(64);
        ItemStackHandler inv = new ItemStackHandler(2), grid = new ItemStackHandler(9);
        inv.setStackInSlot(0, new ItemStack(filledCell, 2));
        grid.setStackInSlot(0, new ItemStack(Items.STICK));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, inv, grid);
        IRecipe subRecipe = stubContainerRecipe(filledCell, new ItemStack(Items.CLAY_BALL), new ItemStack(emptyCell));
        ChainStep step = createChainStep(filledCell, new ItemStack(Items.CLAY_BALL), subRecipe);
        assertFalse(logic.executeChainStep(step));
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertTrue(inv.getStackInSlot(1).isEmpty());
        assertEquals(Items.STICK, grid.getStackInSlot(0).getItem());
    }

    @Test
    void chainReservesLastStorageSlotForIntermediateWhenReturnsCanGoToPlayer() {
        IRecipe recipe = stubContainerRecipe(Items.WATER_BUCKET, new ItemStack(Items.CLAY_BALL), new ItemStack(Items.BUCKET));
        ItemStackHandler inv = new ItemStackHandler(2), overflow = new ItemStackHandler(1);
        inv.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET, 2));
        ItemStackHandler grid = createChainStep(Items.WATER_BUCKET, new ItemStack(Items.CLAY_BALL), recipe).recipe.getCraftingMatrix();
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, inv, grid) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
        };
        assertEquals(Items.CLAY_BALL, logic.consumeChainRecipe(overflow).getItem());
        assertEquals(Items.CLAY_BALL, inv.getStackInSlot(1).getItem());
        assertEquals(Items.BUCKET, overflow.getStackInSlot(0).getItem());
    }

    @Test
    void executeChainStepSucceedsAtomicallyWhenVacatedSlotOrSecondSlotFitsBoth() {
        Item filledCell = createStackableContainerItem(null), emptyCell = new Item().setMaxStackSize(64);
        IRecipe subRecipe = stubContainerRecipe(filledCell, new ItemStack(Items.CLAY_BALL), new ItemStack(emptyCell));
        ChainStep step = createChainStep(filledCell, new ItemStack(Items.CLAY_BALL), subRecipe);
        ItemStackHandler twoSlotInv = new ItemStackHandler(2), grid = new ItemStackHandler(9);
        twoSlotInv.setStackInSlot(0, new ItemStack(filledCell, 1));
        grid.setStackInSlot(0, new ItemStack(Items.DIAMOND));
        CraftingRecipeLogic logicSingle = new CraftingRecipeLogic(null, twoSlotInv, grid);
        assertTrue(logicSingle.executeChainStep(step));
        assertEquals(emptyCell, twoSlotInv.getStackInSlot(0).getItem());
        assertEquals(Items.CLAY_BALL, twoSlotInv.getStackInSlot(1).getItem());
        assertEquals(Items.DIAMOND, grid.getStackInSlot(0).getItem());
        ItemStackHandler threeSlotInv = new ItemStackHandler(3);
        threeSlotInv.setStackInSlot(0, new ItemStack(filledCell, 2));
        CraftingRecipeLogic logicStacked = new CraftingRecipeLogic(null, threeSlotInv, new ItemStackHandler(9));
        assertTrue(logicStacked.executeChainStep(step));
        assertEquals(1, threeSlotInv.getStackInSlot(0).getCount());
        assertEquals(emptyCell, threeSlotInv.getStackInSlot(1).getItem());
        assertEquals(Items.CLAY_BALL, threeSlotInv.getStackInSlot(2).getItem());
    }

    @Test
    void consumeWithAcceptanceValidatesOverflowInventoryAndPreferredSlotFallback() {
        Item emptyCell = new Item().setMaxStackSize(64), filledCell = createStackableContainerItem(emptyCell);
        IRecipe recipe = stubContainerRecipe(filledCell, new ItemStack(Items.GOLD_INGOT), new ItemStack(emptyCell));
        ItemStackHandler restrictedInv = new ItemStackHandler(2) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slot == 0 ? stack.getItem() == filledCell : stack.getItem() == Items.COAL;
            }
        };
        restrictedInv.setStackInSlot(0, new ItemStack(filledCell, 2));
        restrictedInv.setStackInSlot(1, new ItemStack(Items.COAL, 64));
        ItemStackHandler matrix = new ItemStackHandler(9);
        matrix.setStackInSlot(0, new ItemStack(filledCell, 1));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, restrictedInv, matrix) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
        };
        assertTrue(logic.consumeRecipeItemsWithResult(null).isEmpty());
        assertEquals(2, restrictedInv.getStackInSlot(0).getCount());
        ItemStackHandler fullOverflow = new ItemStackHandler(1), freeOverflow = new ItemStackHandler(1);
        fullOverflow.setStackInSlot(0, new ItemStack(Items.FLINT, 64));
        assertFalse(CraftingRecipeLogic.canAcceptAllInHandler(fullOverflow, null,
                Collections.singletonList(new ItemStack(emptyCell))));
        AtomicBoolean callbackOrderOk = new AtomicBoolean(false);
        ItemStack crafted = logic.consumeRecipeItemsWithAcceptance(
                (st, tx, res, ov) -> CraftingRecipeLogic.canAcceptAllInHandler(freeOverflow, tx, ov),
                res -> callbackOrderOk.set(freeOverflow.getStackInSlot(0).isEmpty()), freeOverflow);
        assertEquals(Items.GOLD_INGOT, crafted.getItem());
        assertTrue(callbackOrderOk.get());
        assertEquals(emptyCell, freeOverflow.getStackInSlot(0).getItem());
    }

    @Test
    void storageInsertionAndInvalidChainStepEdgeBranchesHandleEmptyAndNullCleanly() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(1, new ItemStack(Items.BUCKET, 2));
        TransactionalItemStorage storage = TransactionalItemStorage.of(inv);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(CraftingRecipeLogic.insertIntoStorage(storage, tx, 0, ItemStack.EMPTY).isEmpty());
            assertTrue(CraftingRecipeLogic.insertIntoStorage(
                    storage, tx, -1, new ItemStack(Items.BUCKET, 1)).isEmpty());
            assertEquals(3, storage.getStackInSlot(1).getCount());
        }
        assertTrue(CraftingRecipeLogic.canAcceptAllInHandler(null, null, Collections.emptyList()));
        assertFalse(CraftingRecipeLogic.canAcceptAllInHandler(null, null,
                Collections.singletonList(new ItemStack(Items.BUCKET))));

        CraftingRecipeLogic emptyLogic = new CraftingRecipeLogic(null, inv, new ItemStackHandler(9));
        assertTrue(emptyLogic.consumeRecipeItemsWithAcceptance(null, null, null).isEmpty());
        IRecipe nonMatching = stubContainerRecipe(Items.DIAMOND, new ItemStack(Items.STICK), ItemStack.EMPTY);
        ChainStep unmatchedStep = createChainStep(Items.APPLE, new ItemStack(Items.STICK), nonMatching);
        assertFalse(emptyLogic.executeChainStep(unmatchedStep));

        IRecipe emptyOut = stubContainerRecipe(Items.BUCKET, ItemStack.EMPTY, ItemStack.EMPTY);
        ItemStackHandler bucketGrid = new ItemStackHandler(9);
        bucketGrid.setStackInSlot(0, new ItemStack(Items.BUCKET));
        CraftingRecipeLogic emptyOutLogic = new CraftingRecipeLogic(null, inv, bucketGrid) {
            @Override public IRecipe getCachedRecipe() { return emptyOut; }
        };
        assertTrue(emptyOutLogic.consumeRecipeItemsWithAcceptance(null, null, null).isEmpty());
    }

    @Test
    void preferReturnsKeepsReusableToolInStorageWhenEarlierCellOverflowsToPlayer() {
        Item emptyCell = new Item().setMaxStackSize(64), filledCell = createStackableContainerItem(emptyCell);
        var inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(filledCell, 2));
        inv.setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
        inv.setStackInSlot(2, new ItemStack(Items.CLAY_BALL));
        var overflow = new ItemStackHandler(1);
        var grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(filledCell));
        grid.setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
        IRecipe rec = CraftingChainSolverAndMemoryTest.recipe(
                Items.CLAY_BALL, new ItemStack(emptyCell), new ItemStack(Items.IRON_PICKAXE, 1, 1));
        Mockito.when(rec.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(rec.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromItem(filledCell), Ingredient.fromItem(Items.IRON_PICKAXE)));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, inv, grid) {
            @Override public IRecipe getCachedRecipe() { return rec; }
        };
        assertEquals(Items.CLAY_BALL, logic.consumeChainRecipe(overflow).getItem());
        assertEquals(Items.IRON_PICKAXE, inv.getStackInSlot(1).getItem());
        assertEquals(2, inv.getStackInSlot(2).getCount());
        assertEquals(emptyCell, overflow.getStackInSlot(0).getItem());
    }

    private static Item createStackableContainerItem(Item container) {
        Item item = new Item().setMaxStackSize(64);
        if (container != null) item.setContainerItem(container);
        return item;
    }

    private static ChainStep createChainStep(Item inputItem, ItemStack output, IRecipe matchedRecipe) {
        IItemHandlerModifiable grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(inputItem, 1));
        MemorizedRecipe mem = MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(grid), output);
        return new ChainStep(mem, matchedRecipe, 1);
    }

    private static IRecipe stubContainerRecipe(Item inputItem, ItemStack output, ItemStack remaining) {
        IRecipe r = Mockito.mock(IRecipe.class);
        Mockito.when(r.matches(Mockito.any(), Mockito.any())).thenAnswer(
                a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItem() == inputItem);
        Mockito.when(r.getCraftingResult(Mockito.any())).thenAnswer(a -> output.copy());
        Mockito.when(r.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY, Ingredient.fromItem(inputItem)));
        Mockito.when(r.getRemainingItems(Mockito.any())).thenAnswer(a -> {
            NonNullList<ItemStack> rem = NonNullList.withSize(9, ItemStack.EMPTY);
            if (!remaining.isEmpty()) rem.set(0, remaining.copy());
            return rem;
        });
        return r;
    }
}
