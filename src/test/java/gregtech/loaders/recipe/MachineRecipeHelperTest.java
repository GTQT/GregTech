package gregtech.loaders.recipe;

import gregtech.api.recipes.crafting.Component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MachineRecipeHelperTest {

    @Test
    void prepareRecipeResolvesComponentsAtAllIndicesIncludingOneRowRecipes() {
        Component hull = new Component.Builder().entry(1, "hullLv").build();
        Component motor = new Component.Builder().entry(1, "motorLv").build();
        Object[] oneRow = { "HM", 'H', hull, 'M', motor };

        Object[] prepared = MachineRecipeHelper.prepareRecipe(1, oneRow);

        assertNotNull(prepared);
        assertNotSame(oneRow, prepared);
        assertSame(hull, oneRow[2]);
        assertEquals("HM", prepared[0]);
        assertEquals('H', prepared[1]);
        assertEquals("hullLv", prepared[2]);
        assertEquals('M', prepared[3]);
        assertEquals("motorLv", prepared[4]);
    }

    @Test
    void prepareRecipeReturnsNullOnEmptyOrMissingTierIngredient() {
        Component lvOnly = new Component.Builder().entry(1, "hullLv").build();
        assertNull(MachineRecipeHelper.prepareRecipe(1, null));
        assertNull(MachineRecipeHelper.prepareRecipe(1, new Object[0]));
        assertNull(MachineRecipeHelper.prepareRecipe(2, new Object[] { "H", 'H', lvOnly }));

        Object[] plain = { "AAA", 'A', "ingotIron" };
        Object[] prepared = MachineRecipeHelper.prepareRecipe(3, plain);
        assertNotNull(prepared);
        assertEquals("ingotIron", prepared[2]);
    }

    @Test
    void pbfAlloySmelterAndPairedListCalculationsHandleBoundsAndOverflow() {
        assertEquals(1, MachineRecipeHelper.computePbfDuration(0, 1.0D));
        assertEquals(1, MachineRecipeHelper.computePbfDuration(1800, 0.0D));
        assertEquals(1, MachineRecipeHelper.computePbfDuration(1800, -1.0D));
        assertEquals(1, MachineRecipeHelper.computePbfDuration(1800, Double.NaN));
        assertEquals(1, MachineRecipeHelper.computePbfDuration(1800, Double.POSITIVE_INFINITY));
        assertEquals(1, MachineRecipeHelper.computePbfDuration(1, 0.25D));
        assertEquals(900, MachineRecipeHelper.computePbfDuration(1800, 0.5D));
        assertEquals(Integer.MAX_VALUE, MachineRecipeHelper.computePbfDuration(14400, 1e9D));

        assertEquals(1, MachineRecipeHelper.computeAlloySmelterDuration(0L));
        assertEquals(1, MachineRecipeHelper.computeAlloySmelterDuration(-5L));
        assertEquals(200, MachineRecipeHelper.computeAlloySmelterDuration(4L));
        assertEquals((Integer.MAX_VALUE / 50) * 50,
                MachineRecipeHelper.computeAlloySmelterDuration(Integer.MAX_VALUE / 50L));
        assertEquals(Integer.MAX_VALUE,
                MachineRecipeHelper.computeAlloySmelterDuration(Integer.MAX_VALUE / 50L + 1L));

        assertEquals(0, MachineRecipeHelper.computePairedListSize(0, 4));
        assertEquals(0, MachineRecipeHelper.computePairedListSize(4, 0));
        assertEquals(0, MachineRecipeHelper.computePairedListSize(-1, 4));
        assertEquals(3, MachineRecipeHelper.computePairedListSize(3, 5));
        assertEquals(2, MachineRecipeHelper.computePairedListSize(5, 2));
    }

    @Test
    void pbfSteelDurationsUseHalvedGt5uBaseValuesAndCokeRatio() {
        assertEquals(3600, MachineRecipeHelper.PBF_INGOT_BASE_DURATION);
        assertEquals(32400, MachineRecipeHelper.PBF_BLOCK_BASE_DURATION);
        assertEquals(2400, MachineRecipeHelper.PBF_SMELTING_BASE_DURATION);
        assertEquals(2400,
                MachineRecipeHelper.computePbfDuration(MachineRecipeHelper.PBF_INGOT_BASE_DURATION,
                        MachineRecipeHelper.PBF_COKE_TIME_MULTIPLIER));
        assertEquals(21600,
                MachineRecipeHelper.computePbfDuration(MachineRecipeHelper.PBF_BLOCK_BASE_DURATION,
                        MachineRecipeHelper.PBF_COKE_TIME_MULTIPLIER));
    }
}
