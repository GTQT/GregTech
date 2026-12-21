package gregtech.api.block;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.HashMultiset;
import com.google.common.collect.Multiset;
import com.google.common.collect.SetMultimap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure Java 8 helper for {@link VariantActiveBlock} active-casing reference counting and model variant formatting
 * with zero static initialization.
 */
public final class VariantActiveBlockHelper {

    public static final class ActiveCasings {

        // Index by the controller's chunk, since its casings can extend into other chunks.
        final Long2ObjectOpenHashMap<SetMultimap<BlockPos, BlockPos>> byChunk = new Long2ObjectOpenHashMap<>();
        final Multiset<BlockPos> ownersPerCasing = HashMultiset.create();

        boolean set(@NotNull BlockPos controller, @NotNull BlockPos casing, boolean active) {
            long chunk = chunkKey(controller);
            SetMultimap<BlockPos, BlockPos> positions = byChunk.get(chunk);
            if (active) {
                if (positions == null) {
                    positions = HashMultimap.create();
                    byChunk.put(chunk, positions);
                }
                BlockPos key = casing.toImmutable();
                return positions.put(controller.toImmutable(), key) && ownersPerCasing.add(key, 1) == 0;
            }
            if (positions == null || !positions.remove(controller, casing)) {
                return false;
            }
            if (positions.isEmpty()) {
                byChunk.remove(chunk);
            }
            return ownersPerCasing.remove(casing, 1) == 1;
        }

        @NotNull
        List<BlockPos> removeChunk(long chunk) {
            SetMultimap<BlockPos, BlockPos> positions = byChunk.remove(chunk);
            if (positions == null) {
                return Collections.emptyList();
            }
            List<BlockPos> extinguished = new ArrayList<>();
            for (BlockPos pos : positions.values()) {
                if (ownersPerCasing.remove(pos, 1) == 1) {
                    extinguished.add(pos);
                }
            }
            return extinguished;
        }
    }

    private VariantActiveBlockHelper() {}

    public static long chunkKey(@NotNull BlockPos controller) {
        return ChunkPos.asLong(controller.getX() >> 4, controller.getZ() >> 4);
    }

    public static boolean isBlockActive(@NotNull Int2ObjectMap<ActiveCasings> activeCasings, int dimension,
                                        @NotNull BlockPos pos) {
        ActiveCasings casings = activeCasings.get(dimension);
        return casings != null && casings.ownersPerCasing.contains(pos);
    }

    public static boolean updateBlockActive(@NotNull Int2ObjectMap<ActiveCasings> activeCasings, int dimension,
                                            @NotNull BlockPos pos, boolean active, @NotNull BlockPos controller) {
        ActiveCasings casings = activeCasings.get(dimension);
        if (casings == null) {
            if (!active) {
                return false;
            }
            casings = new ActiveCasings();
            activeCasings.put(dimension, casings);
        }
        boolean changed = casings.set(controller, pos, active);
        if (casings.byChunk.isEmpty()) {
            activeCasings.remove(dimension);
        }
        return changed;
    }

    @NotNull
    public static List<BlockPos> clearControllersInChunk(@NotNull Int2ObjectMap<ActiveCasings> activeCasings,
                                                         int dimension, int chunkX, int chunkZ) {
        ActiveCasings casings = activeCasings.get(dimension);
        if (casings == null) {
            return Collections.emptyList();
        }
        List<BlockPos> changed = casings.removeChunk(ChunkPos.asLong(chunkX, chunkZ));
        if (casings.byChunk.isEmpty()) {
            activeCasings.remove(dimension);
        }
        return changed;
    }

    public static void clearActiveBlocks(@NotNull Int2ObjectMap<ActiveCasings> activeCasings, int dimension) {
        activeCasings.remove(dimension);
    }

    @NotNull
    public static String formatModelVariant(boolean active, @NotNull String variantName) {
        return "active=" + active + ",variant=" + variantName;
    }
}
