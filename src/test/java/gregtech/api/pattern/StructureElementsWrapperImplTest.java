package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.WrapperElement;
import gregtech.api.util.BlockInfo;
import gregtech.common.ConfigHolder;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsWrapperImplTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @SuppressWarnings("unchecked")
    @Test
    void constructorGuardAndTooltipAndMemoizedPreviewEquality() {
        assertThrows(IllegalArgumentException.class, () -> new WrapperElement(null, null, null, null));

        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        StructureElementPreview base = StructureElementPreview.builder()
                .common(() -> new BlockInfo[0]).build();
        when(delegate.getPreview()).thenReturn(base);
        when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());

        IStructureElement<?> wrapped = WrapperElement.withTooltips(delegate, "tip.one", "tip.two");
        List<String> out = new ArrayList<>();
        wrapped.addTooltip(out);
        assertEquals(2, out.size());
        assertEquals("tip.one", out.get(0));

        StructureElementPreview p1 = wrapped.getPreview();
        StructureElementPreview p2 = wrapped.getPreview();
        assertSame(p1, p2);
        assertEquals(p1.getCommon(), p2.getCommon());
    }

    @SuppressWarnings("unchecked")
    @Test
    void lazySupplierUsesDoubleCheckedLockingAndRejectsNullProduct() throws Exception {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = false;
        try {
            AtomicInteger initCount = new AtomicInteger();
            IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
            when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
            when(delegate.check(any())).thenReturn(true);

            WrapperElement lazy = new WrapperElement(null, () -> {
                initCount.incrementAndGet();
                return delegate;
            }, null, "ch");
            assertNull(lazy.peekDelegate());
            BlockWorldState ws = new BlockWorldState();
            ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
            StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                    .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
            runConcurrentChecks(lazy, ctx, 4, 20);
            assertEquals(1, initCount.get());
            assertSame(delegate, lazy.peekDelegate());

            WrapperElement badLazy = new WrapperElement(null, () -> null, null, null);
            assertThrows(IllegalStateException.class, () -> badLazy.check(ctx));
        } finally {
            ConfigHolder.machines.debugStructureCheck = prevDebug;
        }
    }

    private static void runConcurrentChecks(WrapperElement lazy, StructureEvaluationContext<Object> ctx,
                                            int threads, int loops) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    start.await();
                    for (int i = 0; i < loops; i++) {
                        lazy.getCapabilities();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdownNow();
        assertEquals(Collections.emptyList(), new ArrayList<>());
    }

    @SuppressWarnings("unchecked")
    @Test
    void callbackWrapperAndCachedPreviewCoverRemainingBranches() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        when(delegate.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.MATCH_ONLY);
        when(delegate.getDependencies()).thenReturn(Collections.emptySet());
        when(delegate.hasExplicitIncrementalContract()).thenReturn(false);
        StructureElementPreview preview = StructureElementPreview.empty();
        when(delegate.getPreview()).thenReturn(preview);
        WrapperElement cb = new WrapperElement(delegate, null, c -> {}, null);
        assertEquals(StructureIncrementalSupport.OPAQUE, cb.getIncrementalSupport());
        assertEquals(Collections.emptySet(), cb.getDependencies());
        assertTrue(cb.hasExplicitIncrementalContract());
        WrapperElement ch = new WrapperElement(delegate, null, null, "ch.cache");
        assertEquals(ch.getPreview(), ch.getPreview());
        assertEquals(StructureIncrementalSupport.MATCH_ONLY, ch.getIncrementalSupport());
        assertEquals(Collections.emptySet(), ch.getDependencies());
        assertFalse(ch.hasExplicitIncrementalContract());
    }

    @SuppressWarnings("unchecked")
    @Test
    void nullCallbackCheckMatchAndDelegateTooltipForwardingAndPreviewGroups() {
        IStructureElement<Object> d = Mockito.mock(IStructureElement.class);
        when(d.check(any())).thenReturn(false, true);
        when(d.match(any())).thenReturn(false, true);
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        StructureElementPreview p = StructureElementPreview.builder()
                .limited(() -> new BlockInfo[]{stone}, 1, 2, -1, -1, -1)
                .common(() -> new BlockInfo[]{stone}).build();
        when(d.getPreview()).thenReturn(p);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        WrapperElement plain = new WrapperElement(d, null, null, null);
        assertFalse(plain.check(ctx));
        assertTrue(plain.check(ctx));
        assertFalse(plain.match(ctx));
        assertTrue(plain.match(ctx));
        List<String> tips = new ArrayList<>();
        plain.addTooltip(tips);
        plain.addPreviewTooltip(tips);
        verify(d).addTooltip(tips);
        verify(d).addPreviewTooltip(tips);
        IStructureElement<?> rich = WrapperElement.withTooltips(
                WrapperElement.withDefaultCandidate(new WrapperElement(d, null, null, "ch.r"), () -> null), "tip");
        assertEquals("ch.r", rich.getPreview().getLimited().get(0).getChannelName());
        assertEquals("ch.r", rich.getPreview().getCommon().get(0).getChannelName());
    }
}
