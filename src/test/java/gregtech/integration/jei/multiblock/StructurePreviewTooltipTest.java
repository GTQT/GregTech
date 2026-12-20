package gregtech.integration.jei.multiblock;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.AbilityGroupLimit;
import gregtech.api.pattern.MultiPiecePattern;
import gregtech.api.pattern.StructureElementPreviewEntry;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.StructureElementPreview.CandidateGroup;
import gregtech.api.pattern.element.impl.AbilityElement;
import gregtech.api.pattern.element.impl.CountedElement;
import gregtech.api.pattern.element.impl.HatchElement;
import gregtech.api.pattern.element.impl.MetaTileEntityElement;
import gregtech.api.pattern.element.impl.WrapperElement;
import gregtech.api.util.BlockInfo;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static gregtech.api.metatileentity.multiblock.MultiblockAbility.INPUT_ENERGY;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.INPUT_ENERGY_GROUP;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.MAINTENANCE_HATCH;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.SUBSTATION_INPUT_ENERGY;
import static gregtech.integration.jei.multiblock.StructurePreviewModel.buildPreviewTooltipKeys;
import static gregtech.integration.jei.multiblock.StructurePreviewModel.findMatchingGroup;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructurePreviewTooltipTest {

    private static final String LIMIT = "gregtech.multiblock.pattern.error.limited";
    private static final String SINGLE = "gregtech.multiblock.pattern.single";
    private static final String AIR = "gregtech.multiblock.pattern.replaceable_air";

    @ParameterizedTest
    @CsvSource({
            "2, 2, _exact 2",
            "0, 0, _exact 0",
            "1, 3, _within 1 3",
            "2, -1, .1 2",
            "0, 4, .0 4",
            "-1, 4, .0 4",
            "0, -1, ''"
    })
    void formatsOnlyMeaningfulGlobalLimits(int min, int max, String suffix) {
        var group = CandidateGroup.builder(new BlockInfo[0]).global(min, max).build();
        var preview = StructureElementPreview.builder().limited(group).build();
        var entry = StructureElementPreviewEntry.of(preview, Collections.emptyList());
        var keys = buildPreviewTooltipKeys(entry, group, null);
        if (suffix.isEmpty()) {
            assertTrue(keys.isEmpty(), keys::toString);
        } else {
            assertEquals(Collections.singletonList(LIMIT + suffix), keys);
        }
    }

    @Test
    void layerCountsFollowGlobalLimitsAndBelongToTheHoveredGroup() {
        var group = CandidateGroup.builder(new BlockInfo[0]).global(2, 6).layer(1, 3).build();
        var other = CandidateGroup.builder(new BlockInfo[0]).layer(0, 0).build();
        var preview = StructureElementPreview.builder().limited(group).limited(other).build();
        var entry = StructureElementPreviewEntry.of(preview, Collections.emptyList());

        assertEquals(Arrays.asList(LIMIT + "_within 2 6", LIMIT + ".3 1", LIMIT + ".2 3"),
                buildPreviewTooltipKeys(entry, group, null));
        assertEquals(Collections.singletonList(LIMIT + ".2 0"), buildPreviewTooltipKeys(entry, other, null));
        assertTrue(buildPreviewTooltipKeys(entry, null, null).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({ "0, 4, 1, 3, _within 1 3", "2, 3, 1, -1, _within 2 3", "0, 1, 1, 1, _exact 1" })
    void multiPieceHatchIntersectsLocalAndPatternCounts(int min, int max, int globalMin, int globalMax, String suffix) {
        var hatch = new HatchElement(INPUT_ENERGY, min, max);
        var entry = StructureElementPreviewEntry.fromElement(hatch);
        var group = entry.getPreview().getLimited().get(0);
        var pattern = new MultiPiecePattern(Collections.emptyList(),
                Collections.singletonMap(INPUT_ENERGY, new int[] { globalMin, globalMax }));

        assertEquals(Collections.singletonList(INPUT_ENERGY), group.getAbilities());
        assertEquals(Collections.singletonList(LIMIT + suffix), buildPreviewTooltipKeys(entry, group, pattern));
        assertEquals(min, group.getMinGlobalCount());
    }

    @Test
    void sharedCountsApplyOnlyToAnEqualAbilitySetRegardlessOfOrderAndDuplicates() {
        var limit = new AbilityGroupLimit(INPUT_ENERGY_GROUP, 1, 3,
                Arrays.asList(INPUT_ENERGY, SUBSTATION_INPUT_ENERGY));
        var pattern = new MultiPiecePattern(Collections.emptyList(), Collections.emptyMap(),
                Collections.singletonList(limit));
        var combined = StructureElementPreviewEntry.fromElement(
                new AbilityElement(SUBSTATION_INPUT_ENERGY, INPUT_ENERGY, INPUT_ENERGY));
        var single = StructureElementPreviewEntry.fromElement(new HatchElement(INPUT_ENERGY, 0, 4));

        assertEquals(Collections.singletonList(LIMIT + "_within 1 3"),
                buildPreviewTooltipKeys(combined, combined.getPreview().getCommon().get(0), pattern));
        assertEquals(Collections.singletonList(LIMIT + ".0 4"),
                buildPreviewTooltipKeys(single, single.getPreview().getLimited().get(0), pattern));
    }

    @Test
    void singleCountsNonAirGroupsRatherThanIndividualVariants() {
        var variants = CandidateGroup.of(new BlockInfo[] { new BlockInfo(Blocks.STONE), new BlockInfo(Blocks.DIRT) });
        var preview = StructureElementPreview.builder().limited(variants).common(new BlockInfo[0])
                .common(new BlockInfo[] { BlockInfo.EMPTY });
        var one = StructureElementPreviewEntry.of(preview.build(), Collections.emptyList());
        assertEquals(Arrays.asList(SINGLE, AIR), buildPreviewTooltipKeys(one, variants, null));

        preview.common(new BlockInfo[] { new BlockInfo(Blocks.SNOW) });
        var two = StructureElementPreviewEntry.of(preview.build(), Collections.emptyList());
        assertEquals(Collections.singletonList(AIR), buildPreviewTooltipKeys(two, null, null));
    }

    @Test
    void hoverMatchesItemAndDamageAndPrefersLimitedGroupsWithoutLoadingBlocks() {
        Supplier<BlockInfo[]> blocks = () -> {
            throw new AssertionError("Hover matching must use item candidates");
        };
        var red = new ItemStack(Items.DYE, 1, 1);
        var blue = new ItemStack(Items.DYE, 1, 4);
        var common = CandidateGroup.builder(blocks).itemCandidates(() -> Stream.of(red, blue))
                .candidateStates(() -> Stream.of(Blocks.WOOL.getDefaultState())).build();
        var limited = CandidateGroup.builder(blocks).itemCandidates(() -> Stream.of(red))
                .candidateStates(() -> Stream.of(Blocks.WOOL.getDefaultState())).global(1, 3).build();
        var preview = StructureElementPreview.builder().common(common).limited(limited).build();
        var entry = StructureElementPreviewEntry.of(preview, Collections.emptyList());

        assertSame(limited, findMatchingGroup(entry, new ItemStack(Items.DYE, 8, 1)));
        assertSame(common, findMatchingGroup(entry, blue.copy()));
        assertNull(findMatchingGroup(entry, new ItemStack(Items.DYE, 1, 2)));
        assertNull(findMatchingGroup(entry, new ItemStack(Items.COAL, 1, 1)));
        assertEquals(Collections.singletonList(LIMIT + "_within 1 3"), buildPreviewTooltipKeys(entry, limited, null));
    }

    @Test
    void wrapperHintsAppearOnceAndCountedHatchesRetainTheirAbility() {
        var hatch = new MetaTileEntityElement(MAINTENANCE_HATCH, 0, -1, 1);
        var counted = new CountedElement(hatch, 0, 1, 0, -1, 1);
        var wrapped = WrapperElement.withTooltips(counted, "hint 1", "hint 2");
        var entry = StructureElementPreviewEntry.fromElement(wrapped);
        var group = entry.getPreview().getLimited().get(0).withAdditionalTooltip(Arrays.asList("hint 2", "extra"));
        var pattern = new MultiPiecePattern(Collections.emptyList(),
                Collections.singletonMap(MAINTENANCE_HATCH, new int[] { 1, 1 }));

        assertEquals(Arrays.asList("hint 1", "hint 2"), entry.getTooltip());
        assertEquals(Collections.singletonList(MAINTENANCE_HATCH), group.getAbilities());
        assertEquals(Arrays.asList("hint 1", "hint 2", "extra", LIMIT + "_exact 1"),
                buildPreviewTooltipKeys(entry, group, pattern));
    }

    @Test
    void candidateAbilitiesAreImmutableAndSurvivePreviewDecorations() {
        var builder = CandidateGroup.builder(new BlockInfo[0]);
        MultiblockAbility<?>[] abilities = { INPUT_ENERGY };
        var group = builder.abilities(abilities).build();
        abilities[0] = MAINTENANCE_HATCH;
        var same = builder.abilities(Collections.singletonList(INPUT_ENERGY)).build();
        var decorated = group.withChannel("tier").withDefaultCandidate(() -> null)
                .withAdditionalTooltip(Collections.singletonList("hint"));
        assertEquals(Collections.singletonList(INPUT_ENERGY), decorated.getAbilities());
        assertThrows(UnsupportedOperationException.class, () -> group.getAbilities().clear());
        assertEquals(same, group);
        assertEquals(same.hashCode(), group.hashCode());
        assertNotEquals(group, builder.abilities(MAINTENANCE_HATCH).build());
    }
}
