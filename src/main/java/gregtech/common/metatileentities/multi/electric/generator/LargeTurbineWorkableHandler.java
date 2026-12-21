package gregtech.common.metatileentities.multi.electric.generator;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IRotorHolder;
import gregtech.api.capability.impl.MultiblockFuelRecipeLogic;
import gregtech.api.metatileentity.multiblock.FuelMultiblockController;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.SteamEnergy;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.google.common.math.LongMath;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

public class LargeTurbineWorkableHandler extends MultiblockFuelRecipeLogic {

    private final long baseEuOutput;
    private long excessEnergy;
    private boolean needsCarryDiscount;
    private @Nullable LargeTurbineMath.SteamBudget steamBudget;

    public LargeTurbineWorkableHandler(FuelMultiblockController metaTileEntity, int tier) {
        super(metaTileEntity);
        this.baseEuOutput = LongMath.saturatedMultiply(GTValues.V[tier], 2);
    }

    @Override
    protected void updateRecipeProgress() {
        if (canRecipeProgress && hasOutputEnergyContainer()) {
            this.recipeEUt = getCurrentProduction();
            drawEnergy(recipeEUt, false);
            if (++progressTime > maxProgressTime) {
                completeRecipe();
            }
        }
    }

    @Override
    protected boolean drawEnergy(long production, boolean simulate) {
        if (steamBudget == null) return super.drawEnergy(production, simulate);
        long allowed = steamBudget.limit(appendEfficiency(production));
        boolean fits = applyEnergyDelta(allowed, simulate);
        if (!simulate) {
            recipeEUt = fits ? allowed : 0L;
            if (recipeEUt > 0L) {
                steamBudget.debit(recipeEUt);
                metaTileEntity.markDirty();
            }
        }
        return fits;
    }

    private boolean isSteamMap() {
        RecipeMap<?> map = getRecipeMap();
        return map == RecipeMaps.STEAM_TURBINE_FUELS || map == RecipeMaps.HIGH_PRESSURE_STEAM_TURBINE_FUELS ||
                map == RecipeMaps.SUPERCRITICAL_STEAM_TURBINE_FUELS;
    }

    int displayedEfficiency(IRotorHolder holder) {
        boolean steam = steamBudget != null || (progressTime == 0 && isSteamMap());
        return LargeTurbineMath.effectiveEfficiency(holder.getTotalEfficiency(), steam);
    }

    @Override
    public String getRecipeFluidInputInfo() {
        if (steamBudget == null) return super.getRecipeFluidInputInfo();
        if (showRecipes == null || showRecipes.getFluidInputs().isEmpty()) return null;
        return TextFormattingUtil.formatNumbers(showRecipes.getFluidInputs().get(0).getAmount()) + "L";
    }

    @Override
    public int getPreviousRecipeDuration() {
        return steamBudget == null ? super.getPreviousRecipeDuration() : maxProgressTime;
    }

    public FluidStack getInputFluidStack() {
        FluidStack cached = getCachedInputFluidStack();
        if (cached != null || getFuelDisplayRecipe() != null) {
            return cached;
        }

        if (previousRecipe == null) {
            Recipe recipe = super.findRecipe(Integer.MAX_VALUE, getInputInventory(), getInputTank());
            return recipe == null ? null : getInputTank().drain(
                    new FluidStack(recipe.getFluidInputs().get(0).getInputFluidStack().getFluid(), Integer.MAX_VALUE),
                    false);
        }
        FluidStack fuelStack = previousRecipe.getFluidInputs().get(0).getInputFluidStack();
        return getInputTank().drain(new FluidStack(fuelStack.getFluid(), Integer.MAX_VALUE), false);
    }

