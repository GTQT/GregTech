package gregtech.api.recipes.machines;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.machines.IScannerRecipeMap.ICustomScannerLogic;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapScannerTest {

    private static IModuleManager prevModules;
    private static RecipeMapScanner map;
    private ICustomScannerLogic logicNull;
    private ICustomScannerLogic logicHit;
    private ICustomScannerLogic logicEmpty;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        map = new RecipeMapScanner("s1_scanner_map", new SimpleRecipeBuilder(), r -> null);
    }

    @AfterEach
    void clean() {
        if (logicNull != null) RecipeMapScanner.unregisterCustomScannerLogic(logicNull);
        if (logicHit != null) RecipeMapScanner.unregisterCustomScannerLogic(logicHit);
        if (logicEmpty != null) RecipeMapScanner.unregisterCustomScannerLogic(logicEmpty);
        logicNull = logicHit = logicEmpty = null;
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void defaultsAndRepresentativeRecipesSkipNullAndEmpty() {
        IScannerRecipeMap defaultMap = new IScannerRecipeMap() {};
        assertTrue(defaultMap.getRepresentativeRecipes().isEmpty());

        Recipe rep = RecipeUnitTestFixtures.recipe(10, 8);
        logicNull = (v, i, f, e) -> null;
        assertNull(logicNull.getRepresentativeRecipes());
        logicEmpty = new ICustomScannerLogic() {
            @Override public @Nullable Recipe createCustomRecipe(long v, List<ItemStack> i, List<FluidStack> f, boolean e) { return null; }
            @Override public List<Recipe> getRepresentativeRecipes() { return Collections.emptyList(); }
        };
        logicHit = new ICustomScannerLogic() {
            @Override public @Nullable Recipe createCustomRecipe(long v, List<ItemStack> i, List<FluidStack> f, boolean e) { return rep; }
            @Override public List<Recipe> getRepresentativeRecipes() { return Collections.singletonList(rep); }
        };
        RecipeMapScanner.registerCustomScannerLogic(logicNull);
        RecipeMapScanner.registerCustomScannerLogic(logicEmpty);
        RecipeMapScanner.registerCustomScannerLogic(logicHit);
        assertEquals(Collections.singletonList(rep), map.getRepresentativeRecipes());
        assertSame(rep, map.findRecipe(16, Collections.emptyList(), Collections.emptyList(), false));
    }

    @Test
    void gtRecipeTakesPrecedenceOverCustomLogicAndMissReturnsNull() {
        ItemStack stick = new ItemStack(Items.STICK);
        Recipe gt = map.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        Recipe custom = RecipeUnitTestFixtures.recipe(20, 16);
        map.compileRecipe(gt);
        logicHit = (v, i, f, e) -> i.isEmpty() ? null : custom;
        RecipeMapScanner.registerCustomScannerLogic(logicHit);

        assertSame(gt, map.findRecipe(16, Collections.singletonList(stick), Collections.emptyList(), false));
        assertSame(custom, map.findRecipe(16, Collections.singletonList(new ItemStack(Items.APPLE)), Collections.emptyList(), false));
        assertNull(map.findRecipe(16, Collections.emptyList(), Collections.emptyList(), false));
    }
}
