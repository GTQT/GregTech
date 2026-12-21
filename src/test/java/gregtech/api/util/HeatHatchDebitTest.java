package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatHatchDebitTest {

    @Test
    void simulationAndCommitShareTheDebitAcrossLegacyAndReceiverHatches() {
        HeatContainerHandler receiver = hatch(GTValues.LV, 1538);
        AtomicLong stock = new AtomicLong(20);
        IHeatable legacy = mock(IHeatable.class);
        when(legacy.getTemperature()).thenReturn(673);
        when(legacy.getHeatStored()).thenAnswer(call -> stock.get());
        when(legacy.changeHeat(-8)).thenAnswer(call -> {
            stock.addAndGet(-8);
            return -8L;
        });
        List<IHeatable> hatches = Arrays.asList(receiver, legacy);
        assertEquals(22, HeatHatchUtil.getUsableHeat(hatches, 673));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(hatches, 10, 673, true));
        assertEquals(20, stock.get());
        assertEquals(2, receiver.getUsableHeat(673));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(hatches, 10, 673, false));
        assertEquals(12, stock.get());
        assertEquals(0, receiver.getUsableHeat(673));
    }

    @Test
    void fractionsAcrossHatchesCanPayOneWholeDebitWithoutBreakingTheTemperatureFloor() {
        HeatContainerHandler first = hatch(GTValues.LV, 1536.25);
        HeatContainerHandler second = hatch(GTValues.LV, 1538.75);
        List<IHeatable> hatches = Arrays.asList(first, second);
        assertEquals(3, HeatHatchUtil.getUsableHeat(hatches, 673));
        assertEquals(673, HeatHatchUtil.getQualifiedOperatingTemperature(hatches, 673, 3));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(hatches, 4, 673, false));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(hatches, 3, 673, true));
        assertEquals(1536.25, first.getSensibleHeatLedger().storedHu());
        assertEquals(1538.75, second.getSensibleHeatLedger().storedHu());
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(hatches, 3, 673, false));
        assertEquals(1536, first.getSensibleHeatLedger().storedHu());
        assertEquals(1536, second.getSensibleHeatLedger().storedHu());
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(hatches, 1, 673, false));
    }

    @Test
    void nominalTierDoesNotPromoteOneHuOrTheCoolStoreBesideIt() {
        HeatContainerHandler highTier = hatch(GTValues.LuV, 1);
        IHeatable cool = mock(IHeatable.class);
        when(cool.getTemperature()).thenReturn(473);
        when(cool.getHeatStored()).thenReturn(100_000L);
        List<IHeatable> hatches = Arrays.asList(highTier, cool);
        assertEquals(1673, highTier.getMaxTemperature());
        assertEquals(293, highTier.getTemperature());
        assertEquals(0, HeatHatchUtil.getUsableHeat(hatches, 1673));
        assertEquals(0, HeatHatchUtil.getQualifiedOperatingTemperature(hatches, 1673, 1));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(hatches, 1, 1673, false));
        assertEquals(100_000, HeatHatchUtil.getUsableHeat(hatches, 473));
    }

    private static HeatContainerHandler hatch(int tier, double heat) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "test_sensible_input"), tier, false);
        HeatContainerHandler receiver = (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
        assertEquals(heat, receiver.changeHeatExact(heat));
        return receiver;
    }
}
