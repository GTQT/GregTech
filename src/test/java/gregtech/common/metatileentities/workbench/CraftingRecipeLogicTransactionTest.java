package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.item.TransactionalItemStorageRegistry;
import gregtech.api.transfer.transaction.SnapshotParticipant;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.IForgeRegistryEntry;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingRecipeLogicTransactionTest {

    @BeforeAll
    static void bootstrap() { Bootstrap.register(); }

    @Test
    void commitDeductsIngredientsAndReturnsContainerRemainingItem() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET, 1));
        inv.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 3));
        IRecipe recipe = new SimpleRecipe(new ItemStack(Items.GOLD_INGOT, 1), Items.WATER_BUCKET, Items.IRON_INGOT);
        CraftingRecipeLogic logic = createLogic(inv, recipe, Items.WATER_BUCKET, Items.IRON_INGOT);

        ItemStack result = logic.consumeRecipeItemsWithResult(null);
        assertEquals(Items.GOLD_INGOT, result.getItem());
        assertEquals(Items.BUCKET, inv.getStackInSlot(0).getItem());
        assertEquals(2, inv.getStackInSlot(1).getCount());
    }

    @Test
    void rejectedResultAcceptanceAbortsWithoutMutatingBacking() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        inv.setStackInSlot(1, new ItemStack(Items.COAL, 2));
        IRecipe recipe = new SimpleRecipe(new ItemStack(Items.GOLD_INGOT, 1), Items.IRON_INGOT, Items.COAL);
        CraftingRecipeLogic logic = createLogic(inv, recipe, Items.IRON_INGOT, Items.COAL);

        assertTrue(logic.consumeRecipeItemsWithResult(res -> false).isEmpty());
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertEquals(2, inv.getStackInSlot(1).getCount());
    }

    @Test
    void sharedPoolAdapterPreventsOverCommitmentAndCommitsExactDelta() {
        Item ironBlock = Item.getItemFromBlock(Blocks.IRON_BLOCK);
        ItemStackHandler marker = new ItemStackHandler(2);
        marker.setStackInSlot(0, new ItemStack(ironBlock, 1));
        marker.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 9));
        SharedPoolStorage pool = new SharedPoolStorage(ironBlock, 9);
        Function<IItemHandler, TransactionalItemStorage> adapter = h -> h == marker ? pool : null;

        TransactionalItemStorageRegistry.register(adapter);
        try {
            IRecipe recipe = new SimpleRecipe(new ItemStack(Items.DIAMOND, 1), ironBlock, Items.IRON_INGOT);
            CraftingRecipeLogic logic = createLogic(new ItemHandlerList(marker), recipe, ironBlock, Items.IRON_INGOT);
            assertTrue(logic.consumeRecipeItemsWithResult(null).isEmpty());
            assertEquals(9, pool.realUnits);
            pool.realUnits = 10;
            pool.currentUnits = 10;
            assertEquals(Items.DIAMOND, logic.consumeRecipeItemsWithResult(null).getItem());
            assertEquals(0, pool.realUnits);
        } finally {
            TransactionalItemStorageRegistry.unregister(adapter);
        }
    }

    @Test
    void shortExtractCommitFailureRollsBackAndRecoversOverflowIntoInventory() {
        ItemStackHandler chest = new ItemStackHandler(2);
        chest.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        ItemHandlerList combined = new ItemHandlerList(chest, new NonInsertableShortExtractHandler());
        IRecipe recipe = new SimpleRecipe(
                new ItemStack(Items.GOLD_INGOT, 1), Items.IRON_INGOT, Items.DIAMOND, Items.DIAMOND);
        CraftingRecipeLogic logic = createLogic(combined, recipe, Items.IRON_INGOT, Items.DIAMOND, Items.DIAMOND);

        assertTrue(logic.consumeRecipeItemsWithResult(null).isEmpty());
        assertEquals(3, chest.getStackInSlot(0).getCount());
        assertEquals(Items.DIAMOND, chest.getStackInSlot(1).getItem());
        assertEquals(1, chest.getStackInSlot(1).getCount());
    }

    private static CraftingRecipeLogic createLogic(IItemHandlerModifiable handlers, IRecipe recipe, Item... grid) {
        ItemStackHandler matrix = new ItemStackHandler(9);
        for (int i = 0; i < grid.length; i++) matrix.setStackInSlot(i, new ItemStack(grid[i], 1));
        return new CraftingRecipeLogic(null, handlers, matrix) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
        };
    }

    private static final class SimpleRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {

        final ItemStack output;
        final Item[] required;

        SimpleRecipe(ItemStack output, Item... required) { this.output = output; this.required = required; }

        @Override
        public boolean matches(@NotNull InventoryCrafting inv, World worldIn) {
            for (int i = 0; i < required.length; i++) {
                if (inv.getStackInSlot(i).getItem() != required[i]) return false;
            }
            return true;
        }

        @NotNull @Override public ItemStack getCraftingResult(@NotNull InventoryCrafting inv) { return output.copy(); }
        @Override public boolean canFit(int width, int height) { return true; }
        @NotNull @Override public ItemStack getRecipeOutput() { return output; }

        @NotNull @Override
        public NonNullList<Ingredient> getIngredients() {
            NonNullList<Ingredient> list = NonNullList.create();
            for (Item item : required) list.add(Ingredient.fromItem(item));
            return list;
        }
    }

    private static final class SharedPoolStorage extends SnapshotParticipant<Integer>
            implements TransactionalItemStorage {

        final Item blockItem;
        int realUnits, currentUnits;

        SharedPoolStorage(Item blockItem, int units) {
            this.blockItem = blockItem;
            this.realUnits = units;
            this.currentUnits = units;
        }

        @Override public int getSlots() { return 2; }

        @NotNull @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? new ItemStack(blockItem, currentUnits / 9) : new ItemStack(Items.IRON_INGOT, currentUnits);
        }

        @NotNull @Override
        public ItemStack extract(int slot, int amount, @NotNull TransactionContext tx) {
            Transaction.validateActive(tx);
            int rate = slot == 0 ? 9 : 1;
            int take = Math.min(amount, currentUnits / rate);
            if (take <= 0) return ItemStack.EMPTY;
            updateSnapshots(tx);
            currentUnits -= take * rate;
            return new ItemStack(slot == 0 ? blockItem : Items.IRON_INGOT, take);
        }

        @NotNull @Override public ItemStack insert(int s, @NotNull ItemStack st, @NotNull TransactionContext tx) {
            Transaction.validateActive(tx);
            return st.copy();
        }

        @NotNull @Override protected Integer createSnapshot() { return currentUnits; }
        @Override protected void readSnapshot(@NotNull Integer snapshot) { currentUnits = snapshot; }
        @Override protected void onFinalCommit() { realUnits = currentUnits; }
    }

    private static final class NonInsertableShortExtractHandler implements IItemHandler {

        int count = 2;
        boolean tookOne;

        @Override public int getSlots() { return 1; }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return new ItemStack(Items.DIAMOND, count); }
        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        @Override public int getSlotLimit(int slot) { return 64; }

        @NotNull @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (simulate) return new ItemStack(Items.DIAMOND, Math.min(amount, count));
            if (tookOne || count <= 0) return ItemStack.EMPTY;
            tookOne = true;
            count--;
            return new ItemStack(Items.DIAMOND, 1);
        }
    }
}
