package gregtech.integration.theoneprobe.provider;

import gregtech.api.recipes.logic.CrossRecipeParallelScheduler.MergedSlotDisplay;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkableProgressHelperTest {

    @Test
    void durationProgressSwitchesBetweenTicksAndSecondsAndRespectsEnabledColor() {
        WorkableProgressHelper.ProgressDisplay hidden = WorkableProgressHelper.buildDurationProgress(5, 0, true);
        assertFalse(hidden.visible);
        assertEquals(WorkableProgressHelper.COLOR_ACTIVE_WORK, hidden.color);

        WorkableProgressHelper.ProgressDisplay ticks = WorkableProgressHelper.buildDurationProgress(7, 19, true);
        assertTrue(ticks.visible);
        assertEquals(" / 19 t", ticks.suffix);
        assertEquals(WorkableProgressHelper.COLOR_ACTIVE_WORK, ticks.color);

        WorkableProgressHelper.ProgressDisplay exactOneSec = WorkableProgressHelper.buildDurationProgress(20, 20, true);
        assertEquals(1, exactOneSec.current);
        assertEquals(1, exactOneSec.max);
        assertEquals(" / 1 s", exactOneSec.suffix);

        WorkableProgressHelper.ProgressDisplay seconds = WorkableProgressHelper.buildDurationProgress(30, 100, false);
        assertTrue(seconds.visible);
        assertEquals(2, seconds.current);
        assertEquals(5, seconds.max);
        assertEquals(" / 5 s", seconds.suffix);
        assertEquals(WorkableProgressHelper.COLOR_PAUSED, seconds.color);
    }

    @Test
    void computationProgressUsesCyanWhenEnabledAndHidesWhenMaxNonPositive() {
        WorkableProgressHelper.ProgressDisplay active = WorkableProgressHelper.buildComputationProgress(120, 400, true);
        assertTrue(active.visible);
        assertEquals(120, active.current);
        assertEquals(400, active.max);
        assertEquals(" / 400 CWU", active.suffix);
        assertEquals(WorkableProgressHelper.COLOR_ACTIVE_COMPUTATION, active.color);

        WorkableProgressHelper.ProgressDisplay paused = WorkableProgressHelper.buildComputationProgress(-5, 0, false);
        assertFalse(paused.visible);
        assertEquals(0, paused.current);
        assertEquals(0, paused.max);
        assertEquals(WorkableProgressHelper.COLOR_PAUSED, paused.color);
    }

    @Test
    void formatMergedSlotLineCoversNormalParallelBatchedAndNamelessSlots() {
        String batched = WorkableProgressHelper.formatMergedSlotLine(0, "Iron Ingot", 70, 140, 16, 64);
        assertTrue(batched.contains("#1: "));
        assertTrue(batched.contains("Iron Ingot"));
        assertTrue(batched.contains("x64"));
        assertTrue(batched.contains("(×4)"));
        assertTrue(batched.contains("3.5s/7.0s"));
        assertTrue(batched.contains("(50%)"));

        String parallelOnly = WorkableProgressHelper.formatMergedSlotLine(1, "Wire", 10, 20, 4, 4);
        assertTrue(parallelOnly.contains("x4"));
        assertFalse(parallelOnly.contains("(×"));
        assertTrue(parallelOnly.contains("0.5s/1.0s"));

        String singleTick = WorkableProgressHelper.formatMergedSlotLine(1, "Wire", 5, 19, 1, 1);
        assertFalse(singleTick.contains(" x"));
        assertTrue(singleTick.contains("5/19t"));

        String nameless = WorkableProgressHelper.formatMergedSlotLine(2, "", 0, 0, 0, 0);
        assertFalse(nameless.contains(" - "));
        assertTrue(nameless.contains("0/0t"));
        assertTrue(nameless.contains("(0%)"));

        String nullName = WorkableProgressHelper.formatMergedSlotLine(0, null, 4, 8, 4, 4);
        assertFalse(nullName.contains(" - "));
    }

    @Test
    void buildMergedSlotLinesCapsAtMaxDisplayAndAppendsEllipsis() {
        assertTrue(WorkableProgressHelper.buildMergedSlotLines(null, 2).isEmpty());
        assertTrue(WorkableProgressHelper.buildMergedSlotLines(Collections.emptyList(), 2).isEmpty());

        MergedSlotDisplay s1 = new MergedSlotDisplay(0, "A", 2, 2, 10, 20, 32L);
        MergedSlotDisplay s2 = new MergedSlotDisplay(1, "B", 4, 8, 10, 40, 64L);
        MergedSlotDisplay s3 = new MergedSlotDisplay(2, "C", 1, 1, 5, 10, 16L);

        assertTrue(WorkableProgressHelper.buildMergedSlotLines(Collections.singletonList(s1), 0).isEmpty());
        List<String> exact = WorkableProgressHelper.buildMergedSlotLines(Arrays.asList(s1, s2), 2);
        assertEquals(2, exact.size());
        assertTrue(exact.get(0).startsWith(TextStyleClass.INFO.toString()));
        assertTrue(exact.get(0).contains("A"));
        assertTrue(exact.get(1).contains("B"));

        List<String> truncated = WorkableProgressHelper.buildMergedSlotLines(Arrays.asList(s1, s2, s3), 2);
        assertEquals(3, truncated.size());
        assertEquals(TextStyleClass.INFO + TextFormatting.GRAY.toString() + "...", truncated.get(2));
    }
}
