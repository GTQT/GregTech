package gregtech.api.pattern;

import gregtech.api.util.BlockInfo;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Detached dirty-piece precheck contract.
 *
 * <p>The plan contains only immutable block-state expectations copied from a
 * committed graph. Snapshot capture happens on the server thread. The returned
 * snapshot contains no {@link World}, controller, or tile-entity references and
 * is therefore safe to compare on a worker thread.
 */
public final class StructureDirtyPrecheck {

    private final long graphGeneration;
    @NotNull
    private final Set<String> dirtyRoots;
    @NotNull
    private final Map<Long, IBlockState> expectedStates;
    @Nullable
    private final BlockPos minCorner;
    @Nullable
    private final BlockPos maxCorner;

    @Nullable
    public static StructureDirtyPrecheck create(
            @NotNull CommittedStructureGraph graph,
            @NotNull Set<String> dirtyRoots) {
        Map<Long, IBlockState> expectedStates = new LinkedHashMap<>();
        PieceRuntimes.Publication runtimePublication = graph.getRuntimePublication();

        for (String root : dirtyRoots) {
            PieceEvaluationResult result = graph.getResultTable().get(root);
            if (result == null || !result.isActive()) {
                return null;
            }

            PieceRuntime.Publication piecePublication =
                    runtimePublication.get(result.getPiece());
            if (piecePublication == null) {
                return null;
            }
            Map<Long, BlockInfo> cachedBlocks = piecePublication.copyCachedBlocks();
            Map<Long, IBlockState> cachedStates = new LinkedHashMap<>();
            for (Map.Entry<Long, BlockInfo> entry : cachedBlocks.entrySet()) {
                if (entry.getValue() != null && entry.getValue().getBlockState() != null) {
                    cachedStates.put(entry.getKey(), entry.getValue().getBlockState());
                }
            }
            if (!StructureCheckOperationHelper.mergeWatchedStates(
                    expectedStates, result.getWatchedPositions(), cachedStates)) {
                return null;
            }
        }

        if (expectedStates.isEmpty()) {
            return null;
        }
        return new StructureDirtyPrecheck(
                graph.getGeneration(), dirtyRoots, expectedStates);
    }

    private StructureDirtyPrecheck(
            long graphGeneration,
            @NotNull Set<String> dirtyRoots,
            @NotNull Map<Long, IBlockState> expectedStates) {
        this.graphGeneration = graphGeneration;
        this.dirtyRoots = Collections.unmodifiableSet(
                new LinkedHashSet<>(dirtyRoots));
        this.expectedStates = StructureCheckOperationHelper.copyOrdered(expectedStates);

        BlockPos[] bounds = StructureCheckOperationHelper.computePackedBounds(expectedStates.keySet());
        this.minCorner = bounds == null ? null : bounds[0];
        this.maxCorner = bounds == null ? null : bounds[1];
    }

    public long getGraphGeneration() {
        return graphGeneration;
    }

    @NotNull
    public Set<String> getDirtyRoots() {
        return dirtyRoots;
    }

    public int getPositionCount() {
        return expectedStates.size();
    }

    @Nullable
    public BlockPos getMinCorner() {
        return minCorner;
    }

    @Nullable
    public BlockPos getMaxCorner() {
        return maxCorner;
    }

    /**
     * Capture the exact expected positions from the live world.
     *
     * @return a detached snapshot, or null when any required position is not loaded
     */
    @Nullable
    public Snapshot capture(@NotNull World world) {
        Map<Long, IBlockState> states = new LinkedHashMap<>();
        for (long posLong : expectedStates.keySet()) {
            BlockPos pos = BlockPos.fromLong(posLong);
            if (!world.isBlockLoaded(pos, false)) {
                return null;
            }
            states.put(posLong, world.getBlockState(pos));
        }
        return new Snapshot(states);
    }

    @NotNull
    public Result evaluate(@NotNull Snapshot snapshot) {
        boolean matched = StructureCheckOperationHelper.matchesBaseline(expectedStates, snapshot.states);
        return new Result(graphGeneration, dirtyRoots, expectedStates.size(), matched);
    }

    /**
     * Immutable worker-thread input. It intentionally stores block states only.
     */
    public static final class Snapshot {

        @NotNull
        private final Map<Long, IBlockState> states;

        private Snapshot(@NotNull Map<Long, IBlockState> states) {
            this.states = Collections.unmodifiableMap(new LinkedHashMap<>(states));
        }
    }

    /**
     * Immutable precheck signal consumed by the main-thread live confirmation.
     */
    public static final class Result {

        private final long graphGeneration;
        @NotNull
        private final Set<String> dirtyRoots;
        private final int comparedPositions;
        private final boolean matchedBaseline;

        private Result(long graphGeneration,
                       @NotNull Set<String> dirtyRoots,
                       int comparedPositions,
                       boolean matchedBaseline) {
            this.graphGeneration = graphGeneration;
            this.dirtyRoots = Collections.unmodifiableSet(
                    new LinkedHashSet<>(dirtyRoots));
            this.comparedPositions = comparedPositions;
            this.matchedBaseline = matchedBaseline;
        }

        public long getGraphGeneration() {
            return graphGeneration;
        }

        @NotNull
        public Set<String> getDirtyRoots() {
            return dirtyRoots;
        }

        public int getComparedPositions() {
            return comparedPositions;
        }

        public boolean matchedBaseline() {
            return matchedBaseline;
        }
    }
}
