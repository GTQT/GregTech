package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class FissionMeltdownColumnKeyTest {

    @Test
    void packColumnXZ_distinguishesZeroXAndMultiplesOf32Z() {
        long k0 = MetaTileEntityFissionReactor.packColumnXZ(0, 0);
        long k1 = MetaTileEntityFissionReactor.packColumnXZ(0, 1);
        long k32 = MetaTileEntityFissionReactor.packColumnXZ(0, 32);
        long kNeg1 = MetaTileEntityFissionReactor.packColumnXZ(0, -1);

        assertNotEquals(k0, k1);
        assertNotEquals(k0, k32);
        assertNotEquals(k1, k32);
        assertNotEquals(k0, kNeg1);
        assertNotEquals(MetaTileEntityFissionReactor.packColumnXZ(5, 0),
                MetaTileEntityFissionReactor.packColumnXZ(5, 32));
    }

    @Test
    void packColumnXZ_handlesNegativeAndExtremeCoordinatesWithoutCollision() {
        int[] coords = { Integer.MIN_VALUE, -65536, -32, -1, 0, 1, 32, 65536, Integer.MAX_VALUE };
        LongSet keys = new LongOpenHashSet();
        for (int x : coords) {
            for (int z : coords) {
                keys.add(MetaTileEntityFissionReactor.packColumnXZ(x, z));
            }
        }
        assertEquals(coords.length * coords.length, keys.size());
    }

    @Test
    void packColumnXZ_preservesNegativeZWithoutSignExtensionIntoX() {
        long packed = MetaTileEntityFissionReactor.packColumnXZ(42, -7);
        assertEquals(42, (int) (packed >> 32));
        assertEquals(-7, (int) packed);
    }

    @Test
    void normalizeDiameter_clampsToRangeAndRoundsEvenValuesDownToOdd() {
        int[] inputs = { -3, 0, 4, 5, 6, 7, 8, 9, 10, 12, 14, 15, 16, 99 };
        int[] expected = { 5, 5, 5, 5, 5, 7, 7, 9, 9, 11, 13, 15, 15, 15 };

        for (int i = 0; i < inputs.length; i++) {
            int normalized = MetaTileEntityFissionReactor.normalizeDiameter(inputs[i]);
            assertEquals(expected[i], normalized, "Unexpected diameter for input " + inputs[i]);
            assertEquals(1, normalized & 1, "Normalized diameter must be odd");
        }
    }
}
