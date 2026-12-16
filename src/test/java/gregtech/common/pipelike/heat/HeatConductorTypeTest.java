package gregtech.common.pipelike.heat;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;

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
    void exposesDistinctMetadataAndInsulationLevelsAcrossAllVariants() {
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
                assertTrue(type.lossFactor >= 2.0f);
            } else {
                assertEquals(type.ordinal() - 5, type.insulationLevel);
                assertEquals(1.0f, type.lossFactor);
            }
        }
    }

    @Test
    void modifiesHeatTransferAndLossWithClampingAndPreservesMaxTemperature() {
        HeatConductorProperties base = new HeatConductorProperties(1800, 50, 0.05f);

        HeatConductorProperties bareQuad = HeatConductorType.HEAT_CONDUCTOR_QUADRUPLE.modifyProperties(base);
        assertEquals(1800, bareQuad.getMaxTemperature());
        assertEquals(200, bareQuad.getHeatTransfer());
        assertEquals(0.15f, bareQuad.getHeatLossPerBlock(), 1e-6f);

        HeatConductorProperties insulatedHex = HeatConductorType.INSULATED_HEAT_CONDUCTOR_HEX.modifyProperties(base);
        assertEquals(1800, insulatedHex.getMaxTemperature());
        assertEquals(800, insulatedHex.getHeatTransfer());
        assertEquals(0.05f, insulatedHex.getHeatLossPerBlock(), 1e-6f);

        HeatConductorProperties highLoss = new HeatConductorProperties(1000, 10, 0.5f);
        HeatConductorProperties clamped = HeatConductorType.HEAT_CONDUCTOR_HEX.modifyProperties(highLoss);
        assertEquals(0.99f, clamped.getHeatLossPerBlock(), 1e-6f);
    }
}
