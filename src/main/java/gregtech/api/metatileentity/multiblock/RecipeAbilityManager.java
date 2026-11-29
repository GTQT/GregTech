package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IPatternBufferIsolatedHandler;
import gregtech.api.capability.impl.EnergyContainerList;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.interfaces.IRefreshBeforeConsumption;

import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.google.common.collect.Lists;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages recipe-related MultiblockAbility instances (inventories, fluid tanks, energy).
 * Can be composed into any MultiblockWithDisplayBase subclass to provide standard
 * recipe ability initialization and reset logic.
 *
 * <p>This class extracts the ability management pattern from {@link RecipeMapMultiblockController}
 * into a reusable component, enabling composition-based recipe support for classes
 *
 * @see RecipeMapMultiblockController
 * @see gregtech.api.capability.IRecipeMapHolder
 */
public class RecipeAbilityManager {

    private final MultiblockControllerBase controller;

    private IItemHandlerModifiable inputInventory;
    private IItemHandlerModifiable outputInventory;
    private IMultipleTankHandler inputFluidInventory;
    private IMultipleTankHandler combinedInputFluidInventory;
    private IMultipleTankHandler outputFluidInventory;
    private IEnergyContainer energyContainer;
    private List<IRefreshBeforeConsumption> refreshBeforeConsumptions;

    public RecipeAbilityManager(@NotNull MultiblockControllerBase controller) {
        this.controller = controller;
        this.refreshBeforeConsumptions = new ArrayList<>();
        reset();
    }

    // region Initialization

    /**
     * Initializes all recipe-related abilities from the controller's multiblock parts.
     * Merges non-isolated DualHandler fluid tanks once at formation time so recipe ticks
     * never rebuild {@link FluidTankList} wrappers per tick.
     *
     * @param allowSameFluidFill whether to allow same fluid fill for fluid tank lists
     */
    public void initialize(boolean allowSameFluidFill) {
        List<IItemHandlerModifiable> importItems = controller.getAbilities(MultiblockAbility.IMPORT_ITEMS);
        List<IFluidTank> importFluids = controller.getAbilities(MultiblockAbility.IMPORT_FLUIDS);
        List<IItemHandlerModifiable> exportItems = controller.getAbilities(MultiblockAbility.EXPORT_ITEMS);
        List<IFluidTank> exportFluids = controller.getAbilities(MultiblockAbility.EXPORT_FLUIDS);

        this.inputInventory = new ItemHandlerList(importItems);
        this.inputFluidInventory = new FluidTankList(allowSameFluidFill, importFluids);
        this.combinedInputFluidInventory = mergeDualFluidTanks(
                this.inputFluidInventory, importItems, allowSameFluidFill, true);

        this.outputInventory = new ItemHandlerList(exportItems);
        IMultipleTankHandler baseOutputFluids = new FluidTankList(allowSameFluidFill, exportFluids);
        this.outputFluidInventory = mergeDualFluidTanks(
                baseOutputFluids, exportItems, allowSameFluidFill, false);

        List<IEnergyContainer> inputEnergy = new ArrayList<>(
                controller.getAbilities(MultiblockAbility.INPUT_ENERGY));
        inputEnergy.addAll(controller.getAbilities(MultiblockAbility.SUBSTATION_INPUT_ENERGY));
        inputEnergy.addAll(controller.getAbilities(MultiblockAbility.INPUT_LASER));
        this.energyContainer = new EnergyContainerList(inputEnergy);

        this.refreshBeforeConsumptions.clear();
        for (IMultiblockPart part : controller.getMultiblockParts()) {
            if (part instanceof IRefreshBeforeConsumption refresh) {
                refreshBeforeConsumptions.add(refresh);
            }
        }
    }

    @NotNull
    public static IMultipleTankHandler mergeDualFluidTanks(@NotNull IMultipleTankHandler baseFluids,
                                                           @NotNull List<IItemHandlerModifiable> itemHandlers,
                                                           boolean allowSameFluidFill,
                                                           boolean skipIsolatedBuffers) {
        List<IFluidTank> merged = null;
        for (IItemHandlerModifiable bus : itemHandlers) {
            if (skipIsolatedBuffers && bus instanceof IPatternBufferIsolatedHandler) continue;
            if (bus instanceof IMultipleTankHandler dualHandler) {
                if (merged == null) {
                    merged = new ArrayList<>(baseFluids.getFluidTanks());
                }
                merged.addAll(dualHandler.getFluidTanks());
            }
        }
        return merged == null ? baseFluids : new FluidTankList(allowSameFluidFill, merged);
    }

    /**
     * Resets all abilities to empty/default state.
     * Called during construction and when the multiblock structure is invalidated.
     */
    public void reset() {
        this.inputInventory = new GTItemStackHandler(controller, 0);
        this.inputFluidInventory = new FluidTankList(true);
        this.combinedInputFluidInventory = this.inputFluidInventory;
        this.outputInventory = new GTItemStackHandler(controller, 0);
        this.outputFluidInventory = new FluidTankList(true);
        this.energyContainer = new EnergyContainerList(Lists.newArrayList());
        if (this.refreshBeforeConsumptions == null) {
            this.refreshBeforeConsumptions = new ArrayList<>();
        } else {
            this.refreshBeforeConsumptions.clear();
        }
    }

    // endregion

    // region Getters

    @NotNull
    public IItemHandlerModifiable getInputInventory() {
        return inputInventory;
    }

    @NotNull
    public IItemHandlerModifiable getOutputInventory() {
        return outputInventory;
    }

    @NotNull
    public IMultipleTankHandler getInputFluidInventory() {
        return inputFluidInventory;
    }

    @NotNull
    public IMultipleTankHandler getCombinedInputFluidInventory() {
        return combinedInputFluidInventory;
    }

    @NotNull
    public IMultipleTankHandler getOutputFluidInventory() {
        return outputFluidInventory;
    }

    @NotNull
    public IEnergyContainer getEnergyContainer() {
        return energyContainer;
    }

    @NotNull
    public List<IRefreshBeforeConsumption> getRefreshBeforeConsumptions() {
        return refreshBeforeConsumptions;
    }

    // endregion

    // region Setters (for subclass customization)

    public void setInputInventory(@NotNull IItemHandlerModifiable inputInventory) {
        this.inputInventory = inputInventory;
    }

    public void setOutputInventory(@NotNull IItemHandlerModifiable outputInventory) {
        this.outputInventory = outputInventory;
    }

    public void setInputFluidInventory(@NotNull IMultipleTankHandler inputFluidInventory) {
        this.inputFluidInventory = inputFluidInventory;
        this.combinedInputFluidInventory = inputFluidInventory;
    }

    public void setOutputFluidInventory(@NotNull IMultipleTankHandler outputFluidInventory) {
        this.outputFluidInventory = outputFluidInventory;
    }

    public void setEnergyContainer(@NotNull IEnergyContainer energyContainer) {
        this.energyContainer = energyContainer;
    }

    // endregion

    // region Refresh

    /**
     * Invokes all registered {@link IRefreshBeforeConsumption} callbacks.
     */
    public void refreshAllBeforeConsumption() {
        for (IRefreshBeforeConsumption refresh : refreshBeforeConsumptions) {
            refresh.refreshBeforeConsumption();
        }
    }

    // endregion
}
