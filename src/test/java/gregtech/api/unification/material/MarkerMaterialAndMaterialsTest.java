package gregtech.api.unification.material;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;

import net.minecraft.item.EnumDyeColor;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerMaterialAndMaterialsTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;

    @BeforeAll
    static void init() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        MarkerMaterials.register();
    }

    @AfterAll
    static void cleanup() {
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void markerMaterialDeduplicatesAndHasSafeEmptyComponents() {
        MarkerMaterial first = MarkerMaterial.create("ut_marker_sample");
        MarkerMaterial second = MarkerMaterial.create("ut_marker_sample");
        assertSame(first, second);
        first.verifyMaterial();
        first.registerMaterial();
        assertTrue(first.getMaterialComponents().isEmpty());
        assertEquals(0, first.getMaterialComponentsCt().length);
        assertFalse(first.isRadioactive());
        assertEquals(0.0D, first.getDecaysPerSecond());
        assertTrue(first.getMass() > 0);
        assertTrue(first.getProtons() > 0);
        assertTrue(first.getNeutrons() > 0);
    }

    @Test
    void markerColorsExposeSixteenDyeValuesAndBijectiveMap() {
        assertEquals(16, MarkerMaterials.Color.VALUES.length);
        assertEquals(16, MarkerMaterials.Color.COLORS.size());
        assertSame(MarkerMaterials.Color.Red, MarkerMaterials.Color.valueOf("red"));
        assertNull(MarkerMaterials.Color.valueOf("colorless"));
        assertNull(MarkerMaterials.Color.valueOf("unknown"));
        for (EnumDyeColor dye : EnumDyeColor.values()) {
            MarkerMaterial mapped = MarkerMaterials.Color.COLORS.get(dye);
            if (dye == EnumDyeColor.SILVER) {
                assertNull(mapped);
                continue;
            }
            assertNotNull(mapped);
            assertEquals(dye.getName(), mapped.toString());
            assertSame(dye, MarkerMaterials.Color.COLORS.inverse().get(mapped));
        }
    }

    @Test
    void markerTiersAndComponentsAreDistinctAndRegistered() {
        Set<Material> tiers = new HashSet<>(Arrays.asList(
                MarkerMaterials.Tier.ULV, MarkerMaterials.Tier.LV, MarkerMaterials.Tier.MV,
                MarkerMaterials.Tier.HV, MarkerMaterials.Tier.EV, MarkerMaterials.Tier.IV,
                MarkerMaterials.Tier.LuV, MarkerMaterials.Tier.ZPM, MarkerMaterials.Tier.UV,
                MarkerMaterials.Tier.UHV, MarkerMaterials.Tier.UEV, MarkerMaterials.Tier.UIV,
                MarkerMaterials.Tier.UXV, MarkerMaterials.Tier.OpV, MarkerMaterials.Tier.MAX));
        assertEquals(15, tiers.size());
        assertNotNull(MarkerMaterials.Empty);
        assertNotNull(MarkerMaterials.Component.Resistor);
        assertNotNull(MarkerMaterials.Component.Transistor);
        assertNotNull(MarkerMaterials.Component.Capacitor);
        assertNotNull(MarkerMaterials.Component.Diode);
        assertNotNull(MarkerMaterials.Component.Inductor);
    }
}
