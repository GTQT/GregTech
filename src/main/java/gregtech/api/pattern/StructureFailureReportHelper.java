package gregtech.api.pattern;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure Java 8 logic helper for {@link StructureFailureReport} and {@link PatternError}.
 *
 * <p>Deliberately zero-{@code <clinit>} and zero-{@code $SwitchMap}.
 */
public final class StructureFailureReportHelper {

    private StructureFailureReportHelper() {}

    /**
     * Return {@code true} when {@code text} looks like a dot-separated translation key rather
     * than a raw diagnostic sentence (P2-16).
     */
    public static boolean isTranslationKey(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        int dotIndex = text.indexOf('.');
        if (dotIndex <= 0 || dotIndex == text.length() - 1) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= ' ' || c == '%' || c == '\'' || c == '"' || c == ':' || c == ',') {
                return false;
            }
        }
        return true;
    }

    /**
     * Map a {@link StructureFailureTrace.Kind} name to its localization key without generating
     * a synthetic {@code $SwitchMap}.
     */
    @NotNull
    public static String kindLangKey(@Nullable StructureFailureTrace.Kind kind) {
        if (kind == StructureFailureTrace.Kind.BLOCK_MISMATCH) {
            return "gregtech.multiblock.pattern.failure.kind.block_mismatch";
        }
        if (kind == StructureFailureTrace.Kind.MISSING_ABILITY) {
            return "gregtech.multiblock.pattern.failure.kind.missing_ability";
        }
        if (kind == StructureFailureTrace.Kind.COUNT_LIMIT) {
            return "gregtech.multiblock.pattern.failure.kind.count_limit";
        }
        if (kind == StructureFailureTrace.Kind.CAPABILITY_UNSUPPORTED) {
            return "gregtech.multiblock.pattern.failure.kind.capability_unsupported";
        }
        if (kind == StructureFailureTrace.Kind.ASSEMBLY_REJECTION) {
            return "gregtech.multiblock.pattern.failure.kind.assembly_rejection";
        }
        if (kind == StructureFailureTrace.Kind.COMMIT_REJECTION) {
            return "gregtech.multiblock.pattern.failure.kind.commit_rejection";
        }
        return "gregtech.multiblock.pattern.failure.kind.unknown";
    }

    /** Format a non-null {@link BlockPos} as {@code [X:x Y:y Z:z]}. */
    @NotNull
    public static String formatPos(@NotNull BlockPos pos) {
        return "[X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ() + "]";
    }

    /** Format a nullable {@link BlockPos}, returning {@code ""} when {@code null}. */
    @NotNull
    public static String formatPosString(@Nullable BlockPos pos) {
        return pos == null ? "" : formatPos(pos);
    }

    /** Format signed offset from {@code origin} to {@code target} using 64-bit deltas (P2-16). */
    @NotNull
    public static String formatOffset(@NotNull BlockPos origin, @NotNull BlockPos target) {
        long dx = (long) target.getX() - (long) origin.getX();
        long dy = (long) target.getY() - (long) origin.getY();
        long dz = (long) target.getZ() - (long) origin.getZ();
        return "X" + formatSigned(dx) + " Y" + formatSigned(dy) + " Z" + formatSigned(dz);
    }

    /** Format a signed {@code long} with an explicit leading {@code +} for non-negative values. */
    @NotNull
    public static String formatSigned(long value) {
        return value >= 0L ? "+" + value : Long.toString(value);
    }

    /** Prefer the trace's recorded error position, falling back to the pattern error position. */
    @Nullable
    public static BlockPos resolveErrorPos(@Nullable BlockPos traceErrorPos,
                                           @Nullable BlockPos patternErrorPos) {
        return traceErrorPos != null ? traceErrorPos : patternErrorPos;
    }

    /** Return {@code true} when a live {@link PatternError} position still matches the reported cell. */
    public static boolean areCandidatesMatchingPosition(@Nullable BlockPos errorPos,
                                                         @Nullable BlockPos capturedPos) {
        return errorPos == null || capturedPos == null || errorPos.equals(capturedPos);
    }

    /** Format a block registry name paired with an optional display name. */
    @NotNull
    public static String formatStackDescription(@Nullable String displayName,
                                                @Nullable String registryName) {
        String id = registryName == null || registryName.isEmpty() ? "unknown" : registryName;
        if (displayName == null || displayName.isEmpty()) {
            return id;
        }
        return displayName + " (" + id + ")";
    }

    /**
     * Return {@code true} when {@code traceActual} should be displayed even if a live block is
     * present: deferred/structure-wide {@code COUNT_LIMIT} and {@code MISSING_ABILITY} failures
     * carry essential diagnostic counts in {@code traceActual} (P1-32).
     */
    public static boolean shouldIncludeTraceDetail(boolean hasActualBlock,
                                                   @Nullable StructureFailureTrace.Kind kind,
                                                   @Nullable String traceActual) {
        if (traceActual == null || traceActual.isEmpty()) {
            return false;
        }
        if (!hasActualBlock) {
            return true;
        }
        return kind == StructureFailureTrace.Kind.COUNT_LIMIT
                || kind == StructureFailureTrace.Kind.MISSING_ABILITY;
    }

    /** Return how many trailing items exceed {@code maxListed}, clamped to {@code >= 0}. */
    public static int computeOverflowCount(int total, int maxListed) {
        if (total <= 0) {
            return 0;
        }
        int listed = Math.max(0, maxListed);
        return Math.max(0, total - listed);
    }

    /** Join non-null, non-empty representative names with {@code ", "} and trailing {@code "..."}. */
    @NotNull
    public static String formatRepresentativeList(@NotNull List<String> names) {
        StringBuilder builder = new StringBuilder();
        for (String name : names) {
            if (name != null && !name.isEmpty()) {
                builder.append(name).append(", ");
            }
        }
        builder.append("...");
        return builder.toString();
    }
}
