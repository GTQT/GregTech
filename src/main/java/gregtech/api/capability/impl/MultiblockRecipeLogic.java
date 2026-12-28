package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.CircuitIntent;
import gregtech.api.capability.IDistinctBusController;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultiblockController;
import gregtech.api.capability.IMultipleNotifiableHandler;
import gregtech.api.capability.IMultipleRecipeMaps;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IPatternBufferIsolatedHandler;
import gregtech.api.capability.IRecipeMapBoundInput;
import gregtech.api.capability.IRecipeMapHolder;
import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.metatileentity.GCYMRecipeMapMultiblockController;
import gregtech.api.metatileentity.IUpgradeSlots;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.metatileentity.multiblock.RecipeAbilityManager;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.recipes.FluidAllocationHelper;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeIterator;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.ParallelLogic;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.util.ColorUtil;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Tuple;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static gregtech.api.recipes.logic.OverclockingLogic.standardOC;
import static gregtech.api.recipes.logic.OverclockingLogic.subTickParallelOC;

public class MultiblockRecipeLogic extends AbstractRecipeLogic {

    private final MultiblockRunSettings settings = new MultiblockRunSettings();

    // Used for distinct mode
    protected int lastRecipeIndex = 0;
    protected IItemHandlerModifiable currentDistinctInputBus;
    protected List<IItemHandlerModifiable> invalidatedInputList = new ArrayList<>();

    /**
     * 最近一次成功启动配方的颜色通道,用于跨通道轮转。{@link #NO_CHANNEL} 表示还没成功过。
     */
    protected static final int NO_CHANNEL = -1;
    protected static final int UNTRACKED_CHANNEL = Integer.MIN_VALUE;
    protected int lastColorChannel = NO_CHANNEL;
    private short cachedHatchColorsMask;
    private boolean hatchColorsMaskDirty = true;

    @Nullable
    private IMultipleTankHandler fallbackBaseInputFluids;
    @Nullable
    private IMultipleTankHandler fallbackCombinedInputFluids;
    @Nullable
    private IMultipleTankHandler fallbackBaseOutputFluids;
    @Nullable
    private IMultipleTankHandler fallbackMergedOutputFluids;

    @Nullable
    private RecipeMap<?> routedRecipeMap;
    @Nullable
    private RecipeMap<?> previousDistinctRecipeMap;

    // Cross-recipe parallel scheduler (lazy initialized when ParallelLogicType.CROSS_RECIPE is active)
    @Nullable
    protected CrossRecipeParallelScheduler crossRecipeScheduler;
    protected boolean crossRecipeSchedulerActive = false;

    // Cached last successful recipe for "same recipe first" strategy
    @Nullable
    protected Recipe lastCrossRecipe;

    public MultiblockRecipeLogic(RecipeMapMultiblockController tileEntity) {
        super(tileEntity, tileEntity.recipeMap);
    }

    public MultiblockRecipeLogic(RecipeMapMultiblockController tileEntity, boolean hasPerfectOC) {
        super(tileEntity, tileEntity.recipeMap, hasPerfectOC);
    }

    /**
     * General-purpose constructor for any MetaTileEntity that implements {@link IRecipeMapHolder}.
     * This enables ParametricMultiblockController subclasses to use MultiblockRecipeLogic
     * without inheriting from RecipeMapMultiblockController.
     *
     * @param tileEntity the MTE that also implements IRecipeMapHolder
     * @param recipeMap  the recipe map to use
     */
    public <T extends MetaTileEntity & IRecipeMapHolder> MultiblockRecipeLogic(T tileEntity,
                                                                               RecipeMap<?> recipeMap) {
        super(tileEntity, recipeMap);
    }

    /**
     * Returns the controller's currently selected recipe map before any per-input routing is applied.
     * Controllers whose map is determined by runtime state may override this without changing the
     * generic bound-input routing logic.
     */
    @Nullable
    protected RecipeMap<?> getConfiguredRecipeMap() {
        if (metaTileEntity instanceof IMultipleRecipeMaps) {
            return ((IMultipleRecipeMaps) metaTileEntity).getCurrentRecipeMap();
        }
        return super.getRecipeMap();
    }

    @Nullable
    protected RecipeMap<?> getRecipeMapForInput(IItemHandler input) {
        if (!(input instanceof IRecipeMapBoundInput) || !(metaTileEntity instanceof IMultipleRecipeMaps)) {
            return getConfiguredRecipeMap();
        }
        IMultipleRecipeMaps controller = (IMultipleRecipeMaps) metaTileEntity;
        IRecipeMapBoundInput boundInput = (IRecipeMapBoundInput) input;
        if (!controller.supportsRecipeMapPatternRouting()) {
            RecipeMap<?> currentMap = getConfiguredRecipeMap();
            String boundMapName = boundInput.getBoundRecipeMapName();
            if (boundMapName == null ||
                    (currentMap != null && boundMapName.equals(currentMap.getUnlocalizedName()))) {
                return currentMap;
            }
            return null;
        }

        String mapName = boundInput.getBoundRecipeMapName();
        if (mapName == null) return null;
        for (RecipeMap<?> recipeMap : controller.getAvailableRecipeMaps()) {
            if (recipeMap != null && mapName.equals(recipeMap.getUnlocalizedName())) return recipeMap;
        }
        return null;
    }

    @Nullable
    protected Recipe findRecipe(@Nullable RecipeMap<?> recipeMap, long maxVoltage,
                                IItemHandlerModifiable inputs, IMultipleTankHandler fluidInputs) {
        if (recipeMap == null || !isRecipeMapValid(recipeMap)) return null;
        if (getLockedRecipe() != null) {
            return matchLockedRecipe(recipeMap, maxVoltage, inputs, fluidInputs);
        }
        // The Mixin slice permits only the locked branch's ARETURN before the native lookup.
        CircuitIntent intent = circuitOrders.forScope(inputs, fluidInputs);
        Recipe recipe = intent == CircuitIntent.UNMANAGED ? recipeMap.findRecipe(maxVoltage, inputs, fluidInputs) :
                (intent == null ? null : CircuitOrders.find(recipeMap, maxVoltage, inputs, fluidInputs, intent));
        return recipe;
    }

    @Override
    public void update() {}

    public void updateWorkable() {
        if (this.metaTileEntity instanceof MultiblockWithDisplayBase) {
            setEnergyEfficiency(((MultiblockWithDisplayBase) this.metaTileEntity).getFluxContaminationPenalty());
        }
        super.update();
    }

    @Override
    protected void outputRecipeOutputs() {
        if (this.metaTileEntity instanceof MultiblockWithDisplayBase) {
            MultiblockWithDisplayBase controller = (MultiblockWithDisplayBase) this.metaTileEntity;
            double loss = controller.getFluxOutputLoss();
            if (loss > 0.0D) {
                for (ItemStack stack : this.itemOutputs) {
                    if (stack.isEmpty()) {
                        continue;
                    }
                    int count = (int) Math.floor(stack.getCount() * (1.0D - loss));
                    stack.setCount(Math.max(0, count));
                }
            }
        }
        super.outputRecipeOutputs();
    }

    /**
     * 控制并行是否将电力需求乘以并行数。
     * {@link #overclockAndStartSlot}。
     */
    protected boolean shouldParallelMultiplyPower() {
        return true;
    }

    public int getUserOverclockTier() {
        return settings.overclockTier;
    }

    public int getEffectiveOverclockTier() {
        return isAllowOverclocking() ? settings.effectiveTier(getOverclockForTier(getMaximumOverclockVoltage())) : 0;
    }

    public void setUserOverclockTier(int tier) {
        if (tier < -1 || tier > GTValues.MAX_TRUE || tier == settings.overclockTier) return;
        settings.overclockTier = tier;
        onRunSettingsChanged();
    }

    public int getUserParallelLimit() {
        return settings.parallelLimit;
    }

    public void setUserParallelLimit(int limit) {
        int max = getParallelLimit();
        if (metaTileEntity instanceof GCYMRecipeMapMultiblockController || limit < 0 ||
                limit > max || (limit > 0 && max <= 1) || limit == settings.parallelLimit) return;
        settings.parallelLimit = limit;
        onRunSettingsChanged();
    }

    public boolean isSubTickOverclockingEnabled() {
        return settings.subTickOverclocking;
    }

    public void setSubTickOverclockingEnabled(boolean enabled) {
        if (settings.subTickOverclocking == enabled) return;
        settings.subTickOverclocking = enabled;
        onRunSettingsChanged();
    }

    /**
     * Whether this logic's overclocking can be switched between sub-tick and standard mode.
     * Overriders that always use standard overclocking must return {@code false}.
     */
    public boolean supportsSubTickOverclocking() {
        return true;
    }

    public void onRunSettingsChanged() {
        resetInvalidatedInputs();
        isOutputsFull = false;
        metaTileEntity.markDirty();
    }

    private int getConfiguredParallelLimit() {
        return Math.max(1, limitNewParallel(getParallelLimit()));
    }

    public long getPowerBudgetForDisplay() {
        return getTotalPowerBudget();
    }

    public int getTotalParallelLimit() {
        return MultiblockRunSettings.totalParallel(getConfiguredParallelLimit(), Math.max(1, getThreadLimit()),
                isCrossRecipeParallelEnabled());
    }

    @Override
    protected int limitNewParallel(int available) {
        return settings.limitParallel(available);
    }

    @Override
    protected int limitOverclocks(int available, long singleEUt) {
        if (settings.overclockTier < 0) return available;
        return settings.limitOverclocks(available, GTUtility.getOCTierByVoltage(singleEUt));
    }

    @Override
    public void copyUserSettingsFrom(@NotNull AbstractRecipeLogic other) {
        if (other == this) return;
        if (other instanceof MultiblockRecipeLogic source) {
            settings.copyFrom(source.settings, metaTileEntity instanceof GCYMRecipeMapMultiblockController);
        }
        super.copyUserSettingsFrom(other);
    }

    // ==================== Cross-Recipe Parallel Scheduler Integration ====================

    /**
     * @return the cross-recipe parallel scheduler, creating it lazily if needed
     */
    @NotNull
    protected CrossRecipeParallelScheduler getOrCreateScheduler() {
        if (crossRecipeScheduler == null) {
            crossRecipeScheduler = new CrossRecipeParallelScheduler(getParallelLimit());
        }
        crossRecipeScheduler.setMaxVoltage(getMaximumOverclockVoltage());
        crossRecipeScheduler.setTotalPowerBudget(getTotalPowerBudget());

        int threads = Math.max(1, getThreadLimit());
        int parallel = getConfiguredParallelLimit();
        boolean crossRecipe = isCrossRecipeParallelEnabled();
        boolean threaded = !crossRecipe && threads > 1;

        crossRecipeScheduler.setParallelLimit(MultiblockRunSettings.totalParallel(parallel, threads, crossRecipe));
        crossRecipeScheduler.setMaxSlots(crossRecipe ? 0 : threads);
        crossRecipeScheduler.setPerSlotParallelCap(threaded ? parallel : 0);
        return crossRecipeScheduler;
    }

