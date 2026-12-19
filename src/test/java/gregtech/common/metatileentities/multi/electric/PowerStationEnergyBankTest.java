package gregtech.common.metatileentities.multi.electric;

import gregtech.api.metatileentity.multiblock.IBatteryData;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation.PowerStationEnergyBank;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;

import static gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation.PASSIVE_DRAIN_DIVISOR;
import static gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation.PASSIVE_DRAIN_MAX_PER_STORAGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerStationEnergyBankTest {

    private static final BigInteger LIMB = BigInteger.ONE.shiftLeft(63);

    @Test
    void multiLimbConstructorFillDrainAndHasEnergyTrackCarryAndBorrow() {
        long half = 5_000_000_000_000_000_000L;
        PowerStationEnergyBank bank = new PowerStationEnergyBank(Arrays.asList(battery(half), battery(half)));
        BigInteger cap = BigInteger.valueOf(half).multiply(BigInteger.valueOf(2));
        assertEquals(cap, bank.getCapacity());
        assertEquals(BigInteger.ZERO, bank.getStored());
        assertFalse(bank.hasEnergy());
        assertEquals(PASSIVE_DRAIN_MAX_PER_STORAGE * 2, bank.getPassiveDrainPerTick());

        assertEquals(half, bank.fill(half));
        assertTrue(bank.hasEnergy());
        assertEquals(half, bank.fill(half));
        assertEquals(cap, bank.getStored());
        assertEquals(0L, bank.fill(100L));

        assertEquals(half, bank.drain(half));
        assertEquals(BigInteger.valueOf(half), bank.getStored());
        assertEquals(half, bank.drain(half + 10L));
        assertFalse(bank.hasEnergy());
    }

    @Test
    void fillAcrossLimbBoundaryHandlesExactAndCappedCarry() {
        long capLow = 100L;
        PowerStationEnergyBank capped = new PowerStationEnergyBank(
                Arrays.asList(battery(Long.MAX_VALUE), battery(1L), battery(capLow)));
        assertEquals(Long.MAX_VALUE, capped.fill(Long.MAX_VALUE));
        assertEquals(101L, capped.fill(500L));
        assertEquals(LIMB.add(BigInteger.valueOf(capLow)), capped.getStored());
        assertTrue(capped.hasEnergy());

        PowerStationEnergyBank single = new PowerStationEnergyBank(Collections.singletonList(battery(1_000L)));
        assertEquals(500L, single.fill(500L));
        assertEquals(BigInteger.valueOf(500L), single.getStored());
        assertEquals(500L, single.fill(800L));

        PowerStationEnergyBank uncapped = new PowerStationEnergyBank(
                Arrays.asList(battery(Long.MAX_VALUE), battery(Long.MAX_VALUE)));
        assertEquals(5L, uncapped.fill(5L));
        assertEquals(Long.MAX_VALUE - 5L, uncapped.fill(Long.MAX_VALUE - 5L));
        assertEquals(10L, uncapped.fill(10L));
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.TEN), uncapped.getStored());
        assertEquals(9L, uncapped.drain(9L));
        assertEquals(1L, uncapped.drain(1L));
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE), uncapped.getStored());
    }

    @Test
    void fillRejectsNegativeAndHandlesCorruptStoredAboveMax() {
        PowerStationEnergyBank bank = new PowerStationEnergyBank(Collections.singletonList(battery(1_000L)));
        assertThrows(IllegalArgumentException.class, () -> bank.fill(-1L));
        assertThrows(IllegalArgumentException.class, () -> bank.drain(-1L));

        NBTTagCompound highLow = new NBTTagCompound();
        highLow.setLong("Stored0", 0L);
        highLow.setLong("Stored1", 2_000L);
        PowerStationEnergyBank overLow = new PowerStationEnergyBank(highLow);
        assertEquals(0L, overLow.fill(50L));
        assertEquals(BigInteger.valueOf(2_000L), overLow.getStored());

        NBTTagCompound highLimb = new NBTTagCompound();
        highLimb.setLong("Stored0", 2L);
        highLimb.setLong("Stored1", 5L);
        PowerStationEnergyBank overLimb = new PowerStationEnergyBank(highLimb);
        assertEquals(0L, overLimb.fill(50L));
        assertEquals(LIMB.multiply(BigInteger.valueOf(2)).add(BigInteger.valueOf(5L)), overLimb.getStored());
    }

    @Test
    void passiveDrainCarriesRemainderAndCapsPerStorage() {
        long atCap = PASSIVE_DRAIN_DIVISOR * PASSIVE_DRAIN_MAX_PER_STORAGE;
        PowerStationEnergyBank capped = new PowerStationEnergyBank(Arrays.asList(
                battery(atCap - 1L), battery(atCap), battery(atCap + 100L)));
        assertEquals(PASSIVE_DRAIN_MAX_PER_STORAGE * 3 - 1L, capped.getPassiveDrainPerTick());

        PowerStationEnergyBank exactCarry = new PowerStationEnergyBank(Arrays.asList(
                battery(PASSIVE_DRAIN_DIVISOR - 1L), battery(1L)));
        assertEquals(1L, exactCarry.getPassiveDrainPerTick());

        PowerStationEnergyBank overCarry = new PowerStationEnergyBank(Arrays.asList(
                battery(PASSIVE_DRAIN_DIVISOR + 5L), battery(PASSIVE_DRAIN_DIVISOR - 2L)));
        assertEquals(2L, overCarry.getPassiveDrainPerTick());

        PowerStationEnergyBank noCarry = new PowerStationEnergyBank(Arrays.asList(
                battery(PASSIVE_DRAIN_DIVISOR / 2L), battery(PASSIVE_DRAIN_DIVISOR / 2L - 1L)));
        assertEquals(0L, noCarry.getPassiveDrainPerTick());
    }

    @Test
    void rebuildResetsDrainModAndClampsStoredAcrossAllLimbCases() {
        PowerStationEnergyBank bank = new PowerStationEnergyBank(
                Collections.singletonList(battery(PASSIVE_DRAIN_DIVISOR - 1L)));
        assertEquals(0L, bank.getPassiveDrainPerTick());
        bank.rebuild(Collections.singletonList(battery(PASSIVE_DRAIN_DIVISOR + 1L)));
        assertEquals(1L, bank.getPassiveDrainPerTick());
        assertThrows(IllegalArgumentException.class, () -> bank.rebuild(Collections.emptyList()));

        PowerStationEnergyBank multi = new PowerStationEnergyBank(
                Arrays.asList(battery(Long.MAX_VALUE), battery(1L), battery(500L)));
        multi.fill(Long.MAX_VALUE);
        multi.fill(400L);
        multi.rebuild(Arrays.asList(battery(Long.MAX_VALUE), battery(1L), battery(600L)));
        assertEquals(LIMB.add(BigInteger.valueOf(399L)), multi.getStored());
        multi.rebuild(Arrays.asList(battery(Long.MAX_VALUE), battery(1L), battery(200L)));
        assertEquals(LIMB.add(BigInteger.valueOf(200L)), multi.getStored());
        multi.rebuild(Collections.singletonList(battery(1_000L)));
        assertEquals(BigInteger.valueOf(1_000L), multi.getStored());
    }

    @Test
    void legacyAndModernNbtRoundTripPreserveStoredAndDrainState() {
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger("Size", 2);
        NBTTagCompound b0 = new NBTTagCompound();
        b0.setLong("Stored", 400L);
        b0.setLong("Max", PASSIVE_DRAIN_DIVISOR + 10L);
        NBTTagCompound b1 = new NBTTagCompound();
        b1.setLong("Max", PASSIVE_DRAIN_DIVISOR - 10L);
        legacy.setTag("0", b0);
        legacy.setTag("1", b1);
        PowerStationEnergyBank fromLegacy = new PowerStationEnergyBank(legacy);
        assertEquals(BigInteger.valueOf(400L), fromLegacy.getStored());
        assertEquals(BigInteger.valueOf(PASSIVE_DRAIN_DIVISOR * 2L), fromLegacy.getCapacity());
        assertEquals(2L, fromLegacy.getPassiveDrainPerTick());
        NBTTagCompound saved = fromLegacy.writeToNBT(new NBTTagCompound());
        assertEquals(400L, saved.getLong("Stored1"));
        assertEquals(2L, saved.getLong("drain"));
        PowerStationEnergyBank modBank = new PowerStationEnergyBank(
                Arrays.asList(battery(Long.MAX_VALUE), battery(Long.MAX_VALUE)));
        modBank.fill(Long.MAX_VALUE);
        modBank.fill(15L);
        modBank.rebuild(Arrays.asList(battery(Long.MAX_VALUE), battery(PASSIVE_DRAIN_DIVISOR + 7L)));
        NBTTagCompound modSaved = modBank.writeToNBT(new NBTTagCompound());
        assertEquals(1L, modSaved.getLong("Stored0"));
        assertEquals(7L, modSaved.getLong("drainMod"));
    }

    @Test
    void computeFillRatioHandlesNullBoundsExactFractionsAndHugeValues() {
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(null, BigInteger.TEN));
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(BigInteger.TEN, null));
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(BigInteger.ZERO, BigInteger.TEN));
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(BigInteger.valueOf(-1), BigInteger.TEN));
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(BigInteger.TEN, BigInteger.ZERO));
        assertEquals(0.0, PowerStationEnergyBank.computeFillRatio(BigInteger.TEN, BigInteger.valueOf(-5)));
        assertEquals(1.0, PowerStationEnergyBank.computeFillRatio(BigInteger.TEN, BigInteger.TEN));
        assertEquals(1.0, PowerStationEnergyBank.computeFillRatio(BigInteger.valueOf(12), BigInteger.TEN));
        assertEquals(0.75, PowerStationEnergyBank.computeFillRatio(BigInteger.valueOf(3), BigInteger.valueOf(4)));
        assertEquals(0.6666666667, PowerStationEnergyBank.computeFillRatio(
                BigInteger.valueOf(2), BigInteger.valueOf(3)), 1e-12);
        BigInteger huge = BigInteger.ONE.shiftLeft(100);
        assertEquals(0.75, PowerStationEnergyBank.computeFillRatio(
                huge.multiply(BigInteger.valueOf(3)), huge.multiply(BigInteger.valueOf(4))), 1e-12);
    }

    private static IBatteryData battery(long capacity) {
        return new IBatteryData() {
            @Override public int getTier() { return 0; }
            @Override public long getCapacity() { return capacity; }
            @NotNull @Override public String getBatteryName() { return "test"; }
        };
    }
}
