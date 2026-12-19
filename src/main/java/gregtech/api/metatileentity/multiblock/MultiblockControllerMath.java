package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.IMultipleTankHandler;

import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure Java 8 math helpers for fuel, heat, and multi-map multiblock controllers.
 * Free of static initializers, non-constant static fields, and enum switches.
 */
public final class MultiblockControllerMath {

    private static final int DEFAULT_TEMPERATURE = 293;

    private MultiblockControllerMath() {}

    public static boolean isDynamoTierTooLow(long outputVoltage, long outputAmperage, long recipeEUt) {
        if (outputVoltage <= 0L || outputAmperage <= 0L) {
            return recipeEUt > 0L;
        }
        long maxOutput = outputVoltage > Long.MAX_VALUE / outputAmperage ?
                Long.MAX_VALUE : outputVoltage * outputAmperage;
        return maxOutput < recipeEUt;
    }

    public static boolean isDynamoFull(long capacity, long canBeInserted, long recipeEUt) {
        if (capacity <= 0L) {
            return false;
        }
        long absEUt = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
        long requiredOutputSpace = Math.max(1L, absEUt);
        return canBeInserted < requiredOutputSpace;
    }

    @NotNull
    public static int[] sumMatchingFluid(@Nullable FluidStack testStack, @Nullable IMultipleTankHandler multiTank) {
        long fluidAmount = 0L;
        long fluidCapacity = 0L;
        if (testStack != null && multiTank != null) {
            for (IMultipleTankHandler.ITankEntry tank : multiTank) {
                if (tank != null) {
                    FluidStack drainStack = tank.drain(testStack, false);
                    if (drainStack != null && drainStack.amount > 0) {
                        fluidAmount += drainStack.amount;
                        fluidCapacity += Math.max(0, tank.getCapacity());
                    }
                }
            }
        }
        return new int[] {
                (int) Math.min(Integer.MAX_VALUE, fluidAmount),
                (int) Math.min(Integer.MAX_VALUE, fluidCapacity)
        };
    }

    public static double heatProgress(long stored, long capacity) {
        if (capacity <= 0L || stored <= 0L) {
            return 0.0D;
        }
        if (stored >= capacity) {
            return 1.0D;
        }
        return (double) stored / (double) capacity;
    }

    public static long sumHeatStored(@Nullable List<IHeatable> hatches) {
        if (hatches == null) {
            return 0L;
        }
        long total = 0L;
        for (IHeatable hatch : hatches) {
            if (hatch == null) {
                continue;
            }
            long value = Math.max(0L, hatch.getHeatStored());
            total = total > Long.MAX_VALUE - value ? Long.MAX_VALUE : total + value;
        }
        return total;
    }

    public static long sumHeatCapacity(@Nullable List<IHeatable> hatches) {
        if (hatches == null) {
            return 0L;
        }
        long total = 0L;
        for (IHeatable hatch : hatches) {
            if (hatch == null) {
                continue;
            }
            long value = Math.max(0L, hatch.getHeatCapacity());
            total = total > Long.MAX_VALUE - value ? Long.MAX_VALUE : total + value;
        }
        return total;
    }

    public static int maxHeatTemperature(@Nullable List<IHeatable> hatches) {
        int maxTemp = DEFAULT_TEMPERATURE;
        if (hatches == null) {
            return maxTemp;
        }
        for (IHeatable hatch : hatches) {
            if (hatch != null) {
                maxTemp = Math.max(maxTemp, hatch.getTemperature());
            }
        }
        return maxTemp;
    }

    public static int cycleRecipeMapIndex(int currentIndex, int mapCount, boolean reverse) {
        if (mapCount <= 0) {
            return 0;
        }
        int normalized = Math.floorMod(currentIndex, mapCount);
        if (reverse) {
            return normalized == 0 ? mapCount - 1 : normalized - 1;
        }
        return normalized == mapCount - 1 ? 0 : normalized + 1;
    }
}
