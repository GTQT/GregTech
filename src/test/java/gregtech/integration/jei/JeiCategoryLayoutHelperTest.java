package gregtech.integration.jei;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiCategoryLayoutHelperTest {

    @Test
    void categoryUidComparatorPlacesFrontThenRegularThenBackInExactOrder() {
        List<String> back = Arrays.asList("gt.circuit", "gt.multiblock", "gt.ore");
        List<String> front = Collections.singletonList("gt.material_tree");

        assertTrue(JeiCategoryLayoutHelper.compareCategoryUids("gt.material_tree", "gt.macerator", back, front) < 0);
        assertTrue(JeiCategoryLayoutHelper.compareCategoryUids("gt.macerator", "gt.circuit", back, front) < 0);
        assertTrue(JeiCategoryLayoutHelper.compareCategoryUids("gt.circuit", "gt.ore", back, front) < 0);
        assertEquals(0, JeiCategoryLayoutHelper.compareCategoryUids("gt.macerator", "gt.assembler", back, front));
        assertEquals(0, JeiCategoryLayoutHelper.compareCategoryUids(null, "gt.other", back, front));
    }

    @Test
    void namespaceComparatorPutsGregtechFirstAndSortsAddonsAlphabetically() {
        assertEquals(0, JeiCategoryLayoutHelper.compareMteNamespaces("gregtech", "gregtech"));
        assertTrue(JeiCategoryLayoutHelper.compareMteNamespaces("gregtech", "aaa_mod") < 0);
        assertTrue(JeiCategoryLayoutHelper.compareMteNamespaces("aaa_mod", "gregtech") > 0);
        assertTrue(JeiCategoryLayoutHelper.compareMteNamespaces("alpha", "beta") < 0);
    }

    @Test
    void shadeColorTierValidationAndIntCircuitPositionsWorkAtBoundaries() {
        assertEquals(0xFF000000, JeiCategoryLayoutHelper.shadeColor(0xFFFFFF, 0));
        assertEquals(0xFF000000, JeiCategoryLayoutHelper.shadeColor(0xFFFFFF, -10));
        assertEquals(0xFFFFFFFF, JeiCategoryLayoutHelper.shadeColor(0xFFFFFF, 0xFF));
        assertEquals(0xFFFFFFFF, JeiCategoryLayoutHelper.shadeColor(0xFFFFFF, 300));
        assertEquals(0xFF804020, JeiCategoryLayoutHelper.shadeColor(0xFF8040, 0x80));
        assertEquals(0xFF102030, JeiCategoryLayoutHelper.shadeColor(0xFF204060, 0x80));

        assertFalse(JeiCategoryLayoutHelper.isValidVoltageTier(-1, 15));
        assertTrue(JeiCategoryLayoutHelper.isValidVoltageTier(0, 15));
        assertTrue(JeiCategoryLayoutHelper.isValidVoltageTier(14, 15));
        assertFalse(JeiCategoryLayoutHelper.isValidVoltageTier(15, 15));

        assertEquals(0, JeiCategoryLayoutHelper.computeIntCircuitPositions(0, 18, 6, 2).length);
        assertEquals(0, JeiCategoryLayoutHelper.computeIntCircuitPositions(32, 18, 2, 2).length);
        assertEquals(0, JeiCategoryLayoutHelper.computeIntCircuitPositions(32, 18, 6, 0).length);

        int[][] pos = JeiCategoryLayoutHelper.computeIntCircuitPositions(32, 18, 6, 2);
        assertEquals(32, pos.length);
        assertArrayEquals(new int[] { 36, 0 }, pos[0]);
        assertArrayEquals(new int[] { 90, 18 }, pos[7]);
        assertArrayEquals(new int[] { 0, 36 }, pos[8]);
        assertArrayEquals(new int[] { 90, 90 }, pos[31]);
    }

    @Test
    void oreByproductSifterSlotsAndLayeredKeysMatchSpec() {
        assertTrue(JeiCategoryLayoutHelper.shouldDrawOreByProductOutputSlot(0, true, false));
        assertFalse(JeiCategoryLayoutHelper.shouldDrawOreByProductOutputSlot(27, false, true));
        assertTrue(JeiCategoryLayoutHelper.shouldDrawOreByProductOutputSlot(28, false, true));
        assertFalse(JeiCategoryLayoutHelper.shouldDrawOreByProductOutputSlot(28, false, false));

        assertEquals("gregtech.jei.ore.primary_1", JeiCategoryLayoutHelper.layeredVeinLabelKey(0));
        assertEquals("gregtech.jei.ore.secondary_1", JeiCategoryLayoutHelper.layeredVeinLabelKey(1));
        assertEquals("gregtech.jei.ore.between_1", JeiCategoryLayoutHelper.layeredVeinLabelKey(2));
        assertEquals("gregtech.jei.ore.sporadic_1", JeiCategoryLayoutHelper.layeredVeinLabelKey(3));
        assertEquals("", JeiCategoryLayoutHelper.layeredVeinLabelKey(4));
    }

    @Test
    void fluidVeinHoverHitTestsCoverAllRowsAndBounds() {
        int[] widths = { 50, 60, 60, 70, 70, 70 };
        assertNull(JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 40, 3, 40, 9, null));
        assertNull(JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 40, 3, 40, 9, new int[3]));
        assertEquals("gregtech.jei.fluid.weight_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(3, 49, 3, 40, 9, widths));
        assertEquals("gregtech.jei.fluid.min_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(63, 60, 3, 40, 9, widths));
        assertEquals("gregtech.jei.fluid.max_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 69, 3, 40, 9, widths));
        assertEquals("gregtech.jei.fluid.dep_chance_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 78, 3, 40, 9, widths));
        assertEquals("gregtech.jei.fluid.dep_amount_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 87, 3, 40, 9, widths));
        assertEquals("gregtech.jei.fluid.dep_yield_hover",
                JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 96, 3, 40, 9, widths));
        assertNull(JeiCategoryLayoutHelper.findFluidVeinTooltipKey(10, 97, 3, 40, 9, widths));
        assertNull(JeiCategoryLayoutHelper.findFluidVeinTooltipKey(150, 40, 3, 40, 9, widths));
        assertTrue(JeiCategoryLayoutHelper.isPointWithinRange(10, 20, 30, 10, 10, 20));
        assertTrue(JeiCategoryLayoutHelper.isPointWithinRange(10, 20, 30, 10, 40, 30));
        assertFalse(JeiCategoryLayoutHelper.isPointWithinRange(10, 20, 30, 10, 9, 25));
        assertFalse(JeiCategoryLayoutHelper.isPointWithinRange(10, 20, 30, 10, 15, 19));
    }

    @Property
    void namespaceComparatorIsAntisymmetric(@ForAll String nsA, @ForAll String nsB) {
        int ab = JeiCategoryLayoutHelper.compareMteNamespaces(nsA, nsB);
        int ba = JeiCategoryLayoutHelper.compareMteNamespaces(nsB, nsA);
        assertEquals(Integer.signum(ab), -Integer.signum(ba));
    }
}
