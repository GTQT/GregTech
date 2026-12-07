package gregtech.common.metatileentities.multi.electric;

import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation.PowerStationEnergyBank;

import com.cleanroommc.modularui.utils.serialization.ByteBufAdapters;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.time.Duration;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Overflow-safe {@link BigInteger} throughput accumulator, saturated {@code long} clamping,
 * fill/drain duration math, and server-authoritative UI sync helpers for
 * {@link MetaTileEntityPowerSubstation}.
 */
final class PowerSubstationStats {

    static final BigInteger BIG_INTEGER_MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);
    static final BigInteger TICKS_PER_SECOND = BigInteger.valueOf(20L);
    static final BigInteger ONE_HOUR_SECONDS = BigInteger.valueOf(60L * 60L);

    private BigInteger netInLastSec = BigInteger.ZERO;
    private BigInteger averageInLastSec = BigInteger.ZERO;
    private BigInteger netOutLastSec = BigInteger.ZERO;
    private BigInteger averageOutLastSec = BigInteger.ZERO;

    void recordEnergyIn(long amount) {
        if (amount > 0L) {
            netInLastSec = netInLastSec.add(BigInteger.valueOf(amount));
        }
    }

    void recordEnergyOut(long amount) {
        if (amount > 0L) {
            netOutLastSec = netOutLastSec.add(BigInteger.valueOf(amount));
        }
    }

    void tickSecond() {
        averageInLastSec = netInLastSec.divide(TICKS_PER_SECOND);
        averageOutLastSec = netOutLastSec.divide(TICKS_PER_SECOND);
        netInLastSec = BigInteger.ZERO;
        netOutLastSec = BigInteger.ZERO;
    }

    void reset() {
        netInLastSec = BigInteger.ZERO;
        averageInLastSec = BigInteger.ZERO;
        netOutLastSec = BigInteger.ZERO;
        averageOutLastSec = BigInteger.ZERO;
    }

    @NotNull
    BigInteger getNetInLastSec() {
        return netInLastSec;
    }

    @NotNull
    BigInteger getNetOutLastSec() {
        return netOutLastSec;
    }

    @NotNull
    BigInteger getAverageInLastSec() {
        return averageInLastSec;
    }

    @NotNull
    BigInteger getAverageOutLastSec() {
        return averageOutLastSec;
    }

    long getAverageInLastSecLong() {
        return clampToNonNegativeLong(averageInLastSec);
    }

    long getAverageOutLastSecLong() {
        return clampToNonNegativeLong(averageOutLastSec);
    }

    static long clampToNonNegativeLong(@Nullable BigInteger value) {
        if (value == null || value.signum() <= 0) {
            return 0L;
        }
        if (value.compareTo(BIG_INTEGER_MAX_LONG) >= 0) {
            return Long.MAX_VALUE;
        }
        return value.longValue();
    }

    @Nullable
    static BigInteger computeTimeToFillSeconds(@NotNull BigInteger stored, @NotNull BigInteger capacity,
                                               @NotNull BigInteger avgInPerTick, @NotNull BigInteger avgOutPerTick) {
        BigInteger deltaPerTick = avgInPerTick.subtract(avgOutPerTick);
        if (deltaPerTick.signum() <= 0) {
            return null;
        }
        BigInteger remaining = capacity.subtract(stored);
        if (remaining.signum() <= 0) {
            return BigInteger.ZERO;
        }
        return remaining.divide(deltaPerTick.multiply(TICKS_PER_SECOND));
    }

    @Nullable
    static BigInteger computeTimeToDrainSeconds(@NotNull BigInteger stored,
                                                @NotNull BigInteger avgInPerTick, @NotNull BigInteger avgOutPerTick) {
        BigInteger deltaPerTick = avgOutPerTick.subtract(avgInPerTick);
        if (deltaPerTick.signum() <= 0) {
            return null;
        }
        if (stored.signum() <= 0) {
            return BigInteger.ZERO;
        }
        return stored.divide(deltaPerTick.multiply(TICKS_PER_SECOND));
    }

    @NotNull
    static TimeDisplay formatTimeDisplay(@NotNull BigInteger timeSeconds) {
        if (timeSeconds.signum() < 0) {
            timeSeconds = BigInteger.ZERO;
        } else if (timeSeconds.compareTo(BIG_INTEGER_MAX_LONG) > 0) {
            timeSeconds = BIG_INTEGER_MAX_LONG;
        }

        Duration duration = Duration.ofSeconds(timeSeconds.longValue());
        String key;
        long fillTime;
        if (duration.getSeconds() <= 180) {
            fillTime = duration.getSeconds();
            key = "gregtech.multiblock.power_substation.time_seconds";
        } else if (duration.toMinutes() <= 180) {
            fillTime = duration.toMinutes();
            key = "gregtech.multiblock.power_substation.time_minutes";
        } else if (duration.toHours() <= 72) {
            fillTime = duration.toHours();
            key = "gregtech.multiblock.power_substation.time_hours";
        } else if (duration.toDays() <= 730) {
            fillTime = duration.toDays();
            key = "gregtech.multiblock.power_substation.time_days";
        } else if (duration.toDays() / 365 < 1_000_000) {
            fillTime = duration.toDays() / 365;
            key = "gregtech.multiblock.power_substation.time_years";
        } else {
            return new TimeDisplay("gregtech.multiblock.power_substation.time_forever", null);
        }
        return new TimeDisplay(key, TextFormattingUtil.formatNumbers(fillTime));
    }

    @Nullable
    DisplaySnapshot syncDisplaySnapshot(@NotNull UISyncer syncer, boolean structureFormed,
                                        @Nullable PowerStationEnergyBank energyBank,
                                        @NotNull LongSupplier passiveDrainSupplier) {
        if (!syncer.syncBoolean(() -> structureFormed && energyBank != null)) {
            return null;
        }
        Supplier<BigInteger> storedSupplier = () -> energyBank.getStored();
        Supplier<BigInteger> capacitySupplier = () -> energyBank.getCapacity();
        BigInteger stored = syncer.syncObject(storedSupplier, ByteBufAdapters.BIG_INT);
        BigInteger capacity = syncer.syncObject(capacitySupplier, ByteBufAdapters.BIG_INT);
        long passiveDrain = syncer.syncLong(passiveDrainSupplier);
        BigInteger avgIn = syncer.syncBigInt(averageInLastSec);
        BigInteger avgOut = syncer.syncBigInt(averageOutLastSec);
        return new DisplaySnapshot(stored, capacity, passiveDrain, avgIn, avgOut,
                computeTimeToFillSeconds(stored, capacity, avgIn, avgOut),
                computeTimeToDrainSeconds(stored, avgIn, avgOut));
    }

    boolean syncUnderOneHourWarning(@NotNull UISyncer syncer, boolean structureFormed,
                                    @Nullable PowerStationEnergyBank energyBank) {
        return syncer.syncBoolean(() -> isUnderOneHourLeft(structureFormed, energyBank));
    }

    boolean isUnderOneHourLeft(boolean structureFormed, @Nullable PowerStationEnergyBank energyBank) {
        if (!structureFormed || energyBank == null) {
            return false;
        }
        BigInteger timeToDrainSeconds = computeTimeToDrainSeconds(
                energyBank.getStored(), averageInLastSec, averageOutLastSec);
        return timeToDrainSeconds != null && timeToDrainSeconds.compareTo(ONE_HOUR_SECONDS) < 0;
    }

    static final class TimeDisplay {

        final String translationKey;
        @Nullable
        final String formattedAmount;

        TimeDisplay(@NotNull String translationKey, @Nullable String formattedAmount) {
            this.translationKey = translationKey;
            this.formattedAmount = formattedAmount;
        }
    }

    static final class DisplaySnapshot {

        final BigInteger stored;
        final BigInteger capacity;
        final long passiveDrain;
        final BigInteger avgIn;
        final BigInteger avgOut;
        @Nullable
        final BigInteger timeToFillSeconds;
        @Nullable
        final BigInteger timeToDrainSeconds;

        DisplaySnapshot(@NotNull BigInteger stored, @NotNull BigInteger capacity, long passiveDrain,
                        @NotNull BigInteger avgIn, @NotNull BigInteger avgOut,
                        @Nullable BigInteger timeToFillSeconds, @Nullable BigInteger timeToDrainSeconds) {
            this.stored = stored;
            this.capacity = capacity;
            this.passiveDrain = passiveDrain;
            this.avgIn = avgIn;
            this.avgOut = avgOut;
            this.timeToFillSeconds = timeToFillSeconds;
            this.timeToDrainSeconds = timeToDrainSeconds;
        }
    }
}
