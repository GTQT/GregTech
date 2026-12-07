package gregtech.integration.storagedrawers;

import gregtech.api.util.ItemStackHashStrategy;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIFractionalDrawer;

import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;

/**
 * Faithful test double of Storage Drawers 1.12.2's {@code FractionalDrawerGroup} + {@code FractionalStorage},
 * including shared {@code pooledCount}, {@code convRate[0] / convRate[slot]} conversion ratios, and
 * reset-on-empty / repopulation behavior.
 */
final class FakeCompactingGroup implements FakeIDrawerGroup {

    final FakeFractionalStorage storage;
    private final FakeFractionalDrawer[] drawers;
    private final int[] order;

    FakeCompactingGroup(ItemStack[] protos, int[] convRates, int initialPooled, int maxPoolUnits, boolean voiding) {
        this.storage = new FakeFractionalStorage(protos, convRates, initialPooled, maxPoolUnits, voiding);
        this.drawers = new FakeFractionalDrawer[protos.length];
        this.order = new int[protos.length];
        for (int i = 0; i < protos.length; i++) {
            drawers[i] = new FakeFractionalDrawer(storage, i);
            order[i] = i;
        }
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

    static final class FakeFractionalStorage {

        final ItemStack[] templateProtos;
        final int[] templateRates;
        final ItemStack[] protos;
        final int[] convRates;
        final int maxPoolUnits;
        final boolean voiding;
        int pooledCount;
        int mutationCount;

        FakeFractionalStorage(ItemStack[] protos, int[] convRates, int initialPooled, int maxPoolUnits,
                              boolean voiding) {
            this.templateProtos = protos.clone();
            this.templateRates = convRates.clone();
            this.protos = protos.clone();
            this.convRates = convRates.clone();
            this.pooledCount = initialPooled;
            this.maxPoolUnits = maxPoolUnits;
            this.voiding = voiding;
        }

        void resetIfEmpty() {
            if (pooledCount == 0) {
                for (int i = 0; i < protos.length; i++) {
                    protos[i] = ItemStack.EMPTY;
                    convRates[i] = 0;
                }
            }
        }

        void repopulate() {
            System.arraycopy(templateProtos, 0, protos, 0, protos.length);
            System.arraycopy(templateRates, 0, convRates, 0, convRates.length);
        }
    }

    static final class FakeFractionalDrawer implements FakeIFractionalDrawer {

        private final FakeFractionalStorage storage;
        private final int slot;

        FakeFractionalDrawer(FakeFractionalStorage storage, int slot) {
            this.storage = storage;
            this.slot = slot;
        }

        @Override
        public boolean isEnabled() {
            return storage.protos[0].isEmpty() || !storage.protos[slot].isEmpty();
        }

        @Override
        public boolean isEmpty() {
            return storage.protos[slot].isEmpty();
        }

        @NotNull
        @Override
        public ItemStack getStoredItemPrototype() {
            return storage.protos[slot];
        }

        @Override
        public int getStoredItemCount() {
            return storage.convRates[slot] == 0 ? 0 : storage.pooledCount / storage.convRates[slot];
        }

        @Override
        public int adjustStoredItemCount(int amount) {
            int rate = storage.convRates[slot];
            if (rate == 0 || amount == 0) return Math.abs(amount);
            storage.mutationCount++;
            if (amount > 0) {
                int willAdd = Math.min(amount, (storage.maxPoolUnits - storage.pooledCount) / rate);
                storage.pooledCount += willAdd * rate;
                return storage.voiding ? 0 : amount - willAdd;
            }
            int want = -amount;
            int willRemove = Math.min(want, storage.pooledCount / rate);
            storage.pooledCount -= willRemove * rate;
            storage.resetIfEmpty();
            return want - willRemove;
        }

        @NotNull
        @Override
        public FakeIDrawer setStoredItem(@NotNull ItemStack itemPrototype) {
            storage.mutationCount++;
            if (storage.convRates[0] == 0) {
                storage.repopulate();
            }
            return this;
        }

        @Override
        public int getMaxCapacity() {
            return storage.convRates[slot] == 0 ? 0 : storage.maxPoolUnits / storage.convRates[slot];
        }

        @Override
        public int getMaxCapacity(@NotNull ItemStack itemPrototype) {
            return getMaxCapacity();
        }

        @Override
        public int getAcceptingMaxCapacity(@NotNull ItemStack itemPrototype) {
            return storage.voiding ? Integer.MAX_VALUE : getMaxCapacity(itemPrototype);
        }

        @Override
        public int getRemainingCapacity() {
            return storage.convRates[slot] == 0 ? 0 :
                    (storage.maxPoolUnits - storage.pooledCount) / storage.convRates[slot];
        }

        @Override
        public int getAcceptingRemainingCapacity() {
            return storage.voiding ? Integer.MAX_VALUE : getRemainingCapacity();
        }

        @Override
        public boolean canItemBeStored(@NotNull ItemStack itemPrototype) {
            return !isEmpty() &&
                    ItemStackHashStrategy.comparingAllButCount().equals(storage.protos[slot], itemPrototype);
        }

        @Override
        public int getConversionRate() {
            return (storage.convRates[0] == 0 || storage.convRates[slot] == 0) ? 0 :
                    storage.convRates[0] / storage.convRates[slot];
        }

        @Override
        public boolean isSmallestUnit() {
            return !isEmpty() && storage.convRates[slot] == 1;
        }
    }
}
