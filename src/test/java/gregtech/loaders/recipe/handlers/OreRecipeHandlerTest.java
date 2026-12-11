package gregtech.loaders.recipe.handlers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OreRecipeHandlerTest {

    @Test
    void hammerMaceratorAndSmelterCountsStayPositiveAtLargeMultipliers() {
        assertEquals(6, OreRecipeHandler.oreOutputCount(3, 2, false));
        assertEquals(12, OreRecipeHandler.oreOutputCount(3, 2, true));
        assertEquals(Integer.MAX_VALUE, OreRecipeHandler.oreOutputCount(Integer.MAX_VALUE, 2, false));
        assertEquals(Integer.MAX_VALUE, OreRecipeHandler.oreOutputCount(Integer.MAX_VALUE, 2, true));
        assertEquals(0, OreRecipeHandler.oreOutputCount(0, 1, false));
        assertEquals(0, OreRecipeHandler.oreOutputCount(2, 0, true));
    }

    @Property
    void outputIsTheClampedProductOfMaterialAndProcessingMultipliers(
            @ForAll @IntRange(min = 1) int material,
            @ForAll @IntRange(min = 1) int oreType,
            @ForAll boolean macerate) {
        long raw = (long) material * oreType * (macerate ? 2 : 1);
        int expected = (int) Math.min(Integer.MAX_VALUE, raw);

        assertEquals(expected, OreRecipeHandler.oreOutputCount(material, oreType, macerate));
    }
}
