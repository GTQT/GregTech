package gregtech.api.pattern;

import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.IItemSource;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.CountedElement;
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
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsCountedExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @SuppressWarnings("unchecked")
    @Test
    void unboundedCountedElementBypassesLimitsAndPreviewWrapping() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        StructureElementPreview base = StructureElementPreview.empty();
        when(delegate.getPreview()).thenReturn(base);
        when(delegate.match(any())).thenReturn(true);
        when(delegate.check(any())).thenReturn(true);

        CountedElement unbounded = new CountedElement(delegate, 0, -1, 0, -1, -1);
        assertSame(delegate, unbounded.getDelegate());
        assertSame(base, unbounded.getPreview());

        StructureMatchSession session = new StructureMatchSession();
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, session);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, session, ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertTrue(unbounded.match(ctx));
        assertTrue(unbounded.check(ctx));
        unbounded.collectRequirements(ctx);
        assertTrue(session.getOperationState().requirements.isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void checkMatchFailureAndCollectRequirementsRegisterErrorFactories() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        CountedElement counted = new CountedElement(delegate, 2, 3, 0, -1, -1);
        StructureMatchSession s1 = new StructureMatchSession();
        BlockWorldState ws1 = new BlockWorldState();
        ws1.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, s1);
        StructureEvaluationContext<Object> ctx1 = new StructureEvaluationContext<>()
                .update(null, s1, ws1, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertFalse(counted.check(ctx1));
        assertFalse(counted.match(ctx1));
        assertEquals(CountLimitError.Kind.MIN_GLOBAL, ((CountLimitError) ctx1.getCollector().validate().error).getKind());
        assertEquals(CountLimitError.Kind.MAX_GLOBAL, ((CountLimitError) s1.getOperationState().requirements
                .get(counted).getMaxErrorFactory().get()).getKind());

        StructureMatchSession s2 = new StructureMatchSession();
        BlockWorldState ws2 = new BlockWorldState();
        ws2.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, s2);
        StructureEvaluationContext<Object> ctx2 = new StructureEvaluationContext<>()
                .update(null, s2, ws2, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        counted.collectRequirements(ctx2);
        verify(delegate).collectRequirements(ctx2);
        assertEquals(CountLimitError.Kind.MIN_GLOBAL, ((CountLimitError) ctx2.getCollector().validate().error).getKind());
        assertEquals(CountLimitError.Kind.MAX_GLOBAL, ((CountLimitError) s2.getOperationState().requirements
                .get(counted).getMaxErrorFactory().get()).getKind());
    }

    @SuppressWarnings("unchecked")
    @Test
    void limitedPreviewWrapsEmptyAndLimitedGroupsAndRefreshesOnChange() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        StructureElementPreview withLimited = StructureElementPreview.builder()
                .limited(() -> new BlockInfo[]{stone}, 1, 1, -1, -1, -1)
                .common(() -> new BlockInfo[]{stone}).build();
        when(delegate.getCandidates()).thenReturn(new BlockInfo[]{stone});
        when(delegate.getPreview()).thenReturn(StructureElementPreview.empty(), withLimited);

        CountedElement layerOnly = new CountedElement(delegate, 0, -1, 1, 2, -1);
        StructureElementPreview p1 = layerOnly.getPreview();
        assertEquals(1, p1.getLimited().size());
        assertEquals(1, p1.getLimited().get(0).getMinLayerCount());
        assertEquals(2, p1.getLimited().get(0).getMaxLayerCount());
        StructureElementPreview p2 = layerOnly.getPreview();
        assertNotSame(p1, p2);
        assertEquals(2, p2.getLimited().size());

        CountedElement previewOnly = new CountedElement(delegate, 0, -1, 0, -1, 5);
        when(delegate.getPreview()).thenReturn(StructureElementPreview.empty());
        assertEquals(5, previewOnly.getPreview().getLimited().get(0).getPreviewCount());

        CountedElement globalOnly = new CountedElement(delegate, 1, 2, 0, -1, -1);
        StructureElementPreview gp = globalOnly.getPreview();
        assertEquals(1, gp.getLimited().get(0).getMinGlobalCount());
        assertEquals(2, gp.getLimited().get(0).getMaxGlobalCount());
    }

    @SuppressWarnings("unchecked")
    @Test
    void delegatesMetadataAndCandidatesAndTooltips() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        Set<StructureDependency> deps = Collections.singleton(StructureDependency.piece("p"));
        BlockInfo[] cands = new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())};
        when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(delegate.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(delegate.getDependencies()).thenReturn(deps);
        when(delegate.hasExplicitIncrementalContract()).thenReturn(true);
        when(delegate.getCandidates()).thenReturn(cands);
        when(delegate.getCandidates(any())).thenReturn(cands);
        when(delegate.isCenter()).thenReturn(true);
        when(delegate.getDescription("c")).thenReturn(Collections.singletonList("d"));
        CountedElement counted = new CountedElement(delegate, 1, 2, 0, -1, -1);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>();
        assertEquals(StructureElementCapability.snapshotSafe(), counted.getCapabilities());
        assertEquals(StructureIncrementalSupport.MATCH_ONLY, counted.getIncrementalSupport());
        assertEquals(deps, counted.getDependencies());
        assertTrue(counted.hasExplicitIncrementalContract());
        assertArrayEquals(cands, counted.getCandidates());
        assertArrayEquals(cands, counted.getCandidates(ctx));
        assertTrue(counted.isCenter());
        assertEquals(Collections.singletonList("d"), counted.getDescription("c"));
        List<String> tips = new ArrayList<>();
        counted.addTooltip(tips);
        counted.addPreviewTooltip(tips);
        verify(delegate).addTooltip(tips);
        verify(delegate).addPreviewTooltip(tips);
    }

    @SuppressWarnings("unchecked")
    @Test
    void delegatesPlacementAndHints() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        IStructureElement.BlocksToPlace toPlace = IStructureElement.BlocksToPlace.create(new ItemStack(Blocks.STONE));
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        StructureHintRenderResult h1 = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.CONTEXT);
        StructureHintRenderResult h2 = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER);
        when(delegate.getBlocksToPlace(any(), eq(ItemStack.EMPTY), eq(env))).thenReturn(toPlace);
        when(delegate.placeBlock(any(), eq(player))).thenReturn(true);
        when(delegate.placeBlock(any(), eq(player), eq(ItemStack.EMPTY))).thenReturn(true);
        when(delegate.survivalPlaceBlock(any(), eq(ItemStack.EMPTY), eq(env)))
                .thenReturn(IStructureElement.PlaceResult.ACCEPT);
        when(delegate.spawnHintWithResult(any())).thenReturn(h1);
        when(delegate.spawnHintWithResult(any(), eq(ItemStack.EMPTY))).thenReturn(h2);
        CountedElement counted = new CountedElement(delegate, 1, 2, 0, -1, -1);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>();
        assertSame(toPlace, counted.getBlocksToPlace(ctx, ItemStack.EMPTY, env));
        assertTrue(counted.placeBlock(ctx, player));
        assertTrue(counted.placeBlock(ctx, player, ItemStack.EMPTY));
        assertEquals(IStructureElement.PlaceResult.ACCEPT, counted.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertSame(h1, counted.spawnHintWithResult(ctx));
        assertSame(h2, counted.spawnHintWithResult(ctx, ItemStack.EMPTY));
    }
}
