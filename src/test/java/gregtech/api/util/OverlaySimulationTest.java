package gregtech.api.util;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlaySimulationTest {

    private static IModuleManager previous;

    @BeforeAll
    static void init() {
        previous = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previous);
    }

    @Test
    void mergeBeforeUsingEmptySlotAndResetWithoutTouchingRealInventory() {
        ItemStackHandler real = new ItemStackHandler(2);
        real.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 63));
        OverlayedItemHandler overlay = new OverlayedItemHandler(real);
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        assertEquals(0, overlay.insertStackedItemStack(iron, 1));
        assertEquals(0, overlay.insertStackedItemStack(new ItemStack(Items.GOLD_INGOT), 64));
        assertEquals(1, overlay.insertStackedItemStack(iron, 1));
        overlay.reset();
        assertEquals(1, overlay.insertStackedItemStack(iron, 66));
        assertEquals(63, real.getStackInSlot(1).getCount());
        assertTrue(real.getStackInSlot(0).isEmpty());
        assertEquals(1, iron.getCount());
    }

    @Test
    void respectSlotFiltersAndItemStackLimits() {
        ItemStackHandler real = new ItemStackHandler(2) {

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 1;
            }
        };
        OverlayedItemHandler overlay = new OverlayedItemHandler(real);
        ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
        assertEquals(1, overlay.insertStackedItemStack(tool, 2));
        assertEquals(1, overlay.insertStackedItemStack(tool, 1));
        assertEquals(2, overlay.getSlots());
    }

    @Test
    void aMatchingFluidInADrainOnlyTankDoesNotCreateOutputCapacity() {
        FluidStack fluid = new FluidStack(RecipeUnitTestFixtures.testFluid("overlay_fill"), 250);
        FluidTank tank = new FluidTank(fluid.copy(), 1000);
        tank.setCanFill(false);
        OverlayedFluidHandler overlay = new OverlayedFluidHandler(new FluidTankList(false, tank));
        assertEquals(0, overlay.insertFluid(fluid, 500));
        tank.setCanFill(true);
        overlay.reset();
        assertEquals(750, overlay.insertFluid(fluid, 1000));
        assertEquals(0, overlay.insertFluid(fluid, 1));
        assertEquals(250, fluid.amount);
        assertEquals(250, tank.getFluidAmount());
    }

    @Test
    void respectsLargeSlotOversizedLimitWhileHonoringNonStackablesAndStandardSlots() {
        LargeSlotItemStackHandler hugeBus = new LargeSlotItemStackHandler(null, 1, null, false, () -> 256);
        hugeBus.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        OverlayedItemHandler hugeOverlay = new OverlayedItemHandler(hugeBus);
        assertEquals(0, hugeOverlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 192));
        assertEquals(1, hugeOverlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 1));
        hugeOverlay.reset();
        assertEquals(0, hugeOverlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 64));

        LargeSlotItemStackHandler emptyHuge = new LargeSlotItemStackHandler(null, 1, null, false, () -> 256);
        OverlayedItemHandler nonStackableOverlay = new OverlayedItemHandler(emptyHuge);
        assertEquals(1, nonStackableOverlay.insertStackedItemStack(new ItemStack(Items.IRON_PICKAXE), 2));

        ItemStackHandler capped64Slot = new ItemStackHandler(1) {
            @Override
            public int getSlotLimit(int slot) {
                return 256;
            }
        };
        OverlayedItemHandler stdOverlay = new OverlayedItemHandler(capped64Slot);
        assertEquals(36, stdOverlay.insertStackedItemStack(new ItemStack(Items.IRON_INGOT), 100));
    }
}
