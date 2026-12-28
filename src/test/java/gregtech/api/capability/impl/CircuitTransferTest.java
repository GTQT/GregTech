package gregtech.api.capability.impl;

import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CircuitTransferTest {

    @Test
    void distinctKeysCannotBothReserveTheOnlySlot() {
        ItemStackHandler items = new ItemStackHandler(1);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT, 3);
        FluidTank tank = new FluidTank(500);
        assertNull(CircuitTransfer.plan(items, new FluidTankList(false, tank), asList(iron, gold),
                singletonList(new FluidStack(FluidRegistry.WATER, 400))));
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertNull(tank.getFluid());
        assertEquals(2, iron.getCount());
        assertEquals(3, gold.getCount());
    }

    @Test
    void largeSlotsCombineRepeatedInputsWithoutChangingTheSource() {
        LargeSlotItemStackHandler items = new LargeSlotItemStackHandler(null, 1, null, false, () -> 1000);
        ItemStack source = new ItemStack(Items.IRON_INGOT, 500);
        FluidTankList tanks = new FluidTankList(false);
        assertNull(CircuitTransfer.plan(items, tanks, asList(source, source, source), emptyList()));
        CircuitTransfer plan = CircuitTransfer.plan(items, tanks, asList(source, source), emptyList());
        assertNotNull(plan);
        assertTrue(items.getStackInSlot(0).isEmpty());
        source.setCount(1);
        assertTrue(plan.apply());
        assertEquals(1000, items.getStackInSlot(0).getCount());
    }

    @Test
    void itemFiltersAndDistinctSlotsAreEnforcedDuringPlanning() {
        GTItemStackHandler items = new FilteredItemHandler(null, 2, s -> s.getItem() == Items.IRON_INGOT);
        FluidTankList tanks = new FluidTankList(false);
        assertNull(CircuitTransfer.plan(items, tanks, singletonList(new ItemStack(Items.COAL)), emptyList()));
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 40);
        items.setAllowSameItemInsert(false);
        assertNull(CircuitTransfer.plan(items, tanks, asList(iron, iron), emptyList()));
        items.setAllowSameItemInsert(true);
        CircuitTransfer plan = CircuitTransfer.plan(items, tanks, asList(iron, iron), emptyList());
        assertNotNull(plan);
        assertTrue(plan.apply());
        assertEquals(64, items.getStackInSlot(0).getCount());
        assertEquals(16, items.getStackInSlot(1).getCount());
    }

    @Test
    void repeatedFluidMustRespectDistinctTanksAndPhysicalCapacity() {
        ItemStackHandler items = new ItemStackHandler(0);
        FluidTank first = new FluidTank(1000);
        FluidTank second = new FluidTank(1000);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 600);
        assertNull(CircuitTransfer.plan(items, new FluidTankList(false, first, second), emptyList(),
                asList(water, water)));
        assertNull(CircuitTransfer.plan(items, new FluidTankList(true, first, first), emptyList(),
                asList(water, water)));
        CircuitTransfer plan = CircuitTransfer.plan(items, new FluidTankList(true, first, second), emptyList(),
                asList(water, water));
        assertNotNull(plan);
        assertNull(first.getFluid());
        assertTrue(plan.apply());
        assertEquals(1000, first.getFluidAmount());
        assertEquals(200, second.getFluidAmount());
        assertEquals(600, water.amount);
    }

    @Test
    void partialFillRollsBackTheShortWriteAndAllEarlierWrites() {
        FluidTank first = new FluidTank(500);
        FluidTank shortTank = new FluidTank(500) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                return super.fill(doFill ? new FluidStack(resource, 1) : resource, doFill);
            }
        };
        ItemStackHandler items = new ItemStackHandler(1);
        CircuitTransfer plan = CircuitTransfer.plan(items, new FluidTankList(true, first, shortTank),
                singletonList(new ItemStack(Items.COAL)), singletonList(new FluidStack(FluidRegistry.WATER, 800)));
        assertNotNull(plan);
        assertFalse(plan.apply());
        assertNull(shortTank.getFluid());
        assertNull(first.getFluid());
        assertTrue(items.getStackInSlot(0).isEmpty());
    }

    @Test
    void exceptionAfterMutationRestoresTheFailingSlotAndRethrows() {
        ItemStackHandler items = new ItemStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                if (slot == 1 && !getStackInSlot(slot).isEmpty()) throw new IllegalStateException("write failed");
            }
        };
        CircuitTransfer plan = CircuitTransfer.plan(items, new FluidTankList(false),
                asList(new ItemStack(Items.COAL), new ItemStack(Items.IRON_INGOT)), emptyList());
        assertNotNull(plan);
        assertThrows(IllegalStateException.class, plan::apply);
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertTrue(items.getStackInSlot(1).isEmpty());
    }

    @Test
    void finalReadbackRollsBackWhenFluidHandlerChangesAnEarlierWrite() {
        ItemStackHandler items = new ItemStackHandler(2);
        FluidTank tank = new FluidTank(500) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                if (doFill) items.setStackInSlot(0, new ItemStack(Items.STICK));
                return super.fill(resource, doFill);
            }
        };
        CircuitTransfer plan = CircuitTransfer.plan(items, new FluidTankList(false, tank),
                singletonList(new ItemStack(Items.COAL)), singletonList(new FluidStack(FluidRegistry.WATER, 100)));
        assertNotNull(plan);
        assertFalse(plan.apply());
        assertNull(tank.getFluid());
        assertTrue(items.getStackInSlot(0).isEmpty());
    }
}
