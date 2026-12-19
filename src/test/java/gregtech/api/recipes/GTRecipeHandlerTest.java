package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeHandlerTest {

    private static IModuleManager prevModules;
    private static boolean prevDebug;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevDebug = ConfigHolder.misc.debug;
        fluid = RecipeUnitTestFixtures.testFluid("s1_handler_fluid");
        map = new RecipeMap<>("s1_gt_recipe_handler", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
    }

    @AfterEach
    void clean() {
        ConfigHolder.misc.debug = prevDebug;
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        ConfigHolder.misc.debug = prevDebug;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void removeRecipesByInputsHandlesItemsFluidsCombinedAndDebugBranches() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        FluidStack fs = new FluidStack(fluid, 100);

        map.recipeBuilder().inputs(stick).outputs(coal).duration(10).EUt(8).buildAndRegister();
        map.recipeBuilder().fluidInputs(fs).outputs(coal).duration(10).EUt(8).buildAndRegister();
        map.recipeBuilder().inputs(coal).fluidInputs(fs).outputs(stick).duration(10).EUt(8).buildAndRegister();
        assertEquals(3, map.getRecipeList().size());

        ConfigHolder.misc.debug = true;
        assertTrue(GTRecipeHandler.removeRecipesByInputs(map, stick));
        assertFalse(GTRecipeHandler.removeRecipesByInputs(map, stick));
        assertTrue(GTRecipeHandler.removeRecipesByInputs(map, fs));
        assertNotNull(map.findRecipe(Long.MAX_VALUE, java.util.Collections.singletonList(coal),
                java.util.Collections.singletonList(fs)));

        ConfigHolder.misc.debug = false;
        assertTrue(GTRecipeHandler.removeRecipesByInputs(map, new ItemStack[] { coal }, new FluidStack[] { fs }));
        assertNull(map.findRecipe(Long.MAX_VALUE, java.util.Collections.singletonList(coal),
                java.util.Collections.singletonList(fs)));
    }

    @Test
    void removeAllRecipesClearsMapWithDebugOnAndOff() {
        map.recipeBuilder().inputs(new ItemStack(Items.APPLE)).outputs(new ItemStack(Items.BREAD))
                .duration(20).EUt(4).buildAndRegister();
        assertEquals(1, map.getRecipeList().size());
        ConfigHolder.misc.debug = true;
        GTRecipeHandler.removeAllRecipes(map);
        assertEquals(0, map.getRecipeList().size());

        map.recipeBuilder().inputs(new ItemStack(Items.APPLE)).outputs(new ItemStack(Items.BREAD))
                .duration(20).EUt(4).buildAndRegister();
        ConfigHolder.misc.debug = false;
        GTRecipeHandler.removeAllRecipes(map);
        assertTrue(map.getRecipeList().isEmpty());
    }
}
