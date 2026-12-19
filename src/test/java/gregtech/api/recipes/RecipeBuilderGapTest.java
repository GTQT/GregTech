package gregtech.api.recipes;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.EnumValidationResult;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class RecipeBuilderGapTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static Material mat;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = new MaterialRegistry() {
            @Override public void register(Material m) {}
            @Override public @NotNull Collection<Material> getAllMaterials() { return Collections.emptyList(); }
            @Override public void setFallbackMaterial(@NotNull Material m) {}
            @Override public @NotNull Material getFallbackMaterial() { return mat; }
            @Override public int getNetworkId() { return 0; }
            @Override public @NotNull String getModid() { return "gregtech"; }
        };
        when(mgr.getRegistry(anyString())).thenReturn(reg);
        GregTechAPI.materialManager = mgr;
        mat = Material.builder(32201, new ResourceLocation("gregtech", "rb_gap_mat")).dust().build();
        fluid = RecipeUnitTestFixtures.testFluid("s1_rb_gap_fluid");
    }

    @AfterAll
    static void restore() {
        GregTechAPI.materialManager = prevMaterials;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void zeroAmountInputsAreAcceptedWhileNegativeInputsAreRejected() {
        GTRecipeInput zero = new GTRecipeItemInput(new ItemStack(Items.STICK), 0);
        GTRecipeInput neg = new GTRecipeItemInput(new ItemStack(Items.COAL), -1);
        SimpleRecipeBuilder valid = new SimpleRecipeBuilder().duration(10).EUt(8)
                .inputNBT(zero, NBTMatcher.ANY, NBTCondition.ANY)
                .inputs(zero);
        assertEquals(2, valid.getInputs().size());
        assertEquals(EnumValidationResult.VALID, valid.build().getType());

        SimpleRecipeBuilder invalid = new SimpleRecipeBuilder().duration(10).EUt(8).inputs(neg);
        assertEquals(EnumValidationResult.INVALID, invalid.build().getType());
        assertTrue(invalid.getInputs().isEmpty());
    }

    @Test
    void clearInputsAndNotConsumableOrePrefixReturnSelf() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder().duration(10).EUt(8)
                .inputs(new ItemStack(Items.STICK));
        assertSame(b, b.clearInputs());
        assertTrue(b.getInputs().isEmpty());
        assertSame(b, b.notConsumable(OrePrefix.dust, mat, 2));
        assertSame(b, b.notConsumable(OrePrefix.dust, mat));
        assertEquals(2, b.getInputs().size());
        assertEquals(2, b.getInputs().get(0).getAmount());
        assertEquals(1, b.getInputs().get(1).getAmount());
        assertTrue(b.getInputs().get(0).isNonConsumable());
    }

    @Test
    void mufflerDustAndFluidInputsFilterEmptyAndNonPositiveEntries() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder().duration(10).EUt(8)
                .mufflerDust(Arrays.asList(null, ItemStack.EMPTY, new ItemStack(Items.COAL)))
                .fluidInputs(null, new FluidStack(fluid, 0), new FluidStack(fluid, 25));
        assertEquals(1, b.getMuffererDustList().size());
        assertEquals(Items.COAL, b.getMuffererDustList().get(0).getItem());
        assertEquals(1, b.getFluidInputs().size());
        assertEquals(25, b.getFluidInputs().get(0).getAmount());
    }

    @Test
    void chancedFluidOutputAcceptsExactBoundsAndRejectsOutOfRange() {
        FluidStack fs = new FluidStack(fluid, 10);
        assertEquals(EnumValidationResult.VALID,
                new SimpleRecipeBuilder().duration(10).EUt(8).chancedFluidOutput(fs, 1, 0).build().getType());
        assertEquals(EnumValidationResult.VALID,
                new SimpleRecipeBuilder().duration(10).EUt(8).chancedFluidOutput(fs, 10_000, 0).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().duration(10).EUt(8).chancedFluidOutput(fs, 0, 0).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().duration(10).EUt(8).chancedFluidOutput(fs, 10_001, 0).build().getType());
    }

    @Test
    void ignoreBuildActionReturnsSelfForUnknownAndDuplicateKnownActions() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMap<>(
                "s1_rb_gap_actions", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        ResourceLocation known = new ResourceLocation("gregtech", "s1_gap_known");
        ResourceLocation unknown = new ResourceLocation("gregtech", "s1_gap_unknown");
        map.onRecipeBuild(known, rb -> {});
        SimpleRecipeBuilder b = map.recipeBuilder();
        assertSame(b, b.ignoreBuildAction(unknown));
        assertSame(b, b.ignoreBuildAction(known));
        assertSame(b, b.ignoreBuildAction(known));
        assertEquals(1, b.getIgnoredBuildActions().size());
    }
}
