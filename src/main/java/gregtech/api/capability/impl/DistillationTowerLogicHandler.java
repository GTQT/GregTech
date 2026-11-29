package gregtech.api.capability.impl;

import gregtech.api.capability.IDistillationTower;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.util.GTLog;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Allows hatchscan behavior to be used on fluid outputs. Not a child of {@link AbstractRecipeLogic}
 * for compatibility with other children.
 */
public class DistillationTowerLogicHandler {

    protected final IDistillationTower tower;

    private int layerCount;
    private List<IFluidHandler> orderedFluidOutputs = Collections.emptyList();
    private IMultipleTankHandler fluidTanks;

    public DistillationTowerLogicHandler(IDistillationTower tower) {
        this.tower = tower;
    }

    /**
     * Applies fluids to outputs on a sorted one fluid -> one hatch basis
     * 
     * @param fluids the fluids to output. Will be automatically trimmed if there are not enough output hatches.
     * @param doFill whether the application should be simulated or not.
     * @return whether the fluids were successfully applied to the outputs or not.
     */
    public boolean applyFluidToOutputs(List<FluidStack> fluids, boolean doFill) {
        List<IFluidHandler> ordered = this.getOrderedFluidOutputs();
        if (ordered == null) {
            return fluids.isEmpty();
        }
        for (int i = ordered.size(); i < fluids.size(); i++) {
            FluidStack extra = fluids.get(i);
            if (extra != null && extra.amount > 0) {
                return false;
            }
        }
        boolean valid = true;
        for (int i = 0; i < Math.min(fluids.size(), ordered.size()); i++) {
            FluidStack fluid = fluids.get(i);
            if (fluid == null || fluid.amount <= 0) continue;
            IFluidHandler handler = ordered.get(i);
            int accepted = handler.fill(fluid, doFill);
            if (accepted != fluid.amount) valid = false;
            if (!doFill && !valid) break;
        }
        return valid;
    }

    /**
     * Simulates how many parallel operations of {@code fluids} can fit into their respective ordered layers.
     */
    public int limitFluidOutputParallel(@NotNull List<FluidStack> fluids, int maxParallel) {
        if (maxParallel <= 0) return 0;
        if (fluids.isEmpty()) return maxParallel;
        List<IFluidHandler> ordered = this.getOrderedFluidOutputs();
        if (ordered == null) return 0;

        for (int i = ordered.size(); i < fluids.size(); i++) {
            FluidStack extra = fluids.get(i);
            if (extra != null && extra.amount > 0) {
                return 0;
            }
        }

        int limit = maxParallel;
        for (int i = 0; i < Math.min(fluids.size(), ordered.size()); i++) {
            FluidStack fluid = fluids.get(i);
            if (fluid == null || fluid.amount <= 0) continue;
            int requested = limit > Integer.MAX_VALUE / fluid.amount ? Integer.MAX_VALUE : fluid.amount * limit;
            FluidStack probe = fluid.copy();
            probe.amount = requested;
            int accepted = ordered.get(i).fill(probe, false);
            int layerLimit = accepted / fluid.amount;
            if (layerLimit < limit) {
                limit = layerLimit;
                if (limit == 0) return 0;
            }
        }
        return limit;
    }

    /**
     * Called on structure formation to determine the number of layers from
     * the body piece repeat count (new StructureDefinition system).
     *
     * @param bodyRepeatCount the number of times the body piece repeats
     */
    public void determineLayerCountFromReps(int bodyRepeatCount) {
        this.setLayerCount(bodyRepeatCount + 1);
    }

