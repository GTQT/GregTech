package gregtech.api.recipes.chance.output;

import gregtech.api.GTValues;
import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Helpers for chanced outputs that carry a trial count instead of one entry per parallel operation.
 * <p>
 * When a recipe is multiplied by {@code N} operations, a plain chanced entry becomes one entry with
 * {@code trials = N}. Rolling that entry once draws the number of successes from the matching binomial
 * distribution, which is the same distribution as rolling the entry {@code N} times.
 */
public final class ChancedOutputBatch {

    private ChancedOutputBatch() {}

    /**
     * Multiplies two non-negative values, saturating at {@link Integer#MAX_VALUE}.
     */
    public static int saturatedMultiply(int value, int multiplier) {
        long product = (long) value * multiplier;
        if (product <= 0L) {
            return 0;
        }
        return product >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) product;
    }

    public static boolean isKnownLogic(ChancedOutputLogic logic) {
        return logic == ChancedOutputLogic.OR || logic == ChancedOutputLogic.AND ||
                logic == ChancedOutputLogic.XOR || logic == ChancedOutputLogic.NONE;
    }

    /**
     * Whether a worst-case output view should scale a counted entry by its trials. {@code XOR} can only
     * produce one entry and {@code NONE} never produces anything.
     */
    public static boolean scalesWorstCase(ChancedOutputLogic logic) {
        return logic != ChancedOutputLogic.NONE && logic != ChancedOutputLogic.XOR;
    }

    public static long logicalItemTrials(List<ChancedItemOutput> entries) {
        long total = 0L;
        for (ChancedItemOutput entry : entries) {
            total += entry.getTrials();
        }
        return total;
    }

    public static long logicalFluidTrials(List<ChancedFluidOutput> entries) {
        long total = 0L;
        for (ChancedFluidOutput entry : entries) {
            total += entry.getTrials();
        }
        return total;
    }

    /**
     * Copy of the ingredient with its count multiplied by {@code trials}, saturated.
     */
    public static ItemStack scaleItem(ItemStack ingredient, int trials) {
        ItemStack copy = ingredient.copy();
        copy.setCount(saturatedMultiply(copy.getCount(), trials));
        return copy;
    }

    /**
     * Copy of the fluid with its amount multiplied by {@code trials}, saturated.
     */
    public static FluidStack scaleFluid(FluidStack ingredient, int trials) {
        FluidStack copy = ingredient.copy();
        copy.amount = saturatedMultiply(copy.amount, trials);
        return copy;
    }

    /**
     * Keeps a prefix of the logical chanced positions, trimming trial counts instead of dropping an entry.
     */
    public static List<ChancedItemOutput> limitItems(List<ChancedItemOutput> entries, int limit) {
        if (limit < 0 || logicalItemTrials(entries) <= limit) {
            return entries;
        }
        if (limit == 0) {
            return Collections.emptyList();
        }
        List<ChancedItemOutput> limited = new ArrayList<>();
        int remaining = limit;
        for (ChancedItemOutput entry : entries) {
            if (remaining <= 0) {
                break;
            }
            int take = Math.min(entry.getTrials(), remaining);
            if (take == entry.getTrials()) {
                limited.add(entry);
            } else {
                limited.add(new ChancedItemOutput(entry.getIngredient().copy(), entry.getChance(),
                        entry.getChanceBoost(), take));
            }
            remaining -= take;
        }
        return limited;
    }

    /**
     * Fluid counterpart of {@link #limitItems(List, int)}.
     */
    public static List<ChancedFluidOutput> limitFluids(List<ChancedFluidOutput> entries, int limit) {
        if (limit < 0 || logicalFluidTrials(entries) <= limit) {
            return entries;
        }
        if (limit == 0) {
            return Collections.emptyList();
        }
        List<ChancedFluidOutput> limited = new ArrayList<>();
        int remaining = limit;
        for (ChancedFluidOutput entry : entries) {
            if (remaining <= 0) {
                break;
            }
            int take = Math.min(entry.getTrials(), remaining);
            if (take == entry.getTrials()) {
                limited.add(entry);
            } else {
                limited.add(new ChancedFluidOutput(entry.getIngredient().copy(), entry.getChance(),
                        entry.getChanceBoost(), take));
            }
            remaining -= take;
        }
        return limited;
    }

    /**
     * Rolls item outputs, sampling counted entries instead of expanding them. When neither the entries nor the
     * operation count require batching, the original roll path is used unchanged.
     */
    public static @Nullable List<ChancedItemOutput> rollItems(
            ChancedOutputList<ItemStack, ChancedItemOutput> list,
            ChanceBoostFunction boostFunction, int baseTier, int machineTier, int operations) {
        if (operations <= 0) {
            throw new IllegalArgumentException("Chanced output operations must be positive, got " + operations);
        }
        List<ChancedItemOutput> entries = list.getChancedEntries();
        if (!hasCountedItems(entries) && operations == 1) {
            return list.roll(boostFunction, baseTier, machineTier);
        }
        return rollCountedItems(list, boostFunction, baseTier, machineTier, operations);
    }

    /**
     * Fluid counterpart of {@link #rollItems(ChancedOutputList, ChanceBoostFunction, int, int, int)}.
     */
    public static @Nullable List<ChancedFluidOutput> rollFluids(
            ChancedOutputList<FluidStack, ChancedFluidOutput> list,
            ChanceBoostFunction boostFunction, int baseTier, int machineTier, int operations) {
        if (operations <= 0) {
            throw new IllegalArgumentException("Chanced output operations must be positive, got " + operations);
        }
        List<ChancedFluidOutput> entries = list.getChancedEntries();
        if (!hasCountedFluids(entries) && operations == 1) {
            return list.roll(boostFunction, baseTier, machineTier);
        }
        return rollCountedFluids(list, boostFunction, baseTier, machineTier, operations);
    }

    private static boolean hasCountedItems(List<ChancedItemOutput> entries) {
        for (ChancedItemOutput entry : entries) {
            if (entry.getTrials() > 1) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasCountedFluids(List<ChancedFluidOutput> entries) {
        for (ChancedFluidOutput entry : entries) {
            if (entry.getTrials() > 1) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable List<ChancedItemOutput> rollCountedItems(
            ChancedOutputList<ItemStack, ChancedItemOutput> list,
            ChanceBoostFunction boostFunction, int baseTier, int machineTier, int operations) {
        ChancedOutputLogic logic = list.getChancedOutputLogic();
        List<ChancedItemOutput> entries = list.getChancedEntries();
        if (!isKnownLogic(logic)) {
            return logic.roll(expandItems(entries, operations), boostFunction, baseTier, machineTier);
        }
        if (logic == ChancedOutputLogic.NONE) {
            return null;
        }
        if (logic == ChancedOutputLogic.AND) {
            return rollAndItems(entries, boostFunction, baseTier, machineTier, operations);
        }
        if (logic == ChancedOutputLogic.XOR) {
            return rollXorItems(entries, boostFunction, baseTier, machineTier, operations);
        }
        return rollOrItems(entries, boostFunction, baseTier, machineTier, operations);
    }

    private static @Nullable List<ChancedFluidOutput> rollCountedFluids(
            ChancedOutputList<FluidStack, ChancedFluidOutput> list,
            ChanceBoostFunction boostFunction, int baseTier, int machineTier, int operations) {
        ChancedOutputLogic logic = list.getChancedOutputLogic();
        List<ChancedFluidOutput> entries = list.getChancedEntries();
        if (!isKnownLogic(logic)) {
            return logic.roll(expandFluids(entries, operations), boostFunction, baseTier, machineTier);
        }
        if (logic == ChancedOutputLogic.NONE) {
            return null;
        }
        if (logic == ChancedOutputLogic.AND) {
            return rollAndFluids(entries, boostFunction, baseTier, machineTier, operations);
        }
        if (logic == ChancedOutputLogic.XOR) {
            return rollXorFluids(entries, boostFunction, baseTier, machineTier, operations);
        }
        return rollOrFluids(entries, boostFunction, baseTier, machineTier, operations);
    }

    private static @Nullable List<ChancedItemOutput> rollOrItems(
            List<ChancedItemOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        List<ChancedItemOutput> outputs = new ArrayList<>(entries.size());
        for (ChancedItemOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            int successes = successes(entry, boostFunction, baseTier, machineTier, trials);
            if (successes > 0) {
                outputs.add(new ChancedItemOutput(scaleItem(entry.getIngredient(), successes),
                        entry.getChance(), entry.getChanceBoost()));
            }
        }
        return outputs.isEmpty() ? null : outputs;
    }

    private static @Nullable List<ChancedFluidOutput> rollOrFluids(
            List<ChancedFluidOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        List<ChancedFluidOutput> outputs = new ArrayList<>(entries.size());
        for (ChancedFluidOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            int successes = successes(entry, boostFunction, baseTier, machineTier, trials);
            if (successes > 0) {
                outputs.add(new ChancedFluidOutput(scaleFluid(entry.getIngredient(), successes),
                        entry.getChance(), entry.getChanceBoost()));
            }
        }
        return outputs.isEmpty() ? null : outputs;
    }

    private static @Nullable List<ChancedItemOutput> rollAndItems(
            List<ChancedItemOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        double probability = 1.0;
        for (ChancedItemOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            int chance = ChancedOutputLogic.getChance(entry, boostFunction, baseTier, machineTier);
            probability *= Math.pow(effectiveProbability(chance), trials);
            if (probability <= 0.0) {
                return null;
            }
        }
        if (GTValues.RNG.nextDouble() >= probability) {
            return null;
        }
        List<ChancedItemOutput> outputs = new ArrayList<>(entries.size());
        for (ChancedItemOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            outputs.add(new ChancedItemOutput(scaleItem(entry.getIngredient(), trials),
                    entry.getChance(), entry.getChanceBoost()));
        }
        return outputs;
    }

    private static @Nullable List<ChancedFluidOutput> rollAndFluids(
            List<ChancedFluidOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        double probability = 1.0;
        for (ChancedFluidOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            int chance = ChancedOutputLogic.getChance(entry, boostFunction, baseTier, machineTier);
            probability *= Math.pow(effectiveProbability(chance), trials);
            if (probability <= 0.0) {
                return null;
            }
        }
        if (GTValues.RNG.nextDouble() >= probability) {
            return null;
        }
        List<ChancedFluidOutput> outputs = new ArrayList<>(entries.size());
        for (ChancedFluidOutput entry : entries) {
            int trials = saturatedMultiply(entry.getTrials(), operations);
            outputs.add(new ChancedFluidOutput(scaleFluid(entry.getIngredient(), trials),
                    entry.getChance(), entry.getChanceBoost()));
        }
        return outputs;
    }

    private static @Nullable List<ChancedItemOutput> rollXorItems(
            List<ChancedItemOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        if (entries.isEmpty()) {
            return null;
        }
        double[] weights = new double[entries.size()];
        double survival = 1.0;
        for (int index = 0; index < entries.size(); index++) {
            ChancedItemOutput entry = entries.get(index);
            int trials = saturatedMultiply(entry.getTrials(), operations);
            double probability = effectiveProbability(ChancedOutputLogic.getChance(entry, boostFunction,
                    baseTier, machineTier));
            double failAll = Math.pow(1.0 - probability, trials);
            weights[index] = survival * (1.0 - failAll);
            survival *= failAll;
        }
        int winner = pickXor(weights);
        if (winner < 0) {
            return null;
        }
        ChancedItemOutput entry = entries.get(winner);
        return Collections.singletonList(new ChancedItemOutput(entry.getIngredient().copy(),
                entry.getChance(), entry.getChanceBoost()));
    }

    private static @Nullable List<ChancedFluidOutput> rollXorFluids(
            List<ChancedFluidOutput> entries, ChanceBoostFunction boostFunction,
            int baseTier, int machineTier, int operations) {
        if (entries.isEmpty()) {
            return null;
        }
        double[] weights = new double[entries.size()];
        double survival = 1.0;
        for (int index = 0; index < entries.size(); index++) {
            ChancedFluidOutput entry = entries.get(index);
            int trials = saturatedMultiply(entry.getTrials(), operations);
            double probability = effectiveProbability(ChancedOutputLogic.getChance(entry, boostFunction,
                    baseTier, machineTier));
            double failAll = Math.pow(1.0 - probability, trials);
            weights[index] = survival * (1.0 - failAll);
            survival *= failAll;
        }
        int winner = pickXor(weights);
        if (winner < 0) {
            return null;
        }
        ChancedFluidOutput entry = entries.get(winner);
        return Collections.singletonList(new ChancedFluidOutput(entry.getIngredient().copy(),
                entry.getChance(), entry.getChanceBoost()));
    }

    private static int pickXor(double[] weights) {
        // The residual [sum, 1) is the "no entry wins" outcome and must stay reachable.
        double roll = GTValues.RNG.nextDouble();
        for (int index = 0; index < weights.length; index++) {
            if (roll < weights[index]) {
                return index;
            }
            roll -= weights[index];
        }
        return -1;
    }

    private static int successes(ChancedItemOutput entry, ChanceBoostFunction boostFunction, int baseTier,
                                 int machineTier, int trials) {
        int chance = ChancedOutputLogic.getChance(entry, boostFunction, baseTier, machineTier);
        if (trials == 1) {
            return ChancedOutputLogic.passesChance(chance) ? 1 : 0;
        }
        return ChancedOutputSampler.binomialSuccesses(trials, chance);
    }

    private static int successes(ChancedFluidOutput entry, ChanceBoostFunction boostFunction, int baseTier,
                                 int machineTier, int trials) {
        int chance = ChancedOutputLogic.getChance(entry, boostFunction, baseTier, machineTier);
        if (trials == 1) {
            return ChancedOutputLogic.passesChance(chance) ? 1 : 0;
        }
        return ChancedOutputSampler.binomialSuccesses(trials, chance);
    }

    private static double effectiveProbability(int chance) {
        if (chance <= 0) {
            return 0.0;
        }
        if (chance >= 9_999) {
            return 1.0;
        }
        return (chance + 1) / 10_000.0;
    }

    private static List<ChancedItemOutput> expandItems(List<ChancedItemOutput> entries, int operations) {
        long total = 0L;
        for (ChancedItemOutput entry : entries) {
            total += (long) entry.getTrials() * operations;
        }
        if (total == 0L) {
            return Collections.emptyList();
        }
        if (total > Integer.MAX_VALUE) {
            throw new IllegalStateException("Chanced output expansion overflow: " + total);
        }
        List<ChancedItemOutput> expanded = new ArrayList<>((int) total);
        for (ChancedItemOutput entry : entries) {
            int count = saturatedMultiply(entry.getTrials(), operations);
            for (int index = 0; index < count; index++) {
                expanded.add(entry.copy());
            }
        }
        return expanded;
    }

    private static List<ChancedFluidOutput> expandFluids(List<ChancedFluidOutput> entries, int operations) {
        long total = 0L;
        for (ChancedFluidOutput entry : entries) {
            total += (long) entry.getTrials() * operations;
        }
        if (total == 0L) {
            return Collections.emptyList();
        }
        if (total > Integer.MAX_VALUE) {
            throw new IllegalStateException("Chanced output expansion overflow: " + total);
        }
        List<ChancedFluidOutput> expanded = new ArrayList<>((int) total);
        for (ChancedFluidOutput entry : entries) {
            int count = saturatedMultiply(entry.getTrials(), operations);
            for (int index = 0; index < count; index++) {
                expanded.add(entry.copy());
            }
        }
        return expanded;
    }
}
