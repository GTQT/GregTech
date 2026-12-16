package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.fluids.FluidConstants;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.attribute.AttributedFluid;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.unification.material.properties.FluidPipeProperties;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;

final class FluidPipeHazard {

    final boolean burning;
    final boolean leaking;
    final boolean corroding;
    final boolean shattering;
    final boolean melting;

    FluidPipeHazard(boolean burning, boolean leaking, boolean corroding, boolean shattering, boolean melting) {
        this.burning = burning;
        this.leaking = leaking;
        this.corroding = corroding;
        this.shattering = shattering;
        this.melting = melting;
    }

    boolean hasHazard() {
        return burning || leaking || corroding || shattering || melting;
    }

    static @NotNull FluidPipeHazard evaluate(@NotNull FluidPipeProperties prop, @NotNull FluidStack stack) {
        Fluid fluid = stack.getFluid();
        int temperature = fluid.getTemperature(stack);
        boolean burning = prop.getMaxFluidTemperature() < temperature;
        boolean leaking = !prop.isGasProof() && fluid.isGaseous(stack);
        boolean shattering = !prop.isCryoProof() && temperature < FluidConstants.CRYOGENIC_FLUID_THRESHOLD;
        boolean corroding = false;
        boolean melting = false;

        if (fluid instanceof AttributedFluid attributedFluid) {
            FluidState state = attributedFluid.getState();
            if (!prop.canContain(state)) {
                leaking = state == FluidState.GAS;
                melting = state == FluidState.PLASMA;
            }
            if (state == FluidState.PLASMA && prop.canContain(FluidState.PLASMA)) {
                burning = false;
                leaking = false;
            }
            for (FluidAttribute attribute : attributedFluid.getAttributes()) {
                if (!prop.canContain(attribute)) {
                    corroding = true;
                    break;
                }
            }
        }
        return new FluidPipeHazard(burning, leaking, corroding, shattering, melting);
    }

    static int retainFraction(int amount, int numerator, int denominator) {
        if (amount <= 0) return 0;
        return (int) ((long) amount * numerator / denominator);
    }
}