    /**
     * Called on structure formation to determine the ordered list of fluid handlers in the distillation tower. <br>
     * <br>
     * Needs to be overriden for multiblocks that have different assemblies than the standard distillation tower.
     */
    public void determineOrderedFluidOutputs() {
        // noinspection SimplifyStreamApiCallChains
        List<MetaTileEntityMultiblockPart> fluidExportParts = tower.getMultiblockParts().stream()
                .filter(iMultiblockPart -> iMultiblockPart instanceof IMultiblockAbilityPart<?>abilityPart &&
                        abilityPart.getAbilities().contains(MultiblockAbility.EXPORT_FLUIDS) &&
                        abilityPart instanceof MetaTileEntityMultiblockPart)
                .map(iMultiblockPart -> (MetaTileEntityMultiblockPart) iMultiblockPart)
                .collect(Collectors.toList());
        // the fluidExportParts should come sorted in smallest Y first, largest Y last.
        List<IFluidHandler> orderedHandlerList = new ObjectArrayList<>();
        List<IFluidTank> tankList = new ObjectArrayList<>();
        int firstY = tower.getPos().getY() + 1;
        int exportIndex = 0;
        for (int y = firstY; y < firstY + this.getLayerCount(); y++) {
            if (fluidExportParts.size() <= exportIndex) {
                orderedHandlerList.add(FakeTank.INSTANCE);
                tankList.add(FakeTank.INSTANCE);
                continue;
            }
            MetaTileEntityMultiblockPart part = fluidExportParts.get(exportIndex);
            if (part.getPos().getY() == y) {
                AbilityInstances hatchTanks = new AbilityInstances(MultiblockAbility.EXPORT_FLUIDS);
                // noinspection unchecked
                ((IMultiblockAbilityPart<IFluidTank>) part)
                        .registerAbilities(hatchTanks);
                orderedHandlerList.add(new FluidTankList(false, hatchTanks.cast()));
                tankList.addAll(hatchTanks.cast());
                exportIndex++;
            } else if (part.getPos().getY() > y) {
                orderedHandlerList.add(FakeTank.INSTANCE);
                tankList.add(FakeTank.INSTANCE);
            } else {
                GTLog.logger.error(
                        "The Distillation Tower at {} had a fluid export hatch with an unexpected Y position.",
                        tower.getPos());
                tower.invalidateStructure();
                this.setOrderedFluidOutputs(new ObjectArrayList<>());
                this.setFluidTanks(new FluidTankList(false));
                return;
            }
        }
        this.setOrderedFluidOutputs(orderedHandlerList);
        this.setFluidTanks(new FluidTankList(tower.allowSameFluidFillForOutputs(), tankList));
    }

    /**
     * Should be called on structure invalidation.
     */
    public void invalidate() {
        this.setLayerCount(0);
        this.setOrderedFluidOutputs(Collections.emptyList());
        this.setFluidTanks(null);
    }

    protected void setLayerCount(int layerCount) {
        this.layerCount = layerCount;
    }

    public int getLayerCount() {
        return layerCount;
    }

    protected void setOrderedFluidOutputs(List<IFluidHandler> orderedFluidOutputs) {
        this.orderedFluidOutputs = orderedFluidOutputs;
    }

    public List<IFluidHandler> getOrderedFluidOutputs() {
        return orderedFluidOutputs;
    }

    protected void setFluidTanks(IMultipleTankHandler fluidTanks) {
        this.fluidTanks = fluidTanks;
    }

    public IMultipleTankHandler getFluidTanks() {
        return fluidTanks;
    }

    // an endless void devouring any fluid sent to it
    protected static class FakeTank implements IFluidHandler, IFluidTank {

        protected static final FakeTank INSTANCE = new FakeTank();
        public static final FluidTankInfo FAKE_TANK_INFO = new FluidTankInfo(null, Integer.MAX_VALUE);
        public static final IFluidTankProperties FAKE_TANK_PROPERTIES = new FluidTankProperties(null, Integer.MAX_VALUE,
                true, false);
        public static final IFluidTankProperties[] FAKE_TANK_PROPERTIES_ARRAY = new IFluidTankProperties[] {
                FAKE_TANK_PROPERTIES };

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return FAKE_TANK_PROPERTIES_ARRAY;
        }

        @Override
        public FluidStack getFluid() {
            return null;
        }

        @Override
        public int getFluidAmount() {
            return 0;
        }

        @Override
        public int getCapacity() {
            return Integer.MAX_VALUE;
        }

        @Override
        public FluidTankInfo getInfo() {
            return FAKE_TANK_INFO;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return resource.amount;
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return null;
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return null;
        }
    }
}
