package gregtech.api.util;

import net.minecraftforge.fluids.capability.IFluidTankProperties;

import it.unimi.dsi.fastutil.Hash;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface IFluidTankPropertiesHashStrategy extends Hash.Strategy<IFluidTankProperties> {

    IFluidTankPropertiesHashStrategy INSTANCE = new IFluidTankPropertiesHashStrategy() {

        @Override
        public int hashCode(@Nullable IFluidTankProperties o) {
            if (o == null) return 0;
            int result = 17;
            result = 31 * result + FluidStackHashStrategy.comparingAll().hashCode(o.getContents());
            result = 31 * result + o.getCapacity();
            result = 31 * result + (o.canFill() ? 1 : 0);
            result = 31 * result + (o.canDrain() ? 1 : 0);
            return result;
        }

        @Override
        public boolean equals(@Nullable IFluidTankProperties a, @Nullable IFluidTankProperties b) {
            if (a == b) return true;
            if (a == null || b == null) return false;
            return a.getCapacity() == b.getCapacity() && a.canFill() == b.canFill() &&
                    a.canDrain() == b.canDrain() &&
                    FluidStackHashStrategy.comparingAll().equals(a.getContents(), b.getContents());
        }
    };

    @NotNull
    static IFluidTankPropertiesHashStrategy create() {
        return INSTANCE;
    }
}
