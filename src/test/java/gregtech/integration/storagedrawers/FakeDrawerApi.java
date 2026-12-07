package gregtech.integration.storagedrawers;

import gregtech.api.util.GTUtility;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

/**
 * Core Storage Drawers 1.12.2 API test-double interfaces, {@code DrawerItemHandler},
 * and {@code TileEntityController} doubles.
 */
final class FakeDrawerApi {

    private FakeDrawerApi() {}

    @NotNull
    static StorageDrawersReflector reflector() {
        return StorageDrawersReflector.forClasses(
                FakeDrawerItemHandler.class, FakeIDrawerGroup.class, FakeIDrawer.class,
                FakeIFractionalDrawer.class, FakeCompactingGroup.FakeFractionalDrawer.class,
                FakeControllerGroup.class, FakeAttributesCap.class, FakeDrawerAttributes.class,
                FakeLockAttribute.class);
    }

    enum FakeLockAttribute {
        LOCK_POPULATED,
        LOCK_EMPTY
    }

    interface FakeDrawerAttributes {

        boolean isItemLocked(FakeLockAttribute attr);
    }

    static final class FakeAttributesCap {

        @SuppressWarnings("unchecked")
        public static final Capability<FakeDrawerAttributes> DRAWER_ATTRIBUTES_CAPABILITY =
                Mockito.mock(Capability.class);
    }

    interface FakeIDrawerGroup {

        int getDrawerCount();

        @NotNull
        FakeIDrawer getDrawer(int slot);

        @NotNull
        int[] getAccessibleDrawerSlots();
    }

    interface FakeIDrawer {

        boolean isEnabled();

        boolean isEmpty();

        @NotNull
        ItemStack getStoredItemPrototype();

        int getStoredItemCount();

        int adjustStoredItemCount(int amount);

        @NotNull
        FakeIDrawer setStoredItem(@NotNull ItemStack itemPrototype);

        int getMaxCapacity();

        int getMaxCapacity(@NotNull ItemStack itemPrototype);

        int getAcceptingMaxCapacity(@NotNull ItemStack itemPrototype);

        int getRemainingCapacity();

        int getAcceptingRemainingCapacity();

        boolean canItemBeStored(@NotNull ItemStack itemPrototype);
    }

    interface FakeIFractionalDrawer extends FakeIDrawer {

        int getConversionRate();

        boolean isSmallestUnit();
    }

    static final class FakeDrawerItemHandler implements IItemHandler {

        private final FakeIDrawerGroup group;

        FakeDrawerItemHandler(@NotNull FakeIDrawerGroup group) {
            this.group = group;
        }

        @Override
        public int getSlots() {
            return group.getDrawerCount() + 1;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot <= 0) return ItemStack.EMPTY;
            int[] order = group.getAccessibleDrawerSlots();
            int idx = slot - 1;
            if (idx >= order.length) return ItemStack.EMPTY;
            FakeIDrawer drawer = group.getDrawer(order[idx]);
            if (!drawer.isEnabled() || drawer.isEmpty() || drawer.getStoredItemCount() <= 0) {
                return ItemStack.EMPTY;
            }
            return GTUtility.copy(drawer.getStoredItemCount(), drawer.getStoredItemPrototype());
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == 0 ? Integer.MAX_VALUE : 64;
        }
    }

    static final class FakeControllerGroup implements FakeIDrawerGroup {

        private final List<FakeIDrawerGroup> slotOwners = new ArrayList<>();
        private final List<Integer> localSlots = new ArrayList<>();

        FakeControllerGroup(FakeIDrawerGroup... groups) {
            for (FakeIDrawerGroup g : groups) {
                for (int i = 0; i < g.getDrawerCount(); i++) {
                    slotOwners.add(g);
                    localSlots.add(i);
                }
            }
        }

        protected FakeIDrawerGroup getGroupForDrawerSlot(int drawerSlot) {
            return (drawerSlot >= 0 && drawerSlot < slotOwners.size()) ? slotOwners.get(drawerSlot) : null;
        }

        @Override
        public int getDrawerCount() {
            return slotOwners.size();
        }

        @NotNull
        @Override
        public FakeIDrawer getDrawer(int slot) {
            return slotOwners.get(slot).getDrawer(localSlots.get(slot));
        }

        @NotNull
        @Override
        public int[] getAccessibleDrawerSlots() {
            int[] order = new int[slotOwners.size()];
            for (int i = 0; i < order.length; i++) order[i] = i;
            return order;
        }
    }
}
