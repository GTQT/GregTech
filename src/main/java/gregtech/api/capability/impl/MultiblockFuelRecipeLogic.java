package gregtech.api.capability.impl;

import gregtech.api.capability.IRotorHolder;
import gregtech.api.metatileentity.multiblock.FuelMultiblockController;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.util.Tuple;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MultiblockFuelRecipeLogic extends MultiblockRecipeLogic {

    private static final int CROSS_RECIPE_PROGRESS_SENTINEL = Integer.MAX_VALUE;

    protected long totalContinuousRunningTime;
    public FuelMultiblockController metaTileEntity;
    private int previousDuration = 0;
    @NotNull
    private final ParallelLogicType parallelLogicType;

    public MultiblockFuelRecipeLogic(FuelMultiblockController tileEntity) {
        this(tileEntity, ParallelLogicType.MULTIPLY);
    }

    public MultiblockFuelRecipeLogic(FuelMultiblockController tileEntity, ParallelLogicType type) {
        super(tileEntity);
        this.metaTileEntity = tileEntity;
        this.parallelLogicType = type == ParallelLogicType.CROSS_RECIPE ? ParallelLogicType.MULTIPLY : type;
    }

    @Override
    protected void performMufflerOperations() {

        // output muffler items
        if (metaTileEntity.hasMufflerMechanics()) {
            metaTileEntity.outputRecoveryItems(Math.max(parallelRecipesPerformed, 1));
            metaTileEntity.outputRecoveryFluid(progressTime);
        }

    }

    @Override
    protected void modifyOverclockPre(@NotNull OCParams ocParams, @NotNull RecipePropertyStorage storage) {
        // apply maintenance bonuses
        Tuple<Integer, Double> maintenanceValues = getMaintenanceValues();

        // duration bonus
        if (maintenanceValues.getSecond() != 1.0) {
            ocParams.setDuration((int) Math.round(ocParams.duration() / maintenanceValues.getSecond()));
        }
    }

    @Override
    protected void modifyOverclockPost(@NotNull OCResult ocResult, @NotNull RecipePropertyStorage storage) {
        // apply maintenance penalties
        Tuple<Integer, Double> maintenanceValues = getMaintenanceValues();

        // duration penalty
        if (maintenanceValues.getFirst() > 0) {
            ocResult.setDuration((int) (ocResult.duration() * (1 - 0.1 * maintenanceValues.getFirst())));
        }
    }

    @Override
    protected boolean hasEnoughPower(long eut, int duration) {
        // generators always have enough power to run recipes
        return true;
    }

    @Override
    public void update() {
        if (!usesParallelScheduler() && maxProgressTime == CROSS_RECIPE_PROGRESS_SENTINEL) {
            invalidate();
        }

        super.update();
        if (workingEnabled && isActive && progressTime > 0) {
            totalContinuousRunningTime++;
        } else {
            totalContinuousRunningTime = 0;
        }
    }

    /**
     * Generators never parallelize through the scheduler. Their parallel limit reports
     * {@link Integer#MAX_VALUE} to mean "only limited by voltage", which the scheduler would otherwise read
     * as an unbounded parallel budget.
     */
    @Override
    public boolean usesParallelScheduler() {
        return false;
    }

    @Override
    public int getParallelLimit() {
        // parallel is limited by voltage
        return Integer.MAX_VALUE;
    }

    @Override
    protected long getMaxParallelVoltage() {
        return getMaxVoltage();
    }

    /**
     * Boost the energy production. Should not change the state of the workable logic. Only read current values.
     *
     * @param production the energy amount to boost
     * @return the boosted energy amount
     */
    protected long boostProduction(long production) {
        return production;
    }

    @Override
    protected void setupRecipe(@NotNull Recipe recipe) {
        super.setupRecipe(recipe);
        this.recipeEUt = boostProduction(this.recipeEUt);
    }

    @Override
    public boolean consumesEnergy() {
        return false;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        totalContinuousRunningTime = 0;
        previousDuration = 0;
    }

    public String getRecipeFluidInputInfo() {
        List<IRotorHolder> abilities = metaTileEntity.getAbilities(MultiblockAbility.ROTOR_HOLDER);
        IRotorHolder rotorHolder = abilities.size() > 0 ? abilities.get(0) : null;

        Recipe recipe = getFuelDisplayRecipe();
        if (recipe == null || recipe.getFluidInputs().isEmpty()) return null;
        previousDuration = recipe.getDuration();
        FluidStack requiredFluidInput = recipe.getFluidInputs().get(0).getInputFluidStack();

        long recipeEUt = recipe.getEUt();
        if (recipeEUt == 0L) return null;
        long absEut = recipeEUt == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(recipeEUt);
        int ocAmount = GTUtility.safeCastLongToInt(getMaxVoltage() / absEut);
        int efficiency = 100;
        if (rotorHolder != null) {
            if (!rotorHolder.hasRotor()) {
                return null;
            }
            efficiency = rotorHolder.getTotalEfficiency();
            if (efficiency <= 0) {
                return null;
            }
        }
        int neededAmount = SpecializedRecipeLogicMath.computeFuelFluidRate(
                requiredFluidInput.amount, ocAmount, absEut, efficiency);
        return TextFormatting.RED + TextFormattingUtil.formatNumbers(neededAmount) + "L";
    }

    @Nullable
    protected Recipe getFuelDisplayRecipe() {
        return previousRecipe != null ? previousRecipe : showRecipes;
    }

    @Nullable
    public FluidStack getCachedInputFluidStack() {
        Recipe recipe = getFuelDisplayRecipe();
        if (recipe == null || recipe.getFluidInputs().isEmpty()) {
            return null;
        }
        FluidStack fuelStack = recipe.getFluidInputs().get(0).getInputFluidStack();
        return getInputTank().drain(new FluidStack(fuelStack.getFluid(), Integer.MAX_VALUE), false);
    }

    @Override
    public int getPreviousRecipeDuration() {
        return previousDuration;
    }

    public FluidStack getInputFluidStack() {
        FluidStack cached = getCachedInputFluidStack();
        if (cached != null || getFuelDisplayRecipe() != null) {
            return cached;
        }

        // External callers historically used this as a lookup helper before a recipe was cached.
        if (previousRecipe == null) {
            Recipe recipe = findRecipe(Integer.MAX_VALUE, getInputInventory(), getInputTank());

            return recipe == null || recipe.getFluidInputs().isEmpty() ? null : getInputTank().drain(
                    new FluidStack(recipe.getFluidInputs().get(0).getInputFluidStack().getFluid(), Integer.MAX_VALUE),
                    false);
        }
        FluidStack fuelStack = previousRecipe.getFluidInputs().get(0).getInputFluidStack();
        return getInputTank().drain(new FluidStack(fuelStack.getFluid(), Integer.MAX_VALUE), false);
    }

    @Override
    public boolean isAllowOverclocking() {
        return false;
    }

    @Override
    @NotNull
    public ParallelLogicType getParallelLogicType() {
        return parallelLogicType;
    }

    @Override
    public boolean shouldWorking() {
        return workingEnabled && (metaTileEntity.isEnergyOverFlow() || !metaTileEntity.isDynamoFull());
    }

    // generators always run recipes
    @Override
    protected void updateRecipeProgress() {
        if (canRecipeProgress && drawEnergy(recipeEUt, true)) {
            drawEnergy(recipeEUt, false);
            // as recipe starts with progress on 1 this has to be > only not => to compensate for it
            if (++progressTime > maxProgressTime) {
                completeRecipe();
            }
        }
    }
}
