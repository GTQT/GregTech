package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.ChainElement;
import gregtech.api.pattern.element.impl.ChoiceElement;
import gregtech.api.util.BlockInfo;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsChainChoiceExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @SuppressWarnings("unchecked")
    @Test
    void checkMatchPlaceBlockAndChoiceElementDelegateWithFallback() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        when(b.check(any())).thenReturn(true);
        when(b.match(any())).thenReturn(true);
        when(b.placeBlock(any(), eq(player))).thenReturn(true);
        when(b.placeBlock(any(), eq(player), eq(ItemStack.EMPTY))).thenReturn(true);
        ChainElement chain = new ChainElement(a, b);
        assertEquals(2, chain.getElements().length); assertFalse(chain.isCenter());
        assertTrue(chain.check(ctx)); assertTrue(chain.match(ctx));
        assertTrue(chain.placeBlock(ctx, player)); assertTrue(chain.placeBlock(ctx, player, ItemStack.EMPTY));
        assertTrue(new ChoiceElement(a, b).match(ctx));
        verify(a).collectRequirements(ctx); verify(b).collectRequirements(ctx);
        ChainElement failing = new ChainElement(a);
        assertFalse(failing.check(ctx)); assertFalse(failing.match(ctx));
        assertFalse(failing.placeBlock(ctx, player)); assertFalse(failing.placeBlock(ctx, player, ItemStack.EMPTY));
    }

    @SuppressWarnings("unchecked")
    @Test
    void candidatesAndPreviewMergeLimitedAndCommonAcrossAlternatives() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        StructureElementPreview lim = StructureElementPreview.builder()
                .limited(() -> new BlockInfo[]{stone}, 1, 2, -1, -1, -1)
                .common(() -> new BlockInfo[]{stone}).build();
        when(a.getCandidates()).thenReturn(null);
        when(b.getCandidates()).thenReturn(new BlockInfo[]{stone});
        when(a.getCandidates(any())).thenReturn(null);
        when(b.getCandidates(any())).thenReturn(new BlockInfo[]{stone});
        when(a.getPreview()).thenReturn(lim);
        when(b.getPreview()).thenReturn(StructureElementPreview.empty());
        when(a.getPreview(any())).thenReturn(lim);
        when(b.getPreview(any())).thenReturn(StructureElementPreview.empty());
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.PREVIEW);

        ChainElement chain = new ChainElement(a, b);
        assertEquals(1, chain.getCandidates().length);
        assertEquals(1, chain.getCandidates(ctx).length);
        assertEquals(1, chain.getPreview().getLimited().size());
        assertEquals(1, chain.getPreview().getCommon().size());
        assertEquals(1, chain.getPreview(ctx).getLimited().size());
        assertEquals(1, chain.getPreview(ctx).getCommon().size());
    }

    @SuppressWarnings("unchecked")
    @Test
    void hintsIncrementalSupportDependenciesAndCountsAggregateProperly() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        when(a.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.TYPED_CONTRIBUTION);
        when(b.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(a.getDependencies()).thenReturn(Collections.singleton(StructureDependency.piece("p1")));
        when(b.getDependencies()).thenReturn(Collections.singleton(StructureDependency.piece("p2")));
        when(a.hasExplicitIncrementalContract()).thenReturn(true);
        when(b.hasExplicitIncrementalContract()).thenReturn(true);
        when(a.getMinGlobalCount()).thenReturn(1);
        when(b.getMinGlobalCount()).thenReturn(3);
        when(a.getMaxGlobalCount()).thenReturn(2);
        when(b.getMaxGlobalCount()).thenReturn(5);
        when(a.getMinLayerCount()).thenReturn(1);
        when(b.getMinLayerCount()).thenReturn(2);
        when(a.getMaxLayerCount()).thenReturn(3);
        when(b.getMaxLayerCount()).thenReturn(4);
        when(b.isCenter()).thenReturn(true);
        ChainElement chain = new ChainElement(a, b);
        assertEquals(StructureIncrementalSupport.MATCH_ONLY, chain.getIncrementalSupport());
        assertEquals(2, chain.getDependencies().size());
        assertTrue(chain.hasExplicitIncrementalContract());
        assertEquals(3, chain.getMinGlobalCount());
        assertEquals(5, chain.getMaxGlobalCount());
        assertEquals(2, chain.getMinLayerCount());
        assertEquals(4, chain.getMaxLayerCount());
        assertTrue(chain.isCenter());
    }

    @SuppressWarnings("unchecked")
    @Test
    void hintOutcomesAndUnboundedCountsReturnExpectedValues() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        when(a.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.OPAQUE);
        when(a.getMaxGlobalCount()).thenReturn(-1);
        when(a.getMaxLayerCount()).thenReturn(-1);
        when(a.spawnHintWithResult(any())).thenReturn(
                StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT));
        when(b.spawnHintWithResult(any())).thenReturn(
                StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT));
        when(a.spawnHintWithResult(any(), eq(ItemStack.EMPTY))).thenReturn(
                StructureHintRenderResult.skipped(StructureHintRenderResult.Source.TRIGGER));
        when(b.spawnHintWithResult(any(), eq(ItemStack.EMPTY))).thenReturn(
                StructureHintRenderResult.failed(StructureHintRenderResult.Source.TRIGGER, "err"));
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.HINT);
        ChainElement chain = new ChainElement(a, b);
        assertEquals(StructureIncrementalSupport.OPAQUE, chain.getIncrementalSupport());
        assertEquals(-1, chain.getMaxGlobalCount());
        assertEquals(-1, chain.getMaxLayerCount());
        assertTrue(chain.spawnHintWithResult(ctx).skipped());
        assertTrue(chain.spawnHintWithResult(ctx, ItemStack.EMPTY).failed());
    }

    @SuppressWarnings("unchecked")
    @Test
    void tooltipsAndDescriptionsMergeAndDeduplicateAcrossElements() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        when(a.getDescription(null)).thenReturn(Arrays.asList("d1", "d2"));
        when(b.getDescription(null)).thenReturn(Arrays.asList("d2", "d3"));
        ChainElement chain = new ChainElement(a, b);
        assertEquals(Arrays.asList("d1", "d2", "d3"), chain.getDescription(null));
        IStructureElement<Object> none = Mockito.mock(IStructureElement.class);
        when(none.getDescription(null)).thenReturn(null);
        assertNull(new ChainElement(none).getDescription(null));
        List<String> tips = new ArrayList<>();
        chain.addTooltip(tips);
        chain.addPreviewTooltip(tips);
        verify(a).addTooltip(tips);
        verify(b).addPreviewTooltip(tips);
    }
}