    /**
     * Calculates the total power budget by directly summing each energy container's
     * voltage × amperage without any tier compression.
     *
     * @return the total power budget in EU/t
     */
    protected long getTotalPowerBudget() {
        IEnergyContainer energyContainer = getEnergyContainer();
        if (energyContainer instanceof EnergyContainerList) {
            long voltage;
            long amperage;
            if (energyContainer.getInputVoltage() > energyContainer.getOutputVoltage()) {
                voltage = energyContainer.getInputVoltage();
                amperage = energyContainer.getInputAmperage();
            } else {
                voltage = energyContainer.getOutputVoltage();
                amperage = energyContainer.getOutputAmperage();
            }
            return MultiblockSchedulerMath.totalPowerBudget(voltage, amperage);
        }
        long voltage = Math.max(energyContainer.getInputVoltage(), energyContainer.getOutputVoltage());
        long amperage = Math.max(energyContainer.getInputAmperage(), energyContainer.getOutputAmperage());
        return MultiblockSchedulerMath.totalPowerBudget(voltage, Math.max(1L, amperage));
    }

    /**
     * Whether the parallel scheduler drives this machine's progress instead of the plain single-recipe path.
     *
     * @return true if progress and energy are managed by the scheduler
     */
    public boolean usesParallelScheduler() {
        return getParallelLimit() > 1 || getThreadLimit() > 1 || isCrossRecipeParallelEnabled();
    }

    @Nullable
    public CrossRecipeParallelScheduler getCrossRecipeScheduler() {
        return crossRecipeScheduler;
    }

    @Override
    protected void updateRecipeProgress() {
        boolean runScheduler = crossRecipeSchedulerActive ||
                (usesParallelScheduler() && crossRecipeScheduler != null && crossRecipeScheduler.hasActiveSlots());
        if (!runScheduler) {
            super.updateRecipeProgress();
            return;
        }

        CrossRecipeParallelScheduler scheduler = getOrCreateScheduler();
        IMultipleTankHandler outputTank = getOutputTank();

        int completedParallel = scheduler.tickSlots(
                getOutputInventory(),
                outputTank,
                (amount, simulate) -> drawEnergy(amount, simulate),
                metaTileEntity.canVoidRecipeItemOutputs(),
                metaTileEntity.canVoidRecipeFluidOutputs(),
                getRecipeConditions(),
                (fluids, simulate) -> {
                    if (simulate) {
                        return checkOutputFluidSpace(fluids, outputTank);
                    }
                    commitFluidOutputs(fluids, outputTank);
                    return true;
                }
        );
        if (completedParallel > 0) {
            onCrossRecipeSlotsCompleted(completedParallel);
        }

        this.hasNotEnoughEnergy = scheduler.isHasNotEnoughEnergy();
        if (this.hasNotEnoughEnergy) {
            setRecipeFailure(getPowerFailureCode());
        } else if (scheduler.hasWorkingSlots() || completedParallel > 0) {
            clearRecipeFailure();
        }

        if (usesParallelScheduler() && scheduler.canAcceptMoreRecipes()) {
            refillScheduler(scheduler);
        }

        this.recipeEUt = scheduler.getTotalEnergyConsumption();
        this.parallelRecipesPerformed = scheduler.getTotalParallelCount();

        if (!scheduler.hasActiveSlots()) {
            crossRecipeSchedulerActive = false;
            this.isPaused = false;
            this.canRecipeProgress = true;
            this.progressTime = 0;
            setMaxProgress(0);
            this.recipeEUt = 0;
            this.parallelRecipesPerformed = 0;
            this.wasActiveAndNeedsUpdate = true;
        } else {
            crossRecipeSchedulerActive = true;
            this.isPaused = !this.hasNotEnoughEnergy && !scheduler.hasWorkingSlots();
            this.progressTime = 1;
        }
    }

    protected static final class AllocationBudget {

        long remainingBasePower;
        int remainingParallel;
        boolean exhausted;
        final List<SlotAllocation> allocations = new ArrayList<>();
        final Set<Recipe> allAllocatedRecipes = new ReferenceOpenHashSet<>();
        final Set<IItemHandlerModifiable> allocatedPublicBuses = new ReferenceOpenHashSet<>();
        final Set<IItemHandlerModifiable> conditionBlockedPublicBuses = new ReferenceOpenHashSet<>();
        final Set<IItemHandlerModifiable> failedPublicBuses = new ReferenceOpenHashSet<>();
        final Set<Recipe> allocatedPublicRecipes = new ReferenceOpenHashSet<>();

        AllocationBudget(long remainingBasePower, int remainingParallel) {
            this.remainingBasePower = remainingBasePower;
            this.remainingParallel = remainingParallel;
        }
    }

    /**
     * Dispatches scheduler slot filling based on distinct mode and active color channels.
     */
    protected void refillScheduler(@NotNull CrossRecipeParallelScheduler scheduler) {
        fillScheduler(scheduler, getHatchColorsMask(), shouldUseDistinctInputBuses(), false);
    }

    /**
     * Unified two-phase scheduler fill across combined/distinct and color/no-color modes.
     */
    protected int fillScheduler(@NotNull CrossRecipeParallelScheduler scheduler,
                                short mask,
                                boolean distinct,
                                boolean skipInvalidated) {
        long totalPowerBudget = scheduler.getRemainingPowerBudget();
        AllocationBudget budget = new AllocationBudget(totalPowerBudget, scheduler.getRemainingParallelBudget());

        if (distinct) {
            if (mask != 0) {
                for (int color : getChannelOrder(mask)) {
                    if (budget.remainingParallel <= 0 || budget.remainingBasePower <= 0) {
                        budget.exhausted = true;
                        break;
                    }
                    List<IItemHandlerModifiable> channelBuses = getInputBusesForColor(color);
                    if (channelBuses.isEmpty()) continue;
                    collectDistinctSchedulerAllocations(scheduler, channelBuses, getInputTankForColor(color),
                            color, skipInvalidated, budget, new ReferenceOpenHashSet<>());
                    if (budget.exhausted) break;
                }
                if (skipInvalidated && !budget.exhausted) {
                    invalidateFailedPublicBuses(budget.failedPublicBuses, budget.allocatedPublicBuses,
                            budget.conditionBlockedPublicBuses, invalidatedInputList);
                }
            } else {
                collectDistinctSchedulerAllocations(scheduler, getInputBuses(), null, UNTRACKED_CHANNEL,
                        skipInvalidated, budget, new ReferenceOpenHashSet<>());
            }
        } else {
            RecipeMap<?> recipeMap = getRecipeMap();
            if (recipeMap == null) return 0;
            if (mask != 0) {
                IItemHandlerModifiable publicInventory = new ItemHandlerList(getInputBusesForColor(NO_CHANNEL));
                IMultipleTankHandler publicFluids = getInputTankForColor(NO_CHANNEL);
                for (int color : getChannelOrder(mask)) {
                    if (budget.remainingParallel <= 0 || budget.remainingBasePower <= 0) break;
                    IItemHandlerModifiable channelInventory = new ItemHandlerList(getInputBusesForColor(color));
                    collectSchedulerAllocations(scheduler, recipeMap, channelInventory, getInputTankForColor(color),
                            publicInventory, publicFluids, color, budget);
                    if (budget.exhausted) break;
                }
            } else {
                collectSchedulerAllocations(scheduler, recipeMap, getInputInventory(), getInputTank(),
                        null, null, UNTRACKED_CHANNEL, budget);
            }
        }

        return distributeAndOverclock(budget.allocations, totalPowerBudget, scheduler);
    }

    static void invalidateFailedPublicBuses(@NotNull Set<IItemHandlerModifiable> failedPublicBuses,
                                            @Nullable Set<IItemHandlerModifiable> allocatedPublicBuses,
                                            @Nullable Set<IItemHandlerModifiable> protectedPublicBuses,
                                            @NotNull List<IItemHandlerModifiable> invalidatedInputList) {
        for (IItemHandlerModifiable bus : failedPublicBuses) {
            if ((allocatedPublicBuses == null || !allocatedPublicBuses.contains(bus)) &&
                    (protectedPublicBuses == null || !protectedPublicBuses.contains(bus)) &&
                    !invalidatedInputList.contains(bus)) {
                invalidatedInputList.add(bus);
            }
        }
    }

    private void collectDistinctSchedulerAllocations(@NotNull CrossRecipeParallelScheduler scheduler,
                                                     @NotNull List<IItemHandlerModifiable> buses,
                                                     @Nullable IMultipleTankHandler channelFluids,
                                                     int colorChannel,
                                                     boolean skipInvalidated,
                                                     @NotNull AllocationBudget budget,
                                                     @NotNull Set<Recipe> channelUsedRecipes) {
        for (IItemHandlerModifiable bus : buses) {
            if (budget.remainingParallel <= 0 || budget.remainingBasePower <= 0) {
                budget.exhausted = true;
                break;
            }
            if (skipInvalidated && invalidatedInputList.contains(bus)) continue;

            boolean isPublicBus = colorChannel != UNTRACKED_CHANNEL && colorIndexOf(bus) < 0;
            if (isPublicBus && budget.allocatedPublicBuses.contains(bus)) continue;

            RecipeMap<?> recipeMap = getRecipeMapForInput(bus);
            if (recipeMap == null) {
                if (skipInvalidated) {
                    invalidatedInputList.add(bus);
                }
                continue;
            }

            IMultipleTankHandler busFluidTank = channelFluids == null
                    ? getInputTank(bus)
                    : getBusFluidsInChannel(bus, channelFluids);
            boolean foundFromBus = false;
            boolean skippedDuplicate = false;
            boolean blockedByCondition = false;

            this.routedRecipeMap = recipeMap;
            try {
                Recipe recipe = findRecipe(recipeMap, budget.remainingBasePower, bus, busFluidTank);
                if (recipe != null) {
                    if (colorChannel == NO_CHANNEL && budget.allAllocatedRecipes.contains(recipe)) {
                        skippedDuplicate = true;
                    } else if (!checkRecipe(recipe, bus, busFluidTank)) {
                        blockedByCondition = true;
                    } else if (!channelUsedRecipes.add(recipe)) {
                        skippedDuplicate = true;
                    } else if (tryAllocateSlot(scheduler, recipe, recipeMap, bus, busFluidTank,
                            null, null, colorChannel, isPublicBus, budget, null)) {
                        foundFromBus = true;
                        this.previousDistinctRecipeMap = recipeMap;
                    } else if (budget.exhausted) {
                        break;
                    }
                }
            } finally {
                this.routedRecipeMap = null;
            }

            if (!foundFromBus && skipInvalidated) {
                if (blockedByCondition || skippedDuplicate) {
                    if (isPublicBus) {
                        budget.conditionBlockedPublicBuses.add(bus);
                    }
                } else if (isPublicBus) {
                    budget.failedPublicBuses.add(bus);
                } else {
                    invalidatedInputList.add(bus);
                }
            }
        }
    }

