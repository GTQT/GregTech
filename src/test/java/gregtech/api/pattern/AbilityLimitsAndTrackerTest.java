package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityLimitsAndTrackerTest {

    @Test
    void abilityGroupLimitValidatesBoundsMatchesAndImplementsValueEquality() {
        List<MultiblockAbility<?>> io = Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.EXPORT_ITEMS);
        AbilityGroupLimit a = new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 1, 3, io);
        AbilityGroupLimit same = new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 1, 3, io);
        assertEquals(a, a);
        assertEquals(a, same);
        assertEquals(a.hashCode(), same.hashCode());
        assertNotEquals(a, "other");
        assertNotEquals(a, null);
        assertNotEquals(a, new AbilityGroupLimit(MultiblockAbility.EXPORT_ITEMS, 1, 3, io));
        assertNotEquals(a, new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 0, 3, io));
        assertNotEquals(a, new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 1, -1, io));
        assertNotEquals(a, new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 1, 3,
                Collections.singletonList(MultiblockAbility.IMPORT_ITEMS)));
        assertEquals(MultiblockAbility.IMPORT_ITEMS, a.getDisplayAbility());
        assertEquals(1, a.getMin());
        assertEquals(3, a.getMax());
        assertEquals(io, a.getAbilities());
        assertThrows(UnsupportedOperationException.class, () -> a.getAbilities().add(MultiblockAbility.IMPORT_FLUIDS));
        assertTrue(a.matchesAny(Collections.singletonList(MultiblockAbility.EXPORT_ITEMS)));
        assertFalse(a.matchesAny(Collections.singletonList(MultiblockAbility.IMPORT_FLUIDS)));
        assertThrows(IllegalArgumentException.class,
                () -> new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, -1, 1, io));
        assertThrows(IllegalArgumentException.class,
                () -> new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 2, 1, io));
        assertThrows(IllegalArgumentException.class,
                () -> new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 0, 1, Collections.emptyList()));
    }

    @Test
    void trackerClampsOverridesSelectsRequiredHatchAndGuardsUnderflow() {
        Map<MultiblockAbility<?>, int[]> limits = new HashMap<>();
        limits.put(MultiblockAbility.IMPORT_ITEMS, new int[]{1, 4});
        AbilityGroupLimit group = new AbilityGroupLimit(
                MultiblockAbility.IMPORT_ITEMS, 1, 3,
                Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.EXPORT_ITEMS));
        Map<String, Integer> config = Collections.singletonMap(
                AbilityPlacementTracker.channelKey(MultiblockAbility.IMPORT_ITEMS), 9);
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(limits, Collections.singletonList(group), config);
        assertEquals(4, tracker.getEffectiveAbilityLimits().get(MultiblockAbility.IMPORT_ITEMS)[1]);
        assertEquals(3, tracker.getEffectiveGroupLimits().get(0).getMax());
        Map<String, Integer> lowCfg = Collections.singletonMap(
                AbilityPlacementTracker.channelKey(MultiblockAbility.IMPORT_ITEMS), 0);
        AbilityPlacementTracker clampedLow = new AbilityPlacementTracker(limits, Collections.singletonList(group), lowCfg);
        assertEquals(1, clampedLow.getEffectiveAbilityLimits().get(MultiblockAbility.IMPORT_ITEMS)[1]);
        assertEquals(1, clampedLow.getEffectiveGroupLimits().get(0).getMax());
        tracker.adjustAbilities(Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.IMPORT_ITEMS), 1);
        assertEquals(Integer.valueOf(1), tracker.getAbilityCounts().get(MultiblockAbility.IMPORT_ITEMS));
        assertEquals(Integer.valueOf(1), tracker.getGroupCounts().get(group));
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.IMPORT_FLUIDS), 0);
        tracker.adjustAbilities(Collections.emptyList(), 2);
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS), -5);
        assertTrue(tracker.getAbilityCounts().isEmpty());
        assertTrue(tracker.getGroupCounts().isEmpty());
    }

    @Test
    void trackerSelectHatchPrefersRequiredKeepsFirstOptionalAndHandlesGroupCaps() {
        Map<MultiblockAbility<?>, int[]> limits = new HashMap<>();
        limits.put(MultiblockAbility.IMPORT_ITEMS, new int[]{0, -1});
        limits.put(MultiblockAbility.EXPORT_ITEMS, new int[]{1, 2});
        AbilityGroupLimit fluidGroup = new AbilityGroupLimit(
                MultiblockAbility.IMPORT_FLUIDS, 1, 1, Collections.singletonList(MultiblockAbility.IMPORT_FLUIDS));
        AbilityGroupLimit unboundedGroup = new AbilityGroupLimit(
                MultiblockAbility.EXPORT_FLUIDS, 0, -1, Collections.singletonList(MultiblockAbility.EXPORT_FLUIDS));
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(
                limits, Arrays.asList(fluidGroup, unboundedGroup));
        assertEquals("opt1", tracker.selectHatch(new String[]{null, "empty", "opt1", "opt2"}, s ->
                "empty".equals(s) ? Collections.emptyList() : Collections.singletonList(MultiblockAbility.IMPORT_ITEMS)));
        assertEquals("req", tracker.selectHatch(new String[]{"opt1", "req"}, s ->
                Collections.singletonList("req".equals(s) ? MultiblockAbility.IMPORT_FLUIDS : MultiblockAbility.IMPORT_ITEMS)));
        assertNull(tracker.selectHatch(new String[]{"none"}, s -> Collections.emptyList()));
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.IMPORT_FLUIDS), 1);
        assertNull(tracker.selectHatch(new String[]{"f"}, s -> Collections.singletonList(MultiblockAbility.IMPORT_FLUIDS)));
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.EXPORT_ITEMS), 2);
        assertNull(tracker.selectHatch(new String[]{"o"}, s -> Collections.singletonList(MultiblockAbility.EXPORT_ITEMS)));
        assertEquals("u", tracker.selectHatch(new String[]{"u"}, s -> Collections.singletonList(MultiblockAbility.EXPORT_FLUIDS)));
        assertThrows(UnsupportedOperationException.class,
                () -> tracker.getAbilityCounts().put(MultiblockAbility.EXPORT_FLUIDS, 1));
        assertThrows(UnsupportedOperationException.class, () -> tracker.getGroupCounts().put(fluidGroup, 1));
    }

    @Property(tries = 100)
    void adjustAbilitiesCountsNeverGoNegative(
            @ForAll @IntRange(min = -5, max = 5) int first,
            @ForAll @IntRange(min = -5, max = 5) int second) {
        Map<MultiblockAbility<?>, int[]> limits = Collections.singletonMap(
                MultiblockAbility.IMPORT_ITEMS, new int[]{0, -1});
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(limits, Collections.emptyList());
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS), first);
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS), second);
        int count = tracker.getAbilityCounts().getOrDefault(MultiblockAbility.IMPORT_ITEMS, 0);
        assertTrue(count >= 0);
    }
}
