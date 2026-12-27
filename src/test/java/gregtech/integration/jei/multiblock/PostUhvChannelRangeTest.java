package gregtech.integration.jei.multiblock;

import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementPreview.CandidateGroup;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.PostUhvVisibility;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;
import gregtech.integration.jei.multiblock.StructurePreviewModel.ChannelRange;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.stream.IntStream;

import static gregtech.api.pattern.element.Elements.block;
import static gregtech.api.pattern.element.Elements.withChannel;
import static gregtech.integration.jei.multiblock.StructurePreviewModel.candidateChannels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class PostUhvChannelRangeTest {

    private boolean previous;
    private AutoCloseable rule;

    @BeforeEach
    void hideLateCandidates() {
        previous = ConfigHolder.client.showPostUhvContent;
        ConfigHolder.client.showPostUhvContent = false;
        rule = PostUhvVisibility.registerStackPredicate(stack -> stack.getItem() == Items.DYE && stack.getMetadata() > 6);
    }

    @AfterEach
    void restore() throws Exception {
        ConfigHolder.client.showPostUhvContent = previous;
        rule.close();
    }

    @Test
    void batteryDragAndSeedStopAtTheSixthCandidate() {
        int[] original = { 0, 11 };
        ChannelRange range = new ChannelRange(original, Collections.singletonList(
                group("battery", IntStream.rangeClosed(1, 11).toArray())));
        assertArrayEquals(new int[] { 0, 11 }, original);
        assertArrayEquals(new int[] { 1, 6 }, range.bounds);
        assertEquals(6, range.steps());
        assertEquals(6, range.valueAt(range.indexOf(11)));
        ChannelSliderDrag drag = new ChannelSliderDrag();
        drag.begin(0, 5, 100, range.steps(), 105);
        assertEquals(6, range.valueAt(drag.indexFor(0, 0)));
        drag.update(105, false, (channel, index) -> assertEquals(6, range.valueAt(index)));
    }

    @Test
    void builderAndDimensionValuesAreIndependentOfCandidateVisibility() {
        StructureDefinition<?> definition = StructureDefinition.builder(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .repeatableY("body", 1, 11, "height", "BHP")
                .where('B', withChannel("battery", block(Blocks.STONE.getDefaultState())))
                .where('H', withChannel("height", block(Blocks.GLASS.getDefaultState())))
                .where('P', withChannel("structure_piece", block(Blocks.IRON_BLOCK.getDefaultState())))
                .build();
        assertEquals(Collections.singleton("battery"), candidateChannels(false, () -> definition).keySet());
        assertTrue(candidateChannels(true, () -> definition).isEmpty());
        ConfigHolder.client.showPostUhvContent = true;
        assertTrue(candidateChannels(false, () -> definition).isEmpty());
    }

    @Test
    void sparseCandidatesKeepTheirOriginalOneBasedValues() {
        CandidateGroup glass = group("borosilicate_glass", 1, 8, 3, 9);
        ChannelRange range = new ChannelRange(new int[] { 0, 4 }, Collections.singletonList(glass));
        assertEquals(2, range.steps());
        assertEquals(0, range.valueAt(0));
        assertEquals(1, range.valueAt(1));
        assertEquals(3, range.valueAt(2));
        assertEquals(3, range.valueAt(range.indexOf(1) + 1));
        assertEquals(1, range.valueAt(range.indexOf(3) - 1));
        assertEquals(3, range.valueAt(4));
        assertEquals(2, range.indexOf(3));
    }

    @Test
    void emptySelectionKeepsAutoAndDeveloperModeRestoresCandidates() {
        CandidateGroup coils = group("heating_coil", 7, 8, 9);
        int[] original = { 0, 3 };
        ChannelRange hidden = new ChannelRange(original, Collections.singletonList(coils));
        assertEquals(0, hidden.steps());
        assertEquals(0, hidden.valueAt(2));
        assertEquals(0, hidden.indexOf(3));
        ConfigHolder.client.showPostUhvContent = true;
        ChannelRange all = new ChannelRange(original, Collections.singletonList(coils));
        assertArrayEquals(original, all.bounds);
        assertEquals(3, all.steps());
        assertEquals(3, all.valueAt(3));
    }

    private static CandidateGroup group(String name, int... metadata) {
        return CandidateGroup.builder(new BlockInfo[0]).channel(name)
                .itemCandidates(() -> IntStream.of(metadata).mapToObj(meta -> new ItemStack(Items.DYE, 1, meta)))
                .build();
    }
}
