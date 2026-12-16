package gregtech.api.util.virtualregistry.entries;

import gregtech.api.util.FluidStackHashStrategy;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEntry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.Nullable;

public class VirtualTank extends VirtualEntry implements IFluidTank, IFluidHandler {

    protected static final String CAPACITY_KEY = "capacity";
    protected static final String FLUID_KEY = "fluid";
    public static final int DEFAULT_CAPACITY = 64000; // 64B
    private static final FluidTankInfo EMPTY_INFO = new FluidTankInfo(null, 0);
    private static final IFluidTankProperties[] EMPTY_PROPS = new IFluidTankProperties[0];

    @Nullable
    private FluidStack fluidStack = null;
    private int capacity;
    private final IFluidTankProperties[] props = new IFluidTankProperties[] {
            createProperty(this)
    };

    public VirtualTank(int capacity) {
        this.capacity = Math.max(0, capacity);
    }

    public VirtualTank() {
        this(DEFAULT_CAPACITY);
    }

    @Override
    public EntryTypes<VirtualTank> getType() {
        return EntryTypes.ENDER_FLUID;
    }

    @Override
    public @Nullable FluidStack getFluid() {
        return isInvalidated() ? null : this.fluidStack;
    }

    public void setFluid(@Nullable FluidStack fluid) {
        if (isInvalidated()) return;
        FluidStack normalized = (fluid != null && fluid.amount > 0) ? fluid : null;
        if (!FluidStackHashStrategy.comparingAll().equals(this.fluidStack, normalized)) {
            this.fluidStack = normalized;
            notifyContentChanged();
        }
    }

    @Override
    public int getFluidAmount() {
        if (isInvalidated() || this.fluidStack == null) return 0;
        return this.fluidStack.amount;
    }

    @Override
    public int getCapacity() {
        return isInvalidated() ? 0 : this.capacity;
    }

    @Override
    public boolean isEmpty() {
        return getFluidAmount() <= 0;
    }

    @Override
    public FluidTankInfo getInfo() {
        return isInvalidated() ? EMPTY_INFO : new FluidTankInfo(this);
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        return isInvalidated() ? EMPTY_PROPS : this.props;
    }

    /**
     * Compares type, color, and current fluid contents. Because {@code fluidStack} is mutable,
     * {@link VirtualTank} instances should not be used as {@code HashMap}/{@code HashSet} keys while mutating fluid contents.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        VirtualTank other = (VirtualTank) o;
        if (!super.equals(o)) return false;
        return FluidStackHashStrategy.comparingAll().equals(this.fluidStack, other.fluidStack);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + FluidStackHashStrategy.comparingAll().hashCode(this.fluidStack);
    }

    @Override
    public NBTTagCompound serializeNBT() {
        var tag = super.serializeNBT();
        tag.setInteger(CAPACITY_KEY, this.capacity);

        if (this.fluidStack != null)
            tag.setTag(FLUID_KEY, this.fluidStack.writeToNBT(new NBTTagCompound()));

        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        if (isInvalidated()) return;
        super.deserializeNBT(nbt);
        this.capacity = Math.max(0, nbt.getInteger(CAPACITY_KEY));

        if (nbt.hasKey(FLUID_KEY)) {
            FluidStack loaded = FluidStack.loadFluidStackFromNBT(nbt.getCompoundTag(FLUID_KEY));
            this.fluidStack = (loaded != null && loaded.amount > 0) ? loaded : null;
        } else {
            this.fluidStack = null;
        }
    }

    @Override
    public int fill(FluidStack fluidStack, boolean doFill) {
        if (isInvalidated() || fluidStack == null || fluidStack.amount <= 0 ||
                (this.fluidStack != null && !fluidStack.isFluidEqual(this.fluidStack))) {
            return 0;
        }

        int fillAmt = Math.min(fluidStack.amount, getCapacity() - this.getFluidAmount());
        if (fillAmt <= 0) {
            return 0;
        }

        if (doFill) {
            if (this.fluidStack == null) {
                this.fluidStack = new FluidStack(fluidStack, fillAmt);
            } else {
                this.fluidStack.amount += fillAmt;
            }
            notifyContentChanged();
        }
        return fillAmt;
    }

    @Nullable
    @Override
    public FluidStack drain(FluidStack resource, boolean doDrain) {
        if (isInvalidated()) return null;
        return resource == null || !resource.isFluidEqual(this.fluidStack) ? null : drain(resource.amount, doDrain);
    }

    @Nullable
    @Override
    public FluidStack drain(int amount, boolean doDrain) {
        if (isInvalidated() || this.fluidStack == null || amount <= 0) {
            return null;
        }

        int drainAmt = Math.min(this.getFluidAmount(), amount);
        if (drainAmt <= 0) {
            return null;
        }
        FluidStack drainedFluid = new FluidStack(this.fluidStack, drainAmt);
        if (doDrain) {
            this.fluidStack.amount -= drainAmt;
            if (this.fluidStack.amount <= 0) {
                this.fluidStack = null;
            }
            notifyContentChanged();
        }
        return drainedFluid;
    }

    private static IFluidTankProperties createProperty(VirtualTank tank) {
        return new IFluidTankProperties() {

            @Nullable
            @Override
            public FluidStack getContents() {
                FluidStack contents = tank.getFluid();
                return contents == null ? null : contents.copy();
            }

            @Override
            public int getCapacity() {
                return tank.getCapacity();
            }

            @Override
            public boolean canFill() {
                return !tank.isInvalidated() && tank.getCapacity() > 0;
            }

            @Override
            public boolean canDrain() {
                return !tank.isInvalidated() && tank.getCapacity() > 0;
            }

            @Override
            public boolean canFillFluidType(FluidStack fluidStack) {
                return canFill();
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluidStack) {
                return canDrain();
            }
        };
    }
}