    private static boolean isPublicSharedRecipe(@NotNull Recipe recipe,
                                                @Nullable IItemHandlerModifiable publicInventory,
                                                @Nullable IMultipleTankHandler publicFluids) {
        return publicInventory != null && publicFluids != null &&
                recipe.matches(false, publicInventory, publicFluids);
    }

    private boolean canUseCombinedCandidate(@NotNull Recipe recipe,
                                            @NotNull RecipeMap<?> recipeMap,
                                            @NotNull IItemHandlerModifiable importInventory,
                                            @NotNull IMultipleTankHandler importFluids,
                                            @Nullable IItemHandlerModifiable publicInventory,
                                            @Nullable IMultipleTankHandler publicFluids,
                                            @NotNull AllocationBudget budget,
                                            @NotNull Set<Recipe> channelUsedRecipes) {
        return recipeMap.ownsRecipe(recipe) &&
                !channelUsedRecipes.contains(recipe) &&
                !(isPublicSharedRecipe(recipe, publicInventory, publicFluids) &&
                        budget.allocatedPublicRecipes.contains(recipe)) &&
                recipe.getEUt() <= budget.remainingBasePower &&
                circuitOrders.allows(recipe, importInventory, importFluids) &&
                recipe.matches(false, importInventory, importFluids) &&
                checkRecipe(recipe, importInventory, importFluids);
    }

    private boolean tryAllocateSlot(@NotNull CrossRecipeParallelScheduler scheduler,
                                    @NotNull Recipe recipe,
                                    @NotNull RecipeMap<?> recipeMap,
                                    @NotNull IItemHandlerModifiable importInventory,
                                    @NotNull IMultipleTankHandler importFluids,
                                    @Nullable IItemHandlerModifiable publicInventory,
                                    @Nullable IMultipleTankHandler publicFluids,
                                    int colorChannel,
                                    boolean trackPublicBus,
                                    @NotNull AllocationBudget budget,
                                    @Nullable Set<Recipe> channelUsedRecipes) {
        RecipeSlot slot = scheduler.acquireSlot();
        if (slot == null) {
            budget.exhausted = true;
            return false;
        }
        SlotAllocation alloc = allocateSlotParallel(slot, recipe, recipeMap,
                importInventory, importFluids, budget.remainingBasePower, budget.remainingParallel,
                scheduler.getPerSlotParallelCap());
        if (alloc == null) {
            scheduler.releaseSlot(slot);
            return false;
        }
        alloc.colorChannel = colorChannel;
        budget.allocations.add(alloc);
        budget.allAllocatedRecipes.add(recipe);
        if (trackPublicBus) {
            budget.allocatedPublicBuses.add(importInventory);
        } else if (isPublicSharedRecipe(recipe, publicInventory, publicFluids)) {
            budget.allocatedPublicRecipes.add(recipe);
        }
        if (channelUsedRecipes != null) {
            channelUsedRecipes.add(recipe);
        }
        budget.remainingBasePower -= alloc.basePowerDemand;
        budget.remainingParallel -= alloc.inputParallel;
        this.previousRecipe = recipe;
        this.lastCrossRecipe = recipe;
        return true;
    }

    private void collectSchedulerAllocations(@NotNull CrossRecipeParallelScheduler scheduler,
                                             @NotNull RecipeMap<?> recipeMap,
                                             @NotNull IItemHandlerModifiable importInventory,
                                             @NotNull IMultipleTankHandler importFluids,
                                             @Nullable IItemHandlerModifiable publicInventory,
                                             @Nullable IMultipleTankHandler publicFluids,
                                             int colorChannel,
                                             @NotNull AllocationBudget budget) {
        if (budget.remainingParallel <= 0 || budget.remainingBasePower <= 0) return;

        Set<Recipe> channelUsedRecipes = new ReferenceOpenHashSet<>();
        if (colorChannel == NO_CHANNEL) {
            channelUsedRecipes.addAll(budget.allAllocatedRecipes);
        }

        Recipe locked = getLockedRecipe();
        if (locked != null) {
            if (canUseCombinedCandidate(locked, recipeMap, importInventory, importFluids,
                    publicInventory, publicFluids, budget, channelUsedRecipes)) {
                tryAllocateSlot(scheduler, locked, recipeMap, importInventory, importFluids,
                        publicInventory, publicFluids, colorChannel, false, budget, channelUsedRecipes);
            }
            return;
        }

        // Phase 1a: Try cached recipe first (fast path, avoids full recipe search)
        if (lastCrossRecipe != null && canUseCombinedCandidate(lastCrossRecipe, recipeMap, importInventory,
                importFluids, publicInventory, publicFluids, budget, channelUsedRecipes)) {
            if (tryAllocateSlot(scheduler, lastCrossRecipe, recipeMap, importInventory, importFluids,
                    publicInventory, publicFluids, colorChannel, false, budget, channelUsedRecipes) &&
                    isRecipeLockEnable()) {
                return;
            }
            if (budget.exhausted) return;
        }

        // Phase 1b: Use RecipeIterator to find all distinct recipes in one pass
        if (budget.remainingParallel <= 0 || budget.remainingBasePower <= 0) return;

        List<ItemStack> filteredItems = collectNonEmptyItems(importInventory);
        List<FluidStack> filteredFluids = collectNonEmptyFluids(importFluids);
        CircuitIntent intent = circuitOrders.forScope(importInventory, importFluids);
        if (intent == null) return;
        final long powerBudgetSnapshot = budget.remainingBasePower;
        RecipeIterator iterator = recipeMap.findRecipeIterator(filteredItems, filteredFluids,
                recipe -> recipe.getEUt() <= powerBudgetSnapshot && intent.matches(recipe) &&
                        !channelUsedRecipes.contains(recipe) &&
                        !(isPublicSharedRecipe(recipe, publicInventory, publicFluids) &&
                                budget.allocatedPublicRecipes.contains(recipe)) &&
                        recipe.matches(false, importInventory, importFluids));
        if (iterator == null) return;

        for (Recipe excluded : channelUsedRecipes) {
            iterator.exclude(excluded);
        }
        for (Recipe excluded : budget.allocatedPublicRecipes) {
            iterator.exclude(excluded);
        }

        while (iterator.hasNext() && budget.remainingParallel > 0 && budget.remainingBasePower > 0) {
            Recipe recipe = iterator.next();
            if (recipe == null || !channelUsedRecipes.add(recipe)) continue;
            if ((isPublicSharedRecipe(recipe, publicInventory, publicFluids) &&
                    budget.allocatedPublicRecipes.contains(recipe)) ||
                    !checkRecipe(recipe, importInventory, importFluids)) {
                iterator.exclude(recipe);
                continue;
            }

            boolean allocated = tryAllocateSlot(scheduler, recipe, recipeMap, importInventory, importFluids,
                    publicInventory, publicFluids, colorChannel, false, budget, null);
            if (budget.exhausted) break;
            if (allocated && isRecipeLockEnable()) break;
            iterator.exclude(recipe);
        }
    }

