package gregtech.api.mui.widget;

import gregtech.api.heat.HeatTrendBuffer;
import gregtech.api.heat.IHeatTrendSource;
import gregtech.api.mui.widget.HeatTrendWidget.Trace;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatTrendPanelSyncTest {

    @Test
    void emitsZeroPacketsWhileClosedAndAtMostOneFramePerFiveTicksWhileOpen() {
        AtomicLong tick = new AtomicLong(0L);
        AtomicBoolean open = new AtomicBoolean(false);
        AtomicInteger sentFrames = new AtomicInteger(0);
        IHeatTrendSource source = stubSource(tick);
        HeatTrendWidget widget = new HeatTrendWidget();

        HeatTrendPanel.HeatTrendFrameSyncHandler handler =
                new HeatTrendPanel.HeatTrendFrameSyncHandler(source, widget, open::get) {
                    @Override
                    boolean isServerSyncActive() {
                        return open.get();
                    }

                    @Override
                    void emitFramePacket(int tempK, int reqK, int maxK, int overheatK,
                                         long alignedTick, long storedHu, long capHu, long inHu, long outHu) {
                        sentFrames.incrementAndGet();
                        widget.acceptServerFrame(alignedTick, tempK, reqK, maxK, overheatK,
                                storedHu, capHu, inHu, outHu);
                    }
                };

        for (int t = 0; t < 20; t++) {
            tick.set(t);
            handler.detectAndSendChanges(t == 0);
        }
        assertEquals(0, sentFrames.get());
        assertEquals(0, widget.getHistory().size());

        open.set(true);
        for (int t = 20; t < 35; t++) {
            tick.set(t);
            handler.detectAndSendChanges(t == 20);
        }
        assertEquals(3, sentFrames.get());
        assertEquals(3, widget.getHistory().size());

        open.set(false);
        for (int t = 35; t < 50; t++) {
            tick.set(t);
            handler.detectAndSendChanges(false);
        }
        assertEquals(3, sentFrames.get());
    }

    @Test
    void pauseFreezesAllDisplayedReadoutsAndHoverReadsHistoricalInOutAndMargin() {
        HeatTrendWidget widget = new HeatTrendWidget();
        widget.acceptServerFrame(0L, 500, 573, 673, 0, 800L, 2048L, 40L, 10L);
        assertEquals(1, widget.getHistory().size());

        widget.setPaused(true);
        widget.acceptServerFrame(5L, 620, 573, 673, 0, 1400L, 2048L, 55L, 30L);
        assertEquals(1, widget.getHistory().size());
        assertEquals(500, widget.getDisplayTemperatureK());
        assertEquals(-73, widget.getDisplaySafetyMarginK());
        assertEquals(800L, widget.getDisplayStoredHu());
        assertEquals(40L, widget.getDisplayInputHuPerTick());
        assertEquals(10L, widget.getDisplayOutputHuPerTick());
        assertEquals(30L, widget.getDisplayNetFluxHuPerTick());

        widget.setPaused(false);
        widget.acceptServerFrame(10L, 640, 573, 673, 0, 1600L, 2048L, 35L, 30L);
        assertEquals(2, widget.getHistory().size());
        assertEquals(640, widget.getDisplayTemperatureK());
        assertEquals(35L, widget.getDisplayInputHuPerTick());
        assertEquals(30L, widget.getDisplayOutputHuPerTick());
        assertEquals(5L, widget.getDisplayNetFluxHuPerTick());

        widget.setHoveredIndex(0);
        assertEquals(500, widget.getDisplayTemperatureK());
        assertEquals(-73, widget.getDisplaySafetyMarginK());
        assertEquals(40L, widget.getDisplayInputHuPerTick());
        assertEquals(10L, widget.getDisplayOutputHuPerTick());
        assertEquals(30L, widget.getDisplayNetFluxHuPerTick());
    }

    @Test
    void storesDistinctSupplyDemandAndSafetyMarginOrdinatesAndTogglesTraces() {
        HeatTrendWidget widget = new HeatTrendWidget();
        widget.acceptServerFrame(0L, 523, 573, 673, 0, 600L, 2048L, 80L, 20L);
        widget.acceptServerFrame(5L, 623, 573, 673, 0, 1200L, 2048L, 40L, 80L);
        HeatTrendBuffer buf = widget.getHistory();

        assertEquals(1.0D, buf.normalizedSupplyFlux(0), 1e-9D);
        assertEquals(0.25D, buf.normalizedDemandFlux(0), 1e-9D);
        assertEquals(0.5D, buf.normalizedSupplyFlux(1), 1e-9D);
        assertEquals(1.0D, buf.normalizedDemandFlux(1), 1e-9D);
        assertEquals(0.0D, buf.normalizedSafetyMargin(0), 1e-9D);
        assertEquals(1.0D, buf.normalizedSafetyMargin(1), 1e-9D);

        for (Trace trace : Trace.values()) {
            assertTrue(widget.isTraceVisible(trace));
            widget.toggleTrace(trace);
            assertFalse(widget.isTraceVisible(trace));
            widget.toggleTrace(trace);
            assertTrue(widget.isTraceVisible(trace));
        }
    }

    private static IHeatTrendSource stubSource(AtomicLong tick) {
        return new IHeatTrendSource() {
            @Override public long getTrendWorldTick() { return tick.get(); }
            @Override public int getTrendTemperatureK() { return 600; }
            @Override public int getTrendMaxTemperatureK() { return 673; }
            @Override public long getTrendStoredHu() { return 1200L; }
            @Override public long getTrendCapacityHu() { return 2048L; }
        };
    }
}
