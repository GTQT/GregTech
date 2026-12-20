package gregtech.api.unification.material;

import gregtech.api.unification.Elements;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialCalculationHelperTest {

    private static Material mat(String name, int rgb, String formula) {
        Material m = new Material(new ResourceLocation("test", name)) {};
        m.setMaterialRGB(rgb);
        m.setFormula(formula, false);
        return m;
    }

    @Test
    void calculateAverageRGBDoesNotBleedChannelsAndIgnoresNonPositiveWeights() {
        Material red = mat("rgb_red", 0x1080F0, "R");
        Material blue = mat("rgb_blue", 0xF01080, "B");
        Material green = mat("rgb_green", 0x80F010, "G");
        List<MaterialStack> stacks = Arrays.asList(
                new MaterialStack(red, 1), new MaterialStack(blue, 1),
                new MaterialStack(green, 1), new MaterialStack(green, 0),
                new MaterialStack(green, -5), new MaterialStack(null, 1), null);
        assertEquals(0x808080, MaterialCalculationHelper.calculateAverageRGB(stacks));
        assertEquals(0xBF003F, MaterialCalculationHelper.calculateAverageRGB(Arrays.asList(
                new MaterialStack(mat("w_r", 0xFF0000, "R"), 3),
                new MaterialStack(mat("w_b", 0x0000FF, "B"), 1))));
        assertEquals(0x607080, MaterialCalculationHelper.calculateAverageRGB(Arrays.asList(
                new MaterialStack(mat("w_all_a", 0x102030, "A"), 3),
                new MaterialStack(mat("w_all_b", 0x90A0B0, "B"), 5))));
        assertEquals(MaterialCalculationHelper.DEFAULT_RGB, MaterialCalculationHelper.calculateAverageRGB(null));
        assertEquals(MaterialCalculationHelper.DEFAULT_RGB,
                MaterialCalculationHelper.calculateAverageRGB(Collections.singletonList(new MaterialStack(red, 0))));
    }

    @Test
    void calculateWeightedAverageHandlesFallbackAndLargeLongOverflow() {
        Material a = mat("wa_a", 0, "A");
        Material b = mat("wa_b", 0, "B");
        assertEquals(43L, MaterialCalculationHelper.calculateWeightedAverage(null, m -> 10L, 43L));
        assertEquals(43L, MaterialCalculationHelper.calculateWeightedAverage(
                Collections.singletonList(new MaterialStack(a, 0)), m -> 10L, 43L));
        List<MaterialStack> normal = Arrays.asList(new MaterialStack(a, 1), new MaterialStack(b, 3));
        assertEquals(25L, MaterialCalculationHelper.calculateWeightedAverage(normal, m -> m == a ? 10L : 30L, 0L));
        List<MaterialStack> huge = Arrays.asList(
                new MaterialStack(a, Long.MAX_VALUE / 2), new MaterialStack(b, Long.MAX_VALUE / 2),
                null, new MaterialStack(null, 1));
        assertEquals(150L, MaterialCalculationHelper.calculateWeightedAverage(huge, m -> m == a ? 100L : 200L, 0L));
        assertEquals(100L, MaterialCalculationHelper.calculateWeightedAverage(huge, m -> 100L, 0L));
    }

    @Test
    void calculateChemicalFormulaCoversExplicitElementSingleNullAndMulti() {
        Material waterPart = mat("f_part", 0, null);
        Material iron = mat("f_iron", 0, "Fe");
        Material oxygen = mat("f_oxygen", 0, "O");
        assertEquals("Custom", MaterialCalculationHelper.calculateChemicalFormula("Custom", Elements.Fe, null));
        assertEquals("Fe", MaterialCalculationHelper.calculateChemicalFormula(null, Elements.Fe, null));
        assertEquals("", MaterialCalculationHelper.calculateChemicalFormula(null, null,
                Collections.singletonList(new MaterialStack(waterPart, 1))));
        assertEquals("Fe", MaterialCalculationHelper.calculateChemicalFormula(null, null,
                Collections.singletonList(new MaterialStack(iron, 1))));
        assertEquals("Fe₂", MaterialCalculationHelper.calculateChemicalFormula(null, null,
                Collections.singletonList(new MaterialStack(iron, 2))));
        assertEquals("Fe₂O₃", MaterialCalculationHelper.calculateChemicalFormula(null, null,
                Arrays.asList(new MaterialStack(iron, 2), new MaterialStack(oxygen, 3))));
        assertEquals("", MaterialCalculationHelper.calculateChemicalFormula(null, null, Collections.emptyList()));
    }

    @Test
    void formatFormulaIsNullSafeAndAppliesSubscripts() {
        assertNull(MaterialCalculationHelper.formatFormula(null, true));
        assertNull(MaterialCalculationHelper.formatFormula(null, false));
        assertEquals("H2O", MaterialCalculationHelper.formatFormula("H2O", false));
        assertEquals("H₂O", MaterialCalculationHelper.formatFormula("H2O", true));
    }

    @Test
    void decaysPerSecondHandlesNaNNegativeZeroPositiveAndCompoundWeights() {
        assertEquals(0.0D, MaterialCalculationHelper.calculateElementDecaysPerSecond(Double.NaN));
        assertEquals(0.0D, MaterialCalculationHelper.calculateElementDecaysPerSecond(-1.0D));
        assertEquals(Double.POSITIVE_INFINITY, MaterialCalculationHelper.calculateElementDecaysPerSecond(0.0D));
        assertEquals(3e23 * Math.log(2.0D), MaterialCalculationHelper.calculateElementDecaysPerSecond(1.0D), 1e15);
        double expectedHalf2 = 6e23 * (Math.log(2.0D) * Math.exp(-Math.log(2.0D) / 2.0D));
        assertEquals(expectedHalf2, MaterialCalculationHelper.calculateElementDecaysPerSecond(2.0D), 1e15);
        assertTrue(MaterialCalculationHelper.calculateElementDecaysPerSecond(100.0D) > 0.0D);
        assertEquals(0.0D, MaterialCalculationHelper.calculateCompoundDecaysPerSecond(null));
        Material stable = mat("d_stable", 0, "S");
        assertEquals(0.0D, MaterialCalculationHelper.calculateCompoundDecaysPerSecond(
                Arrays.asList(new MaterialStack(stable, 3), new MaterialStack(stable, 0), null)));
    }

    @Test
    void validateWorkingTierAndNameRejectOutOfRangeAndBadPaths() {
        ResourceLocation id = new ResourceLocation("test", "valid_mat");
        MaterialCalculationHelper.validateWorkingTier(0, id);
        MaterialCalculationHelper.validateWorkingTier(14, id);
        assertThrows(IllegalArgumentException.class, () -> MaterialCalculationHelper.validateWorkingTier(-1, id));
        assertThrows(IllegalArgumentException.class, () -> MaterialCalculationHelper.validateWorkingTier(15, id));
        MaterialCalculationHelper.validateMaterialName(id);
        assertThrows(IllegalArgumentException.class,
                () -> MaterialCalculationHelper.validateMaterialName(new ResourceLocation("test", "")));
        assertThrows(IllegalArgumentException.class,
                () -> MaterialCalculationHelper.validateMaterialName(new ResourceLocation("test", "bad_")));
        assertThrows(IllegalArgumentException.class,
                () -> MaterialCalculationHelper.validateMaterialName(new ResourceLocation("test", "bad1")));
    }

    @Test
    void isAllIngotComponentsRequiresNonEmptyIngotOnlyComponents() {
        Material metal = mat("alloy_metal", 0, "M");
        metal.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        Material dustOnly = mat("alloy_dust", 0, "D");
        assertFalse(MaterialCalculationHelper.isAllIngotComponents(Collections.emptyList()));
        assertTrue(MaterialCalculationHelper.isAllIngotComponents(
                Collections.singletonList(new MaterialStack(metal, 2))));
        assertFalse(MaterialCalculationHelper.isAllIngotComponents(
                Arrays.asList(new MaterialStack(metal, 1), new MaterialStack(dustOnly, 1))));
    }
}
