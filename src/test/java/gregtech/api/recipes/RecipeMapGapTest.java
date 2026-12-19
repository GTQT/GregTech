package gregtech.api.recipes;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.util.EnumValidationResult;
import gregtech.api.util.ValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapGapTest {

    private static IModuleManager prevModules;
    private static boolean prevDebug;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevDebug = ConfigHolder.misc.debug;
        fluid = RecipeUnitTestFixtures.testFluid("s1_rmgap_fluid");
        map = new RecipeMap<>("s1_rm_gap_map", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 1);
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
    void flagsGettersAndHandlerFindOverloadWork() {
        assertEquals("s1_rm_gap_map", map.getUnlocalizedName());
        assertFalse(map.isEmptyOutput());
        assertFalse(map.isGenerator());
        assertTrue(map.jeiOverclockButtonEnabled());
        assertSame(map, map.disableJeiOverclockButton());
        assertFalse(map.jeiOverclockButtonEnabled());
        assertNull(map.getSmallRecipeMap());
        assertSame(map, map.setSmallRecipeMap(map));
        assertSame(map, map.getSmallRecipeMap());
        map.setSmallRecipeMap(null);
        assertSame(map, map.setChanceFunction(ChanceBoostFunction.NONE));
        assertSame(ChanceBoostFunction.NONE, map.getChanceFunction());

        Recipe r = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).fluidInputs(new FluidStack(fluid, 100))
                .outputs(new ItemStack(Items.COAL)).duration(10).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(r));
        ItemStackHandler items = new ItemStackHandler(1);
        items.setStackInSlot(0, new ItemStack(Items.STICK));
        FluidTankList tanks = new FluidTankList(false, new FluidTank(new FluidStack(fluid, 100), 1000));
        assertSame(r, map.findRecipe(16, items, tanks));
        assertNull(map.findRecipeCollisions(Collections.emptyList(), Collections.emptyList()));
    }

    @Test
    void postValidateChecksMaxOutputsAndFluidLimits() {
        Recipe twoOut = map.recipeBuilder().inputs(new ItemStack(Items.STICK))
                .outputs(new ItemStack(Items.COAL), new ItemStack(Items.APPLE)).duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.INVALID,
                map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, twoOut)).getType());

        Recipe twoFluidIn = map.recipeBuilder()
                .fluidInputs(new FluidStack(fluid, 100), new FluidStack(fluid, 200))
                .outputs(new ItemStack(Items.COAL)).duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.INVALID,
                map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, twoFluidIn)).getType());

        Recipe twoFluidOut = map.recipeBuilder().inputs(new ItemStack(Items.STICK))
                .fluidOutputs(new FluidStack(fluid, 100), new FluidStack(fluid, 200))
                .duration(10).EUt(8).build().getResult();
        assertEquals(EnumValidationResult.INVALID,
                map.postValidateRecipe(ValidationResult.newResult(EnumValidationResult.VALID, twoFluidOut)).getType());
    }

    @Test
    void multiIngredientConflictLogsAndCollisionsReturnMatchingSet() {
        ConfigHolder.misc.debug = true;
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        Recipe r1 = map.recipeBuilder().inputs(stick, coal).outputs(new ItemStack(Items.APPLE))
                .duration(10).EUt(8).build().getResult();
        Recipe r2 = map.recipeBuilder().inputs(stick, coal).outputs(new ItemStack(Items.BREAD))
                .duration(10).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(r1));
        assertFalse(map.compileRecipe(r2));
        Set<Recipe> hits = map.findRecipeCollisions(Arrays.asList(stick, coal), Collections.emptyList());
        assertNotNull(hits);
        assertEquals(1, hits.size());
        assertTrue(map.removeRecipe(r1));
    }
}
