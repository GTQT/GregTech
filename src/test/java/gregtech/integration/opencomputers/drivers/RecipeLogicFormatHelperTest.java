package gregtech.integration.opencomputers.drivers;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecipeLogicFormatHelperTest {

    private static IModuleManager prevModules;
    private static Fluid testFluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("oc_fmt_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void formatCurrentRecipeReturnsNullWhenInactiveOrMissing() {
        Recipe empty = RecipeUnitTestFixtures.recipe(20, 30);

        assertNull(RecipeLogicFormatHelper.formatCurrentRecipe(null, true));
        assertNull(RecipeLogicFormatHelper.formatCurrentRecipe(empty, false));

        Map<String, Object> minimal = RecipeLogicFormatHelper.formatCurrentRecipe(empty, true);
        assertNotNull(minimal);
        assertEquals(20, minimal.get("duration"));
        assertEquals(30L, minimal.get("EUt"));
        assertFalse(minimal.containsKey("itemInputs"));
        assertFalse(minimal.containsKey("fluidOutputs"));
    }

    @Test
    void formatCurrentRecipePopulatesAllInputOutputAndChancedSections() {
        Recipe full = new SimpleRecipeBuilder()
                .inputs(new ItemStack(Items.STICK, 2))
                .outputs(new ItemStack(Items.APPLE, 3))
                .chancedOutput(new ItemStack(Items.COAL, 1), 2500, 500)
                .fluidInputs(new FluidStack(testFluid, 250))
                .fluidOutputs(new FluidStack(testFluid, 100))
                .chancedFluidOutput(new FluidStack(testFluid, 50), 1000, 250)
                .duration(40).EUt(120)
                .build().getResult();

        Map<String, Object> formatted = RecipeLogicFormatHelper.formatCurrentRecipe(full, true);
        assertNotNull(formatted);
        assertEquals(40, formatted.get("duration"));
        assertEquals(120L, formatted.get("EUt"));
        assertEquals(1, ((List<?>) formatted.get("itemInputs")).size());
        assertEquals(1, ((List<?>) formatted.get("fluidInputs")).size());
        assertEquals(1, ((List<?>) formatted.get("itemOutputs")).size());
        assertEquals(1, ((List<?>) formatted.get("chancedItemOutput")).size());
        assertEquals(1, ((List<?>) formatted.get("fluidOutputs")).size());
        assertEquals(1, ((List<?>) formatted.get("chancedFluidOutput")).size());
    }

    @Test
    void formatInventorySkipsEmptyAndNullSlots() {
        assertTrue(RecipeLogicFormatHelper.formatInventory(null).isEmpty());

        IItemHandler handler = mock(IItemHandler.class);
        when(handler.getSlots()).thenReturn(3);
        when(handler.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        when(handler.getStackInSlot(1)).thenReturn(new ItemStack(Items.STICK, 5));
        when(handler.getStackInSlot(2)).thenReturn(null);
        when(handler.getStackInSlot(3)).thenThrow(new IndexOutOfBoundsException("slot 3"));

        List<Map<String, Object>> result = RecipeLogicFormatHelper.formatInventory(handler);
        assertEquals(1, result.size());
        assertEquals(5, result.get(0).get("count"));
        assertEquals(new ItemStack(Items.STICK).getDisplayName(), result.get(0).get("name"));
    }

    @Test
    void formatTanksHandlesNullEmptyAndFilledTanks() {
        assertTrue(RecipeLogicFormatHelper.formatTanks(null).isEmpty());

        ITankEntry emptyTank = mock(ITankEntry.class);
        when(emptyTank.getFluid()).thenReturn(null);
        ITankEntry filledTank = mock(ITankEntry.class);
        when(filledTank.getFluid()).thenReturn(new FluidStack(testFluid, 750));

        IMultipleTankHandler tanks = mock(IMultipleTankHandler.class);
        when(tanks.getFluidTanks()).thenReturn(Arrays.asList(emptyTank, filledTank));

        List<Map<String, Object>> result = RecipeLogicFormatHelper.formatTanks(tanks);
        assertEquals(2, result.size());
        assertEquals(0, result.get(0).get("amount"));
        assertNull(result.get(0).get("name"));
        assertEquals(750, result.get(1).get("amount"));
        assertEquals(testFluid.getName(), result.get(1).get("name"));
    }
}
