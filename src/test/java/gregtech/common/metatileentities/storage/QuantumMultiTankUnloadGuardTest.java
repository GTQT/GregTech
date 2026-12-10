package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankUnloadGuardTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);
    private QuantumTestWorld world;

    @BeforeEach
    void setUp() {
        world = new QuantumTestWorld();
    }

    @AfterEach
    void tearDown() {
        if (world != null) world.cleanup();
    }

    @Test
    void multiTankUnloadBlocksCachedControllerProxyAndDirectHandles() {
        Fluid water = RecipeUnitTestFixtures.testFluid("quantum_multi_water");
        var controller = QuantumStorageTestHarness.newController();
        var multiTank = QuantumStorageTestHarness.newMultiTank();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), proxy);
        world.place(CTRL_POS.east(), multiTank);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        var ctrlFluid = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        var proxyFluid = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        IFluidHandler directFluid = multiTank.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluid);
        assertNotNull(proxyFluid);
        assertNotNull(directFluid);
        assertEquals(3000, ctrlFluid.fill(new FluidStack(water, 3000), true));
        IFluidTankProperties directProp = directFluid.getTankProperties()[0];
        world.fireChunkUnload(1, 0);
        multiTank.update();
        assertNull(multiTank.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
        assertEquals(0, directFluid.getTankProperties().length);
        assertNull(directFluid.drain(1000, true));
        assertEquals(0, directFluid.fill(new FluidStack(water, 500), true));
        assertNull(directProp.getContents());
        assertFalse(directProp.canFill() || directProp.canDrain());
        assertEquals(0, ctrlFluid.getTanks() + proxyFluid.getTanks());
    }

    @Test
    void multiTankUnloadPreservesAllStoredFluidsAcrossNbtRoundTrip() {
        Fluid water = RecipeUnitTestFixtures.testFluid("quantum_multi_nbt_water");
        Fluid lava = RecipeUnitTestFixtures.testFluid("quantum_multi_nbt_lava");
        var multiTank = QuantumStorageTestHarness.newMultiTank();
        world.place(CTRL_POS.east(), multiTank);
        assertEquals(3000, multiTank.getTypeValue().fill(new FluidStack(water, 3000), true));
        assertEquals(2000, multiTank.getTypeValue().fill(new FluidStack(lava, 2000), true));

        world.fireChunkUnload(1, 0);
        assertNull(multiTank.getTypeValue().getTankAt(0).getFluid());
        assertEquals(0, multiTank.getTypeValue().getTankAt(0).getFluidAmount());

        NBTTagCompound saved = multiTank.writeToNBT(new NBTTagCompound());
        var reloaded = QuantumStorageTestHarness.newMultiTank();
        reloaded.readFromNBT(saved);
        assertEquals(3000, reloaded.getTypeValue().getTankAt(0).getFluidAmount());
        assertEquals(2000, reloaded.getTypeValue().getTankAt(1).getFluidAmount());
    }

    @Test
    void multiTankPostRemovalWriteItemStackDataPreservesAllStoredFluids() {
        Fluid oil = RecipeUnitTestFixtures.testFluid("quantum_multi_drop_oil");
        Fluid gas = RecipeUnitTestFixtures.testFluid("quantum_multi_drop_gas");
        var multiTank = QuantumStorageTestHarness.newMultiTank();
        TestHolder holder = world.place(CTRL_POS.east(), multiTank);
        assertEquals(4000, multiTank.getTypeValue().fill(new FluidStack(oil, 4000), true));
        assertEquals(1500, multiTank.getTypeValue().fill(new FluidStack(gas, 1500), true));

        multiTank.onRemoval();
        holder.invalidate();
        assertNull(multiTank.getTypeValue().getTankAt(0).getFluid());
        assertEquals(0, multiTank.getTypeValue().getTankAt(0).getFluidAmount());

        NBTTagCompound dropTag = new NBTTagCompound();
        multiTank.writeItemStackData(dropTag);
        var restored = QuantumStorageTestHarness.newMultiTank();
        restored.initFromItemStackData(dropTag);
        assertEquals(4000, restored.getTypeValue().getTankAt(0).getFluidAmount());
        assertEquals(1500, restored.getTypeValue().getTankAt(1).getFluidAmount());
    }
}
