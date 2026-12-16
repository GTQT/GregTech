package gregtech.integration.storagedrawers;

import gregtech.api.transfer.transaction.Transaction;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeAttributesCap;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeControllerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerAttributes;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeDrawerItemHandler;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIDrawerGroup;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeIFractionalDrawer;
import gregtech.integration.storagedrawers.FakeDrawerApi.FakeLockAttribute;
import gregtech.integration.storagedrawers.FakeStandardGroup.FakeStandardDrawer;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StorageDrawersReflectorTest {

    private static StorageDrawersReflector reflector;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        reflector = FakeDrawerApi.reflector();
    }

    @Test
    void resolveDefaultAndInvalidBindingsFailCleanly() {
        assertNull(StorageDrawersReflector.resolveDefault());
        assertThrows(IllegalArgumentException.class, () -> StorageDrawersReflector.forClasses(
                Object.class, FakeIDrawerGroup.class, FakeIDrawer.class, FakeIFractionalDrawer.class,
                null, null, null, null, null));
    }

    @Test
    void slaveControllerPoolKeyAndLockFlagsResolveThroughOwnerGroup() {
        StorageDrawersReflector full = fullReflector();
        FakeStandardDrawer d0 = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 64, false, false);
        FakeStandardGroup std = new FakeStandardGroup(new int[] { 0 }, true, true, d0);
        FakeStandardGroup unlocked = new FakeStandardGroup(new int[] { 0 }, false, false, d0);
        FakeSlave slave = new FakeSlave(new FakeControllerGroup(std));

        assertFalse(full.isDrawerItemHandler(new ItemStackHandler(1)));
        assertTrue(full.isDrawerItemHandler(new FakeDrawerItemHandler(std)));
        assertTrue(full.isLockedPopulated(slave, 0) && full.isLockedEmpty(slave, 0));
        assertFalse(full.isLockedPopulated(unlocked, 0) || full.isLockedEmpty(unlocked, 0));
        assertSame(std, full.getFractionalPoolKey(slave, 0, d0));
        assertSame(std, full.getFractionalPoolKey(std, 0, d0));
    }

    @Test
    void virtualSlotConfigFlagHandlesNullNonBooleanFalseAndTrue() {
        StorageDrawersReflector full = fullReflector();
        FakeStandardDrawer d0 = new FakeStandardDrawer(new ItemStack(Items.IRON_INGOT), 4, 64, false, false);
        FakeStandardGroup std = new FakeStandardGroup(new int[] { 0 }, true, true, d0);
        FakeMainConfig.config = null;
        assertTrue(full.isVirtualSlotInsertEnabled());
        FakeMainConfig.config = new FakeCfg(null);
        assertTrue(full.isVirtualSlotInsertEnabled());
        FakeMainConfig.config = new FakeCfg(new FakeCache("non-bool"));
        assertTrue(full.isVirtualSlotInsertEnabled());
        FakeMainConfig.config = new FakeCfg(new FakeCache(Boolean.FALSE));
        assertFalse(full.isVirtualSlotInsertEnabled());
        StorageDrawersTransactionalStorage noVirtual = new StorageDrawersTransactionalStorage(
                new FakeDrawerItemHandler(std), std, full);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, noVirtual.insert(0, new ItemStack(Items.IRON_INGOT, 2), tx).getCount());
        }
        FakeMainConfig.config = new FakeCfg(new FakeCache(Boolean.TRUE));
        assertTrue(full.isVirtualSlotInsertEnabled());
    }

    private static StorageDrawersReflector fullReflector() {
        return StorageDrawersReflector.forClasses(
                FakeDrawerItemHandler.class, FakeIDrawerGroup.class, FakeIDrawer.class, FakeIFractionalDrawer.class,
                null, FakeControllerGroup.class, FakeSlave.class, FakeAttributesCap.class, FakeDrawerAttributes.class,
                FakeLockAttribute.class, FakeMainConfig.class);
    }

    @Test
    void optionalMissingMembersNullCapabilitiesAndNullReturnsAreSafe() {
        StorageDrawersReflector minimal = StorageDrawersReflector.forClasses(
                FakeDrawerItemHandler.class, FakeIDrawerGroup.class, FakeIDrawer.class, FakeIFractionalDrawer.class,
                Object.class, Object.class, Object.class, BadCapHolder.class, Object.class, OtherEnum.class, Object.class);
        FakeStandardGroup std = new FakeStandardGroup(new int[] { 0 },
                new FakeStandardDrawer(ItemStack.EMPTY, 0, 64, false, false));
        assertFalse(minimal.isLockedPopulated(std, 0));
        assertTrue(minimal.isVirtualSlotInsertEnabled());

        StorageDrawersReflector nullCapRef = StorageDrawersReflector.forClasses(
                FakeDrawerItemHandler.class, FakeIDrawerGroup.class, FakeIDrawer.class, FakeIFractionalDrawer.class,
                null, null, null, BadCapHolder.class, FakeDrawerAttributes.class, FakeLockAttribute.class, null);
        assertFalse(nullCapRef.isLockedPopulated(std, 0));

        ICapabilityProvider emptyCapGroup = new NullCapGroup();
        assertFalse(reflector.isLockedPopulated(emptyCapGroup, 0));
        assertFalse(reflector.isLockedPopulated(new Object(), 0));
        assertEquals(0, reflector.getAccessibleDrawerSlots(emptyCapGroup).length);
    }

    @Test
    void reflectorUnwrapsRuntimeErrorNullReturnAndChecksDrawerFlags() {
        FakeIFractionalDrawer mockDrawer = Mockito.mock(FakeIFractionalDrawer.class);
        when(mockDrawer.getStoredItemPrototype()).thenReturn(null);
        when(mockDrawer.setStoredItem(any())).thenReturn(null);
        when(mockDrawer.getStoredItemCount()).thenThrow(new IllegalStateException("rt"));
        when(mockDrawer.getMaxCapacity()).thenThrow(new AssertionError("err"));
        when(mockDrawer.isEnabled()).thenReturn(false);
        when(mockDrawer.isSmallestUnit()).thenReturn(true, false);

        assertFalse(reflector.isEnabled(mockDrawer));
        assertTrue(reflector.isSmallestUnit(mockDrawer));
        assertFalse(reflector.isSmallestUnit(mockDrawer));
        FakeCompactingGroup.FakeFractionalDrawer nullStorageDrawer =
                new FakeCompactingGroup.FakeFractionalDrawer(null, 0);
        Object dummyGroup = new Object();
        assertSame(dummyGroup, reflector.getFractionalPoolKey(dummyGroup, 0, nullStorageDrawer));
        assertTrue(reflector.getStoredItemPrototype(mockDrawer).isEmpty());
        assertSame(mockDrawer, reflector.setStoredItem(mockDrawer, ItemStack.EMPTY));
        assertThrows(IllegalStateException.class, () -> reflector.getStoredItemCount(mockDrawer));
        assertThrows(AssertionError.class, () -> reflector.getMaxCapacity(mockDrawer));
    }

    public static final class FakeSlave {
        private final FakeControllerGroup ctrl;
        FakeSlave(FakeControllerGroup ctrl) { this.ctrl = ctrl; }
        public FakeControllerGroup getController() { return ctrl; }
    }

    public static final class FakeMainConfig { public static FakeCfg config; }
    public static final class FakeCfg { public final FakeCache cache; FakeCfg(FakeCache c) { this.cache = c; } }
    public static final class FakeCache { public final Object enableItemConversion; FakeCache(Object v) { this.enableItemConversion = v; } }
    public static final class BadCapHolder { public static final Object DRAWER_ATTRIBUTES_CAPABILITY = "not-a-cap"; }
    enum OtherEnum { UNRELATED }

    private static final class NullCapGroup implements FakeIDrawerGroup, ICapabilityProvider {
        @Override public int getDrawerCount() { return 0; }
        @NotNull @Override public FakeIDrawer getDrawer(int slot) { throw new IndexOutOfBoundsException(); }
        @Override public int[] getAccessibleDrawerSlots() { return null; }
        @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return false; }
        @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return null; }
    }
}
