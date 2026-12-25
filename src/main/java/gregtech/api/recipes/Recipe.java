package gregtech.api.recipes;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.recipes.chance.output.ChancedOutputBatch;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.properties.RecipeProperty;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.integration.groovy.GroovyScriptModule;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.oredict.OreDictionary;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Class that represent machine recipe.
 * <p>
 * <p>
 * Recipes are created using {@link RecipeBuilder} or its subclasses in builder-alike pattern. To get RecipeBuilder use
 * {@link RecipeMap#recipeBuilder()}.
 * <p>
 * <p>
 * Example:
 * RecipeMap.POLARIZER_RECIPES.recipeBuilder().inputs(new ItemStack(Items.APPLE)).outputs(new
 * ItemStack(Items.GOLDEN_APPLE)).duration(256).EUt(480).buildAndRegister();
 * <p>
 * This will create and register Polarizer recipe with Apple as input and Golden apple as output, duration - 256 ticks
 * and energy consumption of 480 EU/t.
 * <p>
 * To get example for particular RecipeMap see {@link RecipeMap}
 * <p>
 * <p>
 * Recipes are immutable.
 */
public class Recipe {

    /**
     * This method was deprecated in 2.8 and will be removed in 2.9
     *
     * @deprecated use {@link ChancedOutputLogic#getMaxChancedValue()}
     */
    @ApiStatus.ScheduledForRemoval(inVersion = "2.9")
    @Deprecated
    public static int getMaxChancedValue() {
        return ChancedOutputLogic.getMaxChancedValue();
    }

    private final List<GTRecipeInput> inputs;
    private final List<ItemStack> outputs;
    private final boolean hasSpecialMufflerDust;
    private final List<ItemStack> mufflerDustList;

    /**
     * A chance of 10000 equals 100%
     */
    private final ChancedOutputList<ItemStack, ChancedItemOutput> chancedOutputs;
    private final List<GTRecipeInput> fluidInputs;
    private final List<FluidStack> fluidOutputs;
    private final ChancedOutputList<FluidStack, ChancedFluidOutput> chancedFluidOutputs;

    private final int duration;

    /**
     * if > 0 means EU/t consumed, if < 0 - produced
     */
    private final long EUt;

    /**
     * If this Recipe is hidden from JEI
     */
    private final boolean hidden;
    private final GTRecipeCategory recipeCategory;

    private final boolean groovyRecipe;
    private final RecipePropertyStorage recipePropertyStorage;

    private final int hashCode;

    public Recipe(@NotNull List<GTRecipeInput> inputs,
                  List<ItemStack> outputs,
                  @NotNull ChancedOutputList<ItemStack, ChancedItemOutput> chancedOutputs,
                  List<GTRecipeInput> fluidInputs,
                  List<FluidStack> fluidOutputs,
                  @NotNull ChancedOutputList<FluidStack, ChancedFluidOutput> chancedFluidOutputs,
                  List<ItemStack> mufflerDustList,
                  int duration,
                  long EUt,
                  boolean hidden,
                  @NotNull RecipePropertyStorage recipePropertyStorage,
                  @NotNull GTRecipeCategory recipeCategory) {
        this.recipePropertyStorage = recipePropertyStorage;
        this.inputs = GTRecipeInputCache.deduplicateInputs(inputs);
        if (outputs.isEmpty()) {
            this.outputs = Collections.emptyList();
        } else {
            this.outputs = new ArrayList<>(outputs);
        }
        if (mufflerDustList.isEmpty()) {
            this.mufflerDustList = new ArrayList<>(
                    Collections.singleton(OreDictUnifier.get(OrePrefix.dustTiny, Materials.Ash)));
            hasSpecialMufflerDust = false;
        } else
        {
            this.mufflerDustList = new ArrayList<>(mufflerDustList);
            hasSpecialMufflerDust = true;
        }

        this.chancedOutputs = chancedOutputs;
        this.chancedFluidOutputs = chancedFluidOutputs;
        this.fluidInputs = GTRecipeInputCache.deduplicateInputs(fluidInputs);
        this.fluidOutputs = fluidOutputs.isEmpty() ? Collections.emptyList() : ImmutableList.copyOf(fluidOutputs);
        this.duration = duration;
        this.EUt = EUt;
        this.hidden = hidden;
        this.recipeCategory = recipeCategory;
        this.hashCode = makeHashCode();
        this.groovyRecipe = GroovyScriptModule.isCurrentlyRunning();
    }

    @NotNull
    public Recipe copy() {
        return new Recipe(this.inputs, this.outputs, this.chancedOutputs, this.fluidInputs,
                this.fluidOutputs, this.chancedFluidOutputs,
                this.hasSpecialMufflerDust ? this.mufflerDustList : Collections.emptyList(), this.duration,
                this.EUt, this.hidden, this.recipePropertyStorage, this.recipeCategory);
    }

    /**
     * Trims the recipe outputs, chanced outputs, and fluid outputs based on the performing MetaTileEntity's trim limit.
     *
     * @param currentRecipe  The recipe to perform the output trimming upon
     * @param recipeMap      The RecipeMap that the recipe is from
     * @param itemTrimLimit  The Limit to which item outputs should be trimmed to, -1 for no trimming
     * @param fluidTrimLimit The Limit to which fluid outputs should be trimmed to, -1 for no trimming
     * @return A new Recipe whose outputs have been trimmed.
     */
    public static Recipe trimRecipeOutputs(Recipe currentRecipe, RecipeMap<?> recipeMap, int itemTrimLimit,
                                           int fluidTrimLimit) {
        // Fast return early if no trimming desired
        if (itemTrimLimit == -1 && fluidTrimLimit == -1) {
            return currentRecipe;
        }

        currentRecipe = currentRecipe.copy();
        RecipeBuilder<?> builder = new RecipeBuilder<>(currentRecipe, recipeMap);

        builder.clearOutputs();
        builder.clearChancedOutput();
        builder.clearFluidOutputs();
        builder.clearChancedFluidOutputs();

        // Chanced outputs are removed in this if they cannot fit the limit
        Pair<List<ItemStack>, List<ChancedItemOutput>> recipeOutputs = currentRecipe
                .getItemAndChanceOutputs(itemTrimLimit);

        // Add the trimmed chanced outputs and outputs
        builder.chancedOutputs(recipeOutputs.getRight());
        builder.outputs(recipeOutputs.getLeft());

        Pair<List<FluidStack>, List<ChancedFluidOutput>> recipeFluidOutputs = currentRecipe
                .getFluidAndChanceOutputs(fluidTrimLimit);

        // Add the trimmed fluid outputs
        builder.chancedFluidOutputs(recipeFluidOutputs.getRight());
        builder.fluidOutputs(recipeFluidOutputs.getLeft());

        return builder.build().getResult();
    }

    public final boolean matches(boolean consumeIfSuccessful, IItemHandlerModifiable inputs,
                                 IMultipleTankHandler fluidInputs) {
        Pair<Boolean, int[]> fluids = null;
        Pair<Boolean, int[]> items = null;

        // Handle fluid inputs only if the recipe has fluid inputs
        if (!getFluidInputs().isEmpty()) {
            if (fluidInputs == null || fluidInputs.getFluidTanks().isEmpty()) {
                return false;
            }
            fluids = matchesFluid(GTUtility.fluidHandlerToList(fluidInputs));
            if (!fluids.getKey()) {
                return false;
            }
        }

        // Handle item inputs only if the recipe has item inputs
        if (!getInputs().isEmpty()) {
            if (inputs == null || inputs.getSlots() == 0) {
                return false;
            }
            items = matchesItems(GTUtility.itemHandlerToList(inputs));
            if (!items.getKey()) {
                return false;
            }
        }

        if (consumeIfSuccessful) {
            if (fluids != null) {
                int[] fluidAmountInTank = fluids.getValue();
                var backedList = fluidInputs.getFluidTanks();

                for (int i = 0; i < fluidAmountInTank.length; i++) {
                    var tank = backedList.get(i);
                    FluidStack fluidStack = tank.getFluid();

                    if (fluidStack == null || fluidStack.amount == fluidAmountInTank[i]) {
                        continue;
                    }
                    tank.drain(Math.abs(fluidAmountInTank[i] - fluidStack.amount), true);
                }
            }
            if (items != null) {
                int[] itemAmountInSlot = items.getValue();
                for (int i = 0; i < itemAmountInSlot.length; i++) {
                    ItemStack itemInSlot = inputs.getStackInSlot(i);
                    int itemAmount = itemAmountInSlot[i];

                    if (itemInSlot.isEmpty() || itemInSlot.getCount() == itemAmount) {
                        continue;
                    }
                    inputs.extractItem(i, Math.abs(itemAmount - itemInSlot.getCount()), false);
                }
            }
        }

        return true;
    }

    /**
     * This methods aim to verify if the current recipe matches the given inputs according to matchingMode mode.
     *
     * @param consumeIfSuccessful if true will consume the inputs of the recipe.
     * @param inputs              Items input or Collections.emptyList() if none.
     * @param fluidInputs         Fluids input or Collections.emptyList() if none.
     * @return true if the recipe matches the given inputs false otherwise.
     */
    public boolean matches(boolean consumeIfSuccessful, List<ItemStack> inputs, List<FluidStack> fluidInputs) {
        if (inputs.size() == 0 && fluidInputs.size() == 0)
            return false;

        Pair<Boolean, int[]> fluids = matchesFluid(fluidInputs);
        if (!fluids.getKey()) {
            return false;
        }

        Pair<Boolean, int[]> items = matchesItems(inputs);
        if (!items.getKey()) {
            return false;
        }

        if (consumeIfSuccessful) {
            int[] fluidAmountInTank = fluids.getValue();

            for (int i = 0; i < fluidAmountInTank.length; i++) {
                FluidStack fluidStack = fluidInputs.get(i);
                int fluidAmount = fluidAmountInTank[i];
                if (fluidStack == null || fluidStack.amount == fluidAmount)
                    continue;
                fluidStack.amount = fluidAmount;
                if (fluidStack.amount == 0)
                    fluidInputs.set(i, null);
            }

            int[] itemAmountInSlot = items.getValue();

            for (int i = 0; i < itemAmountInSlot.length; i++) {
                ItemStack itemInSlot = inputs.get(i);
                int itemAmount = itemAmountInSlot[i];
                if (itemInSlot.isEmpty() || itemInSlot.getCount() == itemAmount)
                    continue;
                itemInSlot.setCount(itemAmountInSlot[i]);
            }
        }

        return true;
    }

    private Pair<Boolean, int[]> matchesItems(List<ItemStack> inputs) {
        int[] itemAmountInSlot = new int[inputs.size()];
        int indexed = 0;

        List<GTRecipeInput> gtRecipeInputs = this.inputs;
        for (GTRecipeInput ingredient : gtRecipeInputs) {
            int ingredientAmount = ingredient.getAmount();
            for (int j = 0; j < inputs.size(); j++) {
                ItemStack inputStack = inputs.get(j);

                if (j == indexed) {
                    itemAmountInSlot[j] = inputStack.isEmpty() ? 0 : inputStack.getCount();
                    indexed++;
                }

                if (inputStack.isEmpty() || !ingredient.acceptsStack(inputStack))
                    continue;
                int itemAmountToConsume = Math.min(itemAmountInSlot[j], ingredientAmount);
                ingredientAmount -= itemAmountToConsume;
                if (!ingredient.isNonConsumable()) itemAmountInSlot[j] -= itemAmountToConsume;
                if (ingredientAmount == 0) break;
            }
            if (ingredientAmount > 0)
                return Pair.of(false, itemAmountInSlot);
        }
        int[] retItemAmountInSlot = new int[indexed];
        System.arraycopy(itemAmountInSlot, 0, retItemAmountInSlot, 0, indexed);

        return Pair.of(true, retItemAmountInSlot);
    }

    private Pair<Boolean, int[]> matchesFluid(List<FluidStack> fluidInputs) {
        List<GTRecipeInput> gtRecipeInputs = this.fluidInputs;
        if (FluidAllocationHelper.needsExactAllocation(gtRecipeInputs)) {
            return matchesFluidExact(fluidInputs, gtRecipeInputs);
        }

        int[] fluidAmountInTank = new int[fluidInputs.size()];
        int indexed = 0;

        for (GTRecipeInput fluid : gtRecipeInputs) {
            int fluidAmount = fluid.getAmount();
            for (int j = 0; j < fluidInputs.size(); j++) {
                FluidStack tankFluid = fluidInputs.get(j);

                if (j == indexed) {
                    indexed++;
                    fluidAmountInTank[j] = tankFluid == null ? 0 : tankFluid.amount;
                }

                if (tankFluid == null || !fluid.acceptsFluid(tankFluid))
                    continue;
                int fluidAmountToConsume = Math.min(fluidAmountInTank[j], fluidAmount);
                fluidAmount -= fluidAmountToConsume;
                if (!fluid.isNonConsumable()) fluidAmountInTank[j] -= fluidAmountToConsume;
                if (fluidAmount == 0) break;
            }
            if (fluidAmount > 0)
                return Pair.of(false, fluidAmountInTank);
        }
        int[] retfluidAmountInTank = new int[indexed];
        System.arraycopy(fluidAmountInTank, 0, retfluidAmountInTank, 0, indexed);

        return Pair.of(true, retfluidAmountInTank);
    }

    private static boolean hasAnyFluidNBTMatcher(@NotNull List<GTRecipeInput> inputs) {
        for (GTRecipeInput input : inputs) {
            if (input.hasNBTMatchingCondition()) {
                return true;
            }
        }
        return false;
    }

    private static Pair<Boolean, int[]> matchesFluidExact(@NotNull List<FluidStack> tankFluids,
                                                          @NotNull List<GTRecipeInput> recipeFluids) {
        int n = tankFluids.size();
        int[] remaining = new int[n];
        for (int j = 0; j < n; j++) {
            FluidStack f = tankFluids.get(j);
            remaining[j] = (f == null || f.amount <= 0) ? 0 : f.amount;
        }
        int[] drain = FluidAllocationHelper.planFluidConsumption(recipeFluids, tankFluids, 1);
        if (drain == null) {
            return Pair.of(false, remaining);
        }
        for (int j = 0; j < n; j++) {
            remaining[j] -= drain[j];
        }
        return Pair.of(true, remaining);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Recipe recipe = (Recipe) o;
        return hasSameInputs(recipe) && hasSameFluidInputs(recipe);
    }

    private int makeHashCode() {
        int hash = 31 * hashInputs();
        hash = 31 * hash + hashFluidList(this.fluidInputs);
        return hash;
    }

    @Override
    public int hashCode() {
        return this.hashCode;
    }

    private int hashInputs() {
        int hash = 0;
        for (GTRecipeInput recipeIngredient : this.inputs) {
            if (!recipeIngredient.isOreDict()) {
                for (ItemStack is : recipeIngredient.getInputStacks()) {
                    hash = 31 * hash + ItemStackHashStrategy.comparingAll().hashCode(is);
                }
            } else {
                hash = 31 * hash + recipeIngredient.getOreDict();
            }
        }
        return hash;
    }

    private boolean hasSameInputs(Recipe otherRecipe) {
        List<ItemStack> otherStackList = new ObjectArrayList<>(otherRecipe.inputs.size());
        for (GTRecipeInput otherInputs : otherRecipe.inputs) {
            otherStackList.addAll(Arrays.asList(otherInputs.getInputStacks()));
        }
        if (!this.matchesItems(otherStackList).getLeft()) {
            return false;
        }

        List<ItemStack> thisStackList = new ObjectArrayList<>(this.inputs.size());
        for (GTRecipeInput thisInputs : this.inputs) {
            thisStackList.addAll(Arrays.asList(thisInputs.getInputStacks()));
        }
        return otherRecipe.matchesItems(thisStackList).getLeft();
    }

    public static int hashFluidList(@NotNull List<GTRecipeInput> fluids) {
        int hash = 0;
        for (GTRecipeInput fluidInput : fluids) {
            hash += fluidInput.hashCode();
        }
        return hash;
    }

    private boolean hasSameFluidInputs(Recipe otherRecipe) {
        if (hasAnyFluidNBTMatcher(this.fluidInputs) || hasAnyFluidNBTMatcher(otherRecipe.fluidInputs)) {
            return hasSameFluidInputMultiset(this.fluidInputs, otherRecipe.fluidInputs);
        }
        List<FluidStack> otherFluidList = new ObjectArrayList<>(otherRecipe.fluidInputs.size());
        for (GTRecipeInput otherInputs : otherRecipe.fluidInputs) {
            FluidStack fluidStack = otherInputs.getInputFluidStack();
            otherFluidList.add(fluidStack);
        }
        if (!this.matchesFluid(otherFluidList).getLeft()) {
            return false;
        }

        List<FluidStack> thisFluidsList = new ObjectArrayList<>(this.fluidInputs.size());
        for (GTRecipeInput thisFluidInputs : this.fluidInputs) {
            FluidStack fluidStack = thisFluidInputs.getInputFluidStack();
            thisFluidsList.add(fluidStack);
        }
        return otherRecipe.matchesFluid(thisFluidsList).getLeft();
    }

    private static boolean hasSameFluidInputMultiset(@NotNull List<GTRecipeInput> a,
                                                     @NotNull List<GTRecipeInput> b) {
        int size = a.size();
        if (size != b.size()) {
            return false;
        }
        boolean[] matched = new boolean[size];
        for (int i = 0; i < size; i++) {
            GTRecipeInput target = a.get(i);
            boolean found = false;
            for (int j = 0; j < size; j++) {
                if (!matched[j] && Objects.equals(target, b.get(j))) {
                    matched[j] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this)
                .append("inputs", inputs)
                .append("outputs", outputs)
                .append("chancedOutputs", chancedOutputs)
                .append("fluidInputs", fluidInputs)
                .append("fluidOutputs", fluidOutputs)
                .append("mufflerDustList", mufflerDustList)
                .append("duration", duration)
                .append("EUt", EUt)
                .append("hidden", hidden)
                .append("GSRecipe", groovyRecipe)
                .toString();
    }

    ///////////////////
    // Getters //
    ///////////////////

    public List<GTRecipeInput> getInputs() {
        return inputs;
    }

    public List<ItemStack> getOutputs() {
        return outputs;
    }

    // All Recipes this method is called for should be already trimmed, if required

    /**
     * Returns all outputs from the recipe.
     * This is where Chanced Outputs for the recipe are calculated.
     * The Recipe should be trimmed by calling {@link Recipe#getItemAndChanceOutputs(int)} before calling this method,
     * if trimming is required.
     *
     * @param recipeTier  The Voltage Tier of the Recipe, used for chanced output calculation
     * @param machineTier The Voltage Tier of the Machine, used for chanced output calculation
     * @param recipeMap   The RecipeMap that the recipe is being performed upon, used for chanced output calculation
     * @return A list of all resulting ItemStacks from the recipe, after chance has been applied to any chanced outputs
     */
    public List<ItemStack> getResultItemOutputs(int recipeTier, int machineTier, RecipeMap<?> recipeMap) {
        return getResultItemOutputs(recipeTier, machineTier, recipeMap, 1);
    }

    /**
     * Returns all item outputs for the given number of operations. Regular outputs are multiplied by the operation
     * count, while chanced outputs are sampled from their multiplied trial count.
     */
    public List<ItemStack> getResultItemOutputs(int recipeTier, int machineTier, RecipeMap<?> recipeMap,
                                                int operations) {
        if (operations <= 0) {
            throw new IllegalArgumentException("Operations must be positive, got " + operations);
        }
        List<ItemStack> outputs = new ArrayList<>(getOutputs());
        if (operations > 1) {
            for (int i = 0; i < outputs.size(); i++) {
                ItemStack stack = outputs.get(i).copy();
                stack.setCount(ChancedOutputBatch.saturatedMultiply(stack.getCount(), operations));
                outputs.set(i, stack);
            }
        }
        ChanceBoostFunction function = recipeMap.getChanceFunction();
        List<ChancedItemOutput> chancedOutputsList = ChancedOutputBatch.rollItems(getChancedOutputs(), function,
                recipeTier, machineTier, operations);

        if (chancedOutputsList == null) return outputs;

        Collection<ItemStack> resultChanced = new ArrayList<>();
        for (ChancedItemOutput chancedOutput : chancedOutputsList) {
            ItemStack stackToAdd = chancedOutput.getIngredient().copy();
            for (ItemStack stackInList : resultChanced) {
                int insertable = stackInList.getMaxStackSize() - stackInList.getCount();
                if (insertable > 0 && ItemHandlerHelper.canItemStacksStack(stackInList, stackToAdd)) {
                    if (insertable >= stackToAdd.getCount()) {
                        stackInList.grow(stackToAdd.getCount());
                        stackToAdd = ItemStack.EMPTY;
                        break;
                    } else {
                        stackInList.grow(insertable);
                        stackToAdd.shrink(insertable);
                    }
                }
            }
            if (!stackToAdd.isEmpty()) {
                resultChanced.add(stackToAdd);
            }
        }

        outputs.addAll(resultChanced);

        return outputs;
    }

    /**
     * Returns the maximum possible recipe outputs from a recipe, divided into regular and chanced outputs
     * Takes into account any specific output limiters, ie macerator slots, to trim down the output list
     * Trims from chanced outputs first, then regular outputs
     *
     * @param outputLimit The limit on the number of outputs, -1 for disabled.
     * @return A Pair of recipe outputs and chanced outputs, limited by some factor
     */
    public Pair<List<ItemStack>, List<ChancedItemOutput>> getItemAndChanceOutputs(int outputLimit) {
        List<ItemStack> outputs = new ArrayList<>();

        // Create an entry for the chanced outputs, and initially populate it
        List<ChancedItemOutput> chancedOutputs = new ArrayList<>(getChancedOutputs().getChancedEntries());
        long chancedTrials = ChancedOutputBatch.logicalItemTrials(chancedOutputs);

        // No limiting
        if (outputLimit == -1) {
            outputs.addAll(GTUtility.copyStackList(getOutputs()));
        }
        // If just the regular outputs would satisfy the outputLimit
        else if (getOutputs().size() >= outputLimit) {
            outputs.addAll(
                    GTUtility.copyStackList(getOutputs()).subList(0, Math.min(outputLimit, getOutputs().size())));
            // clear the chanced outputs, as we are only getting regular outputs
            chancedOutputs.clear();
        }
        // If the regular outputs and chanced outputs are required to satisfy the outputLimit
        else if (!getOutputs().isEmpty() && (getOutputs().size() + chancedTrials) >= outputLimit) {
            outputs.addAll(GTUtility.copyStackList(getOutputs()));

            // Calculate the number of chanced outputs after adding all the regular outputs
            int numChanced = outputLimit - getOutputs().size();

            chancedOutputs = ChancedOutputBatch.limitItems(chancedOutputs, numChanced);
        }
        // There are only chanced outputs to satisfy the outputLimit
        else if (getOutputs().isEmpty()) {
            chancedOutputs = ChancedOutputBatch.limitItems(chancedOutputs, outputLimit);
        }
        // The number of outputs + chanced outputs is lower than the trim number, so just add everything
        else {
            outputs.addAll(GTUtility.copyStackList(getOutputs()));
            // Chanced outputs are taken care of in the original copy
        }

        return Pair.of(outputs, chancedOutputs);
    }

    /**
     * Returns a list of every possible ItemStack output from a recipe, including all possible chanced outputs.
     *
     * @return A List of ItemStack outputs from the recipe, including all chanced outputs
     */
    public List<ItemStack> getAllItemOutputs() {
        List<ItemStack> recipeOutputs = new ArrayList<>(this.outputs);

        boolean scale = ChancedOutputBatch.scalesWorstCase(this.chancedOutputs.getChancedOutputLogic());
        for (ChancedItemOutput entry : this.chancedOutputs.getChancedEntries()) {
            recipeOutputs.add(scale ? ChancedOutputBatch.scaleItem(entry.getIngredient(), entry.getTrials()) :
                    entry.getIngredient().copy());
        }

        return recipeOutputs;
    }

    public ChancedOutputList<ItemStack, ChancedItemOutput> getChancedOutputs() {
        return chancedOutputs;
    }

    public List<GTRecipeInput> getFluidInputs() {
        return fluidInputs;
    }

    public ChancedOutputList<FluidStack, ChancedFluidOutput> getChancedFluidOutputs() {
        return chancedFluidOutputs;
    }

    public boolean hasInputFluid(@Nullable FluidStack fluid) {
        if (fluid == null) {
            return false;
        }
        for (GTRecipeInput fluidInput : fluidInputs) {
            if (fluidInput.acceptsFluid(fluid)) {
                return true;
            }
        }
        return false;
    }

    public List<FluidStack> getFluidOutputs() {
        return fluidOutputs;
    }

    /**
     * Returns the maximum possible recipe outputs from a recipe, divided into regular and chanced outputs
     * Takes into account any specific output limiters, ie macerator slots, to trim down the output list
     * Trims from chanced outputs first, then regular outputs
     *
     * @param outputLimit The limit on the number of outputs, -1 for disabled.
     * @return A Pair of recipe outputs and chanced outputs, limited by some factor
     */
    public Pair<List<FluidStack>, List<ChancedFluidOutput>> getFluidAndChanceOutputs(int outputLimit) {
        List<FluidStack> outputs = new ArrayList<>();

        // Create an entry for the chanced outputs, and initially populate it
        List<ChancedFluidOutput> chancedOutputs = new ArrayList<>(getChancedFluidOutputs().getChancedEntries());
        long chancedTrials = ChancedOutputBatch.logicalFluidTrials(chancedOutputs);

        // No limiting
        if (outputLimit == -1) {
            outputs.addAll(GTUtility.copyFluidList(getFluidOutputs()));
        }
        // If just the regular outputs would satisfy the outputLimit
        else if (getFluidOutputs().size() >= outputLimit) {
            outputs.addAll(
                    GTUtility.copyFluidList(getFluidOutputs()).subList(0,
                            Math.min(outputLimit, getFluidOutputs().size())));
            // clear the chanced outputs, as we are only getting regular outputs
            chancedOutputs.clear();
        }
        // If the regular outputs and chanced outputs are required to satisfy the outputLimit
        else if (!getFluidOutputs().isEmpty() && (getFluidOutputs().size() + chancedTrials) >= outputLimit) {
            outputs.addAll(GTUtility.copyFluidList(getFluidOutputs()));

            // Calculate the number of chanced outputs after adding all the regular outputs
            int numChanced = outputLimit - getFluidOutputs().size();

            chancedOutputs = ChancedOutputBatch.limitFluids(chancedOutputs, numChanced);
        }
        // There are only chanced outputs to satisfy the outputLimit
        else if (getFluidOutputs().isEmpty()) {
            chancedOutputs = ChancedOutputBatch.limitFluids(chancedOutputs, outputLimit);
        }
        // The number of outputs + chanced outputs is lower than the trim number, so just add everything
        else {
            outputs.addAll(GTUtility.copyFluidList(getFluidOutputs()));
            // Chanced outputs are taken care of in the original copy
        }

        return Pair.of(outputs, chancedOutputs);
    }

    /**
     * Returns a list of every possible FluidStack output from a recipe, including all possible chanced outputs.
     *
     * @return A List of FluidStack outputs from the recipe, including all chanced outputs
     */
    public List<FluidStack> getAllFluidOutputs() {
        List<FluidStack> recipeOutputs = new ArrayList<>(this.fluidOutputs);

        boolean scale = ChancedOutputBatch.scalesWorstCase(this.chancedFluidOutputs.getChancedOutputLogic());
        for (ChancedFluidOutput entry : this.chancedFluidOutputs.getChancedEntries()) {
            recipeOutputs.add(scale ? ChancedOutputBatch.scaleFluid(entry.getIngredient(), entry.getTrials()) :
                    entry.getIngredient().copy());
        }

        return recipeOutputs;
    }

    /**
     * Returns all outputs from the recipe.
     * This is where Chanced Outputs for the recipe are calculated.
     * The Recipe should be trimmed by calling {@link Recipe#getFluidAndChanceOutputs(int)} before calling this method,
     * if trimming is required.
     *
     * @param recipeTier  The Voltage Tier of the Recipe, used for chanced output calculation
     * @param machineTier The Voltage Tier of the Machine, used for chanced output calculation
     * @param recipeMap   The RecipeMap that the recipe is being performed upon, used for chanced output calculation
     * @return A list of all resulting ItemStacks from the recipe, after chance has been applied to any chanced outputs
     */
    public List<FluidStack> getResultFluidOutputs(int recipeTier, int machineTier, RecipeMap<?> recipeMap) {
        return getResultFluidOutputs(recipeTier, machineTier, recipeMap, 1);
    }

    /**
     * Returns all fluid outputs for the given number of operations. Regular outputs are multiplied by the operation
     * count, while chanced outputs are sampled from their multiplied trial count.
     */
    public List<FluidStack> getResultFluidOutputs(int recipeTier, int machineTier, RecipeMap<?> recipeMap,
                                                  int operations) {
        if (operations <= 0) {
            throw new IllegalArgumentException("Operations must be positive, got " + operations);
        }
        List<FluidStack> outputs = new ArrayList<>(GTUtility.copyFluidList(getFluidOutputs()));
        if (operations > 1) {
            for (int i = 0; i < outputs.size(); i++) {
                FluidStack fluid = outputs.get(i).copy();
                fluid.amount = ChancedOutputBatch.saturatedMultiply(fluid.amount, operations);
                outputs.set(i, fluid);
            }
        }

        ChanceBoostFunction function = recipeMap.getChanceFunction();
        List<ChancedFluidOutput> chancedOutputsList = ChancedOutputBatch.rollFluids(getChancedFluidOutputs(),
                function, recipeTier, machineTier, operations);

        if (chancedOutputsList == null) return outputs;

        Collection<FluidStack> resultChanced = new ArrayList<>();
        for (ChancedFluidOutput chancedOutput : chancedOutputsList) {
            FluidStack stackToAdd = chancedOutput.getIngredient().copy();
            for (FluidStack stackInList : resultChanced) {
                int insertable = stackInList.amount;
                if (insertable > 0 && stackInList.isFluidEqual(stackToAdd)) {
                    stackInList.amount = (int) Math.min((long) stackInList.amount + stackToAdd.amount,
                            Integer.MAX_VALUE);
                    stackToAdd = null;
                    break;
                }
            }
            if (stackToAdd != null) {
                resultChanced.add(stackToAdd);
            }
        }

        outputs.addAll(resultChanced);

        return outputs;
    }
    public List<ItemStack> getMufflerDustList() {
        return mufflerDustList;
    }

    public String getMufflerDustName() {
        StringBuilder mufflerDustName = new StringBuilder();
        for (ItemStack mufflerDust : mufflerDustList)
            mufflerDustName.append(mufflerDust.getDisplayName());
        return mufflerDustName.toString();
    }

    public boolean isHasSpecialMufflerDust() {
        return hasSpecialMufflerDust;
    }

    public int getDuration() {
        return duration;
    }

    public long getEUt() {
        return EUt;
    }

    public boolean isHidden() {
        return hidden;
    }

    public boolean isGroovyRecipe() {
        return groovyRecipe;
    }

    public boolean hasValidInputsForDisplay() {
        for (GTRecipeInput ingredient : inputs) {
            if (ingredient.isOreDict()) {
                if (OreDictionary.getOres(OreDictionary.getOreName(ingredient.getOreDict())).stream()
                        .anyMatch(s -> !s.isEmpty())) {
                    return true;
                }
            } else if (Arrays.stream(ingredient.getInputStacks()).anyMatch(s -> !s.isEmpty())) {
                return true;
            }
        }
        for (GTRecipeInput fluidInput : fluidInputs) {
            FluidStack fluidIngredient = fluidInput.getInputFluidStack();
            if (fluidIngredient != null && fluidIngredient.amount > 0) {
                return true;
            }
        }
        return false;
    }

    @NotNull
    public GTRecipeCategory getRecipeCategory() {
        return this.recipeCategory;
    }

    ///////////////////////////////////////////////////////////
    // Property Helper Methods //
    ///////////////////////////////////////////////////////////

    /**
     * @see RecipePropertyStorageImpl#get(RecipeProperty, Object)
     */
    @Contract("_, !null -> !null")
    public <T> @Nullable T getProperty(@NotNull RecipeProperty<T> property, @Nullable T defaultValue) {
        return recipePropertyStorage.get(property, defaultValue);
    }

    /**
     * @see RecipePropertyStorageImpl#contains(RecipeProperty)
     */
    public boolean hasProperty(@NotNull RecipeProperty<?> property) {
        return recipePropertyStorage.contains(property);
    }

    /**
     * @return the property storage
     */
    public @NotNull RecipePropertyStorage propertyStorage() {
        return recipePropertyStorage;
    }
}
