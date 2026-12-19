package gregtech.common.metatileentities.multi.multiblockpart.hpca;

import gregtech.api.GTValues;

final class HPCAComponentMath {

    private HPCAComponentMath() {}

    static int coolerUpkeepTier(boolean supers, boolean ultimate) {
        if (ultimate) {
            return GTValues.UV;
        }
        if (supers) {
            return GTValues.ZPM;
        }
        return GTValues.LuV;
    }

    static int coolerAmount(boolean supers, boolean ultimate) {
        if (ultimate) {
            return 128;
        }
        if (supers) {
            return 32;
        }
        return 8;
    }

    static int coolerMaxCoolant(boolean supers, boolean ultimate) {
        if (ultimate) {
            return 4096;
        }
        if (supers) {
            return 1024;
        }
        return 256;
    }

    static boolean coolerIsAdvanced(boolean supers, boolean ultimate) {
        return ultimate || supers;
    }

    static int basicCoolerUpkeepTier(boolean advanced) {
        return advanced ? GTValues.IV : -1;
    }

    static int basicCoolerAmount(boolean advanced) {
        return advanced ? 2 : 1;
    }

    static int basicCoolerMaxCoolant(boolean advanced) {
        return advanced ? 8 : 0;
    }

    static int computationUpkeepTier(boolean advanced, boolean damaged) {
        return advanced ? GTValues.IV : GTValues.EV;
    }

    static int computationMaxTier(boolean advanced, boolean damaged) {
        return advanced ? GTValues.ZPM : GTValues.LuV;
    }

    static int computationCwuTier(boolean advanced, boolean damaged) {
        if (damaged) {
            return -1;
        }
        return advanced ? GTValues.LuV : GTValues.IV;
    }

    static int computationCooling(boolean advanced, boolean damaged) {
        return advanced ? 4 : 2;
    }

    static int advancedComputationUpkeepTier(boolean ultimate) {
        return ultimate ? GTValues.UV : GTValues.LuV;
    }

    static int advancedComputationMaxTier(boolean ultimate) {
        return ultimate ? GTValues.UHV : GTValues.LuV;
    }

    static int advancedComputationCwuTier(boolean ultimate) {
        return ultimate ? GTValues.UV : GTValues.ZPM;
    }

    static int advancedComputationCooling(boolean ultimate) {
        return ultimate ? 64 : 16;
    }
}
