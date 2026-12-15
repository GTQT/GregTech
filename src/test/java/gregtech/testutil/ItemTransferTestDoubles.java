package gregtech.testutil;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ItemTransferTestDoubles {

    private static final Item CAP_TEST_ITEM = new Item() {
        @Override
        public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
            return new TaggedCapProvider();
        }
    };

    private ItemTransferTestDoubles() {}

    public static ItemStack capStack(int capId, int count) {
        NBTTagCompound capTag = new NBTTagCompound();
        NBTTagCompound parent = new NBTTagCompound();
        parent.setInteger("capId", capId);
        capTag.setTag("Parent", parent);
        return new ItemStack(CAP_TEST_ITEM, count, 0, capTag);
    }

    public static PartialAcceptTarget partialAcceptTarget(int slots, int maxRealAccept, @Nullable Item cappedItem) {
        return new PartialAcceptTarget(slots, maxRealAccept, cappedItem);
    }

    public static SharedBackingSource sharedBackingSource(Item item, int sharedPool) {
        return new SharedBackingSource(item, sharedPool);
    }

    public static IItemHandler opaqueOutputOnlySource(Item item, int count) {
        return new ItemStackHandler(1) {
            {
                setStackInSlot(0, new ItemStack(item, count));
            }

            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return stack;
            }
        };
    }

    public static final class PartialAcceptTarget extends ItemStackHandler {

        private final int maxRealAccept;
        private final @Nullable Item cappedItem;
        private int realAccepted;
        public int realInsertCalls;

        PartialAcceptTarget(int slots, int maxRealAccept, @Nullable Item cappedItem) {
            super(slots);
            this.maxRealAccept = maxRealAccept;
            this.cappedItem = cappedItem;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            if (cappedItem != null && stack.getItem() != cappedItem) {
                return super.insertItem(slot, stack, simulate);
            }
            if (simulate) {
                return super.insertItem(slot, stack, true);
            }
            realInsertCalls++;
            int budget = Math.max(0, maxRealAccept - realAccepted);
            if (budget <= 0) return stack;
            int toAccept = Math.min(budget, stack.getCount());
            ItemStack acceptedPart = ItemHandlerHelper.copyStackWithSize(stack, toAccept);
            ItemStack slotRem = super.insertItem(slot, acceptedPart, false);
            int inserted = toAccept - slotRem.getCount();
            realAccepted += inserted;
            int totalRem = stack.getCount() - inserted;
            return totalRem > 0 ? ItemHandlerHelper.copyStackWithSize(stack, totalRem) : ItemStack.EMPTY;
        }
    }

    public static final class SharedBackingSource implements IItemHandler {

        private final Item item;
        public int realCount;

        SharedBackingSource(Item item, int initialCount) {
            this.item = item;
            this.realCount = initialCount;
        }

        @Override
        public int getSlots() {
            return 2;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return realCount > 0 ? new ItemStack(item, realCount) : ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || stack.getItem() != item) return stack;
            if (!simulate) realCount += stack.getCount();
            return ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            int taken = Math.min(amount, realCount);
            if (taken <= 0) return ItemStack.EMPTY;
            if (!simulate) realCount -= taken;
            return new ItemStack(item, taken);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    }

    private static final class TaggedCapProvider implements ICapabilitySerializable<NBTTagCompound> {

        private int capId;

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return false;
        }

        @Nullable
        @Override
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            return null;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("capId", capId);
            return tag;
        }

        @Override
        public void deserializeNBT(NBTTagCompound nbt) {
            capId = nbt.getInteger("capId");
        }
    }
}
