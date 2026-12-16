package gregtech.common.pipelike.heat.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.heat.HeatConductorType;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Scale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatConservationPropertyTest {

    @Property
    void routeEfficiencyIsBoundedAndMonotonicAcrossPathLengthsAndLosses(
            @ForAll @FloatRange(min = 0.0f, max = 0.99f) float lossPerBlock,
            @ForAll @IntRange(min = 1, max = 64) int shortLen,
            @ForAll @IntRange(min = 0, max = 64) int extraLen) {
        float eff = 1.0f;
        for (int i = 0; i < shortLen; i++) {
            eff = HeatTransferMath.applySegmentLoss(eff, lossPerBlock);
        }
        float shortEff = eff;
        for (int i = 0; i < extraLen; i++) {
            eff = HeatTransferMath.applySegmentLoss(eff, lossPerBlock);
        }
        assertTrue(shortEff >= 0.0f && shortEff <= 1.0f);
        assertTrue(eff >= 0.0f && eff <= shortEff);
    }

    @Property
    void routeOfferAndSourceConsumptionStrictlyConserveHeatWithinCap(
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long budget,
            @ForAll @IntRange(min = 1, max = 1_000_000) int minPipeTransfer,
            @ForAll @FloatRange(min = 0.001f, max = 1.0f) @Scale(4) float efficiency,
            @ForAll @FloatRange(min = 0.0f, max = 1.0f) @Scale(3) float acceptFraction) {
        long routeBudget = Math.min(budget, minPipeTransfer);
        long offered = HeatTransferMath.computeOfferedHeat(routeBudget, efficiency);
        assertTrue(offered >= 0L && offered <= routeBudget);

        long accepted = Math.min(offered, (long) (offered * (double) acceptFraction));
        long consumed = HeatTransferMath.computeSourceHeatConsumed(accepted, routeBudget, efficiency);

        assertTrue(accepted >= 0L && accepted <= offered);
        assertTrue(consumed >= accepted);
        assertTrue(consumed <= routeBudget);
        assertTrue(consumed <= budget);
    }

    @Property
    void conductorTypeModificationPreservesMaxTempAndBoundsLoss(
            @ForAll @IntRange(min = 0, max = 9) int typeOrdinal,
            @ForAll @IntRange(min = 300, max = 10000) int maxTemp,
            @ForAll @IntRange(min = 1, max = 10000) int baseTransfer,
            @ForAll @FloatRange(min = 0.0f, max = 0.99f) float baseLoss) {
        MarkerMaterialRegistry previous = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        Material prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        try {
            HeatConductorType type = HeatConductorType.VALUES[typeOrdinal];
            HeatConductorProperties base = new HeatConductorProperties(maxTemp, baseTransfer, baseLoss);
            HeatConductorProperties modified = type.modifyProperties(base);

            assertEquals(maxTemp, modified.getMaxTemperature());
            assertEquals(baseTransfer * type.heatMultiplier, modified.getHeatTransfer());
            assertTrue(modified.getHeatLossPerBlock() >= 0.0f && modified.getHeatLossPerBlock() <= 0.99f);
        } finally {
            Materials.Stone = prevStone;
            GregTechAPI.markerMaterialRegistry = previous;
        }
    }

    @Property
    void operatingTemperatureNeverExceedsLimitAndNeverExplodesAtOrBelowLimit(
            @ForAll @IntRange(min = 300, max = 10000) int maxTemp,
            @ForAll @IntRange(min = 0, max = 15000) int rawTemp) {
        int clamped = HeatTransferMath.clampOperatingTemperature(rawTemp, maxTemp);
        assertTrue(clamped >= HeatTransferMath.AMBIENT_TEMPERATURE);
        assertTrue(clamped <= maxTemp);
        if (rawTemp <= maxTemp) {
            assertFalse(HeatTransferMath.shouldOverheatExplode(rawTemp, maxTemp));
        }
        if (rawTemp >= maxTemp * HeatTransferMath.OVERHEAT_EXPLODE_FACTOR) {
            assertTrue(HeatTransferMath.shouldOverheatExplode(rawTemp, maxTemp));
        }
    }
}
