package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.wireless.WirelessHudMath;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class WirelessComputationPropertyTest {

    @Property(tries = 200)
    void capacityMatchesSumOfRegisteredValidTiers(
            @ForAll @Size(min = 1, max = 30) List<@IntRange(min = -2, max = 18) Integer> tiers,
            @ForAll @Size(min = 1, max = 30) List<@IntRange(min = 0, max = 3) Integer> keyIds,
            @ForAll @Size(min = 1, max = 30) List<Boolean> removeFlags) {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        Map<String, Integer> activeTiers = new HashMap<>();
        int steps = Math.min(tiers.size(), Math.min(keyIds.size(), removeFlags.size()));

        for (int i = 0; i < steps; i++) {
            String key = "k" + keyIds.get(i);
            if (removeFlags.get(i)) {
                channel.unregisterNode(key);
                activeTiers.remove(key);
            } else {
                int tier = tiers.get(i);
                channel.registerNode(key, tier, 0, i, provider, i);
                activeTiers.put(key, tier);
            }
            int expected = activeTiers.values().stream()
                    .mapToInt(t -> t >= 0 && t < GTValues.CWT.length ? GTValues.CWT[t] : 0)
                    .sum();
            assertEquals(expected, channel.getMaxCWUt());
        }
    }

    @Property(tries = 200)
    void tickBudgetNeverOverAllocatesWithinSameTick(
            @ForAll @IntRange(min = 0, max = 500) int capacity,
            @ForAll @Size(min = 1, max = 25) List<@IntRange(min = -20, max = 200) Integer> amounts,
            @ForAll @Size(min = 1, max = 25) List<Boolean> simulateFlags) {
        ComputationTickBudget budget = new ComputationTickBudget();
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();
        int steps = Math.min(amounts.size(), simulateFlags.size());
        int realUsed = 0;

        for (int i = 0; i < steps; i++) {
            boolean simulate = simulateFlags.get(i);
            int rem = budget.remaining(capacity, simulate, seen, 10L);
            assertTrue(rem >= 0 && rem <= capacity);
            int granted = Math.min(rem, Math.max(0, amounts.get(i)));
            budget.record(granted, simulate);
            if (!simulate) {
                realUsed += granted;
            }
            assertTrue(realUsed <= capacity);
        }
        assertEquals(capacity - realUsed, budget.remaining(capacity, true, new ArrayList<>(), 10L));
        assertEquals(capacity, budget.remaining(capacity, false, new ArrayList<>(), 11L));
    }

    @Property(tries = 250)
    void hudPointYStaysWithinChartBounds(
            @ForAll @IntRange(min = -5000, max = 5000) int top,
            @ForAll @IntRange(min = 0, max = 5000) int height,
            @ForAll int minInt,
            @ForAll int maxInt,
            @ForAll int valueInt,
            @ForAll("hugeBigInts") BigInteger minBig,
            @ForAll("hugeBigInts") BigInteger maxBig,
            @ForAll("hugeBigInts") BigInteger valueBig) {
        int bottom = top + height;
        double yInt = WirelessHudMath.pointY(top, bottom, minInt, maxInt, valueInt);
        double yBig = WirelessHudMath.pointY(top, bottom, minBig, maxBig, valueBig);

        assertTrue(Double.isFinite(yInt));
        assertTrue(yInt >= top - 1e-9 && yInt <= bottom + 1e-9);
        assertTrue(Double.isFinite(yBig));
        assertTrue(yBig >= top - 1e-9 && yBig <= bottom + 1e-9);
    }

    @Property(tries = 250)
    void hudGradientChannelsAreOpaqueAndInRange(
            @ForAll("nonNegativeFiniteDoubles") double ratio,
            @ForAll("nonNegativeFiniteDoubles") double factor,
            @ForAll int leftColor,
            @ForAll int rightColor) {
        int[] gradient = WirelessHudMath.computeGradient(ratio, factor, leftColor, rightColor);

        assertEquals(2, gradient.length);
        for (int color : gradient) {
            assertEquals(0xFF, WirelessHudMath.alpha(color));
            assertTrue(WirelessHudMath.red(color) >= 0 && WirelessHudMath.red(color) <= 255);
            assertTrue(WirelessHudMath.green(color) >= 0 && WirelessHudMath.green(color) <= 255);
            assertTrue(WirelessHudMath.blue(color) >= 0 && WirelessHudMath.blue(color) <= 255);
        }
    }

    @Provide
    Arbitrary<BigInteger> hugeBigInts() {
        return Arbitraries.bigIntegers()
                .between(BigInteger.TEN.pow(80).negate(), BigInteger.TEN.pow(80));
    }

    @Provide
    Arbitrary<Double> nonNegativeFiniteDoubles() {
        return Arbitraries.doubles().between(0.0, 1.0e6);
    }
}
