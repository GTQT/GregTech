package gregtech.common.metatileentities.storage;

import gregtech.api.recipes.ingredients.GTRecipeInput;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LockedSafeUnlockEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void insertionAllowanceHandlesEmptyCandidateUnmatchedAndPartial() {
        GTRecipeInput ironReq = req(Items.IRON_INGOT, 5);
        GTRecipeInput goldReq = req(Items.GOLD_INGOT, 2);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        GTRecipeInput[] reqs = { ironReq, goldReq };

        assertEquals(0, LockedSafeUnlock.insertionAllowance(reqs, inv, ItemStack.EMPTY));
        assertEquals(0, LockedSafeUnlock.insertionAllowance(reqs, inv, new ItemStack(Items.DIAMOND, 1)));
        assertEquals(3, LockedSafeUnlock.insertionAllowance(reqs, inv, new ItemStack(Items.IRON_INGOT, 1)));
        assertEquals(2, LockedSafeUnlock.insertionAllowance(reqs, inv, new ItemStack(Items.GOLD_INGOT, 1)));
        assertEquals(0, LockedSafeUnlock.insertionAllowance(new GTRecipeInput[0], inv, new ItemStack(Items.IRON_INGOT, 1)));
    }

    @Test
    void exactZeroRemainingStopsEarlyAndSatisfiesHasRequiredItems() {
        GTRecipeInput ironReq = req(Items.IRON_INGOT, 4);
        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        inv.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 2));
        inv.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 1));
        GTRecipeInput[] reqs = { ironReq };

        assertEquals(0, LockedSafeUnlock.insertionAllowance(reqs, inv, new ItemStack(Items.IRON_INGOT, 1)));
        assertTrue(LockedSafeUnlock.hasRequiredItems(reqs, inv));
        assertTrue(LockedSafeUnlock.hasRequiredItems(new GTRecipeInput[0], inv));

        inv.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 1));
        inv.setStackInSlot(2, ItemStack.EMPTY);
        assertEquals(1, LockedSafeUnlock.insertionAllowance(reqs, inv, new ItemStack(Items.IRON_INGOT, 1)));
        assertFalse(LockedSafeUnlock.hasRequiredItems(reqs, inv));
    }

    private static GTRecipeInput req(net.minecraft.item.Item item, int amount) {
        GTRecipeInput input = mock(GTRecipeInput.class);
        when(input.getAmount()).thenReturn(amount);
        when(input.acceptsStack(any(ItemStack.class))).thenAnswer(inv -> {
            ItemStack s = inv.getArgument(0);
            return !s.isEmpty() && s.getItem() == item;
        });
        return input;
    }
}
