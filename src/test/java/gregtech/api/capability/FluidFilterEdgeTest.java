package gregtech.api.capability;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.CommonFluidFilters;
import gregtech.api.capability.impl.MultiFluidFilter;
import gregtech.api.capability.impl.SingleFluidFilter;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidFilterEdgeTest {

    private static Fluid water;
    private static Fluid oil;
    private static Fluid steam;
    private static Fluid propane;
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
        water = RecipeUnitTestFixtures.testFluid("filter_edge_water");
        oil = RecipeUnitTestFixtures.testFluid("filter_edge_oil");
        steam = RecipeUnitTestFixtures.testFluid("filter_edge_steam");
        propane = RecipeUnitTestFixtures.testFluid("filter_edge_propane");
        prevDistilled = Materials.DistilledWater;
        prevSteam = Materials.Steam;
        prevButane = Materials.Butane;
        prevPropane = Materials.Propane;
        prevBoilerFluids = ConfigHolder.machines.boilerFluids;
        Materials.DistilledWater = stubMaterial(water);
        Materials.Steam = stubMaterial(steam);
        Materials.Butane = stubMaterial(oil);
        Materials.Propane = stubMaterial(propane);
        ConfigHolder.machines.boilerFluids = new String[] { "missing_boiler_fluid", "filter_edge_oil" };
    }

    @AfterAll
    static void restore() {
        ConfigHolder.machines.boilerFluids = prevBoilerFluids;
        Materials.Propane = prevPropane;
        Materials.Butane = prevButane;
        Materials.Steam = prevSteam;
        Materials.DistilledWater = prevDistilled;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void iFilterNegateInvertsTestAndPriorityAndExposesLikePriorities() {
        IFilter<FluidStack> custom = new IFilter<FluidStack>() {
            @Override
            public boolean test(FluidStack stack) {
                return stack.getFluid() == water;
            }

            @Override
            public int getPriority() {
                return 42;
            }
        };
        IFilter<FluidStack> negated = custom.negate();

        assertEquals(-42, negated.getPriority());
        assertFalse(negated.test(new FluidStack(water, 10)));
        assertTrue(negated.test(new FluidStack(oil, 10)));
        assertSame(custom, negated.negate());
        assertEquals(1000, IFilter.whitelistLikePriority());
        assertEquals(-1000, IFilter.blacklistLikePriority());
    }

    @Test
    void singleAndMultiFluidFiltersExposeModeGettersAndBlacklistNegate() {
        FluidStack waterStack = new FluidStack(water, 10);
        FluidStack oilStack = new FluidStack(oil, 10);
        SingleFluidFilter white = new SingleFluidFilter(waterStack, false);
        SingleFluidFilter black = new SingleFluidFilter(waterStack, true);

        assertSame(waterStack, white.getFluid());
        assertTrue(white.isWhitelist());
        assertFalse(white.isBlacklist());
        assertFalse(black.isWhitelist());
        assertTrue(black.isBlacklist());
        assertFalse(black.test(waterStack));
        assertTrue(black.test(oilStack));
        assertTrue(black.negate().test(waterStack));

        MultiFluidFilter emptyBlack = new MultiFluidFilter(true);
        assertFalse(emptyBlack.isWhitelist());
        assertTrue(emptyBlack.isBlacklist());
        assertEquals(IFilter.noPriority(), emptyBlack.getPriority());
        assertFalse(emptyBlack.negate().test(waterStack));
    }

    @Test
    void commonFluidFiltersExposePrioritiesAndRejectNbtTaggedOrUnknownFluids() {
        FluidStack taggedSteam = new FluidStack(steam, 10, new NBTTagCompound());
        FluidStack taggedWater = new FluidStack(FluidRegistry.WATER, 10, new NBTTagCompound());

        assertEquals(IFilter.noPriority(), CommonFluidFilters.ALLOW_ALL.getPriority());
        assertEquals(IFilter.noPriority(), CommonFluidFilters.DISALLOW_ALL.getPriority());
        assertEquals(IFilter.whitelistLikePriority(), CommonFluidFilters.BOILER_FLUID.getPriority());
        assertEquals(IFilter.whitelistPriority(1), CommonFluidFilters.STEAM.getPriority());
        assertEquals(IFilter.whitelistPriority(2), CommonFluidFilters.LIGHTER_FUEL.getPriority());

        assertTrue(CommonFluidFilters.BOILER_FLUID.test(new FluidStack(FluidRegistry.WATER, 10)));
        assertTrue(CommonFluidFilters.BOILER_FLUID.test(new FluidStack(water, 10)));
        assertTrue(CommonFluidFilters.BOILER_FLUID.test(new FluidStack(oil, 10)));
        assertFalse(CommonFluidFilters.BOILER_FLUID.test(new FluidStack(steam, 10)));
        assertFalse(CommonFluidFilters.BOILER_FLUID.test(taggedWater));
        assertTrue(CommonFluidFilters.LIGHTER_FUEL.test(new FluidStack(propane, 10)));
        assertFalse(CommonFluidFilters.LIGHTER_FUEL.test(new FluidStack(steam, 10)));
        assertFalse(CommonFluidFilters.matchesFluid(taggedSteam, Materials.Steam));
        assertFalse(CommonFluidFilters.matchesFluid(taggedWater, FluidRegistry.WATER));
    }

    private static Material stubMaterial(Fluid fluid) {
        Material mat = mock(Material.class);
        when(mat.getFluid()).thenReturn(fluid);
        return mat;
    }
}
