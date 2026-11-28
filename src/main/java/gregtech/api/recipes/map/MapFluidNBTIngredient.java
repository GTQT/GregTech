package gregtech.api.recipes.map;

import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.util.GTUtility;

import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Special {@link AbstractMapIngredient} for {@link GTRecipeInput} fluid ingredients carrying an
 * {@code NBTMatcher} / {@code NBTCondition}. Strictly separates stored rule keys from runtime lookup keys,
 * buckets O(1) by fluid registry name, and evaluates predicates explicitly via {@link #matchesLookup}.
 */
public class MapFluidNBTIngredient extends MapFluidIngredient {

    @Nullable
    protected final GTRecipeInput gtRecipeInput;
    @Nullable
    protected final FluidStack fluidStack;
    private final boolean isLookup;

    public MapFluidNBTIngredient(@NotNull GTRecipeInput fluidInput) {
        super(fluidInput);
        this.gtRecipeInput = fluidInput;
        this.fluidStack = null;
        this.isLookup = false;
    }

    public MapFluidNBTIngredient(@NotNull FluidStack stack) {
        super(stack);
        this.gtRecipeInput = null;
        this.fluidStack = GTUtility.copy(Math.max(1, stack.amount), stack);
        this.isLookup = true;
    }

    @Override
    protected int hash() {
        int hash = 31 * fluid.getName().hashCode() + (isLookup ? 1 : 0);
        if (isLookup) {
            return 31 * hash + Objects.hashCode(tag);
        }
        if (gtRecipeInput != null) {
            hash = 31 * hash + Objects.hashCode(gtRecipeInput.getNBTMatcher());
            hash = 31 * hash + Objects.hashCode(gtRecipeInput.getNBTMatchingCondition());
            if (gtRecipeInput.getNBTMatcher() == null) {
                hash = 31 * hash + Objects.hashCode(tag);
            }
        }
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof MapFluidNBTIngredient other) || this.objClass != other.objClass) {
            return false;
        }
        if (this.isLookup != other.isLookup || !this.fluid.getName().equals(other.fluid.getName())) {
            return false;
        }
        if (this.isLookup) {
            return Objects.equals(this.tag, other.tag);
        }
        if (this.gtRecipeInput == other.gtRecipeInput) {
            return true;
        }
        return this.gtRecipeInput != null && other.gtRecipeInput != null &&
                this.gtRecipeInput.equalIgnoreAmount(other.gtRecipeInput);
    }

    @Override
    public int specialBucketHashCode() {
        return fluid.getName().hashCode();
    }

    @Override
    public boolean sameSpecialBucket(@NotNull AbstractMapIngredient other) {
        return this.fluid.getName().equals(((MapFluidNBTIngredient) other).fluid.getName());
    }

    @Override
    public boolean matchesLookup(@NotNull AbstractMapIngredient lookup) {
        if (!this.isLookup && this.gtRecipeInput != null &&
                lookup instanceof MapFluidNBTIngredient other && other.isLookup && other.fluidStack != null) {
            return this.fluid.getName().equals(other.fluid.getName()) &&
                    this.gtRecipeInput.acceptsFluid(other.fluidStack);
        }
        return false;
    }

    @Override
    public String toString() {
        return "MapFluidNBTIngredient{fluid=" + fluid.getName() + "}";
    }

    @Override
    public boolean isSpecialIngredient() {
        return true;
    }
}
