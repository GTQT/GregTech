package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.heat.HeatAllocation;
import gregtech.api.metatileentity.multiblock.HeatMultiblockController;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.impl.HeatProperty;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.util.GTUtility;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.MustBeInvokedByOverriders;
import org.jetbrains.annotations.NotNull;

public class HeatMultiblockRecipeLogic extends MultiblockRecipeLogic {

    int recipeHeat;
    int recipeTemperature;
    protected int recipeOperatingTemperature;
    HeatMultiblockController metaTileEntity;

    public HeatMultiblockRecipeLogic(HeatMultiblockController tileEntity) {
        super(tileEntity);
        metaTileEntity = tileEntity;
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
    protected boolean drawEnergy(long recipeEUt, boolean simulate) {
        return true; // spoof energy being drawn
    }

    @Override
    public long getMaxVoltage() {
        return GTValues.V[calculateBousCount()];
    }

    @Override
    protected void runOverclockingLogic(OCParams ocParams, OCResult ocResult, RecipePropertyStorage propertyStorage,
                                        long maxVoltage) {
        ocParams.setEut(1L);
        super.runOverclockingLogic(ocParams, ocResult, propertyStorage, maxVoltage);
    }

    @Override
    public long getMaximumOverclockVoltage() {
        return getMaxVoltage();
    }

    @Override
    public long getInfoProviderEUt() {
        return recipeHeat;
    }

    @Override
    public boolean usesParallelScheduler() {
        // Scheduler slots bypass prepareRecipe and have no individual heat or temperature lock.
        return false;
    }

    private static int heatPerTick(Recipe recipe) {
        // HeatRecipeBuilder uses EUt=1 for lookup even when an explicit heat demand is present.
        int fallback = (int) Math.min(Integer.MAX_VALUE, Math.max(7L, recipe.getEUt()));
        return recipe.getProperty(HeatProperty.getInstance(), fallback);
    }

    private static int requiredTemperature(Recipe recipe) {
        int fallback = recipe.getEUt() == 0 ? 373 : 473 + 200 * GTUtility.getTierByVoltage(recipe.getEUt());
        return recipe.getProperty(TemperatureProperty.getInstance(), fallback);
    }

    private boolean checkTemperature(int required) {
        if (metaTileEntity.getTemperature() >= required) return true;
        setRecipeFailure(RecipeFailureCode.LOW_TEMPERATURE, required);
        return false;
    }

    @Override
    public boolean checkRecipe(@NotNull Recipe recipe) {
        int required = requiredTemperature(recipe);
        if (!checkTemperature(required)) return false;
        long perTick = appendEfficiency(heatPerTick(recipe));
        if (consumesHeat() && perTick > 0 && metaTileEntity.getUsableHeat(required) < perTick) {
            setRecipeFailure(RecipeFailureCode.LOW_HEAT, perTick);
            return false;
        }
        return super.checkRecipe(recipe);
    }

    private boolean lockOperatingTemperature(Recipe recipe) {
        int required = requiredTemperature(recipe);
        if (!checkTemperature(required)) return false;
        int heat = heatPerTick(recipe);
        long perTick = appendEfficiency(heat);
        int operating = required;
        if (consumesHeat() && perTick > 0) {
            int ticks = Math.min(HeatAllocation.DEFAULT_RESERVE_TICKS, Math.max(1, recipe.getDuration()));
            if (!HeatAllocation.hasStartupReserve(metaTileEntity.getUsableHeat(required), perTick, ticks)) {
                setRecipeFailure(RecipeFailureCode.LOW_HEAT, perTick);
                return false;
            }
            operating = metaTileEntity.getQualifiedOperatingTemperature(required, perTick * ticks);
        }
        recipeHeat = heat;
        recipeTemperature = required;
        recipeOperatingTemperature = operating;
        return true;
    }

    @Override
    public boolean prepareRecipe(Recipe recipe, IItemHandlerModifiable inputs, IMultipleTankHandler fluids) {
        // The final three-argument setupAndConsumeRecipeInputs overclocks before consuming any inputs.
        if (!lockOperatingTemperature(recipe)) return false;
        boolean started = false;
        try {
            started = super.prepareRecipe(recipe, inputs, fluids);
            if (!started && getRecipeFailure().getCode() == RecipeFailureCode.LOW_HEAT) {
                setRecipeFailure(RecipeFailureCode.LOW_HEAT, appendEfficiency(recipeHeat));
            }
            return started;
        } finally {
            if (!started) clearHeatRequirements();
        }
    }

    @Override
    protected boolean hasEnoughPower(long eut, int duration) {
        long perTick = appendEfficiency(recipeHeat);
        return !consumesHeat() || perTick <= 0 || HeatAllocation.hasStartupReserve(
                metaTileEntity.getUsableHeat(recipeOperatingTemperature), perTick, duration);
    }

    @Override
    @MustBeInvokedByOverriders
    protected void setupRecipe(@NotNull Recipe recipe) {
        if (recipeOperatingTemperature == 0 && !lockOperatingTemperature(recipe)) return;
        super.setupRecipe(recipe);
    }

    private void clearHeatRequirements() {
        recipeHeat = 0;
        recipeTemperature = 0;
        recipeOperatingTemperature = 0;
    }

    @Override
    @MustBeInvokedByOverriders
    protected void completeRecipe() {
        super.completeRecipe();
        clearHeatRequirements();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        clearHeatRequirements();
    }

    @NotNull
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = super.serializeNBT();
        tag.setInteger("recipeHeat", recipeHeat);
        tag.setInteger("recipeTemperature", recipeTemperature);
        tag.setInteger("recipeOperatingTemperature", recipeOperatingTemperature);
        return tag;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        super.deserializeNBT(compound);
        recipeHeat = compound.getInteger("recipeHeat");
        recipeTemperature = compound.getInteger("recipeTemperature");
        recipeOperatingTemperature = compound.hasKey("recipeOperatingTemperature") ?
                compound.getInteger("recipeOperatingTemperature") : recipeTemperature;
    }

