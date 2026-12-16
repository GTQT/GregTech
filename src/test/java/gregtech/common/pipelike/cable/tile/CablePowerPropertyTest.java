package gregtech.common.pipelike.cable.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.cable.Insulation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CablePowerPropertyTest {

    @Property
    void cableDeliveredVoltageIsMonotonicInPathLengthAndNeverExceedsSource(
            @ForAll @LongRange(min = 1, max = 1_000_000L) long sourceVoltage,
            @ForAll @LongRange(min = 1, max = 1_000_000L) long cableMaxVoltage,
            @ForAll @IntRange(min = 0, max = 512) int lossPerBlock,
            @ForAll @IntRange(min = 1, max = 128) int shortPath,
            @ForAll @IntRange(min = 0, max = 128) int extraBlocks) {
        long shortLoss = (long) lossPerBlock * shortPath;
        long longLoss = (long) lossPerBlock * (shortPath + extraBlocks);

        long shortDelivered = CableThermalMath.computeDeliveredVoltage(sourceVoltage, shortLoss, cableMaxVoltage);
        long longDelivered = CableThermalMath.computeDeliveredVoltage(sourceVoltage, longLoss, cableMaxVoltage);

        assertTrue(shortDelivered >= 0L && shortDelivered <= sourceVoltage);
        assertTrue(shortDelivered <= cableMaxVoltage);
        assertTrue(longDelivered >= 0L && longDelivered <= shortDelivered);
    }

    @Property
    void overAmperageAndOverVoltageHeatInvariantsHoldAcrossRandomInputs(
            @ForAll @LongRange(min = 0, max = 100_000L) long maxAmperage,
            @ForAll @LongRange(min = 0, max = 100_000L) long ampsA,
            @ForAll @LongRange(min = 0, max = 100_000L) long ampsB,
            @ForAll @IntRange(min = 0, max = 14) int maxTier,
            @ForAll @IntRange(min = 0, max = 14) int sourceTier) {
        int heatA = CableThermalMath.computeOverAmperageHeat(ampsA, maxAmperage);
        int heatB = CableThermalMath.computeOverAmperageHeat(ampsB, maxAmperage);

        assertEquals(ampsA > maxAmperage, heatA > 0);
        if (ampsA <= ampsB) {
            assertTrue(heatA <= heatB);
        }

        int overVoltHeat = CableThermalMath.computeOverVoltageHeat(sourceTier, maxTier);
        int higherTierHeat = CableThermalMath.computeOverVoltageHeat(sourceTier + 1, maxTier);
        assertTrue(overVoltHeat >= 36);
        assertTrue(higherTierHeat >= overVoltHeat);
    }

    @Property
    void insulationModificationScalesAmperageAndPreservesSuperconductorLoss(
            @ForAll @IntRange(min = 0, max = 9) int insulationOrdinal,
            @ForAll @LongRange(min = 8, max = 2_147_483_648L) long voltage,
            @ForAll @IntRange(min = 1, max = 64) int baseAmperage,
            @ForAll @IntRange(min = 0, max = 256) int baseLoss,
            @ForAll boolean superconductor) {
        MarkerMaterialRegistry prevMarker = GregTechAPI.markerMaterialRegistry;
        Material prevStone = Materials.Stone;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        try {
            Insulation insulation = Insulation.VALUES[insulationOrdinal];
            WireProperties modified = insulation.modifyProperties(
                    new WireProperties(voltage, baseAmperage, baseLoss, superconductor));
            assertEquals(voltage, modified.getVoltage());
            assertEquals(baseAmperage * insulation.amperage, modified.getAmperage());
            assertEquals(superconductor, modified.isSuperconductor());
            assertTrue(modified.getLossPerBlock() >= 0);
            if (superconductor) assertEquals(0, modified.getLossPerBlock());
            else if (baseLoss > 0) assertEquals(baseLoss * insulation.lossMultiplier, modified.getLossPerBlock());
        } finally {
            Materials.Stone = prevStone;
            GregTechAPI.markerMaterialRegistry = prevMarker;
        }
    }

    @Property
    void coolingStrictlyProgressesTowardAmbientWithoutUndershoot(
            @ForAll @IntRange(min = 294, max = 2999) int temperature) {
        int cooled = CableThermalMath.computeCooledTemperature(temperature);
        assertTrue(cooled < temperature);
        assertTrue(cooled >= CableThermalMath.DEFAULT_TEMPERATURE);
    }
}
