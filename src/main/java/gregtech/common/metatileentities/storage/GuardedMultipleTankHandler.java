package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IFilter;
import gregtech.api.capability.IMultipleTankHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

final class GuardedMultipleTankHandler implements IMultipleTankHandler {

    private static final IFluidTankProperties[] EMPTY_PROPERTIES = new IFluidTankProperties[0];
    private static final FluidTankInfo EMPTY_INFO = new FluidTankInfo(null, 0);

    private final BooleanSupplier active;
    private final IntSupplier generationSupplier;
    private final Supplier<IMultipleTankHandler> delegateSupplier;
    private int cachedGeneration = Integer.MIN_VALUE;
    private List<ITankEntry> cachedTanks = Collections.emptyList();
    private IFluidTankProperties[] cachedProperties = EMPTY_PROPERTIES;

    GuardedMultipleTankHandler(@NotNull BooleanSupplier active,
                               @NotNull IntSupplier generationSupplier,
                               @NotNull Supplier<IMultipleTankHandler> delegateSupplier) {
        this.active = active;
        this.generationSupplier = generationSupplier;
        this.delegateSupplier = delegateSupplier;
    }

    private boolean isGenerationActive(int expectedGeneration) {
        return active.getAsBoolean() && generationSupplier.getAsInt() == expectedGeneration;
    }

    private void refreshCacheIfNeeded() {
        int generation = generationSupplier.getAsInt();
        if (generation == cachedGeneration) return;
        IMultipleTankHandler delegate = delegateSupplier.get();
        List<ITankEntry> delegateTanks = delegate.getFluidTanks();
        List<ITankEntry> wrappedTanks = new ArrayList<>(delegateTanks.size());
        for (ITankEntry entry : delegateTanks) {
            wrappedTanks.add(new GuardedTankEntry(this, entry, generation));
        }
        this.cachedTanks = Collections.unmodifiableList(wrappedTanks);
        this.cachedProperties = wrapProperties(this, delegate.getTankProperties(), generation);
        this.cachedGeneration = generation;
    }

    private static IFluidTankProperties[] wrapProperties(GuardedMultipleTankHandler parent,
                                                         IFluidTankProperties[] properties,
                                                         int generation) {
        if (properties.length == 0) return EMPTY_PROPERTIES;
        IFluidTankProperties[] wrapped = new IFluidTankProperties[properties.length];
        for (int i = 0; i < properties.length; i++) {
            wrapped[i] = new GuardedTankProperty(parent, properties[i], generation);
        }
        return wrapped;
    }

    @Override
    public @NotNull List<ITankEntry> getFluidTanks() {
        if (!active.getAsBoolean()) return Collections.emptyList();
        refreshCacheIfNeeded();
        return cachedTanks;
    }

    @Override
    public int getTanks() {
        if (!active.getAsBoolean()) return 0;
        refreshCacheIfNeeded();
        return cachedTanks.size();
    }

    @Override
    public @NotNull ITankEntry getTankAt(int index) {
        return getFluidTanks().get(index);
    }

    @Override
    public boolean allowSameFluidFill() {
        return active.getAsBoolean() && delegateSupplier.get().allowSameFluidFill();
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        if (!active.getAsBoolean()) return EMPTY_PROPERTIES;
        refreshCacheIfNeeded();
        return cachedProperties.length == 0 ? EMPTY_PROPERTIES : cachedProperties.clone();
    }

    @Override
    public int fill(FluidStack resource, boolean doFill) {
        return active.getAsBoolean() ? delegateSupplier.get().fill(resource, doFill) : 0;
    }

    @Override
    public @Nullable FluidStack drain(FluidStack resource, boolean doDrain) {
        return active.getAsBoolean() ? delegateSupplier.get().drain(resource, doDrain) : null;
    }

    @Override
    public @Nullable FluidStack drain(int maxDrain, boolean doDrain) {
        return active.getAsBoolean() ? delegateSupplier.get().drain(maxDrain, doDrain) : null;
    }

    private static final class GuardedTankEntry implements ITankEntry {

        private final GuardedMultipleTankHandler parent;
        private final ITankEntry delegate;
        private final int expectedGeneration;
        private final IFluidTankProperties[] properties;

        private GuardedTankEntry(GuardedMultipleTankHandler parent, ITankEntry delegate, int expectedGeneration) {
            this.parent = parent;
            this.delegate = delegate;
            this.expectedGeneration = expectedGeneration;
            this.properties = wrapProperties(parent, delegate.getTankProperties(), expectedGeneration);
        }

        private boolean isActive() {
            return parent.isGenerationActive(expectedGeneration);
        }

        @Override public @NotNull IMultipleTankHandler getParent() { return parent; }
        @Override public @NotNull IFluidTank getDelegate() { return this; }
        @Override public IFilter<FluidStack> getFilter() { return isActive() ? delegate.getFilter() : null; }
        @Override public NBTTagCompound serializeNBT() { return isActive() ? delegate.serializeNBT() : new NBTTagCompound(); }
        @Override public void deserializeNBT(NBTTagCompound nbt) { if (isActive()) delegate.deserializeNBT(nbt); }
        @Override public @Nullable FluidStack getFluid() { return isActive() ? delegate.getFluid() : null; }
        @Override public int getFluidAmount() { return isActive() ? delegate.getFluidAmount() : 0; }
        @Override public int getCapacity() { return isActive() ? delegate.getCapacity() : 0; }
        @Override public FluidTankInfo getInfo() { return isActive() ? delegate.getInfo() : EMPTY_INFO; }
        @Override public IFluidTankProperties[] getTankProperties() { return isActive() ? properties.clone() : EMPTY_PROPERTIES; }
        @Override public int fill(FluidStack resource, boolean doFill) { return isActive() ? delegate.fill(resource, doFill) : 0; }
        @Override public @Nullable FluidStack drain(FluidStack resource, boolean doDrain) { return isActive() ? delegate.drain(resource, doDrain) : null; }
        @Override public @Nullable FluidStack drain(int maxDrain, boolean doDrain) { return isActive() ? delegate.drain(maxDrain, doDrain) : null; }
    }

    private static final class GuardedTankProperty implements IFluidTankProperties {

        private final GuardedMultipleTankHandler parent;
        private final IFluidTankProperties delegate;
        private final int expectedGeneration;

        private GuardedTankProperty(GuardedMultipleTankHandler parent, IFluidTankProperties delegate, int expectedGeneration) {
            this.parent = parent;
            this.delegate = delegate;
            this.expectedGeneration = expectedGeneration;
        }

        private boolean isActive() {
            return parent.isGenerationActive(expectedGeneration);
        }

        @Override public @Nullable FluidStack getContents() { return isActive() ? delegate.getContents() : null; }
        @Override public int getCapacity() { return isActive() ? delegate.getCapacity() : 0; }
        @Override public boolean canFill() { return isActive() && delegate.canFill(); }
        @Override public boolean canDrain() { return isActive() && delegate.canDrain(); }
        @Override public boolean canFillFluidType(FluidStack fluidStack) { return isActive() && delegate.canFillFluidType(fluidStack); }
        @Override public boolean canDrainFluidType(FluidStack fluidStack) { return isActive() && delegate.canDrainFluidType(fluidStack); }
    }
}
