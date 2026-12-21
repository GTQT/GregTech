package gregtech.common.command.benchmark;

import gregtech.api.GTValues;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.util.GTLog;
import gregtech.api.util.TaskScheduler;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;

import com.github.bsideup.jabel.Desugar;
import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.NotNull;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;

public class CommandBenchmarkLookup extends CommandBase {

    @Override
    public @NotNull String getName() {
        return "lookup";
    }

    @Override
    public @NotNull String getUsage(@NotNull ICommandSender sender) {
        return "gregtech.command.benchmark.lookup.usage";
    }

    @Override
    public void execute(@NotNull MinecraftServer server, @NotNull ICommandSender sender,
                        String[] args) throws CommandException {
        int[] parsed;
        try {
            parsed = BenchmarkMathHelper.parseLookupArgs(args);
        } catch (IllegalArgumentException ignored) {
            throw new WrongUsageException("gregtech.command.benchmark.lookup.usage");
        }
        int trials = parsed[0];
        int rate = parsed[1];
        if (CommandBenchmark.ACTIVE_BENCHMARK != null) {
            throw new CommandException(
                    "A benchmark is currently running! Run '/gregtech benchmark abort' to abort the active benchmark.");
        }
        GTLog.logger.info("[Benchmarking] Starting recipe lookup benchmarking...");
        CommandBenchmark.ACTIVE_BENCHMARK = new BenchmarkingTask(sender, trials, rate);
        TaskScheduler.scheduleTask(server.getWorld(0), CommandBenchmark.ACTIVE_BENCHMARK);
    }

    interface RecipeLookupFunction {

        Collection<Recipe> find(long voltage, List<ItemStack> items, List<FluidStack> fluids);
    }

    @Desugar
    record TrialResults(long noMatchTest, long oneMatchExactTest, long threeMatchExcessTest) {}

    @Desugar
    record BenchmarkResults(double[] noMatchTest, double[] oneMatchExactTest, double[] threeMatchExcessTest) {}

    private static class BenchmarkingTask implements BenchmarkTask {

        private final ICommandSender sender;
        private final int trials;
        private final int rate;
        private int trialsCompleted;
        private final Object2ObjectOpenHashMap<RecipeMap<?>, ObjectArrayList<TrialResults>> nsTrialTimes = new Object2ObjectOpenHashMap<>();
        private final Object2ObjectOpenHashMap<RecipeMap<?>, List<Recipe>> recipeLists = new Object2ObjectOpenHashMap<>();
        private int failureCount = 0;

        private BenchmarkingTask(ICommandSender sender, int trials, int rate) {
            this.sender = sender;
            this.trials = trials;
            this.rate = rate;
        }

        @Override
        public void abort() {
            this.trialsCompleted = Integer.MIN_VALUE;
        }

        @Override
        public boolean run() {
            if (trialsCompleted == Integer.MIN_VALUE) return false;
            for (int i = 0; i < rate && trialsCompleted < trials; i++) {
                for (RecipeMap<?> map : RecipeMap.getRecipeMaps()) {
                    if (recipeLists.computeIfAbsent(map, m -> new ObjectArrayList<>(m.getRecipeList())).isEmpty())
                        continue;
                    nsTrialTimes.computeIfAbsent(map, m -> new ObjectArrayList<>())
                            .add(trial(recipeLists.get(map), (v, it, f) -> {
                                Recipe r = map.findRecipe(v, it, f);
                                return r == null ? Collections.emptyList() : ImmutableList.of(r);
                            }));
                }
                trialsCompleted += 1;
                if (BenchmarkMathHelper.isProgressMilestone(trialsCompleted)) {
                    sender.sendMessage(new TextComponentTranslation("gregtech.command.benchmark.lookup.progress",
                            trialsCompleted, trials)
                            .setStyle(new Style().setColor(TextFormatting.GREEN)));
                    GTLog.logger.info("[Benchmarking] {}th trial complete...", trialsCompleted);
                }
            }
            return finish();
        }

