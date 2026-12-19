package gregtech.api.metatileentity.multiblock.ui;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.capability.impl.ComputationRecipeLogic;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.capability.impl.NoEnergyMultiblockRecipeLogic;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.mui.GTByteBufAdapters;
import gregtech.api.mui.drawable.GTObjectDrawable;
import gregtech.api.pattern.CountLimitError;
import gregtech.api.pattern.PatternError;
import gregtech.api.pattern.PatternStringError;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.GTHashMaps;
import gregtech.api.util.GTUtility;
import gregtech.api.util.KeyUtil;
import gregtech.api.util.TextFormattingUtil;
import gregtech.api.util.function.ByteSupplier;
import gregtech.api.util.function.FloatSupplier;
import gregtech.common.ConfigHolder;
import gregtech.common.items.ToolItems;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.utils.serialization.ByteBufAdapters;
import com.cleanroommc.modularui.utils.serialization.IByteBufDeserializer;
import com.cleanroommc.modularui.utils.serialization.IByteBufSerializer;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.google.common.math.LongMath;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

@SuppressWarnings({ "UnusedReturnValue", "unused" })
public class MultiblockUIBuilder {

    private static final int DEFAULT_MAX_RECIPE_LINES = 25;
    private final List<Operation> operations = new ArrayList<>();
    private final InternalSyncHandler syncHandler = new InternalSyncHandler();
    /**
     * -- SETTER --
     *  Set the action for this builder. Called on server and client.
     *
     * @param action the action to apply to this builder
     */
    private Consumer<MultiblockUIBuilder> action;
    @Nullable
    private InternalSyncer syncer;

    private boolean isWorkingEnabled;
    private boolean isActive;
    private boolean isStructureFormed;

    // Keys for the three-state working system, can be set custom by multiblocks.
    private IKey idlingKey = IKey.lang("gregtech.multiblock.idling").style(TextFormatting.GRAY);
    private IKey pausedKey = IKey.lang("gregtech.multiblock.work_paused").style(TextFormatting.GOLD);
    private IKey runningKey = IKey.lang("gregtech.multiblock.running").style(TextFormatting.GREEN);
    private Runnable onRebuild;
    private RecipeMapMultiblockController runController;

    void setRunController(RecipeMapMultiblockController controller) {
        this.runController = controller;
    }

    public void setAction(Consumer<MultiblockUIBuilder> action) {
        this.action = action;
    }

    private static float calculatePerSecond(int recipeLength, long amount) {
        return ((float) amount / recipeLength) * 20f;
    }

    private static String formatPerSecond(int recipeLength, long amount) {
        float perSecond = calculatePerSecond(recipeLength, amount);
        return formatRateValue(perSecond) + "/s";
    }

    private static String formatPerMinute(int recipeLength, long amount) {
        float perSecond = calculatePerSecond(recipeLength, amount);
        float perMinute = perSecond * 60f;
        return formatRateValue(perMinute) + "/m";
    }

    private static String formatPerHour(int recipeLength, long amount) {
        float perSecond = calculatePerSecond(recipeLength, amount);
        float perHour = perSecond * 60f * 60f;
        return formatRateValue(perHour) + "/h";
    }

    private static String formatPerDay(int recipeLength, long amount) {
        float perSecond = calculatePerSecond(recipeLength, amount);
        float perDay = perSecond * 60f * 60f * 24f;
        return formatRateValue(perDay) + "/d";
    }

    private static String formatRateValue(float value) {
        return String.format("%,.2f", value).replaceAll("\\.?0+$", "");
    }

    private static IKey formatRecipeData(IKey name, IKey amount) {
        return IKey.comp(name, KeyUtil.string(TextFormatting.WHITE, " x "), amount);
    }

    @NotNull
    public InternalSyncer getSyncer() {
        if (this.syncer == null) {
            this.syncer = new InternalSyncer(isServer());
        }
        return this.syncer;
    }

    void updateFormed(boolean isStructureFormed) {
        this.isStructureFormed = getSyncer().syncBoolean(isStructureFormed);
    }

    private boolean isServer() {
        return !this.syncHandler.getSyncManager().isClient();
    }

    public MultiblockUIBuilder structureFormed(boolean structureFormed) {
        updateFormed(structureFormed);
        if (!this.isStructureFormed) {
            addKey(KeyUtil.lang(TextFormatting.RED,
                    "gregtech.multiblock.invalid_structure"));
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.invalid_structure.tooltip"));
        }
        return this;
    }

    public MultiblockUIBuilder addMissingStructureAbilities(Map<String, Integer> missingAbilities) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(missingAbilities.entrySet());
        int size = getSyncer().syncInt(entries.size());
        if (size <= 0) return this;

