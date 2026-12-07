package gregtech.common.covers;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class CoverFluidRegulatorTransferTest {

    private static IModuleManager previousModuleManager;
    private static Fluid waterFluid;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        waterFluid = RecipeUnitTestFixtures.testFluid("gt_unit_regulator_water");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void fallbackTankPropertyReturnsDefensiveCopy() {
        FluidStack backing = new FluidStack(waterFluid, 4000);
        IFluidTank rawTank = Mockito.mock(IFluidTank.class);
        Mockito.when(rawTank.getFluid()).thenReturn(backing);
        Mockito.when(rawTank.getCapacity()).thenReturn(16000);

        FluidTankList tankList = new FluidTankList(false, rawTank);
        IFluidTankProperties[] props = tankList.getTankProperties();
        FluidStack reported = props[0].getContents();

        assertNotNull(reported);
        assertNotSame(backing, reported);
        reported.amount = 1;
        assertEquals(4000, backing.amount);
    }

    @Test
    void collectDistinctFluidsSumsAcrossIntOverflowAndDistinguishesNbt() {
        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setInteger("grade", 1);
        FluidStack hugeA = new FluidStack(waterFluid, Integer.MAX_VALUE);
        FluidStack hugeB = new FluidStack(waterFluid, Integer.MAX_VALUE);
        FluidStack tagged = new FluidStack(waterFluid, 500, tagA);

        IFluidTankProperties propA = stubDrainableProperty(hugeA);
        IFluidTankProperties propB = stubDrainableProperty(hugeB);
        IFluidTankProperties propTagged = stubDrainableProperty(tagged);

        IFluidHandler handler = Mockito.mock(IFluidHandler.class);
        Mockito.when(handler.getTankProperties()).thenReturn(new IFluidTankProperties[] { propA, propB, propTagged });

        Object2LongMap<FluidStack> totals = CoverFluidRegulator.collectDistinctFluids(
                handler, IFluidTankProperties::canDrain, fluid -> true);
        hugeA.amount = 1;

        assertEquals(2, totals.size());
        assertEquals(2L * Integer.MAX_VALUE, totals.getLong(new FluidStack(waterFluid, 1)));
        assertEquals(500L, totals.getLong(new FluidStack(waterFluid, 1, tagA)));
    }

    private static IFluidTankProperties stubDrainableProperty(FluidStack contents) {
        IFluidTankProperties prop = Mockito.mock(IFluidTankProperties.class);
        Mockito.when(prop.canDrain()).thenReturn(true);
        Mockito.when(prop.getContents()).thenReturn(contents);
        return prop;
    }
}
