package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitIntent;
import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class CircuitOrders {

    private final AbstractRecipeLogic logic;
    private final List<CircuitRecipeInput> pending = new ArrayList<>();
    private boolean restore = true;
    boolean committing;

    CircuitOrders(AbstractRecipeLogic logic) {
        this.logic = logic;
    }

    void reset() {
        pending.clear();
        restore = true;
    }

    void register(CircuitRecipeInput input) {
        for (int i = 0; i < pending.size(); i++) {
            if (pending.get(i).sameSlot(input)) return;
        }
        pending.add(input);
    }

    // Persist at the slot so re-forming a controller never binds a saved order to an unrelated bus index.
    private void restoreFrom(IItemHandler view) {
        if (view instanceof GhostCircuitItemStackHandler ghost && ghost.pendingOrder() != null &&
                ghost.getMetaTileEntity() instanceof ICircuitRecipeInput source) {
            CircuitRecipeInput input = source.getCircuitInput();
            if (input != null) register(input);
        } else if (view instanceof ItemHandlerList list) {
            for (IItemHandler child : list.getBackingHandlers()) restoreFrom(child);
        } else if (view instanceof DualHandler dual) {
            restoreFrom(dual.getItemDelegate());
        }
    }

    void releaseConsumed() {
        for (int i = pending.size() - 1; i >= 0; i--) {
            if (pending.get(i).releaseIfConsumed()) pending.remove(i);
        }
    }

    // A null result blocks a torn scope, e.g. two pending buses combined after a distinct-mode change.
    @Nullable CircuitIntent forScope(IItemHandler items, IMultipleTankHandler fluids) {
        if (committing) return null;
        if (restore) {
            restoreFrom(logic.getInputInventory());
            restore = false;
        }
        CircuitIntent result = CircuitIntent.UNMANAGED;
        for (int i = pending.size() - 1; i >= 0; i--) {
            CircuitRecipeInput input = pending.get(i);
            if (input.releaseIfConsumed()) {
                pending.remove(i);
                continue;
            }
            if (!input.covers(items, fluids)) {
                if (input.overlaps(items, fluids)) return null;
                continue;
            }
            CircuitIntent intent = input.pending().getIntent();
            if (result != CircuitIntent.UNMANAGED || !input.configured(intent)) return null;
            result = intent;
        }
        return result;
    }

    boolean allows(Recipe recipe, IItemHandler items, IMultipleTankHandler fluids) {
        CircuitIntent intent = forScope(items, fluids);
        return intent != null && intent.matches(recipe);
    }

    static @Nullable Recipe find(RecipeMap<?> map, long voltage, IItemHandlerModifiable items,
                                 IMultipleTankHandler fluids, CircuitIntent intent) {
        // Native lookups also supply dynamic recipes which have no ingredient-tree entry.
        Recipe candidate = map.findRecipe(voltage, items, fluids);
        if (candidate == null || intent.matches(candidate)) return candidate;
        List<ItemStack> stacks = new ArrayList<>(items.getSlots());
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        List<FluidStack> liquids = new ArrayList<>(fluids.getTanks());
        for (int i = 0; i < fluids.getTanks(); i++) {
            FluidStack stack = fluids.getTankAt(i).getFluid();
            if (stack != null && stack.amount > 0) liquids.add(stack);
        }
        return map.find(stacks, liquids, recipe -> recipe.getEUt() <= voltage && intent.matches(recipe) &&
                recipe.matches(false, items, fluids));
    }
}
