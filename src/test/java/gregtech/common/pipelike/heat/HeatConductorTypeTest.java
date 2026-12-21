package gregtech.common.pipelike.heat;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.pipelike.heat.tile.HeatTransferMath;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatConductorTypeTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;
    private static Material previousStone;

    @BeforeAll
    static void setUpClass() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        previousStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void tearDownClass() {
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void preservesAllTenOrdinalsAndDecouplesThicknessFromLossFactor() {
        assertEquals(10, HeatConductorType.VALUES.length);
        assertEquals("heat_conductor_single", HeatConductorType.HEAT_CONDUCTOR_SINGLE.getName());
        assertEquals(0.125f, HeatConductorType.HEAT_CONDUCTOR_SINGLE.getThickness());
        assertSame(OrePrefix.pipeHeatConductorSingle, HeatConductorType.HEAT_CONDUCTOR_SINGLE.getOrePrefix());
        assertEquals("insulated_heat_conductor_hex", HeatConductorType.INSULATED_HEAT_CONDUCTOR_HEX.getName());
        assertEquals(1.0f, HeatConductorType.INSULATED_HEAT_CONDUCTOR_HEX.getThickness());
        assertSame(OrePrefix.insulatedHeatConductorHex,
                HeatConductorType.INSULATED_HEAT_CONDUCTOR_HEX.getOrePrefix());

        for (HeatConductorType type : HeatConductorType.VALUES) {
            assertTrue(type.isPaintable());
            if (type.ordinal() < 5) {
                assertEquals(-1, type.insulationLevel);
                assertEquals(1.0f, type.lossFactor, 1e-6f);
            } else {
                assertEquals(type.ordinal() - 5, type.insulationLevel);
                assertEquals(0.255f, type.lossFactor, 1e-6f);
            }
        }
    }

    @Test
    void scalesThroughputAcrossThicknessesWithoutChangingPerBlockLoss() {
        HeatConductorProperties steelBase = new HeatConductorProperties(1350, 120, 0.015f);
        int[] multipliers = { 1, 2, 4, 8, 16 };
        for (int i = 0; i < multipliers.length; i++) {
            HeatConductorProperties bare = HeatConductorType.VALUES[i].modifyProperties(steelBase);
            HeatConductorProperties insulated = HeatConductorType.VALUES[i + 5].modifyProperties(steelBase);
            assertEquals(1350, bare.getMaxTemperature());
            assertEquals(120 * multipliers[i], bare.getHeatTransfer());
            assertEquals(0.015f, bare.getHeatLossPerBlock(), 1e-6f);
            assertEquals(1350, insulated.getMaxTemperature());
            assertEquals(120 * multipliers[i], insulated.getHeatTransfer());
            assertEquals(0.015f * 0.255f, insulated.getHeatLossPerBlock(), 1e-6f);
        }
        HeatConductorProperties clamped = HeatConductorType.HEAT_CONDUCTOR_HEX
                .modifyProperties(new HeatConductorProperties(1000, 10, 1.5f));
        assertEquals(0.99f, clamped.getHeatLossPerBlock(), 1e-6f);
    }

    @Test
    void keepsAllFourPhase2AInsulatedTenBlockLossesWithinTwoToFivePercentBand() {
        HeatConductorProperties[] tierSpecs = {
                new HeatConductorProperties(1000, 100, 0.020f),
                new HeatConductorProperties(1350, 120, 0.015f),
                new HeatConductorProperties(1550, 100, 0.008f),
                new HeatConductorProperties(2200, 400, 0.010f)
        };
        for (HeatConductorProperties base : tierSpecs) {
            for (int ordinal = 5; ordinal < 9; ordinal++) {
                HeatConductorProperties insulated = HeatConductorType.VALUES[ordinal].modifyProperties(base);
                float efficiency = 1.0f;
                for (int block = 0; block < 10; block++) {
                    efficiency = HeatTransferMath.applySegmentLoss(efficiency, insulated.getHeatLossPerBlock());
                }
                float tenBlockLossPercent = (1.0f - efficiency) * 100.0f;
                assertTrue(tenBlockLossPercent >= 2.02f && tenBlockLossPercent <= 4.99f,
                        "Unexpected 10-block insulated loss %: " + tenBlockLossPercent);
            }
        }
    }
}
