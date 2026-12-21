package gregtech.integration.baubles;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaublesInventoryHelperTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void slotRoutingRejectsNegativeAndOutOfRangeIndices() {
        assertEquals(43, BaublesInventoryHelper.totalSize(7, 36));
        assertEquals(10, BaublesInventoryHelper.totalSize(-2, 10));
        assertEquals(7, BaublesInventoryHelper.totalSize(7, -5));

        assertFalse(BaublesInventoryHelper.isBaubleSlot(-1, 7));
        assertTrue(BaublesInventoryHelper.isBaubleSlot(0, 7));
        assertTrue(BaublesInventoryHelper.isBaubleSlot(6, 7));
        assertFalse(BaublesInventoryHelper.isBaubleSlot(7, 7));

        assertEquals(-1, BaublesInventoryHelper.toPlayerSlot(-1, 7, 36));
        assertEquals(-1, BaublesInventoryHelper.toPlayerSlot(6, 7, 36));
        assertEquals(0, BaublesInventoryHelper.toPlayerSlot(7, 7, 36));
        assertEquals(35, BaublesInventoryHelper.toPlayerSlot(42, 7, 36));
        assertEquals(-1, BaublesInventoryHelper.toPlayerSlot(43, 7, 36));
    }

    @Test
    void inventoryEmptyChecksPlayerAndAllBaubleSlots() {
        ItemStack stick = new ItemStack(Items.STICK);

        assertFalse(BaublesInventoryHelper.isInventoryEmpty(3, i -> ItemStack.EMPTY, false));
        assertTrue(BaublesInventoryHelper.isInventoryEmpty(3, i -> i == 1 ? null : ItemStack.EMPTY, true));
        assertFalse(BaublesInventoryHelper.isInventoryEmpty(3, i -> i == 2 ? stick : ItemStack.EMPTY, true));
        assertTrue(BaublesInventoryHelper.isInventoryEmpty(0, i -> stick, true));
    }

    @Test
    void wornTickGuardRejectsNullEmptyAndZeroCountStacks() {
        ItemStack valid = new ItemStack(Items.STICK, 1);
        ItemStack zeroCount = new ItemStack(Items.STICK, 0);
        Object wearer = new Object();

        assertTrue(BaublesInventoryHelper.shouldTickWornStack(valid, wearer));
        assertFalse(BaublesInventoryHelper.shouldTickWornStack(null, wearer));
        assertFalse(BaublesInventoryHelper.shouldTickWornStack(ItemStack.EMPTY, wearer));
        assertFalse(BaublesInventoryHelper.shouldTickWornStack(zeroCount, wearer));
        assertFalse(BaublesInventoryHelper.shouldTickWornStack(valid, null));
    }

    @Property
    void everyValidCombinedSlotMapsToExactlyOnePartition(@ForAll @IntRange(min = 0, max = 16) int baubles,
                                                         @ForAll @IntRange(min = 0, max = 40) int player) {
        int total = BaublesInventoryHelper.totalSize(baubles, player);
        for (int idx = 0; idx < total; idx++) {
            boolean inBaubles = BaublesInventoryHelper.isBaubleSlot(idx, baubles);
            int playerSlot = BaublesInventoryHelper.toPlayerSlot(idx, baubles, player);
            assertEquals(inBaubles, playerSlot == -1);
        }
    }
}
