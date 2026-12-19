package gregtech.api.capability;

import gregtech.common.ConfigHolder;

import net.minecraftforge.energy.IEnergyStorage;

public class FeCompat {

    /**
     * Conversion ratio used by energy converters
     */
    public static int ratio(boolean feToEu) {
        return feToEu ? ConfigHolder.compat.energy.feToEuRatio : ConfigHolder.compat.energy.euToFeRatio;
    }

    /**
     * Converts eu to fe, using specified ratio
     * 
     * @return fe
     */
    public static int toFe(long eu, int ratio) {
        return (int) toFeLong(eu, ratio);
    }

    /**
     * Converts eu to fe, using specified ratio, and returns as a long.
     * Can be used for overflow protection.
     * 
     * @return fe
     */
    public static long toFeLong(long eu, int ratio) {
        return eu * ratio;
    }

    /**
     * Converts eu to fe, using a specified ratio, and with a specified upper bound.
     * This can be useful for dealing with int-overflows when converting from a long to an int.
     * 
     * @return fe
     */
    public static int toFeBounded(long eu, int ratio, int max) {
        if (eu <= 0L || ratio <= 0 || max <= 0) {
            return 0;
        }
        if (eu > max / ratio) {
            return max;
        }
        return (int) (eu * ratio);
    }

    /**
     * Converts fe to eu, using specified ratio
     * 
     * @return eu
     */
    public static long toEu(long fe, int ratio) {
        return ratio <= 0 ? 0L : fe / ratio;
    }

    /**
     * Inserts energy to the storage. EU -> FE conversion is performed.
     * 
     * @return amount of EU inserted
     */
    public static long insertEu(IEnergyStorage storage, long amountEU) {
        int euToFeRatio = ratio(false);
        if (amountEU <= 0L || euToFeRatio <= 0) {
            return 0L;
        }
        int simulated = storage.receiveEnergy(toFeBounded(amountEU, euToFeRatio, Integer.MAX_VALUE), true);
        int aligned = simulated - simulated % euToFeRatio;
        if (aligned <= 0) {
            return 0L;
        }
        int maxAttempts = Math.max(16, euToFeRatio);
        int attempts = 0;
        while (aligned < simulated && attempts++ < maxAttempts) {
            int next = storage.receiveEnergy(aligned, true);
            if (next <= 0) {
                return 0L;
            }
            if (next >= aligned) {
                break;
            }
            simulated = next;
            aligned = simulated - simulated % euToFeRatio;
            if (aligned <= 0) {
                return 0L;
            }
        }
        long inserted = storage.receiveEnergy(aligned, false);
        return inserted <= 0 ? 0L : (inserted + euToFeRatio - 1L) / euToFeRatio;
    }

    /**
     * Extracts energy from the storage. EU -> FE conversion is performed.
     * 
     * @return amount of EU extracted
     */
    public static long extractEu(IEnergyStorage storage, long amountEU) {
        int euToFeRatio = ratio(false);
        if (amountEU <= 0L || euToFeRatio <= 0) {
            return 0L;
        }
        int extract = storage.extractEnergy(toFeBounded(amountEU, euToFeRatio, Integer.MAX_VALUE), true);
        int aligned = extract - extract % euToFeRatio;
        if (aligned <= 0) {
            return 0L;
        }
        int extracted = storage.extractEnergy(aligned, false);
        return extracted <= 0 ? 0L : toEu(extracted, euToFeRatio);
    }
}
