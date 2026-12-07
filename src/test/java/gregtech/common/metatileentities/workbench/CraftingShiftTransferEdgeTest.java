package gregtech.common.metatileentities.workbench;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.common.mui.widget.workbench.CraftingInputSlot;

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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingShiftTransferEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void chainStepRestoresEmptyResultAndRejectsNullRecipeMissingSlotAndOverflow() {
        Item filledCell = new Item().setMaxStackSize(64);
        Item emptyCell = new Item().setMaxStackSize(64);
        IRecipe subRecipe = stubSlotRecipe(0, filledCell, new ItemStack(Items.CLAY_BALL),
                NonNullList.from(ItemStack.EMPTY, new ItemStack(emptyCell)));

        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(filledCell, 1));
        ItemStackHandler emptySavedGrid = new ItemStackHandler(9);
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, inv, emptySavedGrid);

        IItemHandlerModifiable stepGrid = new ItemStackHandler(9);
        stepGrid.setStackInSlot(0, new ItemStack(filledCell, 1));
        MemorizedRecipe mem = MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(stepGrid), new ItemStack(Items.CLAY_BALL));

        assertTrue(logic.executeChainStep(new ChainStep(mem, subRecipe, 1)));
        assertTrue(logic.getCraftingResultInventory().getStackInSlot(0).isEmpty());
        assertNull(logic.getCachedRecipe());

        assertFalse(logic.executeChainStep(new ChainStep(mem, null, 1)));
        inv.setStackInSlot(0, new ItemStack(filledCell, 2));
        inv.setStackInSlot(1, new ItemStack(Items.CLAY_BALL, 1));
        assertFalse(logic.executeChainStep(new ChainStep(mem, subRecipe, 1)));

        ItemStackHandler missingInv = new ItemStackHandler(1);
        CraftingRecipeLogic slotLogic = new CraftingRecipeLogic(null, missingInv, emptySavedGrid);
        CraftingInputSlot.create(slotLogic, emptySavedGrid, 0);
        assertFalse(slotLogic.executeChainStep(new ChainStep(mem, subRecipe, 1)));
    }

    @Test
    void performRecipeEntrypointsChosenSlotsInitAndMultiRemainingOverflowBehaveCleanly() {
        IRecipe slotOneRecipe = stubSlotRecipe(1, Items.IRON_INGOT, new ItemStack(Items.GOLD_INGOT),
                NonNullList.from(ItemStack.EMPTY,
                        new ItemStack(Items.BUCKET), ItemStack.EMPTY, new ItemStack(Items.GLASS_BOTTLE),
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.STICK)));

        ItemStackHandler restricted = new ItemStackHandler(2) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slot == 0 ? stack.getItem() == Items.FLINT : true;
            }
        };
        restricted.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        ItemStackHandler matrix = new ItemStackHandler(9);
        matrix.setStackInSlot(1, new ItemStack(Items.IRON_INGOT));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, restricted, matrix) {
            @Override public IRecipe getCachedRecipe() { return slotOneRecipe; }
            @Override public boolean isRecipeValid() { return true; }
        };

        ItemStackHandler overflow = new ItemStackHandler(1);
        assertEquals(Items.GOLD_INGOT, logic.consumeRecipeItemsWithAcceptance(null, null, overflow).getItem());
        assertEquals(Items.BUCKET, overflow.getStackInSlot(0).getItem());

        IRecipe simple = stubSlotRecipe(1, Items.IRON_INGOT, new ItemStack(Items.COAL),
                NonNullList.withSize(9, ItemStack.EMPTY));
        CraftingRecipeLogic simpleLogic = new CraftingRecipeLogic(null, restricted, matrix) {
            @Override public IRecipe getCachedRecipe() { return simple; }
            @Override public boolean isRecipeValid() { return true; }
        };
        assertTrue(simpleLogic.performRecipe());
        assertEquals(Items.COAL, simpleLogic.performRecipeWithResult(r -> !r.isEmpty()).getItem());
        assertTrue(simpleLogic.consumeRecipeItems());

        TransactionalItemStorage storage = TransactionalItemStorage.of(overflow);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, CraftingRecipeLogic.insertIntoStorage(
                    storage, tx, 1, new ItemStack(Items.STICK)).getCount());
            overflow.setStackInSlot(0, ItemStack.EMPTY);
        }
        TransactionalItemStorage freeSt = TransactionalItemStorage.of(new ItemStackHandler(1));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(CraftingRecipeLogic.insertIntoStorage(freeSt, tx, 0, new ItemStack(Items.STICK)).isEmpty());
        }
    }

    @Test
    void shiftTransferCoversPartialMergeZeroLimitRejectedInsertAnd64RoundSwordCaps() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        IRecipe fourNuggets = stubSlotRecipe(0, Items.IRON_INGOT, new ItemStack(Items.IRON_NUGGET, 4),
                NonNullList.withSize(9, ItemStack.EMPTY));

        ItemStackHandler dest = new ItemStackHandler(4) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return slot != 0; }
        };
        dest.setStackInSlot(1, new ItemStack(Items.COAL, 10));
        dest.setStackInSlot(2, new ItemStack(Items.IRON_NUGGET, 64));
        dest.setStackInSlot(3, new ItemStack(Items.IRON_NUGGET, 62));

        List<ShiftTransferSlot> slots = new ArrayList<>(ShiftTransferSlot.fromHandler(dest));
        slots.add(0, new ShiftTransferSlot(new ItemStackHandler(1), 0, 0, s -> true, s -> {}));
        ItemStackHandler extraEmpty = new ItemStackHandler(1);
        slots.add(new ShiftTransferSlot(extraEmpty, 0, 64, s -> true, s -> extraEmpty.setStackInSlot(0, s)));

        CraftingRecipeLogic logic = createLogic(source, fourNuggets, Items.IRON_INGOT);
        assertEquals(4, logic.performShiftCraftStep(slots, null, null).getCount());
        assertEquals(64, dest.getStackInSlot(3).getCount());
        assertEquals(2, extraEmpty.getStackInSlot(0).getCount());

        ItemStackHandler rejecting = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        };
        try (Transaction tx = Transaction.openOuter()) {
            assertFalse(logic.canAcceptShiftCraft(TransactionalItemStorage.of(source), tx,
                    ShiftTransferSlot.fromHandler(rejecting), null,
                    new ItemStack(Items.STICK), Collections.emptyList()));
        }

        assertFalse(CraftingRecipeLogic.transferToShiftSlots(
                Collections.singletonList(new ShiftTransferSlot(new ItemStackHandler(1), 0, 0, s -> true, s -> {})),
                new ItemStack(Items.STICK)));

        IRecipe oneNugget = stubSlotRecipe(0, Items.IRON_INGOT, new ItemStack(Items.IRON_NUGGET, 1),
                NonNullList.withSize(9, ItemStack.EMPTY));
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        ItemStackHandler stack64Dest = new ItemStackHandler(2);
        assertEquals(64, createLogic(source, oneNugget, Items.IRON_INGOT)
                .performShiftCraftBatch(ShiftTransferSlot.fromHandler(stack64Dest), null, null, null));

        IRecipe oneSword = stubSlotRecipe(0, Items.IRON_INGOT, new ItemStack(Items.IRON_SWORD, 1),
                NonNullList.withSize(9, ItemStack.EMPTY));
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        assertEquals(1, createLogic(source, oneSword, Items.IRON_INGOT)
                .performShiftCraftBatch(ShiftTransferSlot.fromHandler(new ItemStackHandler(4)), null, null, null));
    }

    private static CraftingRecipeLogic createLogic(IItemHandlerModifiable inv, IRecipe recipe, Item in) {
        ItemStackHandler m = new ItemStackHandler(9);
        m.setStackInSlot(0, new ItemStack(in));
        return new CraftingRecipeLogic(null, inv, m) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
            @Override public boolean isRecipeValid() { return true; }
        };
    }

    private static IRecipe stubSlotRecipe(int slot, Item input, ItemStack out, NonNullList<ItemStack> rem) {
        IRecipe r = Mockito.mock(IRecipe.class);
        Mockito.when(r.matches(Mockito.any(), Mockito.any())).thenAnswer(a ->
                ((InventoryCrafting) a.getArgument(0)).getStackInSlot(slot).getItem() == input);
        Mockito.when(r.getCraftingResult(Mockito.any())).thenAnswer(a -> out.copy());
        Mockito.when(r.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY, Ingredient.fromItem(input)));
        Mockito.when(r.getRemainingItems(Mockito.any())).thenAnswer(a -> {
            NonNullList<ItemStack> copy = NonNullList.withSize(rem.size(), ItemStack.EMPTY);
            for (int i = 0; i < rem.size(); i++) if (!rem.get(i).isEmpty()) copy.set(i, rem.get(i).copy());
            return copy;
        });
        return r;
    }
}
