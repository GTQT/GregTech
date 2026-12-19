package gregtech.testutil;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Minimal shared fixtures for headless pure unit tests (Bootstrap, narrow {@link IModuleManager} stub,
 * test fluids, and lightweight {@link Recipe} value instances).
 */
public final class RecipeUnitTestFixtures {

    private static GTRecipeCategory sharedCategory;

    private RecipeUnitTestFixtures() {}

    @Nullable
    public static IModuleManager initHeadless() {
        Bootstrap.register();
        IModuleManager previous = GregTechAPI.moduleManager;
        if (GregTechAPI.moduleManager == null) {
            GregTechAPI.moduleManager = Mockito.mock(IModuleManager.class);
        }
        MarkerMaterialRegistry prevMarker = GregTechAPI.markerMaterialRegistry;
        try {
            if (GregTechAPI.markerMaterialRegistry == null) {
                GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
            }
            Material prevStone = Materials.Stone;
            try {
                if (Materials.Stone == null) {
                    Materials.Stone = MarkerMaterials.Empty;
                }
                Objects.requireNonNull(OrePrefix.dust);
            } finally {
                Materials.Stone = prevStone;
            }
        } finally {
            GregTechAPI.markerMaterialRegistry = prevMarker;
        }
        return previous;
    }

    public static void restoreModuleManager(@Nullable IModuleManager previous) {
        GregTechAPI.moduleManager = previous;
    }

    @NotNull
    public static Fluid testFluid(@NotNull String name) {
        if (FluidRegistry.getFluid(name) == null) {
            FluidRegistry.registerFluid(new Fluid(name, null, null));
        }
        return FluidRegistry.getFluid(name);
    }

    @NotNull
    public static Recipe recipe(int duration, long eut) {
        return recipe(Collections.emptyList(), duration, eut, new RecipePropertyStorageImpl());
    }

    @NotNull
    public static Recipe recipe(@NotNull List<GTRecipeInput> inputs, int duration, long eut,
                                @NotNull RecipePropertyStorage storage) {
        return recipe(inputs, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                duration, eut, storage);
    }

    @NotNull
    public static Recipe recipeWithStacks(List<GTRecipeInput> itemInputs, List<GTRecipeInput> fluidInputs,
                                          List<ItemStack> itemOutputs, List<FluidStack> fluidOutputs) {
        return recipe(itemInputs, fluidInputs, itemOutputs, fluidOutputs, 20, 16, new RecipePropertyStorageImpl());
    }

    private static Recipe recipe(List<GTRecipeInput> itemInputs, List<GTRecipeInput> fluidInputs,
                                 List<ItemStack> itemOutputs, List<FluidStack> fluidOutputs, int duration, long eut,
                                 RecipePropertyStorage storage) {
        if (sharedCategory == null) {
            sharedCategory = GTRecipeCategory.create(
                    "gregtech", "unit_test_cat", "unit_test", Mockito.mock(RecipeMap.class));
        }
        return new Recipe(itemInputs, itemOutputs, ChancedOutputList.empty(),
                fluidInputs, fluidOutputs, ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), duration, eut, false, storage, sharedCategory);
    }
}
