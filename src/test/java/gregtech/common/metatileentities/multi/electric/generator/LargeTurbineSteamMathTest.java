package gregtech.common.metatileentities.multi.electric.generator;

import gregtech.api.recipes.SteamEnergy;
import gregtech.common.metatileentities.multi.electric.generator.LargeTurbineMath.SteamBudget;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LargeTurbineSteamMathTest {

    @Test
    void perLiterLimitsRoundDownEvenWhenNominalRecipeValueIsTooHigh() {
        assertEquals(0L, SteamEnergy.EXHAUST.maximumGeneration(3));
        assertEquals(1L, SteamEnergy.EXHAUST.maximumGeneration(4));
        assertEquals(3L, SteamEnergy.STEAM.maximumGeneration(3));
        assertEquals(5L, SteamEnergy.STEAM.maximumGeneration(4));
        assertEquals(160L, SteamEnergy.HIGH_PRESSURE.maximumGeneration(1));
        assertEquals(5120L * Integer.MAX_VALUE, SteamEnergy.SUPERCRITICAL.maximumGeneration(Integer.MAX_VALUE));
        long limit = SteamEnergy.STEAM.maximumGeneration(7);
        SteamBudget batch = LargeTurbineMath.steamBudget(3, limit, Long.MAX_VALUE, 10, 1, 9796, 4096);
        assertEquals(11L, batch.remaining());
        assertEquals(0L, batch.excess());
    }

    @Test
    void changingPowerOrEfficiencyCannotSpendReservedExcessTwice() {
        long paid = SteamEnergy.SUPERCRITICAL.maximumGeneration(160);
        SteamBudget first = LargeTurbineMath.steamBudget(0, paid, 32768, 10, 1, 9796, 65536);
        assertEquals(655360L, first.remaining());
        assertEquals(163840L, first.excess());
        first.debit(first.limit(65536));
        SteamBudget restored = new SteamBudget(first.remaining(), first.excess());
        long afterSwap = restored.limit(Long.MAX_VALUE);
        restored.debit(afterSwap);
        assertEquals(0L, restored.limit(65536));
        assertEquals(paid, 65536L + afterSwap + restored.excess());
        int ticks = LargeTurbineMath.redemptionTicks(10, 8192, restored.excess());
        SteamBudget next = LargeTurbineMath.steamBudget(restored.excess(), 0, 32768, ticks, 0, 9796, 8192);
        assertEquals(81920L, next.excess());
        assertEquals(81920L, next.remaining());
        assertEquals(restored.excess(), next.excess() + next.remaining());
    }

    @Test
    void repeatedMaintenanceAndRotorChangesRespectCumulativeFuelAndCarry() {
        long spent = 0L;
        long paid = 0L;
        long carry = 0L;
        for (int i = 0; i < 500; i++) {
            int efficiency = i % 2 == 0 ? 9796 : 125;
            long voltage = i % 3 == 0 ? 4096 : 256;
            int duration = LargeTurbineMath.redemptionTicks(10, voltage, carry);
            int parallel = 0;
            if (duration == 0) {
                duration = 10;
                parallel = LargeTurbineMath.parallelForCycle(32, duration,
                        LargeTurbineMath.effectiveEfficiency(efficiency, true) / 100.0D, voltage, carry);
            }
            long limit = SteamEnergy.STEAM.maximumGeneration(640 * parallel);
            paid += (efficiency == 125 ? 400L : 800L) * parallel;
            SteamBudget budget = LargeTurbineMath.steamBudget(carry, limit, 32, duration, parallel, efficiency, voltage);
            carry = budget.excess();
            for (int tick = 0; tick < Math.round(duration / 0.90); tick++) {
                long delivered = budget.limit(tick < 3 ? voltage : voltage * 8);
                budget.debit(delivered);
                spent += delivered;
                assertTrue(spent + budget.remaining() + carry <= paid);
            }
        }
        assertEquals(paid, spent + carry);
    }

    @Test
    void onlySteamUsesTheEfficiencyCeilingAndPowerRemainsIndependent() {
        int highTier = 9796;
        assertEquals(250, LargeTurbineMath.effectiveEfficiency(highTier, true));
        assertEquals(highTier, LargeTurbineMath.effectiveEfficiency(highTier, false));
        assertEquals(175, LargeTurbineMath.effectiveEfficiency(175, true));
        long power = LargeTurbineMath.scaleRotorPower(1024, 1960 * 2048);
        assertEquals(41104179L, power);
        double steam = LargeTurbineMath.effectiveEfficiency(highTier, true) / 100.0D;
        double gas = LargeTurbineMath.effectiveEfficiency(highTier, false) / 100.0D;
        assertEquals(513803, LargeTurbineMath.parallelForCycle(32, 10, steam, power, 0));
        assertTrue(LargeTurbineMath.parallelForCycle(32, 10, gas, power, 0) < 14000);
    }
}
