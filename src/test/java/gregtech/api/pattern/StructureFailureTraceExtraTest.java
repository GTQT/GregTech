package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureFailureTraceExtraTest {

    @Test
    void selectionCompareCoversPieceCellFlippedAndNullableBranches() {
        StructureFailureTrace.Builder base = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .kind(StructureFailureTrace.Kind.BLOCK_MISMATCH).progressDepth(2).sequence(1L);
        StructureFailureTrace pNull = base.piece(null).cell(null).build();
        StructureFailureTrace pNull2 = base.piece(null).cell(null).sequence(2L).build();
        StructureFailureTrace pA = base.piece("a").cell(null).sequence(1L).build();
        StructureFailureTrace pB = base.piece("b").cell(null).sequence(1L).build();
        StructureFailureTrace pACellA = base.piece("a").cell("c1").sequence(1L).build();
        StructureFailureTrace pACellB = base.piece("a").cell("c2").sequence(1L).build();
        StructureFailureTrace flipped = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .kind(StructureFailureTrace.Kind.BLOCK_MISMATCH).progressDepth(2)
                .piece("a").cell("c1").sequence(1L)
                .orientation(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, true).build();

        assertTrue(StructureFailureSelection.compare(pNull, pNull2) < 0);
        assertTrue(StructureFailureSelection.compare(pA, pNull) > 0);
        assertTrue(StructureFailureSelection.compare(pNull, pA) < 0);
        assertTrue(StructureFailureSelection.compare(pA, pB) > 0);
        assertTrue(StructureFailureSelection.compare(pACellA, pACellB) > 0);
        assertTrue(StructureFailureSelection.compare(pACellA, pA) > 0);
        assertTrue(StructureFailureSelection.compare(pACellA, flipped) > 0);
        assertNull(StructureFailureSelection.select(null, null));
    }

    @Test
    void traceGettersToStringCommandFormatAndBuilderMethods() {
        StructureOrientation orient = StructureOrientation.of(
                EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.UP, true, true);
        Map<MultiblockAbility<?>, Integer> counts = new HashMap<>();
        counts.put(MultiblockAbility.IMPORT_ITEMS, 0);
        counts.put(MultiblockAbility.EXPORT_ITEMS, null);
        counts.put(null, 2);
        StructureFailureTrace trace = StructureFailureTrace.builderFor(null, new BlockPos(1, 2, 3), orient)
                .formed(true).path("chk").operation("CHECK").result("failed")
                .kind(StructureFailureTrace.Kind.COUNT_LIMIT).piece("core").cell("0,0,0")
                .expected("stone").actual("dirt").abilityCounts(counts).build();

        assertEquals("unknown", trace.getControllerId());
        assertTrue(trace.isFormed() && trace.isFlipped());
        assertEquals(EnumFacing.SOUTH, trace.getFront());
        assertEquals(EnumFacing.WEST, trace.getStructureFront());
        assertEquals(EnumFacing.UP, trace.getUp());
        assertEquals("chk", trace.getPath());
        assertEquals("CHECK", trace.getOperation());
        assertEquals("failed", trace.getResult());
        assertEquals("count-limit", trace.getKindName());
        assertEquals("stone", trace.getExpected());
        assertEquals("dirt", trace.getActual());
        assertEquals("{}", trace.getMissingAbilities());
        assertTrue(trace.getAbilityCounts().contains(MultiblockAbility.IMPORT_ITEMS + "=0"));
        assertTrue(trace.toString().contains("controller=unknown") && trace.toString().contains("kind=count-limit"));
        assertTrue(trace.describeForCommand().contains("piece=core") && trace.describeForCommand().contains("cell=0,0,0"));
    }

    @Test
    void traceErrorSnapshotsRepresentativesAndNullErrorBranches() {
        assertNull(StructureFailureTrace.describeCell(null));
        StructureFailureTrace empty = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .error(null).abilityCountsDescription("{x=1}").build();
        assertNull(empty.getExpected());
        assertNull(empty.getActual());
        assertEquals("{x=1}", empty.getAbilityCounts());
        assertTrue(empty.describeForCommand().contains("piece=unknown")
                && empty.describeForCommand().contains("cell=unknown"));
        PatternError withRep = new PatternError() {
            @Override
            public @NotNull List<ItemStack> getRepresentatives() {
                return Collections.singletonList(new ItemStack(Items.STICK));
            }
        };
        IBlockAccess access = Mockito.mock(IBlockAccess.class);
        IBlockState state = Mockito.mock(IBlockState.class);
        TileEntity tile = Mockito.mock(TileEntity.class);
        when(access.getBlockState(BlockPos.ORIGIN)).thenReturn(state);
        when(access.getTileEntity(BlockPos.ORIGIN)).thenReturn(tile);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(access, BlockPos.ORIGIN, null);
        withRep.setWorldState(ws);
        StructureFailureTrace withErr = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .error(withRep).build();
        assertEquals(new ItemStack(Items.STICK).getDisplayName(), withErr.getExpected());
        assertTrue(withErr.getActual().contains(", tile="));
        assertFalse(withErr.getExpected().isEmpty());
    }

    @Test
    void traceDescribeActualAndCellWithPartialSnapshotsAndCopyError() {
        IBlockAccess stateOnlyAccess = Mockito.mock(IBlockAccess.class);
        when(stateOnlyAccess.getBlockState(BlockPos.ORIGIN)).thenReturn(Mockito.mock(IBlockState.class));
        BlockWorldState stateOnlyWs = new BlockWorldState();
        stateOnlyWs.updateFromBlockAccess(stateOnlyAccess, BlockPos.ORIGIN, null);
        PatternError stateOnlyErr = new PatternError();
        stateOnlyErr.setWorldState(stateOnlyWs);
        StructureFailureTrace stateTrace = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .error(stateOnlyErr).build();
        assertNull(stateTrace.getExpected());
        assertFalse(stateTrace.getActual().contains(", tile="));
        assertEquals(BlockPos.ORIGIN.toString(), StructureFailureTrace.describeCell(stateOnlyErr));

        IBlockAccess tileOnlyAccess = Mockito.mock(IBlockAccess.class);
        when(tileOnlyAccess.getTileEntity(BlockPos.ORIGIN)).thenReturn(Mockito.mock(TileEntity.class));
        BlockWorldState tileOnlyWs = new BlockWorldState();
        tileOnlyWs.updateFromBlockAccess(tileOnlyAccess, BlockPos.ORIGIN, null);
        PatternError tileOnlyErr = new PatternError();
        tileOnlyErr.setWorldState(tileOnlyWs);
        StructureFailureTrace tileTrace = new StructureFailureTrace.Builder("c", BlockPos.ORIGIN)
                .error(tileOnlyErr).build();
        assertTrue(tileTrace.getActual().startsWith("null, tile="));
        StructureFailureTrace copied = new StructureFailureTrace.Builder("c2", BlockPos.ORIGIN)
                .copyError(tileTrace).build();
        assertEquals(tileTrace.getActual(), copied.getActual());
        assertNull(StructureFailureTrace.describeCell(new PatternError()));
    }
}
