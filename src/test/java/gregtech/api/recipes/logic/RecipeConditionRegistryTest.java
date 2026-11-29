package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultiblockController;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.metatileentity.multiblock.ICleanroomReceiver;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.withSettings;

class RecipeConditionRegistryTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void defaultCleanroomFactoryAttachesOnlyToCleanroomReceivers() {
        assertNull(RecipeConditionRegistry.createDefaultCleanroomCondition(null, s -> {}));
        assertNull(RecipeConditionRegistry.createDefaultCleanroomCondition(new Object(), s -> {}));

        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        IRecipeCondition condition = RecipeConditionRegistry.createDefaultCleanroomCondition(receiver, s -> {});
        assertInstanceOf(CleanroomRecipeCondition.class, condition);
    }

    @Test
    void defaultCleanroomFactoryRecognizesMultiblockReceiver() {
        boolean previous = ConfigHolder.machines.cleanMultiblocks;
        try {
            ConfigHolder.machines.cleanMultiblocks = true;
            ICleanroomReceiver multi = Mockito.mock(ICleanroomReceiver.class,
                    withSettings().extraInterfaces(IMultiblockController.class));
            ICleanroomReceiver single = Mockito.mock(ICleanroomReceiver.class);

            RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
            storage.store(CleanroomProperty.getInstance(), CleanroomType.CLEANROOM);
            Recipe cleanRecipe = RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 30, storage);

            IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
            IMultipleTankHandler fluids = Mockito.mock(IMultipleTankHandler.class);

            IRecipeCondition multiCond = RecipeConditionRegistry.createDefaultCleanroomCondition(multi, s -> {});
            IRecipeCondition singleCond = RecipeConditionRegistry.createDefaultCleanroomCondition(single, s -> {});
            assertTrue(multiCond != null && multiCond.canStart(cleanRecipe, inv, fluids));
            assertTrue(singleCond != null && !singleCond.canStart(cleanRecipe, inv, fluids));
        } finally {
            ConfigHolder.machines.cleanMultiblocks = previous;
        }
    }

    @Test
    void registerUnregisterAndAttachDefaultsIgnoreNullFactories() {
        IRecipeCondition custom = Mockito.mock(IRecipeCondition.class);
        Function<AbstractRecipeLogic, IRecipeCondition> customFactory = logic -> custom;
        Function<AbstractRecipeLogic, IRecipeCondition> nullFactory = logic -> null;

        RecipeConditionRegistry.registerDefault(customFactory);
        RecipeConditionRegistry.registerDefault(nullFactory);
        try {
            List<IRecipeCondition> attached = new ArrayList<>();
            RecipeConditionRegistry.attachDefaults(null, attached::add);
            assertEquals(1, attached.size());
            assertSame(custom, attached.get(0));
        } finally {
            assertTrue(RecipeConditionRegistry.unregisterDefault(customFactory));
            assertTrue(RecipeConditionRegistry.unregisterDefault(nullFactory));
            assertFalse(RecipeConditionRegistry.unregisterDefault(customFactory));
        }
    }
}
