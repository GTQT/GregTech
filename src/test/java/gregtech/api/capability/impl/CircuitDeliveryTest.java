package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitOrder;
import gregtech.api.capability.CircuitQuote;
import gregtech.api.capability.DualHandler;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.common.items.MetaItems;
import gregtech.testutil.CircuitOrderMachine;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;

import static gregtech.api.capability.CircuitCommitResult.COMMITTED;
import static gregtech.api.capability.CircuitCommitResult.REJECTED;
import static gregtech.api.capability.CircuitCommitResult.WRITE_FAILED;
import static gregtech.api.capability.CircuitIntent.CLEAR;
import static gregtech.api.capability.CircuitIntent.UNMANAGED;
import static gregtech.api.capability.CircuitIntent.set;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessRecipeTestExtension.class)
class CircuitDeliveryTest {

    private static MetaItem<?>.MetaValueItem previous;

    @BeforeAll
    static void installCircuit() {
        previous = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = new StandardMetaItem().addItem(1, "test_delivery_circuit");
    }

    @AfterAll
    static void restoreCircuit() {
        MetaItems.INTEGRATED_CIRCUIT = previous;
    }

    private static CircuitOrder mixed() {
        return new CircuitOrder(set(9), singletonList(new ItemStack(Items.REDSTONE, 2)),
                singletonList(new FluidStack(FluidRegistry.WATER, 300)));
    }

