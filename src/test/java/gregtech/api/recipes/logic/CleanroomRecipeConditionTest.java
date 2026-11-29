package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.metatileentity.multiblock.ICleanroomProvider;
import gregtech.api.metatileentity.multiblock.ICleanroomReceiver;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class CleanroomRecipeConditionTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static Recipe recipeWithCleanroom(@Nullable CleanroomType type) {
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        if (type != null) {
            storage.store(CleanroomProperty.getInstance(), type);
        }
        return RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 30, storage);
    }

    private static RecipeExecutionContext contextFor(@Nullable Recipe recipe, NBTTagCompound extraData) {
        return RecipeExecutionContext.forSingle(
                recipe, 1, 1, 1, 20, 30, extraData,
                Collections.emptyList(), Collections.emptyList(),
                Mockito.mock(IItemHandlerModifiable.class), Mockito.mock(IMultipleTankHandler.class));
    }

    @Test
    void plainRecipeSkipsTickCheckAndAlwaysPasses() {
        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        AtomicReference<String> reason = new AtomicReference<>();
        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> receiver, false, reason::set);
        Recipe plain = recipeWithCleanroom(null);
        NBTTagCompound extra = new NBTTagCompound();

        assertFalse(cond.requiresTickCheck(plain, extra));
        assertTrue(cond.canStart(plain, Mockito.mock(IItemHandlerModifiable.class),
                Mockito.mock(IMultipleTankHandler.class)));
        assertTrue(cond.testTick(contextFor(plain, extra)));
        assertNull(reason.get());
    }

    @Test
    void missingUncleanOrWrongTypeProviderFailsAndReportsReason() {
        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        ICleanroomProvider provider = Mockito.mock(ICleanroomProvider.class);
        AtomicReference<String> reason = new AtomicReference<>();
        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> receiver, false, reason::set);
        Recipe cleanRecipe = recipeWithCleanroom(CleanroomType.CLEANROOM);
        IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
        IMultipleTankHandler fluids = Mockito.mock(IMultipleTankHandler.class);

        assertFalse(cond.canStart(cleanRecipe, inv, fluids));
        assertEquals(CleanroomRecipeCondition.MISSING_CLEANROOM_REASON, reason.get());

        when(receiver.getCleanroom()).thenReturn(provider);
        when(provider.isClean()).thenReturn(false);
        assertFalse(cond.canStart(cleanRecipe, inv, fluids));

        when(provider.isClean()).thenReturn(true);
        when(provider.checkCleanroomType(CleanroomType.CLEANROOM)).thenReturn(false);
        assertFalse(cond.testTick(contextFor(cleanRecipe, new NBTTagCompound())));

        reason.set(null);
        assertEquals(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS,
                cond.onTickFailed(contextFor(cleanRecipe, new NBTTagCompound()), false));
        assertEquals(CleanroomRecipeCondition.MISSING_CLEANROOM_REASON, reason.get());
    }

    @Test
    void matchingCleanProviderPassesStartAndTick() {
        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        ICleanroomProvider provider = Mockito.mock(ICleanroomProvider.class);
        when(receiver.getCleanroom()).thenReturn(provider);
        when(provider.isClean()).thenReturn(true);
        when(provider.checkCleanroomType(CleanroomType.STERILE_CLEANROOM)).thenReturn(true);

        AtomicReference<String> reason = new AtomicReference<>();
        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> receiver, false, reason::set);
        Recipe sterile = recipeWithCleanroom(CleanroomType.STERILE_CLEANROOM);

        assertTrue(cond.requiresTickCheck(sterile, new NBTTagCompound()));
        assertTrue(cond.canStart(sterile, Mockito.mock(IItemHandlerModifiable.class),
                Mockito.mock(IMultipleTankHandler.class)));
        assertTrue(cond.testTick(contextFor(sterile, new NBTTagCompound())));
        assertNull(reason.get());
    }

    @Test
    void cleanMultiblocksConfigBypassesOnlyMultiblocks() {
        boolean previous = ConfigHolder.machines.cleanMultiblocks;
        try {
            ConfigHolder.machines.cleanMultiblocks = true;
            ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
            Recipe cleanRecipe = recipeWithCleanroom(CleanroomType.CLEANROOM);
            IItemHandlerModifiable inv = Mockito.mock(IItemHandlerModifiable.class);
            IMultipleTankHandler fluids = Mockito.mock(IMultipleTankHandler.class);

            CleanroomRecipeCondition multiCond = new CleanroomRecipeCondition(() -> receiver, true, null);
            CleanroomRecipeCondition singleCond = new CleanroomRecipeCondition(() -> receiver, false, null);

            assertTrue(multiCond.canStart(cleanRecipe, inv, fluids));
            assertTrue(multiCond.testTick(contextFor(cleanRecipe, new NBTTagCompound())));
            assertFalse(singleCond.canStart(cleanRecipe, inv, fluids));
        } finally {
            ConfigHolder.machines.cleanMultiblocks = previous;
        }
    }

    @Test
    void onRecipeStartSnapshotsTypeIntoNbtForReloadedTickCheck() {
        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        ICleanroomProvider provider = Mockito.mock(ICleanroomProvider.class);
        when(receiver.getCleanroom()).thenReturn(provider);
        when(provider.isClean()).thenReturn(true);
        when(provider.checkCleanroomType(CleanroomType.STERILE_CLEANROOM)).thenReturn(true);

        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> receiver, false, null);
        NBTTagCompound extra = new NBTTagCompound();
        cond.onRecipeStart(contextFor(recipeWithCleanroom(CleanroomType.STERILE_CLEANROOM), extra));

        assertTrue(cond.requiresTickCheck(null, extra));
        assertTrue(cond.testTick(contextFor(null, extra)));

        when(provider.checkCleanroomType(CleanroomType.STERILE_CLEANROOM)).thenReturn(false);
        assertFalse(cond.testTick(contextFor(null, extra)));
    }
}
