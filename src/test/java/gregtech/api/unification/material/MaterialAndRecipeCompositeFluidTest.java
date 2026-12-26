package gregtech.api.unification.material;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidPressure;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.FluidTemperature;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.util.EnumValidationResult;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaterialAndRecipeCompositeFluidTest {

    private static IModuleManager prevModules;
    private IMaterialRegistryManager prevManager;

    @BeforeAll
    static void initHeadless() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restoreHeadless() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry registry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(manager.canModifyMaterials()).thenReturn(true);
        Mockito.when(manager.getRegistry(Mockito.anyString())).thenReturn(registry);
        GregTechAPI.materialManager = manager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    @Test
    void existingFluidListOverloadsStoreCompositeFluidsAndSupportChainedModifiers() {
        Fluid hpHotGas = RecipeUnitTestFixtures.testFluid("ut_mrcf_hp_hot_gas");
        Fluid lpLiquid = RecipeUnitTestFixtures.testFluid("ut_mrcf_lp_liquid");
        Material mat = Material.builder(1, new ResourceLocation("test", "mrcf_existing"))
                .fluid(hpHotGas, Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS), FluidState.GAS)
                .temperature(FluidTemperature.HIGH)
                .fluid(lpLiquid, Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_PRESSURE),
                        FluidState.LIQUID, "test.tooltip.lp")
                .build();

        FluidProperty prop = mat.getProperty(PropertyKey.FLUID);
        assertEquals(Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE),
                prop.getPrimaryKeys());
        assertSame(hpHotGas, mat.getFluid(Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE)));
        assertSame(lpLiquid, mat.getFluid(Arrays.asList(FluidStorageKeys.LOW_PRESSURE, FluidStorageKeys.LIQUID)));

        Material.Builder bad = Material.builder(2, new ResourceLocation("test", "mrcf_invalid"));
        List<FluidStorageKey> keys = Collections.singletonList(FluidStorageKeys.GAS);
        assertThrows(IllegalArgumentException.class, () -> bad.fluid(null, keys, FluidState.GAS));
        assertThrows(IllegalArgumentException.class, () -> bad.fluid(hpHotGas, keys, (FluidState) null));
        assertThrows(IllegalArgumentException.class, () -> bad.fluid(hpHotGas, keys, FluidState.GAS, null));
    }

    @Test
    void materialGetFluidResolvesMultiKeyPrimaryAndOrderIndependentLookups() {
        Fluid hpHotGas = RecipeUnitTestFixtures.testFluid("ut_mrcf_primary_gas");
        Fluid coldLiq = RecipeUnitTestFixtures.testFluid("ut_mrcf_cold_liq");
        Material mat = Material.builder(3, new ResourceLocation("test", "mrcf_lookup"))
                .fluid(hpHotGas, FluidStorageKeys.GAS, FluidState.GAS)
                .temperature(FluidTemperature.HIGH).pressure(FluidPressure.HIGH)
                .fluid(coldLiq, Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE),
                        FluidState.LIQUID)
                .build();

        assertSame(hpHotGas, mat.getFluid());
        FluidStack primaryStack = mat.getFluid(250);
        assertSame(hpHotGas, primaryStack.getFluid());
        assertEquals(250, primaryStack.amount);

        assertSame(hpHotGas, mat.getFluid(Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE)));
        FluidStack coldStack = mat.getFluid(
                Arrays.asList(FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LIQUID), 500);
        assertSame(coldLiq, coldStack.getFluid());
        assertEquals(500, coldStack.amount);

        Material dry = Material.builder(4, new ResourceLocation("test", "mrcf_dry")).dust().build();
        assertThrows(IllegalArgumentException.class,
                () -> dry.getFluid(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE)));
    }

    @Test
    void recipeBuilderWiresCompositeFluidInputsAndOutputsOrderIndependently() {
        Fluid hpHotGas = RecipeUnitTestFixtures.testFluid("ut_mrcf_recipe_in");
        Fluid coldLiq = RecipeUnitTestFixtures.testFluid("ut_mrcf_recipe_out");
        Material mat = Material.builder(5, new ResourceLocation("test", "mrcf_recipe"))
                .fluid(hpHotGas, Arrays.asList(
                        FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE),
                        FluidState.GAS)
                .fluid(coldLiq, Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE),
                        FluidState.LIQUID)
                .build();

        SimpleRecipeBuilder builder = new SimpleRecipeBuilder()
                .fluidInputs(mat, Arrays.asList(
                        FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE), 150)
                .fluidOutputs(mat, Arrays.asList(FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LIQUID), 75)
                .duration(20)
                .EUt(30);

        assertEquals(1, builder.getFluidInputs().size());
        assertSame(hpHotGas, builder.getFluidInputs().get(0).getInputFluidStack().getFluid());
        assertEquals(150, builder.getFluidInputs().get(0).getAmount());
        assertEquals(1, builder.getFluidOutputs().size());
        assertSame(coldLiq, builder.getFluidOutputs().get(0).getFluid());
        assertEquals(75, builder.getFluidOutputs().get(0).amount);
        assertEquals(EnumValidationResult.VALID, builder.build().getType());
    }
}
