package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecipeResultOutputsTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_result_fluid");
        map = new RecipeMap<>("s1_result_outputs_map", new SimpleRecipeBuilder(), r -> null, 2, 4, 2, 4);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void resultItemOutputsMergeSplitAtMaxStackAndHandleNullRoll() {
        List<ChancedItemOutput> items = Arrays.asList(
                new ChancedItemOutput(new ItemStack(Items.STICK, 40), 10000, 0),
                new ChancedItemOutput(new ItemStack(Items.STICK, 30), 10000, 0));
        Recipe merged = new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, items),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        List<ItemStack> out = merged.getResultItemOutputs(0, 0, map);
        assertEquals(2, out.size());
        assertEquals(64, out.get(0).getCount());
        assertEquals(6, out.get(1).getCount());

        Recipe none = new Recipe(Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.COAL, 1)),
                new ChancedOutputList<>(ChancedOutputLogic.NONE, Collections.emptyList()),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        assertEquals(1, none.getResultItemOutputs(0, 0, map).size());
    }

    @Test
    void resultFluidOutputsKeepDistinctNbtSeparateAndMergeEqual() {
        NBTTagCompound t1 = new NBTTagCompound();
        t1.setInteger("v", 1);
        NBTTagCompound t2 = new NBTTagCompound();
        t2.setInteger("v", 2);
        List<ChancedFluidOutput> fluids = Arrays.asList(
                new ChancedFluidOutput(new FluidStack(fluid, 200, t1), 10000, 0),
                new ChancedFluidOutput(new FluidStack(fluid, 300, t1), 10000, 0),
                new ChancedFluidOutput(new FluidStack(fluid, 150, t2), 10000, 0));
        Recipe recipe = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, fluids),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        List<FluidStack> out = recipe.getResultFluidOutputs(0, 0, map);
        assertEquals(2, out.size());
        assertEquals(500, out.get(0).amount);
        assertEquals(150, out.get(1).amount);
    }

    @Test
    void chancedOutputsScaleForCapacityAndOperations() {
        List<ChancedItemOutput> items = Collections.singletonList(
                new ChancedItemOutput(new ItemStack(Items.STICK, 2), 9999, 0, 4));
        Recipe recipe = new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, items),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());

        assertEquals(8, recipe.getAllItemOutputs().get(0).getCount());
        List<ItemStack> outputs = recipe.getResultItemOutputs(0, 0, map, 3);
        assertEquals(1, outputs.size());
        assertEquals(24, outputs.get(0).getCount());
    }

    @Test
    void resultFluidOutputsSaturateOverflowAndHandleNullRoll() {
        List<ChancedFluidOutput> sat = Arrays.asList(
                new ChancedFluidOutput(new FluidStack(fluid, Integer.MAX_VALUE - 5), 10000, 0),
                new ChancedFluidOutput(new FluidStack(fluid, 100), 10000, 0));
        Recipe satRecipe = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR, sat),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        assertEquals(Integer.MAX_VALUE, satRecipe.getResultFluidOutputs(0, 0, map).get(0).amount);

        Recipe nullRoll = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.singletonList(new FluidStack(fluid, 10)),
                new ChancedOutputList<>(ChancedOutputLogic.NONE, Collections.emptyList()),
                Collections.singletonList(ItemStack.EMPTY), 20, 8, false,
                new RecipePropertyStorageImpl(), map.getPrimaryRecipeCategory());
        assertEquals(1, nullRoll.getResultFluidOutputs(0, 0, map).size());
    }
}
