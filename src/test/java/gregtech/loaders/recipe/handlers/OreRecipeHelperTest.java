package gregtech.loaders.recipe.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OreRecipeHelperTest {

    @Test
    void outputCountsMultiplyAndSaturateSafely() {
        assertEquals(0, OreRecipeHelper.oreOutputCount(0, 2, false));
        assertEquals(0, OreRecipeHelper.oreOutputCount(2, 0, true));
        assertEquals(6, OreRecipeHelper.oreOutputCount(3, 2, false));
        assertEquals(12, OreRecipeHelper.oreOutputCount(3, 2, true));
        assertEquals(Integer.MAX_VALUE, OreRecipeHelper.oreOutputCount(Integer.MAX_VALUE, 1, true));

        assertEquals(0, OreRecipeHelper.saturatedMultiplyCount(0, 5));
        assertEquals(0, OreRecipeHelper.saturatedMultiplyCount(5, 0));
        assertEquals(20, OreRecipeHelper.saturatedMultiplyCount(4, 5));
        assertEquals(Integer.MAX_VALUE, OreRecipeHelper.saturatedMultiplyCount(Integer.MAX_VALUE, 2));
    }

    @Test
    void smeltingFormFurnaceAndDirtyDustDurationBehaveAsExpected() {
        assertEquals(OreRecipeHelper.SMELT_INGOT, OreRecipeHelper.selectSmeltingForm(true, true));
        assertEquals(OreRecipeHelper.SMELT_INGOT, OreRecipeHelper.selectSmeltingForm(true, false));
        assertEquals(OreRecipeHelper.SMELT_GEM, OreRecipeHelper.selectSmeltingForm(false, true));
        assertEquals(OreRecipeHelper.SMELT_DUST, OreRecipeHelper.selectSmeltingForm(false, false));

        assertTrue(OreRecipeHelper.usesNormalFurnace(false));
        assertFalse(OreRecipeHelper.usesNormalFurnace(true));

        assertEquals(1, OreRecipeHelper.computeDirtyDustDuration(0L));
        assertEquals(1, OreRecipeHelper.computeDirtyDustDuration(-3L));
        assertEquals(80, OreRecipeHelper.computeDirtyDustDuration(20L));
        assertEquals((Integer.MAX_VALUE / 4) * 4, OreRecipeHelper.computeDirtyDustDuration(Integer.MAX_VALUE / 4L));
        assertEquals(Integer.MAX_VALUE, OreRecipeHelper.computeDirtyDustDuration(Integer.MAX_VALUE / 4L + 1L));
    }

    @Test
    void separatorSecondaryParametersSwitchBetweenNuggetAndDust() {
        assertTrue(OreRecipeHelper.useSeparatorNuggetOutput(0, true));
        assertFalse(OreRecipeHelper.useSeparatorNuggetOutput(1200, true));
        assertFalse(OreRecipeHelper.useSeparatorNuggetOutput(0, false));

        assertEquals(2, OreRecipeHelper.separatorSecondaryCount(true));
        assertEquals(1, OreRecipeHelper.separatorSecondaryCount(false));
        assertEquals(2000, OreRecipeHelper.separatorSecondaryChance(true));
        assertEquals(500, OreRecipeHelper.separatorSecondaryChance(false));
        assertEquals(600, OreRecipeHelper.separatorSecondaryBoost(true));
        assertEquals(150, OreRecipeHelper.separatorSecondaryBoost(false));
    }

    @Test
    void oreSmeltingNeverProducesDust() {
        assertTrue(OreRecipeHelper.canSmeltOre(OreRecipeHelper.SMELT_INGOT, true));
        assertTrue(OreRecipeHelper.canSmeltOre(OreRecipeHelper.SMELT_GEM, true));
        assertFalse(OreRecipeHelper.canSmeltOre(OreRecipeHelper.SMELT_DUST, true));
        assertFalse(OreRecipeHelper.canSmeltOre(OreRecipeHelper.SMELT_INGOT, false));
    }

    @Test
    void sifterChancesAndBoostsCoverAllSlotsAndRejectUnknownSlot() {
        int[] normalChances = { 300, 1000, 3500, 5000, 2500, 3500 };
        int[] highChances = { 500, 1500, 5000, 2500, 2000, 3000 };
        int[] normalBoosts = { 100, 150, 500, 750, 300, 400 };
        int[] highBoosts = { 150, 200, 1000, 500, 500, 350 };
        for (int slot = 0; slot < 6; slot++) {
            assertEquals(normalChances[slot], OreRecipeHelper.sifterChance(false, slot));
            assertEquals(highChances[slot], OreRecipeHelper.sifterChance(true, slot));
            assertEquals(normalBoosts[slot], OreRecipeHelper.sifterBoost(false, slot));
            assertEquals(highBoosts[slot], OreRecipeHelper.sifterBoost(true, slot));
        }
        assertThrows(IllegalArgumentException.class, () -> OreRecipeHelper.sifterChance(false, -1));
        assertThrows(IllegalArgumentException.class, () -> OreRecipeHelper.sifterChance(true, 6));
        assertThrows(IllegalArgumentException.class, () -> OreRecipeHelper.sifterBoost(false, -1));
        assertThrows(IllegalArgumentException.class, () -> OreRecipeHelper.sifterBoost(true, 6));
    }
}