        private TrialResults trial(List<Recipe> recipeSpace, RecipeLookupFunction function) {
            Recipe[] sample = new Recipe[10];
            for (int i = 0; i < 10; i++) {
                double r = Math.random();
                sample[i] = recipeSpace.get((int) (r * recipeSpace.size()));
            }
            // no match trial
            Set<GTRecipeInput> seen = new ObjectOpenHashSet<>();
            List<ItemStack> items = new ObjectArrayList<>();
            List<FluidStack> fluids = new ObjectArrayList<>();
            for (Recipe r : sample) {
                // if adding an item input would lead to recipe matching, do not add it.
                if (r.getInputs().size() > 1) {
                    int beforeSize = items.size();
                    r.getInputs().stream().filter(i -> !seen.contains(i)).findAny()
                            .ifPresent(input -> {
                                ItemStack stack = input.getInputStacks()[0].copy();
                                stack.setCount(input.getAmount());
                                items.add(stack);
                            });
                    if (items.size() > beforeSize) {
                        for (Recipe value : sample) {
                            if (value.matches(false, items, fluids)) {
                                items.remove(items.size() - 1);
                                break;
                            }
                        }
                    }
                }
                // if adding a fluid input would lead to recipe matching, do not add it
                if (r.getFluidInputs().size() > 1) {
                    int beforeSize = fluids.size();
                    r.getFluidInputs().stream().filter(i -> !seen.contains(i)).findAny()
                            .ifPresent(input -> {
                                FluidStack stack = input.getInputFluidStack().copy();
                                stack.amount = input.getAmount();
                                fluids.add(stack);
                            });
                    if (fluids.size() > beforeSize) {
                        for (Recipe recipe : sample) {
                            if (recipe.matches(false, items, fluids)) {
                                fluids.remove(fluids.size() - 1);
                                break;
                            }
                        }
                    }
                }
                // prevent randomly adding inputs in the future that would lead to matching a recipe
                seen.addAll(r.getInputs());
                seen.addAll(r.getFluidInputs());
            }
            long start = System.nanoTime();
            Collection<Recipe> out = function.find(Long.MAX_VALUE, items, fluids);
            // in a real situation, any outputs would be run through a count match until the first success if found.
            // run this matching while timing to penalize returning too many possible matches
            for (Recipe r : out) {
                if (r.matches(false, items, fluids)) {
                    break;
                }
            }
            long timeNoMatch = System.nanoTime() - start;
            for (Recipe r : sample) {
                if (out.contains(r)) {
                    failureCount += 1;
                    GTLog.logger.info("[Benchmarking] Recipe {} has failed the no match test for sample:", r);
                    for (Recipe o : sample) {
                        GTLog.logger.info("[Benchmarking] - {}", o);
                    }
                }
            }

            // three match excess trial
            for (int i = 0; i < 3; i++) {
                for (GTRecipeInput input : sample[i].getInputs()) {
                    ItemStack stack = input.getInputStacks()[0].copy();
                    stack.setCount(input.getAmount());
                    items.add(stack);
                }
                for (GTRecipeInput input : sample[i].getFluidInputs()) {
                    FluidStack stack = input.getInputFluidStack().copy();
                    stack.amount = input.getAmount();
                    fluids.add(stack);
                }
            }
            start = System.nanoTime();
            out = function.find(Long.MAX_VALUE, items, fluids);
            // in a real situation, any outputs would be run through a count match.
            // run this matching while timing to penalize returning too many possible matches
            for (Recipe r : out) {
                if (r.matches(false, items, fluids)) {
                    break;
                }
            }
            long timeThreeExcess = System.nanoTime() - start;
            // re-enable this code block once lookup returns proper lists of matching recipes
            // for (int i = 0; i < 3; i++) {
            // Recipe r = sample[i];
            // if (!out.contains(r)) {
            // throw new CommandException("Something in the benchmark's three match test is wrong! Report this to mod
            // authors with context.");
            // }
            // }

            // one match exact trial
            items.clear();
            fluids.clear();
            for (GTRecipeInput input : sample[0].getInputs()) {
                ItemStack stack = input.getInputStacks()[0].copy();
                stack.setCount(input.getAmount());
                items.add(stack);
            }
            for (GTRecipeInput input : sample[0].getFluidInputs()) {
                FluidStack stack = input.getInputFluidStack().copy();
                stack.amount = input.getAmount();
                fluids.add(stack);
            }
            start = System.nanoTime();
            out = function.find(Long.MAX_VALUE, items, fluids);
            // in a real situation, any outputs would be run through a count match.
            // run this matching while timing to penalize returning too many possible matches
            for (Recipe r : out) {
                if (r.matches(false, items, fluids)) {
                    break;
                }
            }
            long timeOneExact = System.nanoTime() - start;
            if (!out.contains(sample[0])) {
                failureCount += 1;
                GTLog.logger.info("[Benchmarking] Recipe {} has failed the exact match test.", sample[0]);
            }
            return new TrialResults(timeNoMatch, timeOneExact, timeThreeExcess);
        }

