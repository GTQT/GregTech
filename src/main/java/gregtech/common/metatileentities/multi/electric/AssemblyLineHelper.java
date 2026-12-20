package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeInput;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Pure ordered-input, research and beam-timing logic for {@link MetaTileEntityAssemblyLine}.
 */
public final class AssemblyLineHelper {

    public static final int ORDER_OK = 0;
    public static final int ORDER_NOT_ENOUGH_SLOTS = 1;
    public static final int ORDER_MISSING_INPUT = 2;
    public static final int ORDER_MISMATCH = 3;

    private AssemblyLineHelper() {}

    /**
     * Checks that the non-empty first slots of {@code handlers}, in order, match {@code inputs} in order.
     * Handlers without slots count as empty.
     *
     * @return one of the {@code ORDER_*} codes
     */
    public static int checkOrderedItems(@NotNull List<GTRecipeInput> inputs,
                                        @NotNull List<? extends IItemHandler> handlers) {
        int handlerCount = handlers.size();
        if (handlerCount < inputs.size()) return ORDER_NOT_ENOUGH_SLOTS;
        int index = 0;
        for (GTRecipeInput input : inputs) {
            while (index < handlerCount && firstStack(handlers.get(index)).isEmpty()) {
                index++;
            }
            if (index >= handlerCount) return ORDER_MISSING_INPUT;
            if (!input.acceptsStack(firstStack(handlers.get(index)))) return ORDER_MISMATCH;
            index++;
        }
        return ORDER_OK;
    }

    /**
     * Checks that tank {@code i} holds a fluid accepted by fluid input {@code i}.
     *
     * @return {@link #ORDER_OK}, {@link #ORDER_NOT_ENOUGH_SLOTS} or {@link #ORDER_MISMATCH}
     */
    public static int checkOrderedFluids(@NotNull List<GTRecipeInput> inputs,
                                         @NotNull List<? extends IFluidTank> tanks) {
        if (tanks.size() < inputs.size()) return ORDER_NOT_ENOUGH_SLOTS;
        for (int i = 0; i < inputs.size(); i++) {
            FluidStack tankFluid = tanks.get(i).getFluid();
            if (tankFluid == null || !inputs.get(i).acceptsFluid(tankFluid)) return ORDER_MISMATCH;
        }
        return ORDER_OK;
    }

    /** Whether any hatch is creative or holds the research data for {@code recipe}. */
    public static boolean isRecipeAvailable(@NotNull Iterable<? extends IDataAccessHatch> hatches,
                                            @NotNull Recipe recipe) {
        for (IDataAccessHatch hatch : hatches) {
            if (hatch.isCreative() || hatch.isRecipeAvailable(recipe)) return true;
        }
        return false;
    }

    /** Ticks each beam stays visible: the recipe split evenly over all beams, at least {@code 1}. */
    public static int computeBeamTime(int maxProgress, int maxBeams) {
        return Math.max(1, maxProgress / Math.max(1, maxBeams));
    }

    /** Number of beams visible at {@code progress}, capped at {@code maxBeams}. */
    public static int computeBeamCount(int progress, int beamTime, int maxBeams) {
        if (maxBeams <= 0) return 0;
        return Math.min(maxBeams, Math.max(0, progress) / Math.max(1, beamTime) + 1);
    }

    @NotNull
    private static ItemStack firstStack(@NotNull IItemHandler handler) {
        return handler.getSlots() == 0 ? ItemStack.EMPTY : handler.getStackInSlot(0);
    }
}