    @Test
    void neitherSetNorClearOverwritesACustomGhostStack() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        machine.ghost.setCustomStack(new ItemStack(Items.APPLE));
        assertEquals(CircuitQuote.CUSTOM_SLOT, machine.simulate(mixed()));
        assertEquals(REJECTED, machine.tryCommit(mixed()));
        assertEquals(REJECTED, machine.tryCommit(new CircuitOrder(CLEAR,
                singletonList(new ItemStack(Items.BOOK)), emptyList())));
        assertTrue(machine.items.getStackInSlot(0).isEmpty());
        assertTrue(machine.ghost.hasCustomStack());
        assertSame(Items.APPLE, machine.ghost.getStackInSlot(0).getItem());
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
    }

    @Test
    void shortFluidWriteAfterItemsRestoresBothInventoriesAndOldGhost() {
        FluidTank tank = new FluidTank(1000) {
            @Override
            public int fill(FluidStack resource, boolean doFill) {
                return super.fill(doFill ? new FluidStack(resource, 1) : resource, doFill);
            }
        };
        CircuitOrderMachine machine = new CircuitOrderMachine(null, tank);
        machine.ghost.setCircuitValue(4);
        assertTrue(machine.simulate(mixed()).isAccepted());
        assertNull(tank.getFluid());
        assertTrue(machine.getNotifiedFluidInputList().isEmpty());
        assertEquals(WRITE_FAILED, machine.tryCommit(mixed()));
        assertTrue(machine.items.getStackInSlot(0).isEmpty());
        assertNull(tank.getFluid());
        assertEquals(4, machine.ghost.getCircuitValue());
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
    }

    @Test
    void orderCannotBypassAnOccupiedDomainAndRemainsReservedUntilBothInputsAreGone() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        machine.items.setStackInSlot(0, new ItemStack(Items.STICK));
        assertEquals(CircuitQuote.BUSY, machine.simulate(mixed()));
        assertEquals(REJECTED, machine.tryCommit(mixed()));
        machine.items.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(COMMITTED, machine.tryCommit(mixed()));
        machine.items.extractItem(0, 2, false);
        machine.ghost.setCircuitValue(0);
        assertEquals(9, machine.ghost.getCircuitValue());
        assertEquals(REJECTED, machine.tryCommit(mixed()));
        machine.getImportFluids().drain(300, true);
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
        machine.ghost.setCircuitValue(0);
        assertEquals(0, machine.ghost.getCircuitValue());
        assertEquals(COMMITTED, machine.tryCommit(mixed()));
    }

    @Test
    void invalidOrPhysicalCircuitInputCannotEnterTheManagedPath() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        assertThrows(IllegalArgumentException.class, () -> set(-1));
        assertThrows(IllegalArgumentException.class, () -> set(33));
        assertEquals(REJECTED, machine.tryCommit(new CircuitOrder(set(0), emptyList(), emptyList())));
        assertEquals(REJECTED, machine.tryCommit(new CircuitOrder(UNMANAGED, mixed().copyItems(), emptyList())));
        assertEquals(REJECTED, machine.tryCommit(new CircuitOrder(set(4),
                singletonList(IntCircuitIngredient.getIntegratedCircuit(4)), emptyList())));
        assertFalse(machine.inspect().isOccupied());
        assertFalse(machine.ghost.hasCircuitValue());
    }

    @Test
    void clearAndFluidReservationSurviveReloadEvenWithoutAGhostItem() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        CircuitOrder clear = new CircuitOrder(CLEAR, emptyList(), mixed().copyFluids());
        assertEquals(COMMITTED, machine.tryCommit(clear));
        NBTTagCompound tag = new NBTTagCompound();
        machine.ghost.write(tag);
        CircuitOrderMachine loaded = new CircuitOrderMachine(null);
        loaded.ghost.read(tag);
        loaded.getImportFluids().deserializeNBT(machine.getImportFluids().serializeNBT());
        assertSame(CLEAR, loaded.inspect().getPendingIntent());
        loaded.ghost.setCircuitValue(0);
        assertFalse(loaded.ghost.hasCircuitValue());
        assertEquals(REJECTED, loaded.tryCommit(mixed()));
        assertEquals(300, loaded.getImportFluids().drain(300, true).amount);
        assertEquals(COMMITTED, loaded.tryCommit(mixed()));
    }

    @Test
    void emptyThenRefillBetweenSearchesDoesNotReviveAnOrder() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        CircuitOrder items = new CircuitOrder(set(9), mixed().copyItems(), emptyList());
        assertEquals(COMMITTED, machine.tryCommit(items));
        machine.items.extractItem(0, 1, false);
        assertTrue(machine.ghost.isReserved());
        machine.items.extractItem(0, 1, false);
        machine.items.insertItem(0, new ItemStack(Items.REDSTONE), false);
        assertFalse(machine.ghost.isReserved());
        machine.items.extractItem(0, 1, false);
        assertEquals(COMMITTED, machine.tryCommit(new CircuitOrder(CLEAR, emptyList(), mixed().copyFluids())));
        FluidStack drained = machine.getImportFluids().drain(300, true);
        machine.getImportFluids().fill(drained, true);
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
        assertFalse(machine.ghost.isReserved());
    }

    @Test
    void aDistinctBusCannotSpendAnotherChannelsReservedFluid() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        CircuitOrders orders = machine.getRecipeLogic().circuitOrders;
        DualHandler dual = new DualHandler(machine.getImportItems(), machine.getImportFluids(), false);
        ItemHandlerList channel = new ItemHandlerList(dual);
        ItemStackHandler other = new ItemStackHandler(1);
        assertEquals(COMMITTED, machine.tryCommit(mixed()));
        assertSame(set(9), orders.forScope(channel, dual));
        assertNull(orders.forScope(other, dual));
        assertNull(orders.forScope(machine.items, new FluidTankList(false)));
        assertNull(orders.forScope(channel, new FluidTankList(false)));
        assertSame(UNMANAGED, orders.forScope(other, new FluidTankList(false)));
        machine.getImportFluids().drain(300, true);
        assertSame(UNMANAGED, orders.forScope(other, dual));
        assertSame(set(9), orders.forScope(channel, dual));
    }

    @Test
    void mergingPreviouslyIndependentOrdersBlocksBothUntilSeparated() {
        CircuitOrderMachine left = new CircuitOrderMachine(null);
        CircuitOrderMachine right = new CircuitOrderMachine(null);
        assertEquals(COMMITTED, left.tryCommit(new CircuitOrder(set(4), mixed().copyItems(), emptyList())));
        assertEquals(COMMITTED, right.tryCommit(new CircuitOrder(set(9), mixed().copyItems(), emptyList())));
        CircuitOrders orders = left.getRecipeLogic().circuitOrders;
        orders.register(right.getCircuitInput());
        ItemHandlerList merged = new ItemHandlerList(left.getImportItems(), right.getImportItems());
        FluidTankList both = new FluidTankList(false, left.getImportFluids().getTankAt(0),
                right.getImportFluids().getTankAt(0));
        assertNull(orders.forScope(merged, both));
        assertSame(set(4), orders.forScope(left.getImportItems(), both));
        assertSame(set(9), orders.forScope(right.getImportItems(), both));
    }
}
