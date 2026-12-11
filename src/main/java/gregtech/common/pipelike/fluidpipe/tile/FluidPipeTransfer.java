package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.util.GTLog;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;

final class FluidPipeTransfer {

    private FluidPipeTransfer() {}

    static int share(int capacity, long totalCapacity, int budget, int remaining) {
        if (totalCapacity <= budget) return Math.min(capacity, remaining);
        int proportional = (int) ((long) capacity * budget / totalCapacity);
        return Math.min(Math.max(1, proportional), remaining);
    }

    static int move(IFluidHandler source, IFluidHandler target, FluidTank sourceTank, FluidStack fluid, int offered,
                    BlockPos pos) {
        int stored = sourceTank.getFluidAmount();
        FluidStack drained = source.drain(new FluidStack(fluid, offered), true);
        int removed = stored - sourceTank.getFluidAmount();
        if (removed == 0 && (drained == null || drained.amount <= 0)) return 0;
        if (drained == null || removed <= 0 || removed != drained.amount || !drained.isFluidEqual(fluid) ||
                removed > offered) {
            GTLog.logger.error("Fluid handler {} returned {} and removed {} mB for a {} mB request at pipe {}",
                    source.getClass().getName(), drained, removed, offered, pos);
            if (removed > 0) restore(sourceTank, fluid, removed, pos);
            return 0;
        }

        int accepted = target.fill(drained.copy(), true);
        if (accepted < 0 || accepted > drained.amount) {
            GTLog.logger.error("Fluid handler {} returned {} for a {} mB fill from pipe at {}",
                    target.getClass().getName(), accepted, drained.amount, pos);
            accepted = Math.max(0, Math.min(accepted, drained.amount));
        }
        if (accepted < drained.amount) {
            restore(sourceTank, drained, drained.amount - accepted, pos);
        }
        return accepted;
    }

    private static void restore(FluidTank sourceTank, FluidStack fluid, int amount, BlockPos pos) {
        int restored = sourceTank.fill(new FluidStack(fluid, amount), true);
        if (restored != amount) {
            throw new IllegalStateException("Could not restore " + amount + " mB to fluid pipe at " + pos);
        }
    }
}
