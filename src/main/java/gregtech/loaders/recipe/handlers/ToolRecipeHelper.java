package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.NotNull;

final class ToolRecipeHelper {

    static final int VOLTAGE_BLAST_TEMP_EXCLUSIVE = 2800;

    private ToolRecipeHelper() {}

    static long getVoltageMultiplier(int blastTemp, long ulvVoltage, long lvVoltage) {
        return blastTemp > VOLTAGE_BLAST_TEMP_EXCLUSIVE ? lvVoltage : ulvVoltage;
    }

    static int computeBuzzsawLatheDuration(long mass) {
        if (mass <= 0L) {
            return 1;
        }
        if (mass > Integer.MAX_VALUE / 4L) {
            return Integer.MAX_VALUE;
        }
        return (int) (mass * 4L);
    }

    static boolean shouldGeneratePocketMultitool(boolean hasPlate, boolean hasLongRod,
                                                 boolean hasRing, boolean hasBoltScrew) {
        return hasPlate && hasLongRod && hasRing && hasBoltScrew;
    }

    static boolean shouldGenerateBoltScrewRodTools(boolean hasRod, boolean hasPlate, boolean hasBoltScrew) {
        return hasRod && hasPlate && hasBoltScrew;
    }

    static boolean shouldGenerateToolbelt(boolean hasRod, boolean hasBoltScrew, boolean hasRing) {
        return hasRod && hasBoltScrew && hasRing;
    }

    static boolean shouldGeneratePincers(boolean hasCurvedPlate, boolean hasBoltScrew) {
        return hasCurvedPlate && hasBoltScrew;
    }

    static boolean shouldGenerateUniversalSpade(boolean hasPlate, boolean hasRod) {
        return hasPlate && hasRod;
    }

    static boolean shouldGenerateFlintAndSteel(boolean hasSpringSmall, boolean hasSmallGear, boolean isSteel) {
        return hasSpringSmall && hasSmallGear && !isSteel;
    }

    static boolean hasValidPowerUnitData(boolean hasPowerUnitItem, boolean hasBatteries,
                                         boolean hasBaseMaterial, boolean hasMotorItem) {
        return hasPowerUnitItem && hasBatteries && hasBaseMaterial && hasMotorItem;
    }

    static @NotNull String formatToolRecipeName(@NotNull String toolId, @NotNull String materialName) {
        return toolId + "_" + materialName;
    }

    static @NotNull String formatPowerUnitRecipeName(@NotNull String powerUnitName, @NotNull String batteryName) {
        return powerUnitName + "_" + batteryName;
    }
}
