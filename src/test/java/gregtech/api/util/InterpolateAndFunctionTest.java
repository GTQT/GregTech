package gregtech.api.util;

import gregtech.api.util.function.ByteSupplier;
import gregtech.api.util.function.FloatSupplier;
import gregtech.api.util.function.impl.TimedProgressSupplier;
import gregtech.api.util.interpolate.Eases;
import gregtech.api.util.interpolate.Interpolator;
import gregtech.api.util.interpolate.RGBInterpolator;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterpolateAndFunctionTest {

    @Test
    void interpolatorRunsFullCycleHandlesNullCallbackAndTracksFinish() {
        List<Float> seen = new ArrayList<>();
        AtomicInteger callbacks = new AtomicInteger();
        Interpolator interp = new Interpolator(2f, 10f, 2, Eases.LINEAR, n -> seen.add(n.floatValue()),
                n -> callbacks.incrementAndGet());
        assertFalse(interp.isFinish());
        interp.update();
        assertTrue(seen.isEmpty());
        interp.start().update();
        assertFalse(interp.isFinish());
        assertEquals(0, callbacks.get());
        interp.update();
        assertTrue(interp.isFinish());
        assertEquals(1, callbacks.get());
        assertEquals(Arrays.asList(6f, 10f), seen);
        interp.update();
        assertEquals(2, seen.size());
        interp.reset();
        assertFalse(interp.isFinish());
        new Interpolator(0f, 1f, 1, Eases.LINEAR, null).start().update();
        assertThrows(IllegalArgumentException.class, () -> new Interpolator(0f, 1f, 0, Eases.LINEAR, null));
    }

    @Test
    void rgbInterpolatorCyclesChannelsAndGuardsNullCallbacks() {
        List<float[]> seen = new ArrayList<>();
        RGBInterpolator rgb = new RGBInterpolator(255, (r, g, b) -> seen.add(
                new float[] { r.floatValue(), g.floatValue(), b.floatValue() }), null);
        assertFalse(rgb.isActivated());
        rgb.update();
        assertTrue(seen.isEmpty());
        rgb.start();
        assertTrue(rgb.isActivated());
        rgb.update();
        rgb.update();
        rgb.update();
        assertEquals(3, seen.size());
        assertArrayEquals(new float[] { 1f, 1f, 0f }, seen.get(0), 1e-6f);
        assertArrayEquals(new float[] { 0f, 1f, 1f }, seen.get(1), 1e-6f);
        assertArrayEquals(new float[] { 1f, 0f, 1f }, seen.get(2), 1e-6f);
        rgb.stop();
        assertFalse(rgb.isActivated());
        assertThrows(IllegalArgumentException.class, () -> new RGBInterpolator(0, null, null));
        RGBInterpolator nullInterp = new RGBInterpolator(10, null, (r, g, b) -> seen.add(new float[] { 9f }));
        nullInterp.start();
        nullInterp.update();
        nullInterp.stop();
        assertEquals(4, seen.size());
    }

    @Test
    void rgbInterpolatorStepsIntermediateChannelsSmoothly() {
        List<float[]> seen = new ArrayList<>();
        RGBInterpolator rgb = new RGBInterpolator(100, (r, g, b) -> seen.add(
                new float[] { r.floatValue(), g.floatValue(), b.floatValue() }), null);
        rgb.start();
        for (int i = 0; i < 10; i++) rgb.update();
        assertArrayEquals(new float[] { 1f, 100f / 255f, 0f }, seen.get(0), 1e-6f);
        assertArrayEquals(new float[] { 1f, 1f, 0f }, seen.get(2), 1e-6f);
        assertArrayEquals(new float[] { 155f / 255f, 1f, 100f / 255f }, seen.get(3), 1e-6f);
        assertArrayEquals(new float[] { 0f, 1f, 1f }, seen.get(5), 1e-6f);
        assertArrayEquals(new float[] { 100f / 255f, 155f / 255f, 1f }, seen.get(6), 1e-6f);
        assertArrayEquals(new float[] { 200f / 255f, 55f / 255f, 1f }, seen.get(7), 1e-6f);
        assertArrayEquals(new float[] { 1f, 100f / 255f, 155f / 255f }, seen.get(9), 1e-6f);
    }

    @Test
    void pairedProgressValidatesDimensionsAndSharesTheLastSample() {
        assertThrows(IllegalArgumentException.class, () -> GTUtility.createPairedSupplier(0, 16, 0.5));
        assertThrows(IllegalArgumentException.class, () -> GTUtility.createPairedSupplier(20, 0, 0.5));

        Pair<DoubleSupplier, DoubleSupplier> pair = GTUtility.createPairedSupplier(20, 16, 0.5);
        assertEquals(0.0, pair.getRight().getAsDouble());
        double first = pair.getLeft().getAsDouble();
        double second = pair.getRight().getAsDouble();
        assertTrue(first >= 0.0 && first <= 1.0);
        assertTrue(second >= 0.0 && second < 1.0);
        assertTrue(first == 1.0 || second == 0.0);
        assertEquals(second, pair.getRight().getAsDouble());
    }

    @Test
    void timedProgressSupplierAndFunctionalHelpersWork() {
        assertThrows(IllegalArgumentException.class, () -> new TimedProgressSupplier(0, 10, false));
        assertThrows(IllegalArgumentException.class, () -> new TimedProgressSupplier(10, 0, false));
        assertThrows(IllegalArgumentException.class, () -> TimedProgressSupplier.computeProgress(0, 0, false));
        assertEquals(0.25, TimedProgressSupplier.computeProgress(250, 1000, false), 1e-9);
        assertEquals(0.75, TimedProgressSupplier.computeProgress(250, 1000, true), 1e-9);
        assertEquals(0.75, TimedProgressSupplier.computeProgress(-250, 1000, false), 1e-9);
        TimedProgressSupplier live = new TimedProgressSupplier(20, 100, false);
        double v = live.getAsDouble();
        assertTrue(v >= 0.0 && v < 1.0);
        live.resetCountdown();
        ByteSupplier bs = () -> (byte) 7;
        FloatSupplier fs = () -> 2.5f;
        assertEquals(Byte.valueOf((byte) 7), bs.get());
        assertEquals(Float.valueOf(2.5f), fs.get());
        List<String> out = new ArrayList<>();
        Consumer<String> merged = GTLambdaUtils.mergeConsumers(s -> out.add("a:" + s), s -> out.add("b:" + s));
        merged.accept("x");
        GTLambdaUtils.<String>mergeConsumers(null, out::add).accept("y");
        assertEquals(Arrays.asList("a:x", "b:x", "y"), out);
        ValidationResult<String> vr = ValidationResult.newResult(EnumValidationResult.VALID, "ok");
        assertEquals(EnumValidationResult.VALID, vr.getType());
        assertEquals("ok", vr.getResult());
        assertNull(ValidationResult.newResult(EnumValidationResult.SKIP, null).getResult());
        assertEquals(3, EnumValidationResult.values().length);
    }

    @Property
    void easesStayMonotonicBetweenZeroAndOne(@ForAll Eases ease,
                                             @ForAll @FloatRange(min = 0f, max = 1f) float t) {
        assertEquals(0.125f, Eases.QUAD_IN_OUT.getInterpolation(0.25f), 1e-6f);
        assertEquals(0.5f, Eases.QUAD_IN_OUT.getInterpolation(0.5f), 1e-6f);
        assertEquals(0.875f, Eases.QUAD_IN_OUT.getInterpolation(0.75f), 1e-6f);
        assertEquals(0.75f, Eases.QUAD_OUT.getInterpolation(0.5f), 1e-6f);
        assertEquals(0f, ease.getInterpolation(0f), 1e-6f);
        assertEquals(1f, ease.getInterpolation(1f), 1e-6f);
        float v = ease.getInterpolation(t);
        assertTrue(v >= -1e-6f && v <= 1f + 1e-6f);
        assertTrue(ease.getInterpolation(Math.min(1f, t + 0.01f)) >= v - 1e-5f);
    }
}