    @Override
    public long getMaxVoltage() {
        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder != null && rotorHolder.hasRotor())
            return scaleRotorPower(baseEuOutput, rotorHolder.getTotalPower());
        return 0;
    }

    private long getCurrentProduction() {
        return boostProduction(getMaxVoltage());
    }

    private boolean hasOutputEnergyContainer() {
        IEnergyContainer energyContainer = getEnergyContainer();
        return energyContainer != null && energyContainer.getOutputVoltage() > 0 &&
                energyContainer.getOutputAmperage() > 0 && energyContainer.getEnergyCapacity() > 0;
    }

    @Override
    protected void setupRecipe(@NotNull Recipe recipe) {
        super.setupRecipe(recipe);
        this.recipeEUt = getCurrentProduction();
    }

    @Override
    protected long boostProduction(long production) {
        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder != null && rotorHolder.hasRotor()) {
            int maxSpeed = rotorHolder.getMaxRotorHolderSpeed();
            int currentSpeed = rotorHolder.getRotorSpeed();
            return productionAtSpeed(production, currentSpeed, maxSpeed);
        }
        return 0;
    }

    static long scaleRotorPower(long baseOutput, int percent) {
        return LargeTurbineMath.scaleRotorPower(baseOutput, percent);
    }

    static long productionAtSpeed(long production, int speed, int maxSpeed) {
        return LargeTurbineMath.productionAtSpeed(production, speed, maxSpeed);
    }

    static int parallelToReachVoltage(long recipeEUt, double efficiency, long voltage, long excess) {
        return LargeTurbineMath.parallelToReachVoltage(recipeEUt, efficiency, voltage, excess);
    }

    static int parallelForCycle(long recipeEUt, int recipeDuration, double efficiency, long turbineMaxVoltage,
                                long excessEnergy) {
        return LargeTurbineMath.parallelForCycle(recipeEUt, recipeDuration, efficiency, turbineMaxVoltage,
                excessEnergy);
    }

    static int redemptionTicks(int recipeDuration, long turbineMaxVoltage, long excessEnergy) {
        return LargeTurbineMath.redemptionTicks(recipeDuration, turbineMaxVoltage, excessEnergy);
    }

    static long accumulateExcessEnergy(long excessEnergy, long recipeEUt, int recipeDuration, double efficiency,
                                       int parallel, long turbineMaxVoltage) {
        return LargeTurbineMath.accumulateExcessEnergy(excessEnergy, recipeEUt, recipeDuration, efficiency, parallel,
                turbineMaxVoltage);
    }

    static boolean hasFuel(int available, int perRecipe, int parallel) {
        return LargeTurbineMath.hasFuel(available, perRecipe, parallel);
    }

    static boolean canDoRecipeWithParallel(long recipeEUt, int recipeDuration, double efficiency,
                                           long turbineMaxVoltage, long excessEnergy,
                                           IntSupplier availableFuelSupplier, int fuelPerRecipe) {
        return LargeTurbineMath.canDoRecipeWithParallel(recipeEUt, recipeDuration, efficiency, turbineMaxVoltage,
                excessEnergy, availableFuelSupplier, fuelPerRecipe);
    }

    private long carryFor(@Nullable SteamEnergy steam) {
        if (steam == null) return excessEnergy;
        return steamBudget == null ? 0L : steamBudget.excess();
    }

    private boolean canDoRecipeWithParallel(@NotNull Recipe recipe,
                                            int holderPercent, long turbineMaxVoltage,
                                            @NotNull IMultipleTankHandler inputTank) {
        FluidStack recipeFluidStack = recipe.getFluidInputs().get(0).getInputFluidStack();
        SteamEnergy steam = getSteamEnergy(recipeFluidStack);
        double efficiency = LargeTurbineMath.effectiveEfficiency(holderPercent, steam != null) / 100.0D;
        return canDoRecipeWithParallel(recipe.getEUt(), recipe.getDuration(), efficiency,
                turbineMaxVoltage, carryFor(steam), () -> {
                    FluidStack inputFluid = inputTank.drain(
                            new FluidStack(recipeFluidStack.getFluid(), Integer.MAX_VALUE),
                            false);
                    return inputFluid == null ? 0 : inputFluid.amount;
                }, recipeFluidStack.amount);
    }

    private boolean canDoRecipeWithParallel(Recipe recipe) {
        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder == null || !rotorHolder.hasRotor())
            return false;

        return canDoRecipeWithParallel(recipe, rotorHolder.getTotalEfficiency(), getMaxVoltage(), getInputTank());
    }

    @Override
    protected boolean checkPreviousRecipe() {
        return super.checkPreviousRecipe() && canDoRecipeWithParallel(this.previousRecipe);
    }

    @Override
    protected @Nullable Recipe findRecipe(long maxVoltage, IItemHandlerModifiable inputs,
                                          IMultipleTankHandler fluidInputs) {
        RecipeMap<?> map = getRecipeMap();
        if (map == null || !isRecipeMapValid(map)) {
            return null;
        }

        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder == null || !rotorHolder.hasRotor()) {
            return null;
        }
        int holderPercent = rotorHolder.getTotalEfficiency();
        long turbineMaxVoltage = getMaxVoltage();
        if (turbineMaxVoltage <= 0) {
            return null;
        }

        final List<ItemStack> items = GTUtility.itemHandlerToList(inputs).stream().filter(s -> !s.isEmpty()).collect(
                Collectors.toList());
        final List<FluidStack> fluids = GTUtility.fluidHandlerToList(fluidInputs).stream()
                .filter(f -> f != null && f.amount != 0)
                .collect(Collectors.toList());

        return map.find(items, fluids, recipe -> {
            // 修改 2: 使用绝对值比较电压
            long recipeEUt = recipe.getEUt();
            if (recipeEUt == Long.MIN_VALUE || Math.abs(recipeEUt) > maxVoltage) return false;
            return recipe.matches(false, inputs, fluidInputs) && this.canDoRecipeWithParallel(
                    recipe, holderPercent, turbineMaxVoltage, fluidInputs);
        });
    }

    @Override
    protected boolean canBatchRecipe(@NotNull Recipe recipe) {
        return !recipe.getFluidInputs().isEmpty() && recipe.getFluidInputs().get(0).getAmount() > 0 &&
                !needsCarryDiscount && super.canBatchRecipe(recipe);
    }

    @Override
    public boolean prepareRecipe(Recipe recipe) {
        return prepareRecipe(recipe, getInputInventory(), getInputTank());
    }

    @Override
    public boolean prepareRecipe(Recipe recipe, IItemHandlerModifiable inputs, IMultipleTankHandler fluids) {
        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder == null || !rotorHolder.hasRotor() || recipe.getFluidInputs().isEmpty())
            return false;

        long turbineMaxVoltage = getMaxVoltage();
        FluidStack recipeFluidStack = recipe.getFluidInputs().get(0).getInputFluidStack();
        if (turbineMaxVoltage <= 0 || recipeFluidStack.amount <= 0) return false;
        SteamEnergy steam = getSteamEnergy(recipeFluidStack);
        long carry = carryFor(steam);
        int holderPercent = rotorHolder.getTotalEfficiency();
        double efficiency = LargeTurbineMath.effectiveEfficiency(holderPercent, steam != null) / 100.0D;
        int parallel = 0;
        int duration = redemptionTicks(recipe.getDuration(), turbineMaxVoltage, carry);
        if (duration == 0) {
            duration = Math.max(1, recipe.getDuration());
            parallel = parallelForCycle(recipe.getEUt(), duration, efficiency, turbineMaxVoltage, carry);

            if (parallel <= 0) return false;

            // 确保刷新流体状态
            metaTileEntity.refreshAllBeforeConsumption();

            FluidStack inputFluid = fluids.drain(
                    new FluidStack(recipeFluidStack.getFluid(), Integer.MAX_VALUE), false);
            if (inputFluid == null || !hasFuel(inputFluid.amount, recipeFluidStack.amount, parallel)) {
                return false;
            }
        }

        RecipeBuilder<?> recipeBuilder = getRecipeMap().recipeBuilder().EUt(0);
        recipeBuilder.append(recipe, parallel, false)
                .duration(duration)
                .EUt(turbineMaxVoltage);
        applyParallelBonus(recipeBuilder);
        Recipe builtRecipe = recipeBuilder.build().getResult();

        if (builtRecipe == null) return false;
        // A non-steam cycle that spends prior credit cannot repeat that discount for each batch operation.
        needsCarryDiscount = steam == null && parallel > 0 &&
                parallel * Math.abs((double) recipe.getEUt()) * efficiency < turbineMaxVoltage;
        Recipe consumed = setupAndConsumeRecipeInputs(builtRecipe, inputs, fluids);
        if (consumed == null) return false;

        int paidTicks = parallel == 0 ? duration : Math.multiplyExact(duration, singleTotalOperations);
        if (steam != null) {
            int liters = consumed.getFluidInputs().get(0).getAmount();
            steamBudget = LargeTurbineMath.steamBudget(carry, steam.maximumGeneration(liters), recipe.getEUt(),
                    paidTicks, parallel, holderPercent, turbineMaxVoltage);
            excessEnergy = 0L;
            metaTileEntity.markDirty();
        } else {
            steamBudget = null;
            excessEnergy = parallel == 0 ?
                    LargeTurbineMath.consumeRedemptionExcess(carry, duration, turbineMaxVoltage) :
                    accumulateExcessEnergy(carry, recipe.getEUt(), paidTicks, efficiency, parallel, turbineMaxVoltage);
        }
        return runWithScopedInputs(inputs, fluids, () -> {
            setupRecipe(consumed);
            return true;
        });
    }

    @Override
    protected boolean consumeSingleRecipeInputs(@NotNull Recipe recipe, @NotNull IItemHandlerModifiable inputs,
                                                @NotNull IMultipleTankHandler fluids) {
        FluidStack fuel = recipe.getFluidInputs().get(0).getInputFluidStack();
        if (getSteamEnergy(fuel) == null) return super.consumeSingleRecipeInputs(recipe, inputs, fluids);
        if (recipe.getFluidInputs().size() != 1 || !recipe.getInputs().isEmpty() ||
                recipe.getFluidInputs().get(0).isNonConsumable()) return false;
        if (fuel.amount == 0) return true;
        // Recipe.matches ignores short drains. Only a confirmed withdrawal can fund a steam cycle.
        FluidStack withdrawn = fluids.drain(fuel, true);
        return withdrawn != null && fuel.isFluidEqual(withdrawn) && withdrawn.amount == fuel.amount;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = super.serializeNBT();
        if (steamBudget != null) {
            tag.setLong("SteamRemainingEU", progressTime > 0 ? steamBudget.remaining() : 0L);
            tag.setLong("SteamExcessEU", steamBudget.excess());
        }
        return tag;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound tag) {
        super.deserializeNBT(tag);
        excessEnergy = 0L;
        steamBudget = null;
        if (tag.hasKey("SteamRemainingEU")) {
            steamBudget = new LargeTurbineMath.SteamBudget(tag.getLong("SteamRemainingEU"),
                    tag.getLong("SteamExcessEU"));
        } else if (progressTime > 0 && isSteamMap()) {
            steamBudget = new LargeTurbineMath.SteamBudget(0L, 0L);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        excessEnergy = 0;
        if (steamBudget != null) {
            steamBudget = null;
            metaTileEntity.markDirty();
        }
    }

    public void updateTanks() {
        FuelMultiblockController controller = this.metaTileEntity;
        for (IFluidTank tank : controller.getAbilities(MultiblockAbility.IMPORT_FLUIDS)) {
            controller.addNotifiedInput(tank);
        }
    }
}
