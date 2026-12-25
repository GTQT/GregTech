package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.NoEnergyMultiblockController;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorage;

import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NoEnergyMultiblockRecipeLogic extends MultiblockRecipeLogic {

    static final long VIRTUAL_POWER_BUDGET = Integer.MAX_VALUE;

    public NoEnergyMultiblockRecipeLogic(NoEnergyMultiblockController tileEntity) {
        super(tileEntity);
    }

    @Override
    protected long getEnergyInputPerSecond() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected long getEnergyStored() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected long getEnergyCapacity() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected long getMaxParallelVoltage() {
        return VIRTUAL_POWER_BUDGET;
    }

    @Override
    protected long getTotalPowerBudget() {
        return VIRTUAL_POWER_BUDGET;
    }

    // The scheduler shares a virtual budget across slots, but each recipe still has a voltage limit.
    static long recipeVoltageLimit(long remainingPower, long machineVoltage) {
        return Math.min(remainingPower, machineVoltage);
    }

    @Override
    @Nullable
    protected Recipe findRecipe(@Nullable RecipeMap<?> recipeMap, long maxVoltage,
                                IItemHandlerModifiable inputs, IMultipleTankHandler fluidInputs) {
        return super.findRecipe(recipeMap, recipeVoltageLimit(maxVoltage, getMaxVoltage()), inputs, fluidInputs);
    }

    @Override
    protected boolean checkRecipe(@NotNull Recipe recipe, @NotNull IItemHandlerModifiable importInventory,
                                  @NotNull IMultipleTankHandler importFluids) {
        // Combined inputs and cached recipes bypass the distinct-bus lookup above.
        return recipe.getEUt() <= getMaxVoltage() && super.checkRecipe(recipe, importInventory, importFluids);
    }

    @Override
    protected boolean drawEnergy(long recipeEUt, boolean simulate) {
        return true; // spoof energy being drawn
    }

    @Override
    public long getMaxVoltage() {
        return GTValues.V[GTValues.ULV];
    }

    protected void runOverclockingLogic(OCParams ocParams, OCResult ocResult, RecipePropertyStorage propertyStorage,
                                        long maxVoltage) {
        ocParams.setEut(1L);
        super.runOverclockingLogic(ocParams, ocResult, propertyStorage, maxVoltage);
    }

    @Override
    public boolean supportsSubTickOverclocking() {
        return false;
    }

    @Override
    public long getMaximumOverclockVoltage() {
        return GTValues.V[GTValues.LV];
    }

    @Override
    public long getInfoProviderEUt() {
        return 0;
    }
}
