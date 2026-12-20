package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.BlockInfo;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * Coordinator for typed structure operations (check, snapshot, build, hint, preview, iterate).
 */
public final class StructureOperationEvaluator {

    @NotNull
    private final StructureOperationContext context;
    @NotNull
    private final StructureCheckOperationService checkOperations;
    @NotNull
    private final StructureSnapshotOperationService snapshotOperations;
    @NotNull
    private final StructureBuildOperationService buildOperations;

    public StructureOperationEvaluator(@Nullable StructureDefinition<?> definition,
                                       @NotNull MultiPiecePattern multiPiecePattern,
                                       @NotNull PieceRuntimes pieceRuntimes) {
        this.context = new StructureOperationContext(definition, multiPiecePattern, pieceRuntimes);
        this.checkOperations = new StructureCheckOperationService(context);
        this.snapshotOperations = new StructureSnapshotOperationService(context);
        this.buildOperations = new StructureBuildOperationService(context);
    }

    @NotNull
    public StructureCheckResult check(@NotNull World world,
                                      @NotNull BlockPos controllerPos,
                                      @NotNull StructureOrientation orientation,
                                      boolean doRandomCheck,
                                      @Nullable MultiblockControllerBase controller) {
        return checkOperations.check(world, controllerPos, orientation, doRandomCheck, controller);
    }

    @NotNull
    public StructureCheckResult check(@NotNull StructureOperationRequest request) {
        return checkOperations.check(request);
    }

    @NotNull
    public StructureSnapshotResult checkSnapshot(@NotNull StructureOperationRequest request) {
        return snapshotOperations.checkSnapshot(request);
    }

    @NotNull
    public StructureCheckResult checkActiveGraph(@NotNull StructureOperationRequest request) {
        return checkOperations.checkActiveGraph(request);
    }

    @NotNull
    public StructureCheckResult checkIncremental(@NotNull StructureOperationRequest request,
                                                 @NotNull CommittedStructureGraph baseline,
                                                 @NotNull Set<String> dirtyRoots,
                                                 @NotNull StructureEligibilityPlan plan,
                                                 @Nullable StructureDirtyPrecheck.Result detachedPrecheck) {
        return checkOperations.checkIncremental(request, baseline, dirtyRoots, plan, detachedPrecheck);
    }

    public void clearSingleCache() {
        checkOperations.clearSingleCache();
    }

    @NotNull
    public StructureBuildResult buildSingle(@NotNull StructureOperationRequest request) {
        return buildOperations.buildSingle(request);
    }

    @NotNull
    public StructureBuildResult buildPiece(@NotNull StructureOperationRequest request) {
        return buildOperations.buildPiece(request);
    }

    @NotNull
    public StructureBuildResult buildAllPieces(@NotNull StructureOperationRequest request) {
        return buildOperations.buildAllPieces(request);
    }

    @NotNull
    public StructureBuildResult creativeBuildSingle(@NotNull StructureOperationRequest request) {
        return buildOperations.creativeBuildSingle(request);
    }

    void creativeBuildSingle(@NotNull EntityPlayer player,
                             @NotNull MultiblockControllerBase controller,
                             @Nullable Map<String, Integer> channelValues) {
        buildOperations.creativeBuildSingle(player, controller, channelValues);
    }

    void creativeBuildSingle(@NotNull EntityPlayer player,
                             @NotNull MultiblockControllerBase controller,
                             int tier) {
        buildOperations.creativeBuildSingle(player, controller, tier);
    }

    @NotNull
    public StructureBuildResult creativeBuildPiece(@NotNull StructureOperationRequest request) {
        return buildOperations.creativeBuildPiece(request);
    }

