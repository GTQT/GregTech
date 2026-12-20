package gregtech.api.pattern.element;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.BlockInfo;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class StructureElementPreviewEqualityTest {

    @Test
    void withAdditionalTooltipProducesEqualGroupsAndIsolatesCallerList() {
        Supplier<BlockInfo[]> cand = () -> new BlockInfo[0];
        Supplier<List<String>> baseTip = () -> Collections.singletonList("base");
        StructureElementPreview.CandidateGroup base = StructureElementPreview.CandidateGroup.builder(cand)
                .tooltip(baseTip).build();
        assertSame(base, base.withAdditionalTooltip(Collections.emptyList()));

        List<String> extra = new ArrayList<>(Arrays.asList("line1", "line2"));
        StructureElementPreview.CandidateGroup first = base.withAdditionalTooltip(extra);
        extra.add("mutated");
        StructureElementPreview.CandidateGroup second = base.withAdditionalTooltip(Arrays.asList("line1", "line2"));

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(Arrays.asList("base", "line1", "line2"), first.getTooltip());
        assertNotEquals(first, base.withAdditionalTooltip(Collections.singletonList("other")));
        assertEquals(first, first);
        assertNotEquals(first, "other");
        assertNotEquals(first, base);
        assertEquals(first, first.withChannel(first.getChannelName()));
        assertEquals("ch.a", base.withChannel("ch.a").getChannelName());
        Supplier<MetaTileEntity> def = () -> null;
        assertSame(def, base.withDefaultCandidate(def).getDefaultCandidate());
        assertEquals(Arrays.asList("only"), StructureElementPreview.CandidateGroup.builder(cand)
                .tooltip(() -> null).build().withAdditionalTooltip(Collections.singletonList("only")).getTooltip());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9})
    void mutatingAnyCandidateGroupFieldBreaksEquality(int fieldIndex) {
        Supplier<BlockInfo[]> cand = () -> new BlockInfo[0];
        Supplier<Stream<ItemStack>> items = Stream::empty;
        Supplier<MetaTileEntity> def = () -> null;
        Supplier<List<String>> tip = Collections::emptyList;
        StructureElementPreview.CandidateGroup base = StructureElementPreview.CandidateGroup.builder(cand)
                .itemCandidates(items).global(1, 2).layer(3, 4).previewCount(5)
                .channel("ch").defaultCandidate(def).tooltip(tip).build();
        StructureElementPreview.CandidateGroup copy = StructureElementPreview.CandidateGroup.builder(cand)
                .itemCandidates(items).global(1, 2).layer(3, 4).previewCount(5)
                .channel("ch").defaultCandidate(def).tooltip(tip).build();
        assertEquals(base, copy);
        assertEquals(base.hashCode(), copy.hashCode());

        StructureElementPreview.CandidateGroup mutated = mutateField(fieldIndex, cand, items, def, tip);
        assertNotEquals(base, mutated);
    }

    private static StructureElementPreview.CandidateGroup mutateField(
            int fieldIndex,
            Supplier<BlockInfo[]> cand,
            Supplier<Stream<ItemStack>> items,
            Supplier<MetaTileEntity> def,
            Supplier<List<String>> tip) {
        StructureElementPreview.CandidateGroup.Builder b = StructureElementPreview.CandidateGroup.builder(
                        fieldIndex == 0 ? () -> new BlockInfo[0] : cand)
                .itemCandidates(fieldIndex == 1 ? Stream::empty : items)
                .global(fieldIndex == 2 ? 9 : 1, fieldIndex == 3 ? 9 : 2)
                .layer(fieldIndex == 4 ? 9 : 3, fieldIndex == 5 ? 9 : 4)
                .previewCount(fieldIndex == 6 ? 9 : 5)
                .channel(fieldIndex == 7 ? "other" : "ch")
                .defaultCandidate(fieldIndex == 8 ? () -> null : def)
                .tooltip(fieldIndex == 9 ? () -> Collections.singletonList("x") : tip);
        return b.build();
    }
}
