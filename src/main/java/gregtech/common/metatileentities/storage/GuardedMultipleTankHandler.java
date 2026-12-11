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
    private long cachedGeneration = Long.MIN_VALUE;
    private List<ITankEntry> cachedTanks = Collections.emptyList();
    private IFluidTankProperties[] cachedProperties = EMPTY_PROPERTIES;

    GuardedMultipleTankHandler(@NotNull BooleanSupplier active,
                               @NotNull IntSupplier generationSupplier,
                               @NotNull Supplier<IMultipleTankHandler> delegateSupplier) {
        this.active = active;
        this.generationSupplier = generationSupplier;
        this.delegateSupplier = delegateSupplier;
    }

    private void clearCache() {
        this.cachedGeneration = Long.MIN_VALUE;
        this.cachedTanks = Collections.emptyList();
        this.cachedProperties = EMPTY_PROPERTIES;
    }

    private boolean checkActive() {
        if (!active.getAsBoolean()) {
            clearCache();
            return false;
        }
        if (cachedGeneration != Long.MIN_VALUE && generationSupplier.getAsInt() != cachedGeneration) {
            clearCache();
        }
        return true;
    }

    private boolean isGenerationActive(long expectedGeneration) {
        if (!active.getAsBoolean()) {
            clearCache();
            return false;
        }
        long generation = generationSupplier.getAsInt();
        if (generation != expectedGeneration) {
            if (cachedGeneration != Long.MIN_VALUE && cachedGeneration != generation) {
                clearCache();
            }
            return false;
        }
        return true;
    }

    @Nullable
    private ITankEntry resolveTank(int tankIndex, long expectedGeneration) {
        if (tankIndex < 0 || !isGenerationActive(expectedGeneration)) {
            return null;
        }
        List<ITankEntry> tanks = delegateSupplier.get().getFluidTanks();
        return tankIndex < tanks.size() ? tanks.get(tankIndex) : null;
    }

    @Nullable
    private IFluidTankProperties resolveProperty(int tankIndex, int propIndex, long expectedGeneration) {
        if (propIndex < 0) {
            return null;
        }
        if (tankIndex >= 0) {
            ITankEntry entry = resolveTank(tankIndex, expectedGeneration);
            if (entry == null) {
                return null;
            }
            IFluidTankProperties[] props = entry.getTankProperties();
            return props != null && propIndex < props.length ? props[propIndex] : null;
        }
        if (!isGenerationActive(expectedGeneration)) {
            return null;
        }
        IFluidTankProperties[] props = delegateSupplier.get().getTankProperties();
        return props != null && propIndex < props.length ? props[propIndex] : null;
    }

    private void refreshCacheIfNeeded() {
        long generation = generationSupplier.getAsInt();
        if (generation == cachedGeneration) return;
        clearCache();
        IMultipleTankHandler delegate = delegateSupplier.get();
        List<ITankEntry> delegateTanks = delegate.getFluidTanks();
        List<IFluidTankProperties> flattenedProps;
        if (delegateTanks.isEmpty()) {
            this.cachedTanks = Collections.emptyList();
            flattenedProps = Collections.emptyList();
        } else {
            List<ITankEntry> wrappedTanks = new ArrayList<>(delegateTanks.size());
            flattenedProps = new ArrayList<>(delegateTanks.size());
            for (int i = 0; i < delegateTanks.size(); i++) {
                IFluidTankProperties[] rawEntryProps = delegateTanks.get(i).getTankProperties();
                int propCount = rawEntryProps != null ? rawEntryProps.length : 0;
                IFluidTankProperties[] wrappedEntryProps = wrapProperties(this, i, propCount, generation);
                Collections.addAll(flattenedProps, wrappedEntryProps);
                wrappedTanks.add(new GuardedTankEntry(this, i, generation, wrappedEntryProps));
            }
            this.cachedTanks = Collections.unmodifiableList(wrappedTanks);
        }
        IFluidTankProperties[] delegateProps = delegate.getTankProperties();
        int delegatePropCount = delegateProps != null ? delegateProps.length : 0;
        if (flattenedProps.size() == delegatePropCount) {
            this.cachedProperties = flattenedProps.isEmpty() ?
                    EMPTY_PROPERTIES : flattenedProps.toArray(new IFluidTankProperties[0]);
        } else {
            this.cachedProperties = wrapProperties(this, -1, delegatePropCount, generation);
        }
        this.cachedGeneration = generation;
    }

    private static IFluidTankProperties[] wrapProperties(GuardedMultipleTankHandler parent,
                                                         int tankIndex,
                                                         int propertyCount,
                                                         long generation) {
        if (propertyCount <= 0) return EMPTY_PROPERTIES;
        IFluidTankProperties[] wrapped = new IFluidTankProperties[propertyCount];
        for (int i = 0; i < propertyCount; i++) {
            wrapped[i] = new GuardedTankProperty(parent, tankIndex, i, generation);
        }
        return wrapped;
    }

    @Override
    public @NotNull List<ITankEntry> getFluidTanks() {
        if (!active.getAsBoolean()) {
            clearCache();
            return Collections.emptyList();
        }
        refreshCacheIfNeeded();
        return cachedTanks;
    }

    @Override
    public int getTanks() {
        if (!active.getAsBoolean()) {
            clearCache();
            return 0;
        }
        refreshCacheIfNeeded();
        return cachedTanks.size();
    }

    @Override
    public @NotNull ITankEntry getTankAt(int index) {
        return getFluidTanks().get(index);
    }

    @Override
    public boolean allowSameFluidFill() {
        return checkActive() && delegateSupplier.get().allowSameFluidFill();
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        if (!active.getAsBoolean()) {
            clearCache();
            return EMPTY_PROPERTIES;
        }
        refreshCacheIfNeeded();
        return cachedProperties.length == 0 ? EMPTY_PROPERTIES : cachedProperties.clone();
    }

    @Override
    public int fill(FluidStack resource, boolean doFill) {
        return checkActive() ? delegateSupplier.get().fill(resource, doFill) : 0;
    }

    @Override
    public @Nullable FluidStack drain(FluidStack resource, boolean doDrain) {
        return checkActive() ? delegateSupplier.get().drain(resource, doDrain) : null;
    }

    @Override
    public @Nullable FluidStack drain(int maxDrain, boolean doDrain) {
        return checkActive() ? delegateSupplier.get().drain(maxDrain, doDrain) : null;
    }

    private static final class GuardedTankEntry implements ITankEntry {

        private final GuardedMultipleTankHandler parent;
        private final int tankIndex;
        private final long expectedGeneration;
        private final IFluidTankProperties[] properties;
        private final GuardedTankFilter guardedFilter;

        private GuardedTankEntry(GuardedMultipleTankHandler parent,
                                 int tankIndex,
                                 long expectedGeneration,
                                 IFluidTankProperties[] properties) {
            this.parent = parent;
            this.tankIndex = tankIndex;
            this.expectedGeneration = expectedGeneration;
            this.properties = properties;
            this.guardedFilter = new GuardedTankFilter(parent, tankIndex, expectedGeneration);
        }

        @Nullable
        private ITankEntry resolve() {
            return parent.resolveTank(tankIndex, expectedGeneration);
        }

        @Override public @NotNull IMultipleTankHandler getParent() { return parent; }
        @Override public @NotNull IFluidTank getDelegate() { return this; }
        @Override public @Nullable IFilter<FluidStack> getFilter() {
            ITankEntry entry = resolve();
            return entry != null && entry.getFilter() != null ? guardedFilter : null;
        }
        @Override public NBTTagCompound serializeNBT() {
            ITankEntry entry = resolve();
            return entry != null ? entry.serializeNBT() : new NBTTagCompound();
        }
        @Override public void deserializeNBT(NBTTagCompound nbt) {
            ITankEntry entry = resolve();
            if (entry != null) entry.deserializeNBT(nbt);
        }
        @Override public @Nullable FluidStack getFluid() {
            ITankEntry entry = resolve();
            return entry != null ? entry.getFluid() : null;
        }
        @Override public int getFluidAmount() {
            ITankEntry entry = resolve();
            return entry != null ? entry.getFluidAmount() : 0;
        }
        @Override public int getCapacity() {
            ITankEntry entry = resolve();
            return entry != null ? entry.getCapacity() : 0;
        }
        @Override public FluidTankInfo getInfo() {
            ITankEntry entry = resolve();
            return entry != null ? entry.getInfo() : EMPTY_INFO;
        }
        @Override public IFluidTankProperties[] getTankProperties() {
            return resolve() != null && properties.length > 0 ? properties.clone() : EMPTY_PROPERTIES;
        }
        @Override public int fill(FluidStack resource, boolean doFill) {
            ITankEntry entry = resolve();
            return entry != null ? entry.fill(resource, doFill) : 0;
        }
        @Override public @Nullable FluidStack drain(FluidStack resource, boolean doDrain) {
            ITankEntry entry = resolve();
            return entry != null ? entry.drain(resource, doDrain) : null;
        }
        @Override public @Nullable FluidStack drain(int maxDrain, boolean doDrain) {
            ITankEntry entry = resolve();
            return entry != null ? entry.drain(maxDrain, doDrain) : null;
        }
    }

    private static final class GuardedTankProperty implements IFluidTankProperties {

        private final GuardedMultipleTankHandler parent;
        private final int tankIndex;
        private final int propIndex;
        private final long expectedGeneration;

        private GuardedTankProperty(GuardedMultipleTankHandler parent,
                                    int tankIndex,
                                    int propIndex,
                                    long expectedGeneration) {
            this.parent = parent;
            this.tankIndex = tankIndex;
            this.propIndex = propIndex;
            this.expectedGeneration = expectedGeneration;
        }

        @Nullable
        private IFluidTankProperties resolve() {
            return parent.resolveProperty(tankIndex, propIndex, expectedGeneration);
        }

        @Override public @Nullable FluidStack getContents() {
            IFluidTankProperties prop = resolve();
            return prop != null ? prop.getContents() : null;
        }
        @Override public int getCapacity() {
            IFluidTankProperties prop = resolve();
            return prop != null ? prop.getCapacity() : 0;
        }
        @Override public boolean canFill() {
            IFluidTankProperties prop = resolve();
            return prop != null && prop.canFill();
        }
        @Override public boolean canDrain() {
            IFluidTankProperties prop = resolve();
            return prop != null && prop.canDrain();
        }
        @Override public boolean canFillFluidType(FluidStack fluidStack) {
            IFluidTankProperties prop = resolve();
            return prop != null && prop.canFillFluidType(fluidStack);
        }
        @Override public boolean canDrainFluidType(FluidStack fluidStack) {
            IFluidTankProperties prop = resolve();
            return prop != null && prop.canDrainFluidType(fluidStack);
        }
    }

    private static final class GuardedTankFilter implements IFilter<FluidStack> {

        private final GuardedMultipleTankHandler parent;
        private final int tankIndex;
        private final long expectedGeneration;

        private GuardedTankFilter(GuardedMultipleTankHandler parent,
                                  int tankIndex,
                                  long expectedGeneration) {
            this.parent = parent;
            this.tankIndex = tankIndex;
            this.expectedGeneration = expectedGeneration;
        }

        @Override
        public boolean test(@NotNull FluidStack fluid) {
            ITankEntry entry = parent.resolveTank(tankIndex, expectedGeneration);
            if (entry == null) {
                return false;
            }
            IFilter<FluidStack> filter = entry.getFilter();
            return filter == null || filter.test(fluid);
        }

        @Override
        public int getPriority() {
            ITankEntry entry = parent.resolveTank(tankIndex, expectedGeneration);
            IFilter<FluidStack> filter = entry != null ? entry.getFilter() : null;
            return filter != null ? filter.getPriority() : IFilter.noPriority();
        }
    }
}
