package gregtech.api.recipes.alloyblast;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.BlastRecipeBuilder;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class AlloyBlastRecipeProducerTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static Material dustComp;
    private static Material emptyComp;
    private static Material fluidComp;
    private static Material alloy;
    private static Fluid testFluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = new MaterialRegistry() {
            @Override public void register(Material material) {}
            @Override public @NotNull Collection<Material> getAllMaterials() { return Collections.emptyList(); }
            @Override public void setFallbackMaterial(@NotNull Material material) {}
            @Override public @NotNull Material getFallbackMaterial() { return dustComp; }
            @Override public int getNetworkId() { return 0; }
            @Override public @NotNull String getModid() { return "gregtech"; }
        };
        when(manager.getRegistry(anyString())).thenReturn(reg);
        when(manager.canModifyMaterials()).thenReturn(true);
        GregTechAPI.materialManager = manager;
        testFluid = RecipeUnitTestFixtures.testFluid("s3_ab_molten");
        dustComp = Material.builder(32101, new ResourceLocation("gregtech", "ab_test_dust")).dust().build();
        emptyComp = Material.builder(32102, new ResourceLocation("gregtech", "ab_test_empty")).build();
        fluidComp = Material.builder(32103, new ResourceLocation("gregtech", "ab_test_fluid")).build();
        FluidProperty compFp = new FluidProperty();
        compFp.store(FluidStorageKeys.LIQUID, testFluid);
        fluidComp.getProperties().setProperty(PropertyKey.FLUID, compFp);
        alloy = Material.builder(32104, new ResourceLocation("gregtech", "ab_test_alloy")).dust().build();
        FluidProperty alloyFp = new FluidProperty();
        alloyFp.store(FluidStorageKeys.LIQUID, testFluid);
        alloy.getProperties().setProperty(PropertyKey.FLUID, alloyFp);
        alloy.setComponents(new MaterialStack(dustComp, 1), new MaterialStack(fluidComp, 2));
    }

    @AfterAll
    static void restore() {
        GregTechAPI.materialManager = prevMaterials;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void produceGuardsFlagsComponentCountAndMissingFluidAndCallsHooks() {
        RecipeMap<BlastRecipeBuilder> map = new RecipeMap<>(
                "s3_ab_map", new BlastRecipeBuilder(), r -> null, 9, 2, 2, 2);
        AtomicInteger built = new AtomicInteger();
        AlloyBlastRecipeProducer producer = recordingProducer(map, built);
        BlastProperty bp = new BlastProperty(2000);
        producer.produce(dustComp, bp);
        assertEquals(0, built.get());

        producer.produce(alloy, bp);
        assertEquals(1, built.get());
        assertEquals(2, producer.getCircuitNum(2));
        assertEquals(12, producer.getGasCircuitNum(2));

        Material disabled = Material.builder(32105, new ResourceLocation("gregtech", "ab_test_dis"))
                .flags(MaterialFlags.NO_ALLOY_BLAST_RECIPES).build();
        disabled.setComponents(new MaterialStack(dustComp, 1), new MaterialStack(fluidComp, 1));
        producer.produce(disabled, bp);
        assertEquals(1, built.get());
    }

    private static AlloyBlastRecipeProducer recordingProducer(RecipeMap<BlastRecipeBuilder> map, AtomicInteger built) {
        return new AlloyBlastRecipeProducer() {
            @Override protected @NotNull BlastRecipeBuilder createBuilder(@NotNull BlastProperty p, @NotNull Material m) {
                return map.recipeBuilder().duration(20).EUt(120);
            }
            @Override protected int addInputs(@NotNull Material m, @NotNull RecipeBuilder<BlastRecipeBuilder> b) {
                return 3;
            }
            @Override protected void buildRecipes(@NotNull BlastProperty p, @NotNull Fluid f, int out, int comps,
                                                  @NotNull RecipeBuilder<BlastRecipeBuilder> b) {
                built.incrementAndGet();
                assertEquals(3, out);
                assertEquals(2, comps);
            }
            @Override protected void addFreezerRecipes(@NotNull Material m, @NotNull Fluid f, @NotNull BlastProperty p) {}
        };
    }

    @Test
    void customProducerRejectsZeroAndRespectsOverrides() {
        assertThrows(IllegalArgumentException.class, () -> new CustomAlloyBlastRecipeProducer(1, 2, 0));
        CustomAlloyBlastRecipeProducer defaults = new CustomAlloyBlastRecipeProducer(-1, -1, -1);
        assertEquals(3, defaults.getCircuitNum(3));
        assertEquals(13, defaults.getGasCircuitNum(3));
        BlastRecipeBuilder amtCheck = new BlastRecipeBuilder();
        assertEquals(3, defaults.addInputs(alloy, amtCheck));
        assertEquals(2000, amtCheck.getFluidInputs().get(0).getAmount());

        CustomAlloyBlastRecipeProducer custom = new CustomAlloyBlastRecipeProducer(5, 15, 7);
        assertEquals(5, custom.getCircuitNum(3));
        assertEquals(15, custom.getGasCircuitNum(3));
        assertEquals(7, custom.addInputs(alloy, new BlastRecipeBuilder()));
        CustomAlloyBlastRecipeProducer zeroCircuits = new CustomAlloyBlastRecipeProducer(0, 0, 7);
        assertEquals(0, zeroCircuits.getCircuitNum(3));
        assertEquals(0, zeroCircuits.getGasCircuitNum(3));
        assertEquals(1, new CustomAlloyBlastRecipeProducer(-1, -1, 1).addInputs(alloy, new BlastRecipeBuilder()));
    }

    @Test
    void customProducerDoesNotMaskZeroOrInvalidComponentCounts() {
        CustomAlloyBlastRecipeProducer defaults = new CustomAlloyBlastRecipeProducer(-1, -1, -1);
        CustomAlloyBlastRecipeProducer custom = new CustomAlloyBlastRecipeProducer(5, 15, 7);
        Material zeroAmount = Material.builder(32109, new ResourceLocation("gregtech", "ab_test_zero")).dust().build();
        zeroAmount.setComponents(new MaterialStack(dustComp, 0));
        assertEquals(0, custom.addInputs(zeroAmount, new BlastRecipeBuilder()));

        Material invalid = Material.builder(32106, new ResourceLocation("gregtech", "ab_test_bad")).dust().build();
        invalid.setComponents(new MaterialStack(emptyComp, 2));
        assertEquals(-1, custom.addInputs(invalid, new BlastRecipeBuilder()));

        Material tooManyDusts = Material.builder(32107, new ResourceLocation("gregtech", "ab_test_dusts")).dust().build();
        MaterialStack[] dusts = new MaterialStack[10];
        for (int i = 0; i < dusts.length; i++) dusts[i] = new MaterialStack(dustComp, 1);
        tooManyDusts.setComponents(dusts);
        assertEquals(-1, defaults.addInputs(tooManyDusts, new BlastRecipeBuilder()));

        Material tooManyFluids = Material.builder(32108, new ResourceLocation("gregtech", "ab_test_fluids")).dust().build();
        tooManyFluids.setComponents(new MaterialStack(fluidComp, 1),
                new MaterialStack(fluidComp, 1), new MaterialStack(fluidComp, 1));
        assertEquals(-1, defaults.addInputs(tooManyFluids, new BlastRecipeBuilder()));
    }
}
