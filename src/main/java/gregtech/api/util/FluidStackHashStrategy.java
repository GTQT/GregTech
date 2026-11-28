package gregtech.api.util;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import it.unimi.dsi.fastutil.Hash;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public interface FluidStackHashStrategy extends Hash.Strategy<FluidStack> {

    static Builder builder() {
        return new Builder();
    }

    static FluidStackHashStrategy comparingAll() {
        return Builder.ALL;
    }

    static FluidStackHashStrategy comparingAllButAmount() {
        return Builder.ALL_BUT_AMOUNT;
    }

    class Builder {

        private static final FluidStackHashStrategy ALL = new Builder()
                .compareFluid(true)
                .compareAmount(true)
                .compareNBT(true)
                .build();

        private static final FluidStackHashStrategy ALL_BUT_AMOUNT = new Builder()
                .compareFluid(true)
                .compareNBT(true)
                .build();

        private boolean fluid, amount, nbt;

        public Builder compareFluid(boolean choice) {
            this.fluid = choice;
            return this;
        }

        public Builder compareAmount(boolean choice) {
            this.amount = choice;
            return this;
        }

        public Builder compareNBT(boolean choice) {
            this.nbt = choice;
            return this;
        }

        public FluidStackHashStrategy build() {
            final boolean compareFluid = this.fluid;
            final boolean compareAmount = this.amount;
            final boolean compareNBT = this.nbt;
            return new FluidStackHashStrategy() {

                @Override
                public int hashCode(@Nullable FluidStack other) {
                    if (other == null) {
                        return 0;
                    }
                    int hash = 1;
                    if (compareFluid) {
                        Fluid f = other.getFluid();
                        hash = 31 * hash + (f == null ? 0 : Objects.hashCode(f.getName()));
                    }
                    if (compareAmount) hash = 31 * hash + other.amount;
                    if (compareNBT) hash = 31 * hash + Objects.hashCode(other.tag);
                    return hash;
                }

                @Override
                public boolean equals(@Nullable FluidStack a, @Nullable FluidStack b) {
                    if (a == b) return true;
                    if (a == null || b == null) return false;

                    if (compareFluid) {
                        Fluid fa = a.getFluid();
                        Fluid fb = b.getFluid();
                        if (fa != fb && (fa == null || fb == null || !Objects.equals(fa.getName(), fb.getName()))) {
                            return false;
                        }
                    }
                    return (!compareAmount || a.amount == b.amount) &&
                            (!compareNBT || Objects.equals(a.tag, b.tag));
                }
            };
        }
    }
}
