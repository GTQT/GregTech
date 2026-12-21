package gregtech.integration.forestry.recipes;

import gregtech.api.GTValues;
import gregtech.api.unification.ore.OrePrefix;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombRecipeMathHelperTest {

    @Test
    void chanceConversionAndDustResolutionCoverAllMultiples() {
        assertTrue(CombRecipeMathHelper.isGuaranteedChance(1.0f));
        assertTrue(CombRecipeMathHelper.isGuaranteedChance(1.5f));
        assertFalse(CombRecipeMathHelper.isGuaranteedChance(0.9999f));
        assertEquals(1, CombRecipeMathHelper.centrifugeChanceFromFloat(0.0f));
        assertEquals(2500, CombRecipeMathHelper.centrifugeChanceFromFloat(0.25f));

        assertSame(OrePrefix.dust, CombRecipeMathHelper.resolveDustPrefix(9));
        assertEquals(1, CombRecipeMathHelper.resolveDustCount(9));
        assertSame(OrePrefix.dust, CombRecipeMathHelper.resolveDustPrefix(36));
        assertEquals(4, CombRecipeMathHelper.resolveDustCount(36));
        assertSame(OrePrefix.dustSmall, CombRecipeMathHelper.resolveDustPrefix(8));
        assertEquals(2, CombRecipeMathHelper.resolveDustCount(8));
        assertSame(OrePrefix.dustTiny, CombRecipeMathHelper.resolveDustPrefix(5));
        assertEquals(5, CombRecipeMathHelper.resolveDustCount(5));
        assertSame(OrePrefix.dustTiny, CombRecipeMathHelper.resolveDustPrefix(0));
        assertEquals(1, CombRecipeMathHelper.resolveDustCount(-3));
    }

    @Test
    void stackSizeNormalizationAndDurationHelpersHandleNullAndBounds() {
        assertArrayEquals(new int[0], CombRecipeMathHelper.normalizeStackSizes(null, 0));
        assertArrayEquals(new int[] { 0, 0, 0 }, CombRecipeMathHelper.normalizeStackSizes(null, 3));
        assertArrayEquals(new int[] { 9, 0 }, CombRecipeMathHelper.normalizeStackSizes(new int[] { 9 }, 2));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.normalizeStackSizes(null, -1));

        assertEquals(50, CombRecipeMathHelper.boostedDuration(100, 2));
        assertEquals(1, CombRecipeMathHelper.boostedDuration(2, 10));
        assertEquals(100, CombRecipeMathHelper.boostedDuration(100, 0));

        assertEquals(200, CombRecipeMathHelper.combProductDuration(0));
        assertEquals(1000, CombRecipeMathHelper.combProductDuration(4));
        assertTrue(CombRecipeMathHelper.useBasicHoneycombExtract(3));
        assertFalse(CombRecipeMathHelper.useBasicHoneycombExtract(4));
    }

    @Test
    void voltageTierEnergyTimeFluidAndMutagenFormulasAvoidMaxOverflow() {
        assertEquals(8, CombRecipeMathHelper.voltageForTier(0));
        assertEquals(5, CombRecipeMathHelper.centrifugeEnergy(0));
        assertEquals(30, CombRecipeMathHelper.centrifugeEnergy(1));
        assertEquals(384, CombRecipeMathHelper.autoclaveEnergy(1));
        assertEquals(6144, CombRecipeMathHelper.autoclaveEnergy(5));
        assertEquals(64, CombRecipeMathHelper.chemicalTime(0));
        assertEquals(96, CombRecipeMathHelper.chemicalTime(1));
        assertEquals(128, CombRecipeMathHelper.centrifugeTime(0));
        assertEquals(256, CombRecipeMathHelper.centrifugeTime(2));

        assertEquals(90, CombRecipeMathHelper.mutagenAmount(0));
        assertEquals(90, CombRecipeMathHelper.mutagenAmount(1));
        assertEquals(0, CombRecipeMathHelper.mutagenAmount(2));
        assertEquals(90, CombRecipeMathHelper.mutagenAmount(3));
        assertEquals(180, CombRecipeMathHelper.mutagenAmount(4));

        int maxTier = GTValues.V.length - 1;
        assertTrue(CombRecipeMathHelper.chemicalEnergy(maxTier) > 0);
        assertTrue(CombRecipeMathHelper.autoclaveEnergy(maxTier) > 0);
        assertTrue(CombRecipeMathHelper.centrifugeEnergy(maxTier) > 0);
    }

    @Test
    void chemicalFluidAmountAndInvalidTierBoundsMatchSpecification() {
        assertEquals(500, CombRecipeMathHelper.chemicalFluidAmount(0));
        assertEquals(1000, CombRecipeMathHelper.chemicalFluidAmount(1));
        assertEquals(1000, CombRecipeMathHelper.chemicalFluidAmount(2));
        assertEquals(125, CombRecipeMathHelper.chemicalFluidAmount(3));
        assertEquals(125, CombRecipeMathHelper.chemicalFluidAmount(4));
        assertEquals(500, CombRecipeMathHelper.chemicalFluidAmount(5));
        assertEquals(125, CombRecipeMathHelper.chemicalFluidAmount(6));
        assertEquals(250, CombRecipeMathHelper.chemicalFluidAmount(7));
        assertEquals(500, CombRecipeMathHelper.chemicalFluidAmount(8));
    }

    @Test
    void invalidTierOrdinalRejectedAcrossAllTierFormulas() {
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.voltageForTier(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.chemicalEnergy(GTValues.V.length));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.chemicalFluidAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.autoclaveEnergy(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.centrifugeEnergy(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.centrifugeTime(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.chemicalTime(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.combProductDuration(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.mutagenAmount(-1));
        assertThrows(IllegalArgumentException.class, () -> CombRecipeMathHelper.useBasicHoneycombExtract(-1));
    }

    @Property
    void allValidTiersProduceStrictlyPositiveEnergiesAndTimes(
                                                             @ForAll @IntRange(min = 0, max = 14) int tier) {
        assertTrue(CombRecipeMathHelper.voltageForTier(tier) > 0);
        assertTrue(CombRecipeMathHelper.chemicalEnergy(tier) > 0);
        assertTrue(CombRecipeMathHelper.autoclaveEnergy(tier) >= CombRecipeMathHelper.chemicalEnergy(tier));
        assertTrue(CombRecipeMathHelper.centrifugeEnergy(tier) > 0);
        assertTrue(CombRecipeMathHelper.chemicalTime(tier) > 0);
        assertTrue(CombRecipeMathHelper.centrifugeTime(tier) > 0);
        assertTrue(CombRecipeMathHelper.chemicalFluidAmount(tier) > 0);
    }
}
