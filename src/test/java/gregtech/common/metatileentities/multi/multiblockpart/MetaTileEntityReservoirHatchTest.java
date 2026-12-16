package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityReservoirHatchTest {

    private static final int FULL_WATER = 2_000_000_000;

    private static Capability<IFluidHandler> previousFluidCap;
    private static Capability<IFluidHandlerItem> previousItemFluidCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpCapabilities() {
        previousFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDownCapabilities() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = previousFluidCap;
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    @Test
    void fullDrainIsolatesOtherAndNewHatchesAndRefillsOnCycle() {
        World world = new HeadlessServerWorld();
        TestReservoirHatch hatchA = new TestReservoirHatch(world, "reservoir_full_a");
        TestReservoirHatch hatchB = new TestReservoirHatch(world, "reservoir_full_b");
        IFluidHandler handlerA = fluidHandler(hatchA);

        FluidStack drained = handlerA.drain(FULL_WATER, true);
        assertNotNull(drained);
        assertSame(FluidRegistry.WATER, drained.getFluid());
        assertEquals(FULL_WATER, drained.amount);
        assertEquals(0, tankOf(hatchA).getFluidAmount());
        assertFullWater(hatchB);

        TestReservoirHatch hatchC = new TestReservoirHatch(world, "reservoir_full_c");
        assertFullWater(hatchC);

        hatchA.getNotifiedFluidInputList().clear();
        hatchA.tickAt(20L);
        assertFullWater(hatchA);
        assertTrue(hatchA.getNotifiedFluidInputList().contains(handlerA));
        assertFullWater(hatchB);
        assertFullWater(hatchC);
    }

    @Test
    void partialDrainIsolatesOtherHatchAndRefillsOnCycle() {
        World world = new HeadlessServerWorld();
        TestReservoirHatch hatchA = new TestReservoirHatch(world, "reservoir_part_a");
        TestReservoirHatch hatchB = new TestReservoirHatch(world, "reservoir_part_b");
        IFluidHandler handlerA = fluidHandler(hatchA);

        FluidStack drained = handlerA.drain(1_000, true);
        assertNotNull(drained);
        assertSame(FluidRegistry.WATER, drained.getFluid());
        assertEquals(1_000, drained.amount);
        assertEquals(FULL_WATER - 1_000, tankOf(hatchA).getFluidAmount());
        assertFullWater(hatchB);

        hatchA.getNotifiedFluidInputList().clear();
        hatchA.tickAt(20L);
        assertFullWater(hatchA);
        assertTrue(hatchA.getNotifiedFluidInputList().contains(handlerA));
        assertFullWater(hatchB);
    }

    @Test
    void externalFillIsRejectedWhenFullPartiallyDrainedAndEmpty() {
        World world = new HeadlessServerWorld();
        TestReservoirHatch hatch = new TestReservoirHatch(world, "reservoir_fill_reject");
        IFluidHandler handler = fluidHandler(hatch);

        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.WATER, 1_000), true));
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.LAVA, 1_000), true));
        assertNull(handler.drain(new FluidStack(FluidRegistry.LAVA, 1_000), true));
        assertFullWater(hatch);

        assertNotNull(handler.drain(1_000, true));
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.WATER, 1_000), true));
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.LAVA, 1_000), true));
        assertEquals(FULL_WATER - 1_000, tankOf(hatch).getFluidAmount());

        assertNotNull(handler.drain(FULL_WATER, true));
        assertEquals(0, tankOf(hatch).getFluidAmount());
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.WATER, 1_000), true));
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.LAVA, 1_000), true));
        assertNull(tankOf(hatch).getFluid());

        hatch.tickAt(20L);
        assertFullWater(hatch);
    }

    private static IFluidHandler fluidHandler(MetaTileEntityReservoirHatch hatch) {
        IFluidHandler handler = hatch.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH);
        assertNotNull(handler);
        return handler;
    }

    private static IFluidTank tankOf(MetaTileEntityReservoirHatch hatch) {
        return hatch.getImportFluids().getTankAt(0);
    }

    private static void assertFullWater(MetaTileEntityReservoirHatch hatch) {
        FluidStack fluid = tankOf(hatch).getFluid();
        assertNotNull(fluid);
        assertSame(FluidRegistry.WATER, fluid.getFluid());
        assertEquals(FULL_WATER, fluid.amount);
    }

    private static final class TestReservoirHatch extends MetaTileEntityReservoirHatch {

        private final World world;
        private long timer;

        private TestReservoirHatch(World world, String name) {
            super(new ResourceLocation("gregtech", name));
            this.world = world;
        }

        private void tickAt(long offsetTimer) {
            this.timer = offsetTimer;
            update();
        }

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public long getOffsetTimer() {
            return timer;
        }

        @Override
        public boolean isValid() {
            return true;
        }
    }
}
