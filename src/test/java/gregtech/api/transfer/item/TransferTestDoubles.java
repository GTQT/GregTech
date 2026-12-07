package gregtech.api.transfer.item;

import gregtech.api.transfer.transaction.SnapshotParticipant;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

final class TransferTestDoubles {

    private TransferTestDoubles() {}

    static final class RestrictedHandler implements IItemHandler {

        int ironCount = 3;

        @Override
        public int getSlots() { return 2; }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? new ItemStack(Items.IRON_INGOT, ironCount) : new ItemStack(Items.COAL, 4);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) { return stack; }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 0) return ItemStack.EMPTY;
            int allowed = Math.min(amount, Math.max(0, ironCount - 1));
            if (allowed <= 0) return ItemStack.EMPTY;
            if (!simulate) ironCount -= allowed;
            return new ItemStack(Items.IRON_INGOT, allowed);
        }

        @Override
        public int getSlotLimit(int slot) { return 64; }
    }

    static final class UnstackableLargeHandler implements IItemHandler {

        int remaining;

        UnstackableLargeHandler(int initial) { this.remaining = initial; }

        @Override
        public int getSlots() { return 1; }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return remaining <= 0 ? ItemStack.EMPTY : new ItemStack(Items.WATER_BUCKET, remaining);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) { return stack; }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || remaining <= 0) return ItemStack.EMPTY;
            if (!simulate) remaining--;
            return new ItemStack(Items.WATER_BUCKET, 1);
        }

        @Override
        public int getSlotLimit(int slot) { return 1000; }
    }

    static final class ShortExtractingHandler implements IItemHandler {

        final boolean acceptReinsert;
        int realCount = 2;
        boolean yieldedFirst;

        ShortExtractingHandler(boolean acceptReinsert) { this.acceptReinsert = acceptReinsert; }

        @Override
        public int getSlots() { return 1; }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return realCount <= 0 ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND, realCount);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (!acceptReinsert) return stack;
            if (!simulate) realCount += stack.getCount();
            return ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (simulate) return new ItemStack(Items.DIAMOND, Math.min(amount, realCount));
            if (yieldedFirst || realCount <= 0) return ItemStack.EMPTY;
            yieldedFirst = true;
            realCount--;
            return new ItemStack(Items.DIAMOND, 1);
        }

        @Override
        public int getSlotLimit(int slot) { return 64; }
    }

    static final class PooledFakeStorage extends SnapshotParticipant<Integer> implements TransactionalItemStorage {

        int realBaseUnits;
        int currentBaseUnits;

        PooledFakeStorage(int baseUnits) {
            this.realBaseUnits = baseUnits;
            this.currentBaseUnits = baseUnits;
        }

        @Override
        public int getSlots() { return 2; }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? new ItemStack(Items.IRON_INGOT, currentBaseUnits / 9) :
                    new ItemStack(Items.IRON_NUGGET, currentBaseUnits);
        }

        @NotNull
        @Override
        public ItemStack extract(int slot, int amount, @NotNull TransactionContext tx) {
            Transaction.validateActive(tx);
            int rate = slot == 0 ? 9 : 1;
            int take = Math.min(amount, currentBaseUnits / rate);
            if (take <= 0) return ItemStack.EMPTY;
            updateSnapshots(tx);
            currentBaseUnits -= take * rate;
            return new ItemStack(slot == 0 ? Items.IRON_INGOT : Items.IRON_NUGGET, take);
        }

        @NotNull
        @Override
        public ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext tx) {
            Transaction.validateActive(tx);
            return stack.copy();
        }

        @NotNull
        @Override
        protected Integer createSnapshot() { return currentBaseUnits; }

        @Override
        protected void readSnapshot(@NotNull Integer snapshot) { currentBaseUnits = snapshot; }

        @Override
        protected void onFinalCommit() { realBaseUnits = currentBaseUnits; }
    }
}
