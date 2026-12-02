package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.metatileentity.multiblock.ICleanroomReceiver;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMapBuilder;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.logic.CleanroomRecipeCondition;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.util.ValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class RecipeLockAndCandidateSelectionTest {

    private static IModuleManager previousModuleManager;
    private static RecipeMap<SimpleRecipeBuilder> testMap;
    private static Recipe cleanroomRecipe;
    private static Recipe plainRecipe;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        testMap = new RecipeMapBuilder<>("gt_lock_candidate_test", new SimpleRecipeBuilder())
                .itemInputs(2)
                .itemOutputs(1)
                .build();
        SimpleRecipeBuilder cleanBuilder = testMap.recipeBuilder()
                .inputs(new ItemStack(Items.QUARTZ))
                .outputs(new ItemStack(Items.EMERALD))
                .cleanroom(CleanroomType.CLEANROOM)
                .duration(20)
                .EUt(30);
        cleanBuilder.getMuffererDustList().add(ItemStack.EMPTY);
        ValidationResult<Recipe> builtClean = cleanBuilder.build();
        cleanroomRecipe = builtClean.getResult();
        testMap.addRecipe(builtClean);

        SimpleRecipeBuilder plainBuilder = testMap.recipeBuilder()
                .inputs(new ItemStack(Items.COAL))
                .outputs(new ItemStack(Items.DIAMOND))
                .duration(20)
                .EUt(30);
        plainBuilder.getMuffererDustList().add(ItemStack.EMPTY);
        ValidationResult<Recipe> builtPlain = plainBuilder.build();
        plainRecipe = builtPlain.getResult();
        testMap.addRecipe(builtPlain);
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void lockedRecipeSurvivesCacheEvictionAndClearsOnlyOnUnlock() {
        Recipe locked = AbstractRecipeLogic.resolveLockedRecipeOnToggle(
                true, true, null, false, null, cleanroomRecipe, testMap);
        assertSame(cleanroomRecipe, locked);

        ItemStackHandler swappedBus = new ItemStackHandler(1);
        swappedBus.setStackInSlot(0, new ItemStack(Items.COAL));
        IMultipleTankHandler emptyFluids = new FluidTankList(false);
        assertNull(AbstractRecipeLogic.matchTargetRecipe(locked, testMap, true, 128L, swappedBus, emptyFluids));
        assertSame(cleanroomRecipe,
                AbstractRecipeLogic.resolveCapturedLockedRecipe(true, locked, plainRecipe));
        assertNull(AbstractRecipeLogic.resolveLockedRecipeOnToggle(
                false, true, locked, false, null, plainRecipe, testMap));
    }

    @Test
    void armedLockOnIdleMachineWaitsForFirstStartedRecipe() {
        Recipe armed = AbstractRecipeLogic.resolveLockedRecipeOnToggle(
                true, true, null, false, null, null, testMap);
        assertNull(armed);

        Recipe captured = AbstractRecipeLogic.resolveCapturedLockedRecipe(true, armed, plainRecipe);
        assertSame(plainRecipe, captured);
        assertSame(plainRecipe, AbstractRecipeLogic.resolveCapturedLockedRecipe(true, captured, cleanroomRecipe));
    }

    @Test
    void selectCandidateRecipeSkipsCleanroomBlockedCandidateWithoutPublishingFailure() {
        boolean prevCleanMultiblocks = ConfigHolder.machines.cleanMultiblocks;
        ConfigHolder.machines.cleanMultiblocks = false;
        try {
            String[] reasonSink = { "" };
            ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
            List<IRecipeCondition> conditions = Collections.singletonList(
                    new CleanroomRecipeCondition(() -> receiver, true, r -> reasonSink[0] = r));
            ItemStackHandler bus = new ItemStackHandler(2);
            bus.setStackInSlot(0, new ItemStack(Items.QUARTZ));
            bus.setStackInSlot(1, new ItemStack(Items.COAL));
            IMultipleTankHandler fluids = new FluidTankList(false);

            Recipe chosen = AbstractRecipeLogic.selectCandidateRecipe(testMap, 128L, bus, fluids, recipe -> {
                String saved = reasonSink[0];
                try {
                    return AbstractRecipeLogic.canStartAllConditions(recipe, bus, fluids, conditions);
                } finally {
                    reasonSink[0] = saved;
                }
            });
            assertSame(plainRecipe, chosen);
            assertEquals("", reasonSink[0]);
        } finally {
            ConfigHolder.machines.cleanMultiblocks = prevCleanMultiblocks;
        }
    }

    @Test
    void selectCandidateRecipeFallsBackToFirstInputMatchWhenAllCandidatesBlocked() {
        boolean prevCleanMultiblocks = ConfigHolder.machines.cleanMultiblocks;
        ConfigHolder.machines.cleanMultiblocks = false;
        try {
            ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
            List<IRecipeCondition> conditions = Collections.singletonList(
                    new CleanroomRecipeCondition(() -> receiver, true, null));
            ItemStackHandler bus = new ItemStackHandler(1);
            bus.setStackInSlot(0, new ItemStack(Items.QUARTZ));
            IMultipleTankHandler fluids = new FluidTankList(false);

            Recipe chosen = AbstractRecipeLogic.selectCandidateRecipe(testMap, 128L, bus, fluids,
                    recipe -> AbstractRecipeLogic.canStartAllConditions(recipe, bus, fluids, conditions));
            assertSame(cleanroomRecipe, chosen);
        } finally {
            ConfigHolder.machines.cleanMultiblocks = prevCleanMultiblocks;
        }
    }
}
