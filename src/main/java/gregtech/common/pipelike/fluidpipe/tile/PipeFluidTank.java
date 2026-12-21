package gregtech.common.pipelike.fluidpipe.tile;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Fluid pipe channel tank that notifies its owning pipe whenever an executed operation changes stored fluid.
 */
public final class PipeFluidTank extends FluidTank {

    private final Runnable onFluidMutated;
    private boolean suppressNotification;

    PipeFluidTank(int capacity, @NotNull Runnable onFluidMutated) {
        super(capacity);
        this.onFluidMutated = onFluidMutated;
    }

    void setFluidSilent(@Nullable FluidStack fluid) {
        super.setFluid(fluid);
    }

    boolean setSuppressNotification(boolean suppress) {
        boolean previous = this.suppressNotification;
        this.suppressNotification = suppress;
        return previous;
    }

    @Override
    public void setFluid(@Nullable FluidStack fluid) {
        FluidStack previous = this.fluid;
        super.setFluid(fluid);
        if (!suppressNotification && FluidPipeDirtyTracker.hasFluidContentChanged(previous, fluid)) {
            onFluidMutated.run();
        }
    }

    @Override
    public int fillInternal(FluidStack resource, boolean doFill) {
        int filled = super.fillInternal(resource, doFill);
        if (!suppressNotification && FluidPipeDirtyTracker.shouldMarkDirtyForFill(doFill, filled)) {
            onFluidMutated.run();
        }
        return filled;
    }

    @Nullable
    @Override
    public FluidStack drainInternal(int maxDrain, boolean doDrain) {
        FluidStack drained = super.drainInternal(maxDrain, doDrain);
        if (!suppressNotification && FluidPipeDirtyTracker.shouldMarkDirtyForDrain(doDrain, drained)) {
            onFluidMutated.run();
        }
        return drained;
    }
}
