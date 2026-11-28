package gregtech.api.mui.widget;

import com.cleanroommc.modularui.widgets.ProgressWidget;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Pure sizing and UV quantization helpers for MUI2 {@link ProgressWidget}.
 * <p>
 * Works around ModularUI 3.1.x invoking {@link ProgressWidget#onResized()} during widget
 * initialization before layout has computed {@code Area} dimensions, which otherwise latches
 * auto-sized bars ({@code imageSize = -1}) to {@code 0} and causes {@code 0.0 / 0 = NaN} in
 * non-smooth progress rendering until {@code progress >= 1.0}.
 */
public final class ProgressBarSizing {

    private ProgressBarSizing() {}

    /**
     * Resolves the texture step count along the progress bar's active axis.
     *
     * @return the positive pixel extent along the active axis, or {@code -1} if layout has not
     *         yet assigned a positive extent
     */
    public static int resolveAutoImageSize(@NotNull ProgressWidget.Direction direction, int width, int height) {
        Objects.requireNonNull(direction, "direction");
        int extent = (direction == ProgressWidget.Direction.UP || direction == ProgressWidget.Direction.DOWN)
                ? height
                : width;
        return extent > 0 ? extent : -1;
    }

    /**
     * Returns {@code configuredImageSize} when explicitly positive, otherwise falls back to the
     * widget's laid-out extent along {@code direction}.
     */
    public static int resolveEffectiveImageSize(int configuredImageSize,
                                                @NotNull ProgressWidget.Direction direction,
                                                int width,
                                                int height) {
        if (configuredImageSize > 0) {
            return configuredImageSize;
        }
        return resolveAutoImageSize(direction, width, height);
    }

    /**
     * Computes the progress UV fraction, quantizing to {@code imageSize} steps when {@code smooth}
     * is disabled and {@code imageSize > 0}. Never divides by zero or produces {@code NaN}.
     */
    public static float computeProgressUV(float uv, int imageSize, boolean smooth) {
        if (smooth || imageSize <= 0) {
            return uv;
        }
        return (float) (Math.floor(uv * imageSize) / imageSize);
    }
}
