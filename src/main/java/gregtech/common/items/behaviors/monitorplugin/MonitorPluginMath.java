package gregtech.common.items.behaviors.monitorplugin;

/**
 * Pure, class-initializer-free validation and geometry helpers for monitor plugins.
 */
public final class MonitorPluginMath {

    public static final int MODE_NONE = -1;

    private MonitorPluginMath() {}

    public static boolean isValidAdvancedConfig(float scale, int rY, int rX, float spin) {
        return Float.isFinite(scale) && Float.isFinite(spin) &&
                scale >= 0.3F && scale <= 2.0F &&
                rY >= 0 && rY <= 360 &&
                rX >= -90 && rX <= 90 &&
                spin >= 0.0F && spin <= 2.0F;
    }

    public static float sanitizeScale(float scale, float fallback) {
        return Float.isFinite(scale) && scale >= 0.3F && scale <= 2.0F ? scale : fallback;
    }

    public static float sanitizeSpin(float spin, float fallback) {
        return Float.isFinite(spin) && spin >= 0.0F && spin <= 2.0F ? spin : fallback;
    }

    public static int nextSpinPitch(int pitch, float spin) {
        if (!Float.isFinite(spin) || spin <= 0.0F) {
            return Math.floorMod(pitch, 360);
        }
        double next = (double) pitch + (double) spin * 4.0D;
        if (!Double.isFinite(next)) {
            return Math.floorMod(pitch, 360);
        }
        return (int) Math.floorMod((long) next, 360L);
    }

    public static int computeFakeGuiMouse(double norm, int dim, int otherDim) {
        if (dim <= 0 || otherDim <= 0 || !Double.isFinite(norm)) {
            return MODE_NONE;
        }
        double halfDim = dim / 2.0D;
        double halfOther = otherDim / 2.0D;
        double scale = 0.5D / Math.max(halfDim, halfOther);
        return (int) ((norm / scale) + (halfDim > halfOther ? 0.0D : (halfDim - halfOther)));
    }

    public static boolean isValidTextLine(int line, int length) {
        return length > 0 && line >= 0 && line < length;
    }

    public static boolean isValidPacketArrayLength(int count, int readableBytes, int minBytesPerElem) {
        return count >= 0 && readableBytes >= 0 && minBytesPerElem > 0 &&
                (long) count * (long) minBytesPerElem <= (long) readableBytes;
    }

    public static String truncateUrl(String url, int maxLen) {
        if (url == null || maxLen <= 0) {
            return "";
        }
        if (url.length() <= maxLen) {
            return url;
        }
        if (maxLen <= 3) {
            return url.substring(0, maxLen);
        }
        return url.substring(0, maxLen - 3) + "...";
    }
}
