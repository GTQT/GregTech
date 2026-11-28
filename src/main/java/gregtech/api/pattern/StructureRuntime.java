package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.casing.StructureChannelValues;
import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.BlockInfo;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Per-controller structure runtime.
 *
 * <p>The runtime owns the typed operation evaluator and the mutable lifecycle
 * state published by successful structure checks. Single-template and
 * multi-piece structures differ only in the compiled pattern/runtimes supplied
 * here.
 */
public final class StructureRuntime {

    private static final long FAILURE_TRACE_LOG_INTERVAL_MS = 5000L;

    @Nullable
    private final StructureDefinition<?> definition;
    @Nullable
    private PieceTemplate template;
    @Nullable
    private final PieceRuntimeState state;
    @NotNull
    private final MultiPiecePattern multiPiecePattern;
    @NotNull
    private final PieceRuntimes pieceRuntimes;
    @NotNull
    private final StructureOperationEvaluator evaluator;

    @NotNull
    private StructureChannelValues channelValues = new StructureChannelValues();
    @Nullable
    private FormedStructureMetadata formedMetadata;
    @Nullable
    private StructureFailureTrace lastFailure;
    private long lastFailureLogTime = -1;
    @Nullable
    private String lastFailureLogSummary;
    @NotNull
    private Map<String, Integer> missingAbilities = Collections.emptyMap();
    @NotNull
    private final LinkedHashSet<String> pendingDirtyRoots = new LinkedHashSet<>();
    @NotNull
    private volatile StructureLifecycleState lifecycleState = StructureLifecycleState.empty();
    private volatile long lifecycleGeneration;
    @Nullable
    private volatile CommittedStructureGraph committedGraph;

    public StructureRuntime(@Nullable StructureDefinition<?> definition,
                            @Nullable PieceTemplate template,
                            @Nullable PieceRuntimeState state,
                            @NotNull MultiPiecePattern multiPiecePattern,
                            @NotNull PieceRuntimes pieceRuntimes) {
        this.definition = definition;
        this.template = template;
        this.state = state;
        this.multiPiecePattern = Objects.requireNonNull(multiPiecePattern, "multiPiecePattern");
        this.pieceRuntimes = Objects.requireNonNull(pieceRuntimes, "pieceRuntimes");
        this.evaluator = new StructureOperationEvaluator(
                definition, this.multiPiecePattern, this.pieceRuntimes);
    }

    @NotNull
    public static StructureRuntime fromDefinition(@NotNull StructureDefinition<?> definition) {
        // V3 §6: always go through the compiled multi-piece path. The
        // single-piece fast-path lives inside PieceRuntimes / the committer
        // (where pieceCount==1 can skip redundant work), not here. Branching
        // outside the compiled pattern to pick a separate single-template
        // runtime would bypass the V3 operation model.
        //
        // Controller-owned single-template runtimes may carry template/state
        // cache data, but that data never selects a separate evaluator.
        MultiPiecePattern multiPiecePattern = definition.getCompiledPattern();
        return new StructureRuntime(definition, null, null, multiPiecePattern,
                new PieceRuntimes(multiPiecePattern));
    }

    @Nullable
    public StructureDefinition<?> getDefinition() {
        return definition;
    }

    @Nullable
    public PieceTemplate getTemplate() {
        if (template == null && state != null) {
            template = state.getTemplate();
        }
        return template;
    }

    @Nullable
    public PieceRuntimeState getRuntimeState() {
        return state;
    }

    @NotNull
    public MultiPiecePattern getMultiPiecePattern() {
        return multiPiecePattern;
    }

    @NotNull
    public PieceRuntimes getPieceRuntimes() {
        return pieceRuntimes;
    }

    @NotNull
    public StructureCheckResult check(@NotNull StructureOperationRequest request) {
        return evaluator.check(request);
    }

    @NotNull
    public StructureSnapshotResult checkSnapshot(@NotNull StructureOperationRequest request) {
        return evaluator.checkSnapshot(request);
    }

    @NotNull
    public StructureCheckResult checkActiveGraph(@NotNull StructureOperationRequest request) {
        return evaluator.checkActiveGraph(request);
    }