        private double[] representativeNumbers(List<TrialResults> results, ToLongFunction<TrialResults> func) {
            long[] values = new long[results.size()];
            for (int i = 0; i < results.size(); i++) {
                values[i] = func.applyAsLong(results.get(i));
            }
            return BenchmarkMathHelper.fiveNumberSummary(values);
        }

        private BenchmarkResults composeResults(List<TrialResults> results) {
            return new BenchmarkResults(representativeNumbers(results, TrialResults::noMatchTest),
                    representativeNumbers(results, TrialResults::oneMatchExactTest),
                    representativeNumbers(results, TrialResults::threeMatchExcessTest));
        }

        private boolean finish() {
            if (trialsCompleted < trials) return true;

            GTLog.logger.info("[Benchmarking] Benchmarking complete. Outputting results:");
            Object2ObjectOpenHashMap<RecipeMap<?>, BenchmarkResults> resultsCache = new Object2ObjectOpenHashMap<>();
            for (var entry : nsTrialTimes.entrySet()) {
                BenchmarkResults results = composeResults(entry.getValue());
                resultsCache.put(entry.getKey(), results);
                GTLog.logger.info("[Benchmarking] Recipe Map {}, measurements in nanoseconds:",
                        entry.getKey().getLocalizedName());
                GTLog.logger.info("[Benchmarking] - Characteristic numbers for No Match: {}", results.noMatchTest());
                GTLog.logger.info("[Benchmarking] - Characteristic numbers for One Match Exact: {}",
                        results.oneMatchExactTest());
                GTLog.logger.info("[Benchmarking] - Characteristic numbers for Three Match Excess: {}",
                        results.threeMatchExcessTest());
            }
            sender.sendMessage(new TextComponentTranslation("gregtech.command.benchmark.lookup.success")
                    .setStyle(new Style().setColor(TextFormatting.GREEN)));
            sender.sendMessage(
                    new TextComponentTranslation("gregtech.command.benchmark.lookup.failures", failureCount)
                            .setStyle(new Style().setColor(TextFormatting.RED)));
            Path path = Loader.instance().getConfigDir().toPath().resolve(GTValues.MODID)
                    .resolve("benchmark-lookup-results.csv");

            try (FileWriter writer = new FileWriter(path.toFile())) {
                writer.append("Recipe Map,Trial Type,Minimum,Q1,Median,Q3,Maximum\n");
                for (var entry : resultsCache.entrySet()) {
                    String mapName = entry.getKey().getLocalizedName();
                    writer.append(BenchmarkMathHelper.formatCsvRow(mapName, "No Match",
                            entry.getValue().noMatchTest()));
                    writer.append(BenchmarkMathHelper.formatCsvRow(mapName, "One Match Exact",
                            entry.getValue().oneMatchExactTest()));
                    writer.append(BenchmarkMathHelper.formatCsvRow(mapName, "Three Match Excess",
                            entry.getValue().threeMatchExcessTest()));
                }
                GTLog.logger.info("[Benchmarking] Output saved to csv file 'benchmark-lookup-results.csv'");
                sender.sendMessage(new TextComponentTranslation("gregtech.command.benchmark.lookup.written")
                        .setStyle(new Style().setColor(TextFormatting.GREEN)));
            } catch (IOException e) {
                GTLog.logger.error(
                        "[Benchmarking] Failed to output to csv file 'benchmark-lookup-results.csv' in the config folder",
                        e);
            }
            CommandBenchmark.ACTIVE_BENCHMARK = null;
            return false;
        }
    }
}
