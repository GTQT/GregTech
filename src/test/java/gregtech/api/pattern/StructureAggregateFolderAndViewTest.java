package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.casing.StructureChannelValues;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureAggregateFolderAndViewTest {

    private static MultiPiecePattern singlePattern() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        StructurePiece p = new StructurePiece("core", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        return new MultiPiecePattern(Collections.singletonList(p));
    }

    @Test
    void folderEnforcesPieceScopeAndSchemaChecksOnGet() {
        MultiPiecePattern pattern = singlePattern();
        StructurePiece piece = pattern.getPrimaryPiece();
        StructureContributionKey<Integer, Integer> sumKey = StructureContributionKey.sum("test:score");
        StructureContributionKey<Integer, Integer> maxKey = StructureContributionKey.max("test:score");
        StructureContribution.Builder cb = StructureContribution.builder();
        cb.declare("local", new StructureContribution.Requirement(
                null, 2, 3, StructureContribution.RequirementScope.PIECE, null, null));
        cb.increment("local");
        cb.emit(sumKey, 7);
        StructureResultTable failTable = StructureResultTable.builder(pattern)
                .add(PieceEvaluationResult.activeMatched(piece, BlockPos.ORIGIN, new int[]{1},
                        new LongOpenHashSet(), new LongOpenHashSet(), cb.build())).build();
        assertFalse(StructureAggregateFolder.fold(pattern, failTable).isMatched());
        StructureContribution.Builder ok = StructureContribution.builder();
        ok.declare("local", new StructureContribution.Requirement(
                null, 1, 3, StructureContribution.RequirementScope.PIECE, null, null));
        ok.increment("local");
        ok.emit(sumKey, 7);
        StructureResultTable okTable = StructureResultTable.builder(pattern)
                .add(PieceEvaluationResult.activeMatched(piece, BlockPos.ORIGIN, new int[]{1},
                        new LongOpenHashSet(), new LongOpenHashSet(), ok.build())).build();
        StructureAggregateFolder.Result folded = StructureAggregateFolder.fold(pattern, okTable);
        assertTrue(folded.isMatched());
        assertEquals(Integer.valueOf(7), folded.get(sumKey));
        assertThrows(IllegalArgumentException.class, () -> folded.get(maxKey));
    }

    @Test
    void formedViewExposesMetadataChannelAggregatesAndNullMetadataDefaults() {
        MultiPiecePattern pattern = singlePattern();
        StructurePiece piece = pattern.getPrimaryPiece();
        StructureChannel ch = GTStructureChannels.WIRE_COIL;
        String chName = ch.getName();
        StructureContributionKey<Integer, Integer> sumKey = StructureContributionKey.sum("test:v");
        StructureContributionKey<Integer, Integer> uniKey = StructureContributionKey.uniform("test:v");
        StructureContributionKey<Integer, Integer> aggKey = StructureContributionKey.uniform(
                StructureMatchCollector.channelAggregateId(chName));
        StructureContribution.Builder cb = StructureContribution.builder();
        cb.emit(sumKey, 4);
        cb.emit(StructureMatchCollector.channelValueKey(chName), 3);
        cb.emit(aggKey, 9);
        cb.addPart(Mockito.mock(IMultiblockPart.class));
        cb.addVariantActiveBlock(new BlockPos(1, 2, 3));
        StructureResultTable table = StructureResultTable.builder(pattern)
                .add(PieceEvaluationResult.activeMatched(piece, new BlockPos(4, 5, 6), new int[]{2},
                        new LongOpenHashSet(), new LongOpenHashSet(), cb.build())).build();
        StructureAggregateFolder.Result folded = StructureAggregateFolder.fold(pattern, table);
        StructureCheckResult check = StructureCheckResult.fromIncrementalDefinition(
                true, folded.copyOperationState(), folded.getMetadata(), null, null,
                Collections.emptyMap(), Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, 1),
                true, null, table, folded);
        assertRichView(FormedStructureView.fromCheckResult(check), ch, sumKey, uniKey);
    }

    private static void assertRichView(FormedStructureView view,
                                       StructureChannel ch,
                                       StructureContributionKey<Integer, Integer> sumKey,
                                       StructureContributionKey<Integer, Integer> uniKey) {
        StructurePieceKey key = StructurePieceKey.of("core");
        assertEquals(Integer.valueOf(4), view.getAggregate(sumKey));
        assertThrows(IllegalArgumentException.class, () -> view.getAggregate(uniKey));
        assertEquals(3, view.getChannelValue(ch));
        assertTrue(view.hasChannelValue(ch));
        assertEquals(3, view.getMetadataChannelValue(ch.getName()));
        assertEquals(3, view.getMetadataChannelValue(ch));
        assertEquals(2, view.getPieceRepeat("core", 0));
        assertEquals(2, view.getPieceRepeat(key, 0));
        assertArrayEquals(new int[]{2}, view.getPieceRepeats("core"));
        assertArrayEquals(new int[]{2}, view.getPieceRepeats(key));
        assertEquals(new BlockPos(4, 5, 6), view.getPieceCenter("core"));
        assertEquals(new BlockPos(4, 5, 6), view.getPieceCenter(key));
        assertEquals(1, view.getParts().size());
        assertEquals(Collections.singletonList(new BlockPos(1, 2, 3)), view.getVariantActiveBlocks());
        assertEquals(1, view.getAbilityCount(MultiblockAbility.IMPORT_ITEMS));
        assertTrue(view.hasAbility(MultiblockAbility.IMPORT_ITEMS));
        assertFalse(view.hasAbility(MultiblockAbility.EXPORT_ITEMS));
        assertEquals(Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, 1), view.getAbilityCounts());
        assertEquals(Integer.valueOf(9), view.getChannelAggregate(ch, Integer.class));
        assertNull(view.getChannelAggregate(ch, String.class));
        assertTrue(view.getAggregateValues().containsKey("test:v"));
        assertTrue(view.isFlipped());
    }

    @Test
    void formedViewHandlesNullMetadataAndNullAggregateAndLifecycleState() {
        StructureChannel ch = GTStructureChannels.WIRE_COIL;
        StructurePieceKey key = StructurePieceKey.of("core");
        StructureCheckResult emptyCheck = StructureCheckResult.fromIncrementalDefinition(
                false, null, null, null, "fail",
                Collections.emptyMap(), Collections.emptyMap(), false, null, null, null);
        FormedStructureView empty = FormedStructureView.fromCheckResult(emptyCheck);
        assertEquals(0, empty.getChannelValue(ch));
        assertFalse(empty.hasChannelValue(ch));
        assertEquals(0, empty.getMetadataChannelValue("coil"));
        assertEquals(0, empty.getMetadataChannelValue(ch));
        assertEquals(0, empty.getPieceRepeat("core", 0));
        assertEquals(0, empty.getPieceRepeat(key, 0));
        assertArrayEquals(new int[0], empty.getPieceRepeats("core"));
        assertArrayEquals(new int[0], empty.getPieceRepeats(key));
        assertNull(empty.getPieceCenter("core"));
        assertNull(empty.getPieceCenter(key));
        assertNull(empty.getAggregate(StructureContributionKey.sum("test:none")));
        assertFalse(empty.isFlipped());
    }

    @Test
    void lifecycleStateTracksUnformedAndFormedMetadataAndChannelValues() {
        StructureLifecycleState life = StructureLifecycleState.empty().withChannelValues(new StructureChannelValues());
        assertNull(life.getFormedMetadata());
        assertFalse(life.isFormed());
        assertEquals(0, life.getChannelValues().size());
        FormedStructureMetadata meta = FormedStructureMetadata.fromCheckResult(
                Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());
        StructureLifecycleState formed = StructureLifecycleState.formed(
                Collections.emptyList(), Collections.emptyMap(), meta, new StructureChannelValues(), null);
        assertTrue(formed.isFormed());
        assertSame(meta, formed.getFormedMetadata());
        assertEquals(StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false));
    }
}