    @NotNull
    public StructureCheckResult checkIncremental(@NotNull StructureOperationRequest request) {
        return checkIncremental(request, null);
    }

    @NotNull
    public StructureCheckResult checkIncremental(
            @NotNull StructureOperationRequest request,
            @Nullable StructureDirtyPrecheck.Result detachedPrecheck) {
        StructureOrientation orientation = request.requireOrientation();
        StructureIncrementalFallbackReason fallbackReason = getIncrementalFallbackReason(orientation);
        if (fallbackReason != null) {
            String detail = definition != null && definition.hasRuntimeDetector()
                    ? "runtime detector requires a live full-box validation"
                    : null;
            return fallbackFromIncremental(request, fallbackReason, detail);
        }
        Set<String> dirtyRoots = consumeDirtyRoots(request.getController());
        if (dirtyRoots.isEmpty()) {
            return fallbackFromIncremental(request, StructureIncrementalFallbackReason.NO_BASELINE);
        }
        return evaluator.checkIncremental(
                request, getCommittedGraph(), dirtyRoots, definition.getEligibilityPlan(),
                detachedPrecheck);
    }

    @NotNull
    public StructureBuildResult buildSingle(@NotNull StructureOperationRequest request) {
        return evaluator.buildSingle(request);
    }

    @NotNull
    public StructureBuildResult buildPiece(@NotNull StructureOperationRequest request) {
        return evaluator.buildPiece(request);
    }

    @NotNull
    public StructureBuildResult buildAllPieces(@NotNull StructureOperationRequest request) {
        return evaluator.buildAllPieces(request);
    }

    @NotNull
    public StructureBuildResult creativeBuildSingle(@NotNull StructureOperationRequest request) {
        return evaluator.creativeBuildSingle(request);
    }

    @NotNull
    public StructureBuildResult creativeBuildPiece(@NotNull StructureOperationRequest request) {
        return evaluator.creativeBuildPiece(request);
    }

