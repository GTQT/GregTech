package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.CircuitIntent;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleRecipeMaps;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IWorkable;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.SteamEnergy;
import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.recipes.chance.output.ChancedOutput;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.logic.IParallelableRecipeLogic;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.ParallelLogic;
import gregtech.api.recipes.logic.RecipeConditionRegistry;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.impl.DimensionProperty;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.OverlayedFluidHandler;
import gregtech.api.util.OverlayedItemHandler;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.MustBeInvokedByOverriders;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import static gregtech.api.GTValues.ULV;
import static gregtech.api.recipes.logic.OverclockingLogic.PERFECT_DURATION_FACTOR;
import static gregtech.api.recipes.logic.OverclockingLogic.STD_DURATION_FACTOR;
import static gregtech.api.recipes.logic.OverclockingLogic.STD_VOLTAGE_FACTOR;
import static gregtech.api.recipes.logic.OverclockingLogic.standardOC;

public abstract class AbstractRecipeLogic extends MTETrait
        implements IWorkable, IParallelableRecipeLogic, AccessorAbstractRecipeLogic {

    final CircuitOrders circuitOrders = new CircuitOrders(this);

    /** This query must not refresh a dynamic machine or invalidate cached recipes. */
    protected @Nullable RecipeMap<?> getCircuitOrderMap() {
        return getRecipeMap();
    }

    boolean acceptsCircuitInput(CircuitRecipeInput input) {
        return input.canStart(getInputInventory(), getInputTank());
    }

    private static final String ALLOW_OVERCLOCKING = "AllowOverclocking";
    private static final String OVERCLOCK_VOLTAGE = "OverclockVoltage";
    private final OCParams ocParams = new OCParams();
    private final OCResult ocResult = new OCResult();

    /**
     * @return the overclock result object used by this recipe logic
     */
    @NotNull
    protected OCResult getOcResult() {
        return ocResult;
    }
    public RecipeMap<?> recipeMap;
    public int progressTime;
    protected Recipe previousRecipe;
    protected Recipe showRecipes;
    protected int parallelRecipesPerformed;
    protected int singleTotalOperations = 1;
    protected boolean canRecipeProgress = true;
    protected int maxProgressTime;
    protected long recipeEUt;
    @NotNull
    protected List<FluidStack> fluidOutputs = Collections.emptyList();
    @NotNull
    protected List<ItemStack> itemOutputs = Collections.emptyList();
    protected boolean isActive;
    protected boolean workingEnabled = true;
    protected boolean hasNotEnoughEnergy;
    protected boolean isPaused;
    protected boolean wasActiveAndNeedsUpdate;
    protected boolean isOutputsFull;
    protected boolean invalidInputsForRecipes;
    protected boolean hasPerfectOC;
    protected String whyFailed = "";
    private RecipeFailure structuredFailure = RecipeFailure.NONE;
    private String structuredFailureText = "";
    private double euDiscount = -1;
    private double euEfficiency = 1;
    private double speedBonus = -1;
    private boolean allowOverclocking = true;
    private long overclockVoltage;
    private boolean enableBatch = false;
    private boolean lockRecipe = false;
    private boolean overflowMode = false;
    private boolean lackEnergyWarning = false;

    private final List<IRecipeCondition> recipeConditions = new ArrayList<>();
    private final List<IRecipeCondition> recipeConditionsView = Collections.unmodifiableList(recipeConditions);
    protected NBTTagCompound singleRecipeExtraData = new NBTTagCompound();
    @Nullable
    private transient IItemHandlerModifiable activePreparationInventory;
    @Nullable
    private transient IMultipleTankHandler activePreparationFluids;
    private transient boolean skipNextStartConditionCheck;

    /**
     * DO NOT use the parallelLimit field directly, EVER use {@link AbstractRecipeLogic#setParallelLimit(int)} instead
     */
    private int parallelLimit = 1;
    /**
     * DO NOT use the threadLimit field directly, EVER use {@link AbstractRecipeLogic#setThreadLimit(int)} instead
     */
    private int threadLimit = 1;
    /**
     * List of non-chanced item outputs.The actual non-chanced item outputs are taken from the item outputs saved list,
     * taking the first n elements.
     */
    private int nonChancedItemAmt = 0;
    /**
     * Map of chanced item outputs to their boosted chance, for this recipe.
     */
    private List<Pair<ItemStack, Integer>> chancedItemOutputs = null;
    /**
     * Number of non-chanced fluid outputs. The actual non-chanced fluid outputs are taken from the fluid outputs saved
     * list, taking the first n elements.
     */
    private int nonChancedFluidAmt = 0;
    /**
     * Map of chanced item outputs to their boosted chance, for this recipe.
     */
    private List<Pair<FluidStack, Integer>> chancedFluidOutputs = null;

    public AbstractRecipeLogic(MetaTileEntity tileEntity, RecipeMap<?> recipeMap) {
        this(tileEntity, recipeMap, false);
    }

    public AbstractRecipeLogic(MetaTileEntity tileEntity, RecipeMap<?> recipeMap, boolean hasPerfectOC) {
        super(tileEntity);
        this.recipeMap = recipeMap;
        this.hasPerfectOC = hasPerfectOC;
        RecipeConditionRegistry.attachDefaults(this);
    }

    public void setProgressTime(int progressTime) {
        this.progressTime = progressTime;
    }

    public boolean isCanRecipeProgress() {
        return canRecipeProgress;
    }

    public void setCanRecipeProgress(boolean canRecipeProgress) {
        this.canRecipeProgress = canRecipeProgress;
    }

    public void setRecipeEUt(long recipeEUt) {
        this.recipeEUt = recipeEUt;
    }

    public void setFluidOutputs(@NotNull List<FluidStack> fluidOutputs) {
        this.fluidOutputs = fluidOutputs;
    }

    public void setItemOutputs(@NotNull List<ItemStack> itemOutputs) {
        this.itemOutputs = itemOutputs;
    }

    public String getWhyFailed() {
        return whyFailed == null ? "" : whyFailed;
    }

    public void setWhyFailed(@Nullable String whyFailed) {
        String normalized = whyFailed == null ? "" : whyFailed;
        this.whyFailed = normalized;
        this.structuredFailure = RecipeFailure.fromLegacyMessage(normalized);
        this.structuredFailureText = normalized;
    }

    @NotNull
    protected RecipeFailureCode getPowerFailureCode() {
        return RecipeFailureCode.LOW_POWER;
    }

    @NotNull
    public RecipeFailure getRecipeFailure() {
        String current = this.whyFailed;
        if (current == null || current.isEmpty()) {
            if (this.structuredFailure != RecipeFailure.NONE) {
                this.structuredFailure = RecipeFailure.NONE;
                this.structuredFailureText = "";
            }
            return RecipeFailure.NONE;
        }
        if (current.equals(this.structuredFailureText) && this.structuredFailure != RecipeFailure.NONE) {
            return this.structuredFailure;
        }
        RecipeFailure derived = RecipeFailure.fromLegacyMessage(current);
        this.structuredFailure = derived;
        this.structuredFailureText = current;
        return derived;
    }

    protected void setRecipeFailure(@NotNull RecipeFailureCode code, Object... args) {
        RecipeFailure failure = RecipeFailure.of(code, args);
        String legacy = failure.toLegacyMessage();
        this.structuredFailure = failure;
        this.structuredFailureText = legacy;
        this.whyFailed = legacy;
    }

    protected void clearRecipeFailure() {
        if (this.structuredFailure != RecipeFailure.NONE ||
                (this.whyFailed != null && !this.whyFailed.isEmpty())) {
            this.structuredFailure = RecipeFailure.NONE;
            this.structuredFailureText = "";
            this.whyFailed = "";
        }
    }

    protected boolean shouldReportConditionFailureFallback() {
        return true;
    }

    public long getOverclockVoltage() {
        return overclockVoltage;
    }

    public void setOverclockVoltage(long overclockVoltage) {
        this.overclockVoltage = overclockVoltage;
    }

    public void setNonChancedItemAmt(int nonChancedItemAmt) {
        this.nonChancedItemAmt = nonChancedItemAmt;
    }

    public void setChancedItemOutputs(List<Pair<ItemStack, Integer>> chancedItemOutputs) {
        this.chancedItemOutputs = chancedItemOutputs;
    }

    public void setNonChancedFluidAmt(int nonChancedFluidAmt) {
        this.nonChancedFluidAmt = nonChancedFluidAmt;
    }

    public void setChancedFluidOutputs(List<Pair<FluidStack, Integer>> chancedFluidOutputs) {
        this.chancedFluidOutputs = chancedFluidOutputs;
    }

    /**
     * @param tanks the tanks to check
     * @return the minimum fluid capacity of the tanks
     */
    protected static int getMinTankCapacity(@NotNull IMultipleTankHandler tanks) {
        if (tanks.getTanks() == 0) {
            return 0;
        }
        int result = Integer.MAX_VALUE;
        for (IFluidTank fluidTank : tanks.getFluidTanks()) {
            result = Math.min(fluidTank.getCapacity(), result);
        }
        return result;
    }

    /**
     * @param stackA the first stack to check
     * @param stackB the second stack to check
     * @return true if both ItemStacks are equal
     */
    protected static boolean areItemStacksEqual(@NotNull ItemStack stackA, @NotNull ItemStack stackB) {
        return (stackA.isEmpty() && stackB.isEmpty()) ||
                (ItemStack.areItemsEqual(stackA, stackB) &&
                        ItemStack.areItemStackTagsEqual(stackA, stackB));
    }

    public List<ItemStack> getItemOutputs() {
        return itemOutputs;
    }

    public List<FluidStack> getFluidOutputs() {
        return fluidOutputs;
    }

    /**
     * @return the energy container's energy input per second
     */
    protected long getEnergyInputPerSecond() {
        return getEnergyContainer().getInputPerSec();
    }

    /**
     * @return the energy container's current stored energy
     */
    protected long getEnergyStored() {
        return getEnergyContainer().getEnergyStored();
    }

    /**
     * @return the energy container's maximum energy capacity
     */
    protected long getEnergyCapacity() {
        return getEnergyContainer().getEnergyCapacity();
    }

    protected IEnergyContainer getEnergyContainer() {
        return IEnergyContainer.DEFAULT;
    }

    /**
     * Draw energy from the energy container
     *
     * @param recipeEUt the EUt to remove
     * @param simulate  whether to simulate energy extraction or not
     * @return true if the energy can/was drained, otherwise false
     */
    protected boolean drawEnergy(long recipeEUt, boolean simulate) {
        return applyEnergyDelta(appendEfficiency(recipeEUt), simulate);
    }

    protected final boolean applyEnergyDelta(long recipeEUt, boolean simulate) {
        // this should be the ONLY time eut is negative!
        if (consumesEnergy()) recipeEUt = RecipeLogicMath.saturatedNegate(recipeEUt);
        if (RecipeLogicMath.canApplyEnergyDelta(getEnergyStored(), getEnergyCapacity(), recipeEUt)) {
            if (!simulate) getEnergyContainer().changeEnergy(recipeEUt);
            return true;
        } else return false;
    }

    /**
     * @return the maximum voltage the machine can use/handle for recipe searching
     */
    public long getMaxVoltage() {
        return Math.max(getEnergyContainer().getInputVoltage(), getEnergyContainer().getOutputVoltage());
    }

    /**
     * @return the maximum voltage the machine can use/handle for parallel recipe creation
     */
    protected long getMaxParallelVoltage() {
        return getMaxVoltage();
    }

    /**
     * @return the inventory to input items from
     */
    protected IItemHandlerModifiable getInputInventory() {
        return metaTileEntity.getImportItems();
    }

    /**
     * @return the inventory to output items to
     */
    protected IItemHandlerModifiable getOutputInventory() {
        return metaTileEntity.getExportItems();
    }

    /**
     * @return the fluid inventory to input fluids from
     */
    protected IMultipleTankHandler getInputTank() {
        return metaTileEntity.getImportFluids();
    }

    public IMultipleTankHandler inputTank() {
        return getInputTank();
    }

    /**
     * @return the fluid inventory to output fluids to
     */
    protected IMultipleTankHandler getOutputTank() {
        return metaTileEntity.getExportFluids();
    }

    /**
     * @return true if energy is consumed by this Recipe Logic, otherwise false
     */
    public boolean consumesEnergy() {
        return true;
    }

    @NotNull
    @Override
    public final String getName() {
        // this is final so machines are not accidentally given multiple workable instances
        return GregtechDataCodes.ABSTRACT_WORKABLE_TRAIT;
    }

    @Override
    public <T> T getCapability(Capability<T> capability) {
        if (capability == GregtechTileCapabilities.CAPABILITY_WORKABLE) {
            return GregtechTileCapabilities.CAPABILITY_WORKABLE.cast(this);
        } else if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        } else if (capability == GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC) {
            return GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC.cast(this);
        }
        return null;
    }

    @Override
    public void update() {
        World world = getMetaTileEntity().getWorld();
        if (world != null && !world.isRemote) {
            if (shouldWorking()) {
                if (getMetaTileEntity().getOffsetTimer() % 20 == 0)
                    this.canRecipeProgress = canProgressRecipe();

                if (progressTime > 0) {
                    updateRecipeProgress();
                }
                // check everything that would make a recipe never start here.
                if (progressTime == 0 && shouldSearchForRecipes()) {
                    trySearchNewRecipe();
                }
            }
            if (wasActiveAndNeedsUpdate) {
                this.wasActiveAndNeedsUpdate = false;
                setActive(false);
            }
        }
    }

    public boolean shouldWorking() {
        return workingEnabled;
    }

    /**
     * DO NOT use the recipeMap field directly, EVER
     * <p>
     * This can be null due to Processing Array logic. Normally this should never be null.
     *
     * @return the current RecipeMap of the logic
     */
    @Override
    @Nullable
    public RecipeMap<?> getRecipeMap() {
        return this.recipeMap;
    }

    public void setRecipeMap(RecipeMap<?> recipeMap) {this.recipeMap = recipeMap;}

    /**
     * Can be null if a recipe has not yet been run
     *
     * @return the previous recipe run
     */
    @Nullable
    public Recipe getPreviousRecipe() {
        return previousRecipe;
    }

    public Recipe getShowRecipes() {
        return showRecipes;
    }

    /**
     * Resets cached invalidation state for inputs when outputs or recipe lock states change.
     */
    protected void resetInvalidatedInputs() {
        this.invalidInputsForRecipes = false;
    }

    /**
     * Wakes up recipe search when an external machine condition or auxiliary hatch state changes,
     * without resetting color-channel round-robin rotation.
     */
    public void notifyConditionInputChanged() {
        resetInvalidatedInputs();
    }

    /**
     * @return true if recipes should be searched for
     */
    protected boolean shouldSearchForRecipes() {
        // When outputs change (e.g. output bus cleared), reset the input invalidation flag.
        // This fixes the case where a recipe was found but outputs were full, causing
        // invalidInputsForRecipes to be set. Without this reset, clearing the output bus
        // alone would never trigger a new recipe search — the player would have to
        // also re-insert input items to unblock the search.
        if (hasNotifiedOutputs()) {
            resetInvalidatedInputs();
        }
        return canWorkWithInputs() && canFitNewOutputs();
    }

    /**
     * @return true if input inventory contents have changed
     */
    protected boolean hasNotifiedInputs() {
        return !metaTileEntity.getNotifiedItemInputList().isEmpty() ||
                !metaTileEntity.getNotifiedFluidInputList().isEmpty();
    }

    /**
     * @return true if output inventory contents have changed
     */
    protected boolean hasNotifiedOutputs() {
        return !metaTileEntity.getNotifiedItemOutputList().isEmpty() ||
                !metaTileEntity.getNotifiedFluidOutputList().isEmpty();
    }

    /**
     * @return if the output inventory can fit new outputs
     */
    protected boolean canFitNewOutputs() {
        // if the output is full check if the output changed, so we can process recipes results again.
        if (this.isOutputsFull && !hasNotifiedOutputs()) {
            return false;
        } else {
            this.isOutputsFull = false;
            metaTileEntity.getNotifiedItemOutputList().clear();
            metaTileEntity.getNotifiedFluidOutputList().clear();
            return true;
        }
    }

    /**
     * @return true if the input inventory's content can be worked with
     */
    protected boolean canWorkWithInputs() {
        // if the inputs were bad last time, check if they've changed before trying to find a new recipe.
        if (this.invalidInputsForRecipes && !hasNotifiedInputs()) {
            return false;
        }

        // the change in inputs (especially by removal of ingredient by the player) might change the current valid
        // recipe.
        // and if the previous recipe produced fluids and the new recipe doesn't, then outputs are not full.
        this.isOutputsFull = false;
        this.invalidInputsForRecipes = false;
        this.metaTileEntity.getNotifiedItemInputList().clear();
        this.metaTileEntity.getNotifiedFluidInputList().clear();
        return true;
    }

    /**
     * Invalidate the current state of input inventory contents
     */
    @Override
    public void invalidateInputs() {
        this.invalidInputsForRecipes = true;
    }

    /**
     * Invalidate the current state of output inventory contents
     */
    @Override
    public void invalidateOutputs() {
        this.isOutputsFull = true;
        setRecipeFailure(RecipeFailureCode.OUTPUT_FULL);
    }

    public int getParallelRecipesPerformed() {
        return parallelRecipesPerformed;
    }

    /**
     * Set the amount of parallel recipes currently being performed
     *
     * @param amount the amount to set
     */
    @Override
    public void setParallelRecipesPerformed(int amount) {
        this.parallelRecipesPerformed = amount;
    }

    public void addRecipeCondition(@NotNull IRecipeCondition condition) {
        if (!recipeConditions.contains(condition)) {
            recipeConditions.add(condition);
        }
    }

    @NotNull
    public List<IRecipeCondition> getRecipeConditions() {
        return recipeConditionsView;
    }

    @NotNull
    protected IItemHandlerModifiable resolveActiveInputInventory() {
        return activePreparationInventory != null ? activePreparationInventory : getInputInventory();
    }

    @NotNull
    protected IMultipleTankHandler resolveActiveInputFluids() {
        return activePreparationFluids != null ? activePreparationFluids : getInputTank();
    }

    protected boolean runWithScopedInputs(@NotNull IItemHandlerModifiable inventory,
                                          @NotNull IMultipleTankHandler fluids,
                                          @NotNull BooleanSupplier action) {
        IItemHandlerModifiable prevInv = this.activePreparationInventory;
        IMultipleTankHandler prevFluids = this.activePreparationFluids;
        this.activePreparationInventory = inventory;
        this.activePreparationFluids = fluids;
        try {
            return action.getAsBoolean();
        } finally {
            this.activePreparationInventory = prevInv;
            this.activePreparationFluids = prevFluids;
        }
    }

    /**
     * Runs a virtual {@code prepareRecipe} dispatch right after {@link #checkRecipe} already verified
     * start conditions, avoiding duplicate {@link #canStartConditions} checks without bypassing subclass overrides.
     */
    protected boolean prepareCheckedRecipe(@NotNull BooleanSupplier prepareCall) {
        boolean prev = this.skipNextStartConditionCheck;
        this.skipNextStartConditionCheck = true;
        try {
            return prepareCall.getAsBoolean();
        } finally {
            this.skipNextStartConditionCheck = prev;
        }
    }

    @NotNull
    protected RecipeExecutionContext createSingleExecutionContext() {
        return createSingleExecutionContext(showRecipes != null ? showRecipes : previousRecipe);
    }

    @NotNull
    protected RecipeExecutionContext createSingleExecutionContext(@Nullable Recipe recipe) {
        int parallel = Math.max(1, parallelRecipesPerformed);
        int totalOps = Math.max(parallel, singleTotalOperations);
        if (activePreparationInventory != null || activePreparationFluids != null) {
            return RecipeExecutionContext.forSingle(
                    recipe,
                    parallel,
                    totalOps,
                    progressTime,
                    maxProgressTime,
                    recipeEUt,
                    singleRecipeExtraData,
                    itemOutputs,
                    fluidOutputs,
                    resolveActiveInputInventory(),
                    resolveActiveInputFluids());
        }
        return RecipeExecutionContext.forSingleLazy(
                recipe,
                parallel,
                totalOps,
                progressTime,
                maxProgressTime,
                recipeEUt,
                singleRecipeExtraData,
                itemOutputs,
                fluidOutputs,
                this::getInputInventory,
                this::getInputTank);
    }

    private boolean hasActiveTickCondition(@Nullable Recipe recipe) {
        for (IRecipeCondition cond : recipeConditions) {
            if (cond.requiresTickCheck(recipe, singleRecipeExtraData)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Update the current running recipe's progress
     * <p>
     * Also handles consuming running energy and recipe conditions by default
     * </p>
     */
    protected void updateRecipeProgress() {
        Recipe activeRecipe = showRecipes != null ? showRecipes : previousRecipe;
        boolean needsConditionTick = !recipeConditions.isEmpty() && hasActiveTickCondition(activeRecipe);
        RecipeExecutionContext ctx = needsConditionTick ? createSingleExecutionContext(activeRecipe) : null;
        List<IRecipeCondition> failedConditions = null;
        if (ctx != null) {
            for (IRecipeCondition cond : recipeConditions) {
                cond.beginTick();
            }
            for (IRecipeCondition cond : recipeConditions) {
                if (!cond.testTick(ctx)) {
                    if (failedConditions == null) {
                        failedConditions = new ArrayList<>(1);
                    }
                    failedConditions.add(cond);
                }
            }
            if (failedConditions == null) {
                for (IRecipeCondition cond : recipeConditions) {
                    cond.reserveTick(ctx);
                }
            }
        }

        // Phase 1: Condition failure takes precedence over energy draw (aligned with CrossRecipeParallelScheduler)
        if (failedConditions != null) {
            boolean pause = false;
            for (IRecipeCondition cond : failedConditions) {
                if (cond.onTickFailed(ctx, false) == IRecipeCondition.TickFailureAction.PAUSE) {
                    pause = true;
                }
            }
            this.isPaused = true;
            if (!pause) {
                decreaseProgress(false);
            }
            return;
        }

        // Phase 2: Energy draw & non-condition progress check
        boolean energyOk = drawEnergy(recipeEUt, true);
        if (canRecipeProgress && energyOk) {
            this.isPaused = false;
            clearRecipeFailure();
            drawEnergy(recipeEUt, false);
            if (ctx != null) {
                for (IRecipeCondition cond : recipeConditions) {
                    cond.consumeTick(ctx);
                }
            }
            advanceRecipeProgress();
            if (this.hasNotEnoughEnergy && getEnergyInputPerSecond() > RecipeLogicMath.saturatedMul(19L, recipeEUt)) {
                this.hasNotEnoughEnergy = false;
            }
        } else {
            boolean energyShortage = !energyOk && recipeEUt > 0;
            if (energyShortage) {
                // only set hasNotEnoughEnergy if this recipe is consuming recipe
                // generators always have enough energy
                this.hasNotEnoughEnergy = true;
                setRecipeFailure(getPowerFailureCode());
            }
            if (energyShortage || (!canRecipeProgress && recipeEUt > 0) ||
                    RecipeLogicMath.shouldPauseZeroEut(recipeEUt, canRecipeProgress)) {
                boolean pause = false;
                if (!recipeConditions.isEmpty() && energyShortage) {
                    for (IRecipeCondition cond : recipeConditions) {
                        if (!cond.handlesEnergyShortage()) continue;
                        if (ctx == null) {
                            ctx = createSingleExecutionContext(activeRecipe);
                        }
                        if (cond.onTickFailed(ctx, true) == IRecipeCondition.TickFailureAction.PAUSE) {
                            pause = true;
                        }
                    }
                }
                this.isPaused = pause || !energyShortage;
                if (!pause) {
                    decreaseProgress(energyShortage);
                }
            }
        }
    }

    /**
     * Advances the active single-recipe progress after energy draw and {@link IRecipeCondition#consumeTick}
     * have succeeded for the current tick, completing the recipe once {@link #maxProgressTime} is exceeded.
     */
    protected void advanceRecipeProgress() {
        // as recipe starts with progress on 1 this has to be > only not => to compensate for it
        if (++progressTime > maxProgressTime) {
            completeRecipe();
        }
    }

    /**
     * Decrease the recipe progress time in the case that some state was not right, like available EU to drain.
     */
    protected void decreaseProgress() {
        decreaseProgress(false);
    }

    /**
     * Decrease the recipe progress time in the case that some state was not right, like available EU to drain.
     *
     * @param energyShortage 进度损失是否由"电量不够"造成（而不是热量/算力等其它资源）
     */
    protected void decreaseProgress(boolean energyShortage) {
        // 是否销毁配方
        boolean shouldResetRecipe = ConfigHolder.machines.resetRecipeOnPowerLoss;
        boolean shouldNotify = energyShortage && lackEnergyWarning &&
                (shouldResetRecipe || metaTileEntity.getOffsetTimer() % 200 == 0);

        if (shouldNotify) {
            metaTileEntity.noticePlayer(
                    "[断电提醒]位于" + metaTileEntity.getPos() + "的" + metaTileEntity.getStackForm().getDisplayName() +
                            "结构发生跳电！！！");
        }

        if (shouldResetRecipe) {
            invalidate();
            return;
        }

        // Keep progressTime at 1 so update() and NBT serialization preserve the active recipe until conditions recover.
        this.progressTime = 1;
    }

    /**
     * Subclass hook for periodic non-condition progress checks (e.g. structure obstruction, lubricant).
     *
     * @return true if the active recipe can progress, otherwise false
     */
    protected boolean canProgressRecipe() {
        return true;
    }

    /**
     * Force the workable to search for new recipes. This can be performance intensive. Use sparingly.
     */
    public void forceRecipeRecheck() {
        this.previousRecipe = null;
        trySearchNewRecipe();
    }

    /**
     * Try to search for a new recipe
     */
    protected void trySearchNewRecipe() {
        long maxVoltage = getMaxVoltage();
        Recipe currentRecipe = null;
        IItemHandlerModifiable importInventory = getInputInventory();
        IMultipleTankHandler importFluids = getInputTank();

        // 检查上一个配方是否仍然有效
        if (checkPreviousRecipe()) {
            currentRecipe = this.previousRecipe;
        }

        // 如果上一个配方不存在，则尝试从配方列表中寻找
        if (currentRecipe == null) {
            currentRecipe = findRecipe(maxVoltage, importInventory, importFluids);
        }

        // If a recipe was found, then inputs were valid. Cache found recipe.
        if (currentRecipe != null) {
            this.previousRecipe = currentRecipe;
        } else {
            // If no recipe was found, then inputs were invalid.
            this.invalidInputsForRecipes = true;
            if (getLockedRecipe() != null) {
                setWhyFailed("无法运行锁定的配方");
            } else {
                setRecipeFailure(RecipeFailureCode.NO_RECIPE);
            }
            return;
        }

        // proceed if we have a usable recipe.
        clearRecipeFailure();
        if (checkRecipe(currentRecipe)) {
            final Recipe recipeToRun = currentRecipe;
            prepareCheckedRecipe(() -> prepareRecipe(recipeToRun));
        } else if (shouldReportConditionFailureFallback() && getRecipeFailure().isNone()) {
            setWhyFailed("配方的特殊条件不满足（例如温度，算力等额外条件）");
        }
    }

    /**
     * @return true if the previous recipe is valid and can be run again
     */
    protected boolean checkPreviousRecipe() {
        if (this.previousRecipe == null) return false;
        RecipeMap<?> map = getRecipeMap();
        if (map == null || !isRecipeMapValid(map) || !map.ownsRecipe(this.previousRecipe)) return false;
        if (this.previousRecipe.getEUt() > this.getMaxVoltage()) return false;
        IItemHandlerModifiable items = getInputInventory();
        IMultipleTankHandler tanks = getInputTank();
        return circuitOrders.allows(previousRecipe, items, tanks) && previousRecipe.matches(false, items, tanks);
    }

    /**
     * checks the recipe before preparing it
     *
     * @param recipe the recipe to check
     * @return true if the recipe is allowed to be used, else false
     */
    public boolean checkRecipe(@NotNull Recipe recipe) {
        return checkDimensionRequirement(recipe)
                && canStartConditions(recipe, resolveActiveInputInventory(), resolveActiveInputFluids());
    }

    /**
     * Checks all registered {@link IRecipeCondition} instances for whether {@code recipe}
     * can start with the given input handlers.
     */
    protected boolean canStartConditions(@NotNull Recipe recipe,
                                         @NotNull IItemHandlerModifiable importInventory,
                                         @NotNull IMultipleTankHandler importFluids) {
        for (IRecipeCondition condition : recipeConditions) {
            if (!condition.canStart(recipe, importInventory, importFluids)) {
                return false;
            }
        }
        return true;
    }

    protected boolean checkDimensionRequirement(@NotNull Recipe recipe) {
        DimensionProperty.DimensionPropertyList list = recipe.getProperty(DimensionProperty.getInstance(), null);
        if (list == null) {
            return true;
        }
        if (list.checkDimension(this.getMetaTileEntity().getWorld().provider.getDimension())) {
            return true;
        }
        setWhyFailed("当前配方需要特定的维度!");
        return false;
    }

    /**
     * Prepares the recipe to be run.
     * <ol>
     * <li>The recipe is run in parallel if possible.</li>
     * <li>The potentially parallel recipe is then checked to exist.</li>
     * <li>If it exists, it checks if the recipe is runnable with the inputs provided.</li>
     * </ol>
     * If the above conditions are met, the recipe is engaged to be run
     *
     * @param recipe              the recipe to prepare
     * @param inputInventory      the inventory to draw items from
     * @param inputFluidInventory the fluid tanks to draw fluid from
     * @return true if the recipe was successfully prepared, else false
     */
    public boolean prepareRecipe(Recipe recipe, IItemHandlerModifiable inputInventory,
                                 IMultipleTankHandler inputFluidInventory) {
        boolean skipConditions = this.skipNextStartConditionCheck;
        this.skipNextStartConditionCheck = false;
        RecipeMap<?> map = getRecipeMap();
        recipe = Recipe.trimRecipeOutputs(recipe, map, metaTileEntity.getItemOutputLimit(),
                metaTileEntity.getFluidOutputLimit());
        if (recipe == null) {
            setRecipeFailure(RecipeFailureCode.OUTPUT_LIMIT, metaTileEntity.getItemOutputLimit(),
                    metaTileEntity.getFluidOutputLimit());
            return false;
        }

        if (!skipConditions && !canStartConditions(recipe, inputInventory, inputFluidInventory)) {
            if (getRecipeFailure().isNone()) {
                setWhyFailed("配方的特殊条件不满足（例如温度，算力等额外条件）");
            }
            return false;
        }

        // apply EU/speed discount (if any) before parallel
        if ((euDiscount > 0 || speedBonus > 0) && map != null) {
            RecipeBuilder<?> builder = new RecipeBuilder<>(recipe, map);
            if (euDiscount > 0) {
                builder.EUt(RecipeLogicMath.scaleDiscountedEUt(recipe.getEUt(), euDiscount));
            }
            if (speedBonus > 0) {
                builder.duration(RecipeLogicMath.scaleDuration(recipe.getDuration(), speedBonus));
            }
            Recipe scaled = builder.build().getResult();
            if (scaled != null) {
                recipe = scaled;
            }
        }

        long singleEUt = recipe.getEUt();
        int effectiveParallelLimit = Math.min(
                limitNewParallel(getEffectiveParallelLimit(recipe, inputInventory, inputFluidInventory)),
                Math.max(1, getMaxRecipeOperations(recipe)));
        setParallelRecipesPerformed(0);
        if (effectiveParallelLimit > 1) {
            int fluidCap = limitFluidOutputParallel(recipe, getOutputTank(), effectiveParallelLimit,
                    metaTileEntity.canVoidRecipeFluidOutputs());
            effectiveParallelLimit = fluidCap == 0 ? 1 : Math.min(effectiveParallelLimit, fluidCap);
        }
        if (effectiveParallelLimit > 1) {
            Recipe originalRecipe = recipe;
            recipe = findParallelRecipe(
                    recipe,
                    inputInventory,
                    inputFluidInventory,
                    getOutputInventory(),
                    getOutputTank(),
                    getMaxParallelVoltage(),
                    effectiveParallelLimit);
            if (recipe == null) {
                setParallelRecipesPerformed(0);
                recipe = originalRecipe;
            }
        }

        if (recipe != null) {
            Recipe consumed = setupAndConsumeRecipeInputs(recipe, inputInventory, inputFluidInventory, singleEUt);
            if (consumed != null) {
                runWithScopedInputs(inputInventory, inputFluidInventory, () -> {
                    setupRecipe(consumed);
                    return true;
                });
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the effective parallel limit for the given candidate recipe and input handlers.
     * Defaults to {@link #getParallelLimit()}; subclasses may override to enforce per-recipe
     * parallel caps or bonuses consistently across both single-recipe and scheduler execution.
     */
    public int getEffectiveParallelLimit(@NotNull Recipe recipe,
                                         @NotNull IItemHandlerModifiable inputs,
                                         @NotNull IMultipleTankHandler fluidInputs) {
        return getParallelLimit();
    }

    /**
     * Prepares the recipe to be run.
     * <ol>
     * <li>The recipe is run in parallel if possible.</li>
     * <li>The potentially parallel recipe is then checked to exist.</li>
     * <li>If it exists, it checks if the recipe is runnable with the current inputs.</li>
     * </ol>
     * If the above conditions are met, the recipe is engaged to be run
     *
     * @param recipe the recipe to prepare
     * @return true if the recipe was successfully prepared from the default inventory, else false
     */
    public boolean prepareRecipe(Recipe recipe) {
        return prepareRecipe(recipe, getInputInventory(), getInputTank());
    }

    /**
     * DO NOT use the parallelLimit field directly, EVER
     *
     * @return the current parallel limit of the logic
     */
    public int getParallelLimit() {
        return parallelLimit;
    }

    /**
     * Set the parallel limit
     *
     * @param amount the amount to set
     */
    public void setParallelLimit(int amount) {
        parallelLimit = amount;
    }

    /**
     * DO NOT use the threadLimit field directly, EVER
     *
     * @return the current thread limit of the logic
     */
    public int getThreadLimit() {
        return threadLimit;
    }

    /**
     * Set the thread limit
     *
     * @param amount the amount to set
     */
    public void setThreadLimit(int amount) {
        threadLimit = Math.max(1, amount);
    }

    /**
     * Whether cross-recipe parallel is enabled: the slot count is unbounded and the parallel budget is
     * distributed elastically between the different recipes according to the available inputs.
     * <p>
     * Disabled by default, which caps the machine at a single recipe per thread. Override this in the
     * machine's own recipe logic to opt in.
     *
     * @return true if recipes may share the parallel budget across more slots than the thread limit
     */
    public boolean isCrossRecipeParallelEnabled() {
        return false;
    }

    /**
     * Sets an EU/t discount to apply to a machine when running recipes.<br> This does NOT affect recipe lookup voltage,
     * even if the discount drops it to a lower voltage tier.<br> This discount is applied pre-parallel/pre-overclock.
     *
     * @param discount The discount, must be greater than 0 and less than 1. If discount == 0.75, then the recipe will
     *                 only require 75% of the listed power to run. If discount is > 1, then the recipe will require
     *                 more than the listed power to run.
     *                 <strong>Be careful as this may not always be possible within the EU/t maximums of the machine!
     *                 </strong>
     */
    public void setEUDiscount(double discount) {
        if (!RecipeLogicMath.isValidPositiveFinite(discount)) {
            GTLog.logger.warn("Cannot set EU discount for recipe logic to {}, discount must be finite and > 0",
                    discount);
            return;
        }
        euDiscount = discount;
    }

    /**
     * @return the EU/t discount, or -1 if no discount.
     */
    public double getEUtDiscount() {
        return euDiscount;
    }

    /**
     * 获取当前设置的能源效率值
     *
     * @return 当前能源效率值
     */
    public double getEnergyEfficiency() {
        return euEfficiency;
    }

    /**
     * 设置能源效率值
     *
     * @param efficiency 能源效率值，用于调整能耗计算
     */
    public void setEnergyEfficiency(double efficiency) {
        euEfficiency = efficiency;
    }

    /**
     * 根据能源效率值调整配方的EU能耗
     *
     * @param recipeEUt 原始配方EU能耗值
     * @return 应用能源效率调整后的EU能耗值
     */
    public long appendEfficiency(long recipeEUt) {
        return RecipeLogicMath.scaleEfficiency(recipeEUt, getEnergyEfficiency());
    }

    /**
     * @return the speed bonus, or -1 if no bonus.
     */
    public double getSpeedBonus() {
        return speedBonus;
    }

    /**
     * Sets a speed multiplier to apply to a machine when running recipes.<br> This discount is applied
     * pre-parallel/pre-overclock.
     *
     * @param bonus The bonus, must be greater than 0. If bonus == 0.2, then the recipe will be 20% of the normal
     *              duration. If bonus is > 1, then the recipe will be slower than the normal duration.
     */
    public void setSpeedBonus(double bonus) {
        if (!RecipeLogicMath.isValidPositiveFinite(bonus)) {
            GTLog.logger.warn("Cannot set speed bonus for recipe logic to {}, bonus must be finite and > 0", bonus);
            return;
        }
        speedBonus = bonus;
    }

    /**
     * @return the parallel logic type to use for recipes
     */
    @Override
    @NotNull
    public ParallelLogicType getParallelLogicType() {
        return ParallelLogicType.CROSS_RECIPE;
    }

    /**
     * @return the currently locked recipe if recipe lock is enabled and a recipe has been captured, else {@code null}
     */
    @Nullable
    protected Recipe getLockedRecipe() {
        return isRecipeLockEnable() ? this.previousRecipe : null;
    }

    /**
     * Matches the currently locked recipe against the given {@link RecipeMap}, voltage ceiling, and inputs.
     */
    @Nullable
    protected Recipe matchLockedRecipe(@Nullable RecipeMap<?> recipeMap, long maxVoltage,
                                       @NotNull IItemHandlerModifiable inputs,
                                       @NotNull IMultipleTankHandler fluidInputs) {
        Recipe locked = getLockedRecipe();
        if (locked == null || recipeMap == null || !isRecipeMapValid(recipeMap)) {
            return null;
        }
        if (!recipeMap.ownsRecipe(locked)) {
            return null;
        }
        if (locked.getEUt() <= maxVoltage && circuitOrders.allows(locked, inputs, fluidInputs) &&
                locked.matches(false, inputs, fluidInputs)) {
            return locked;
        }
        return null;
    }

    /**
     * @return whether {@code recipe} is eligible for batch processing
     */
    protected boolean canBatchRecipe(@NotNull Recipe recipe) {
        return true;
    }

    /**
     * @return hard upper bound on total operations (parallel × sub-tick × batch) for a single execution/slot
     */
    protected int getMaxRecipeOperations(@NotNull Recipe recipe) {
        return Integer.MAX_VALUE;
    }

    /**
     * Find a recipe using inputs
     *
     * @param maxVoltage  the maximum voltage the recipe can have
     * @param inputs      the item inputs used to search for the recipe
     * @param fluidInputs the fluid inputs used to search for the recipe
     * @return the recipe if found, otherwise null
     */
    @Nullable
    protected Recipe findRecipe(long maxVoltage, IItemHandlerModifiable inputs, IMultipleTankHandler fluidInputs) {
        RecipeMap<?> map = getRecipeMap();
        if (map == null || !isRecipeMapValid(map)) {
            setWhyFailed("非法的配方列表");
            return null;
        }

        if (getLockedRecipe() != null) {
            return matchLockedRecipe(map, maxVoltage, inputs, fluidInputs);
        }
        CircuitIntent intent = circuitOrders.forScope(inputs, fluidInputs);
        if (intent == null) return null;
        if (intent != CircuitIntent.UNMANAGED) {
            return CircuitOrders.find(map, maxVoltage, inputs, fluidInputs, intent);
        }
        return map.findRecipe(maxVoltage, inputs, fluidInputs);
    }

    /**
     * @param recipeMap the recipemap to check
     * @return true if the recipemap is valid for recipe search
     */
    public boolean isRecipeMapValid(@NotNull RecipeMap<?> recipeMap) {
        return true;
    }

    /**
     * Determines if the provided recipe is possible to run from the provided inventory, or if there is anything
     * preventing the Recipe from being completed.
     * <p>
     * Will consume the inputs of the Recipe if it is possible to run.
     *
     * @param recipe          The Recipe that will be consumed from the inputs and ran in the machine
     * @param importInventory The inventory that the recipe should be consumed from. Used mainly for Distinct bus
     *                        implementation for multiblocks to specify a specific bus
     * @return the recipe if the setup is successful, null if the setup is not successful
     */
    @MustBeInvokedByOverriders
    protected @Nullable Recipe setupAndConsumeRecipeInputs(@NotNull Recipe recipe,
                                                           @NotNull IItemHandlerModifiable importInventory) {
        return setupAndConsumeRecipeInputs(recipe, importInventory, this.getInputTank());
    }

    /**
     * Determines if the provided recipe is possible to run from the provided inventory, or if there is anything
     * preventing the Recipe from being completed.
     * <p>
     * Will consume the inputs of the Recipe if it is possible to run.
     *
     * @param recipe          The Recipe that will be consumed from the inputs and ran in the machine
     * @param importInventory The inventory that the recipe should be consumed from. Used mainly for Distinct bus
     *                        implementation for multiblocks to specify a specific bus, or for addons to use external
     *                        inventories.
     * @param importFluids    The tanks that the recipe should be consumed from Used currently in addons to use external
     *                        tanks.
     * @return the recipe if the setup is successful, null if the setup is not successful
     */
    protected final @Nullable Recipe setupAndConsumeRecipeInputs(@NotNull Recipe recipe,
                                                                 @NotNull IItemHandlerModifiable importInventory,
                                                                 @NotNull IMultipleTankHandler importFluids) {
        return setupAndConsumeRecipeInputs(recipe, importInventory, importFluids, recipe.getEUt());
    }

    private @Nullable Recipe setupAndConsumeRecipeInputs(@NotNull Recipe recipe,
                                                          @NotNull IItemHandlerModifiable importInventory,
                                                          @NotNull IMultipleTankHandler importFluids, long singleEUt) {
        calculateOverclock(recipe, singleEUt);
        modifyOverclockPost(ocResult, recipe.propertyStorage());

        int maxOps = Math.max(1, getMaxRecipeOperations(recipe));
        int currentOps = Math.max(1, parallelRecipesPerformed);

        // 执行并行处理（TOC），将单次配方扩展为多次并行执行
        if (ocResult.parallel() > 1) {
            int allowedSubTick = Math.min(ocResult.parallel(), Math.max(1, maxOps / currentOps));
            if (allowedSubTick < ocResult.parallel()) {
                ocResult.setParallel(allowedSubTick <= 1 ? 0 : allowedSubTick);
                long cappedParallelEUt = RecipeLogicMath.saturatedMul(ocResult.eut(), allowedSubTick);
                ocResult.setParallelEUt(cappedParallelEUt);
            }
            if (allowedSubTick > 1) {
                recipe = subTickOC(ocResult, recipe, importInventory, importFluids);
                if (recipe == null) {
                    invalidateInputs();
                    setWhyFailed("并行处理失败，输入材料、输出空间或电压不足，无法执行多次配方");
                    return null;
                }
                currentOps = (int) Math.min(Integer.MAX_VALUE,
                        (long) currentOps * Math.max(1, ocResult.parallel()));
            }
        }

        // 执行批处理，将配方输入/输出/时长等比缩放，使总耗时趋近128 tick
        if (enableBatch && canBatchRecipe(recipe) && currentOps < maxOps) {
            int preBatchDuration = ocResult.duration();
            Recipe batchedRecipe = batchProcessingInternal(ocResult, recipe, importInventory, importFluids, currentOps);
            if (batchedRecipe != recipe) {
                recipe = batchedRecipe;
                if (preBatchDuration > 0) {
                    int batchApplied = Math.max(1, ocResult.duration() / preBatchDuration);
                    currentOps = (int) Math.min(Integer.MAX_VALUE, (long) currentOps * batchApplied);
                }
            }
        }

        // 检查电力是否满足配方需求
        int duration = steamHeatingDuration(getRecipeMap(), recipe, 1, ocResult.eut(), ocResult.duration());
        if (duration < 0 || !hasEnoughPower(ocResult.eut(), duration)) {
            ocResult.reset();
            setRecipeFailure(getPowerFailureCode());
            return null;
        }
        ocResult.setDuration(duration);

        // 验证输出空间并消费输入
        if (checkOutputSpaceItems(recipe, getOutputInventory()) &&
                checkOutputSpaceFluids(recipe, getOutputTank())) {
            this.isOutputsFull = false;
            if (circuitOrders.allows(recipe, importInventory, importFluids) &&
                    consumeSingleRecipeInputs(recipe, importInventory, importFluids)) {
                circuitOrders.releaseConsumed();
                this.singleTotalOperations = currentOps;
                this.metaTileEntity.addNotifiedInput(importInventory);
                return recipe;
            } else {
                setRecipeFailure(RecipeFailureCode.INPUT_CHANGED);
                return null;
            }
        }
        return null;
    }

    private static boolean isFluidHeater(@Nullable RecipeMap<?> map) {
        return map != null && "fluid_heater".equals(map.unlocalizedName);
    }

    final boolean supportsFluidHeating() {
        if (isFluidHeater(recipeMap)) return true;
        // Legacy saves contain the final outputs but no per-slot map. The selected mode loads after the traits.
        if (metaTileEntity instanceof IMultipleRecipeMaps controller) {
            for (RecipeMap<?> map : controller.getAvailableRecipeMaps()) {
                if (isFluidHeater(map)) return true;
            }
        }
        return false;
    }

    final int steamHeatingDuration(@Nullable RecipeMap<?> map, Recipe recipe, int operations, long eut, int duration) {
        if (!isFluidHeater(map)) return duration;
        List<FluidStack> outputs = recipe.getChancedFluidOutputs().getChancedEntries().isEmpty() ?
                recipe.getFluidOutputs() : recipe.getAllFluidOutputs();
        return steamHeatingDuration(outputs, operations, eut, duration);
    }

    final int steamHeatingDuration(List<FluidStack> outputs, int operations, long eut, int duration) {
        long cost = 0L;
        for (FluidStack output : outputs) {
            long outputCost = RecipeLogicMath.steamHeatingCost(getSteamEnergy(output), output.amount, operations);
            cost = RecipeLogicMath.saturatedAdd(cost, outputCost);
        }
        if (cost == 0) return duration;
        return RecipeLogicMath.durationForEnergyCost(cost, Math.min(eut, appendEfficiency(eut)), duration);
    }

    protected @Nullable SteamEnergy getSteamEnergy(FluidStack stack) {
        return SteamEnergy.forFluid(stack.getFluid());
    }

    /**
     * Consumes the inputs for a single (potentially parallelized) recipe execution.
     * Subclasses may override this hook to customize consumption (e.g. catalyst protection).
     */
    protected boolean consumeSingleRecipeInputs(@NotNull Recipe recipe,
                                                @NotNull IItemHandlerModifiable importInventory,
                                                @NotNull IMultipleTankHandler importFluids) {
        return recipe.matches(true, importInventory, importFluids);
    }

    /**
     * @param recipe          the recipe to check
     * @param exportInventory the inventory to output to
     * @return if the recipe can be successfully output to the inventory
     */
    protected boolean checkOutputSpaceItems(@NotNull Recipe recipe, @NotNull IItemHandlerModifiable exportInventory) {
        // We have already trimmed outputs and chanced outputs at this time
        // Attempt to merge all outputs + chanced outputs into the output bus, to prevent voiding chanced outputs
        if (!metaTileEntity.canVoidRecipeItemOutputs() &&
                !GTTransferUtils.addItemsToItemHandler(exportInventory, true, recipe.getAllItemOutputs())) {
            this.isOutputsFull = true;
            setRecipeFailure(RecipeFailureCode.ITEM_OUTPUT_BLOCKED);
            return false;
        }
        return true;
    }

    /**
     * @param recipe       the recipe to check
     * @param exportFluids the inventory to output to
     * @return if the recipe can be successfully output to the inventory
     */
    protected boolean checkOutputSpaceFluids(@NotNull Recipe recipe, @NotNull IMultipleTankHandler exportFluids) {
        // We have already trimmed fluid outputs at this time
        if (!metaTileEntity.canVoidRecipeFluidOutputs() &&
                !checkOutputFluidSpace(recipe.getAllFluidOutputs(), exportFluids)) {
            this.isOutputsFull = true;
            setRecipeFailure(RecipeFailureCode.FLUID_OUTPUT_BLOCKED);
            return false;
        }
        return true;
    }

    /**
     * Unified fluid output simulation hook shared between single-recipe execution and {@code CrossRecipeParallelScheduler}.
     */
    protected boolean checkOutputFluidSpace(@NotNull List<FluidStack> fluids,
                                            @NotNull IMultipleTankHandler exportFluids) {
        return GTTransferUtils.addFluidsToFluidHandler(exportFluids, true, fluids);
    }

    /**
     * Unified fluid output commit hook shared between single-recipe execution and {@code CrossRecipeParallelScheduler}.
     */
    protected void commitFluidOutputs(@NotNull List<FluidStack> fluids,
                                      @NotNull IMultipleTankHandler exportFluids) {
        GTTransferUtils.addFluidsToFluidHandler(exportFluids, false, fluids);
    }

    /**
     * Unified parallel fluid output capacity hook. Override for custom fluid output routing (e.g. Distillation Towers).
     */
    protected int limitFluidOutputParallel(@NotNull Recipe recipe,
                                           @NotNull IMultipleTankHandler exportFluids,
                                           int maxParallel,
                                           boolean voidFluids) {
        if (maxParallel <= 0) return 0;
        if (voidFluids || (recipe.getFluidOutputs().isEmpty() &&
                recipe.getChancedFluidOutputs().getChancedEntries().isEmpty())) {
            return maxParallel;
        }
        return ParallelLogic.limitParallelByFluids(recipe, new OverlayedFluidHandler(exportFluids), maxParallel);
    }

    /**
     * Unified parallel output capacity check combining items and custom-routed fluids.
     */
    protected int limitOutputParallel(@NotNull Recipe recipe,
                                      @NotNull IItemHandlerModifiable exportInventory,
                                      @NotNull IMultipleTankHandler exportFluids,
                                      int maxParallel,
                                      boolean voidItems,
                                      boolean voidFluids) {
        if (maxParallel <= 0) return 0;
        if (voidItems && voidFluids) {
            return maxParallel;
        }
        int itemLimit = maxParallel;
        if (!voidItems && (!recipe.getOutputs().isEmpty() ||
                !recipe.getChancedOutputs().getChancedEntries().isEmpty())) {
            itemLimit = ParallelLogic.limitParallelByItems(recipe, new OverlayedItemHandler(exportInventory),
                    maxParallel);
            if (itemLimit == 0) {
                return 0;
            }
        }
        int fluidLimit = limitFluidOutputParallel(recipe, exportFluids, itemLimit, voidFluids);
        return Math.min(itemLimit, fluidLimit);
    }

    /**
     * Batch process a recipe to increase output while keeping duration within 128 ticks.
     *
     * @param ocResult        the result of the overclock
     * @param recipe          the recipe to batch process
     * @param importInventory the input item inventory
     * @param importFluids    the input fluid inventory
     * @return the batch processed recipe if successful, otherwise the original recipe
     */
    protected @NotNull Recipe batchProcessing(@NotNull OCResult ocResult, @NotNull Recipe recipe,
                                              @NotNull IItemHandlerModifiable importInventory,
                                              @NotNull IMultipleTankHandler importFluids) {
        return batchProcessingInternal(ocResult, recipe, importInventory, importFluids,
                Math.max(1, parallelRecipesPerformed));
    }

    private @NotNull Recipe batchProcessingInternal(@NotNull OCResult ocResult, @NotNull Recipe recipe,
                                                    @NotNull IItemHandlerModifiable importInventory,
                                                    @NotNull IMultipleTankHandler importFluids,
                                                    int currentOps) {
        if (!canBatchRecipe(recipe)) {
            return recipe;
        }
        RecipeMap<?> map = getRecipeMap();
        if (map == null) {
            return recipe;
        }

        int baseDuration = ocResult.duration();
        if (baseDuration <= 0 || baseDuration > 64) {
            return recipe;
        }

        int maxOps = Math.max(1, getMaxRecipeOperations(recipe));
        int opsCap = Math.max(1, maxOps / Math.max(1, currentOps));
        int maxMultiplier = Math.min(128 / baseDuration, opsCap);
        if (maxMultiplier <= 1) {
            return recipe;
        }

        int outputCap = limitOutputParallel(recipe, getOutputInventory(), getOutputTank(), maxMultiplier,
                metaTileEntity.canVoidRecipeItemOutputs(), metaTileEntity.canVoidRecipeFluidOutputs());
        maxMultiplier = Math.min(maxMultiplier, outputCap);
        if (maxMultiplier <= 1) {
            return recipe;
        }

        int bestMultiplier = ParallelLogic.getMaxRecipeMultiplier(
                recipe, importInventory, importFluids, maxMultiplier);
        if (bestMultiplier <= 1) {
            return recipe;
        }

        Recipe resultRecipe = new RecipeBuilder<>(recipe, map)
                .batch(recipe, bestMultiplier, baseDuration)
                .build()
                .getResult();
        if (resultRecipe != null) {
            ocResult.setDuration(baseDuration * bestMultiplier);
            return resultRecipe;
        }
        return recipe;
    }

    /**
     * Overclock a recipe beyond a duration of 1 tick using parallelization.
     *
     * @param ocResult        the result of the overclock
     * @param recipe          the recipe to overclock
     * @param importInventory the input item inventory
     * @param importFluids    the input fluid inventory
     * @return the recipe if a valid recipe is produced, otherwise null
     */
    protected @Nullable Recipe subTickOC(@NotNull OCResult ocResult, @NotNull Recipe recipe,
                                         @NotNull IItemHandlerModifiable importInventory,
                                         @NotNull IMultipleTankHandler importFluids) {
        RecipeMap<?> map = getRecipeMap();
        if (map == null) {
            return null;
        }

        Recipe r = new RecipeBuilder<>(recipe, map)
                .EUt(ocResult.eut())
                .build()
                .getResult();
        if (r == null) {
            ocResult.setParallel(1);
            return recipe;
        }

        IMultipleTankHandler outputTank = getOutputTank();
        int fluidParallelCap = limitFluidOutputParallel(r, outputTank, ocResult.parallel(),
                metaTileEntity.canVoidRecipeFluidOutputs());
        if (fluidParallelCap <= 1) {
            ocResult.setParallel(1);
            return recipe;
        }

        RecipeBuilder<?> builder = findMultipliedParallelRecipe(map, r, importInventory, importFluids,
                getOutputInventory(), outputTank, Math.min(ocResult.parallel(), fluidParallelCap),
                ocResult.parallelEUt(), getMetaTileEntity());
        if (builder == null) {
            return null;
        }

        if (builder.getParallel() == 0) {
            ocResult.setParallel(1);
            return recipe;
        }

        ocResult.setParallel(Math.max(1, builder.getParallel()));
        ocResult.setEut(builder.getEUt());
        r = builder.EUt(builder.getEUt())
                .build()
                .getResult();
        if (r == null) {
            ocResult.setParallel(1);
            return recipe;
        }
        return r;
    }

    /**
     * @param eut      the overclocked EUt to check
     * @param duration the overclocked duration to check
     * @return true if there is enough energy to continue recipe progress
     */
    protected boolean hasEnoughPower(long eut, int duration) {
        return RecipeLogicMath.hasEnoughPower(getEnergyStored(), getEnergyCapacity(), eut, true);
    }

    /**
     * Method for modifying the overclock results, such as for Multiblock coil bonuses. Is always called, even if no
     * overclocks are performed.
     *
     * @param ocResult The overclock result
     * @param storage  the RecipePropertyStorage of the recipe being processed
     */
    protected void modifyOverclockPost(@NotNull OCResult ocResult, @NotNull RecipePropertyStorage storage) {}

    /**
     * Calculates the overclocked Recipe's final duration and EU/t
     *
     * @param recipe the recipe to run
     */
    protected final void calculateOverclock(@NotNull Recipe recipe) {
        calculateOverclock(recipe, recipe.getEUt());
    }

    protected int limitNewParallel(int available) {
        return available;
    }

    protected int limitOverclocks(int available, long singleEUt) {
        return available;
    }

    private void calculateOverclock(@NotNull Recipe recipe, long singleEUt) {
        int count = limitOverclocks(getNumberOfOCs(recipe.getEUt()), singleEUt);
        ocParams.initialize(recipe.getEUt(), recipe.getDuration(), count);
        performOverclocking(recipe, this.ocParams, this.ocResult);
        ocParams.reset();
    }

    /**
     * Shared overclocking pipeline used by both single-recipe execution and scheduler slot overclocking.
     */
    protected void runOverclockPipeline(@NotNull Recipe recipe, long baseEUt, int baseDuration,
                                        int ocAmount, long maxVoltage,
                                        @NotNull OCParams params, @NotNull OCResult result) {
        params.initialize(baseEUt, baseDuration, ocAmount);
        modifyOverclockPre(params, recipe.propertyStorage());
        if (params.ocAmount() <= 0) {
            result.init(params.eut(), params.duration());
        } else {
            runOverclockingLogic(params, result, recipe.propertyStorage(), maxVoltage);
        }
        modifyOverclockPost(result, recipe.propertyStorage());
    }

    /**
     * Determines the maximum number of overclocks that can be performed for a recipe. Then performs overclocking on the
     * Recipe.
     *
     * @param recipe   the recipe to overclock
     * @param ocParams the parameters for overclocking
     * @param ocResult the result of overclocking
     */
    protected void performOverclocking(@NotNull Recipe recipe, @NotNull OCParams ocParams, @NotNull OCResult ocResult) {
        modifyOverclockPre(ocParams, recipe.propertyStorage());

        if (ocParams.ocAmount() <= 0) {
            // number of OCs is <= 0, so do not overclock
            ocResult.init(ocParams.eut(), ocParams.duration());
        } else {
            runOverclockingLogic(ocParams, ocResult, recipe.propertyStorage(), getMaximumOverclockVoltage());
        }
    }

    /**
     * @param recipeEUt the EUt of the recipe
     * @return the number of times to overclock the recipe
     */
    protected int getNumberOfOCs(long recipeEUt) {
        if (!isAllowOverclocking()) return 0;

        int recipeTier = GTUtility.getOCTierByVoltage(recipeEUt);
        int maximumTier = getOverclockForTier(getMaximumOverclockVoltage());
        if (maximumTier <= GTValues.LV) return 0;

        // The maximum number of overclocks is determined by the difference between the tier the recipe is running at,
        // and the maximum tier that the machine can overclock to.
        int numberOfOCs = maximumTier - recipeTier;
        if (recipeTier == ULV) numberOfOCs--; // no ULV overclocking

        return numberOfOCs;
    }

    /**
     * Perform changes to the recipe EUt, duration, and OC count before overclocking. Is always called, even if no
     * overclocks are to be performed.
     *
     * @param ocParams an array of [recipeEUt, recipeDuration, numberOfOCs]
     * @param storage  the RecipePropertyStorage of the recipe being processed
     */
    protected void modifyOverclockPre(@NotNull OCParams ocParams, @NotNull RecipePropertyStorage storage) {}

    /**
     * Calls the desired overclocking logic to be run for the recipe. Performs the actual overclocking on the provided
     * recipe. Override this to call custom overclocking mechanics
     *
     * @param ocParams        the parameters for the overclock
     * @param ocResult        the result to store the overclock in
     * @param propertyStorage the recipe's property storage
     * @param maxVoltage      the maximum voltage the recipe is allowed to be run at
     */
    protected void runOverclockingLogic(@NotNull OCParams ocParams, @NotNull OCResult ocResult,
                                        @NotNull RecipePropertyStorage propertyStorage, long maxVoltage) {
        standardOC(ocParams, ocResult, maxVoltage, getOverclockingDurationFactor(), getOverclockingVoltageFactor());
    }

    /**
     * @return the multiplier to use for reducing duration upon overclocking
     */
    protected double getOverclockingDurationFactor() {
        return hasPerfectOC ? PERFECT_DURATION_FACTOR : STD_DURATION_FACTOR;
    }

    /**
     * @return the multiplier to use for increasing voltage upon overclocking
     */
    protected double getOverclockingVoltageFactor() {
        return STD_VOLTAGE_FACTOR;
    }

    /**
     * Finds the maximum tier that a recipe can overclock to, when provided the maximum voltage a recipe can overclock
     * to.
     *
     * @param voltage The maximum voltage the recipe is allowed to overclock to.
     * @return the highest voltage tier the machine should use to overclock with
     */
    protected int getOverclockForTier(long voltage) {
        return GTUtility.getOCTierByVoltage(voltage);
    }

    /**
     * Creates an array of Voltage Names that the machine/multiblock can overclock to. Since this is for use with the
     * customizable overclock button, all tiers up to {@link AbstractRecipeLogic#getMaxVoltage()} are allowed, since the
     * button is initialized to this value.
     *
     * @return a String array of the voltage names allowed to be used for overclocking
     */
    public String[] getAvailableOverclockingTiers() {
        final int maxTier = RecipeLogicMath.clampOverclockTier(
                getOverclockForTier(getMaxVoltage()), GTValues.ULV, GTValues.VNF.length - 1);
        final String[] result = new String[maxTier + 1];
        result[0] = "gregtech.gui.overclock.off";
        if (maxTier > 0) System.arraycopy(GTValues.VNF, 1, result, 1, maxTier);
        return result;
    }

    /**
     * sets up the recipe to be run
     *
     * @param recipe the recipe to run
     */
    @MustBeInvokedByOverriders
    protected void setupRecipe(@NotNull Recipe recipe) {
        this.progressTime = 1;
        this.canRecipeProgress = true;
        this.isPaused = false;
        clearRecipeFailure();
        setMaxProgress(ocResult.duration());
        this.recipeEUt = ocResult.eut();
        this.showRecipes = recipe;

        int recipeTier = GTUtility.getTierByVoltage(recipe.getEUt());
        int machineTier = getOverclockForTier(getMaximumOverclockVoltage());

        if (metaTileEntity instanceof MultiblockWithDisplayBase multiblockWithDisplayBase) {
            multiblockWithDisplayBase.setRecoveryItems(recipe.getMufflerDustList());
        }

        RecipeMap<?> map = getRecipeMap();
        if (map != null) {
            this.fluidOutputs = recipe.getResultFluidOutputs(recipeTier, machineTier, map);
            this.itemOutputs = copyRegularItemOutputs(recipe, recipeTier, machineTier, map);
        } else {
            this.fluidOutputs = new ArrayList<>();
            this.itemOutputs = new ArrayList<>();
        }

        if (this.wasActiveAndNeedsUpdate) {
            this.wasActiveAndNeedsUpdate = false;
        } else {
            this.setActive(true);
        }

        // At this point, recipe outputs are already trimmed (in prepareRecipe), so we can use the actual values
        nonChancedItemAmt = recipe.getOutputs().size();
        nonChancedFluidAmt = recipe.getFluidOutputs().size();

        if (map != null) {
            chancedItemOutputs = fillChancedOutputsMap(recipe.getChancedOutputs(), map.getChanceFunction(),
                    recipeTier, machineTier);
            chancedFluidOutputs = fillChancedOutputsMap(recipe.getChancedFluidOutputs(),
                    map.getChanceFunction(),
                    recipeTier, machineTier);
        } else {
            chancedItemOutputs = null;
            chancedFluidOutputs = null;
        }

        this.singleRecipeExtraData = new NBTTagCompound();
        if (!recipeConditions.isEmpty()) {
            RecipeExecutionContext ctx = createSingleExecutionContext(recipe);
            for (IRecipeCondition condition : recipeConditions) {
                condition.onRecipeStart(ctx);
            }
        }
    }

    @NotNull
    protected static List<ItemStack> copyRegularItemOutputs(@NotNull Recipe recipe, int recipeTier,
                                                            int machineTier, @NotNull RecipeMap<?> map) {
        return copyRegularItemOutputs(recipe, recipeTier, machineTier, map, 1);
    }

    @NotNull
    protected static List<ItemStack> copyRegularItemOutputs(@NotNull Recipe recipe, int recipeTier,
                                                            int machineTier, @NotNull RecipeMap<?> map,
                                                            int operations) {
        List<ItemStack> outputs = recipe.getResultItemOutputs(recipeTier, machineTier, map, operations);
        int regularCount = Math.min(recipe.getOutputs().size(), outputs.size());
        for (int i = 0; i < regularCount; i++) {
            outputs.set(i, outputs.get(i).copy());
        }
        return outputs;
    }

    /**
     * completes the recipe which was being run, and performs actions done upon recipe completion
     */
    protected void completeRecipe() {
        outputRecipeOutputs();
        if (!recipeConditions.isEmpty()) {
            RecipeExecutionContext ctx = createSingleExecutionContext();
            for (IRecipeCondition condition : recipeConditions) {
                condition.onRecipeComplete(ctx);
            }
        }
        this.progressTime = 0;
        setMaxProgress(0);
        this.recipeEUt = 0;
        this.fluidOutputs = Collections.emptyList();
        this.itemOutputs = Collections.emptyList();
        this.hasNotEnoughEnergy = false;
        this.canRecipeProgress = true;
        this.isPaused = false;
        this.wasActiveAndNeedsUpdate = true;
        this.parallelRecipesPerformed = 0;
        this.singleTotalOperations = 1;
        this.ocResult.reset();
        this.singleRecipeExtraData = new NBTTagCompound();

        nonChancedItemAmt = 0;
        chancedItemOutputs = null;
        nonChancedFluidAmt = 0;
        chancedFluidOutputs = null;
    }

    /**
     * outputs the items created by the recipe
     */
    protected void outputRecipeOutputs() {
        GTTransferUtils.addItemsToItemHandler(getOutputInventory(), false, itemOutputs);
        commitFluidOutputs(fluidOutputs, getOutputTank());
    }

    /**
     * @return the progress percentage towards completion. Format: {@code 0.1 = 10%}.
     */
    public double getProgressPercent() {
        return getMaxProgress() == 0 ? 0.0 : getProgress() / (getMaxProgress() * 1.0);
    }

    @Override
    public int getProgress() {
        return progressTime;
    }

    @Override
    public int getMaxProgress() {
        return maxProgressTime;
    }

    /**
     * sets the amount of ticks of running time to finish the recipe 所有附属设备禁止使用setMaxProgress修改配方时间（有批处理功能的情况下）！！！
     * 请使用modifyOverclockPost方法代替！！！
     *
     * @param maxProgress the amount of ticks to set
     */
    public void setMaxProgress(int maxProgress) {
        this.maxProgressTime = maxProgress;
        metaTileEntity.markDirty();
    }

    /**
     * @return the current recipe's EU/t
     */
    public long getRecipeEUt() {
        return recipeEUt;
    }

    /**
     * @return the current recipe's EU/t for TOP/Tricorder
     */
    public long getInfoProviderEUt() {
        return isWorking() ? getRecipeEUt() : 0L;
    }

    public boolean isPaused() {
        return isPaused;
    }

    /**
     * @return the previous recipe's duration
     */
    public int getPreviousRecipeDuration() {
        return getPreviousRecipe() == null ? 0 : getPreviousRecipe().getDuration();
    }

    /**
     * @return true if there is not enough energy to continue recipe progress
     */
    public boolean isHasNotEnoughEnergy() {
        return hasNotEnoughEnergy;
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean workingEnabled) {
        this.workingEnabled = workingEnabled;
        metaTileEntity.markDirty();
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(GregtechDataCodes.WORKING_ENABLED, buf -> buf.writeBoolean(workingEnabled));
        }
    }

    public boolean isBatchEnable() {
        return enableBatch;
    }

    public void setBatchEnable(boolean enable) {
        enableBatch = enable;
        metaTileEntity.markDirty();
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(GregtechDataCodes.WORKING_BATCH, buf -> buf.writeBoolean(enableBatch));
        }
    }

    public boolean isRecipeLockEnable() {
        return lockRecipe;
    }

    public void setRecipeLockEnable(boolean enable) {
        boolean changed = this.lockRecipe != enable;
        lockRecipe = enable;
        if (changed) {
            resetInvalidatedInputs();
        }
        metaTileEntity.markDirty();
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(GregtechDataCodes.WORKING_RECIPE_LOCK, buf -> buf.writeBoolean(lockRecipe));
        }
    }

    public boolean isOverflowMode() {
        return overflowMode;
    }

    public void setOverflowMode(boolean enable) {
        overflowMode = enable;
        metaTileEntity.markDirty();
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(GregtechDataCodes.OVERFLOW_MODE, buf -> buf.writeBoolean(overflowMode));
        }
    }

    public boolean isEnergyLackWarningEnable() {
        return lackEnergyWarning;
    }

    public void setEnergyLackWarningEnable(boolean enable) {
        lackEnergyWarning = enable;
        metaTileEntity.markDirty();
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(GregtechDataCodes.LACK_ENERGY_WARNING, buf -> buf.writeBoolean(lackEnergyWarning));
        }
    }

    /**
     * Copies the player-configured toggles from another logic instance, leaving recipe progress untouched. Any code
     * that hands this logic's role to a freshly created instance must call this, otherwise the swap silently resets
     * batch mode, recipe lock and the other button states back to their defaults.
     *
     * @param other the logic whose configuration is kept
     */
    public void copyUserSettingsFrom(@NotNull AbstractRecipeLogic other) {
        if (other == this) return;
        this.workingEnabled = other.workingEnabled;
        this.enableBatch = other.enableBatch;
        this.lockRecipe = other.lockRecipe;
        this.overflowMode = other.overflowMode;
        this.lackEnergyWarning = other.lackEnergyWarning;
        // Assigned directly rather than through setAllowOverclocking, which would also rewrite overclockVoltage.
        this.allowOverclocking = other.allowOverclocking;
        metaTileEntity.markDirty();
    }

    @Override
    public boolean isActive() {
        return isActive;
    }

    /**
     * Set the workable as active or inactive
     *
     * @param active true to set active, false to set inactive
     */
    public void setActive(boolean active) {
        if (this.isActive != active) {
            this.isActive = active;
            metaTileEntity.markDirty();
            World world = metaTileEntity.getWorld();
            if (world != null && !world.isRemote) {
                writeCustomData(GregtechDataCodes.WORKABLE_ACTIVE, buf -> buf.writeBoolean(active));
            }
        }
    }

    /**
     * @return true if the workable is actively working
     */
    public boolean isWorking() {
        return isActive && !hasNotEnoughEnergy && !isPaused && workingEnabled;
    }

    /**
     * @return Whether Overclocking is allowed for the current machine/multiblock
     */
    public boolean isAllowOverclocking() {
        return allowOverclocking;
    }

    /**
     * Toggles if the Machine/Multiblock is allowed to overclock.
     *
     * @param allowOverclocking If overclocking is allowed
     */
    public void setAllowOverclocking(boolean allowOverclocking) {
        this.allowOverclocking = allowOverclocking;
        this.overclockVoltage = allowOverclocking ? getMaximumOverclockVoltage() : GTValues.V[GTValues.ULV];
        metaTileEntity.markDirty();
    }

    /**
     * @return The maximum voltage the machine/multiblock can overclock to
     */
    public long getMaximumOverclockVoltage() {
        return overclockVoltage;
    }

    /**
     * Sets the maximum voltage that the machine is allowed to overclock to. If the passed tier is ULV, overclocking for
     * this machine is disabled.
     *
     * @param overclockVoltage The maximum voltage that the machine can overclock to. This must correspond to a voltage
     *                         tier in <B>GTValues.V</>
     */
    public void setMaximumOverclockVoltage(final long overclockVoltage) {
        this.overclockVoltage = overclockVoltage;
        // Overclocking is not allowed if the passed voltage is ULV
        this.allowOverclocking = (overclockVoltage != GTValues.V[GTValues.ULV]);
        metaTileEntity.markDirty();
    }

    /**
     * This is needed as CycleButtonWidget requires an IntSupplier, without making an Enum of tiers.
     *
     * @return The current Tier for the voltage the machine is allowed to overclock to
     */
    public int getOverclockTier() {
        // If we do not allow overclocking, return ULV tier
        if (!isAllowOverclocking()) {
            return GTValues.ULV;
        }

        // This will automatically handle ULV, and return 0
        return getOverclockForTier(this.overclockVoltage);
    }

    /**
     * Sets the maximum Tier that the machine/multiblock is allowed to overclock to. This is used for the Overclock
     * button in Machine GUIs. This is needed as CycleButtonWidget requires an Int Supplier, without making an Enum of
     * tiers.
     *
     * @param tier The maximum tier the multiblock/machine can overclock to
     */
    public void setOverclockTier(final int tier) {
        setMaximumOverclockVoltage(
                GTValues.V[RecipeLogicMath.clampOverclockTier(tier, GTValues.ULV, GTValues.V.length - 1)]);
    }

    /**
     * Used to reset cached values in the Recipe Logic on events such as multiblock structure deformation
     */
    @MustBeInvokedByOverriders
    public void invalidate() {
        if (!recipeConditions.isEmpty()) {
            RecipeExecutionContext ctx = progressTime > 0 ? createSingleExecutionContext() : null;
            for (IRecipeCondition condition : recipeConditions) {
                condition.onInvalidate(ctx);
            }
        }
        previousRecipe = null;
        progressTime = 0;
        maxProgressTime = 0;
        recipeEUt = 0;
        this.fluidOutputs = Collections.emptyList();
        this.itemOutputs = Collections.emptyList();
        parallelRecipesPerformed = 0;
        singleTotalOperations = 1;
        isOutputsFull = false;
        invalidInputsForRecipes = false;
        hasNotEnoughEnergy = false;
        canRecipeProgress = true;
        isPaused = false;
        this.ocResult.reset();
        this.singleRecipeExtraData = new NBTTagCompound();
        setActive(false); // this marks dirty for us
    }

    /*
      From <a href=
      "https://github.com/Nomi-CEu/Nomi-Labs/blob/main/src/main/java/com/nomiceu/nomilabs/mixin/gregtech/AbstractRecipeLogicMixin.java">NomiLabs</a>.
     */
    //

    @Override
    public void receiveCustomData(int dataId, @NotNull PacketBuffer buf) {
        if (dataId == GregtechDataCodes.WORKABLE_ACTIVE) {
            this.isActive = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.WORKING_ENABLED) {
            this.workingEnabled = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.WORKING_BATCH) {
            this.enableBatch = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.WORKING_RECIPE_LOCK) {
            this.lockRecipe = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.OVERFLOW_MODE) {
            this.overflowMode = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        } else if (dataId == GregtechDataCodes.LACK_ENERGY_WARNING) {
            this.lackEnergyWarning = buf.readBoolean();
            getMetaTileEntity().scheduleRenderUpdate();
        }
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        buf.writeBoolean(this.isActive);
        buf.writeBoolean(this.workingEnabled);
        buf.writeBoolean(this.enableBatch);
        buf.writeBoolean(this.lockRecipe);
        buf.writeBoolean(this.overflowMode);
        buf.writeBoolean(this.lackEnergyWarning);
    }

    @Override
    public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
        this.isActive = buf.readBoolean();
        this.workingEnabled = buf.readBoolean();
        this.enableBatch = buf.readBoolean();
        this.lockRecipe = buf.readBoolean();
        this.overflowMode = buf.readBoolean();
        this.lackEnergyWarning = buf.readBoolean();
    }

    @NotNull
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setBoolean("Batch", enableBatch);
        compound.setBoolean("LockRecipe", lockRecipe);
        compound.setBoolean("overflowMode", overflowMode);
        compound.setBoolean("lackEnergyWarning", lackEnergyWarning);
        compound.setBoolean("WorkEnabled", workingEnabled);
        compound.setBoolean("CanRecipeProgress", canRecipeProgress);
        compound.setBoolean(ALLOW_OVERCLOCKING, allowOverclocking);
        compound.setLong(OVERCLOCK_VOLTAGE, this.overclockVoltage);
        if (progressTime > 0) {
            compound.setInteger("Progress", progressTime);
            compound.setInteger("MaxProgress", maxProgressTime);
            compound.setLong("RecipeEUt", this.recipeEUt);
            compound.setInteger("SingleTotalOperations", this.singleTotalOperations);
            NBTTagList itemOutputsList = new NBTTagList();
            for (ItemStack itemOutput : itemOutputs) {
                itemOutputsList.appendTag(GTUtility.writeItemStackWithIntCount(itemOutput));
            }
            NBTTagList fluidOutputsList = new NBTTagList();
            for (FluidStack fluidOutput : fluidOutputs) {
                fluidOutputsList.appendTag(fluidOutput.writeToNBT(new NBTTagCompound()));
            }
            compound.setTag("ItemOutputs", itemOutputsList);
            compound.setTag("FluidOutputs", fluidOutputsList);
            if (!singleRecipeExtraData.isEmpty()) {
                compound.setTag("singleRecipeExtraData", singleRecipeExtraData.copy());
            }
        }
        if (progressTime <= 0) return compound;
        compound.setInteger("nonChancedItemAmt", nonChancedItemAmt);
        compound.setInteger("nonChancedFluidAmt", nonChancedFluidAmt);

        addChancedToTag(compound, "chancedItemOutputs", chancedItemOutputs,
                (entry) -> GTUtility.writeItemStackWithIntCount(entry.getKey()), Pair::getValue);
        addChancedToTag(compound, "chancedFluidOutputs", chancedFluidOutputs,
                (entry) -> entry.getKey().writeToNBT(new NBTTagCompound()), Pair::getValue);
        return compound;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        circuitOrders.reset();
        this.enableBatch = compound.getBoolean("Batch");
        this.lockRecipe = compound.getBoolean("LockRecipe");
        this.overflowMode = compound.getBoolean("overflowMode");
        this.lackEnergyWarning = compound.getBoolean("lackEnergyWarning");
        this.workingEnabled = compound.getBoolean("WorkEnabled");
        this.canRecipeProgress = compound.getBoolean("CanRecipeProgress");
        this.progressTime = Math.max(0, compound.getInteger("Progress"));
        this.allowOverclocking = compound.getBoolean(ALLOW_OVERCLOCKING);
        this.overclockVoltage = compound.getLong(OVERCLOCK_VOLTAGE);
        this.isActive = false;
        this.hasNotEnoughEnergy = false;
        this.isPaused = false;
        if (progressTime > 0) {
            this.isActive = true;
            this.maxProgressTime = compound.getInteger("MaxProgress");
            this.recipeEUt = RecipeLogicMath.saturatedAbs(compound.getLong("RecipeEUt"));
            this.singleTotalOperations = compound.hasKey("SingleTotalOperations", Constants.NBT.TAG_INT) ?
                    Math.max(1, compound.getInteger("SingleTotalOperations")) :
                    Math.max(1, parallelRecipesPerformed);
            NBTTagList itemOutputsList = compound.getTagList("ItemOutputs", Constants.NBT.TAG_COMPOUND);
            this.itemOutputs = new ArrayList<>(itemOutputsList.tagCount());
            for (int i = 0; i < itemOutputsList.tagCount(); i++) {
                this.itemOutputs.add(GTUtility.readItemStackWithIntCount(itemOutputsList.getCompoundTagAt(i)));
            }
            int rawNonChancedItemAmt = Math.max(0, compound.getInteger("nonChancedItemAmt"));
            int rawNonChancedFluidAmt = Math.max(0, compound.getInteger("nonChancedFluidAmt"));
            NBTTagList fluidOutputsList = compound.getTagList("FluidOutputs", Constants.NBT.TAG_COMPOUND);
            this.fluidOutputs = new ArrayList<>(fluidOutputsList.tagCount());
            int keptNonChancedFluidAmt = 0;
            for (int i = 0; i < fluidOutputsList.tagCount(); i++) {
                FluidStack loadedFluid = FluidStack.loadFluidStackFromNBT(fluidOutputsList.getCompoundTagAt(i));
                if (loadedFluid != null) {
                    this.fluidOutputs.add(loadedFluid);
                    if (i < rawNonChancedFluidAmt) {
                        keptNonChancedFluidAmt++;
                    }
                }
            }
            if (!fluidOutputs.isEmpty() && supportsFluidHeating()) {
                maxProgressTime = Math.max(maxProgressTime,
                        steamHeatingDuration(fluidOutputs, 1, recipeEUt, maxProgressTime));
            }
            this.nonChancedItemAmt = Math.min(rawNonChancedItemAmt, this.itemOutputs.size());
            this.nonChancedFluidAmt = Math.min(keptNonChancedFluidAmt, this.fluidOutputs.size());
            this.singleRecipeExtraData = compound.hasKey("singleRecipeExtraData", Constants.NBT.TAG_COMPOUND) ?
                    compound.getCompoundTag("singleRecipeExtraData").copy() : new NBTTagCompound();
        } else {
            this.maxProgressTime = 0;
            this.recipeEUt = 0L;
            this.itemOutputs = Collections.emptyList();
            this.fluidOutputs = Collections.emptyList();
            this.nonChancedItemAmt = 0;
            this.nonChancedFluidAmt = 0;
            this.chancedItemOutputs = null;
            this.chancedFluidOutputs = null;
            this.parallelRecipesPerformed = 0;
            this.canRecipeProgress = true;
            this.singleTotalOperations = 1;
            this.singleRecipeExtraData = new NBTTagCompound();
        }

        if (progressTime <= 0) return;

        NBTTagList items = compound.getTagList("chancedItemOutputs", Constants.NBT.TAG_COMPOUND);
        chancedItemOutputs = new ArrayList<>();
        for (var item : items) {
            var tag = (NBTTagCompound) item;
            chancedItemOutputs.add(Pair.of(GTUtility.readItemStackWithIntCount(tag), tag.getInteger("chance")));
        }

        NBTTagList fluids = compound.getTagList("chancedFluidOutputs", Constants.NBT.TAG_COMPOUND);
        chancedFluidOutputs = new ArrayList<>();
        for (var fluid : fluids) {
            var tag = (NBTTagCompound) fluid;
            FluidStack loadedFluid = FluidStack.loadFluidStackFromNBT(tag);
            if (loadedFluid != null) {
                chancedFluidOutputs.add(Pair.of(loadedFluid, tag.getInteger("chance")));
            }
        }
    }

    @Override
    public boolean isValidForOutputTOP() {
        return getEUt() >= 0 && getRecipeMap() != null;
    }

    @Override
    public long getEUt() {
        return recipeEUt;
    }

    @Override
    public int getNonChancedItemAmt() {
        return nonChancedItemAmt;
    }

    @Override
    public List<Pair<ItemStack, Integer>> getChancedItemOutputs() {
        if (chancedItemOutputs == null) {
            return new ArrayList<>();
        }
        return chancedItemOutputs;
    }

    @Override
    public int getNonChancedFluidAmt() {
        return nonChancedFluidAmt;
    }

    @Override
    public List<Pair<FluidStack, Integer>> getChancedFluidOutputs() {
        if (chancedFluidOutputs == null) {
            return new ArrayList<>();
        }
        return chancedFluidOutputs;
    }

    private <T> List<Pair<T, Integer>> fillChancedOutputsMap(ChancedOutputList<T, ? extends ChancedOutput<T>> list,
                                                             ChanceBoostFunction function, int recipeTier,
                                                             int machineTier) {
        List<Pair<T, Integer>> result = new ArrayList<>();
        if (list.getChancedEntries().isEmpty()) return result;

        for (var entry : list.getChancedEntries()) {
            result.add(Pair.of(entry.getIngredient(), Math.min(ChancedOutputLogic.getMaxChancedValue(),
                    ChancedOutputLogic.getChance(entry, function, recipeTier, machineTier))));
        }
        return result;
    }

    private <T> void addChancedToTag(NBTTagCompound nbt, String key, List<T> list,
                                     Function<T, NBTTagCompound> createTag, Function<T, Integer> getChance) {
        if (list == null) return;

        var entries = new NBTTagList();
        for (var entry : list) {
            NBTTagCompound tag = createTag.apply(entry);
            tag.setInteger("chance", getChance.apply(entry));
            entries.appendTag(tag);
        }
        nbt.setTag(key, entries);
    }

}
