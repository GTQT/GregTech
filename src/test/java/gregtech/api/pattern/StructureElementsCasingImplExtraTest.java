package gregtech.api.pattern;

import gregtech.api.block.VariantActiveBlock;
import gregtech.api.pattern.casing.CasingDefinition;
import gregtech.api.pattern.casing.ICasingGroup;
import gregtech.api.pattern.element.impl.CasingElement;
import gregtech.api.pattern.element.impl.TieredCasingElement;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureElementsCasingImplExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void casingElementCheckActiveBlockPlaceNullWorldAndRequirements() {
        IBlockState activeState = Mockito.mock(IBlockState.class);
        when(activeState.getBlock()).thenReturn(Mockito.mock(VariantActiveBlock.class));
        CasingElement activeElem = new CasingElement(CasingDefinition.simple(activeState, "k.active"), 2);
        StructureMatchSession session = new StructureMatchSession();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        when(snap.getBlockState(BlockPos.ORIGIN)).thenReturn(Blocks.STONE.getDefaultState());
        when(snap.getBlockState(new BlockPos(1, 0, 0))).thenReturn(activeState);

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(snap, BlockPos.ORIGIN, session);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, session, ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertFalse(activeElem.check(ctx));
        activeElem.collectRequirements(ctx);
        CountLimitError minErr = (CountLimitError) ctx.getCollector().validate().error;
        assertEquals(CountLimitError.Kind.MIN_GLOBAL, minErr.getKind());
        assertEquals(2, minErr.getLimit());

        ws.updateFromBlockAccess(snap, new BlockPos(1, 0, 0), session);
        assertTrue(activeElem.check(ctx));
        assertEquals(1, session.getOperationState().getVariantActiveBlocks().size());
        assertEquals(activeState, activeElem.getCandidates()[0].getBlockState());

        ws.update(null, BlockPos.ORIGIN, null);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        assertFalse(activeElem.placeBlock(ctx, player));
    }

    @Test
    void tieredCasingElementCheckActiveSimpleNonMatchAndMaxGlobal() {
        IBlockState activeState = Mockito.mock(IBlockState.class);
        when(activeState.getBlock()).thenReturn(Mockito.mock(VariantActiveBlock.class));
        ICasingGroup group = CasingDefinition.tieredGroup("test:p18:extra_tc", true,
                CasingDefinition.simple(activeState, "k.active"),
                CasingDefinition.tiered(Blocks.IRON_BLOCK.getDefaultState(), "t.iron", 1));
        TieredCasingElement elem = new TieredCasingElement(group, "extra_tc_ch", 1, 1);
        assertEquals(1, elem.getMinGlobalCount()); assertEquals(1, elem.getMaxGlobalCount());
        assertEquals(1, elem.getPreview().getLimited().size());
        StructureMatchSession session = new StructureMatchSession();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        when(snap.getBlockState(BlockPos.ORIGIN)).thenReturn(Blocks.STONE.getDefaultState());
        when(snap.getBlockState(new BlockPos(1, 0, 0))).thenReturn(activeState);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(snap, BlockPos.ORIGIN, session);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, session, ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertFalse(elem.check(ctx)); elem.collectRequirements(ctx);
        assertEquals(CountLimitError.Kind.MIN_GLOBAL, ((CountLimitError) ctx.getCollector().validate().error).getKind());
        assertEquals(CountLimitError.Kind.MAX_GLOBAL, ((CountLimitError) session.getOperationState().requirements
                .get(elem).getMaxErrorFactory().get()).getKind());
        ws.updateFromBlockAccess(snap, new BlockPos(1, 0, 0), session);
        assertTrue(elem.check(ctx));
        assertFalse(session.getOperationState().uniformChannelValues.containsKey("extra_tc_ch"));
        assertEquals(1, session.getOperationState().getVariantActiveBlocks().size());
        assertFalse(elem.check(ctx));
        assertInstanceOf(CountLimitError.class, ws.getError());
    }

    @Test
    void tieredCasingElementPlaceBlockGuardsEmptyAndFallback() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        TieredCasingElement minOnly = new TieredCasingElement(
                CasingDefinition.tieredGroup("test:p18:min_only", false, CasingDefinition.simple(stone, "k")),
                "min_only_ch", 2, -1);
        assertEquals(1, minOnly.getPreview().getLimited().size());
        TieredCasingElement empty = new TieredCasingElement(
                CasingDefinition.tieredGroup("test:p18:empty_tc", false), "empty_ch");

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);

        ws.update(null, BlockPos.ORIGIN, null);
        assertFalse(minOnly.placeBlock(ctx, player));
        ws.update(new HeadlessServerWorld(), BlockPos.ORIGIN, null);
        assertFalse(minOnly.placeBlock(ctx, player));
        ws.update(loaded, BlockPos.ORIGIN, null);
        assertFalse(empty.placeBlock(ctx, player));
        assertTrue(minOnly.placeBlock(ctx, player));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
        assertTrue(minOnly.placeBlock(ctx, player, new ItemStack(Blocks.GOLD_BLOCK)));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
    }
}
