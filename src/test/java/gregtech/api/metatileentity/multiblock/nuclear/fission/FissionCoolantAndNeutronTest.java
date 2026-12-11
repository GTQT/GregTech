package gregtech.api.metatileentity.multiblock.nuclear.fission;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FissionCoolantAndNeutronTest {

    @Property
    void coolantRequestStaysWithinSupply(@ForAll @DoubleRange(min = 0.01, max = 10_000) double demand,
                                        @ForAll @DoubleRange(min = 0, max = 0.99) double fraction,
                                        @ForAll @IntRange(min = 1, max = 8_000) int available) {
        double requested = FissionReactor.coolantFlowRequest(demand, available, fraction);
        assertTrue(requested > 0);
        assertTrue(requested <= available);
        assertEquals(Math.min(available, demand + fraction), requested);
    }

    @Test
    void onlyPositiveDemandAccumulatesFractionalFlow() {
        assertEquals(0.8, FissionReactor.coolantFlowRequest(0.4, 5, 0.4), 1e-9);
        assertEquals(1.2, FissionReactor.coolantFlowRequest(0.4, 5, 0.8), 1e-9);
        assertEquals(0, FissionReactor.coolantFlowRequest(0, 5, 0.8));
        assertEquals(0, FissionReactor.coolantFlowRequest(Double.NaN, 5, 0.8));
        assertEquals(0, FissionReactor.coolantFlowRequest(3.4, 0, 0.8));
        assertEquals(1, FissionReactor.coolantFlowRequest(20, 1, 0.8));
    }

    @Test
    void aNonMultiplyingCoreAndZeroMaximumPowerProduceFiniteCriticality() {
        assertEquals(0, FissionReactor.effectiveK(0, 0, 0, 1, 0));
        assertEquals(0, FissionReactor.effectiveK(0.6, 10, 100, 0.5, -2));
        assertEquals(2, FissionReactor.effectiveK(2, 0, 0, 1, 0));
        assertEquals(1, FissionReactor.effectiveK(2, 60, 120, 0.5, 0.25));
    }
}
