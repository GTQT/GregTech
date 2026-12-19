package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeOreInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipePitestGapTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s1_rpit_fa");
        fB = RecipeUnitTestFixtures.testFluid("s1_rpit_fb");
        map = new RecipeMap<>("s1_rpit_map", new SimpleRecipeBuilder(), r -> null, 3, 4, 3, 4);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static GTRecipeInput nbtFluid(Fluid f, int amount, int tier) {
        return new GTRecipeFluidInput(f, amount)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", tier));
    }

    private static Recipe fluidRecipe(List<GTRecipeInput> fluids) {
        return RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), fluids,
                Collections.emptyList(), Collections.emptyList());
    }

    @Test
    void matchesListRejectsMissingFluidAndSubtractsExactDrainRemainder() {
        Recipe plain = fluidRecipe(Collections.singletonList(new GTRecipeFluidInput(fA, 100)));
        assertFalse(plain.matches(false, Collections.emptyList(),
                Collections.singletonList(new FluidStack(fB, 100))));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        Recipe exact = fluidRecipe(Collections.singletonList(nbtFluid(fA, 100, 1)));
        List<FluidStack> tanks = new ArrayList<>(Arrays.asList(
                null, new FluidStack(fA, 0), new FluidStack(fA, 150, tag)));
        assertTrue(exact.matches(true, Collections.emptyList(), tanks));
        assertEquals(50, tanks.get(2).amount);
        assertEquals(0, tanks.get(1).amount);
    }

    @Test
    void equalsHandlesFluidNbtMultisetAndAsymmetricNonNbtCounts() {
        GTRecipeInput t1 = nbtFluid(fA, 100, 1);
        GTRecipeInput t2 = nbtFluid(fA, 100, 2);
        Recipe plain = fluidRecipe(Collections.singletonList(new GTRecipeFluidInput(fA, 100)));
        Recipe singleNbt = fluidRecipe(Collections.singletonList(t1));
        assertNotEquals(plain, singleNbt);
        assertNotEquals(singleNbt, plain);
        assertNotEquals(singleNbt, fluidRecipe(Arrays.asList(t1, t1)));

        Recipe r12 = fluidRecipe(Arrays.asList(t1, t2));
        Recipe r21 = fluidRecipe(Arrays.asList(t2, t1));
        Recipe r11 = fluidRecipe(Arrays.asList(t1, t1));
        assertEquals(r12, r21);
        assertNotEquals(r12, r11);
        assertNotEquals(r11, r12);

        Recipe one = fluidRecipe(Collections.singletonList(new GTRecipeFluidInput(fA, 100)));
        Recipe two = fluidRecipe(Arrays.asList(new GTRecipeFluidInput(fA, 100), new GTRecipeFluidInput(fA, 50)));
        assertNotEquals(one, two);
        assertNotEquals(two, one);
    }

    @Test
    void trimIdentityToStringAndExactOutputMergingWork() {
        Recipe r = map.recipeBuilder()
                .outputs(new ItemStack(Items.COAL))
                .fluidOutputs(new FluidStack(fA, 100), new FluidStack(fB, 100))
                .chancedFluidOutput(new FluidStack(fA, 50), 5000, 0)
                .chancedFluidOutput(new FluidStack(fB, 50), 5000, 0)
                .duration(20).EUt(8).build().getResult();
        assertSame(r, Recipe.trimRecipeOutputs(r, map, -1, -1));
        assertTrue(r.toString().contains("duration=20"));
        assertTrue(r.toString().contains("EUt=8"));

        assertEquals(1, r.getFluidAndChanceOutputs(3).getRight().size());
        assertEquals(2, r.getFluidAndChanceOutputs(4).getRight().size());
        assertEquals(2, r.getFluidAndChanceOutputs(5).getRight().size());
    }

    @Test
    void resultItemOutputsRespectFullStackAndExactInsertableMerge() {
        List<ChancedItemOutput> items = Arrays.asList(
                new ChancedItemOutput(new ItemStack(Items.STICK, 64), 10000, 0),
                new ChancedItemOutput(new ItemStack(Items.STICK, 34), 10000, 0),
                new ChancedItemOutput(new ItemStack(Items.STICK, 30), 10000, 0));
        Recipe merged = new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, items),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        List<ItemStack> out = merged.getResultItemOutputs(0, 0, map);
        assertEquals(2, out.size());
        assertEquals(64, out.get(0).getCount());
        assertEquals(64, out.get(1).getCount());
    }

    @Test
    void resultFluidOutputsSkipZeroAmountAndOreDisplayRejectsEmptyOreEntry() {
        List<ChancedFluidOutput> fluids = Arrays.asList(
                new ChancedFluidOutput(new FluidStack(fA, 0), 10000, 0),
                new ChancedFluidOutput(new FluidStack(fA, 25), 10000, 0));
        Recipe r = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, fluids),
                Collections.emptyList(), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        List<FluidStack> out = r.getResultFluidOutputs(0, 0, map);
        assertEquals(2, out.size());
        assertEquals(0, out.get(0).amount);
        assertEquals(25, out.get(1).amount);

        OreDictionary.registerOre("s1RpitEmptyOre", ItemStack.EMPTY);
        Recipe emptyOre = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeOreInput("s1RpitEmptyOre")),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        assertFalse(emptyOre.hasValidInputsForDisplay());
    }
}
