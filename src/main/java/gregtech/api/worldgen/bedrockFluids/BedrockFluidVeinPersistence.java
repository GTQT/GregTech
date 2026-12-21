package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure, {@code <clinit>}-free persistence and vein-resolution helpers for
 * {@link BedrockFluidVeinHandler} and {@link BedrockFluidVeinSaveData}.
 */
public final class BedrockFluidVeinPersistence {

    /** Minecraft NBT tag type ID for {@code NBTTagString} ({@code Constants.NBT.TAG_STRING}). */
    public static final int NBT_TAG_STRING = 8;

    private BedrockFluidVeinPersistence() {}

    @Nullable
    public static String normalizeVeinName(@Nullable String rawName) {
        return rawName == null ? null : rawName.replace('\\', '/');
    }

    public static boolean matchesDepositName(@Nullable String savedVeinName, @Nullable String depositName) {
        if (savedVeinName == null || savedVeinName.isEmpty() || depositName == null || depositName.isEmpty()) {
            return false;
        }
        return normalizeVeinName(savedVeinName).equalsIgnoreCase(normalizeVeinName(depositName));
    }

    @Nullable
    public static BedrockFluidDepositDefinition findMatchingDefinition(
            @Nullable String savedVeinName,
            @NotNull Iterable<BedrockFluidDepositDefinition> definitions) {
        BedrockFluidDepositDefinition matched = null;
        for (BedrockFluidDepositDefinition definition : definitions) {
            if (definition != null && matchesDepositName(savedVeinName, definition.getDepositName())) {
                matched = definition;
            }
        }
        return matched;
    }

    public static int decreaseOperations(int currentOperations, int amount, boolean unresolved) {
        if (unresolved || amount <= 0) {
            return currentOperations;
        }
        if (amount > currentOperations) {
            return 0;
        }
        return currentOperations - amount;
    }

    public static int resolveSaveDataVersion(boolean hasVersionKey, int storedVersion,
                                             boolean veinListEmpty, int maxVersion) {
        if (hasVersionKey) {
            return storedVersion;
        }
        return veinListEmpty ? maxVersion : 1;
    }

    public static int resolveUnresolvedEntries(
            @NotNull Iterable<BedrockFluidVeinHandler.FluidVeinWorldEntry> entries,
            @NotNull Iterable<BedrockFluidDepositDefinition> definitions) {
        int resolved = 0;
        for (BedrockFluidVeinHandler.FluidVeinWorldEntry entry : entries) {
            if (entry != null && entry.tryResolve(definitions)) {
                resolved++;
            }
        }
        return resolved;
    }
}
