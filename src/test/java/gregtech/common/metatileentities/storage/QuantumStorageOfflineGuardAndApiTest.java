package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IFilteredFluidContainer;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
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
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
