package gregtech.api.pattern;

import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IItemSource;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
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
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompiledStructureElementTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @SuppressWarnings("unchecked")
    @Test
    void compileIsIdempotentAndCapabilitiesAreResolvedLazily() {
        AtomicInteger capCalls = new AtomicInteger();
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        Set<StructureElementCapability> caps = EnumSet.of(StructureElementCapability.LIVE_MATCH);
        when(source.getCapabilities()).thenAnswer(inv -> {
            capCalls.incrementAndGet();
            return caps;
        });

        CompiledStructureElement<Object> compiled = CompiledStructureElement.compile(source);
        assertSame(compiled, CompiledStructureElement.compile(compiled));
        assertSame(compiled, compiled.compile());
        assertSame(source, compiled.getSource());
        assertEquals(0, capCalls.get());
        assertEquals(caps, compiled.getCapabilities());
        assertEquals(caps, compiled.getCapabilities());
        assertEquals(1, capCalls.get());
    }

    @SuppressWarnings("unchecked")
    @Test
    void spawnHintDelegatesThroughProbeActionToCustomOverride() {
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        when(source.getCapabilities()).thenReturn(Collections.emptySet());
        CompiledStructureElement<Object> compiled = CompiledStructureElement.compile(source);

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        PatternError initial = new PatternStringError("outer");
        ws.restoreError(initial);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.HINT);

        compiled.spawnHint(ctx);
        verify(source).spawnHint(ctx);
        assertSame(initial, ws.getError());
    }

    @SuppressWarnings("unchecked")
    @Test
    void matchDelegatesToSourceAndPreservesCompiledContract() {
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        when(source.getCapabilities()).thenReturn(StructureElementCapability.standard());
        when(source.match(any())).thenReturn(true);
        CompiledStructureElement<Object> compiled = CompiledStructureElement.compile(source);

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_WORLD);
        assertTrue(compiled.match(ctx));
        verify(source).match(ctx);
    }

    @SuppressWarnings("unchecked")
    @Test
    void checkCandidatesAndPreviewDelegateThroughContext() {
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        BlockInfo[] cands = new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())};
        StructureElementPreview preview = StructureElementPreview.of(cands);
        when(source.check(any())).thenReturn(true);
        when(source.getCandidates()).thenReturn(cands);
        when(source.getCandidates(any())).thenReturn(cands);
        when(source.getPreview()).thenReturn(preview);
        when(source.getPreview(any())).thenReturn(preview);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.PREVIEW);
        CompiledStructureElement<Object> compiled = CompiledStructureElement.compile(source);
        assertTrue(compiled.check(ctx));
        assertArrayEquals(cands, compiled.getCandidates());
        assertArrayEquals(cands, compiled.getCandidates(ctx));
        assertSame(preview, compiled.getPreview());
        assertSame(preview, compiled.getPreview(ctx));
    }

    @SuppressWarnings("unchecked")
    @Test
    void placementAndHintsDelegateThroughProbeContext() {
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        IStructureElement.BlocksToPlace toPlace = IStructureElement.BlocksToPlace.create(new ItemStack(Blocks.STONE));
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        StructureHintRenderResult ctxHint = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.CONTEXT);
        StructureHintRenderResult trigHint = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER);
        when(source.getBlocksToPlace(any(), eq(ItemStack.EMPTY), eq(env))).thenReturn(toPlace);
        when(source.placeBlock(any(), eq(player))).thenReturn(true);
        when(source.survivalPlaceBlock(any(), eq(ItemStack.EMPTY), eq(env)))
                .thenReturn(IStructureElement.PlaceResult.ACCEPT);
        when(source.spawnHintWithResult(any())).thenReturn(ctxHint);
        when(source.spawnHintWithResult(any(), eq(ItemStack.EMPTY))).thenReturn(trigHint);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.SURVIVAL_BUILD);
        CompiledStructureElement<Object> compiled = CompiledStructureElement.compile(source);
        assertSame(toPlace, compiled.getBlocksToPlace(ctx, ItemStack.EMPTY, env));
        assertTrue(compiled.placeBlock(ctx, player));
        assertEquals(IStructureElement.PlaceResult.ACCEPT, compiled.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertSame(ctxHint, compiled.spawnHintWithResult(ctx));
        assertSame(trigHint, compiled.spawnHintWithResult(ctx, ItemStack.EMPTY));
    }

    @SuppressWarnings("unchecked")
    @Test
    void countsTooltipsDescriptionAndIncrementalContractDelegate() {
        IStructureElement<Object> source = Mockito.mock(IStructureElement.class);
        Set<StructureDependency> deps = Collections.singleton(StructureDependency.piece("wing"));
        when(source.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(source.getDependencies()).thenReturn(deps);
        when(source.hasExplicitIncrementalContract()).thenReturn(true);
        when(source.getMinGlobalCount()).thenReturn(1);
        when(source.getMaxGlobalCount()).thenReturn(4);
        when(source.getMinLayerCount()).thenReturn(2);
        when(source.getMaxLayerCount()).thenReturn(3);
        when(source.isCenter()).thenReturn(true);
        when(source.getDescription("ctx")).thenReturn(Collections.singletonList("desc"));
        CompiledStructureElement<Object> c = CompiledStructureElement.compile(source);
        assertEquals(StructureIncrementalSupport.MATCH_ONLY, c.getIncrementalSupport());
        assertEquals(deps, c.getDependencies());
        assertTrue(c.hasExplicitIncrementalContract());
        assertEquals(1, c.getMinGlobalCount());
        assertEquals(4, c.getMaxGlobalCount());
        assertEquals(2, c.getMinLayerCount());
        assertEquals(3, c.getMaxLayerCount());
        assertTrue(c.isCenter());
        assertEquals(Collections.singletonList("desc"), c.getDescription("ctx"));
        List<String> tips = new ArrayList<>();
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>();
        c.addTooltip(tips); c.addPreviewTooltip(tips); c.collectRequirements(ctx);
        verify(source).addTooltip(tips); verify(source).addPreviewTooltip(tips); verify(source).collectRequirements(ctx);
    }
}
