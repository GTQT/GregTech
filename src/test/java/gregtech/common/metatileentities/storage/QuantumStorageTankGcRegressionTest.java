package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageTankGcRegressionTest {

    private QuantumTestWorld world;

    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { if (world != null) world.cleanup(); }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void tankUnloadDetachesControllerBackingAndRevokesGuardedHandles(boolean multiTank) {
        BlockPos ctrlPos = new BlockPos(15, 64, 0);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        MetaTileEntity storage = multiTank ? QuantumStorageTestHarness.newMultiTank() : QuantumStorageTestHarness.newTank();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.south(), proxy);
        world.place(ctrlPos.east(), storage);
        controller.onPlacement(null); ctrlHolder.setTimer(0L); controller.update();
        var ctrlFluids = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        var proxyFluids = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluids); assertNotNull(proxyFluids);
        String fluidName = multiTank ? "multitank_revoke_water" : "tank_revoke_water";
        assertEquals(1000, ctrlFluids.fill(new FluidStack(RecipeUnitTestFixtures.testFluid(fluidName), 1000), true));
        IMultipleTankHandler.ITankEntry ctrlEntry = ctrlFluids.getTankAt(0), proxyEntry = proxyFluids.getTankAt(0);
        IFluidTankProperties[] props = {
                ctrlFluids.getTankProperties()[0], ctrlEntry.getTankProperties()[0],
                proxyFluids.getTankProperties()[0], proxyEntry.getTankProperties()[0]
        };
        int genBefore = controller.getHandlerGeneration();
        world.fireChunkUnload(1, 0); world.evictChunk(1, 0); world.failOnUnloadedAccess = true;

        assertSame(MetaTileEntityQuantumStorageController.EMPTY_TANK, controller.getBackingFluidHandler());
        assertNotEquals(genBefore, controller.getHandlerGeneration());
        assertRevoked(ctrlFluids, proxyFluids, ctrlEntry, proxyEntry, props);
        assertTrue(storage.writeToNBT(new NBTTagCompound()).hasKey(multiTank ? "FluidTanks" : "FluidInventory"));
    }

    @Test
    void guardedEntriesAndPropertiesReResolveByIndexWithoutRetainingOldTank() {
        Fluid water = RecipeUnitTestFixtures.testFluid("guarded_reresolve_water");
        Fluid lava = RecipeUnitTestFixtures.testFluid("guarded_reresolve_lava");
        var oldTank = new CountingFluidTank(new FluidStack(water, 500), 1000);
        var replacement = new CountingFluidTank(new FluidStack(lava, 2000), 4000);
        var gen = new AtomicInteger(1);
        var delegateCalls = new AtomicInteger();
        var delegate = new AtomicReference<IMultipleTankHandler>(new FluidTankList(false, oldTank));
        var guarded = new GuardedMultipleTankHandler(() -> true, gen::get, () -> {
            delegateCalls.incrementAndGet(); return delegate.get();
        });
        IMultipleTankHandler.ITankEntry entry = guarded.getTankAt(0);
        IFluidTankProperties topProp = guarded.getTankProperties()[0], entryProp = entry.getTankProperties()[0];
        assertEquals(500, entry.getFluidAmount());

        delegate.set(new FluidTankList(false, replacement)); oldTank.calls = 0;
        assertEquals(2000, entry.getFluidAmount());
        assertEquals(4000, topProp.getCapacity());
        assertEquals(2000, entryProp.getContents().amount);
        assertEquals(0, oldTank.calls);

        gen.incrementAndGet(); delegate.set(null); delegateCalls.set(0); replacement.calls = 0;
        assertNull(entry.getFluid());
        assertEquals(0, entry.getFluidAmount() + entry.getCapacity() + entry.getTankProperties().length);
        assertNull(topProp.getContents());
        assertFalse(topProp.canFill() || topProp.canDrain() || entryProp.getContents() != null);
        assertEquals(0, delegateCalls.get() + oldTank.calls + replacement.calls);
    }

    @Test
    void guardedTankEntryAndPropertyReturnEmptyValuesWhenInactiveOrOutOfBounds() {
        Fluid steam = RecipeUnitTestFixtures.testFluid("guarded_oob_steam");
        var tank0 = new CountingFluidTank(new FluidStack(steam, 500), 1000);
        var tank1 = new CountingFluidTank(new FluidStack(steam, 800), 2000);
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicReference<IMultipleTankHandler> delegate = new AtomicReference<>(new FluidTankList(false, tank0, tank1));
        var guarded = new GuardedMultipleTankHandler(active::get, () -> 1, delegate::get);
        IMultipleTankHandler.ITankEntry entry1 = guarded.getTankAt(1);
        IFluidTankProperties topProp1 = guarded.getTankProperties()[1], entryProp1 = entry1.getTankProperties()[0];
        assertEquals(800, entry1.getFluidAmount());
        assertEquals(2000, topProp1.getCapacity());

        delegate.set(new FluidTankList(false, tank0));
        assertNull(entry1.getFluid());
        assertEquals(0, entry1.getFluidAmount() + entry1.getCapacity() + entry1.getTankProperties().length);
        assertEquals(0, entry1.fill(new FluidStack(steam, 100), true));
        assertNull(entry1.drain(100, true));
        assertNull(topProp1.getContents());
        assertFalse(topProp1.canFill() || topProp1.canDrain() || entryProp1.getContents() != null);

        active.set(false);
        delegate.set(null);
        tank0.calls = 0;
        assertEquals(0, guarded.getTanks() + guarded.getTankProperties().length + guarded.fill(new FluidStack(steam, 100), true));
        assertTrue(guarded.getFluidTanks().isEmpty());
        assertNull(guarded.drain(100, true));
        assertEquals(0, tank0.calls);
    }

    @Test
    void cachedTopLevelTankPropertiesResolveWithoutRebuildingDelegateProperties() {
        Fluid oil = RecipeUnitTestFixtures.testFluid("guarded_cached_props_oil");
        var backing = new FluidTankList(false, new FluidTank(new FluidStack(oil, 400), 1000),
                new FluidTank(new FluidStack(oil, 600), 2000));
        var counting = new CountingPropertiesHandler(backing);
        var guarded = new GuardedMultipleTankHandler(() -> true, () -> 1, () -> counting);
        IFluidTankProperties[] props = guarded.getTankProperties();
        int callsAfterCache = counting.getTankPropertiesCalls;
        assertEquals(2, props.length);
        for (IFluidTankProperties prop : props) {
            assertNotNull(prop.getContents());
            assertTrue(prop.getCapacity() > 0 && prop.canFill() && prop.canDrain());
        }
        assertEquals(callsAfterCache, counting.getTankPropertiesCalls);
        assertEquals(2, guarded.getTankProperties().length);
        assertEquals(callsAfterCache, counting.getTankPropertiesCalls);
        counting.returnNullProps = true;
        assertEquals(0, new GuardedMultipleTankHandler(() -> true, () -> 2, () -> counting).getTankProperties().length);
    }

    private static void assertRevoked(IMultipleTankHandler ctrlFluids, IMultipleTankHandler proxyFluids,
                                      IMultipleTankHandler.ITankEntry ctrlEntry, IMultipleTankHandler.ITankEntry proxyEntry,
                                      IFluidTankProperties[] props) {
        assertEquals(0, ctrlFluids.getTanks() + proxyFluids.getTanks());
        assertEquals(0, ctrlFluids.getTankProperties().length + proxyFluids.getTankProperties().length);
        assertNull(ctrlEntry.getFluid());
        assertEquals(0, ctrlEntry.getTankProperties().length);
        assertNull(proxyEntry.drain(100, true));
        for (IFluidTankProperties prop : props) {
            assertNull(prop.getContents());
            assertEquals(0, prop.getCapacity());
            assertFalse(prop.canFill() || prop.canDrain());
        }
    }

    private static final class CountingFluidTank extends FluidTank {
        int calls;
        private CountingFluidTank(FluidStack fluid, int capacity) { super(fluid, capacity); }
        @Override public FluidStack getFluid() { calls++; return super.getFluid(); }
        @Override public int getFluidAmount() { calls++; return super.getFluidAmount(); }
        @Override public int getCapacity() { calls++; return super.getCapacity(); }
        @Override public IFluidTankProperties[] getTankProperties() { calls++; return super.getTankProperties(); }
        @Override public int fill(FluidStack r, boolean d) { calls++; return super.fill(r, d); }
        @Override public FluidStack drain(int m, boolean d) { calls++; return super.drain(m, d); }
    }

    private static final class CountingPropertiesHandler implements IMultipleTankHandler {
        private final IMultipleTankHandler delegate;
        int getTankPropertiesCalls;
        boolean returnNullProps;
        private CountingPropertiesHandler(IMultipleTankHandler delegate) { this.delegate = delegate; }
        @Override public @NotNull List<ITankEntry> getFluidTanks() { return delegate.getFluidTanks(); }
        @Override public int getTanks() { return delegate.getTanks(); }
        @Override public @NotNull ITankEntry getTankAt(int index) { return delegate.getTankAt(index); }
        @Override public boolean allowSameFluidFill() { return delegate.allowSameFluidFill(); }
        @Override public IFluidTankProperties[] getTankProperties() { getTankPropertiesCalls++; return returnNullProps ? null : delegate.getTankProperties(); }
        @Override public int fill(FluidStack r, boolean d) { return delegate.fill(r, d); }
        @Override public FluidStack drain(FluidStack r, boolean d) { return delegate.drain(r, d); }
        @Override public FluidStack drain(int m, boolean d) { return delegate.drain(m, d); }
    }
}
