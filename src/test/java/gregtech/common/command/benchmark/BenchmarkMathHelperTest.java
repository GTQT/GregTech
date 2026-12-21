package gregtech.common.command.benchmark;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BenchmarkMathHelperTest {

    @AfterEach
    void restoreBenchmarkState() {
        CommandBenchmark.ACTIVE_BENCHMARK = null;
    }

    @Test
    void parseLookupArgsParsesDefaultsDistinctTrialsAndRateAndRejectsInvalid() {
        assertArrayEquals(new int[] { 100, 10 }, BenchmarkMathHelper.parseLookupArgs(new String[0]));
        assertArrayEquals(new int[] { 40, 10 }, BenchmarkMathHelper.parseLookupArgs(new String[] { "40" }));
        assertArrayEquals(new int[] { 25, 7 }, BenchmarkMathHelper.parseLookupArgs(new String[] { "25", "7" }));

        assertThrows(IllegalArgumentException.class, () -> BenchmarkMathHelper.parseLookupArgs(null));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkMathHelper.parseLookupArgs(new String[] { "10", "5", "1" }));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkMathHelper.parseLookupArgs(new String[] { "0" }));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkMathHelper.parseLookupArgs(new String[] { "10", "-3" }));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkMathHelper.parseLookupArgs(new String[] { "abc" }));
        assertThrows(IllegalArgumentException.class,
                () -> BenchmarkMathHelper.parseLookupArgs(new String[] { null }));
    }

    @Test
    void fiveNumberSummaryComputesExactQuartilesForSingleAndEvenHalfSizes() {
        assertThrows(IllegalArgumentException.class, () -> BenchmarkMathHelper.fiveNumberSummary(null));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkMathHelper.fiveNumberSummary(new long[0]));

        assertArrayEquals(new double[] { 42, 42, 42, 42, 42 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 42 }), 1e-9);
        assertArrayEquals(new double[] { 10, 10, 15, 20, 20 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 20, 10 }), 1e-9);
        assertArrayEquals(new double[] { 1, 1, 2, 3, 3 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 3, 1, 2 }), 1e-9);
        assertArrayEquals(new double[] { 1, 1.5, 2.5, 3.5, 4 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 4, 2, 1, 3 }), 1e-9);
        assertArrayEquals(new double[] { 1, 1.5, 3, 4.5, 5 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 5, 1, 4, 2, 3 }), 1e-9);
        assertArrayEquals(new double[] { 1, 2, 3.5, 5, 6 },
                BenchmarkMathHelper.fiveNumberSummary(new long[] { 6, 3, 1, 5, 2, 4 }), 1e-9);
    }

    @Test
    void fiveNumberSummaryHandlesLargeValuesWithoutOverflowOrInputMutation() {
        long big = Long.MAX_VALUE - 4L;
        long[] input = { big + 2L, big, big + 4L, big + 1L };
        long[] snapshot = Arrays.copyOf(input, input.length);
        double[] stats = BenchmarkMathHelper.fiveNumberSummary(input);
        assertArrayEquals(snapshot, input);
        assertTrue(stats[0] <= stats[1] && stats[1] <= stats[2] && stats[2] <= stats[3] && stats[3] <= stats[4]);
        assertEquals((double) big, stats[0]);
        assertEquals((double) (big + 4L), stats[4]);
    }

    @Property(tries = 80)
    void fiveNumberSummaryIsMonotonicAndPermutationInvariant(
            @ForAll @Size(min = 1, max = 30) List<Long> sample) {
        long[] arr = new long[sample.size()];
        for (int i = 0; i < sample.size(); i++) {
            arr[i] = sample.get(i);
        }
        double[] stats = BenchmarkMathHelper.fiveNumberSummary(arr);
        assertTrue(stats[0] <= stats[1]);
        assertTrue(stats[1] <= stats[2]);
        assertTrue(stats[2] <= stats[3]);
        assertTrue(stats[3] <= stats[4]);

        Collections.reverse(sample);
        long[] reversed = new long[sample.size()];
        for (int i = 0; i < sample.size(); i++) {
            reversed[i] = sample.get(i);
        }
        assertArrayEquals(stats, BenchmarkMathHelper.fiveNumberSummary(reversed));
    }

    @Test
    void progressMilestoneAndCsvRowFormattingWorkAtBoundaries() {
        assertFalse(BenchmarkMathHelper.isProgressMilestone(0));
        assertFalse(BenchmarkMathHelper.isProgressMilestone(1));
        assertTrue(BenchmarkMathHelper.isProgressMilestone(2));
        assertFalse(BenchmarkMathHelper.isProgressMilestone(3));
        assertTrue(BenchmarkMathHelper.isProgressMilestone(4));
        assertTrue(BenchmarkMathHelper.isProgressMilestone(64));
        assertFalse(BenchmarkMathHelper.isProgressMilestone(-4));

        assertEquals("Macerator,No Match,1.0,2.0,3.0,4.0,5.0\n",
                BenchmarkMathHelper.formatCsvRow("Macerator", "No Match", new double[] { 1, 2, 3, 4, 5 }));
    }

    @Test
    void benchmarkCommandsExposeMetadataAbortActiveTaskAndGuardDuplicateRuns() {
        ICommandSender sender = mock(ICommandSender.class);
        CommandBenchmark parent = new CommandBenchmark();
        assertEquals("benchmark", parent.getName());
        assertEquals("gregtech.command.benchmark.usage", parent.getUsage(sender));
        assertEquals(3, parent.getRequiredPermissionLevel());
        assertNotNull(parent.getSubCommand("lookup"));
        assertNotNull(parent.getSubCommand("abort"));

        CommandBenchmarkAbort abort = new CommandBenchmarkAbort();
        assertEquals("abort", abort.getName());
        assertEquals("gregtech.command.benchmark.abort.usage", abort.getUsage(sender));
        assertThrows(CommandException.class, () -> abort.execute(null, sender, new String[0]));

        BenchmarkTask task = mock(BenchmarkTask.class);
        CommandBenchmark.ACTIVE_BENCHMARK = task;
        CommandBenchmarkLookup lookup = new CommandBenchmarkLookup();
        assertEquals("lookup", lookup.getName());
        assertEquals("gregtech.command.benchmark.lookup.usage", lookup.getUsage(sender));
        assertThrows(WrongUsageException.class, () -> lookup.execute(null, sender, new String[] { "0" }));
        assertThrows(CommandException.class, () -> lookup.execute(null, sender, new String[0]));

        assertThrows(CommandException.class, () -> abort.execute(null, sender, new String[0]));
        verify(task).abort();
        assertNull(CommandBenchmark.ACTIVE_BENCHMARK);
    }
}
