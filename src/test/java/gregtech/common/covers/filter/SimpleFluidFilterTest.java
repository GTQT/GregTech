package gregtech.common.covers.filter;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleFluidFilterTest {

    private static IModuleManager prevModules;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("gt_issue12_sff_a");
        fluidB = RecipeUnitTestFixtures.testFluid("gt_issue12_sff_b");
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void whitelistAndBlacklistMatchFluidRespectBlacklistFlag() {
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        filter.setMaxTransferSize(2000);
        filter.getFilterReader().getFluidTank(1).setFluid(new FluidStack(fluidA, 500));
        FluidStack sampleA = new FluidStack(fluidA, 100);
        FluidStack sampleB = new FluidStack(fluidB, 100);

        assertEquals(IFilter.FilterType.FLUID, filter.getType());
        assertTrue(filter.testFluid(sampleA));
        assertFalse(filter.testFluid(sampleB));

        MatchResult hit = filter.matchFluid(sampleA);
        assertTrue(hit.isMatched());
        assertEquals(1, hit.getFilterIndex());
        assertNotNull(hit.getFluidStack());
        assertEquals(500, hit.getFluidStack().amount);
        assertFalse(filter.matchFluid(sampleB).isMatched());
        assertNull(filter.matchFluid(sampleB).getFluidStack());

        filter.setBlacklistFilter(true);
        assertFalse(filter.matchFluid(sampleA).isMatched());
        assertTrue(filter.matchFluid(sampleB).isMatched());
        assertFalse(filter.test(sampleA));
        assertTrue(filter.test(sampleB));
    }

    @Test
    void transferLimitAndConfigureFilterTanksWork() {
        AtomicInteger dirty = new AtomicInteger();
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        filter.setDirtyNotifiable(dirty::incrementAndGet);
        filter.setMaxTransferSize(5000);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(fluidA, 300));
        filter.getFilterReader().getFluidTank(2).setFluid(new FluidStack(fluidA, 750));

        assertEquals(750, filter.getTransferLimit(new FluidStack(fluidA, 100), 1000));
        assertEquals(0, filter.getTransferLimit(new FluidStack(fluidB, 100), 1000));

        filter.configureFilterTanks(1200);
        assertEquals(1200, filter.getFilterReader().getFluidStack(0).amount);
        assertEquals(1200, filter.getFilterReader().getFluidStack(2).amount);
        assertTrue(dirty.get() >= 1);

        filter.setBlacklistFilter(true);
        assertEquals(1500, filter.getTransferLimit(new FluidStack(fluidA, 100), 1500));
        assertEquals(1500, filter.getTransferLimit(new FluidStack(fluidB, 100), 1500));
    }
}
