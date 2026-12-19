package gregtech.api.recipes.logic;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeSlotEdgeAndNbtTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_slot_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void lifecycleOverloadsAndTickCompletionTransitions() {
        RecipeSlot slot = new RecipeSlot(7);
        assertEquals(7, slot.getSlotIndex());
        assertEquals(RecipeSlot.State.IDLE, slot.getState());
        assertTrue(slot.isIdle());
        assertFalse(slot.tick());
        assertFalse(slot.decreaseProgress());
        assertEquals(0.0, slot.getProgressPercent());

        Recipe r = RecipeUnitTestFixtures.recipe(2, 50);
        slot.startRecipe(r, 2, 50, Collections.emptyList(), Collections.emptyList(), 3, "named");
        assertTrue(slot.isRunning());
        assertEquals("named", slot.getRecipeDisplayName());
        assertEquals(3, slot.getParallelCount());
        assertEquals(3, slot.getTotalOperations());
        assertEquals(50L, slot.getPowerReservation());
        assertEquals(0.5, slot.getProgressPercent(), 1e-9);
        assertFalse(slot.tick());
        assertEquals(2, slot.getProgressTime());
        assertTrue(slot.tick());
        assertTrue(slot.isCompleted());
        assertFalse(slot.tick());
        assertFalse(slot.decreaseProgress());
    }

    @Test
    void extraDataToStringAndResetClearSlotState() {
        RecipeSlot slot = new RecipeSlot(7);
        slot.startRecipe(RecipeUnitTestFixtures.recipe(2, 50), 2, 50,
                Collections.emptyList(), Collections.emptyList(), 3, "named");
        NBTTagCompound custom = new NBTTagCompound();
        custom.setInteger("x", 9);
        slot.setExtraData(custom);
        assertEquals(9, slot.getExtraData().getInteger("x"));
        assertTrue(slot.toString().contains("index=7"));

        slot.reset();
        assertTrue(slot.isIdle());
        assertNull(slot.getSourceRecipe());
        assertEquals("", slot.getRecipeDisplayName());
        assertEquals(1, slot.getParallelCount());
        assertEquals(0L, slot.getPowerReservation());
    }

    @Test
    void startRecipeClampsNegativePowerReservationAndCopiesNonArrayLists() {
        RecipeSlot slot = new RecipeSlot(0);
        slot.startRecipe(RecipeUnitTestFixtures.recipe(4, -10), 4, -10,
                Collections.singletonList(new ItemStack(Items.IRON_INGOT, 2)),
                Collections.singletonList(new FluidStack(fluid, 100)), 2, 4, "neg", -10);
        assertEquals(0L, slot.getPowerReservation());
        assertEquals(-10L, slot.getRecipeEUt());
        assertEquals(1, slot.getItemOutputs().size());
        assertEquals(1, slot.getFluidOutputs().size());
        slot.setPaused(true);
        assertTrue(slot.isPaused());
    }

    @Test
    void serializeAndDeserializeRoundTripsItemsFluidsExtraDataAndLegacyReservation() {
        RecipeSlot src = new RecipeSlot(2);
        src.startRecipe(RecipeUnitTestFixtures.recipe(10, 64), 10, 64,
                Arrays.asList(new ItemStack(Items.IRON_INGOT, 3)),
                Arrays.asList(new FluidStack(fluid, 250)), 2, 6, "trip", 96);
        src.getExtraData().setString("k", "val");
        NBTTagCompound tag = src.serializeNBT();

        RecipeSlot loaded = new RecipeSlot(2);
        loaded.deserializeNBT(tag);
        assertEquals(RecipeSlot.State.RUNNING, loaded.getState());
        assertEquals(96L, loaded.getPowerReservation());
        assertEquals(6, loaded.getTotalOperations());
        assertEquals("trip", loaded.getRecipeDisplayName());
        assertEquals(3, loaded.getItemOutputs().get(0).getCount());
        assertEquals(250, loaded.getFluidOutputs().get(0).amount);
        assertEquals("val", loaded.getExtraData().getString("k"));
        assertNotSame(tag.getCompoundTag("extraData"), loaded.getExtraData());

        tag.removeTag("powerReservation");
        tag.setLong("recipeEUt", 40L);
        RecipeSlot legacy = new RecipeSlot(2);
        legacy.deserializeNBT(tag);
        assertEquals(40L, legacy.getPowerReservation());

        tag.setLong("recipeEUt", -25L);
        legacy.deserializeNBT(tag);
        assertEquals(0L, legacy.getPowerReservation());
    }

    @Test
    void corruptStateOrdinalsDefaultToIdleAndIdleRoundTripsCleanly() {
        RecipeSlot idle = new RecipeSlot(1);
        NBTTagCompound idleTag = idle.serializeNBT();
        assertFalse(idleTag.hasKey("itemOutputs"));

        RecipeSlot loaded = new RecipeSlot(1);
        loaded.deserializeNBT(idleTag);
        assertEquals(RecipeSlot.State.IDLE, loaded.getState());
        assertTrue(loaded.getExtraData().isEmpty());

        NBTTagCompound negative = new NBTTagCompound();
        negative.setInteger("state", -1);
        loaded.deserializeNBT(negative);
        assertEquals(RecipeSlot.State.IDLE, loaded.getState());

        NBTTagCompound tooLarge = new NBTTagCompound();
        tooLarge.setInteger("state", RecipeSlot.State.values().length);
        loaded.deserializeNBT(tooLarge);
        assertEquals(RecipeSlot.State.IDLE, loaded.getState());
    }

    @Test
    void unknownFluidTagInNbtIsSkippedWithoutNpeOnReserialize() {
        RecipeSlot src = new RecipeSlot(0);
        src.startRecipe(RecipeUnitTestFixtures.recipe(10, 16), 10, 16,
                Collections.emptyList(), Collections.singletonList(new FluidStack(fluid, 100)), 1);
        NBTTagCompound tag = src.serializeNBT();
        NBTTagList fluids = tag.getTagList("fluidOutputs", 10);
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("FluidName", "s2_missing_mod_fluid_never_registered");
        unknown.setInteger("Amount", 500);
        fluids.appendTag(unknown);

        RecipeSlot loaded = new RecipeSlot(0);
        loaded.deserializeNBT(tag);
        assertEquals(1, loaded.getFluidOutputs().size());
        assertEquals(100, loaded.getFluidOutputs().get(0).amount);
        assertEquals(1, loaded.serializeNBT().getTagList("fluidOutputs", 10).tagCount());
    }

    @Test
    void decreaseProgressFollowsResetRecipeOnPowerLoss() {
        boolean prev = ConfigHolder.machines.resetRecipeOnPowerLoss;
        try {
            RecipeSlot slot = new RecipeSlot(0);
            slot.startRecipe(RecipeUnitTestFixtures.recipe(10, 16), 10, 16,
                    Collections.emptyList(), Collections.emptyList(), 1);
            slot.tick();
            ConfigHolder.machines.resetRecipeOnPowerLoss = false;
            assertFalse(slot.decreaseProgress());
            assertEquals(0, slot.getProgressTime());
            ConfigHolder.machines.resetRecipeOnPowerLoss = true;
            assertTrue(slot.decreaseProgress());
        } finally {
            ConfigHolder.machines.resetRecipeOnPowerLoss = prev;
        }
    }
}
