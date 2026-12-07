package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;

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

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingShiftBatchSpaceTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void shiftCraftNeverAllowsReturnedContainerToStealLastEmptyPlayerSlot() {
        Item filledCell = new Item().setMaxStackSize(64);
        Item emptyCell = new Item().setMaxStackSize(64);
        IRecipe recipe = stubRecipe(filledCell, new ItemStack(Items.CLAY_BALL, 1), new ItemStack(emptyCell, 1));

        ItemStackHandler connected = new ItemStackHandler(2);
        connected.setStackInSlot(0, new ItemStack(filledCell, 16));
        connected.setStackInSlot(1, new ItemStack(Items.FLINT, 64));

        ItemStackHandler playerInv = new ItemStackHandler(2);
        playerInv.setStackInSlot(0, new ItemStack(Items.QUARTZ, 64));
        playerInv.setStackInSlot(1, ItemStack.EMPTY);

        List<ShiftTransferSlot> shiftSlots = new ArrayList<>();
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(connected));
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(playerInv));
        CraftingRecipeLogic logic = createValidLogic(connected, recipe, filledCell);

        assertEquals(0, logic.performShiftCraftBatch(shiftSlots, playerInv, null, null));
        assertEquals(16, connected.getStackInSlot(0).getCount());
        assertTrue(playerInv.getStackInSlot(1).isEmpty());

        playerInv.setStackInSlot(0, new ItemStack(emptyCell, 5));
        AtomicInteger craftedRounds = new AtomicInteger();
        assertEquals(16, logic.performShiftCraftBatch(
                shiftSlots, playerInv, () -> true, s -> craftedRounds.incrementAndGet()));
        assertEquals(16, craftedRounds.get());
        assertEquals(Items.CLAY_BALL, playerInv.getStackInSlot(1).getItem());
        assertEquals(16, playerInv.getStackInSlot(1).getCount());
        // Rounds 1-15 overflow the empty cell to the player stack; round 16 vacates connected slot 0 and refills it.
        assertEquals(20, playerInv.getStackInSlot(0).getCount());
        assertEquals(emptyCell, connected.getStackInSlot(0).getItem());
    }

    @Test
    void shiftCraftHandlesSingleContainerVacatingConnectedSlotAndUnstackableOverflowCap() {
        Item filledCell = new Item().setMaxStackSize(64);
        Item unstackableReturn = new Item().setMaxStackSize(1);
        IRecipe recipe = stubRecipe(filledCell, new ItemStack(Items.GOLD_NUGGET, 1),
                new ItemStack(unstackableReturn, 1));

        ItemStackHandler connected = new ItemStackHandler(1);
        connected.setStackInSlot(0, new ItemStack(filledCell, 1));
        ItemStackHandler playerOneEmpty = new ItemStackHandler(2);
        playerOneEmpty.setStackInSlot(0, new ItemStack(Items.FLINT, 64));

        List<ShiftTransferSlot> shiftSlots = new ArrayList<>();
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(connected));
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(playerOneEmpty));
        CraftingRecipeLogic logicVacated = createValidLogic(connected, recipe, filledCell);

        assertEquals(1, logicVacated.performShiftCraftBatch(shiftSlots, playerOneEmpty, null, null));
        assertEquals(unstackableReturn, connected.getStackInSlot(0).getItem());
        assertEquals(Items.GOLD_NUGGET, playerOneEmpty.getStackInSlot(1).getItem());

        ItemStackHandler fullConnected = new ItemStackHandler(1);
        fullConnected.setStackInSlot(0, new ItemStack(filledCell, 10));
        ItemStackHandler playerTwoEmpty = new ItemStackHandler(2);
        List<ShiftTransferSlot> twoEmptyTargets = new ArrayList<>();
        twoEmptyTargets.addAll(ShiftTransferSlot.fromHandler(fullConnected));
        twoEmptyTargets.addAll(ShiftTransferSlot.fromHandler(playerTwoEmpty));
        CraftingRecipeLogic logicTwo = createValidLogic(fullConnected, recipe, filledCell);

        assertEquals(1, logicTwo.performShiftCraftBatch(twoEmptyTargets, playerTwoEmpty, null, null));
        assertEquals(9, fullConnected.getStackInSlot(0).getCount());
        assertEquals(Items.GOLD_NUGGET, playerTwoEmpty.getStackInSlot(0).getItem());
        assertEquals(unstackableReturn, playerTwoEmpty.getStackInSlot(1).getItem());
    }

    @Test
    void shiftCraftResolvesNestedWorkbenchHandlersAndRejectsSharedSlotCollision() {
        Item filledCell = new Item().setMaxStackSize(64);
        Item emptyCell = new Item().setMaxStackSize(64);
        IRecipe recipe = stubRecipe(filledCell, new ItemStack(Items.IRON_INGOT, 1), new ItemStack(emptyCell, 1));

        ItemStackHandler internal = new ItemStackHandler(1);
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(filledCell, 2));
        ItemHandlerList nestedConnected = new ItemHandlerList(Collections.singletonList(chest));
        ItemHandlerList available = new ItemHandlerList(Arrays.asList(internal, nestedConnected));

        assertEquals(0, CraftingRecipeLogic.resolveHandlerOffset(available, available));
        assertEquals(0, CraftingRecipeLogic.resolveHandlerOffset(available, internal));
        assertEquals(1, CraftingRecipeLogic.resolveHandlerOffset(available, chest));
        assertEquals(-1, CraftingRecipeLogic.resolveHandlerOffset(available, new ItemStackHandler(1)));

        ItemStackHandler fullPlayer = new ItemStackHandler(1);
        fullPlayer.setStackInSlot(0, new ItemStack(Items.FLINT, 64));
        List<ShiftTransferSlot> shiftSlots = new ArrayList<>();
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(internal));
        shiftSlots.addAll(ShiftTransferSlot.fromHandler(fullPlayer));

        CraftingRecipeLogic logic = createValidLogic(available, recipe, filledCell);
        assertEquals(0, logic.performShiftCraftBatch(shiftSlots, fullPlayer, null, null));
        assertEquals(2, chest.getStackInSlot(0).getCount());
        assertTrue(internal.getStackInSlot(0).isEmpty());
    }

    @Test
    void shiftBatchEnforcesMaxStackCapBeforeNextRoundHookAndExternalSlotFilters() {
        IRecipe threeOut = stubRecipe(Items.IRON_INGOT, new ItemStack(Items.IRON_NUGGET, 3), ItemStack.EMPTY);
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        ItemStackHandler externalDest = new ItemStackHandler(2);

        List<ShiftTransferSlot> filteredSlots = new ArrayList<>();
        filteredSlots.add(new ShiftTransferSlot(externalDest, 0, 64, s -> false,
                s -> externalDest.setStackInSlot(0, s)));
        filteredSlots.add(new ShiftTransferSlot(externalDest, 1, 64, s -> true,
                s -> externalDest.setStackInSlot(1, s)));

        CraftingRecipeLogic logic = createValidLogic(source, threeOut, Items.IRON_INGOT);
        assertEquals(63, logic.performShiftCraftBatch(filteredSlots, null, null, null));
        assertEquals(63, externalDest.getStackInSlot(1).getCount());

        externalDest.setStackInSlot(1, ItemStack.EMPTY);
        assertEquals(3, logic.performShiftCraftBatch(filteredSlots, null, () -> false, null));
        assertTrue(CraftingRecipeLogic.transferToShiftSlots(filteredSlots, ItemStack.EMPTY));

        ItemStackHandler invalidLogicInv = new ItemStackHandler(1);
        CraftingRecipeLogic invalidLogic = new CraftingRecipeLogic(null, invalidLogicInv, new ItemStackHandler(9));
        assertTrue(invalidLogic.performShiftCraftStep(filteredSlots, null, null).isEmpty());

        IRecipe withOverflow = stubRecipe(Items.IRON_INGOT, new ItemStack(Items.STICK), new ItemStack(Items.BUCKET));
        ItemStackHandler fullSource = new ItemStackHandler(1);
        fullSource.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        CraftingRecipeLogic noPlayerOverflowLogic = createValidLogic(fullSource, withOverflow, Items.IRON_INGOT);
        assertEquals(0, noPlayerOverflowLogic.performShiftCraftBatch(filteredSlots, null, null, null));
    }

    private static CraftingRecipeLogic createValidLogic(IItemHandlerModifiable handlers, IRecipe recipe, Item input) {
        ItemStackHandler matrix = new ItemStackHandler(9);
        matrix.setStackInSlot(0, new ItemStack(input, 1));
        return new CraftingRecipeLogic(null, handlers, matrix) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
            @Override public boolean isRecipeValid() { return true; }
        };
    }

    private static IRecipe stubRecipe(Item input, ItemStack output, ItemStack remaining) {
        IRecipe r = Mockito.mock(IRecipe.class);
        Mockito.when(r.matches(Mockito.any(), Mockito.any())).thenAnswer(a -> {
            InventoryCrafting inv = a.getArgument(0);
            return inv.getStackInSlot(0).getItem() == input;
        });
        Mockito.when(r.getCraftingResult(Mockito.any())).thenAnswer(a -> output.copy());
        Mockito.when(r.getIngredients()).thenReturn(
                NonNullList.from(Ingredient.EMPTY, Ingredient.fromItem(input)));
        Mockito.when(r.getRemainingItems(Mockito.any())).thenAnswer(a -> {
            NonNullList<ItemStack> rem = NonNullList.withSize(9, ItemStack.EMPTY);
            if (!remaining.isEmpty()) rem.set(0, remaining.copy());
            return rem;
        });
        return r;
    }
}
