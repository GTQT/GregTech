package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.metatileentity.multiblock.ICleanroomProvider;
import gregtech.api.metatileentity.multiblock.ICleanroomReceiver;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;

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

class CleanroomRecipeConditionEdgeTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static Recipe cleanRecipe(CleanroomType type) {
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        if (type != null) {
            storage.store(CleanroomProperty.getInstance(), type);
        }
        return RecipeUnitTestFixtures.recipe(Collections.emptyList(), 20, 30, storage);
    }

    private static RecipeExecutionContext context(Recipe recipe, NBTTagCompound extra) {
        return RecipeExecutionContext.forSingle(
                recipe, 1, 1, 0, 20, 30, extra,
                Collections.emptyList(), Collections.emptyList(),
                Mockito.mock(IItemHandlerModifiable.class), Mockito.mock(IMultipleTankHandler.class));
    }

    @Test
    void conditionIdEnergyShortageAndMteSupplierWithNull() {
        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> null, null);
        assertEquals(CleanroomRecipeCondition.CONDITION_ID, cond.getConditionId());
        assertFalse(cond.handlesEnergyShortage());

        Recipe clean = cleanRecipe(CleanroomType.CLEANROOM);
        assertFalse(cond.checkRecipe(clean));
        assertTrue(cond.checkRecipe(cleanRecipe(null)));
        assertFalse(cond.testTick(context(clean, new NBTTagCompound())));
    }

    @Test
    void onTickFailedSuppressesReasonOnEnergyShortageOrNullSink() {
        AtomicReference<String> reason = new AtomicReference<>();
        CleanroomRecipeCondition withSink = new CleanroomRecipeCondition(() -> null, false, reason::set);
        RecipeExecutionContext ctx = context(cleanRecipe(CleanroomType.CLEANROOM), new NBTTagCompound());

        assertEquals(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS, withSink.onTickFailed(ctx, true));
        assertNull(reason.get());
        assertEquals(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS, withSink.onTickFailed(ctx, false));
        assertEquals(CleanroomRecipeCondition.MISSING_CLEANROOM_REASON, reason.get());

        CleanroomRecipeCondition noSink = new CleanroomRecipeCondition(() -> null, false, null);
        assertEquals(IRecipeCondition.TickFailureAction.DECREASE_PROGRESS, noSink.onTickFailed(ctx, false));
    }

    @Test
    void onRecipeStartSkipsNullAndPlainRecipeAndHandlesEmptySnapshot() {
        ICleanroomReceiver receiver = Mockito.mock(ICleanroomReceiver.class);
        ICleanroomProvider provider = Mockito.mock(ICleanroomProvider.class);
        when(receiver.getCleanroom()).thenReturn(provider);
        when(provider.isClean()).thenReturn(true);
        when(provider.checkCleanroomType(CleanroomType.CLEANROOM)).thenReturn(false);

        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> receiver, false, null);
        NBTTagCompound nullExtra = new NBTTagCompound();
        cond.onRecipeStart(context(null, nullExtra));
        assertTrue(nullExtra.isEmpty());

        NBTTagCompound plainExtra = new NBTTagCompound();
        cond.onRecipeStart(context(cleanRecipe(null), plainExtra));
        assertTrue(plainExtra.isEmpty());

        NBTTagCompound emptyTypeExtra = new NBTTagCompound();
        emptyTypeExtra.setTag(CleanroomRecipeCondition.CONDITION_ID, new NBTTagCompound());
        assertTrue(cond.requiresTickCheck(null, emptyTypeExtra));
        assertTrue(cond.testTick(context(null, emptyTypeExtra)));
        assertTrue(cond.testTick(context(null, new NBTTagCompound())));
        assertFalse(cond.requiresTickCheck(null, new NBTTagCompound()));
    }

    @Test
    void unknownCleanroomTypeNameInSnapshotResolvesNullAndPasses() {
        CleanroomRecipeCondition cond = new CleanroomRecipeCondition(() -> null, false, null);
        NBTTagCompound extra = new NBTTagCompound();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("type", "nonexistent_cleanroom_type_s2");
        extra.setTag(CleanroomRecipeCondition.CONDITION_ID, tag);

        assertTrue(cond.requiresTickCheck(null, extra));
        assertTrue(cond.testTick(context(null, extra)));
    }
}
