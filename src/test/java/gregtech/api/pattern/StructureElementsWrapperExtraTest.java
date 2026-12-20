package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.IItemSource;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.WrapperElement;
import gregtech.api.util.BlockInfo;
import gregtech.common.ConfigHolder;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsWrapperExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @SuppressWarnings("unchecked")
    @Test
    void lazyDebugLoggingPrivateGuardAndCapabilitiesMatrix() {
        assertThrows(IllegalArgumentException.class, () -> WrapperElement.withTooltips(null, "t"));
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = true;
        try {
            IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
            when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
            WrapperElement lazyOk = new WrapperElement(null, () -> delegate, null, null);
            assertFalse(lazyOk.getCapabilities().contains(StructureElementCapability.SNAPSHOT_MATCH));
            WrapperElement lazyNull = new WrapperElement(null, () -> null, null, null);
            assertThrows(IllegalStateException.class, lazyNull::getCapabilities);
        } finally {
            ConfigHolder.machines.debugStructureCheck = prevDebug;
        }
        IStructureElement<Object> emptyCap = Mockito.mock(IStructureElement.class);
        when(emptyCap.getCapabilities()).thenReturn(Collections.emptySet());
        WrapperElement withCb = new WrapperElement(emptyCap, () -> null, ctx -> {}, null);
        assertSame(emptyCap, withCb.peekDelegate());
        assertTrue(withCb.getCapabilities().isEmpty());
        WrapperElement plain = new WrapperElement(emptyCap, null, null, null);
        assertSame(Collections.emptySet(), plain.getCapabilities());
    }

    @SuppressWarnings("unchecked")
    @Test
    void checkMatchCallbacksAndIncrementalContractBranches() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        Set<StructureDependency> deps = Collections.singleton(StructureDependency.piece("p"));
        when(delegate.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(delegate.getDependencies()).thenReturn(deps);
        when(delegate.hasExplicitIncrementalContract()).thenReturn(false);
        when(delegate.check(any())).thenReturn(false, true);
        when(delegate.match(any())).thenReturn(false, true);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        AtomicInteger hits = new AtomicInteger();
        WrapperElement withCb = new WrapperElement(delegate, null, c -> hits.incrementAndGet(), null);
        assertFalse(withCb.check(ctx));
        assertTrue(withCb.check(ctx));
        assertFalse(withCb.match(ctx));
        assertTrue(withCb.match(ctx));
        assertEquals(2, hits.get());
        assertEquals(StructureIncrementalSupport.OPAQUE, withCb.getIncrementalSupport());
        assertTrue(withCb.getDependencies().isEmpty());
        assertTrue(withCb.hasExplicitIncrementalContract());
        WrapperElement plain = new WrapperElement(delegate, null, null, null);
        assertEquals(StructureIncrementalSupport.MATCH_ONLY, plain.getIncrementalSupport());
        assertEquals(deps, plain.getDependencies());
        assertFalse(plain.hasExplicitIncrementalContract());
    }

    @SuppressWarnings("unchecked")
    @Test
    void previewMetadataAppliesChannelDefaultCandidateTooltipsAndRefreshes() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        StructureElementPreview p1 = StructureElementPreview.builder()
                .limited(() -> new BlockInfo[]{stone}, 1, 2, -1, -1, -1)
                .common(() -> new BlockInfo[]{stone}).build();
        StructureElementPreview p2 = StructureElementPreview.builder()
                .common(() -> new BlockInfo[]{stone}).build();
        when(delegate.getPreview()).thenReturn(p1, p1, p2);
        when(delegate.getPreview(any())).thenReturn(p1);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.PREVIEW);

        WrapperElement noMeta = new WrapperElement(delegate, null, null, null);
        assertSame(p1, noMeta.getPreview());
        Supplier<MetaTileEntity> def = () -> null;
        IStructureElement<Object> withDef = (IStructureElement<Object>) WrapperElement.withDefaultCandidate(delegate, def);
        assertSame(def, withDef.getPreview(ctx).getLimited().get(0).getDefaultCandidate());
        WrapperElement withCh = new WrapperElement(delegate, null, null, "ch.w");
        StructureElementPreview first = withCh.getPreview();
        StructureElementPreview second = withCh.getPreview();
        assertNotSame(first, second);
        assertEquals("ch.w", first.getLimited().get(0).getChannelName());
        assertEquals("ch.w", second.getCommon().get(0).getChannelName());
    }

    @SuppressWarnings("unchecked")
    @Test
    void forwardingMethodsCoverCandidatesPlacementHintsAndTooltips() {
        IStructureElement<Object> d = Mockito.mock(IStructureElement.class);
        BlockInfo[] cands = new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())};
        IStructureElement.BlocksToPlace tp = IStructureElement.BlocksToPlace.create(new ItemStack(Blocks.STONE));
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        StructureHintRenderResult h1 = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.CONTEXT);
        StructureHintRenderResult h2 = StructureHintRenderResult.rendered(StructureHintRenderResult.Source.TRIGGER);
        when(d.getCandidates()).thenReturn(cands); when(d.getCandidates(any())).thenReturn(cands);
        when(d.getBlocksToPlace(any(), eq(ItemStack.EMPTY), eq(env))).thenReturn(tp);
        when(d.placeBlock(any(), eq(player))).thenReturn(true);
        when(d.survivalPlaceBlock(any(), eq(ItemStack.EMPTY), eq(env))).thenReturn(IStructureElement.PlaceResult.ACCEPT);
        when(d.spawnHintWithResult(any())).thenReturn(h1);
        when(d.spawnHintWithResult(any(), eq(ItemStack.EMPTY))).thenReturn(h2);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.HINT);
        WrapperElement w = new WrapperElement(d, null, null, null);
        assertArrayEquals(cands, w.getCandidates()); assertArrayEquals(cands, w.getCandidates(ctx));
        assertSame(tp, w.getBlocksToPlace(ctx, ItemStack.EMPTY, env)); assertTrue(w.placeBlock(ctx, player));
        assertEquals(IStructureElement.PlaceResult.ACCEPT, w.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertSame(h1, w.spawnHintWithResult(ctx)); assertSame(h2, w.spawnHintWithResult(ctx, ItemStack.EMPTY));
        w.spawnHint(ctx);
        verify(d, Mockito.times(2)).spawnHintWithResult(any());
    }

    @SuppressWarnings("unchecked")
    @Test
    void countsTooltipsDescriptionAndCollectRequirementsForwardCleanly() {
        IStructureElement<Object> d = Mockito.mock(IStructureElement.class);
        when(d.getMinGlobalCount()).thenReturn(1);
        when(d.getMaxGlobalCount()).thenReturn(2);
        when(d.getMinLayerCount()).thenReturn(3);
        when(d.getMaxLayerCount()).thenReturn(4);
        when(d.isCenter()).thenReturn(true);
        when(d.getDescription("c")).thenReturn(Collections.singletonList("desc"));

        IStructureElement<Object> withTips = (IStructureElement<Object>) WrapperElement.withTooltips(d, "tip");
        assertEquals(1, withTips.getMinGlobalCount());
        assertEquals(2, withTips.getMaxGlobalCount());
        assertEquals(3, withTips.getMinLayerCount());
        assertEquals(4, withTips.getMaxLayerCount());
        assertTrue(withTips.isCenter());
        assertEquals(Collections.singletonList("desc"), withTips.getDescription("c"));
        withTips.addTooltip((List<String>) null);
        List<String> previewTips = new ArrayList<>();
        withTips.addPreviewTooltip(previewTips);
        assertEquals(Collections.singletonList("tip"), previewTips);
        List<String> emptyTips = new ArrayList<>();
        new WrapperElement(d, null, null, null).addTooltip(emptyTips);
        assertTrue(emptyTips.isEmpty());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>();
        withTips.collectRequirements(ctx);
        verify(d).collectRequirements(ctx);
    }
}