    @Override
    protected @NotNull RecipeFailureCode getPowerFailureCode() {
        return RecipeFailureCode.LOW_HEAT;
    }

    @Override
    protected void updateRecipeProgress() {
        if (!canRecipeProgress) {
            isPaused = true;
            return;
        }
        if (!drawHeat(recipeHeat, false)) {
            isPaused = true;
            setRecipeFailure(RecipeFailureCode.LOW_HEAT, appendEfficiency(recipeHeat));
            return;
        }
        isPaused = false;
        clearRecipeFailure();
        advanceRecipeProgress();
    }

    protected boolean drawHeat(long recipeHeat, boolean simulate) {
        long effectiveHeat = appendEfficiency(recipeHeat);
        if (effectiveHeat == 0) return true;
        if (consumesHeat() && effectiveHeat > 0) {
            int activeTemp = Math.max(recipeTemperature, recipeOperatingTemperature);
            return metaTileEntity.consumeQualifiedHeat(effectiveHeat, activeTemp, simulate);
        }
        long produced = Math.abs(effectiveHeat);
        if (produced > metaTileEntity.getHeatCapacity() - metaTileEntity.getHeatStored()) return false;
        if (!simulate) metaTileEntity.changeHeat(produced);
        return true;
    }

    protected boolean consumesHeat() {
        return true;
    }

    @Override
    protected void modifyOverclockPost(@NotNull OCResult ocResult, @NotNull RecipePropertyStorage storage) {
        super.modifyOverclockPost(ocResult, storage);

        int bonusCount = (operatingTemperature() - recipeTemperature) / 200;
        if (bonusCount > 0) {
            ocResult.setDuration(Math.max(1, (int) (ocResult.duration() * Math.pow(0.9, bonusCount))));
        }
    }

    public int getTemperature() {
        return metaTileEntity.isStructureFormed() ? metaTileEntity.getTemperature() : 293;
    }

    private int operatingTemperature() {
        return recipeOperatingTemperature > 0 ? recipeOperatingTemperature : getTemperature();
    }

    public int calculateBousCount() {
        return Math.max(0, Math.min(GTValues.MAX, (operatingTemperature() - 473) / 200));
    }
}
