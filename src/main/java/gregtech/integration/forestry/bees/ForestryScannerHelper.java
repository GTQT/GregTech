package gregtech.integration.forestry.bees;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import java.util.List;

final class ForestryScannerHelper {

    private ForestryScannerHelper() {}

    static boolean isVoltageCompatible(long voltage, int recipeEut, boolean exactVoltage) {
        if (exactVoltage) {
            return voltage == recipeEut;
        }
        return voltage >= recipeEut;
    }

    static boolean hasRequiredFluid(@Nullable List<FluidStack> fluidInputs, @Nullable FluidStack required) {
        if (fluidInputs == null || fluidInputs.isEmpty() || required == null) {
            return false;
        }
        for (FluidStack fluidStack : fluidInputs) {
            if (fluidStack != null && fluidStack.containsFluid(required)) {
                return true;
            }
        }
        return false;
    }

    static boolean isScannableStack(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty();
    }
}
