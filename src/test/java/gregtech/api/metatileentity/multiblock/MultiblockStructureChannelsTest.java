package gregtech.api.metatileentity.multiblock;

import gregtech.api.pattern.MultiPiecePattern;
import gregtech.api.pattern.OffsetMode;
import gregtech.api.pattern.PieceTemplate;
import gregtech.api.pattern.RepeatGroupPiece;
import gregtech.api.pattern.StructurePiece;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureCompiler;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockStructureChannelsTest {

    private static final RelativeDirection[] DIRS = {
            RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK
    };

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static IStructureElement<?> mockElement(StructureElementPreview preview) {
        IStructureElement<?> element = Mockito.mock(IStructureElement.class);
        Mockito.when(element.getPreview()).thenReturn(preview);
        return element;
    }

    private static PieceTemplate buildTemplate(IStructureElement<?> element, int minRep, int maxRep,
                                                 String aisleChannel) {
        IStructureElement<?>[][][] grid = new IStructureElement<?>[][][] {
                { { null, element } }
        };
        return new PieceTemplate(grid, DIRS, new int[][] { { minRep, maxRep } },
                new String[] { aisleChannel }, new int[5], Collections.emptyList());
    }

    @Test
    void collectChannelsFromTemplateIncludesPreviewGroupsAndAisleChannels() {
        StructureElementPreview preview = StructureElementPreview.builder()
                .common(StructureElementPreview.CandidateGroup.builder(new BlockInfo[] { BlockInfo.EMPTY, BlockInfo.EMPTY })
                        .channel(GTStructureChannels.WIRE_COIL.getName()).build())
                .limited(StructureElementPreview.CandidateGroup.builder(new BlockInfo[] { BlockInfo.EMPTY })
                        .channel(GTStructureChannels.HATCH_TIER.getName()).build())
                .common(StructureElementPreview.CandidateGroup.builder(new BlockInfo[] { BlockInfo.EMPTY })
                        .channel("").build())
                .common(StructureElementPreview.CandidateGroup.builder(new BlockInfo[] { BlockInfo.EMPTY })
                        .channel("unknown_unregistered_channel").build())
                .build();
        PieceTemplate tpl = buildTemplate(mockElement(preview), 1, 3, GTStructureChannels.STRUCTURE_HEIGHT.getName());

        List<StructureChannel> channels = MultiblockStructureChannels.collectChannelsFromTemplate(tpl);
        assertEquals(Arrays.asList(
                GTStructureChannels.WIRE_COIL,
                GTStructureChannels.HATCH_TIER,
                GTStructureChannels.STRUCTURE_HEIGHT), channels);
        assertArrayEquals(new int[] { 1, 3 },
                MultiblockStructureChannels.getTemplateChannelRange(tpl, GTStructureChannels.STRUCTURE_HEIGHT.getName()));
        assertArrayEquals(new int[] { 0, 2 },
                MultiblockStructureChannels.getTemplateChannelRange(tpl, GTStructureChannels.WIRE_COIL.getName()));
        assertArrayEquals(new int[] { 0, 0 },
                MultiblockStructureChannels.getTemplateChannelRange(tpl, GTStructureChannels.SOLENOID.getName()));
    }

    @Test
    void collectAndRangeHandleNullAndEmptyMultiPiecePatterns() {
        assertTrue(MultiblockStructureChannels.collectChannelsFromMultiPiece(null).isEmpty());
        assertArrayEquals(new int[] { 0, 0 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(null, GTStructureChannels.WIRE_COIL));

        PieceTemplate plain = buildTemplate(mockElement(StructureElementPreview.empty()), 1, 1, "");
        MultiPiecePattern single = new MultiPiecePattern(
                Collections.singletonList(new StructurePiece("base", plain, Vec3i.NULL_VECTOR)));
        assertTrue(MultiblockStructureChannels.collectChannelsFromMultiPiece(single).isEmpty());
        assertArrayEquals(new int[] { 0, 0 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(single, GTStructureChannels.WIRE_COIL));
    }

    private static MultiPiecePattern buildMixedPattern() {
        StructureElementPreview preview = StructureElementPreview.builder()
                .common(StructureElementPreview.CandidateGroup.builder(
                        new BlockInfo[] { BlockInfo.EMPTY, BlockInfo.EMPTY, BlockInfo.EMPTY })
                        .channel(GTStructureChannels.WIRE_COIL.getName()).build())
                .build();
        PieceTemplate repeatTpl = buildTemplate(mockElement(preview), 2, 4,
                GTStructureChannels.STRUCTURE_HEIGHT.getName());
        RepeatGroupPiece repeat = new RepeatGroupPiece(
                "rep", repeatTpl, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, null,
                new int[] { 2 }, new int[][] { { 2, 6 } }, new int[] { 1 },
                new String[] { GTStructureChannels.STRUCTURE_LENGTH.getName() },
                new int[] { 0, 0, 0 }, StructureCompiler.SearchStrategy.SLIDING_1D);
        PieceTemplate plain = buildTemplate(mockElement(StructureElementPreview.empty()), 1, 1, null);
        StructurePiece extra = new StructurePiece("extra", plain, Vec3i.NULL_VECTOR);
        return new MultiPiecePattern(Arrays.asList(repeat, extra));
    }

    @Test
    void multiPiecePatternCollectsAllChannelKindsInOrder() {
        MultiPiecePattern pattern = buildMixedPattern();
        List<StructureChannel> channels = MultiblockStructureChannels.collectChannelsFromMultiPiece(pattern);
        assertEquals(Arrays.asList(
                GTStructureChannels.STRUCTURE_LENGTH,
                GTStructureChannels.WIRE_COIL,
                GTStructureChannels.STRUCTURE_HEIGHT,
                GTStructureChannels.STRUCTURE_PIECE), channels);
    }

    @Test
    void multiPiecePatternResolvesChannelRangesAcrossPieceKinds() {
        MultiPiecePattern pattern = buildMixedPattern();
        assertArrayEquals(new int[] { 0, 2 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.STRUCTURE_PIECE));
        assertArrayEquals(new int[] { 2, 6 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.STRUCTURE_LENGTH));
        assertArrayEquals(new int[] { 2, 4 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.STRUCTURE_HEIGHT));
        assertArrayEquals(new int[] { 0, 3 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.WIRE_COIL));
        assertArrayEquals(new int[] { 0, 0 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.BATTERY));
    }

    @Test
    void repeatGroupPieceWithNullOrEmptyChannelNameSkipsSafely() {
        PieceTemplate plain = buildTemplate(mockElement(StructureElementPreview.empty()), 1, 1, "");
        RepeatGroupPiece nullNames = new RepeatGroupPiece(
                "repNull", plain, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, null,
                new int[] { 2 }, new int[][] { { 1, 2 } }, new int[] { 1 },
                null, new int[] { 0, 0, 0 }, StructureCompiler.SearchStrategy.SLIDING_1D);
        RepeatGroupPiece emptyNames = new RepeatGroupPiece(
                "repEmpty", plain, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, null,
                new int[] { 2 }, new int[][] { { 1, 2 } }, new int[] { 1 },
                new String[] { "" }, new int[] { 0, 0, 0 }, StructureCompiler.SearchStrategy.SLIDING_1D);
        MultiPiecePattern pattern = new MultiPiecePattern(Arrays.asList(nullNames, emptyNames));

        assertEquals(Collections.singletonList(GTStructureChannels.STRUCTURE_PIECE),
                MultiblockStructureChannels.collectChannelsFromMultiPiece(pattern));
        assertArrayEquals(new int[] { 0, 0 },
                MultiblockStructureChannels.getChannelRangeFromMultiPiece(pattern, GTStructureChannels.STRUCTURE_LENGTH));
    }
}
