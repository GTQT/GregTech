package gregtech.integration.storagedrawers;

import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeAttributesCap;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerAttributes;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeLockAttribute;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Faithful test double of Storage Drawers 1.12.2's {@code StandardDrawerGroup} + {@code DrawerData}.
 */
final class FakeStandardGroup implements FakeIDrawerGroup, ICapabilityProvider {

    final FakeStandardDrawer[] drawers;
    final int[] order;
    private final FakeDrawerAttributes attrs;

    FakeStandardGroup(int[] order, FakeStandardDrawer... drawers) {
        this(order, false, false, drawers);
    }

    FakeStandardGroup(int[] order, boolean lockedPopulated, boolean lockedEmpty, FakeStandardDrawer... drawers) {
        this.drawers = drawers;
        this.order = order;
        this.attrs = attr -> (attr == FakeLockAttribute.LOCK_POPULATED && lockedPopulated) ||
                (attr == FakeLockAttribute.LOCK_EMPTY && lockedEmpty);
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
        return capability == FakeAttributesCap.DRAWER_ATTRIBUTES_CAPABILITY;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
        return capability == FakeAttributesCap.DRAWER_ATTRIBUTES_CAPABILITY ? (T) attrs : null;
    }

    @Override
    public int getDrawerCount() {
        return drawers.length;
    }

    @NotNull
    @Override
    public FakeIDrawer getDrawer(int slot) {
        return drawers[slot];
    }

    @NotNull
    @Override
    public int[] getAccessibleDrawerSlots() {
        return order;
    }

    static final class FakeStandardDrawer implements FakeIDrawer {

        ItemStack proto;
        int count;
        final int maxCapacity;
        final boolean lockedEmpty;
        final boolean voiding;

        FakeStandardDrawer(ItemStack proto, int count, int maxCapacity, boolean lockedEmpty, boolean voiding) {
            this.proto = proto.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(1, proto);
            this.count = count;
            this.maxCapacity = maxCapacity;
            this.lockedEmpty = lockedEmpty;
            this.voiding = voiding;
        }

        @Override
        public boolean isEnabled() {
            return true;
        }

        @Override
        public boolean isEmpty() {
            return proto.isEmpty();
        }

        @NotNull
        @Override
        public ItemStack getStoredItemPrototype() {
            return proto;
        }

        @Override
        public int getStoredItemCount() {
            return proto.isEmpty() ? 0 : count;
        }

        @Override
        public int adjustStoredItemCount(int amount) {
            if (proto.isEmpty() || amount == 0) return Math.abs(amount);
            if (amount > 0) {
                int add = Math.min(amount, maxCapacity - count);
                count += add;
                return voiding ? 0 : amount - add;
            }
            int remove = Math.min(-amount, count);
            count -= remove;
            if (count == 0) proto = ItemStack.EMPTY;
            return (-amount) - remove;
        }

        @NotNull
        @Override
        public FakeIDrawer setStoredItem(@NotNull ItemStack itemPrototype) {
            proto = itemPrototype.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(1, itemPrototype);
            count = 0;
            return this;
        }

        @Override
        public int getMaxCapacity() {
            return maxCapacity;
        }

        @Override
        public int getMaxCapacity(@NotNull ItemStack itemPrototype) {
            return maxCapacity;
        }

        @Override
        public int getAcceptingMaxCapacity(@NotNull ItemStack itemPrototype) {
            return voiding ? Integer.MAX_VALUE : maxCapacity;
        }

        @Override
        public int getRemainingCapacity() {
            return proto.isEmpty() ? 0 : maxCapacity - count;
        }

        @Override
        public int getAcceptingRemainingCapacity() {
            return proto.isEmpty() ? 0 : (voiding ? Integer.MAX_VALUE : maxCapacity - count);
        }

        @Override
        public boolean canItemBeStored(@NotNull ItemStack itemPrototype) {
            if (proto.isEmpty()) return !lockedEmpty;
            return ItemStackHashStrategy.comparingAllButCount().equals(proto, itemPrototype);
        }
    }
}