    @NotNull
    public StructureBuildResult creativeBuildAllPieces(@NotNull StructureOperationRequest request) {
        return evaluator.creativeBuildAllPieces(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildSingle(@NotNull StructureOperationRequest request) {
        return evaluator.survivalBuildSingle(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildPiece(@NotNull StructureOperationRequest request) {
        return evaluator.survivalBuildPiece(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildAllPieces(@NotNull StructureOperationRequest request) {
        return evaluator.survivalBuildAllPieces(request);
    }

    public void spawnHintsSingle(@NotNull StructureOperationRequest request) {
        evaluator.spawnHintsSingle(request);
    }

    @NotNull
    public StructureHintResult hintSingle(@NotNull StructureOperationRequest request) {
        return evaluator.hintSingle(request);
    }

    public boolean spawnHintsAllPieces(@NotNull StructureOperationRequest request) {
        return evaluator.spawnHintsAllPieces(request);
    }

    @NotNull
    public StructureHintResult hintAllPieces(@NotNull StructureOperationRequest request) {
        return evaluator.hintAllPieces(request);
    }

    @NotNull
    public BlockInfo[][][] previewSingle(@NotNull StructureOperationRequest request) {
        return evaluator.previewSingle(request);
    }

    @NotNull
    public StructurePreviewResult previewSingleResult(@NotNull StructureOperationRequest request) {
        return evaluator.previewSingleResult(request);
    }

    @NotNull
    public MultiPiecePreviewAssembler.Result previewMultiPiece(@NotNull StructureOperationRequest request) {
        return evaluator.previewMultiPiece(request);
    }

    @NotNull
    public StructurePreviewResult previewMultiPieceResult(@NotNull StructureOperationRequest request) {
        return evaluator.previewMultiPieceResult(request);
    }

    @NotNull
    public Map<BlockPos, BlockInfo> iterateSingle(@NotNull StructureOperationRequest request) {
        return evaluator.iterateSingle(request);
    }

    @NotNull
    public StructureIterateResult iterateSingleResult(@NotNull StructureOperationRequest request) {
        return evaluator.iterateSingleResult(request);
    }

    @NotNull
    public StructureIterateResult iterateMultiPiece(@NotNull StructureOperationRequest request) {
        return evaluator.iterateMultiPiece(request);
    }

    @NotNull
    public StructureChannelValues getChannelValues() {
        return lifecycleState.getChannelValues();
    }

    public void setChannelValues(@NotNull StructureChannelValues channelValues) {
        this.channelValues = copyChannelValues(channelValues);
        this.lifecycleState = this.lifecycleState.withChannelValues(channelValues);
        this.lifecycleGeneration++;
    }

    @Nullable
    public FormedStructureMetadata getFormedMetadata() {
        return lifecycleState.getFormedMetadata();
    }

    public void setFormedMetadata(@Nullable FormedStructureMetadata formedMetadata) {
        this.formedMetadata = formedMetadata;
        this.lifecycleState = this.lifecycleState.withFormedMetadata(formedMetadata);
        this.lifecycleGeneration++;
    }

    @Nullable
    public StructureFailureTrace getLastFailure() {
        return lastFailure;
    }

    public void setLastFailure(@Nullable StructureFailureTrace lastFailure) {
        this.lastFailure = lastFailure;
    }

    public void recordLifecycleFailure(@NotNull StructureFailureTrace failure) {
        recordSelectedFailure(failure);
    }

    @NotNull
    public Map<String, Integer> getMissingAbilities() {
        return missingAbilities;
    }

    public void setMissingAbilities(@NotNull Map<String, Integer> missingAbilities) {
        this.missingAbilities = Collections.unmodifiableMap(new LinkedHashMap<>(missingAbilities));
    }

    @Nullable
    public CommittedStructureGraph getCommittedGraph() {
        return lifecycleState.getCommittedGraph();
    }

    public void publishCommittedGraph(@Nullable CommittedStructureGraph graph) {
        this.committedGraph = graph;
        this.lifecycleState = this.lifecycleState.withCommittedGraph(graph);
        this.lifecycleGeneration++;
        pendingDirtyRoots.clear();
    }

    public void clearCommittedGraph() {
        this.committedGraph = null;
        this.lifecycleState = this.lifecycleState.withCommittedGraph(null);
        this.lifecycleGeneration++;
        pendingDirtyRoots.clear();
    }

    public boolean addDirtyRoots(@NotNull Iterable<String> pieceNames) {
        boolean changed = false;
        for (String pieceName : pieceNames) {
            changed |= pendingDirtyRoots.add(pieceName);
        }
        return changed;
    }

    public boolean addDirtyRoot(@NotNull String pieceName) {
        return pendingDirtyRoots.add(pieceName);
    }

    public boolean markDirtyByPosition(long position) {
        CommittedStructureGraph graph = getCommittedGraph();
        if (graph == null) {
            return false;
        }
        return addDirtyRoots(graph.getPositionIndex().getOwners(position));
    }

    public boolean hasPendingDirtyRoots(@Nullable MultiblockControllerBase controller) {
        return !pendingDirtyRoots.isEmpty() || !rootsForChangedExternalDependencies(controller).isEmpty();
    }

    /**
     * Build a detached async precheck plan without consuming pending roots.
     *
     * <p>The plan is only a scheduling hint. The server-thread live confirm
     * consumes the current root set again before publishing any state.
     */
    @Nullable
    public StructureDirtyPrecheck createDirtyPrecheck(@Nullable MultiblockControllerBase controller) {
        CommittedStructureGraph graph = getCommittedGraph();
        if (definition == null || definition.hasRuntimeDetector()
                || graph == null || !definition.getEligibilityPlan().isEligible()) {
            return null;
        }
        Set<String> roots = snapshotDirtyRoots(controller);
        if (roots.isEmpty()) {
            return null;
        }
        return StructureDirtyPrecheck.create(graph, roots);
    }

    @NotNull
    public Set<String> rootsForChangedExternalDependencies(@Nullable MultiblockControllerBase controller) {
        CommittedStructureGraph graph = getCommittedGraph();
        if (definition == null || graph == null) {
            return Collections.emptySet();
        }
        StructureEligibilityPlan plan = definition.getEligibilityPlan();
        if (!plan.isEligible() || plan.getExternalDependencies().isEmpty()) {
            return Collections.emptySet();
        }
        StructureExternalDependencySnapshot current = plan.snapshotExternalDependencies(controller);
        return plan.rootsForExternalDependencyChanges(
                current.changedKeys(graph.getExternalDependencySnapshot()));
    }

    @Nullable
    public StructureIncrementalFallbackReason getIncrementalFallbackReason(
            @NotNull StructureOrientation orientation) {
        if (definition == null || definition.hasRuntimeDetector()) {
            return StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE;
        }
        StructureEligibilityPlan plan = definition.getEligibilityPlan();
        if (!plan.isEligible()) {
            return plan.getFallbackReason() == null
                    ? StructureIncrementalFallbackReason.DEFINITION_NOT_ELIGIBLE
                    : plan.getFallbackReason();
        }
        CommittedStructureGraph graph = getCommittedGraph();
        if (graph == null) {
            return StructureIncrementalFallbackReason.NO_BASELINE;
        }
        if (!graph.getOrientation().equals(orientation)) {
            return StructureIncrementalFallbackReason.ORIENTATION_CHANGED;
        }
        return null;
    }

    @Nullable
    public StructureIncrementalFallbackReason getIncrementalFallbackReason(
            @NotNull StructureOrientation orientation,
            @Nullable MultiblockControllerBase controller) {
        return getIncrementalFallbackReason(orientation);
    }

    /**
     * Publish state from a successful check after controller-side assembly
     * validation has completed.
     */
    public void commitSuccessfulCheck(@Nullable FormedStructureMetadata formedMetadata,
                                      @NotNull StructureChannelValues channelValues) {
        this.formedMetadata = formedMetadata;
        this.channelValues = copyChannelValues(channelValues);
        this.lifecycleState = this.lifecycleState
                .withFormedMetadata(formedMetadata)
                .withChannelValues(channelValues);
        this.lifecycleGeneration++;
        this.missingAbilities = Collections.emptyMap();
        this.lastFailure = null;
    }

    /**
     * Publish the canonical formed lifecycle snapshot. Controller fields are
     * updated by the server-thread committer in the same commit section.
     */
    public void publishLifecycleState(
            @NotNull List<IMultiblockPart> parts,
            @NotNull Map<MultiblockAbility<Object>, AbilityInstances> abilities,
            @Nullable FormedStructureMetadata formedMetadata,
            @NotNull StructureChannelValues channelValues,
            @Nullable CommittedStructureGraph graph) {
        this.formedMetadata = formedMetadata;
        this.channelValues = copyChannelValues(channelValues);
        this.committedGraph = graph;
        this.lifecycleState = StructureLifecycleState.formed(
                parts, abilities, formedMetadata, channelValues, graph);
        this.lifecycleGeneration++;
        this.missingAbilities = Collections.emptyMap();
        this.lastFailure = null;
        pendingDirtyRoots.clear();
    }

    @NotNull
    public StructureLifecycleState getLifecycleState() {
        return lifecycleState;
    }

    public long getLifecycleGeneration() {
        return lifecycleGeneration;
    }

    /**
     * Store a failed check and its missing ability summary without changing the
     * last successfully committed formed state.
     */
    public void recordCheckFailure(@NotNull StructureFailureTrace failure,
                                   @NotNull Map<MultiblockAbility<?>, Integer> missingAbilities) {
        recordFailure(failure);
        if (missingAbilities.isEmpty()) {
            this.missingAbilities = Collections.emptyMap();
            return;
        }

        Map<String, Integer> sorted = new TreeMap<>();
        for (Map.Entry<MultiblockAbility<?>, Integer> entry : missingAbilities.entrySet()) {
            if (entry.getValue() > 0) {
                sorted.put(entry.getKey().toString(), entry.getValue());
            }
        }
        this.missingAbilities = Collections.unmodifiableMap(sorted);
    }

    private void recordFailure(@NotNull StructureFailureTrace failure) {
        this.lastFailure = failure;
        logFailure(failure);
    }

    private void recordSelectedFailure(@NotNull StructureFailureTrace failure) {
        StructureFailureTrace selected = StructureFailureSelection.select(this.lastFailure, failure);
        this.lastFailure = selected;
        if (selected == failure) {
            logFailure(failure);
        }
    }

    private void logFailure(@NotNull StructureFailureTrace failure) {
        String summary = failure.describeForCommand();
        long now = System.currentTimeMillis();
        if (!summary.equals(lastFailureLogSummary)
                || lastFailureLogTime < 0
                || now - lastFailureLogTime >= FAILURE_TRACE_LOG_INTERVAL_MS) {
            StructureTrace.debugLifecycle(failure);
            lastFailureLogSummary = summary;
            lastFailureLogTime = now;
        }
    }

    /**
     * Preserve committed formed state when immutable definitions and
     * per-controller checker objects are rebuilt.
     */
    public void copyFormedStateFrom(@Nullable StructureRuntime previous) {
        if (previous == null) {
            return;
        }
        this.lifecycleState = previous.getLifecycleState().withCommittedGraph(null);
        this.formedMetadata = lifecycleState.getFormedMetadata();
        this.channelValues = lifecycleState.getChannelValues();
        this.committedGraph = null;
        this.lifecycleGeneration++;
    }

    public void clearFormedState() {
        this.channelValues = new StructureChannelValues();
        this.formedMetadata = null;
        this.committedGraph = null;
        this.lifecycleState = StructureLifecycleState.empty();
        this.lifecycleGeneration++;
        pendingDirtyRoots.clear();
    }

    public String describeShape() {
        String path = definition != null
                ? definition.hasRuntimeDetector() ? "runtime-detector" : "definition"
                : template != null ? "v3-typed-single" : "v3-typed-pattern";
        int pieces = multiPiecePattern.getPieceList().size();
        boolean singleTemplate = template != null;
        return "path=" + path + ", singleTemplate=" + singleTemplate + ", pieces=" + pieces;
    }

    @NotNull
    private static StructureChannelValues copyChannelValues(@NotNull StructureChannelValues source) {
        return source.copy();
    }

    @NotNull
    private Set<String> consumeDirtyRoots(@Nullable MultiblockControllerBase controller) {
        Set<String> externalRoots = rootsForChangedExternalDependencies(controller);
        if (pendingDirtyRoots.isEmpty()) {
            return externalRoots;
        }
        LinkedHashSet<String> roots = new LinkedHashSet<>(pendingDirtyRoots);
        pendingDirtyRoots.clear();
        roots.addAll(externalRoots);
        return Collections.unmodifiableSet(roots);
    }

    @NotNull
    private Set<String> snapshotDirtyRoots(@Nullable MultiblockControllerBase controller) {
        Set<String> externalRoots = rootsForChangedExternalDependencies(controller);
        if (pendingDirtyRoots.isEmpty()) {
            return externalRoots;
        }
        LinkedHashSet<String> roots = new LinkedHashSet<>(pendingDirtyRoots);
        roots.addAll(externalRoots);
        return Collections.unmodifiableSet(roots);
    }

    @NotNull
    private StructureCheckResult fallbackFromIncremental(
            @NotNull StructureOperationRequest request,
            @NotNull StructureIncrementalFallbackReason reason) {
        return fallbackFromIncremental(request, reason, null);
    }

    @NotNull
    private StructureCheckResult fallbackFromIncremental(
            @NotNull StructureOperationRequest request,
            @NotNull StructureIncrementalFallbackReason reason,
            @Nullable String detail) {
        String fallbackDetail = "fallback=" + reason
                + (detail == null || detail.isEmpty() ? "" : ", detail=" + detail);
        if (definition != null) {
            StructureEligibilityPlan plan = definition.getEligibilityPlan();
            if (plan.isEligible()) {
                return check(request)
                        .withEligibilityPlan(plan)
                        .withTraceContext("definition-fallback", fallbackDetail);
            }
            return checkActiveGraph(request)
                    .withEligibilityPlan(plan)
                    .withTraceContext("active-graph-fallback",
                            fallbackDetail + ", " + plan.describeFallback());
        }
        return checkActiveGraph(request)
                .withTraceContext("active-graph-fallback", fallbackDetail);
    }
}
