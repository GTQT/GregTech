package gregtech.api.recipes;

import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class RecipeBuilderAppendBatchAndCopyTest {

    private static IModuleManager prevModules;
    private static boolean prevCleanroom;
    private static Fluid oil;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevCleanroom = ConfigHolder.machines.enableCleanroom;
        oil = RecipeUnitTestFixtures.testFluid("s3_rb_abc_oil");
        map = new RecipeMap<>("s3_rb_abc_map", new SimpleRecipeBuilder(), r -> null, 4, 4, 4, 4);
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.machines.enableCleanroom = prevCleanroom;
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void appendMultipliesEUtOrDurationPreservesNonConsumableAndCopiesProperties() {
        ConfigHolder.machines.enableCleanroom = true;
        Recipe base = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK, 2)).notConsumable(new ItemStack(Items.PAPER))
                .fluidInputs(new FluidStack(oil, 100)).notConsumable(new FluidStack(oil, 50))
                .outputs(new ItemStack(Items.COAL, 1)).fluidOutputs(new FluidStack(oil, 25))
                .chancedOutput(new ItemStack(Items.APPLE), 5000, 0)
                .chancedFluidOutput(new FluidStack(oil, 10), 4000, 0)
                .cleanroom(CleanroomType.CLEANROOM).duration(20).EUt(16).build().getResult();

        SimpleRecipeBuilder eutScaled = map.recipeBuilder().append(base, 3, false);
        assertEquals(48L, eutScaled.getEUt());
        assertEquals(20, eutScaled.getDuration());
        assertEquals(CleanroomType.CLEANROOM, eutScaled.getCleanroom());
        assertEquals(6, eutScaled.getInputs().get(0).getAmount());
        assertEquals(1, eutScaled.getInputs().get(1).getAmount());
        assertEquals(300, eutScaled.getFluidInputs().get(0).getAmount());
        assertEquals(50, eutScaled.getFluidInputs().get(1).getAmount());
        assertEquals(3, eutScaled.getOutputs().get(0).getCount());
        assertEquals(75, eutScaled.getFluidOutputs().get(0).amount);
        assertEquals(1, eutScaled.getChancedOutputs().size());
        assertEquals(3, eutScaled.getChancedOutputs().get(0).getTrials());
        assertEquals(1, eutScaled.getChancedFluidOutputs().size());
        assertEquals(3, eutScaled.getChancedFluidOutputs().get(0).getTrials());
        SimpleRecipeBuilder durScaled = map.recipeBuilder().append(base, 3, true);
        assertEquals(16L, durScaled.getEUt());
        assertEquals(60, durScaled.getDuration());
        assertEquals(3, durScaled.getParallel());
        assertEquals(5, durScaled.append(base, 2, true).getParallel());
        assertEquals(6, eutScaled.append(base, 2, false).getParallel());
    }

    @Test
    void batchClearsAllStaleListsAndMultipliesInputsAndOutputs() {
        Recipe base = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK, 2))
                .fluidInputs(new FluidStack(oil, 50))
                .outputs(new ItemStack(Items.COAL, 3))
                .fluidOutputs(new FluidStack(oil, 25))
                .chancedOutput(new ItemStack(Items.APPLE), 5000, 0)
                .chancedFluidOutput(new FluidStack(oil, 10), 5000, 0)
                .duration(10).EUt(8).build().getResult();

        SimpleRecipeBuilder b = map.recipeBuilder()
                .inputs(new ItemStack(Items.DIAMOND))
                .fluidInputs(new FluidStack(oil, 999))
                .outputs(new ItemStack(Items.EMERALD))
                .fluidOutputs(new FluidStack(oil, 888))
                .chancedOutput(new ItemStack(Items.BREAD), 8000, 0)
                .chancedFluidOutput(new FluidStack(oil, 99), 8000, 0)
                .batch(base, 2, 15);

        assertEquals(1, b.getInputs().size());
        assertEquals(4, b.getInputs().get(0).getAmount());
        assertEquals(100, b.getFluidInputs().get(0).getAmount());
        assertEquals(6, b.getOutputs().get(0).getCount());
        assertEquals(50, b.getFluidOutputs().get(0).amount);
        assertEquals(1, b.getChancedOutputs().size());
        assertEquals(2, b.getChancedOutputs().get(0).getTrials());
        assertEquals(1, b.getChancedFluidOutputs().size());
        assertEquals(2, b.getChancedFluidOutputs().get(0).getTrials());
        assertEquals(30, b.getDuration());
        assertEquals(2, b.getParallel());
    }

    @Test
    void recipeBuilderFromPlainRecipeDoesNotFlipSpecialMufflerDustFlag() {
        Recipe plain = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).duration(10).EUt(8).build().getResult();
        assertFalse(plain.isHasSpecialMufflerDust());
        Recipe copied = new SimpleRecipeBuilder(plain, map).build().getResult();
        assertFalse(copied.isHasSpecialMufflerDust());
    }

    @Test
    void recipeBuilderFromRecipeAndTrimPreserveChancedOutputLogic() {
        Recipe original = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK))
                .outputs(new ItemStack(Items.COAL), new ItemStack(Items.APPLE))
                .chancedOutput(new ItemStack(Items.PAPER), 5000, 0)
                .chancedOutputLogic(ChancedOutputLogic.AND)
                .chancedFluidOutput(new FluidStack(oil, 10), 5000, 0)
                .chancedFluidOutputLogic(ChancedOutputLogic.XOR)
                .duration(20).EUt(16).build().getResult();

        Recipe copied = new SimpleRecipeBuilder(original, map).build().getResult();
        assertEquals(ChancedOutputLogic.AND, copied.getChancedOutputs().getChancedOutputLogic());
        assertEquals(ChancedOutputLogic.XOR, copied.getChancedFluidOutputs().getChancedOutputLogic());

        Recipe trimmed = original.trimRecipeOutputs(original, map, 1, 1);
        assertEquals(ChancedOutputLogic.AND, trimmed.getChancedOutputs().getChancedOutputLogic());
        assertEquals(ChancedOutputLogic.XOR, trimmed.getChancedFluidOutputs().getChancedOutputLogic());

        Recipe noneLogic = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK))
                .chancedOutputLogic(ChancedOutputLogic.NONE)
                .chancedFluidOutputLogic(ChancedOutputLogic.NONE)
                .duration(10).EUt(4).build().getResult();
        Recipe noneCopied = new SimpleRecipeBuilder(noneLogic, map).build().getResult();
        assertEquals(ChancedOutputLogic.NONE, noneCopied.getChancedOutputs().getChancedOutputLogic());
        assertEquals(ChancedOutputLogic.NONE, noneCopied.getChancedFluidOutputs().getChancedOutputLogic());
    }

    @Test
    void copyIsolatesPropertiesIgnoredActionsDurationClampHiddenAndToString() {
        ResourceLocation actionId = new ResourceLocation("gregtech", "s3_abc_action");
        RecipeMap<SimpleRecipeBuilder> actionMap = new RecipeMap<>(
                "s3_rb_abc_action_map", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        actionMap.onRecipeBuild(actionId, b -> {});

        SimpleRecipeBuilder first = actionMap.recipeBuilder()
                .duration(0).EUt(16).hidden().dimension(0)
                .ignoreBuildAction(actionId);
        SimpleRecipeBuilder second = first.copy();
        second.dimension(1, true);

        assertEquals(1, first.getDuration());
        assertEquals(Collections.singletonList(0), first.getDimensionIDs());
        assertTrue(first.getBlockedDimensionIDs().isEmpty());
        assertEquals(Collections.singletonList(1), second.getBlockedDimensionIDs());
        assertNotSame(first.getIgnoredBuildActions(), second.getIgnoredBuildActions());
        assertTrue(first.getIgnoredBuildActions().containsKey(actionId));
        assertTrue(first.build().getResult().isHidden());
        assertFalse(first.ignoresAllBuildActions());
        assertTrue(first.toString().contains("duration=1"));
        SimpleRecipeBuilder noIgnored = actionMap.recipeBuilder().cleanroom(null).copy();
        assertTrue(noIgnored.getIgnoredBuildActions().isEmpty());
    }
}
