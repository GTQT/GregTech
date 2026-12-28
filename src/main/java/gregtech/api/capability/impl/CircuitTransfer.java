package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.api.items.itemhandlers.GTItemStackHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

final class CircuitTransfer {

    private final IItemHandlerModifiable items;
    private final ItemStack[] itemWrites;
    private final ITankEntry[] tanks;
    private final FluidStack[] fluidWrites;
    private boolean started;

    private CircuitTransfer(IItemHandlerModifiable items, IMultipleTankHandler fluids) {
        this.items = items;
        this.itemWrites = new ItemStack[items.getSlots()];
        this.tanks = fluids.getFluidTanks().toArray(new ITankEntry[0]);
        this.fluidWrites = new FluidStack[tanks.length];
        Arrays.sort(tanks, IMultipleTankHandler.ENTRY_COMPARATOR);
    }

    static @Nullable CircuitTransfer plan(IItemHandlerModifiable items, IMultipleTankHandler fluids,
                                          List<ItemStack> incomingItems, List<FluidStack> incomingFluids) {
        if (incomingItems.isEmpty() && incomingFluids.isEmpty()) return null;
        CircuitTransfer plan = new CircuitTransfer(items, fluids);
        if (!plan.isEmpty()) return null;
        for (int i = 0; i < plan.tanks.length; i++) {
            ITankEntry entry = plan.tanks[i];
            if (!(entry.getDelegate() instanceof FluidTank) || entry.getDelegate() instanceof LockableFluidTank ||
                    entry.getDelegate() instanceof FluidTankView) return null;
            for (int j = 0; j < i; j++) {
                if (entry.getDelegate() == plan.tanks[j].getDelegate()) return null;
            }
        }
        for (ItemStack stack : incomingItems) {
            if (stack.isEmpty() || !plan.reserveItem(stack)) return null;
        }
        for (FluidStack stack : incomingFluids) {
            if (stack == null || stack.amount <= 0 || stack.getFluid() == null || !plan.reserveFluid(stack)) {
                return null;
            }
        }
        return plan;
    }

    private boolean isEmpty() {
        for (int slot = 0; slot < itemWrites.length; slot++) {
            if (!items.getStackInSlot(slot).isEmpty()) return false;
        }
        for (ITankEntry tank : tanks) {
            if (tank.getFluid() != null) return false;
        }
        return true;
    }

    private boolean reserveItem(ItemStack stack) {
        boolean distinct = items instanceof GTItemStackHandler gt && !gt.getAllowSameItemInsert();
        int left = stack.getCount();
        // Probe cumulative quantities against each still empty slot, including large bus limits.
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < itemWrites.length; slot++) {
                ItemStack old = itemWrites[slot];
                if ((old == null) != (pass == 1)) continue;
                if (old != null && !ItemHandlerHelper.canItemStacksStack(old, stack)) {
                    if (distinct && old.isItemEqual(stack)) return false;
                    continue;
                }
                if (!ItemHandlerList.isSlotInsertReversible(items, slot) ||
                        !ItemHandlerList.isSlotModifiable(items, slot)) continue;
                int reserved = old == null ? 0 : old.getCount();
                int count = (int) Math.min((long) reserved + left, items.getSlotLimit(slot));
                int accepted = 0;
                if (count > reserved) {
                    ItemStack probe = ItemHandlerHelper.copyStackWithSize(stack, count);
                    if (items.isItemValid(slot, probe)) {
                        accepted = count - items.insertItem(slot, probe, true).getCount();
                    }
                }
                if (distinct && accepted - reserved < left) {
                    if (old != null) return false;
                    continue;
                }
                if (accepted <= reserved) continue;
                itemWrites[slot] = ItemHandlerHelper.copyStackWithSize(stack, accepted);
                left -= accepted - reserved;
                if (left == 0) return true;
            }
        }
        return false;
    }

    private boolean reserveFluid(FluidStack stack) {
        int left = stack.amount;
        boolean distinctUsed = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < tanks.length; i++) {
                FluidStack old = fluidWrites[i];
                if ((old == null) != (pass == 1)) continue;
                boolean distinct = !tanks[i].allowSameFluidFill();
                if (old == null && distinct && distinctUsed) continue;
                if (old != null) {
                    if (!stack.isFluidEqual(old)) continue;
                    if (distinct) distinctUsed = true;
                }
                int reserved = old == null ? 0 : old.amount;
                int amount = (int) Math.min((long) reserved + left, tanks[i].getCapacity());
                if (amount <= reserved) continue;
                FluidStack probe = stack.copy();
                probe.amount = amount;
                int accepted = tanks[i].fill(probe, false);
                if (accepted > amount) return false;
                if (accepted <= reserved) continue;
                probe.amount = accepted;
                fluidWrites[i] = probe;
                if (distinct) distinctUsed = true;
                left -= accepted - reserved;
                if (left == 0) return true;
            }
        }
        return false;
    }

    boolean apply() {
        if (started || !isEmpty()) return false;
        started = true;
        boolean complete = false;
        try {
            for (int slot = 0; slot < itemWrites.length; slot++) {
                ItemStack stack = itemWrites[slot];
                if (stack == null) continue;
                if (!items.getStackInSlot(slot).isEmpty()) return false;
                if (!items.insertItem(slot, stack.copy(), false).isEmpty() ||
                        !ItemStack.areItemStacksEqual(stack, items.getStackInSlot(slot))) return false;
            }
            for (int i = 0; i < tanks.length; i++) {
                FluidStack stack = fluidWrites[i];
                if (stack == null) continue;
                if (tanks[i].getFluid() != null) return false;
                if (tanks[i].fill(stack.copy(), true) != stack.amount ||
                        !stack.isFluidStackIdentical(tanks[i].getFluid())) return false;
            }
            complete = matchesPlan();
            return complete;
        } finally {
            if (!complete) rollback();
        }
    }

    private boolean matchesPlan() {
        for (int slot = 0; slot < itemWrites.length; slot++) {
            ItemStack expected = itemWrites[slot];
            ItemStack actual = items.getStackInSlot(slot);
            if (expected == null ? !actual.isEmpty() : !ItemStack.areItemStacksEqual(expected, actual)) return false;
        }
        for (int i = 0; i < tanks.length; i++) {
            FluidStack expected = fluidWrites[i];
            FluidStack actual = tanks[i].getFluid();
            if (expected == null ? actual != null : actual == null || !expected.isFluidStackIdentical(actual)) {
                return false;
            }
        }
        return true;
    }

    void rollback() {
        if (!started) return;
        started = false;
        // The complete domain was empty on entry. A later handler may also have changed an earlier slot.
        try {
            for (int i = tanks.length - 1; i >= 0; i--) {
                if (tanks[i].getFluid() != null) ((FluidTank) tanks[i].getDelegate()).setFluid(null);
            }
        } finally {
            for (int slot = itemWrites.length - 1; slot >= 0; slot--) {
                if (!items.getStackInSlot(slot).isEmpty()) items.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
    }
}