        addKey(KeyUtil.lang(TextFormatting.RED,
                "gregtech.multiblock.missing_ability_header"));
        for (int i = 0; i < size; i++) {
            String abilityName = getSyncer().syncString(
                    i < entries.size() ? entries.get(i).getKey() : "");
            int count = getSyncer().syncInt(
                    i < entries.size() ? entries.get(i).getValue() : 0);
            addKey(KeyUtil.lang(TextFormatting.RED,
                    "gregtech.multiblock.missing_ability",
                    count,
                    IKey.lang("gregtech.multiblock.ability." + abilityName)));
        }
        return this;
    }

    public MultiblockUIBuilder addStructureError(@Nullable PatternError error) {
        boolean hasError = getSyncer().syncBoolean(error != null);
        if (!hasError) return this;

        List<ItemStack> candidates;
        String position = "";
        String detailKey = "";
        int detailNumber = 0;
        if (isServer() && error != null) {
            candidates = error.getRepresentatives();
            position = error.getPosString(error.getPos());

            if (error instanceof PatternStringError stringError) {
                detailKey = stringError.translateKey;
            } else if (error instanceof CountLimitError countError) {
                detailKey = "gregtech.multiblock.pattern.error.limited." + countError.getKind().getIndex();
                detailNumber = countError.getLimit();
            }
        } else {
            candidates = new ArrayList<>();
        }

        candidates = getSyncer().syncCollection(candidates, ByteBufAdapters.ITEM_STACK);
        position = getSyncer().syncString(position);
        detailKey = getSyncer().syncString(detailKey);
        detailNumber = getSyncer().syncInt(detailNumber);

        addKey(KeyUtil.lang(TextFormatting.RED,
                "gregtech.multiblock.pattern.error_message_header"));
        if (!candidates.isEmpty()) {
            StringJoiner candidateNames = new StringJoiner(", ");
            for (ItemStack candidate : candidates) {
                candidateNames.add(candidate.getDisplayName());
            }
            addKey(KeyUtil.lang(TextFormatting.RED,
                    "gregtech.multiblock.pattern.error",
                    candidateNames.toString(),
                    position));
        }
        if (!detailKey.isEmpty()) {
            addKey(detailKey.startsWith("gregtech.multiblock.pattern.error.limited.")
                    ? KeyUtil.lang(TextFormatting.RED, detailKey, detailNumber)
                    : KeyUtil.lang(TextFormatting.RED, detailKey));
        }
        return this;
    }

    public MultiblockUIBuilder title(String lang) {
        addOperation(Operation.addLine(KeyUtil.lang(TextFormatting.WHITE, lang)).spaceLine(2));
        return this;
    }

    public int syncsInteger(int value) {
        return this.getSyncer().syncInt(value);
    }

    /** Set the current working enabled and active status of this multiblock, used by many line addition calls. */
    public MultiblockUIBuilder setWorkingStatus(boolean isWorkingEnabled, boolean isActive) {
        this.isWorkingEnabled = this.getSyncer().syncBoolean(isWorkingEnabled);
        this.isActive = this.getSyncer().syncBoolean(isActive);
        return this;
    }

    /**
     * Set custom translation keys for the three-state "Idling", "Paused", "Running" display text.
     * <strong>You still must call {@link MultiblockUIBuilder#addWorkingStatusLine()} for these to appear!</strong>
     * <br>
     * Pass any key as null for it to continue to use the default key.
     *
     * @param idlingKey  The translation key for the Idle state, or "!isActive && isWorkingEnabled".
     * @param pausedKey  The translation key for the Paused state, or "!isWorkingEnabled".
     * @param runningKey The translation key for the Running state, or "isActive".
     */
    public MultiblockUIBuilder setWorkingStatusKeys(String idlingKey, String pausedKey, String runningKey) {
        if (idlingKey != null) this.idlingKey = IKey.lang(idlingKey).style(TextFormatting.GRAY);
        if (pausedKey != null) this.pausedKey = IKey.lang(pausedKey).style(TextFormatting.GOLD);
        if (runningKey != null) this.runningKey = IKey.lang(runningKey).style(TextFormatting.GREEN);
        return this;
    }

    /**
     * Adds the max EU/t that this multiblock can use.
     * <br>
     * Added if the structure is formed and if the passed energy container has greater than zero capacity.
     */
    @SuppressWarnings("Convert2MethodRef")
    public MultiblockUIBuilder addEnergyUsageLine(IEnergyContainer energyContainer) {
        if (!isStructureFormed) return this;

        if (!getSyncer().syncBoolean(() -> energyContainer != null && energyContainer.getEnergyCapacity() > 0)) {
            return this;
        }
        long inV = getSyncer().syncLong(() -> energyContainer.getInputVoltage());
        long outV = getSyncer().syncLong(() -> energyContainer.getOutputVoltage());
        long voltage = Math.max(inV, outV);
        long amps = getSyncer().syncLong(() -> inV > outV ?
                energyContainer.getInputAmperage() : energyContainer.getOutputAmperage());
        if (voltage <= 0 || amps <= 0) return this;

        addKey(KeyUtil.lang(TextFormatting.GRAY, inV > outV ?
                "gregtech.multiblock.input_rating" : "gregtech.multiblock.output_rating",
                KeyUtil.number(voltage), KeyUtil.number(amps)));
        long budget = runController == null ? LongMath.saturatedMultiply(voltage, amps) :
                getSyncer().syncLong(() -> runController.getRecipeMapWorkable().getPowerBudgetForDisplay());
        addHoverableKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.power_budget",
                        KeyUtil.number(budget)),
                KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.max_energy_per_tick_hover"));
        return this;
    }

    public MultiblockUIBuilder addEnergyTierLine(int tier) {
        if (!isStructureFormed) return this;
        if (runController != null) return addEnergyTierLine(runController.getRecipeMapWorkable());
        return addTier(getSyncer().syncInt(tier), 0);
    }

    public MultiblockUIBuilder addEnergyTierLine(MultiblockRecipeLogic logic) {
        if (!isStructureFormed) return this;
        long voltage = getSyncer().syncLong(logic::getMaxVoltage);
        if (voltage > 0) addTier(GTUtility.getOCTierByVoltage(voltage), voltage);
        if (runController != null) addRunStatus(logic);
        return this;
    }

    private MultiblockUIBuilder addTier(int tier, long voltage) {
        if (tier < GTValues.ULV || tier > GTValues.MAX_TRUE) return this;
        IKey name = KeyUtil.string(GTValues.VOCNF[tier]);
        if (voltage > 0 && voltage != GTValues.VOC[tier]) {
            name = KeyUtil.lang("gregtech.multiblock.exact_voltage", name, KeyUtil.number(voltage));
        }
        addHoverableKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.max_recipe_tier", name),
                KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.max_recipe_tier_hover"));
        return this;
    }

    private void addRunStatus(MultiblockRecipeLogic logic) {
        int preference = getSyncer().syncInt(logic::getUserOverclockTier);
        int effective = getSyncer().syncInt(logic::getEffectiveOverclockTier);
        IKey ceiling = effective > 0 ? KeyUtil.string(GTValues.VOCNF[effective]) :
                KeyUtil.lang("gregtech.run.off");
        addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.run.oc_status",
                RunSettingsPanel.overclockName(preference), ceiling));

        int limit = getSyncer().syncInt(logic::getTotalParallelLimit);
        int threads = getSyncer().syncInt(logic::getThreadLimit);
        boolean cross = getSyncer().syncBoolean(logic::isCrossRecipeParallelEnabled);
        boolean hasThreadHatch = getSyncer().syncBoolean(
                () -> cross && !runController.getAbilities(MultiblockAbility.THREAD_HATCH).isEmpty());
        boolean parallel = getSyncer().syncBoolean(() -> limit > 1 || logic.usesParallelScheduler());
        IKey mode = cross ? KeyUtil.lang("gregtech.run.cross") :
                threads > 1 ? KeyUtil.lang("gregtech.run.threaded", threads) :
                        KeyUtil.lang(parallel ? "gregtech.run.parallel" : "gregtech.run.serial");

        CrossRecipeParallelScheduler scheduler = logic.getCrossRecipeScheduler();
        boolean scheduled = getSyncer().syncBoolean(() -> scheduler != null && scheduler.hasActiveSlots());
        int occupied = getSyncer().syncInt(() -> scheduled ? scheduler.getTotalParallelCount() :
                logic.getProgress() > 0 ? Math.max(1, logic.getParallelRecipesPerformed()) : 0);
        int pending = getSyncer().syncInt(() -> scheduled ? scheduler.getRunningParallelCount() : occupied);
        int paused = getSyncer().syncInt(() -> {
            if (!logic.isWorkingEnabled()) return pending;
            if (scheduled) return scheduler.getPausedParallelCount();
            return logic.isPaused() || logic.isHasNotEnoughEnergy() ? pending : 0;
        });
        addKey(KeyUtil.lang(TextFormatting.AQUA, "gregtech.run.parallel_status", mode, occupied, limit));
        if (scheduled || paused > 0) {
            addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.run.slot_status",
                    pending - paused, paused, occupied - pending));
        }
        if (hasThreadHatch) {
            addKey(KeyUtil.lang(TextFormatting.GOLD, "gregtech.run.shared_limit"));
        }
    }

    /**
     * Adds the exact EU/t that this multiblock needs to run.
     * <br>
     * Added if the structure is formed and if the passed value is greater than zero.
     */
    public MultiblockUIBuilder addEnergyUsageExactLine(long energyUsage) {
        if (!isStructureFormed) return this;
        energyUsage = getSyncer().syncLong(energyUsage);
        if (energyUsage > 0) {
            String energyFormatted = TextFormattingUtil.formatNumbers(energyUsage);
            // wrap in text component to keep it from being formatted
            int tier = GTUtility.getOCTierByVoltage(energyUsage);
            var voltageName = KeyUtil.string(GTValues.VOCNF[tier]);

            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.energy_consumption", energyFormatted, voltageName));
        }
        return this;
    }

    /**
     * Adds the max EU/t that this multiblock can produce.
     * <br>
     * Added if the structure is formed and if the max voltage is not zero and greater than the recipe EU/t.
     */
    public MultiblockUIBuilder addEnergyProductionLine(long maxVoltage, long recipeEUt) {
        if (!isStructureFormed) return this;
        maxVoltage = getSyncer().syncLong(maxVoltage);
        recipeEUt = getSyncer().syncLong(recipeEUt);
        if (maxVoltage != 0 && maxVoltage >= recipeEUt) {
            String energyFormatted = TextFormattingUtil.formatNumbers(maxVoltage);
            // wrap in text component to keep it from being formatted
            int tier = GTUtility.getFloorTierByVoltage(maxVoltage);
            var voltageName = KeyUtil.string(GTValues.VOCNF[tier]);

            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.max_energy_per_tick", energyFormatted, voltageName));
        }
        return this;
    }

    /**
     * Adds the max EU/t that this multiblock can produce, including how many amps. Recommended for multi-amp outputting
     * multis.
     * <br>
     * Added if the structure is formed, if the amperage is greater than zero and if the max voltage is greater than
     * zero.
     */
    public MultiblockUIBuilder addEnergyProductionAmpsLine(long maxVoltage, int amperage) {
        if (!isStructureFormed) return this;
        maxVoltage = getSyncer().syncLong(maxVoltage);
        amperage = getSyncer().syncInt(amperage);
        if (maxVoltage != 0 && amperage != 0) {
            String energyFormatted = TextFormattingUtil.formatNumbers(maxVoltage);
            // wrap in text component to keep it from being formatted
            int tier = GTUtility.getFloorTierByVoltage(maxVoltage);
            var voltageName = KeyUtil.string(GTValues.VOCNF[tier]);

            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.max_energy_per_tick_amps",
                    energyFormatted, amperage, voltageName));
        }
        return this;
    }

    /**
     * Adds the max CWU/t that this multiblock can use.
     * <br>
     * Added if the structure is formed and if the max CWU/t is greater than zero.
     */
    public MultiblockUIBuilder addComputationUsageLine(int maxCWUt) {
        if (!isStructureFormed) return this;
        maxCWUt = getSyncer().syncInt(maxCWUt);
        if (maxCWUt > 0) {
            var computation = KeyUtil.number(TextFormatting.AQUA, maxCWUt);
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.computation.max", computation));
        }
        return this;
    }

    /**
     * Adds a currently used CWU/t line.
     * <br>
     * Added if the structure is formed, the machine is active, and the current CWU/t is greater than zero.
     */
    public MultiblockUIBuilder addComputationUsageExactLine(int currentCWUt) {
        if (!isStructureFormed) return this;
        currentCWUt = getSyncer().syncInt(currentCWUt);
        if (isActive && currentCWUt > 0) {
            var computation = KeyUtil.number(TextFormatting.AQUA, currentCWUt, " CWU/t");
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.computation.usage", computation));
        }
        return this;
    }

    /**
     * Adds a three-state indicator line, showing if the machine is running, paused, or idling.
     * <br>
     * Added if the structure is formed.
     */
    public MultiblockUIBuilder addWorkingStatusLine() {
        if (!isStructureFormed) return this;

        if (!isWorkingEnabled) {
            addKey(pausedKey);
        } else if (isActive) {
            addKey(runningKey);
        } else {
            addKey(idlingKey);
        }
        return this;
    }

    /**
     * Adds the "Work Paused." line.
     * <br>
     * Added if working is not enabled, or if the checkState passed parameter is false. Also added only if formed.
     */
    public MultiblockUIBuilder addWorkPausedLine(boolean checkState) {
        if (!isStructureFormed) return this;
        if (!checkState || !isWorkingEnabled) {
            addKey(pausedKey);
        }
        return this;
    }

    /**
     * Adds the "Running Perfectly." line.
     * <br>
     * Added if machine is active, or if the checkState passed parameter is false. Also added only if formed.
     */
    public MultiblockUIBuilder addRunningPerfectlyLine(boolean checkState) {
        if (!isStructureFormed) return this;
        if (!checkState || isActive) {
            addKey(runningKey);
        }
        return this;
    }

    /**
     * Adds the "Idling." line.
     * <br>
     * Added if the machine is not active and working is enabled, or if the checkState passed parameter is false. Also
     * added only if formed.
     */
    public MultiblockUIBuilder addIdlingLine(boolean checkState) {
        if (!isStructureFormed) return this;
        if (!checkState || (isWorkingEnabled && !isActive)) {
            addKey(idlingKey);
        }
        return this;
    }

    /**
     * Adds a progress line that displays recipe progress as "time / total time (percentage)".
     * <br>
     * Added if structure is formed and the machine is active.
     *
     * @param progress    current progress.
     * @param maxProgress total progress to be made.
     */
    public MultiblockUIBuilder addProgressLine(int progress, int maxProgress) {
        if (!isStructureFormed || !isActive) return this;

        progress = getSyncer().syncInt(progress);
        maxProgress = getSyncer().syncInt(maxProgress);

        if (maxProgress <= 20) {
            addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.recipe_progress.ticks",
                    // %02d is not supported by lang
                    String.format("%02d", progress), String.format("%02d", maxProgress),
                    (float) progress / maxProgress * 100f));
        } else {
            addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.recipe_progress.seconds",
                    progress / 20f, maxProgress / 20f, (float) progress / maxProgress * 100f));
        }

        return this;
    }

    /**
     * Adds a progress line that displays recipe progress as "time / total time (percentage)".
     * <br>
     * Added if structure is formed and the machine is active.
     *
     */
    public MultiblockUIBuilder addComputationProgressLine(ComputationRecipeLogic crl) {
        if (!isStructureFormed || !isActive) return this;

        int progress = getSyncer().syncInt(crl.getProgress());
        int maxProgress = getSyncer().syncInt(crl.getMaxProgress());
        int maxCwu = getSyncer().syncInt(() -> crl.getComputationProvider().getMaxCWUt());

        if (crl.shouldShowDuration()) {
            addKey(IKey.str("%s / %s CWU", KeyUtil.number(progress), KeyUtil.number(maxProgress))
                    .style(TextFormatting.GRAY));
        } else {
            // do fancy things
            int cwuRate = getSyncer().syncInt(crl.getCurrentDrawnCWUt());
            int currentCwu = progress * cwuRate;
        }
        return this;
    }

    /**
     * Adds a line indicating how many parallels this multi can potentially perform.
     * <br>
     * Added if structure is formed and the number of parallels is greater than one.
     */
    public MultiblockUIBuilder addParallelsLine(int numParallels) {
        if (!isStructureFormed || runController != null) return this;
        numParallels = getSyncer().syncInt(numParallels);
        if (numParallels > 1) {
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.parallel",
                    KeyUtil.number(TextFormatting.DARK_PURPLE, numParallels)));
        }
        return this;
    }

    /**
     * Adds a cross-recipe parallel status line showing used/available parallel and total EU/t consumption.
     * <br>
     * Added if structure is formed.
     *
     * @param runningParallel the number of currently running parallels
     * @param totalParallel   the total parallel budget
     * @param totalEUt        the total EU/t being consumed by all active slots
     * @deprecated Use {@link #addCrossRecipeOrProgressDisplay(MultiblockRecipeLogic)} instead, which properly
     *             syncs the branch condition and slot iteration to prevent client/server buffer desynchronization.
     */
    @Deprecated
    public MultiblockUIBuilder addCrossRecipeParallelLine(int runningParallel, int totalParallel, long totalEUt) {
        if (!isStructureFormed) return this;
        runningParallel = getSyncer().syncInt(runningParallel);
        totalParallel = getSyncer().syncInt(totalParallel);
        totalEUt = getSyncer().syncLong(totalEUt);

        addKey(KeyUtil.lang(TextFormatting.AQUA,
                "gregtech.multiblock.cross_recipe_parallel.status",
                runningParallel, totalParallel,
                KeyUtil.number(TextFormatting.RED, totalEUt)));
        return this;
    }

    /**
     * Adds a cross-recipe parallel slot progress line.
     * <br>
     * Added if structure is formed.
     *
     * @param slotIndex   the slot index
     * @param progress    the slot's current progress (ticks)
     * @param maxProgress the slot's max progress (ticks)
     * @param eut         the slot's EU/t consumption
     * @deprecated Use {@link #addCrossRecipeOrProgressDisplay(MultiblockRecipeLogic)} instead, which properly
     *             syncs the branch condition and slot iteration to prevent client/server buffer desynchronization.
     */
    @Deprecated
    public MultiblockUIBuilder addCrossRecipeSlotLine(int slotIndex, int progress, int maxProgress, long eut) {
        return addCrossRecipeSlotLine(slotIndex, "", 1, progress, maxProgress, eut);
    }

    /**
     * @deprecated Use {@link #addCrossRecipeOrProgressDisplay(MultiblockRecipeLogic)} instead, which properly
     *             syncs the branch condition and slot iteration to prevent client/server buffer desynchronization.
     */
    @Deprecated
    public MultiblockUIBuilder addCrossRecipeSlotLine(int slotIndex, @NotNull String recipeName, int parallelCount,
                                                      int progress, int maxProgress, long eut) {
        if (!isStructureFormed) return this;
        slotIndex = getSyncer().syncInt(slotIndex);
        recipeName = getSyncer().syncString(recipeName);
        parallelCount = Math.max(1, getSyncer().syncInt(parallelCount));
        progress = getSyncer().syncInt(progress);
        maxProgress = getSyncer().syncInt(maxProgress);
        eut = getSyncer().syncLong(eut);

        if (maxProgress > 0) {
            float percent = Math.min(100f, Math.max(0f, (float) progress / maxProgress * 100f));
            if (recipeName.isEmpty()) {
                addKey(KeyUtil.lang(TextFormatting.GRAY,
                        "gregtech.multiblock.cross_recipe_parallel.slot",
                        slotIndex + 1, progress / 20f, maxProgress / 20f, percent,
                        KeyUtil.number(TextFormatting.RED, eut)));
            } else {
                addKey(KeyUtil.lang(TextFormatting.GRAY,
                        "gregtech.multiblock.cross_recipe_parallel.slot_named",
                        slotIndex + 1,
                        KeyUtil.string(TextFormatting.YELLOW, recipeName),
                        parallelCount,
                        progress / 20f, maxProgress / 20f, percent,
                        KeyUtil.number(TextFormatting.RED, eut)));
            }
        }
        return this;
    }

    /**
     * Maximum number of cross-recipe parallel slots displayed in the GUI.
     */
    private static final int MAX_CROSS_RECIPE_DISPLAY_SLOTS = 8;

    /**
     * Adds either cross-recipe parallel display or standard progress + recipe output display,
     * depending on the logic's current mode. The branch condition is synced via the internal
     * syncer so that server and client always take the same path, preventing buffer read/write
     * desynchronization.
     * <br>
     * Added if the structure is formed.
     *
     * @param logic the multiblock recipe logic to display
     */
    public MultiblockUIBuilder addCrossRecipeOrProgressDisplay(@NotNull MultiblockRecipeLogic logic) {
        if (!isStructureFormed) return this;

        // Sync the branch condition so both sides take the same path
        boolean scheduled = getSyncer().syncBoolean(() -> logic.getCrossRecipeScheduler() != null &&
                logic.getCrossRecipeScheduler().hasActiveSlots());

        if (scheduled) {
            addSyncedCrossRecipeDisplay(logic);
        } else {
            addProgressLine(logic.getProgress(), logic.getMaxProgress())
                    .addRecipeOutputLine(logic);
        }
        return this;
    }

    /**
     * Internal helper that renders all cross-recipe parallel scheduler data with proper syncer
     * calls for each dynamic field, ensuring server/client buffer alignment.
     *
     * <p>Slots with the same recipe name and duration are merged into a single display line
     * to avoid visual fragmentation from temporal drift (see {@link CrossRecipeParallelScheduler}
     * class Javadoc).
     */
    private void addSyncedCrossRecipeDisplay(@NotNull MultiblockRecipeLogic logic) {
        CrossRecipeParallelScheduler scheduler = logic.getCrossRecipeScheduler();
        // Unpowered machines reserve virtual EU/t for scheduling only.
        boolean virtualPower = logic instanceof NoEnergyMultiblockRecipeLogic;

        long totalEUt = getSyncer().syncLong(() -> virtualPower || !logic.isWorkingEnabled() ? 0 :
                scheduler.getTotalEnergyConsumption());
        if (runController == null) {
            int total = getSyncer().syncInt(() -> scheduler.getTotalParallelCount());
            int limit = getSyncer().syncInt(() -> scheduler.getParallelLimit());
            addKey(KeyUtil.lang(TextFormatting.AQUA, "gregtech.run.occupied", total, limit));
        }
        if (!virtualPower) {
            addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.run.draw", KeyUtil.number(totalEUt)));
        }

        // Use merged display slots to combine fragmented slots with the same recipe and duration
        List<CrossRecipeParallelScheduler.MergedSlotDisplay> mergedSlots =
                (scheduler != null) ? scheduler.getMergedDisplaySlots() : Collections.emptyList();
        // Sync merged slot count to ensure both sides iterate the same number of times
        int slotCount = getSyncer().syncInt(
                () -> Math.min(mergedSlots.size(), MAX_CROSS_RECIPE_DISPLAY_SLOTS));

        for (int i = 0; i < slotCount; i++) {
            CrossRecipeParallelScheduler.MergedSlotDisplay merged =
                    (i < mergedSlots.size()) ? mergedSlots.get(i) : null;

            // Always sync slot data to keep buffer alignment
            int slotIndex = getSyncer().syncInt(merged != null ? merged.slotIndex : 0);
            String recipeName = getSyncer().syncString(merged != null ? merged.recipeName : "");
            int parallelCount = Math.max(1, getSyncer().syncInt(
                    merged != null ? merged.totalParallelCount : 1));
            int totalOperations = getSyncer().syncInt(
                    merged != null ? merged.totalOperations : 1);
            int progress = getSyncer().syncInt(merged != null ? merged.progress : 0);
            int maxProgress = getSyncer().syncInt(merged != null ? merged.maxProgress : 0);
            long eut = getSyncer().syncLong(merged == null || virtualPower ? 0 : merged.totalEUt);

            if (maxProgress > 0) {
                float percent = Math.min(100f, Math.max(0f, (float) progress / maxProgress * 100f));
                int displayCount = Math.max(parallelCount, totalOperations);
                boolean isBatched = totalOperations > parallelCount;
                if (recipeName.isEmpty()) {
                    addKey(KeyUtil.lang(TextFormatting.GRAY,
                            "gregtech.multiblock.cross_recipe_parallel.slot",
                            slotIndex + 1, progress / 20f, maxProgress / 20f, percent,
                            KeyUtil.number(TextFormatting.RED, eut)));
                } else if (isBatched) {
                    int batchMultiplier = totalOperations / Math.max(1, parallelCount);
                    addKey(KeyUtil.lang(TextFormatting.GRAY,
                            "gregtech.multiblock.cross_recipe_parallel.slot_named_batch",
                            slotIndex + 1,
                            KeyUtil.string(TextFormatting.YELLOW, recipeName),
                            displayCount, batchMultiplier,
                            progress / 20f, maxProgress / 20f, percent,
                            KeyUtil.number(TextFormatting.RED, eut)));
                } else {
                    addKey(KeyUtil.lang(TextFormatting.GRAY,
                            "gregtech.multiblock.cross_recipe_parallel.slot_named",
                            slotIndex + 1,
                            KeyUtil.string(TextFormatting.YELLOW, recipeName),
                            displayCount,
                            progress / 20f, maxProgress / 20f, percent,
                            KeyUtil.number(TextFormatting.RED, eut)));
                }
            }
        }
    }

    /**
     * Adds a warning line when the machine is low on power.
     * <br>
     * Added if the structure is formed and if the supplier returns true.
     */
    public MultiblockUIBuilder addLowPowerLine(@NotNull BooleanSupplier isLowPower) {
        if (!isStructureFormed) return this;
        if (getSyncer().syncBoolean(isLowPower)) {
            addKey(KeyUtil.lang(TextFormatting.YELLOW, "gregtech.multiblock.not_enough_energy"));
        }
        return this;
    }

    /**
     * Adds a warning line when the machine is low on power.
     * <br>
     * Added if the structure is formed and if the passed parameter is true.
     */
    public MultiblockUIBuilder addLowPowerLine(boolean isLowPower) {
        return addLowPowerLine(() -> isLowPower);
    }

    /**
     * Adds a warning line when the machine is low on computation.
     * <br>
     * Added if the structure is formed and if the passed parameter is true.
     */
    public MultiblockUIBuilder addLowComputationLine(boolean isLowComputation) {
        if (!isStructureFormed) return this;
        if (getSyncer().syncBoolean(isLowComputation)) {
            addKey(KeyUtil.lang(TextFormatting.YELLOW,
                    "gregtech.multiblock.computation.not_enough_computation"));
        }
        return this;
    }

    /**
     * Adds a warning line when the machine's dynamo tier is too low for current conditions.
     * <br>
     * Added if the structure is formed and if the passed parameter is true.
     */
    public MultiblockUIBuilder addLowDynamoTierLine(boolean isTooLow) {
        if (!isStructureFormed) return this;
        if (getSyncer().syncBoolean(isTooLow)) {
            addKey(KeyUtil.lang(TextFormatting.YELLOW,
                    "gregtech.multiblock.not_enough_energy_output"));
        }
        return this;
    }

    /**
     * Adds warning line(s) when the machine has maintenance problems.
     * <br>
     * Added if there are any maintenance problems, one line per problem as well as a header. <br> Will check the config
     * setting for if maintenance is enabled automatically.
     */
    public MultiblockUIBuilder addMaintenanceProblemLines(byte maintenanceProblems, boolean warning) {
        if (!isStructureFormed || !ConfigHolder.machines.enableMaintenance) return this;
        maintenanceProblems = getSyncer().syncByte(maintenanceProblems);

        if (warning && maintenanceProblems < 0b111111 && maintenanceProblems > 0b000000 ||
                !warning && maintenanceProblems == 0b000000) {
            addKey(KeyUtil.lang(TextFormatting.YELLOW,
                    "gregtech.multiblock.universal.has_problems"));

            // Wrench
            if ((maintenanceProblems & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.WRENCH.get(Materials.Iron)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.wrench"))
                        .newLine());
            }

            // Screwdriver
            if (((maintenanceProblems >> 1) & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.SCREWDRIVER.get(Materials.Iron)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.screwdriver"))
                        .newLine());
            }

            // Soft Mallet
            if (((maintenanceProblems >> 2) & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.SOFT_MALLET.get(Materials.Wood)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.soft_mallet"))
                        .newLine());
            }

            // Hammer
            if (((maintenanceProblems >> 3) & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.HARD_HAMMER.get(Materials.Iron)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.hard_hammer"))
                        .newLine());
            }

            // Wire Cutters
            if (((maintenanceProblems >> 4) & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.WIRE_CUTTER.get(Materials.Iron)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.wire_cutter"))
                        .newLine());
            }

            // Crowbar
            if (((maintenanceProblems >> 5) & 1) == 0) {
                addOperation(richText -> richText
                        .add(new ItemDrawable(ToolItems.CROWBAR.get(Materials.Iron)))
                        .add(IKey.SPACE)
                        .add(KeyUtil.lang(TextFormatting.YELLOW,
                                "gregtech.multiblock.universal.problem.crowbar"))
                        .newLine());
            }
        }
        return this;
    }

    /**
     * Adds two error lines when the machine's muffler hatch is obstructed.
     * <br>
     * Added if the structure is formed and if the passed parameter is true.
     */
    public MultiblockUIBuilder addMufflerObstructedLine(boolean isObstructed) {
        if (!isStructureFormed) return this;
        if (getSyncer().syncBoolean(isObstructed)) {
            addKey(KeyUtil.lang(TextFormatting.RED,
                    "gregtech.multiblock.universal.muffler_obstructed"));
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.universal.muffler_obstructed_desc"));
        }
        return this;
    }

    public MultiblockUIBuilder addMufflerFullLine(boolean isMufflerFull) {
        if (!isStructureFormed) return this;
        if (getSyncer().syncBoolean(isMufflerFull)) {
            addKey(KeyUtil.lang(TextFormatting.RED,
                    "gregtech.multiblock.universal.muffler_full"));
            addKey(KeyUtil.lang(TextFormatting.GRAY,
                    "gregtech.multiblock.universal.muffler_full_desc"));
        }
        return this;
    }

    /**
     * Adds a fuel consumption line showing the fuel name and the number of ticks per recipe run.
     * <br>
     * Added if structure is formed, the machine is active, and the passed fuelName parameter is not null.
     */
    public MultiblockUIBuilder addFuelNeededLine(String fuelAmount, int previousRecipeDuration) {
        if (fuelAmount == null) return this;
        return addFuelNeededLine(() -> fuelAmount, () -> previousRecipeDuration);
    }

    public MultiblockUIBuilder addFuelNeededLine(@NotNull Supplier<@Nullable String> fuelAmount,
                                                 @NotNull IntSupplier previousRecipeDuration) {
        if (!isStructureFormed || !isActive) return this;
        Supplier<String> syncedFuelAmountSupplier = () -> {
            String value = fuelAmount.get();
            return value == null ? "" : value;
        };
        String syncedFuelAmount = getSyncer().syncObject(syncedFuelAmountSupplier, ByteBufAdapters.STRING);
        if (syncedFuelAmount.isEmpty()) return this;
        int syncedPreviousRecipeDuration = getSyncer().syncInt(previousRecipeDuration);
        addKey(KeyUtil.lang(TextFormatting.GRAY,
                "gregtech.multiblock.turbine.fuel_needed",
                KeyUtil.string(TextFormatting.RED, syncedFuelAmount),
                KeyUtil.number(TextFormatting.AQUA, syncedPreviousRecipeDuration)));
        return this;
    }

    /**
     * Adds the name of a recipe map to the display.
     *
     * @param map the {@link RecipeMap} to get the name of
     */
    public MultiblockUIBuilder addRecipeMapLine(@Nullable RecipeMap<?> map) {
        if (!isStructureFormed) return this;

        String key = getSyncer().syncString(map == null ? "" : map.getTranslationKey());
        if (key.isEmpty()) return this;
        IKey mapName = KeyUtil.lang(TextFormatting.YELLOW, key);
        addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.machine_mode", mapName));

        return this;
    }

    /**
     * Adds the current outputs of a recipe from recipe logic. Items then fluids.
     *
     * @param arl an instance of an {@link AbstractRecipeLogic} to gather the outputs from.
     */
    public MultiblockUIBuilder addRecipeOutputLine(@NotNull AbstractRecipeLogic arl) {
        return addRecipeOutputLine(arl, DEFAULT_MAX_RECIPE_LINES);
    }

    /**
     * Adds the current outputs of a recipe from recipe logic. Items then fluids.
     *
     * @param arl      an instance of an {@link AbstractRecipeLogic} to gather the outputs from.
     * @param maxLines the maximum number of lines to print until truncating with {@code ...}
     */
    public MultiblockUIBuilder addRecipeOutputLine(AbstractRecipeLogic arl, int maxLines) {
        // todo recipe is null on first load, fix in the future
        Recipe recipe;
        boolean batch = getSyncer().syncBoolean(arl::isBatchEnable);
        if (batch) recipe = arl.getShowRecipes();
        else recipe = arl.getPreviousRecipe();

        if (getSyncer().syncBoolean(recipe == null)) return this;
        RecipeMap<?> map = arl.getRecipeMap();
        if (getSyncer().syncBoolean(map == null)) return this;

        Recipe trimmed = null;
        if (isServer()) {
            MetaTileEntity mte = arl.getMetaTileEntity();
            trimmed = Recipe.trimRecipeOutputs(recipe, map, mte.getItemOutputLimit(), mte.getFluidOutputLimit());
        }
        int p;
        if (batch) p = 1;
        else p = getSyncer().syncInt(arl.getParallelRecipesPerformed());
        if (p == 0) p = 1;

        long eut = getSyncer().syncLong(trimmed == null ? 0 : trimmed.getEUt());
        long maxVoltage = getSyncer().syncLong(arl::getMaximumOverclockVoltage);
        int maxProgress = getSyncer().syncInt(arl.getMaxProgress());

        if (maxProgress == 0) return this;

        List<ItemStack> itemOutputs = new ArrayList<>();
        List<ChancedItemOutput> chancedItemOutputs = new ArrayList<>();
        List<FluidStack> fluidOutputs = new ArrayList<>();
        List<ChancedFluidOutput> chancedFluidOutputs = new ArrayList<>();

        if (isServer()) {
            // recipe searching has to be done server only
            itemOutputs.addAll(trimmed.getOutputs());
            chancedItemOutputs.addAll(trimmed.getChancedOutputs().getChancedEntries());
            fluidOutputs.addAll(trimmed.getFluidOutputs());
            chancedFluidOutputs.addAll(trimmed.getChancedFluidOutputs().getChancedEntries());
        }

        itemOutputs = getSyncer().syncCollection(itemOutputs, ByteBufAdapters.ITEM_STACK);
        fluidOutputs = getSyncer().syncCollection(fluidOutputs, ByteBufAdapters.FLUID_STACK);
        chancedItemOutputs = getSyncer().syncCollection(chancedItemOutputs, GTByteBufAdapters.CHANCED_ITEM_OUTPUT);
        chancedFluidOutputs = getSyncer().syncCollection(chancedFluidOutputs, GTByteBufAdapters.CHANCED_FLUID_OUTPUT);

        addKey(KeyUtil.lang(TextFormatting.GRAY, "gregtech.gui.multiblock.recipe_producing"), Operation::addLine);

        int recipeTier = GTUtility.getTierByVoltage(eut);
        int machineTier = GTUtility.getOCTierByVoltage(maxVoltage);

        // items

        Object2IntMap<ItemStack> itemMap = GTHashMaps.fromItemStackCollection(itemOutputs);

        for (var stack : itemMap.keySet()) {
            addItemOutputLine(stack, (long) itemMap.getInt(stack) * p, maxProgress);
        }

        for (var chancedItemOutput : chancedItemOutputs) {
            // noinspection DataFlowIssue
            int chance = getSyncer()
                    .syncInt(() -> map.chanceFunction.getBoostedChance(chancedItemOutput, recipeTier, machineTier));
            int count = chancedItemOutput.getIngredient().getCount() * p;
            addChancedItemOutputLine(chancedItemOutput, count, chance, maxProgress);
        }

        // fluids

        Object2IntMap<FluidStack> fluidMap = GTHashMaps.fromFluidCollection(fluidOutputs);

        for (var stack : fluidMap.keySet()) {
            addFluidOutputLine(stack, (long) fluidMap.getInt(stack) * p, maxProgress);
        }

        for (var chancedFluidOutput : chancedFluidOutputs) {
            // noinspection DataFlowIssue
            int chance = getSyncer()
                    .syncInt(() -> map.chanceFunction.getBoostedChance(chancedFluidOutput, recipeTier, machineTier));
            int count = chancedFluidOutput.getIngredient().amount * p;
            addChancedFluidOutputLine(chancedFluidOutput, count, chance, maxProgress);
        }
        return this;
    }

    /**
     * Add an item output of a recipe to the display.
     *
     * @param stack        the {@link ItemStack} to display.
     * @param recipeLength the recipe length, in ticks.
     */
    private void addItemOutputLine(@NotNull ItemStack stack, long count, int recipeLength) {
        IKey name = KeyUtil.string(TextFormatting.AQUA, stack.getDisplayName());
        IKey amount = KeyUtil.number(TextFormatting.GOLD, count);
        IKey rateSecond = KeyUtil.string(TextFormatting.WHITE,
                formatPerSecond(getSyncer().syncInt(recipeLength), count));
        IKey rateMinute = KeyUtil.string(TextFormatting.WHITE,
                formatPerMinute(getSyncer().syncInt(recipeLength), count));
        IKey rateHour = KeyUtil.string(TextFormatting.WHITE,
                formatPerHour(getSyncer().syncInt(recipeLength), count));
        IKey rateDay = KeyUtil.string(TextFormatting.WHITE,
                formatPerDay(getSyncer().syncInt(recipeLength), count));


        addKey(new GTObjectDrawable(stack, count)
                .asIcon()
                .asHoverable()
                .addTooltipLine(formatRecipeData(name, amount))
                .addTooltipLine(rateSecond)
                .addTooltipLine(rateMinute)
                .addTooltipLine(rateHour)
                .addTooltipLine(rateDay)
                , Operation::add);
    }

    /**
     * Add the fluid outputs of a recipe to the display.
     *
     * @param stack        a {@link FluidStack}s to display.
     * @param recipeLength the recipe length, in ticks.
     */
    private void addFluidOutputLine(@NotNull FluidStack stack, long count, int recipeLength) {
        IKey name = KeyUtil.fluid(TextFormatting.AQUA, stack);
        IKey amount = KeyUtil.number(TextFormatting.GOLD, count);
        IKey rateSecond = KeyUtil.string(TextFormatting.WHITE,
                formatPerSecond(getSyncer().syncInt(recipeLength), count));
        IKey rateMinute = KeyUtil.string(TextFormatting.WHITE,
                formatPerMinute(getSyncer().syncInt(recipeLength), count));
        IKey rateHour = KeyUtil.string(TextFormatting.WHITE,
                formatPerHour(getSyncer().syncInt(recipeLength), count));
        IKey rateDay = KeyUtil.string(TextFormatting.WHITE,
                formatPerDay(getSyncer().syncInt(recipeLength), count));

        addKey(new GTObjectDrawable(stack, count)
                .asIcon()
                .asHoverable()
                        .addTooltipLine(formatRecipeData(name, amount))
                        .addTooltipLine(rateSecond)
                        .addTooltipLine(rateMinute)
                        .addTooltipLine(rateHour)
                        .addTooltipLine(rateDay)
                , Operation::add);
    }

    /**
     * Add a chanced item output of a recipe to the display.
     *
     * @param recipeLength max duration of the recipe
     */
    private void addChancedItemOutputLine(@NotNull ChancedItemOutput output,
                                          int count, int chance, int recipeLength) {
        IKey name = KeyUtil.string(TextFormatting.AQUA, output.getIngredient().getDisplayName());
        IKey amount = KeyUtil.number(TextFormatting.GOLD, count);
        IKey rateSecond = KeyUtil.string(TextFormatting.WHITE,
                formatPerSecond(getSyncer().syncInt(recipeLength), count));
        IKey rateMinute = KeyUtil.string(TextFormatting.WHITE,
                formatPerMinute(getSyncer().syncInt(recipeLength), count));
        IKey rateHour = KeyUtil.string(TextFormatting.WHITE,
                formatPerHour(getSyncer().syncInt(recipeLength), count));
        IKey rateDay = KeyUtil.string(TextFormatting.WHITE,
                formatPerDay(getSyncer().syncInt(recipeLength), count));

        addKey(new GTObjectDrawable(output, count)
                .setBoostFunction(entry -> chance)
                .asIcon()
                .asHoverable()
                        .addTooltipLine(formatRecipeData(name, amount))
                        .addTooltipLine(rateSecond)
                        .addTooltipLine(rateMinute)
                        .addTooltipLine(rateHour)
                        .addTooltipLine(rateDay)
                , Operation::add);
    }

    /**
     * Add a chanced fluid output of a recipe to the display.
     *
     * @param recipeLength max duration of the recipe
     */
    private void addChancedFluidOutputLine(ChancedFluidOutput output,
                                           int count, int chance, int recipeLength) {
        IKey name = KeyUtil.fluid(TextFormatting.AQUA, output.getIngredient());
        IKey amount = KeyUtil.number(TextFormatting.GOLD, count);
        IKey rateSecond = KeyUtil.string(TextFormatting.WHITE,
                formatPerSecond(getSyncer().syncInt(recipeLength), count));
        IKey rateMinute = KeyUtil.string(TextFormatting.WHITE,
                formatPerMinute(getSyncer().syncInt(recipeLength), count));
        IKey rateHour = KeyUtil.string(TextFormatting.WHITE,
                formatPerHour(getSyncer().syncInt(recipeLength), count));
        IKey rateDay = KeyUtil.string(TextFormatting.WHITE,
                formatPerDay(getSyncer().syncInt(recipeLength), count));

        addKey(new GTObjectDrawable(output, count)
                .setBoostFunction(entry -> chance)
                .asIcon()
                        .asHoverable()
                        .addTooltipLine(formatRecipeData(name, amount))
                        .addTooltipLine(rateSecond)
                        .addTooltipLine(rateMinute)
                        .addTooltipLine(rateHour)
                        .addTooltipLine(rateDay)
                , Operation::add);
    }

    /** Insert an empty line into the text list. */
    public MultiblockUIBuilder addEmptyLine() {
        addKey(IKey.LINE_FEED);
        return this;
    }

    /** Add custom text dynamically, allowing for custom application logic. */
    public MultiblockUIBuilder addCustom(BiConsumer<KeyManager, UISyncer> customConsumer) {
        InternalSyncer stream = getSyncer();
        if (runController == null) {
            customConsumer.accept(this::addOperation, stream);
        } else if (isServer()) {
            int start = stream.internal.writerIndex();
            stream.internal.writeInt(0);
            customConsumer.accept(this::addOperation, stream);
            stream.internal.setInt(start, stream.internal.writerIndex() - start - Integer.BYTES);
        } else {
            int length = stream.internal.readInt();
            if (runController.isStructureFormed() == isStructureFormed) {
                customConsumer.accept(this::addOperation, stream);
            } else {
                stream.internal.skipBytes(length);
            }
        }
        return this;
    }

    public boolean isEmpty() {
        return this.operations.isEmpty();
    }

    public void clear() {
        this.operations.clear();
    }

    protected boolean hasChanged() {
        if (this.action == null) return false;
        return getSyncer().hasChanged();
    }

    public void sync(String key, PanelSyncManager syncManager) {
        syncManager.syncValue(key, this.syncHandler);
    }

    /**
     * Builds the passed in rich text with operations and drawables.
     *
     * @param richText the rich text to add drawables to
     */
    public void build(IRichTextBuilder<?> richText) {
        for (Operation op : operations) {
            op.accept(richText);
        }
    }

    private void onRebuild() {
        if (this.onRebuild != null) {
            this.onRebuild.run();
        }
    }

    /*
     * this is run on the server side to write values to the internal syncer
     * those values are then synced to the client and read back in the same order
     */
    private void runAction() {
        if (this.action != null) {
            this.action.accept(this);
        }
    }

    /**
     * The runnable is called prior to rebuilding, usually used for updating {@link #structureFormed(boolean)}
     *
     * @param onRebuild the runnable to run prior to rebuilding
     */
    public void onRebuild(Runnable onRebuild) {
        this.onRebuild = onRebuild;
    }

    private void addHoverableKey(IKey key, IDrawable... hover) {
        addKey(KeyUtil.setHover(key, hover));
    }

    private void addKey(IDrawable key) {
        addOperation(Operation.addLineSpace(key));
    }

    private void addKey(IDrawable key, Function<IDrawable, Operation> function) {
        addOperation(function.apply(key));
    }

    private void addOperation(@NotNull Operation op) {
        if (!isServer()) this.operations.add(op);
    }

    public class InternalSyncer implements UISyncer {

        private PacketBuffer internal = new PacketBuffer(Unpooled.buffer());
        private PacketBuffer previous;
        private final boolean isServer;

        private InternalSyncer(boolean isServer) {
            this.isServer = isServer;
        }

        private boolean isServer() {
            return this.isServer;
        }

        @Override
        public boolean syncBoolean(@NotNull BooleanSupplier initial) {
            if (isServer()) {
                boolean val = initial.getAsBoolean();
                internal.writeBoolean(val);
                return val;
            } else {
                return internal.readBoolean();
            }
        }

        @Override
        public int syncInt(@NotNull IntSupplier initial) {
            if (isServer()) {
                int val = initial.getAsInt();
                internal.writeInt(val);
                return val;
            } else {
                return internal.readInt();
            }
        }

        @Override
        public long syncLong(@NotNull LongSupplier initial) {
            if (isServer()) {
                long val = initial.getAsLong();
                internal.writeLong(val);
                return val;
            } else {
                return internal.readLong();
            }
        }

        @Override
        public byte syncByte(@NotNull ByteSupplier initial) {
            if (isServer()) {
                byte val = initial.getByte();
                internal.writeByte(val);
                return val;
            } else {
                return internal.readByte();
            }
        }

        @Override
        public double syncDouble(@NotNull DoubleSupplier initial) {
            if (isServer()) {
                double val = initial.getAsDouble();
                internal.writeDouble(val);
                return val;
            } else {
                return internal.readDouble();
            }
        }

        @Override
        public float syncFloat(@NotNull FloatSupplier initial) {
            if (isServer()) {
                float val = initial.getFloat();
                internal.writeFloat(val);
                return val;
            } else {
                return internal.readFloat();
            }
        }

        @Override
        @NotNull
        public <T> T syncObject(@NotNull Supplier<T> initial, IByteBufSerializer<T> serializer,
                                IByteBufDeserializer<T> deserializer) {
            if (isServer()) {
                T val = initial.get();
                serializer.serializeSafe(internal, Objects.requireNonNull(val));
                return val;
            } else {
                try {
                    return deserializer.deserialize(internal);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        }

        @Override
        public <T, C extends Collection<T>> C syncCollection(C initial, IByteBufSerializer<T> serializer,
                                                             IByteBufDeserializer<T> deserializer) {
            if (isServer()) {
                internal.writeVarInt(initial.size());
                initial.forEach(t -> serializer.serializeSafe(internal, t));
            } else {
                int size = internal.readVarInt();
                try {
                    for (int i = 0; i < size; i++) {
                        initial.add(deserializer.deserialize(internal));
                    }
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }
            return initial;
        }

        @Override
        public <T> T[] syncArray(T[] initial, IByteBufSerializer<T> serializer, IByteBufDeserializer<T> deserializer) {
            if (isServer()) {
                internal.writeVarInt(initial.length);
                for (T t : initial) {
                    serializer.serializeSafe(internal, t);
                }
            } else {
                initial = Arrays.copyOf(initial, internal.readVarInt());
                Arrays.setAll(initial, i -> deserializer.deserializeSafe(internal));
            }
            return initial;
        }

        public void readBuffer(ByteBuf buf) {
            clear();
            internal.clear();
            internal.writeBytes(buf);
        }

        public void writeBuffer(ByteBuf buf) {
            buf.writeBytes(internal, internal.readerIndex(), internal.readableBytes());
        }

        public boolean hasChanged() {
            PacketBuffer old = internal;
            internal = previous == null ? new PacketBuffer(Unpooled.buffer()) : previous;
            previous = old;
            internal.clear();
            clear();
            onRebuild();
            runAction();
            return !internal.equals(old);
        }
    }

    public class InternalSyncHandler extends SyncHandler {

        private InternalSyncHandler() {}

        @Override
        public void detectAndSendChanges(boolean init) {
            if (init || hasChanged()) {
                if (init) {
                    onRebuild();
                    runAction();
                }
                syncToClient(0, buf -> getSyncer().writeBuffer(buf));
            }
        }

        @Override
        public void readOnClient(int id, PacketBuffer buf) {
            if (id == 0) {
                getSyncer().readBuffer(buf);
                onRebuild();
                runAction();
            }
        }

        @Override
        public void readOnServer(int id, PacketBuffer buf) {}
    }
}
