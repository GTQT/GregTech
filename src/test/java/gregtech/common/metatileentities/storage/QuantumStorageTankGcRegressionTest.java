package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageTankGcRegressionTest {

    private final QuantumTestWorld world = new QuantumTestWorld();

    @AfterEach
    void tearDown() {
        world.cleanup();
    }

    @Test
    void quantumTankUnloadAllowsGcEvenWithRetainedGuardedHandlersEntriesAndProperties() throws InterruptedException {
        TankGcFixture fixture = buildTankGcFixture(false, "tank_gc_water");
        world.fireChunkUnload(1, 0);
        world.evictChunk(1, 0);
        awaitGc(fixture.tankRef, fixture.holderRef);
        assertNull(fixture.tankRef.get());
        assertNull(fixture.holderRef.get());
        assertRevoked(fixture);
    }

    @Test
    void multiTankUnloadAllowsGcEvenWithRetainedGuardedHandlersEntriesAndProperties() throws InterruptedException {
        TankGcFixture fixture = buildTankGcFixture(true, "multitank_gc_water");
        world.fireChunkUnload(1, 0);
        world.evictChunk(1, 0);
        awaitGc(fixture.tankRef, fixture.holderRef);
        assertNull(fixture.tankRef.get());
        assertNull(fixture.holderRef.get());
        assertRevoked(fixture);
    }

    @Test
    void guardedTankEntryAndPropertyReturnEmptyValuesWhenInactiveOrOutOfBounds() {
        Fluid steam = RecipeUnitTestFixtures.testFluid("guarded_oob_steam");
        FluidTank tank0 = new FluidTank(new FluidStack(steam, 500), 1000);
        FluidTank tank1 = new FluidTank(new FluidStack(steam, 800), 2000);
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicReference<IMultipleTankHandler> delegate = new AtomicReference<>(new FluidTankList(false, tank0, tank1));
        var guarded = new GuardedMultipleTankHandler(active::get, () -> 1, delegate::get);
        IMultipleTankHandler.ITankEntry entry1 = guarded.getTankAt(1);
        IFluidTankProperties topProp1 = guarded.getTankProperties()[1];
        IFluidTankProperties entryProp1 = entry1.getTankProperties()[0];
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
        assertEquals(0, guarded.getTanks() + guarded.getTankProperties().length);
        assertTrue(guarded.getFluidTanks().isEmpty());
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

    private static void awaitGc(WeakReference<?> refA, WeakReference<?> refB) throws InterruptedException {
        for (int i = 0; i < 40 && (refA.get() != null || refB.get() != null); i++) {
            System.gc();
            Thread.sleep(10L);
        }
    }

    private static void assertRevoked(TankGcFixture f) {
        assertEquals(0, f.ctrlFluids.getTanks() + f.proxyFluids.getTanks());
        assertEquals(0, f.ctrlFluids.getTankProperties().length + f.proxyFluids.getTankProperties().length);
        assertNull(f.ctrlEntry.getFluid());
        assertEquals(0, f.ctrlEntry.getTankProperties().length);
        assertNull(f.proxyEntry.drain(100, true));
        for (IFluidTankProperties prop : f.props) {
            assertNull(prop.getContents());
            assertEquals(0, prop.getCapacity());
            assertFalse(prop.canFill() || prop.canDrain());
        }
    }

    private TankGcFixture buildTankGcFixture(boolean multiTank, String fluidName) {
        BlockPos ctrlPos = new BlockPos(15, 64, 0);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        MetaTileEntity storage = multiTank ? QuantumStorageTestHarness.newMultiTank() : QuantumStorageTestHarness.newTank();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.south(), proxy);
        TestHolder tankHolder = world.place(ctrlPos.east(), storage);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        var ctrlFluids = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        var proxyFluids = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluids);
        assertNotNull(proxyFluids);
        assertEquals(1000, ctrlFluids.fill(new FluidStack(RecipeUnitTestFixtures.testFluid(fluidName), 1000), true));
        IMultipleTankHandler.ITankEntry ctrlEntry = ctrlFluids.getTankAt(0), proxyEntry = proxyFluids.getTankAt(0);
        IFluidTankProperties[] props = {
                ctrlFluids.getTankProperties()[0], ctrlEntry.getTankProperties()[0],
                proxyFluids.getTankProperties()[0], proxyEntry.getTankProperties()[0]
        };
        return new TankGcFixture(controller, proxy, ctrlFluids, proxyFluids, ctrlEntry, proxyEntry,
                props, new WeakReference<>(storage), new WeakReference<>(tankHolder));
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
        @Override public IFluidTankProperties[] getTankProperties() {
            getTankPropertiesCalls++;
            return returnNullProps ? null : delegate.getTankProperties();
        }
        @Override public int fill(FluidStack resource, boolean doFill) { return delegate.fill(resource, doFill); }
        @Override public FluidStack drain(FluidStack resource, boolean doDrain) { return delegate.drain(resource, doDrain); }
        @Override public FluidStack drain(int maxDrain, boolean doDrain) { return delegate.drain(maxDrain, doDrain); }
    }

    private static final class TankGcFixture {
        final MetaTileEntityQuantumStorageController controller;
        final MetaTileEntityQuantumProxy proxy;
        final IMultipleTankHandler ctrlFluids, proxyFluids;
        final IMultipleTankHandler.ITankEntry ctrlEntry, proxyEntry;
        final IFluidTankProperties[] props;
        final WeakReference<MetaTileEntity> tankRef;
        final WeakReference<TestHolder> holderRef;
        private TankGcFixture(MetaTileEntityQuantumStorageController c, MetaTileEntityQuantumProxy p,
                              IMultipleTankHandler cf, IMultipleTankHandler pf, IMultipleTankHandler.ITankEntry ce,
                              IMultipleTankHandler.ITankEntry pe, IFluidTankProperties[] props,
                              WeakReference<MetaTileEntity> tr, WeakReference<TestHolder> hr) {
            this.controller = c; this.proxy = p; this.ctrlFluids = cf; this.proxyFluids = pf;
            this.ctrlEntry = ce; this.proxyEntry = pe; this.props = props; this.tankRef = tr; this.holderRef = hr;
        }
    }
}