    @NotNull
    public StructureBuildResult creativeBuildAllPieces(@NotNull StructureOperationRequest request) {
        return buildOperations.creativeBuildAllPieces(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildSingle(@NotNull StructureOperationRequest request) {
        return buildOperations.survivalBuildSingle(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildPiece(@NotNull StructureOperationRequest request) {
        return buildOperations.survivalBuildPiece(request);
    }

    @NotNull
    public StructureBuildResult survivalBuildAllPieces(@NotNull StructureOperationRequest request) {
        return buildOperations.survivalBuildAllPieces(request);
    }

    public void spawnHintsSingle(@NotNull StructureOperationRequest request) {
        hintSingle(request);
    }

    @NotNull
    public StructureHintResult hintSingle(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.HINT);
        StructureTrace.debug(request.requireController(), "hint-single",
                "path=v3-typed-single, operation=" + request.getEvaluationOperation());
        StructureHintResult result = hintAllPieces(request);
        StructureTrace.debug(request.requireController(), "hint-single-result", result.describeCounts());
        return result;
    }

    public boolean spawnHintsAllPieces(@NotNull StructureOperationRequest request) {
        return hintAllPieces(request).isAttempted();
    }

    @NotNull
    public StructureHintResult hintAllPieces(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.HINT);
        StructureTrace.debug(request.requireController(), "hint-all-pieces",
                "path=v3-typed-pattern, operation=" + request.getEvaluationOperation());
        StructureHintResult result = context.pattern().spawnHintsAllPiecesWithResult(
                        request.requireWorld(), request.requireController(), request.requireOrientation(),
                        request.getChannelValues(), context.newCandidateRuntimes(), request.requireTriggerStack())
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
        StructureTrace.debug(request.requireController(), "hint-all-pieces-result", result::describeCounts);
        return result;
    }

    @NotNull
    public BlockInfo[][][] previewSingle(@NotNull StructureOperationRequest request) {
        return previewSingleResult(request).toBlockArray();
    }

    @NotNull
    public StructurePreviewResult previewSingleResult(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.PREVIEW);
        PieceRuntime runtime = context.runtimes().getPrimary();
        if (runtime == null) {
            return StructurePreviewResult.unsupported(StructurePreviewResult.Source.SINGLE_PIECE)
                    .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
        }
        AbilityPlacementTracker abilityTracker = request.getAbilityTracker();
        if (abilityTracker == null) {
            abilityTracker = context.pattern().createAbilityPlacementTracker(request.getChannelValues());
        }
        return StructurePreviewResult.single(runtime.getState().createPreviewCells(
                        request.requireRepetitions(), request.getChannelValues(), abilityTracker))
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
    }

    @NotNull
    public MultiPiecePreviewAssembler.Result previewMultiPiece(@NotNull StructureOperationRequest request) {
        MultiPiecePreviewAssembler.Result multiPieceResult = previewMultiPieceResult(request).getMultiPieceResult();
        if (multiPieceResult == null) {
            throw new IllegalStateException("Multi-piece preview did not produce a multi-piece result");
        }
        return multiPieceResult;
    }

    @NotNull
    public StructurePreviewResult previewMultiPieceResult(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.PREVIEW);
        return StructurePreviewResult.multi(MultiPiecePreviewAssembler.assemble(
                        context.pattern(), context.runtimes(),
                        request.getChannelValues(), request.getController(),
                        request.getPieceIndex(), request.isCumulativeToolingPieceSelection()))
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
    }

    @NotNull
    public Map<BlockPos, BlockInfo> iterateSingle(@NotNull StructureOperationRequest request) {
        return iterateSingleResult(request).getBlocks();
    }

    @NotNull
    Map<BlockPos, BlockInfo> iterateSingle(@NotNull World world,
                                           @NotNull BlockPos centerPos,
                                           @NotNull StructureOrientation orientation) {
        return iterateSingle(StructureOperationRequest.iterate(world, centerPos, orientation));
    }

    @NotNull
    public StructureIterateResult iterateSingleResult(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.ITERATE);
        PieceRuntime runtime = context.runtimes().getPrimary();
        if (runtime == null) {
            return StructureIterateResult.unsupported(StructureIterateResult.Source.SINGLE_PIECE)
                    .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
        }
        return StructureIterateResult.single(runtime.getState().getAllStructureBlocks(
                        request.requireWorld(), request.requireControllerPos(), request.requireOrientation()))
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
    }

    @NotNull
    public StructureIterateResult iterateMultiPiece(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.ITERATE);
        return context.pattern().iteratePositions(context.runtimes(), request.getController())
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
    }
}
