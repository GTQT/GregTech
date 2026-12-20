package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static gregtech.api.metatileentity.multiblock.MultiblockAbility.EXPORT_FLUIDS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.EXPORT_ITEMS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.IMPORT_FLUIDS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.IMPORT_ITEMS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.STEAM_IMPORT_ITEMS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewAbilityPlacementTest {

    private enum Hatch {
        COMBINED(IMPORT_FLUIDS, IMPORT_ITEMS),
        FLUID(IMPORT_FLUIDS);

        final List<MultiblockAbility<?>> abilities;

        Hatch(MultiblockAbility<?>... abilities) {
            this.abilities = Arrays.asList(abilities);
        }
    }

    @Test
    void itemQuotaLeavesRoomForFluidOnlyHatch() {
        Map<MultiblockAbility<?>, int[]> limits = new HashMap<>();
        limits.put(IMPORT_ITEMS, new int[] { 1, 4 });
        limits.put(IMPORT_FLUIDS, new int[] { 1, 4 });
        Map<String, Integer> caps = Collections.singletonMap(AbilityPlacementTracker.channelKey(IMPORT_ITEMS), 1);
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(limits, Collections.emptyList(), caps);
        tracker.adjustAbilities(Collections.singletonList(IMPORT_ITEMS), 1);
        Hatch selected = tracker.selectHatch(Hatch.values(), hatch -> hatch.abilities);
        assertSame(Hatch.FLUID, selected);
        assertEquals(Collections.singletonMap(IMPORT_ITEMS, 1), tracker.getAbilityCounts());
        tracker.adjustAbilities(selected.abilities, 1);
        assertEquals(Integer.valueOf(1), tracker.getAbilityCounts().get(IMPORT_ITEMS));
        assertEquals(Integer.valueOf(1), tracker.getAbilityCounts().get(IMPORT_FLUIDS));
    }

    @Test
    void combinedHatchRemainsPreferredWhenBothAbilitiesFit() {
        Map<MultiblockAbility<?>, int[]> limits = new HashMap<>();
        limits.put(IMPORT_ITEMS, new int[] { 1, 1 });
        limits.put(IMPORT_FLUIDS, new int[] { 1, 1 });
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(limits, Collections.emptyList());
        Hatch selected = tracker.selectHatch(Hatch.values(), hatch -> hatch.abilities);
        assertSame(Hatch.COMBINED, selected);
        assertTrue(tracker.getAbilityCounts().isEmpty());
        tracker.adjustAbilities(selected.abilities, 1);
        assertEquals(2, tracker.getAbilityCounts().size());
        assertNull(tracker.selectHatch(Hatch.values(), hatch -> hatch.abilities));
    }

    @Test
    void fluidHatchCircuitDoesNotConsumeAnExcludedBusSlotAfterPreviewClamping() {
        AbilityGroupLimit group = new AbilityGroupLimit(STEAM_IMPORT_ITEMS, 0, 4,
                Arrays.asList(STEAM_IMPORT_ITEMS, IMPORT_ITEMS), Hatch.COMBINED.abilities);
        var caps = Collections.singletonMap(AbilityPlacementTracker.channelKey(STEAM_IMPORT_ITEMS), 1);
        var tracker = new AbilityPlacementTracker(Collections.emptyMap(), Collections.singletonList(group), caps);
        tracker.adjustAbilities(Hatch.COMBINED.abilities, 1);
        assertTrue(tracker.getGroupCounts().isEmpty());
        tracker.adjustAbilities(Collections.singletonList(STEAM_IMPORT_ITEMS), 1);
        assertSame(Hatch.COMBINED, tracker.selectHatch(Hatch.values(), hatch -> hatch.abilities));
        AbilityGroupLimit effective = tracker.getEffectiveGroupLimits().get(0);
        assertEquals(1, effective.getMax());
        assertFalse(effective.matchesAny(Hatch.COMBINED.abilities));
        assertTrue(effective.matchesAny(Collections.singletonList(IMPORT_ITEMS)));
        assertTrue(effective.matchesAny(Arrays.asList(IMPORT_FLUIDS, IMPORT_ITEMS, EXPORT_FLUIDS, EXPORT_ITEMS)));
    }

    @Test
    void overlappingPieceReleasesOneGroupSlotForAReplacementHatch() {
        AbilityGroupLimit group = new AbilityGroupLimit(IMPORT_FLUIDS, 1, 1,
                Arrays.asList(IMPORT_FLUIDS, IMPORT_ITEMS));
        AbilityPlacementTracker tracker = new AbilityPlacementTracker(Collections.emptyMap(),
                Collections.singletonList(group));
        tracker.adjustAbilities(Hatch.COMBINED.abilities, 1);
        assertEquals(Collections.singletonMap(group, 1), tracker.getGroupCounts());
        assertNull(tracker.selectHatch(Hatch.values(), hatch -> hatch.abilities));
        tracker.adjustAbilities(Hatch.COMBINED.abilities, -1);
        assertTrue(tracker.getGroupCounts().isEmpty());
        assertSame(Hatch.FLUID, tracker.selectHatch(new Hatch[] { Hatch.FLUID }, hatch -> hatch.abilities));
        tracker.adjustAbilities(Collections.singletonList(MultiblockAbility.MAINTENANCE_HATCH), 1);
        assertTrue(tracker.getGroupCounts().isEmpty());
        assertFalse(tracker.getAbilityCounts().containsKey(MultiblockAbility.MAINTENANCE_HATCH));
        tracker.recordWorldTile(new BlockPos(1, 2, 3), null);
    }
}
