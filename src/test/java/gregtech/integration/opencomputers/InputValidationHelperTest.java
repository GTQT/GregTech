package gregtech.integration.opencomputers;

import net.minecraft.util.EnumFacing;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputValidationHelperTest {

    @Test
    void validateIntRangeAcceptsInclusiveBoundsAndRejectsInvalidRanges() {
        assertEquals(0, InputValidationHelper.validateIntRange(0, 0, 5));
        assertEquals(5, InputValidationHelper.validateIntRange(5, 0, 5));
        assertEquals(3, InputValidationHelper.validateIntRange(3, 0, 5));

        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateIntRange(-1, 0, 5));
        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateIntRange(6, 0, 5));
        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateIntRange(2, 5, 1));
    }

    @Test
    void validateEnumIndexResolvesValidIndicesAndRejectsOutOfBoundsOrEmpty() {
        assertSame(EnumFacing.DOWN, InputValidationHelper.validateEnumIndex(0, EnumFacing.VALUES));
        assertSame(EnumFacing.EAST, InputValidationHelper.validateEnumIndex(5, EnumFacing.VALUES));

        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateEnumIndex(-1, EnumFacing.VALUES));
        IllegalArgumentException oob = assertThrows(IllegalArgumentException.class,
                () -> InputValidationHelper.validateEnumIndex(6, EnumFacing.VALUES));
        assertTrue(oob.getMessage().contains("5"));
        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateEnumIndex(0, new EnumFacing[0]));
        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.validateEnumIndex(0, null));
    }

    @Test
    void converterModeRoundTripsZeroAndOneAndRejectsOtherValues() {
        assertEquals(0, InputValidationHelper.converterModeToInt(true));
        assertEquals(1, InputValidationHelper.converterModeToInt(false));
        assertTrue(InputValidationHelper.parseConverterMode(0));
        assertFalse(InputValidationHelper.parseConverterMode(1));

        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.parseConverterMode(-1));
        assertThrows(IllegalArgumentException.class, () -> InputValidationHelper.parseConverterMode(2));
    }

    @Property
    void inRangeValuesAlwaysPassValidationUnchanged(@ForAll @IntRange(min = -100, max = 100) int min,
                                                    @ForAll @IntRange(min = 0, max = 100) int span,
                                                    @ForAll @IntRange(min = 0, max = 100) int offset) {
        int max = min + span;
        int value = min + (span == 0 ? 0 : offset % (span + 1));
        assertEquals(value, InputValidationHelper.validateIntRange(value, min, max));
    }
}
