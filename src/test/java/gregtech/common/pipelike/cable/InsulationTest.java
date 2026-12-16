package gregtech.common.pipelike.cable;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InsulationTest {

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
    void exposesDistinctMetadataAndCableClassificationAcrossAllVariants() {
        assertEquals(10, Insulation.VALUES.length);
        assertEquals("wire_single", Insulation.WIRE_SINGLE.getName());
        assertEquals(0.125f, Insulation.WIRE_SINGLE.getThickness());
        assertSame(OrePrefix.wireGtSingle, Insulation.WIRE_SINGLE.getOrePrefix());
        assertEquals("cable_hex", Insulation.CABLE_HEX.getName());
        assertEquals(1.0f, Insulation.CABLE_HEX.getThickness());
        assertSame(OrePrefix.cableGtHex, Insulation.CABLE_HEX.getOrePrefix());

        for (Insulation type : Insulation.VALUES) {
            assertTrue(type.isPaintable());
            assertEquals(type.ordinal() > 4, type.isCable());
            assertEquals(type.isCable(), type.insulationLevel >= 0);
        }
    }

    @Test
    void modifiesRegularWirePropertiesByAmperageAndLossMultiplier() {
        WireProperties base = new WireProperties(512L, 2, 4, false);

        WireProperties wireSingle = Insulation.WIRE_SINGLE.modifyProperties(base);
        WireProperties wireQuad = Insulation.WIRE_QUADRUPLE.modifyProperties(base);
        WireProperties cableOctal = Insulation.CABLE_OCTAL.modifyProperties(base);

        assertEquals(512L, wireSingle.getVoltage());
        assertEquals(2, wireSingle.getAmperage());
        assertEquals(8, wireSingle.getLossPerBlock());
        assertFalse(wireSingle.isSuperconductor());

        assertEquals(8, wireQuad.getAmperage());
        assertEquals(12, wireQuad.getLossPerBlock());

        assertEquals(16, cableOctal.getAmperage());
        assertEquals(4, cableOctal.getLossPerBlock());
    }

    @Test
    void appliesMinimumNonZeroLossRuleForZeroLossNonSuperconductorWires() {
        WireProperties base = new WireProperties(128L, 1, 0, false);

        WireProperties cableSingle = Insulation.CABLE_SINGLE.modifyProperties(base);
        WireProperties wireDouble = Insulation.WIRE_DOUBLE.modifyProperties(base);
        WireProperties wireHex = Insulation.WIRE_HEX.modifyProperties(base);

        assertEquals(0, cableSingle.getLossPerBlock());
        assertEquals(1, cableSingle.getAmperage());
        assertEquals(1, wireDouble.getLossPerBlock());
        assertEquals(2, wireDouble.getAmperage());
        assertEquals(2, wireHex.getLossPerBlock());
        assertEquals(16, wireHex.getAmperage());
    }

    @Test
    void preservesZeroLossAndSuperconductorFlagWhenBaseIsSuperconductor() {
        WireProperties base = new WireProperties(32768L, 4, 0, true, 120);

        for (Insulation type : Insulation.VALUES) {
            WireProperties modified = type.modifyProperties(base);
            assertEquals(32768L, modified.getVoltage());
            assertEquals(4 * type.amperage, modified.getAmperage());
            assertEquals(0, modified.getLossPerBlock());
            assertTrue(modified.isSuperconductor());
        }
    }
}
