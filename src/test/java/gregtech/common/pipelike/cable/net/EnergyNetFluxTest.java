package gregtech.common.pipelike.cable.net;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyNetFluxTest {

    @Property
    void rateMatchesExactDivisionForAnyCompleteSamplingWindow(
            @ForAll @LongRange(min = 0) long energy,
            @ForAll @LongRange(min = 20) long ticks) {
        long expected = BigInteger.valueOf(energy).multiply(BigInteger.valueOf(20))
                .divide(BigInteger.valueOf(ticks)).longValueExact();

        assertEquals(expected, EnergyNet.scaleFluxPerSecond(energy, ticks));
    }
}
