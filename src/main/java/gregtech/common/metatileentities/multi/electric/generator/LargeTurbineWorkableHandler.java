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
import gregtech.api.util.GTUtility;

import net.minecraft.item.ItemStack;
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
        if (baseOutput <= 0 || percent <= 0) return 0;
        long whole = LongMath.saturatedMultiply(baseOutput / 100, percent);
        return LongMath.saturatedAdd(whole, baseOutput % 100 * percent / 100);
    }

    static long productionAtSpeed(long production, int speed, int maxSpeed) {
        if (maxSpeed <= 0 || speed >= maxSpeed) return production;
        double ratio = Math.max(0, speed) / (double) maxSpeed;
        return (long) (production * ratio * ratio);
    }

    static int parallelToReachVoltage(long recipeEUt, double efficiency, long voltage, long excess) {
        if (recipeEUt == 0 || !(efficiency > 0) || !Double.isFinite(efficiency) || voltage <= excess) return 0;
        return (int) Math.ceil((voltage - excess) / (Math.abs((double) recipeEUt) * efficiency));
    }

    static int parallelForCycle(long recipeEUt, int recipeDuration, double efficiency, long turbineMaxVoltage,
                                long excessEnergy) {
        if (recipeEUt == 0 || !(efficiency > 0) || !Double.isFinite(efficiency) || turbineMaxVoltage <= 0) {
            return 0;
        }
        int duration = Math.max(1, recipeDuration);
        double totalNeeded = (double) turbineMaxVoltage * duration - excessEnergy;
        if (totalNeeded <= 0) {
            return 0;
        }
        return (int) Math.ceil(totalNeeded / (Math.abs((double) recipeEUt) * efficiency * duration));
    }

    static int redemptionTicks(int recipeDuration, long turbineMaxVoltage, long excessEnergy) {
        if (turbineMaxVoltage <= 0 || excessEnergy < turbineMaxVoltage) {
            return 0;
        }
        int baseDuration = Math.max(1, recipeDuration);
        long affordableTicks = excessEnergy / turbineMaxVoltage;
        return (int) Math.max(1L, Math.min(baseDuration, affordableTicks));
    }

    static long accumulateExcessEnergy(long excessEnergy, long recipeEUt, int recipeDuration, double efficiency,
                                       int parallel, long turbineMaxVoltage) {
        int duration = Math.max(1, recipeDuration);
        double produced = parallel * Math.abs((double) recipeEUt) * efficiency * duration;
        double consumed = (double) turbineMaxVoltage * duration;
        return Math.max(0L, (long) (excessEnergy + produced - consumed));
    }

    static boolean hasFuel(int available, int perRecipe, int parallel) {
        return perRecipe > 0 && parallel > 0 && available >= (long) perRecipe * parallel;
    }

    static boolean canDoRecipeWithParallel(long recipeEUt, int recipeDuration, double efficiency,
                                           long turbineMaxVoltage, long excessEnergy,
                                           IntSupplier availableFuelSupplier, int fuelPerRecipe) {
        if (turbineMaxVoltage > 0 && excessEnergy >= turbineMaxVoltage) {
            return true;
        }
        int parallel = parallelForCycle(recipeEUt, recipeDuration, efficiency, turbineMaxVoltage, excessEnergy);
        return parallel > 0 && hasFuel(availableFuelSupplier.getAsInt(), fuelPerRecipe, parallel);
    }

    private boolean canDoRecipeWithParallel(@NotNull Recipe recipe,
                                            double totalHolderEfficiencyCoefficient, long turbineMaxVoltage,
                                            @NotNull IMultipleTankHandler inputTank) {
        FluidStack recipeFluidStack = recipe.getFluidInputs().get(0).getInputFluidStack();
        return canDoRecipeWithParallel(recipe.getEUt(), recipe.getDuration(), totalHolderEfficiencyCoefficient,
                turbineMaxVoltage, excessEnergy, () -> {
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

        double totalHolderEfficiencyCoefficient = rotorHolder.getTotalEfficiency() / 100.0;
        long turbineMaxVoltage = getMaxVoltage();
        return canDoRecipeWithParallel(recipe, totalHolderEfficiencyCoefficient, turbineMaxVoltage, getInputTank());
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
        double totalHolderEfficiencyCoefficient = rotorHolder.getTotalEfficiency() / 100.0;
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
                    recipe, totalHolderEfficiencyCoefficient, turbineMaxVoltage, fluidInputs);
        });
    }

    @Override
    public boolean prepareRecipe(Recipe recipe) {
        IRotorHolder rotorHolder = ((MetaTileEntityLargeTurbine) metaTileEntity).getRotorHolder();
        if (rotorHolder == null || !rotorHolder.hasRotor())
            return false;

        long turbineMaxVoltage = getMaxVoltage();
        FluidStack recipeFluidStack = recipe.getFluidInputs().get(0).getInputFluidStack();
        if (turbineMaxVoltage <= 0) return false;
        int parallel = 0;
        int duration;
        long nextExcess;

        if (excessEnergy >= turbineMaxVoltage) {
            duration = redemptionTicks(recipe.getDuration(), turbineMaxVoltage, excessEnergy);
            nextExcess = Math.max(0L, excessEnergy - (long) duration * turbineMaxVoltage);
        } else {
            double holderEfficiency = rotorHolder.getTotalEfficiency() / 100.0;
            duration = Math.max(1, recipe.getDuration());
            parallel = parallelForCycle(recipe.getEUt(), duration, holderEfficiency, turbineMaxVoltage, excessEnergy);

            if (parallel <= 0) return false;

            // 确保刷新流体状态
            metaTileEntity.refreshAllBeforeConsumption();

            FluidStack inputFluid = getInputTank().drain(
                    new FluidStack(recipeFluidStack.getFluid(), Integer.MAX_VALUE), false);
            if (inputFluid == null || !hasFuel(inputFluid.amount, recipeFluidStack.amount, parallel)) {
                return false;
            }

            nextExcess = accumulateExcessEnergy(excessEnergy, recipe.getEUt(), duration, holderEfficiency, parallel,
                    turbineMaxVoltage);
        }

        RecipeBuilder<?> recipeBuilder = getRecipeMap().recipeBuilder().EUt(0);
        recipeBuilder.append(recipe, parallel, false)
                .duration(duration)
                .EUt(turbineMaxVoltage);
        applyParallelBonus(recipeBuilder);
        Recipe builtRecipe = recipeBuilder.build().getResult();

        if (builtRecipe != null) {
            builtRecipe = setupAndConsumeRecipeInputs(builtRecipe, getInputInventory());
            if (builtRecipe != null) {
                this.excessEnergy = nextExcess;
                setupRecipe(builtRecipe);
                return true;
            }
        }
        return false;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        excessEnergy = 0;
    }

    public void updateTanks() {
        FuelMultiblockController controller = this.metaTileEntity;
        for (IFluidTank tank : controller.getAbilities(MultiblockAbility.IMPORT_FLUIDS)) {
            controller.addNotifiedInput(tank);
        }
    }
}
