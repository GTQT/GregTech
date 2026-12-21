package gregtech.common.pipelike.fluidpipe.tile;

import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 dirty-marking policy, chunk-reference cache, and batch coalescer for fluid pipe mutations.
 *
 * <p>Avoids repeated chunk-map lookups, neighbor/comparator updates, and client sync packets while preserving
 * exact chunk dirty semantics even across mid-tick saves.</p>
 */
public final class FluidPipeDirtyTracker<C> {

    public interface ChunkSink<C> {

        @Nullable
        C getLoadedChunk(int chunkX, int chunkZ);

        boolean isChunkValid(@NotNull C chunk, int chunkX, int chunkZ);

        void markChunkDirty(@NotNull C chunk);

        void markFallbackDirty();
    }

    @Nullable
    private C cachedChunk;
    private int cachedChunkX;
    private int cachedChunkZ;
    private int batchDepth;
    private boolean pendingDirty;

    public static boolean shouldMarkDirtyForFill(boolean doFill, int filledAmount) {
        return doFill && filledAmount > 0;
    }

    public static boolean shouldMarkDirtyForDrain(boolean doDrain, int drainedAmount) {
        return doDrain && drainedAmount > 0;
    }

    public static boolean shouldMarkDirtyForDrain(boolean doDrain, @Nullable FluidStack drained) {
        return shouldMarkDirtyForDrain(doDrain, drained == null ? 0 : drained.amount);
    }

    public static boolean hasAmountChanged(int beforeAmount, int afterAmount) {
        return Math.max(0, beforeAmount) != Math.max(0, afterAmount);
    }

    public static boolean hasFluidContentChanged(@Nullable FluidStack previous, @Nullable FluidStack next) {
        boolean prevEmpty = previous == null || previous.amount <= 0;
        boolean nextEmpty = next == null || next.amount <= 0;
        if (prevEmpty && nextEmpty) {
            return false;
        }
        if (prevEmpty || nextEmpty) {
            return true;
        }
        return previous.amount != next.amount || !previous.isFluidEqual(next);
    }

    public static boolean canMarkDirty(boolean hasWorld, boolean isRemote, boolean hasPos, boolean isInvalid) {
        return hasWorld && !isRemote && hasPos && !isInvalid;
    }

    public void beginBatch() {
        batchDepth++;
    }

    public boolean endBatch(boolean hasWorld, boolean isRemote, boolean hasPos, boolean isInvalid,
                            int posX, int posZ, boolean hasChunkProvider, @NotNull ChunkSink<C> sink) {
        if (batchDepth <= 0) {
            throw new IllegalStateException("FluidPipeDirtyTracker.endBatch called without matching beginBatch");
        }
        batchDepth--;
        if (batchDepth > 0 || !pendingDirty) {
            return false;
        }
        pendingDirty = false;
        return markDirty(hasWorld, isRemote, hasPos, isInvalid, posX, posZ, hasChunkProvider, sink);
    }

    public boolean markDirty(boolean hasWorld, boolean isRemote, boolean hasPos, boolean isInvalid,
                             int posX, int posZ, boolean hasChunkProvider, @NotNull ChunkSink<C> sink) {
        if (!canMarkDirty(hasWorld, isRemote, hasPos, isInvalid)) {
            return false;
        }
        if (batchDepth > 0) {
            pendingDirty = true;
            return false;
        }
        int chunkX = posX >> 4;
        int chunkZ = posZ >> 4;
        C chunk = cachedChunk;
        if (chunk != null && cachedChunkX == chunkX && cachedChunkZ == chunkZ &&
                sink.isChunkValid(chunk, chunkX, chunkZ)) {
            sink.markChunkDirty(chunk);
            return true;
        }
        cachedChunk = null;
        if (!hasChunkProvider) {
            sink.markFallbackDirty();
            return true;
        }
        chunk = sink.getLoadedChunk(chunkX, chunkZ);
        if (chunk != null && sink.isChunkValid(chunk, chunkX, chunkZ)) {
            cachedChunk = chunk;
            cachedChunkX = chunkX;
            cachedChunkZ = chunkZ;
            sink.markChunkDirty(chunk);
            return true;
        }
        return false;
    }

    public void clearCache() {
        cachedChunk = null;
    }

    public boolean isBatching() {
        return batchDepth > 0;
    }

    public boolean hasPendingDirty() {
        return pendingDirty;
    }
}
