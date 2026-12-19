package gregtech.common.covers.filter.readers;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleFluidFilterReaderTest {

    private static IModuleManager prevModules;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("gt_issue12_sffr_a");
        fluidB = RecipeUnitTestFixtures.testFluid("gt_issue12_sffr_b");
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void capacityAmountsAndTransferRateChangesStayConsistent() {
        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 2);
        assertFalse(reader.shouldShowAmount());
        assertEquals(1000, reader.getCapacity());
        assertSame(reader.getFluidTank(0), reader.getFluidTank(0));

        reader.setMaxTransferRate(2000);
        assertTrue(reader.shouldShowAmount());
        assertEquals(2000, reader.getFluidTank(0).getCapacity());
        reader.getFluidTank(0).setFluid(new FluidStack(fluidA, 1500));
        assertNotNull(reader.getFluidTank(0).getInfo());

        reader.setFluidAmounts(700);
        assertEquals(700, reader.getFluidStack(0).amount);
        assertNull(reader.getFluidStack(1));
        reader.setMaxTransferRate(400);
        assertEquals(400, reader.getFluidStack(0).amount);
        assertEquals(400, reader.getCapacity());
        reader.setFluidAmounts(0);
        assertTrue(reader.getFluidTank(0).isEmpty());
    }

    @Test
    void fillHandlesNullCapacityZeroOverwriteAndUnregisteredFluid() {
        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 1);
        SimpleFluidFilterReader.WritableFluidTank tank = reader.getFluidTank(0);

        assertEquals(0, tank.fill(null, true));
        assertEquals(0, tank.fill(new FluidStack(fluidA, 0), true));
        assertEquals(1, tank.fill(new FluidStack(fluidA, 500), false));
        assertTrue(tank.isEmpty());
        assertEquals(1, tank.fill(new FluidStack(fluidA, 500), true));
        assertEquals(0, tank.fill(new FluidStack(fluidA, 500), true));

        reader.setMaxTransferRate(500);
        assertEquals(499, tank.fill(new FluidStack(fluidA, 1000), true));
        assertEquals(0, tank.fill(new FluidStack(fluidA, 10), true));
        assertEquals(250, tank.fill(new FluidStack(fluidB, 250), true));
        assertEquals(fluidB, tank.getFluid().getFluid());

        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("FluidName", "no_such_fluid_gt12");
        bad.setInteger("Amount", 100);
        reader.getInventoryNbt().getCompoundTagAt(0).setTag("Fluid", bad);
        assertEquals(100, tank.fill(new FluidStack(fluidA, 100), true));

        reader.setCapacity(0);
        assertEquals(0, tank.fill(new FluidStack(fluidA, 100), true));
    }

    @Test
    void drainReturnsDrainedAmountAndRespectsSimulate() {
        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 1);
        reader.setMaxTransferRate(1000);
        SimpleFluidFilterReader.WritableFluidTank tank = reader.getFluidTank(0);
        assertNull(tank.drain(100, true));

        tank.setFluid(new FluidStack(fluidA, 600));
        FluidStack sim = tank.drain(250, false);
        assertEquals(250, sim.amount);
        assertEquals(600, tank.getFluidAmount());

        FluidStack partial = tank.drain(250, true);
        assertEquals(250, partial.amount);
        assertEquals(350, tank.getFluidAmount());

        FluidStack rest = tank.drain(500, true);
        assertEquals(350, rest.amount);
        assertTrue(tank.isEmpty());
    }

    @Test
    void drainGuardsNonPositiveUnregisteredAndZeroAmountTags() {
        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 1);
        reader.setMaxTransferRate(1000);
        SimpleFluidFilterReader.WritableFluidTank tank = reader.getFluidTank(0);
        tank.setFluid(new FluidStack(fluidA, 600));
        assertNull(tank.drain(0, true));
        assertNull(tank.drain(-10, true));

        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("FluidName", "no_such_fluid_gt12");
        bad.setInteger("Amount", 50);
        reader.getInventoryNbt().getCompoundTagAt(0).setTag("Fluid", bad);
        assertNull(tank.drain(50, true));

        NBTTagCompound zero = new FluidStack(fluidA, 1).writeToNBT(new NBTTagCompound());
        zero.setInteger("Amount", 0);
        reader.getInventoryNbt().getCompoundTagAt(0).setTag("Fluid", zero);
        assertNull(tank.drain(50, true));
    }

    @Test
    void handleLegacyNbtLoadsValidSlotAndIgnoresOutOfBoundsSlot() {
        NBTTagList list = new NBTTagList();
        NBTTagCompound valid = new FluidStack(fluidA, 321).writeToNBT(new NBTTagCompound());
        valid.setInteger("Slot", 0);
        list.appendTag(valid);

        NBTTagCompound oob = new FluidStack(fluidB, 111).writeToNBT(new NBTTagCompound());
        oob.setInteger("Slot", 5);
        list.appendTag(oob);

        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("FluidName", "no_such_fluid_gt12");
        unknown.setInteger("Amount", 10);
        unknown.setInteger("Slot", 0);
        list.appendTag(unknown);

        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setTag(SimpleFluidFilterReader.LEGACY_FLUIDFILTER_KEY, list);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(BaseFilterReader.KEY_LEGACY_FILTER, legacyFilter);

        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 2);
        reader.handleLegacyNBT(root);
        assertEquals(fluidA, reader.getFluidStack(0).getFluid());
        assertEquals(321, reader.getFluidStack(0).amount);
        assertNull(reader.getFluidStack(1));
    }
}
