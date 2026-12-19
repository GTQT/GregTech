package gregtech.api.recipes.logic;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeSlotNbtPitestTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s13b_slot_pitest_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static RecipeSlot populatedSlot(int index) {
        RecipeSlot slot = new RecipeSlot(index);
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(Items.IRON_INGOT, 3));
        List<FluidStack> fluids = new ArrayList<>();
        fluids.add(new FluidStack(fluid, 250));
        slot.startRecipe(RecipeUnitTestFixtures.recipe(12, 64), 12, 64, items, fluids, 4, 8, "iron", 96);
        slot.tick();
        slot.tick();
        slot.setPaused(true);
        slot.getExtraData().setString("k", "v");
        return slot;
    }

    private static void assertCleanReset(RecipeSlot slot) {
        assertTrue(slot.isIdle());
        assertNull(slot.getSourceRecipe());
        assertEquals(0, slot.getProgressTime());
        assertEquals(0, slot.getMaxProgressTime());
        assertEquals(0L, slot.getRecipeEUt());
        assertEquals(0L, slot.getPowerReservation());
        assertEquals("", slot.getRecipeDisplayName());
        assertTrue(slot.getItemOutputs().isEmpty());
        assertTrue(slot.getFluidOutputs().isEmpty());
        assertFalse(slot.isPaused());
        assertEquals(1, slot.getParallelCount());
        assertEquals(1, slot.getTotalOperations());
        assertTrue(slot.getExtraData().isEmpty());
    }

    @Test
    void startRecipeKeepsArrayListsAndIsIdleReturnsFalseWhenActiveOrCompleted() {
        RecipeSlot slot = new RecipeSlot(5);
        ArrayList<ItemStack> items = new ArrayList<>(Collections.singletonList(new ItemStack(Items.STICK)));
        ArrayList<FluidStack> fluids = new ArrayList<>(Collections.singletonList(new FluidStack(fluid, 50)));
        slot.startRecipe(RecipeUnitTestFixtures.recipe(1, 16), 1, 16, items, fluids, 2, 2, "s", 16);
        assertSame(items, slot.getItemOutputs());
        assertSame(fluids, slot.getFluidOutputs());
        assertFalse(slot.isIdle());
        assertTrue(slot.tick());
        assertFalse(slot.isIdle());
    }

    @Test
    void serializeNbtWritesSlotIndexProgressMaxProgressAndEUt() {
        RecipeSlot slot = populatedSlot(5);
        NBTTagCompound tag = slot.serializeNBT();
        assertEquals(5, tag.getInteger("slotIndex"));
        assertEquals(3, tag.getInteger("progressTime"));
        assertEquals(12, tag.getInteger("maxProgressTime"));
        assertEquals(64L, tag.getLong("recipeEUt"));
        assertEquals(96L, tag.getLong("powerReservation"));
        assertEquals(4, tag.getInteger("parallelCount"));
        assertEquals(8, tag.getInteger("totalOperations"));
    }

    @Test
    void deserializeIdleOrInvalidOrdinalResetsAllFieldsOnReusedSlot() {
        RecipeSlot reused = populatedSlot(3);
        NBTTagCompound idleTag = new NBTTagCompound();
        idleTag.setInteger("state", RecipeSlot.State.IDLE.ordinal());
        idleTag.setInteger("parallelCount", 0);
        idleTag.setInteger("totalOperations", 0);
        reused.deserializeNBT(idleTag);
        assertCleanReset(reused);

        reused = populatedSlot(3);
        NBTTagCompound tooLarge = new NBTTagCompound();
        tooLarge.setInteger("state", RecipeSlot.State.values().length);
        tooLarge.setInteger("parallelCount", 99);
        reused.deserializeNBT(tooLarge);
        assertCleanReset(reused);

        reused = populatedSlot(3);
        NBTTagCompound negative = new NBTTagCompound();
        negative.setInteger("state", -1);
        reused.deserializeNBT(negative);
        assertCleanReset(reused);
    }

    @Test
    void deserializeCompletedStateRestoresAllPayloadFields() {
        RecipeSlot src = populatedSlot(2);
        NBTTagCompound tag = src.serializeNBT();
        tag.setInteger("state", RecipeSlot.State.COMPLETED.ordinal());
        RecipeSlot target = new RecipeSlot(2);
        target.deserializeNBT(tag);
        assertTrue(target.isCompleted());
        assertEquals(3, target.getProgressTime());
        assertEquals(12, target.getMaxProgressTime());
        assertEquals(64L, target.getRecipeEUt());
        assertEquals(1, target.getItemOutputs().size());
        assertEquals(1, target.getFluidOutputs().size());
        assertEquals("v", target.getExtraData().getString("k"));
    }
}
