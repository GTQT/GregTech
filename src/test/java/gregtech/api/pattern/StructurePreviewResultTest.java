package gregtech.api.pattern;

import gregtech.api.util.BlockInfo;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.util.RelativeDirection;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructurePreviewResultTest {

    @Test
    void unsupportedSingleAndMultiPreviewResultsConvertToBlockArray() {
        StructurePreviewResult unsupported = StructurePreviewResult.unsupported(
                StructurePreviewResult.Source.SINGLE_PIECE);
        assertFalse(unsupported.isGenerated());
        assertEquals(StructurePreviewResult.Outcome.UNSUPPORTED, unsupported.getOutcome());
        assertEquals(StructurePreviewResult.Source.SINGLE_PIECE, unsupported.getSource());
        assertNull(unsupported.getSinglePieceCells());
        assertNull(unsupported.getMultiPieceResult());
        assertEquals(BlockInfo.EMPTY, unsupported.toBlockArray()[0][0][0]);
        assertEquals(StructureOperationDiagnostics.empty(),
                unsupported.withDiagnostics(StructureOperationDiagnostics.empty()).getDiagnostics());
        PieceRuntimeState.PreviewCells cells = new PieceRuntimeState.PreviewCells(
                Collections.singletonMap(BlockPos.ORIGIN, new BlockInfo(Blocks.STONE.getDefaultState())),
                Collections.emptyMap(), BlockPos.ORIGIN, 0, 0, 0, 0, 0, 0);
        StructurePreviewResult single = StructurePreviewResult.single(cells);
        assertTrue(single.isGenerated());
        assertSame(cells, single.getSinglePieceCells());
        assertEquals(Blocks.STONE.getDefaultState(), single.toBlockArray()[0][0][0].getBlockState());
        PieceRuntimeState.PreviewCells emptyCells = new PieceRuntimeState.PreviewCells(
                Collections.emptyMap(), Collections.emptyMap(), BlockPos.ORIGIN, 0, 0, 0, 0, 0, 0);
        assertEquals(StructurePreviewResult.Outcome.EMPTY, StructurePreviewResult.single(emptyCells).getOutcome());
    }

    @Test
    void multiPreviewResultCoversGeneratedAndEmptyOutcomes() {
        PieceTemplate emptyTpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle(" ").buildPieceTemplate(new int[]{0, 0, 0, 0, 0});
        MultiPiecePattern emptyPat = new MultiPiecePattern(Collections.singletonList(
                new StructurePiece("core", emptyTpl, Vec3i.NULL_VECTOR)));
        MultiPiecePreviewAssembler.Result emptyMulti = MultiPiecePreviewAssembler.assemble(
                emptyPat, new PieceRuntimes(emptyPat), null);
        StructurePreviewResult emptyResult = StructurePreviewResult.multi(emptyMulti);
        assertFalse(emptyResult.isGenerated());
        assertEquals(StructurePreviewResult.Outcome.EMPTY, emptyResult.getOutcome());
        assertEquals(StructurePreviewResult.Source.MULTI_PIECE, emptyResult.getSource());
        assertSame(emptyMulti, emptyResult.getMultiPieceResult());
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            StructureGuardTestSupport.TestController controller =
                    StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
            StructureRuntime runtime = controller.getStructureRuntime();
            MultiPiecePreviewAssembler.Result assembled = MultiPiecePreviewAssembler.assemble(
                    runtime.getMultiPiecePattern(), runtime.getPieceRuntimes(), null, controller, 0, false,
                    StructureOrientation.of(EnumFacing.SOUTH, EnumFacing.SOUTH, EnumFacing.UP, false, false));
            StructurePreviewResult multi = StructurePreviewResult.multi(assembled);
            assertTrue(multi.isGenerated());
            assertNotNull(multi.toBlockArray());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }
}