    @NotNull
    private static List<ItemStack> collectNonEmptyItems(@NotNull IItemHandlerModifiable inventory) {
        int slots = inventory.getSlots();
        List<ItemStack> items = new ArrayList<>(slots);
        for (int i = 0; i < slots; i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                items.add(stack);
            }
        }
        return items;
    }

    @NotNull
    private static List<FluidStack> collectNonEmptyFluids(@NotNull IMultipleTankHandler fluids) {
        int tanks = fluids.getTanks();
        List<FluidStack> result = new ArrayList<>(tanks);
        for (int i = 0; i < tanks; i++) {
            FluidStack stack = fluids.getTankAt(i).getFluid();
            if (stack != null && stack.amount != 0) {
                result.add(stack);
            }
        }
        return result;
    }

    // ==================== Two-Phase Slot Setup (Parallel-first, then Overclock) ====================

    protected static class SlotAllocation {

        final RecipeSlot slot;
        final Recipe trimmed;
        final RecipeMap<?> recipeMap;
        final IItemHandlerModifiable importInventory;
        final IMultipleTankHandler importFluids;

        final long baseEUt;
        final int baseDuration;
        int inputParallel;
        long basePowerDemand;
        int colorChannel = UNTRACKED_CHANNEL;

        SlotAllocation(@NotNull RecipeSlot slot, @NotNull Recipe trimmed, @NotNull RecipeMap<?> recipeMap,
                       @NotNull IItemHandlerModifiable importInventory, @NotNull IMultipleTankHandler importFluids,
                       long baseEUt, int baseDuration, int inputParallel) {
            this.slot = slot;
            this.trimmed = trimmed;
            this.recipeMap = recipeMap;
            this.importInventory = importInventory;
            this.importFluids = importFluids;
            this.baseEUt = baseEUt;
            this.baseDuration = baseDuration;
            this.inputParallel = inputParallel;
            this.basePowerDemand = MultiblockSchedulerMath.saturatingMultiply(baseEUt, inputParallel);
        }
    }

    /**
     * Phase 1: Allocates parallel count for a recipe without performing overclocking or consuming inputs.
     * Precondition: {@link #checkRecipe} (including {@link #canStartConditions}) has already passed.
     */
    @Nullable
    protected SlotAllocation allocateSlotParallel(@NotNull RecipeSlot slot,
                                                  @NotNull Recipe recipe,
                                                  @NotNull RecipeMap<?> recipeMap,
                                                  @NotNull IItemHandlerModifiable importInventory,
                                                  @NotNull IMultipleTankHandler importFluids,
                                                  long remainingBasePower,
                                                  int maxParallelBudget,
                                                  int perSlotParallelCap) {
        Recipe trimmed = Recipe.trimRecipeOutputs(recipe, recipeMap, metaTileEntity.getItemOutputLimit(),
                metaTileEntity.getFluidOutputLimit());
        if (trimmed == null) return null;

        long baseEUt = trimmed.getEUt();
        int baseDuration = trimmed.getDuration();
        if (remainingBasePower < baseEUt) return null;

        int effectiveParallelLimit = Math.min(
                Math.max(1, limitNewParallel(getEffectiveParallelLimit(trimmed, importInventory, importFluids))),
                Math.max(1, getMaxRecipeOperations(trimmed)));
        int maxInputParallel = MultiblockSchedulerMath.allocateInputParallel(
                maxParallelBudget, effectiveParallelLimit, perSlotParallelCap,
                remainingBasePower, baseEUt, shouldParallelMultiplyPower());
        if (maxInputParallel <= 0) return null;

        int inputParallel = ParallelLogic.getMaxRecipeMultiplier(
                trimmed, importInventory, importFluids, maxInputParallel);
        if (inputParallel == 0) return null;

        int outputParallel = limitOutputParallel(trimmed, getOutputInventory(), getOutputTank(),
                inputParallel,
                metaTileEntity.canVoidRecipeItemOutputs(),
                metaTileEntity.canVoidRecipeFluidOutputs());
        if (outputParallel == 0) {
            this.isOutputsFull = true;
            setRecipeFailure(RecipeFailureCode.OUTPUT_FULL);
            return null;
        }

        SlotAllocation alloc = new SlotAllocation(slot, trimmed, recipeMap, importInventory, importFluids,
                baseEUt, baseDuration, outputParallel);
        if (!shouldParallelMultiplyPower()) {
            alloc.basePowerDemand = baseEUt;
        }
        return alloc;
    }

    /**
     * Phase 2: Performs overclocking, consumes inputs, and starts the slot.
     */
    protected boolean overclockAndStartSlot(@NotNull SlotAllocation alloc, long ocPowerBudget) {
        return overclockAndStartSlot(alloc, ocPowerBudget, true);
    }

    private boolean overclockAndStartSlot(@NotNull SlotAllocation alloc, long ocPowerBudget,
                                          boolean recheckConditions) {
        Recipe trimmed = alloc.trimmed;
        long baseEUt = alloc.baseEUt;
        int baseDuration = alloc.baseDuration;
        int inputParallel = alloc.inputParallel;

        long totalBaseEUt = shouldParallelMultiplyPower()
                ? MultiblockSchedulerMath.saturatingMultiply(baseEUt, inputParallel)
                : baseEUt;
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        long maxOCVoltage = shouldParallelMultiplyPower() ? ocPowerBudget : getMaximumOverclockVoltage();
        int count = limitOverclocks(getNumberOfOCs(baseEUt), baseEUt);
        runOverclockPipeline(trimmed, totalBaseEUt, baseDuration, count,
                maxOCVoltage, params, result);

        long overclockedEUt = result.eut();
        int overclockedDuration = result.duration();
        int maxOps = Math.max(1, getMaxRecipeOperations(trimmed));
        inputParallel = Math.min(inputParallel, maxOps);
        int rawSubTickParallel = Math.max(1, result.parallel());
        int maxSubTickByOps = Math.max(1, maxOps / inputParallel);
        int subTickParallel = Math.min(rawSubTickParallel, maxSubTickByOps);

        long plannedTotalOperations = (long) inputParallel * subTickParallel;
        long plannedSlotEUt = subTickParallel < rawSubTickParallel
                ? saturatingMultiply(overclockedEUt, subTickParallel)
                : (result.parallelEUt() > 0 ? result.parallelEUt() : overclockedEUt);

        if (shouldParallelMultiplyPower() && plannedSlotEUt > ocPowerBudget) {
            int oldParallel = inputParallel;
            long prevOverclockedEUt = overclockedEUt;
            long perParallelEUt = Math.max(1L, plannedSlotEUt / oldParallel);
            inputParallel = MultiblockSchedulerMath.shrinkParallelForPowerBudget(
                    oldParallel, perParallelEUt, ocPowerBudget);
            if (inputParallel <= 0) return false;
            overclockedEUt = MultiblockSchedulerMath.recomputeOverclockedEUt(
                    overclockedEUt, oldParallel, inputParallel, subTickParallel, ocPowerBudget);
            if ((prevOverclockedEUt > 0L || baseEUt > 0L) && overclockedEUt <= 0L) {
                return false;
            }
            plannedTotalOperations = (long) inputParallel * subTickParallel;
        }

        IItemHandlerModifiable outputInventory = getOutputInventory();
        IMultipleTankHandler outputTank = getOutputTank();
        boolean voidItems = metaTileEntity.canVoidRecipeItemOutputs();
        boolean voidFluids = metaTileEntity.canVoidRecipeFluidOutputs();

        int maximumPlannedOperations = saturatingOperationCount(plannedTotalOperations);
        int availableOperations = ParallelLogic.getMaxRecipeMultiplier(trimmed, alloc.importInventory,
                alloc.importFluids, maximumPlannedOperations);
        int subTickGroups = Math.min(subTickParallel, availableOperations / inputParallel);
        if (subTickGroups <= 0) return false;

        int outputOperations = limitOutputParallel(trimmed, outputInventory, outputTank,
                saturatingOperationCount((long) inputParallel * subTickGroups), voidItems, voidFluids);
        subTickGroups = Math.min(subTickGroups, outputOperations / inputParallel);
        if (subTickGroups <= 0) {
            this.isOutputsFull = true;
            setRecipeFailure(RecipeFailureCode.OUTPUT_FULL);
            return false;
        }

        int totalParallelBasis = saturatingOperationCount((long) inputParallel * subTickGroups);
        int finalParallel = inputParallel;
        long totalSlotEUt = saturatingMultiply(overclockedEUt, subTickGroups);

        // Single-pass batch sizing (no binary search or repeated output-tank rebuilds)
        int batchMultiplier = 1;
        if (isBatchEnable() && canBatchRecipe(trimmed) && totalParallelBasis < maxOps &&
                overclockedDuration <= 64 && overclockedDuration > 0) {
            int maxBatch = Math.min(128 / overclockedDuration, Math.max(1, maxOps / totalParallelBasis));
            if (maxBatch > 1) {
                int maxNeeded = saturatingOperationCount((long) totalParallelBasis * maxBatch);
                int inputCap = ParallelLogic.getMaxRecipeMultiplier(
                        trimmed, alloc.importInventory, alloc.importFluids, maxNeeded);
                if (inputCap >= totalParallelBasis * 2L) {
                    int outputCap = limitOutputParallel(trimmed, outputInventory, outputTank,
                            inputCap, voidItems, voidFluids);
                    batchMultiplier = Math.max(1, Math.min(maxBatch, outputCap / totalParallelBasis));
                }
            }
        }

        int totalOperations = saturatingOperationCount((long) totalParallelBasis * batchMultiplier);
        int finalDuration = steamHeatingDuration(alloc.recipeMap, trimmed, totalOperations, totalSlotEUt,
                overclockedDuration * batchMultiplier);
        if (finalDuration < 0) {
            setRecipeFailure(getPowerFailureCode());
            return false;
        }

        if (!canStartCrossRecipeSlot(totalSlotEUt)) return false;
        if (recheckConditions && !canStartConditions(trimmed, alloc.importInventory, alloc.importFluids)) {
            return false;
        }

        if (!circuitOrders.allows(trimmed, alloc.importInventory, alloc.importFluids) ||
                !consumeRecipeInputs(trimmed, alloc.importInventory, alloc.importFluids, totalOperations)) {
            return false;
        }
        circuitOrders.releaseConsumed();
        this.metaTileEntity.addNotifiedInput(alloc.importInventory);
        this.isOutputsFull = false;

        int recipeTier = GTUtility.getTierByVoltage(baseEUt);
        int machineTier = getOverclockForTier(getMaximumOverclockVoltage());
        List<ItemStack> itemOutputs = copyRegularItemOutputs(trimmed, recipeTier, machineTier, alloc.recipeMap,
                totalOperations);
        List<FluidStack> fluidOutputs = trimmed.getResultFluidOutputs(recipeTier, machineTier, alloc.recipeMap,
                totalOperations);

        String recipeDisplayName = getRecipeDisplayName(trimmed, alloc.recipeMap, itemOutputs, fluidOutputs);
        alloc.slot.startRecipe(trimmed, finalDuration, totalSlotEUt, itemOutputs, fluidOutputs, finalParallel,
                totalOperations, recipeDisplayName, alloc.basePowerDemand);
        List<IRecipeCondition> conditions = getRecipeConditions();
        if (!conditions.isEmpty()) {
            RecipeExecutionContext ctx = RecipeExecutionContext.forSlot(
                    alloc.slot, alloc.importInventory, alloc.importFluids);
            for (IRecipeCondition condition : conditions) {
                condition.onRecipeStart(ctx);
            }
        }
        return true;
    }

    private static int saturatingOperationCount(long operations) {
        return MultiblockSchedulerMath.saturatingOperationCount(operations);
    }

    private static long saturatingMultiply(long value, int multiplier) {
        return MultiblockSchedulerMath.saturatingMultiply(value, multiplier);
    }

    protected boolean canStartCrossRecipeSlot(long candidateEUt) {
        if (candidateEUt <= 0) {
            return true;
        }
        long runningEUt = crossRecipeScheduler == null ? 0L : crossRecipeScheduler.getTotalScheduledEUt();
        long totalEUt = saturatingAdd(runningEUt, candidateEUt);
        if (drawEnergy(totalEUt, true)) {
            this.hasNotEnoughEnergy = false;
            return true;
        }
        this.hasNotEnoughEnergy = true;
        setRecipeFailure(getPowerFailureCode());
        return false;
    }

    private static long saturatingAdd(long left, long right) {
        return RecipeLogicMath.saturatedAdd(left, right);
    }

    protected int distributeAndOverclock(@NotNull List<SlotAllocation> allocations,
                                         long totalPowerBudget,
                                         @NotNull CrossRecipeParallelScheduler scheduler) {
        if (allocations.isEmpty()) return 0;

        long totalBaseDemand = 0L;
        for (SlotAllocation alloc : allocations) {
            totalBaseDemand = RecipeLogicMath.saturatedAdd(totalBaseDemand, alloc.basePowerDemand);
        }
        long surplusPower = totalPowerBudget > totalBaseDemand ? totalPowerBudget - totalBaseDemand : 0L;

        int started = 0;
        for (int i = 0; i < allocations.size(); i++) {
            SlotAllocation alloc = allocations.get(i);
            long ocBudget;
            if (totalBaseDemand > 0L) {
                long share = (long) ((double) surplusPower * alloc.basePowerDemand / totalBaseDemand);
                ocBudget = RecipeLogicMath.saturatedAdd(alloc.basePowerDemand, share);
            } else {
                ocBudget = Math.max(0L, totalPowerBudget) / allocations.size();
            }
            ocBudget = Math.max(ocBudget, alloc.basePowerDemand);

            if (overclockAndStartSlot(alloc, ocBudget, i > 0)) {
                started++;
                if (alloc.colorChannel != UNTRACKED_CHANNEL) {
                    this.lastColorChannel = alloc.colorChannel;
                }
            } else {
                scheduler.releaseSlot(alloc.slot);
            }
        }
        return started;
    }

    protected void multiplyOutputs(@NotNull List<ItemStack> itemOutputs,
                                   @NotNull List<FluidStack> fluidOutputs,
                                   int parallelCount) {
        if (parallelCount <= 0) {
            throw new IllegalArgumentException("parallelCount must be > 0, got " + parallelCount);
        }
        if (parallelCount == 1) {
            return;
        }
        for (int i = 0; i < itemOutputs.size(); i++) {
            ItemStack stack = itemOutputs.get(i);
            if (stack.isEmpty()) continue;
            ItemStack copy = stack.copy();
            copy.setCount(MultiblockSchedulerMath.checkedParallelAmount(copy.getCount(), parallelCount));
            itemOutputs.set(i, copy);
        }
        for (int i = 0; i < fluidOutputs.size(); i++) {
            FluidStack fluid = fluidOutputs.get(i);
            if (fluid == null) continue;
            FluidStack copy = fluid.copy();
            copy.amount = MultiblockSchedulerMath.checkedParallelAmount(copy.amount, parallelCount);
            fluidOutputs.set(i, copy);
        }
    }

    @NotNull
    protected String getRecipeDisplayName(@NotNull Recipe recipe,
                                          @NotNull RecipeMap<?> recipeMap,
                                          @NotNull List<ItemStack> itemOutputs,
                                          @NotNull List<FluidStack> fluidOutputs) {
        for (ItemStack stack : itemOutputs) {
            if (!stack.isEmpty()) return stack.getDisplayName();
        }
        for (FluidStack fluid : fluidOutputs) {
            if (fluid != null && fluid.amount > 0) return fluid.getLocalizedName();
        }
        for (GTRecipeInput input : recipe.getInputs()) {
            for (ItemStack stack : input.getInputStacks()) {
                if (!stack.isEmpty()) return stack.getDisplayName();
            }
        }
        for (GTRecipeInput input : recipe.getFluidInputs()) {
            FluidStack fluid = input.getInputFluidStack();
            if (fluid != null && fluid.amount > 0) return fluid.getLocalizedName();
        }
        return recipeMap.getLocalizedName();
    }

    /**
     * Consumes recipe inputs multiplied by parallelCount from the given inventories.
     * Pre-validates that all inputs are present before the first extraction, and fails fast with
     * {@link IllegalStateException} if actual extraction falls short mid-consumption.
     */
    protected boolean consumeRecipeInputs(@NotNull Recipe recipe,
                                          @NotNull IItemHandlerModifiable importInventory,
                                          @NotNull IMultipleTankHandler importFluids,
                                          int parallelCount) {
        return consumeMultipliedInputs(recipe, importInventory, importFluids, parallelCount);
    }

    static boolean consumeMultipliedInputs(@NotNull Recipe recipe,
                                           @NotNull IItemHandlerModifiable importInventory,
                                           @NotNull IMultipleTankHandler importFluids,
                                           int parallelCount) {
        if (parallelCount <= 0) return false;
        if (parallelCount == 1) {
            return recipe.matches(true, importInventory, importFluids);
        }
        if (ParallelLogic.getMaxRecipeMultiplier(recipe, importInventory, importFluids, parallelCount) < parallelCount) {
            return false;
        }

        List<IMultipleTankHandler.ITankEntry> tanks = importFluids.getFluidTanks();
        int[] exactFluidDrains = null;
        if (FluidAllocationHelper.needsExactAllocation(recipe.getFluidInputs())) {
            List<FluidStack> tankFluids = new ArrayList<>(tanks.size());
            for (IMultipleTankHandler.ITankEntry tank : tanks) {
                tankFluids.add(tank.getFluid());
            }
            exactFluidDrains = FluidAllocationHelper.planFluidConsumption(
                    recipe.getFluidInputs(), tankFluids, parallelCount);
            if (exactFluidDrains == null) {
                return false;
            }
        }

        for (GTRecipeInput recipeInput : recipe.getInputs()) {
            if (recipeInput.isNonConsumable()) continue;
            int remaining = MultiblockSchedulerMath.checkedParallelAmount(recipeInput.getAmount(), parallelCount);
            for (int i = 0; i < importInventory.getSlots() && remaining > 0; i++) {
                ItemStack stackInSlot = importInventory.getStackInSlot(i);
                if (stackInSlot.isEmpty() || !recipeInput.acceptsStack(stackInSlot)) continue;
                int toExtract = Math.min(remaining, stackInSlot.getCount());
                ItemStack extracted = importInventory.extractItem(i, toExtract, false);
                remaining -= extracted.getCount();
            }
            if (remaining > 0) {
                throw new IllegalStateException("Partial item consumption mismatch for recipe " + recipe +
                        " (parallel=" + parallelCount + ", remaining=" + remaining +
                        ", handler=" + importInventory.getClass().getName() + ")");
            }
        }

        if (exactFluidDrains != null) {
            for (int j = 0; j < exactFluidDrains.length; j++) {
                int toDrain = exactFluidDrains[j];
                if (toDrain <= 0) continue;
                FluidStack drained = tanks.get(j).drain(toDrain, true);
                int actual = drained == null ? 0 : drained.amount;
                if (actual < toDrain) {
                    throw new IllegalStateException("Partial fluid consumption mismatch for recipe " + recipe +
                            " (parallel=" + parallelCount + ", remaining=" + (toDrain - actual) +
                            ", handler=" + importFluids.getClass().getName() + ")");
                }
            }
            return true;
        }

        for (GTRecipeInput recipeFluidInput : recipe.getFluidInputs()) {
            if (recipeFluidInput.isNonConsumable()) continue;
            int remaining = MultiblockSchedulerMath.checkedParallelAmount(recipeFluidInput.getAmount(), parallelCount);
            for (IMultipleTankHandler.ITankEntry tank : importFluids.getFluidTanks()) {
                if (remaining <= 0) break;
                FluidStack fluidInTank = tank.getFluid();
                if (fluidInTank == null || !recipeFluidInput.acceptsFluid(fluidInTank)) continue;
                int toDrain = Math.min(remaining, fluidInTank.amount);
                FluidStack drained = tank.drain(toDrain, true);
                remaining -= drained == null ? 0 : drained.amount;
            }
            if (remaining > 0) {
                throw new IllegalStateException("Partial fluid consumption mismatch for recipe " + recipe +
                        " (parallel=" + parallelCount + ", remaining=" + remaining +
                        ", handler=" + importFluids.getClass().getName() + ")");
            }
        }

        return true;
    }

    @Override
    protected boolean canProgressRecipe() {
        return super.canProgressRecipe() && !((IMultiblockController) metaTileEntity).isStructureObstructed();
    }

    @Override
    protected void resetInvalidatedInputs() {
        super.resetInvalidatedInputs();
        this.invalidatedInputList.clear();
    }

    @Override
    public void forceRecipeRecheck() {
        this.lastCrossRecipe = null;
        this.previousDistinctRecipeMap = null;
        super.forceRecipeRecheck();
    }

    /**
     * Called when the controller finishes initializing multiblock abilities after structure formation.
     */
    public void onAbilitiesInitialized() {
        circuitOrders.reset();
        this.hatchColorsMaskDirty = true;
        this.fallbackBaseInputFluids = null;
        this.fallbackCombinedInputFluids = null;
        this.fallbackBaseOutputFluids = null;
        this.fallbackMergedOutputFluids = null;
    }

    @Override
    public void invalidate() {
        if (crossRecipeSchedulerActive) {
            this.progressTime = 0;
        }
        super.invalidate();
        lastRecipeIndex = 0;
        lastColorChannel = NO_CHANNEL;
        invalidatedInputList.clear();
        onAbilitiesInitialized();
        if (crossRecipeScheduler != null) {
            crossRecipeScheduler.invalidateAll(getRecipeConditions());
            crossRecipeSchedulerActive = false;
        }
        lastCrossRecipe = null;
        routedRecipeMap = null;
        previousDistinctRecipeMap = null;
    }

    public void onDistinctChanged() {
        resetInvalidatedInputs();
        this.lastRecipeIndex = 0;
    }

    /**
     * Called when an import part's painting color changes. Lazily resets recipe input caches and
     * color-channel rotation without interrupting an actively running recipe.
     */
    public void onHatchColorChanged() {
        resetInvalidatedInputs();
        this.lastColorChannel = NO_CHANNEL;
        this.hatchColorsMaskDirty = true;
    }

    public IEnergyContainer getEnergyContainer() {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        return holder.getEnergyContainer();
    }

    @Override
    protected IItemHandlerModifiable getInputInventory() {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        return holder.getInputInventory();
    }

    protected List<IItemHandlerModifiable> getInputBuses() {
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        return controller.getAbilities(MultiblockAbility.IMPORT_ITEMS);
    }

    @Override
    boolean acceptsCircuitInput(CircuitRecipeInput input) {
        boolean distinct = shouldUseDistinctInputBuses();
        short mask = hatchColorsMaskDirty ? computeHatchColorsMask() : cachedHatchColorsMask;
        if (!distinct && mask == 0) return input.canStart(getInputInventory(), combinedInputTank(false));
        for (IItemHandlerModifiable bus : getInputBuses()) {
            if (!input.belongsTo(bus)) continue;
            if (mask == 0) return input.canStart(bus, getInputTank(bus));
            int color = colorIndexOf(bus);
            for (int channel : getChannelOrder(mask)) {
                if (color >= 0 && channel != color) continue;
                IMultipleTankHandler tanks = getInputTankForColor(channel);
                if (distinct) {
                    if (!input.canStart(bus, getBusFluidsInChannel(bus, tanks))) return false;
                } else if (!input.canStart(new ItemHandlerList(getInputBusesForColor(channel)), tanks)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    protected boolean shouldUseIsolatedInputBuses() {
        if (!(metaTileEntity instanceof MultiblockControllerBase controller)) return false;
        for (IItemHandlerModifiable bus : controller.getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
            if (bus instanceof IPatternBufferIsolatedHandler) {
                return true;
            }
        }
        return false;
    }

    protected boolean shouldUseDistinctInputBuses() {
        if (shouldUseIsolatedInputBuses()) return true;
        return metaTileEntity instanceof IDistinctBusController distinctCtrl &&
                distinctCtrl.canBeDistinct() && distinctCtrl.isDistinct() &&
                getInputInventory().getSlots() > 0;
    }

    @Override
    protected IItemHandlerModifiable getOutputInventory() {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        return holder.getOutputInventory();
    }

    @Override
    protected IMultipleTankHandler getInputTank() {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        if (shouldUseDistinctInputBuses()) {
            return holder.getInputFluidInventory();
        }
        return combinedInputTank(true);
    }

    private IMultipleTankHandler combinedInputTank(boolean cache) {
        IMultipleTankHandler baseFluids = ((IRecipeMapHolder) metaTileEntity).getInputFluidInventory();
        if (metaTileEntity instanceof RecipeMapMultiblockController ctrl) {
            RecipeAbilityManager manager = ctrl.getAbilityManager();
            if (baseFluids == manager.getInputFluidInventory()) {
                return manager.getCombinedInputFluidInventory();
            }
        }
        if (fallbackBaseInputFluids == baseFluids && fallbackCombinedInputFluids != null) {
            return fallbackCombinedInputFluids;
        }
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        IMultipleTankHandler merged = RecipeAbilityManager.mergeDualFluidTanks(
                baseFluids, controller.getAbilities(MultiblockAbility.IMPORT_ITEMS),
                baseFluids.allowSameFluidFill(), true);
        if (cache) {
            fallbackBaseInputFluids = baseFluids;
            fallbackCombinedInputFluids = merged;
        }
        return merged;
    }

    /**
     * Overload of {@link #getInputTank()} to gather extra fluid tanks that could exist in a distinct item handler.
     */
    protected IMultipleTankHandler getInputTank(IItemHandler items) {
        if (items instanceof IPatternBufferIsolatedHandler) {
            if (items instanceof IMultipleTankHandler tankHandler) {
                return tankHandler;
            }
            return new FluidTankList(false);
        }
        IMultipleTankHandler baseInputTank = getInputTank();
        if (!(items instanceof IMultipleTankHandler tankHandler)) {
            return baseInputTank;
        }
        List<IFluidTank> tanks = new ArrayList<>(baseInputTank.getFluidTanks());
        tanks.addAll(tankHandler.getFluidTanks());
        return new FluidTankList(baseInputTank.allowSameFluidFill(), tanks);
    }

    @Override
    protected IMultipleTankHandler getOutputTank() {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        IMultipleTankHandler baseFluids = holder.getOutputFluidInventory();
        if (metaTileEntity instanceof RecipeMapMultiblockController ctrl &&
                baseFluids == ctrl.getAbilityManager().getOutputFluidInventory()) {
            return baseFluids;
        }
        if (fallbackBaseOutputFluids == baseFluids && fallbackMergedOutputFluids != null) {
            return fallbackMergedOutputFluids;
        }
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        IMultipleTankHandler merged = RecipeAbilityManager.mergeDualFluidTanks(
                baseFluids, controller.getAbilities(MultiblockAbility.EXPORT_ITEMS),
                baseFluids.allowSameFluidFill(), false);
        fallbackBaseOutputFluids = baseFluids;
        fallbackMergedOutputFluids = merged;
        return merged;
    }

    @Override
    protected boolean canWorkWithInputs() {
        if (!shouldUseDistinctInputBuses()) {
            return super.canWorkWithInputs();
        }
        if (invalidatedInputList.isEmpty()) {
            return true;
        }
        boolean canWork = false;
        if (!metaTileEntity.getNotifiedFluidInputList().isEmpty()) {
            canWork = true;
            invalidatedInputList.clear();
            metaTileEntity.getNotifiedFluidInputList().clear();
            metaTileEntity.getNotifiedItemInputList().clear();
        } else {
            Iterator<IItemHandlerModifiable> notifiedIter = metaTileEntity.getNotifiedItemInputList().iterator();
            while (notifiedIter.hasNext()) {
                IItemHandlerModifiable bus = notifiedIter.next();
                Iterator<IItemHandlerModifiable> invalidatedIter = invalidatedInputList.iterator();
                while (invalidatedIter.hasNext()) {
                    IItemHandler invalidatedHandler = invalidatedIter.next();
                    if (invalidatedHandler instanceof IMultipleNotifiableHandler multipleNotifiableHandler) {
                        for (Object notifiableHandler : multipleNotifiableHandler.getBackingNotifiers()) {
                            if (notifiableHandler == bus) {
                                canWork = true;
                                invalidatedIter.remove();
                                break;
                            }
                        }
                    } else if (invalidatedHandler == bus) {
                        canWork = true;
                        invalidatedIter.remove();
                    }
                }
                notifiedIter.remove();
            }
        }
        return canWork || hasNonInvalidatedInputBus();
    }

    private boolean hasNonInvalidatedInputBus() {
        for (IItemHandlerModifiable bus : getInputBuses()) {
            if (!invalidatedInputList.contains(bus)) {
                return true;
            }
            if (bus instanceof ItemHandlerList list) {
                for (IItemHandler backing : list.getBackingHandlers()) {
                    if (!invalidatedInputList.contains(backing)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    protected void trySearchNewRecipe() {
        MultiblockWithDisplayBase controller = (MultiblockWithDisplayBase) metaTileEntity;
        if (ConfigHolder.machines.enableMaintenance && controller.hasMaintenanceMechanics() &&
                controller.getNumMaintenanceProblems() > 5) {
            return;
        }

        boolean distinct = shouldUseDistinctInputBuses();
        short mask = getHatchColorsMask();
        if (!distinct && mask == 0) {
            trySearchNewRecipeCombined();
            return;
        }
        if (usesParallelScheduler()) {
            CrossRecipeParallelScheduler scheduler = getOrCreateScheduler();
            activateSchedulerIfFilled(scheduler, fillScheduler(scheduler, mask, distinct, true));
            return;
        }
        if (distinct) {
            trySearchSingleDistinct(mask);
        } else {
            trySearchSingleByColorChannels(mask);
        }
    }

    // ==================== Color Channel Routing ====================

    /**
     * Computes the color-channel traversal order starting after {@code lastColorChannel},
     * wrapping around to the lowest active channel, and always ending with {@link #NO_CHANNEL}.
     */
    public static int[] computeChannelOrder(short mask, int lastColorChannel) {
        int bits = mask & 0xFFFF;
        if (bits == 0) {
            return new int[] { NO_CHANNEL };
        }
        int[] order = new int[Integer.bitCount(bits) + 1];
        int tailBits = lastColorChannel >= 15 ? 0
                : (lastColorChannel < 0 ? bits : (bits & ~((1 << (lastColorChannel + 1)) - 1)));
        int headBits = bits ^ tailBits;
        int index = 0;
        for (int m = tailBits; m != 0; m &= m - 1) {
            order[index++] = Integer.numberOfTrailingZeros(m);
        }
        for (int m = headBits; m != 0; m &= m - 1) {
            order[index++] = Integer.numberOfTrailingZeros(m);
        }
        order[index] = NO_CHANNEL;
        return order;
    }

    protected int[] getChannelOrder(short mask) {
        return computeChannelOrder(mask, lastColorChannel);
    }

    /**
     * 所有输入仓颜色的位掩码(0-15 每色一位);未染色不占位,全部未染色时返回 0。
     */
    protected short getHatchColorsMask() {
        if (hatchColorsMaskDirty) {
            cachedHatchColorsMask = computeHatchColorsMask();
            hatchColorsMaskDirty = false;
        }
        return cachedHatchColorsMask;
    }

    private short computeHatchColorsMask() {
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        short mask = 0;
        for (IItemHandlerModifiable bus : controller.getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
            int idx = colorIndexOf(bus);
            if (idx >= 0) mask |= (short) (1 << idx);
        }
        for (Object tankObj : controller.getAbilities(MultiblockAbility.IMPORT_FLUIDS)) {
            if (tankObj instanceof IMultipleTankHandler multiTank) {
                for (IMultipleTankHandler.ITankEntry entry : multiTank.getFluidTanks()) {
                    int idx = colorIndexOf(entry);
                    if (idx >= 0) mask |= (short) (1 << idx);
                }
            } else {
                int idx = colorIndexOf(tankObj);
                if (idx >= 0) mask |= (short) (1 << idx);
            }
        }
        return mask;
    }

    /**
     * 输入仓的染料色索引(0-15);未染色或不可判色返回 -1(公共输入,不占位)。
     */
    protected int colorIndexOf(Object handler) {
        MetaTileEntity mte = ownerOf(handler);
        if (mte == null || !mte.isPainted()) return -1;
        EnumDyeColor dye = ColorUtil.getDyeColorFromRGB(mte.getPaintingColor());
        return dye == null ? -1 : dye.getMetadata();
    }

    @Nullable
    protected MetaTileEntity ownerOf(@Nullable Object handler) {
        if (handler == null) return null;
        if (handler instanceof MetaTileEntity mte) return mte;
        return metaTileEntity instanceof MultiblockControllerBase controller
                ? controller.getAbilityOwner(handler)
                : null;
    }

    protected List<IItemHandlerModifiable> getInputBusesForColor(int color) {
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        List<IItemHandlerModifiable> result = new ArrayList<>();
        for (IItemHandlerModifiable bus : controller.getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
            int idx = colorIndexOf(bus);
            if (idx < 0 || idx == color) result.add(bus);
        }
        return result;
    }

    /**
     * 通道流体:同色(含未染色)流体仓 + 同色总线上的非隔离 DualHandler 流体槽(非 distinct 模式)。
     */
    protected IMultipleTankHandler getInputTankForColor(int color) {
        MultiblockControllerBase controller = (MultiblockControllerBase) metaTileEntity;
        boolean allowMerge = ((IRecipeMapHolder) metaTileEntity).getInputFluidInventory().allowSameFluidFill();
        List<IFluidTank> channelTanks = new ArrayList<>();
        for (Object tankObj : controller.getAbilities(MultiblockAbility.IMPORT_FLUIDS)) {
            if (tankObj instanceof IMultipleTankHandler multiTank) {
                for (IMultipleTankHandler.ITankEntry entry : multiTank.getFluidTanks()) {
                    int idx = colorIndexOf(entry);
                    if (idx < 0 || idx == color) channelTanks.add(entry);
                }
            } else if (tankObj instanceof IFluidTank tank) {
                int idx = colorIndexOf(tank);
                if (idx < 0 || idx == color) channelTanks.add(tank);
            }
        }
        if (!shouldUseDistinctInputBuses()) {
            for (IItemHandlerModifiable bus : controller.getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
                if (bus instanceof IPatternBufferIsolatedHandler) continue;
                if (bus instanceof IMultipleTankHandler dualHandler) {
                    int idx = colorIndexOf(bus);
                    if (idx < 0 || idx == color) {
                        channelTanks.addAll(dualHandler.getFluidTanks());
                    }
                }
            }
        }
        return new FluidTankList(allowMerge, channelTanks);
    }

    protected IMultipleTankHandler getBusFluidsInChannel(IItemHandlerModifiable bus,
                                                         IMultipleTankHandler channelFluids) {
        if (bus instanceof IPatternBufferIsolatedHandler) {
            return bus instanceof IMultipleTankHandler tankHandler ? tankHandler : new FluidTankList(false);
        }
        if (bus instanceof IMultipleTankHandler tankHandler) {
            List<IFluidTank> tanks = new ArrayList<>(channelFluids.getFluidTanks());
            tanks.addAll(tankHandler.getFluidTanks());
            return new FluidTankList(channelFluids.allowSameFluidFill(), tanks);
        }
        return channelFluids;
    }

    private void trySearchSingleByColorChannels(short mask) {
        long maxVoltage = getMaxVoltage();
        boolean matchedAnyRecipe = false;
        clearRecipeFailure();
        for (int color : getChannelOrder(mask)) {
            IItemHandlerModifiable channelInventory = new ItemHandlerList(getInputBusesForColor(color));
            IMultipleTankHandler channelFluids = getInputTankForColor(color);
            Recipe currentRecipe = checkPreviousRecipeForChannel(channelInventory, channelFluids)
                    ? this.previousRecipe
                    : findRecipe(maxVoltage, channelInventory, channelFluids);
            if (currentRecipe != null) {
                matchedAnyRecipe = true;
                this.previousRecipe = currentRecipe;
                clearRecipeFailure();
                if (checkRecipe(currentRecipe, channelInventory, channelFluids) &&
                        prepareCheckedRecipe(() -> prepareRecipe(currentRecipe, channelInventory, channelFluids))) {
                    this.lastColorChannel = color;
                    return;
                }
            }
        }
        if (!matchedAnyRecipe) {
            this.invalidInputsForRecipes = true;
            if (getLockedRecipe() != null) {
                setWhyFailed("无法运行锁定的配方");
            } else {
                setRecipeFailure(RecipeFailureCode.NO_RECIPE);
            }
        } else if (shouldReportConditionFailureFallback() && getRecipeFailure().isNone()) {
            setWhyFailed("配方的特殊条件不满足（例如温度，算力等额外条件）");
        }
    }

    private boolean checkPreviousRecipeForChannel(@NotNull IItemHandlerModifiable channelInventory,
                                                  @NotNull IMultipleTankHandler channelFluids) {
        if (this.previousRecipe == null) return false;
        RecipeMap<?> map = getRecipeMap();
        if (map == null || !isRecipeMapValid(map) || !map.ownsRecipe(this.previousRecipe)) return false;
        return this.previousRecipe.getEUt() <= this.getMaxVoltage() &&
                circuitOrders.allows(previousRecipe, channelInventory, channelFluids) &&
                this.previousRecipe.matches(false, channelInventory, channelFluids);
    }

    private enum DistinctSearchResult {
        NO_CANDIDATE,
        CANDIDATE_FAILED,
        STARTED
    }

    private void trySearchSingleDistinct(short mask) {
        long maxVoltage = getMaxVoltage();
        this.routedRecipeMap = null;
        boolean matchedAnyRecipe = false;
        clearRecipeFailure();

        if (mask == 0) {
            List<IItemHandlerModifiable> importInventory = getInputBuses();
            if (lastRecipeIndex >= 0 && lastRecipeIndex < importInventory.size()) {
                IItemHandlerModifiable previousBus = importInventory.get(lastRecipeIndex);
                RecipeMap<?> previousMap = getRecipeMapForInput(previousBus);
                IMultipleTankHandler previousFluids = getInputTank(previousBus);
                if (previousRecipe != null && previousMap != null && previousMap == previousDistinctRecipeMap &&
                        previousMap.ownsRecipe(previousRecipe) && previousRecipe.getEUt() <= maxVoltage &&
                        circuitOrders.allows(previousRecipe, previousBus, previousFluids) &&
                        previousRecipe.matches(false, previousBus, previousFluids)) {
                    matchedAnyRecipe = true;
                    if (tryStartSingleDistinctRecipe(previousRecipe, previousMap, previousBus, previousFluids,
                            lastRecipeIndex, UNTRACKED_CHANNEL)) {
                        return;
                    }
                }
            }
            for (int i = 0; i < importInventory.size(); i++) {
                IItemHandlerModifiable bus = importInventory.get(i);
                if (invalidatedInputList.contains(bus)) continue;
                DistinctSearchResult result = searchDistinctBus(bus, getInputTank(bus), maxVoltage, i,
                        UNTRACKED_CHANNEL, null, null);
                if (result == DistinctSearchResult.STARTED) {
                    return;
                }
                if (result == DistinctSearchResult.CANDIDATE_FAILED) {
                    matchedAnyRecipe = true;
                }
            }
            finalizeDistinctSearchFailure(matchedAnyRecipe);
            return;
        }

        Set<IItemHandlerModifiable> failedPublicBuses = null;
        Set<IItemHandlerModifiable> matchedPublicBuses = null;
        for (int color : getChannelOrder(mask)) {
            List<IItemHandlerModifiable> channelBuses = getInputBusesForColor(color);
            if (channelBuses.isEmpty()) continue;
            IMultipleTankHandler channelFluids = getInputTankForColor(color);
            for (IItemHandlerModifiable bus : channelBuses) {
                if (invalidatedInputList.contains(bus)) continue;
                if (colorIndexOf(bus) < 0) {
                    if (failedPublicBuses == null) {
                        failedPublicBuses = new ReferenceOpenHashSet<>();
                    }
                    if (matchedPublicBuses == null) {
                        matchedPublicBuses = new ReferenceOpenHashSet<>();
                    }
                }
                DistinctSearchResult result = searchDistinctBus(bus, getBusFluidsInChannel(bus, channelFluids),
                        maxVoltage, -1, color, failedPublicBuses, matchedPublicBuses);
                if (result == DistinctSearchResult.STARTED) {
                    return;
                }
                if (result == DistinctSearchResult.CANDIDATE_FAILED) {
                    matchedAnyRecipe = true;
                }
            }
        }
        if (failedPublicBuses != null) {
            invalidateFailedPublicBuses(failedPublicBuses, null, matchedPublicBuses, invalidatedInputList);
        }
        finalizeDistinctSearchFailure(matchedAnyRecipe);
    }

    private void finalizeDistinctSearchFailure(boolean matchedAnyRecipe) {
        if (!matchedAnyRecipe) {
            if (getLockedRecipe() != null) {
                setWhyFailed("无法运行锁定的配方");
            } else if (getRecipeFailure().isNone()) {
                setRecipeFailure(RecipeFailureCode.NO_RECIPE);
            }
        } else if (shouldReportConditionFailureFallback() && getRecipeFailure().isNone()) {
            setWhyFailed("配方的特殊条件不满足（例如温度，算力等额外条件）");
        }
    }

    private DistinctSearchResult searchDistinctBus(@NotNull IItemHandlerModifiable bus,
                                                   @NotNull IMultipleTankHandler busFluids,
                                                   long maxVoltage,
                                                   int busIndex,
                                                   int colorChannel,
                                                   @Nullable Set<IItemHandlerModifiable> failedPublicBuses,
                                                   @Nullable Set<IItemHandlerModifiable> matchedPublicBuses) {
        RecipeMap<?> recipeMap = getRecipeMapForInput(bus);
        if (recipeMap == null) {
            invalidatedInputList.add(bus);
            return DistinctSearchResult.NO_CANDIDATE;
        }
        boolean started = false;
        this.routedRecipeMap = recipeMap;
        try {
            Recipe currentRecipe = findRecipe(recipeMap, maxVoltage, bus, busFluids);
            if (currentRecipe != null) {
                if (colorChannel != UNTRACKED_CHANNEL && colorIndexOf(bus) < 0 && matchedPublicBuses != null) {
                    matchedPublicBuses.add(bus);
                }
                started = tryStartSingleDistinctRecipe(currentRecipe, recipeMap, bus, busFluids,
                        busIndex, colorChannel);
                return started ? DistinctSearchResult.STARTED : DistinctSearchResult.CANDIDATE_FAILED;
            }
        } finally {
            if (!started) {
                this.routedRecipeMap = null;
            }
        }
        if (colorChannel != UNTRACKED_CHANNEL && colorIndexOf(bus) < 0 && failedPublicBuses != null) {
            failedPublicBuses.add(bus);
        } else {
            invalidatedInputList.add(bus);
        }
        return DistinctSearchResult.NO_CANDIDATE;
    }

    private boolean tryStartSingleDistinctRecipe(@NotNull Recipe recipe,
                                                 @NotNull RecipeMap<?> recipeMap,
                                                 @NotNull IItemHandlerModifiable bus,
                                                 @NotNull IMultipleTankHandler busFluids,
                                                 int busIndex,
                                                 int colorChannel) {
        boolean started = false;
        RecipeFailure priorBusFailure = getRecipeFailure();
        this.routedRecipeMap = recipeMap;
        try {
            clearRecipeFailure();
            if (checkRecipe(recipe, bus, busFluids)) {
                this.previousRecipe = recipe;
                this.previousDistinctRecipeMap = recipeMap;
                this.currentDistinctInputBus = bus;
                if (prepareCheckedRecipe(() -> prepareRecipe(recipe, bus, busFluids))) {
                    if (busIndex >= 0) {
                        this.lastRecipeIndex = busIndex;
                    }
                    if (colorChannel != UNTRACKED_CHANNEL) {
                        this.lastColorChannel = colorChannel;
                    }
                    started = true;
                    return true;
                }
            }
            if (getRecipeFailure().isNone() && !priorBusFailure.isNone()) {
                restoreDistinctFailure(priorBusFailure);
            }
            return false;
        } finally {
            if (!started) {
                this.routedRecipeMap = null;
            }
        }
    }

    private void restoreDistinctFailure(@NotNull RecipeFailure failure) {
        if (failure.getCode() == RecipeFailureCode.CUSTOM) {
            setWhyFailed(failure.getCustomMessage());
        } else {
            setRecipeFailure(failure.getCode(), failure.getArgs().toArray());
        }
    }

    protected void activateSchedulerIfFilled(@NotNull CrossRecipeParallelScheduler scheduler, int filled) {
        if (filled > 0) {
            this.progressTime = 1;
            this.canRecipeProgress = true;
            setMaxProgress(Integer.MAX_VALUE);
            this.recipeEUt = scheduler.getTotalEnergyConsumption();
            this.parallelRecipesPerformed = scheduler.getTotalParallelCount();
            this.isPaused = !scheduler.hasWorkingSlots();
            clearRecipeFailure();
            crossRecipeSchedulerActive = true;
            if (this.wasActiveAndNeedsUpdate) {
                this.wasActiveAndNeedsUpdate = false;
            } else {
                this.setActive(true);
            }
        }
    }

    /**
     * Put into place so multiblocks can override {@link AbstractRecipeLogic#trySearchNewRecipe()} without having to
     * deal with the maintenance and distinct logic in {@link MultiblockRecipeLogic#trySearchNewRecipe()}
     */
    protected void trySearchNewRecipeCombined() {
        if (usesParallelScheduler()) {
            CrossRecipeParallelScheduler scheduler = getOrCreateScheduler();
            activateSchedulerIfFilled(scheduler, fillScheduler(scheduler, (short) 0, false, false));
            return;
        }
        super.trySearchNewRecipe();
    }

    @Override
    public void invalidateInputs() {
        if (shouldUseDistinctInputBuses() && currentDistinctInputBus != null) {
            invalidatedInputList.add(currentDistinctInputBus);
        } else {
            super.invalidateInputs();
        }
    }

    @Override
    protected void modifyOverclockPre(@NotNull OCParams ocParams, @NotNull RecipePropertyStorage storage) {
        super.modifyOverclockPre(ocParams, storage);
        Tuple<Integer, Double> maintenanceValues = getMaintenanceValues();
        if (maintenanceValues.getSecond() != 1.0) {
            ocParams.setDuration(RecipeLogicMath.scaleDuration(ocParams.duration(), maintenanceValues.getSecond()));
        }
    }

    @Override
    protected void runOverclockingLogic(@NotNull OCParams ocParams, @NotNull OCResult ocResult,
                                        @NotNull RecipePropertyStorage propertyStorage, long maxVoltage) {
        if (isSubTickOverclockingEnabled()) {
            subTickParallelOC(ocParams, ocResult, maxVoltage, getOverclockingDurationFactor(),
                    getOverclockingVoltageFactor());
        } else {
            standardOC(ocParams, ocResult, maxVoltage, getOverclockingDurationFactor(),
                    getOverclockingVoltageFactor());
        }
    }

    @Override
    protected void modifyOverclockPost(@NotNull OCResult ocResult, @NotNull RecipePropertyStorage storage) {
        super.modifyOverclockPost(ocResult, storage);
        Tuple<Integer, Double> maintenanceValues = getMaintenanceValues();
        if (maintenanceValues.getFirst() > 0) {
            ocResult.setDuration(MultiblockSchedulerMath.clampPostOverclockDuration(
                    ocResult.duration(), maintenanceValues.getFirst()));
        }
    }

    @Override
    public long getMaximumOverclockVoltage() {
        IEnergyContainer energyContainer = getEnergyContainer();
        if (energyContainer instanceof EnergyContainerList) {
            long voltage;
            long amperage;
            if (energyContainer.getInputVoltage() > energyContainer.getOutputVoltage()) {
                voltage = energyContainer.getInputVoltage();
                amperage = energyContainer.getInputAmperage();
            } else {
                voltage = energyContainer.getOutputVoltage();
                amperage = energyContainer.getOutputAmperage();
            }
            return amperage == 1 ? GTValues.VOC[GTUtility.getFloorTierByVoltage(voltage)] : voltage;
        }
        return Math.max(energyContainer.getInputVoltage(), energyContainer.getOutputVoltage());
    }

    @NotNull
    protected Tuple<Integer, Double> getMaintenanceValues() {
        MultiblockWithDisplayBase displayBase = this.metaTileEntity instanceof MultiblockWithDisplayBase
                ? (MultiblockWithDisplayBase) metaTileEntity
                : null;
        int numMaintenanceProblems = displayBase == null || !displayBase.hasMaintenanceMechanics() ||
                !ConfigHolder.machines.enableMaintenance ? 0 : displayBase.getNumMaintenanceProblems();
        double durationMultiplier = 1.0D;
        if (displayBase != null && displayBase.hasMaintenanceMechanics() && ConfigHolder.machines.enableMaintenance) {
            durationMultiplier = displayBase.getMaintenanceDurationMultiplier();
        }
        return new Tuple<>(numMaintenanceProblems, durationMultiplier);
    }

    @Override
    public boolean checkRecipe(@NotNull Recipe recipe) {
        IRecipeMapHolder holder = (IRecipeMapHolder) metaTileEntity;
        if (holder.checkRecipe(recipe, false)) {
            holder.checkRecipe(recipe, true);
            return checkDimensionRequirement(recipe) &&
                    canStartConditions(recipe, resolveActiveInputInventory(), resolveActiveInputFluids());
        }
        return false;
    }

    protected boolean checkRecipe(@NotNull Recipe recipe,
                                  @NotNull IItemHandlerModifiable importInventory,
                                  @NotNull IMultipleTankHandler importFluids) {
        return runWithScopedInputs(importInventory, importFluids, () -> checkRecipe(recipe));
    }

    @Override
    protected void completeRecipe() {
        performMufflerOperations();
        super.completeRecipe();
        routedRecipeMap = null;
    }

    // ==================== Serialization for Cross-Recipe Scheduler ====================

    @NotNull
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound compound = super.serializeNBT();
        settings.write(compound);
        compound.setBoolean("crossRecipeActive", crossRecipeSchedulerActive);
        if (crossRecipeSchedulerActive && crossRecipeScheduler != null) {
            compound.setTag("crossRecipeScheduler", crossRecipeScheduler.serializeNBT());
        }
        return compound;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        super.deserializeNBT(compound);
        settings.read(compound, metaTileEntity instanceof GCYMRecipeMapMultiblockController);
        this.crossRecipeSchedulerActive = compound.getBoolean("crossRecipeActive");
        if (crossRecipeSchedulerActive && compound.hasKey("crossRecipeScheduler", Constants.NBT.TAG_COMPOUND)) {
            crossRecipeScheduler = new CrossRecipeParallelScheduler(getParallelLimit());
            crossRecipeScheduler.deserializeNBT(compound.getCompoundTag("crossRecipeScheduler"));
            if (supportsFluidHeating()) {
                for (RecipeSlot slot : crossRecipeScheduler.getActiveSlots()) {
                    slot.ensureMinimumDuration(steamHeatingDuration(slot.getFluidOutputs(), 1,
                            slot.getRecipeEUt(), slot.getMaxProgressTime()));
                }
            }
        } else {
            if (crossRecipeScheduler != null) {
                crossRecipeScheduler.invalidateAll(getRecipeConditions());
            }
            this.crossRecipeScheduler = null;
            this.crossRecipeSchedulerActive = false;
        }
    }

    protected void performMufflerOperations() {
        if (metaTileEntity instanceof MultiblockWithDisplayBase controller && controller.hasMufflerMechanics()) {
            controller.outputRecoveryItems(Math.max(parallelRecipesPerformed, 1));
        }
    }

    protected void onCrossRecipeSlotsCompleted(int completedParallel) {
        int previousParallel = parallelRecipesPerformed;
        parallelRecipesPerformed = completedParallel;
        performMufflerOperations();
        parallelRecipesPerformed = previousParallel;
    }

    @Override
    @NotNull
    public ParallelLogicType getParallelLogicType() {
        return ParallelLogicType.CROSS_RECIPE;
    }

    // ==================== Cross-Recipe Progress Display Overrides ====================

    @Override
    public int getProgress() {
        if (crossRecipeSchedulerActive && crossRecipeScheduler != null && crossRecipeScheduler.hasActiveSlots()) {
            return crossRecipeScheduler.getDisplayProgressTime();
        }
        return super.getProgress();
    }

    @Override
    public int getMaxProgress() {
        if (crossRecipeSchedulerActive && crossRecipeScheduler != null && crossRecipeScheduler.hasActiveSlots()) {
            return crossRecipeScheduler.getDisplayMaxProgressTime();
        }
        return super.getMaxProgress();
    }

    @Override
    public long getMaxVoltage() {
        IEnergyContainer energyContainer = getEnergyContainer();
        if (!consumesEnergy()) {
            long voltage = energyContainer.getOutputVoltage();
            long amperage = energyContainer.getOutputAmperage();
            if (energyContainer instanceof EnergyContainerList && amperage == 1) {
                return GTValues.VOC[GTUtility.getFloorTierByVoltage(voltage)];
            }
            return voltage;
        }
        if (energyContainer instanceof EnergyContainerList energyList) {
            long highestVoltage = energyList.getHighestInputVoltage();
            if (energyList.getNumHighestInputContainers() > 1) {
                int tier = GTUtility.getTierByVoltage(highestVoltage);
                return GTValues.V[Math.min(tier + 1, GTValues.MAX)];
            }
            return highestVoltage;
        }
        return energyContainer.getInputVoltage();
    }

    @Override
    protected long getMaxParallelVoltage() {
        return getMaximumOverclockVoltage();
    }

    @Override
    protected void decreaseProgress(boolean energyShortage) {
        if (energyShortage && ConfigHolder.machines.resetRecipeOnPowerLoss && protectRecipeOnPowerLoss()) {
            return;
        }
        super.decreaseProgress(energyShortage);
    }

    private boolean protectRecipeOnPowerLoss() {
        if (this.progressTime == 0) {
            return true;
        }
        if (!(metaTileEntity instanceof MultiblockControllerBase controller)) {
            return false;
        }
        return consumeBackupCapacitor(controller.getAbilities(MultiblockAbility.INPUT_ENERGY)) ||
                consumeBackupCapacitor(controller.getAbilities(MultiblockAbility.SUBSTATION_INPUT_ENERGY));
    }

    private boolean consumeBackupCapacitor(@NotNull List<IEnergyContainer> hatches) {
        for (IEnergyContainer container : hatches) {
            if (container instanceof IUpgradeSlots hatch &&
                    hatch.consumeUpgradeKit(UpgradeKitType.BACKUP_CAPACITOR)) {
                this.progressTime = 1;
                metaTileEntity.noticePlayer("[跳电保护]位于" + metaTileEntity.getPos() + "的" +
                        metaTileEntity.getStackForm().getDisplayName() + "消耗了备用电容");
                return true;
            }
        }
        return false;
    }

    @Nullable
    @Override
    public RecipeMap<?> getRecipeMap() {
        if (routedRecipeMap != null) return routedRecipeMap;
        return getConfiguredRecipeMap();
    }
}
