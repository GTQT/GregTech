package gregtech.common.metatileentities.storage;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LockedSafeUnlockTest {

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
    void safeCountsOnlyAcceptedComponentsAndCapsInsertionAcrossSlots() {
        var circuits = new GTRecipeItemInput(new ItemStack(Items.REDSTONE), 3);
        var pump = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT), 1);
        GTRecipeInput[] requirements = { circuits, pump };
        var inventory = new ItemStackHandler(3);
        ItemStack circuit = new ItemStack(Items.REDSTONE);
        inventory.setStackInSlot(0, new ItemStack(Items.CLAY_BALL, 64));
        inventory.setStackInSlot(1, new ItemStack(Items.REDSTONE, 2));
        inventory.setStackInSlot(2, new ItemStack(Items.IRON_INGOT));
        assertFalse(LockedSafeUnlock.hasRequiredItems(requirements, inventory));
        assertEquals(1, LockedSafeUnlock.insertionAllowance(requirements, inventory, circuit));
        assertEquals(0, LockedSafeUnlock.insertionAllowance(requirements, inventory, new ItemStack(Items.CLAY_BALL)));
        assertEquals(0, LockedSafeUnlock.insertionAllowance(requirements, inventory, ItemStack.EMPTY));
        inventory.setStackInSlot(0, circuit);
        assertTrue(LockedSafeUnlock.hasRequiredItems(requirements, inventory));
        assertEquals(0, LockedSafeUnlock.insertionAllowance(requirements, inventory, circuit));
    }
}
