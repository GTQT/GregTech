package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IFilter;
import gregtech.api.capability.IFilteredFluidContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageOfflineGuardAndApiTest {

    private static final BlockPos POS = new BlockPos(16, 64, 0);
    private QuantumTestWorld world;

    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void exportEnergyHatchUnloadGuardsContainerAndCapabilityWhilePreservingNbt() {
        var hatch = new MetaTileEntityEnergyHatch(
                new ResourceLocation("gregtech", "test_export_energy_hatch"), 1, 2, true);
        hatch.getEnergyContainer().setEnergyStored(4096L);
        TestHolder holder = world.place(POS, hatch);
        EnumFacing front = hatch.getFrontFacing();
        IEnergyContainer cached = hatch.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, front);
        assertNotNull(cached);
        assertTrue(cached.outputsEnergy(front));
        assertEquals(4096L, cached.getEnergyStored());

        world.fireChunkUnload(1, 0);
        assertFalse(holder.isInvalid());
        assertNull(hatch.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null));
        assertNull(hatch.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, front));
        assertFalse(cached.inputsEnergy(front) || cached.outputsEnergy(front));
        assertEquals(0L, cached.getEnergyStored() + cached.getEnergyCapacity() + cached.getEnergyCanBeInserted());
        assertEquals(0L, cached.acceptEnergyFromNetwork(front, 32L, 1L) + cached.changeEnergy(-512L));

        NBTTagCompound saved = hatch.writeToNBT(new NBTTagCompound());
        var reloaded = new MetaTileEntityEnergyHatch(
                new ResourceLocation("gregtech", "test_export_energy_hatch"), 1, 2, true);
        reloaded.readFromNBT(saved);
        assertEquals(4096L, reloaded.getEnergyContainer().getEnergyStored());
    }

    @Test
    void defaultQuantumStorageIsQuantumOnlineFollowsHolderValidity() {
        var storage = new DefaultOnlineQuantumStorage();
        assertFalse(storage.isQuantumOnline());

        TestHolder holder = world.place(POS, storage);
        assertTrue(storage.isQuantumOnline());

        holder.invalidate();
        assertFalse(storage.isQuantumOnline());

        holder.validate();
        assertTrue(storage.isQuantumOnline());
    }

    @Test
    void quantumTankFullNonVoidingZeroFillSkipsLockAndDirtyWhileVoidingLocks() {
        Fluid water = RecipeUnitTestFixtures.testFluid("qtank_zero_fill_water");
        Fluid lava = RecipeUnitTestFixtures.testFluid("qtank_zero_fill_lava");
        var tank = new MetaTileEntityQuantumTank(new ResourceLocation("gregtech", "test_zero_fill_tank"), 1, 1000);
        world.place(POS, tank);
        IFluidHandler handler = tank.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(handler);
        tank.setLocked(true);
        ((FluidTank) tank.getTypeValue()).setFluid(new FluidStack(water, 1000));
        world.resetDirtyCounts();

        assertEquals(0, handler.fill(new FluidStack(water, 500), true));
        assertEquals(0, world.dirtyCount(POS));
        assertFalse(tank.writeToNBT(new NBTTagCompound()).hasKey("LockedFluid"));
        assertTrue(((IFilteredFluidContainer) tank.getTypeValue()).getFilter().test(new FluidStack(lava, 1)));

        tank.setVoiding(true);
        world.resetDirtyCounts();
        assertEquals(500, handler.fill(new FluidStack(water, 500), true));
        assertEquals(1, world.dirtyCount(POS));
        assertTrue(tank.writeToNBT(new NBTTagCompound()).hasKey("LockedFluid"));
        assertFalse(((IFilteredFluidContainer) tank.getTypeValue()).getFilter().test(new FluidStack(lava, 1)));
    }

    @Test
    void guardedTankEntryFilterDelegatesOnlineAndRevokesOnUnload() {
        Fluid water = RecipeUnitTestFixtures.testFluid("guarded_filter_water");
        Fluid lava = RecipeUnitTestFixtures.testFluid("guarded_filter_lava");
        BlockPos ctrlPos = new BlockPos(15, 64, 0);
        var controller = QuantumStorageTestHarness.newController();
        var tank = QuantumStorageTestHarness.newTank();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.east(), tank);
        controller.onPlacement(null); ctrlHolder.setTimer(0L); controller.update();
        var ctrlFluids = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluids);
        assertEquals(1000, ctrlFluids.fill(new FluidStack(water, 1000), true));
        tank.setLocked(true);

        IMultipleTankHandler.ITankEntry entry = ctrlFluids.getTankAt(0);
        IFilter<FluidStack> filter = entry.getFilter();
        assertNotNull(filter); assertSame(filter, entry.getFilter()); assertNotSame(tank.getTypeValue(), filter);
        assertFalse(filter instanceof IFluidTank || filter instanceof IMultipleTankHandler.ITankEntry);
        assertTrue(filter.test(new FluidStack(water, 1)) && !filter.test(new FluidStack(lava, 1)));
        assertEquals(IFilter.whitelistPriority(1), filter.getPriority());

        world.fireChunkUnload(1, 0); world.evictChunk(1, 0); world.failOnUnloadedAccess = true;
        assertNull(entry.getFilter());
        assertFalse(filter.test(new FluidStack(water, 1)));
        assertEquals(IFilter.noPriority(), filter.getPriority());
    }

    @Test
    void guardedTankFilterStopsDelegatingAfterRevocation() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("guarded_filter_delegate_water"), 1);
        FluidStack lava = new FluidStack(RecipeUnitTestFixtures.testFluid("guarded_filter_delegate_lava"), 1);
        AtomicInteger filterCalls = new AtomicInteger();
        IFilter<FluidStack> rawFilter = new IFilter<>() {
            @Override public boolean test(FluidStack s) { filterCalls.incrementAndGet(); return s.isFluidEqual(water); }
            @Override public int getPriority() { filterCalls.incrementAndGet(); return IFilter.whitelistPriority(1); }
        };
        var filtered = new FilteredFluidHandler(1000).setFilter(rawFilter);
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicInteger gen = new AtomicInteger(1);
        AtomicReference<IMultipleTankHandler> delegate = new AtomicReference<>(new FluidTankList(false, filtered));
        var entry = new GuardedMultipleTankHandler(active::get, gen::get, delegate::get).getTankAt(0);
        IFilter<FluidStack> filter = entry.getFilter();
        assertNotNull(filter); assertNotSame(rawFilter, filter);
        assertTrue(filter.test(water) && !filter.test(lava));
        assertEquals(IFilter.whitelistPriority(1), filter.getPriority());

        delegate.set(new FluidTankList(false, new FluidTank(1000))); filterCalls.set(0);
        assertNull(entry.getFilter()); assertTrue(filter.test(lava));
        assertEquals(IFilter.noPriority(), filter.getPriority());

        delegate.set(new FluidTankList(false, filtered)); active.set(false);
        assertNull(entry.getFilter()); assertFalse(filter.test(water));
        assertEquals(IFilter.noPriority(), filter.getPriority());
        active.set(true); gen.incrementAndGet();
        assertFalse(filter.test(water)); assertEquals(IFilter.noPriority(), filter.getPriority());
        assertEquals(0, filterCalls.get());
    }

    private static final class DefaultOnlineQuantumStorage extends MetaTileEntity implements IQuantumStorage<Void> {
        private BlockPos controllerPos;
        private DefaultOnlineQuantumStorage() { super(new ResourceLocation("gregtech", "test_default_online_storage")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new DefaultOnlineQuantumStorage(); }
        @Override public Type getType() { return Type.EXTENDER; }
        @Override public void setConnected(IQuantumController controller) { this.controllerPos = controller.getPos(); }
        @Override public void setDisconnected() { this.controllerPos = null; }
        @Override public BlockPos getControllerPos() { return controllerPos; }
        @Override public @Nullable IQuantumController getQuantumController() { return null; }
        @Override public Void getTypeValue() { return null; }
    }
}
