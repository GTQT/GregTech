package gregtech.common.command.wireless;

import net.minecraft.util.text.TextFormatting;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Locale;

/**
 * Pure Java 8 formatting and argument validation helper for wireless energy & computation commands.
 */
public final class WirelessCommandHelper {

    public static final long SCIENTIFIC_THRESHOLD = 1_000_000_000L;

    private WirelessCommandHelper() {}

    @NotNull
    public static String formatBigInteger(@Nullable BigInteger value) {
        if (value == null) {
            return "0";
        }
        if (value.abs().compareTo(BigInteger.valueOf(SCIENTIFIC_THRESHOLD)) >= 0) {
            return String.format(Locale.ROOT, "%.3E", new BigDecimal(value));
        }
        return value.toString();
    }

    public static boolean isValidArgCount(int actual, int min, int max) {
        return actual >= min && actual <= max;
    }

    @NotNull
    public static String formatComputeChannelLine(int channelId, @NotNull String networkName, int nodeCount,
                                                  int maxCWUt, int allocatedCWUt, int allocatedPerSecond) {
        return TextFormatting.WHITE + "Channel " + TextFormatting.AQUA + channelId + " (" + networkName + ")"
                + TextFormatting.WHITE + " | Nodes: " + TextFormatting.GREEN + nodeCount
                + TextFormatting.WHITE + " | Capacity: " + TextFormatting.GREEN + maxCWUt + " CWU/t"
                + TextFormatting.WHITE + " | Allocated: " + TextFormatting.GREEN + allocatedCWUt + " CWU/t"
                + TextFormatting.WHITE + " | Rate: " + TextFormatting.GREEN + allocatedPerSecond + " CWU/s";
    }
}
