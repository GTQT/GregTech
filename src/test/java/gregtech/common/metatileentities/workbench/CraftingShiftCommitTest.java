package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.modules.IModuleManager;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.common.mui.widget.workbench.InventoryViewHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingShiftCommitTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() { previousModuleManager = RecipeUnitTestFixtures.initHeadless(); }

    @AfterAll
    static void restore() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void refusingRealDestinationRollsBackIngredientsInsteadOfDroppingOutput() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        var target = new ItemStackHandler(1) {
            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return simulate ? super.insertItem(slot, stack, true) : stack;
            }
        };
        var logic = ironRecipe(source);
        assertTrue(logic.performShiftCraftStep(CraftingRecipeLogic.ShiftTransferSlot.fromHandler(target),
                target, null).isEmpty());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertSame(Items.IRON_INGOT, source.getStackInSlot(0).getItem());
        assertTrue(target.getStackInSlot(0).isEmpty());
    }

    @Test
    void consumesIngredientAndPlacesProductInTheSameVacatedSlot() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var logic = ironRecipe(source);
        var slots = CraftingRecipeLogic.ShiftTransferSlot.fromHandler(source);
        ItemStack result = logic.performShiftCraftStep(slots, null, null);
        assertSame(Items.IRON_NUGGET, result.getItem());
        assertEquals(9, result.getCount());
        assertSame(Items.IRON_NUGGET, source.getStackInSlot(0).getItem());
        assertEquals(9, source.getStackInSlot(0).getCount());
    }

    @Test
    void buildShiftTransferSlotsSkipsDisabledAndPhantomAndHonorsCustomPerItemSlotLimit() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        var dest = new ItemStackHandler(4);
        ModularSlot disabled = new ModularSlot(dest, 0) { @Override public boolean isEnabled() { return false; } };
        ModularSlot phantom = new ModularSlot(dest, 1) { @Override public boolean isPhantom() { return true; } };
        ModularSlot cappedTwelve = new ModularSlot(dest, 2) {
            @Override public int getItemStackLimit(@NotNull ItemStack stack) { return 12; }
        };
        ModularSlot spillover = new ModularSlot(dest, 3);
        List<CraftingRecipeLogic.ShiftTransferSlot> targets = CraftingOutputSlot.buildShiftTransferSlots(
                Arrays.asList(disabled, phantom, cappedTwelve, spillover), null);
        assertEquals(2, targets.size());
        var logic = ironRecipe(source);
        assertEquals(9, logic.performShiftCraftStep(targets, null, null).getCount());
        assertEquals(9, logic.performShiftCraftStep(targets, null, null).getCount());
        assertTrue(dest.getStackInSlot(0).isEmpty());
        assertTrue(dest.getStackInSlot(1).isEmpty());
        assertEquals(12, dest.getStackInSlot(2).getCount());
        assertEquals(6, dest.getStackInSlot(3).getCount());
    }

    @Test
    void shiftCraftMergesPastSixtyFourIntoOversizedConnectedStorageSlot() {
        var internal = new ItemStackHandler(1);
        internal.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var barrel = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return 2_000; }
            @Override protected int getStackLimit(int slot, @NotNull ItemStack stack) { return 2_000; }
        };
        barrel.setStackInSlot(0, new ItemStack(Items.IRON_NUGGET, 64));
        var connected = new ItemHandlerList(Collections.singletonList(barrel));
        var combined = new ItemHandlerList(Arrays.asList(internal, connected));
        var view = new InventoryViewHandler(() -> connected, 1, 1);
        List<CraftingRecipeLogic.ShiftTransferSlot> targets = CraftingOutputSlot.buildShiftTransferSlots(
                Collections.singletonList(new ModularSlot(view, 0)), connected);

        ItemStack crafted = ironRecipe(combined).performShiftCraftStep(targets, null, null);
        assertEquals(9, crafted.getCount());
        assertTrue(internal.getStackInSlot(0).isEmpty());
        assertEquals(73, barrel.getStackInSlot(0).getCount());
    }

    @Test
    void vacatedConnectedSlotAcceptsDifferentOutputThroughInventoryViewShiftTarget() {
        var connected = new ItemHandlerList(Collections.singletonList(new ItemStackHandler(1)));
        connected.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var view = new InventoryViewHandler(() -> connected, 1, 1);
        ModularSlot viewSlot = new ModularSlot(view, 0) {
            @Override public boolean isItemValid(@NotNull ItemStack stack) {
                return view.getStackInSlot(0).isEmpty() && super.isItemValid(stack);
            }
        };
        List<CraftingRecipeLogic.ShiftTransferSlot> targets = CraftingOutputSlot.buildShiftTransferSlots(
                Collections.singletonList(viewSlot), connected);
        ItemStack crafted = ironRecipe(connected).performShiftCraftStep(targets, null, null);
        assertSame(Items.IRON_NUGGET, crafted.getItem());
        assertEquals(9, connected.getStackInSlot(0).getCount());
        assertSame(Items.IRON_NUGGET, connected.getStackInSlot(0).getItem());
    }

    @Test
    void plainModularSlotAvoidsDestructiveSetStackProbeAndPrechecksFinalShiftSpace() {
        var backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        IItemHandler nonModifiable = new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @Override public @NotNull ItemStack getStackInSlot(int slot) { return backing.getStackInSlot(slot); }
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return backing.insertItem(s, st, sim); }
            @Override public @NotNull ItemStack extractItem(int s, int a, boolean sim) { return backing.extractItem(s, a, sim); }
            @Override public int getSlotLimit(int slot) { return 64; }
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return true; }
        };
        var destList = new ItemHandlerList(Collections.singletonList(nonModifiable));
        var targets = CraftingOutputSlot.buildShiftTransferSlots(
                Collections.singletonList(new ModularSlot(destList, 0)), null);
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var logic = ironRecipe(source);
        assertFalse(logic.canAcceptFinalShiftOutput(targets, null, new ItemStack(Items.IRON_NUGGET, 9)));
        backing.setStackInSlot(0, ItemStack.EMPTY);
        assertTrue(logic.canAcceptFinalShiftOutput(targets, null, new ItemStack(Items.IRON_NUGGET, 9)));
        assertEquals(9, logic.performShiftCraftStep(targets, null, null).getCount());
        assertEquals(9, backing.getStackInSlot(0).getCount());
    }

    @Test
    void countItemInInventoryRefreshesDirtySnapshotAndRejectsReplacedSlotItem() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var logic = ironRecipe(source);
        logic.refreshStackMap();
        assertEquals(1, logic.countItemInInventory(new ItemStack(Items.IRON_INGOT)));
        var slots = CraftingRecipeLogic.ShiftTransferSlot.fromHandler(source);
        assertEquals(9, logic.performShiftCraftStep(slots, null, null).getCount());
        assertEquals(0, logic.countItemInInventory(new ItemStack(Items.IRON_INGOT)));
        assertEquals(9, logic.countItemInInventory(new ItemStack(Items.IRON_NUGGET)));
    }

    @Test
    void canAcceptFinalShiftOutputVacatesDirectConsumableWhenLastCopyIsConsumed() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        var slots = CraftingRecipeLogic.ShiftTransferSlot.fromHandler(source);
        var logic = ironRecipe(source);
        assertFalse(logic.canAcceptFinalShiftOutput(slots, null, new ItemStack(Items.IRON_NUGGET, 9)));
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        assertTrue(logic.canAcceptFinalShiftOutput(slots, null, new ItemStack(Items.IRON_NUGGET, 9)));
        assertSame(Items.IRON_INGOT, source.getStackInSlot(0).getItem());
        assertEquals(1, source.getStackInSlot(0).getCount());
    }

    private static CraftingRecipeLogic ironRecipe(IItemHandlerModifiable source) {
        var recipe = new ShapelessRecipes("", new ItemStack(Items.IRON_NUGGET, 9),
                NonNullList.from(Ingredient.EMPTY, Ingredient.fromItem(Items.IRON_INGOT)));
        var grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        return new CraftingRecipeLogic(null, source, grid) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
            @Override public boolean isRecipeValid() { return true; }
        };
    }
}
