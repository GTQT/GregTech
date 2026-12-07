package gregtech.testutil;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

/**
 * Minimal shared fixtures for headless pure unit tests (Bootstrap, narrow {@link IModuleManager} stub,
 * test fluids, and lightweight {@link Recipe} value instances).
 */
public final class RecipeUnitTestFixtures {

    private static GTRecipeCategory sharedCategory;
    private static MTEManager savedMteManager;
    private static boolean initializedMteManager;

    private RecipeUnitTestFixtures() {}

    @Nullable
    public static IModuleManager initHeadless() {
        Bootstrap.register();
        IModuleManager previous = GregTechAPI.moduleManager;
        if (GregTechAPI.moduleManager == null) {
            GregTechAPI.moduleManager = Mockito.mock(IModuleManager.class);
        }
        if (GregTechAPI.mteManager == null) {
            savedMteManager = null;
            initializedMteManager = true;
            GregTechAPI.mteManager = MTEManager.getInstance();
        }
        return previous;
    }

    public static void restoreModuleManager(@Nullable IModuleManager previous) {
        if (initializedMteManager) {
            GregTechAPI.mteManager = savedMteManager;
            initializedMteManager = false;
        }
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
        if (sharedCategory == null) {
            sharedCategory = GTRecipeCategory.create(
                    "gregtech", "unit_test_cat", "unit_test", Mockito.mock(RecipeMap.class));
        }
        return new Recipe(inputs, Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), duration, eut, false, storage, sharedCategory);
    }
}
