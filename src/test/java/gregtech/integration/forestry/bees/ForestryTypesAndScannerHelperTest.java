package gregtech.integration.forestry.bees;

import gregtech.api.modules.IModuleManager;
import gregtech.integration.forestry.frames.GTFrameType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForestryTypesAndScannerHelperTest {

    private static IModuleManager prevModules;
    private static Fluid honey;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        honey = RecipeUnitTestFixtures.testFluid("forestry_scanner_honey");
        water = RecipeUnitTestFixtures.testFluid("forestry_scanner_water");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void dropTypeLookupHandlesValidAndOutOfBoundsMetaSafely() {
        assertSame(GTDropType.VALUES[0], GTDropType.getDrop(-1));
        assertSame(GTDropType.VALUES[0], GTDropType.getDrop(0));
        assertSame(GTDropType.VALUES[GTDropType.VALUES.length - 1],
                GTDropType.getDrop(GTDropType.VALUES.length - 1));
        assertSame(GTDropType.VALUES[0], GTDropType.getDrop(GTDropType.VALUES.length));
        assertSame(GTDropType.VALUES[0], GTDropType.getDrop(GTDropType.VALUES.length + 5));
    }

    @Test
    void frameTypesExposeExpectedModifiersAndEnvironmentalFlags() {
        assertEquals("Accelerated", GTFrameType.ACCELERATED.getName());
        assertEquals(175, GTFrameType.ACCELERATED.maxDamage);
        assertEquals(1.8f, GTFrameType.ACCELERATED.getProductionModifier(null, 1.0f), 1e-6f);
        assertEquals(5.0f, GTFrameType.MUTAGENIC.getMutationModifier(null, null, 1.0f), 1e-6f);
        assertEquals(3.0f, GTFrameType.WORKING.getLifespanModifier(null, null, 1.0f), 1e-6f);
        assertEquals(10.0f, GTFrameType.DECAYING.getGeneticDecay(null, 1.0f), 1e-6f);
        assertEquals(3.0f, GTFrameType.ARBORIST.getTerritoryModifier(null, 1.0f), 1e-6f);
        assertEquals(1.0f, GTFrameType.STABILIZING.getFloweringModifier(null, 1.0f), 1e-6f);

        for (GTFrameType frame : GTFrameType.values()) {
            assertFalse(frame.isSealed());
            assertFalse(frame.isSelfLighted());
            assertFalse(frame.isSunlightSimulated());
            assertFalse(frame.isHellish());
        }
    }

    @Test
    void scannerHelperChecksVoltageFluidPresenceAndNonEmptyStacks() {
        assertTrue(ForestryScannerHelper.isVoltageCompatible(30, 2, false));
        assertTrue(ForestryScannerHelper.isVoltageCompatible(2, 2, false));
        assertFalse(ForestryScannerHelper.isVoltageCompatible(1, 2, false));
        assertTrue(ForestryScannerHelper.isVoltageCompatible(2, 2, true));
        assertFalse(ForestryScannerHelper.isVoltageCompatible(30, 2, true));

        FluidStack req = new FluidStack(honey, 100);
        assertFalse(ForestryScannerHelper.hasRequiredFluid(null, req));
        assertFalse(ForestryScannerHelper.hasRequiredFluid(Collections.emptyList(), req));
        assertFalse(ForestryScannerHelper.hasRequiredFluid(Collections.singletonList(req), null));
        assertFalse(ForestryScannerHelper.hasRequiredFluid(
                Arrays.asList(null, new FluidStack(water, 500), new FluidStack(honey, 99)), req));
        assertTrue(ForestryScannerHelper.hasRequiredFluid(
                Arrays.asList(null, new FluidStack(water, 500), new FluidStack(honey, 100)), req));

        assertFalse(ForestryScannerHelper.isScannableStack(null));
        assertFalse(ForestryScannerHelper.isScannableStack(ItemStack.EMPTY));
        assertFalse(ForestryScannerHelper.isScannableStack(new ItemStack(Items.STICK, 0)));
        assertTrue(ForestryScannerHelper.isScannableStack(new ItemStack(Items.STICK, 1)));
    }
}
