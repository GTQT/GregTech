package gregtech.api.capability;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.CommonFluidFilters;
import gregtech.api.capability.impl.MultiFluidFilter;
import gregtech.api.capability.impl.SingleFluidFilter;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidFilterContractTest {

    private static Fluid water;
    private static Fluid oil;
    private static Fluid steam;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static Material prevDistilled;
    private static Material prevSteam;
    private static Material prevButane;
    private static Material prevPropane;
    private static String[] prevBoilerFluids;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        water = RecipeUnitTestFixtures.testFluid("filter_contract_water");
        oil = RecipeUnitTestFixtures.testFluid("filter_contract_oil");
        steam = RecipeUnitTestFixtures.testFluid("filter_contract_steam");
        prevDistilled = Materials.DistilledWater;
        prevSteam = Materials.Steam;
        prevButane = Materials.Butane;
        prevPropane = Materials.Propane;
        prevBoilerFluids = ConfigHolder.machines.boilerFluids;
        Materials.DistilledWater = stubMaterial(water);
        Materials.Steam = stubMaterial(steam);
        Materials.Butane = stubMaterial(oil);
        Materials.Propane = stubMaterial(water);
        ConfigHolder.machines.boilerFluids = new String[] { "filter_contract_oil" };
    }

    @AfterAll
    static void restore() {
        if (prevBoilerFluids != null) {
            Materials.DistilledWater = prevDistilled;
            Materials.Steam = prevSteam;
            Materials.Butane = prevButane;
            Materials.Propane = prevPropane;
            ConfigHolder.machines.boilerFluids = prevBoilerFluids;
        }
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void filterPrioritiesAndNegateKeepDocumentedOrdering() {
        IFilter<FluidStack> high = new SingleFluidFilter(new FluidStack(water, 1), false);
        IFilter<FluidStack> low = new SingleFluidFilter(new FluidStack(oil, 1), true);
        IFilter<FluidStack> none = stack -> true;

        assertEquals(0, none.getPriority());
        assertEquals(IFilter.whitelistPriority(1), high.getPriority());
        assertEquals(IFilter.blacklistPriority(1), low.getPriority());
        assertEquals(IFilter.firstPriority(), Integer.MAX_VALUE);
        assertEquals(IFilter.lastPriority(), Integer.MIN_VALUE + 1);
        assertEquals(IFilter.noPriority(), Integer.MIN_VALUE);
        assertTrue(IFilter.FILTER_COMPARATOR.compare(high, low) < 0);
        assertSame(none, none.negate().negate());
        assertFalse(none.negate().test(new FluidStack(water, 1)));
    }

    @Test
    void filteredFluidContainerComparatorHandlesNullContainersAndNullFilters() {
        IFilteredFluidContainer withFilter = () -> new SingleFluidFilter(new FluidStack(water, 1), false);
        IFilteredFluidContainer noFilter = () -> null;
        List<IFilteredFluidContainer> list = Arrays.asList(null, noFilter, withFilter);

        list.sort(IFilteredFluidContainer.COMPARATOR);
        assertSame(withFilter, list.get(0));
        assertSame(noFilter, list.get(1));
        assertSame(null, list.get(2));
    }

    @Test
    void multiFluidFilterChecksCandidateAndRespectsBlacklistAndEmpty() {
        FluidStack waterStack = new FluidStack(water, 100);
        FluidStack oilStack = new FluidStack(oil, 100);
        FluidStack steamStack = new FluidStack(steam, 100);
        MultiFluidFilter whitelist = new MultiFluidFilter(false, waterStack, null);
        MultiFluidFilter blacklist = new MultiFluidFilter(true, Collections.singletonList(oilStack));
        MultiFluidFilter emptyWhite = new MultiFluidFilter(false);
        MultiFluidFilter emptyBlack = new MultiFluidFilter(true);

        assertTrue(whitelist.isWhitelist());
        assertFalse(whitelist.isBlacklist());
        assertTrue(whitelist.test(waterStack));
        assertFalse(whitelist.test(oilStack));
        assertFalse(blacklist.test(oilStack));
        assertTrue(blacklist.test(steamStack));
        assertFalse(emptyWhite.test(waterStack));
        assertTrue(emptyBlack.test(waterStack));
        assertEquals(IFilter.noPriority(), emptyWhite.getPriority());
        assertEquals(IFilter.whitelistPriority(2), whitelist.getPriority());
        assertEquals(IFilter.blacklistPriority(1), blacklist.getPriority());
        assertFalse(whitelist.negate().test(waterStack));
        assertEquals(2, whitelist.getFluids().size());
        assertTrue(whitelist.toString().contains("MultiFluidFilter"));
    }

    @Test
    void singleFluidFilterAndCommonFluidFiltersMatchExpectedFluids() {
        FluidStack waterStack = new FluidStack(water, 10);
        FluidStack oilStack = new FluidStack(oil, 10);
        FluidStack steamStack = new FluidStack(steam, 10);
        SingleFluidFilter single = new SingleFluidFilter(waterStack, false);

        assertTrue(single.test(waterStack));
        assertFalse(single.test(oilStack));
        assertFalse(single.negate().test(waterStack));
        assertTrue(single.negate().test(oilStack));
        assertTrue(single.toString().contains("SingleFluidFilter"));

        assertTrue(CommonFluidFilters.ALLOW_ALL.test(oilStack));
        assertSame(CommonFluidFilters.DISALLOW_ALL, CommonFluidFilters.ALLOW_ALL.negate());
        assertFalse(CommonFluidFilters.DISALLOW_ALL.test(oilStack));
        assertSame(CommonFluidFilters.ALLOW_ALL, CommonFluidFilters.DISALLOW_ALL.negate());
        assertTrue(CommonFluidFilters.STEAM.test(steamStack));
        assertFalse(CommonFluidFilters.STEAM.test(waterStack));
        assertTrue(CommonFluidFilters.BOILER_FLUID.test(oilStack));
        assertTrue(CommonFluidFilters.LIGHTER_FUEL.test(oilStack));
        assertTrue(CommonFluidFilters.matchesFluid(new FluidStack(FluidRegistry.WATER, 1), FluidRegistry.WATER));
    }

    private static Material stubMaterial(Fluid fluid) {
        Material mat = mock(Material.class);
        when(mat.getFluid()).thenReturn(fluid);
        return mat;
    }
}
