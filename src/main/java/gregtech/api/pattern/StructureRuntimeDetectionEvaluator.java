package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.StructureCheckState;
import gregtech.api.pattern.element.StructureDefinition;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;

/**
 * Adapts runtime detector output into the normal typed result/aggregate graph.
 */
final class StructureRuntimeDetectionEvaluator {

    private StructureRuntimeDetectionEvaluator() {}

    @NotNull
    @SuppressWarnings({ "rawtypes", "unchecked" })
    static StructureCheckResult check(
            @NotNull StructureDefinition<?> definition,
            @NotNull StructureOperationRequest request) {
        MultiblockControllerBase rawController = request.getController();
        if (rawController == null) {
            return detectorFailure(
                    request, null, request.requireControllerPos(),
                    "runtime detector controller", "no controller was supplied");
        }

        MultiPiecePattern pattern = definition.getCompiledPattern();
        StructurePiece piece = pattern.getPrimaryPiece();
        PieceRuntimes transientRuntimes = new PieceRuntimes(pattern);
        PieceRuntime pieceRuntime = transientRuntimes.getPrimary();
        StructureMatchSession session = pattern.createMatchSession();
        StructureRuntimeDetectionContext context = new StructureRuntimeDetectionContext(
                request.requireWorld(), request.requireControllerPos(),
                request.requireOrientation(), rawController, piece, session);
        StructureRuntimeDetector detector = definition.getRuntimeDetector();
        if (detector == null) {
            return detectorFailure(
                    request, null, request.requireControllerPos(),
                    "runtime detector", "runtime detector is not registered");
        }

        if (!detector.detect(context)) {
            return detectorFailure(
                    request, context.getError(), context.getFailurePos(),
                    StructureRuntimeHelper.resolveDetectorExpected(context.getExpected()),
                    StructureRuntimeHelper.resolveDetectorActual(context.getActual()));
        }

        StructureContribution contribution = context.finishContribution();
        pieceRuntime.swapPositions(context.copyFormedPositions());
        pieceRuntime.setValidated(true);
        pieceRuntime.clearDirty();

        StructureResultTable table = StructureResultTable.builder(pattern)
                .add(PieceEvaluationResult.activeMatchedWithRuntime(
                        piece, request.requireControllerPos(), null,
                        context.copyFormedPositions(), context.copyWatchedPositions(),
                        pieceRuntime, contribution))
                .build();
        StructureAggregateFolder.Result aggregate =
                StructureAggregateFolder.fold(pattern, table);
        if (!aggregate.isMatched()) {
            return aggregateFailure(request, table, aggregate);
        }

        StructureCheckState.Result stateResult = StructureCheckState.Result.success(
                aggregate.getMetadata(),
                aggregate.copyOperationState(), request.requireOrientation().isFlipped(),
                transientRuntimes.capturePublication(), table, aggregate);
        return StructureCheckResult.fromDefinition(stateResult)
                .withTraceContext("runtime-detector", detector.getClass().getName());
    }

    @NotNull
    private static StructureCheckResult aggregateFailure(
            @NotNull StructureOperationRequest request,
            @NotNull StructureResultTable table,
            @NotNull StructureAggregateFolder.Result aggregate) {
        StructureFailureTrace.Kind kind = StructureRuntimeHelper.resolveAggregateFailureKind(
                aggregate.getMissingAbilities().isEmpty());
        String message = StructureRuntimeHelper.resolveAggregateMessage(aggregate.getErrorMessage());
        StructureFailureTrace failure = failureTrace(
                request, kind, request.requireControllerPos(),
                StructureRuntimeHelper.resolveAggregateExpected(kind),
                message, aggregate.getMissingAbilities(), aggregate.getAbilityCounts());
        StructureCheckState.Result stateResult = aggregate.getMissingAbilities().isEmpty()
                ? StructureCheckState.Result.failure(
                        message, failure, aggregate.getMissingAbilities(),
                        aggregate.getAbilityCounts(), request.requireOrientation().isFlipped(),
                        table, aggregate)
                : StructureCheckState.Result.missingAbilities(
                        aggregate.getMissingAbilities(), aggregate.getAbilityCounts(),
                        failure, request.requireOrientation().isFlipped(), table, aggregate);
        return StructureCheckResult.fromDefinition(stateResult)
                .withTraceContext("runtime-detector", message);
    }

    @NotNull
    private static StructureCheckResult detectorFailure(
            @NotNull StructureOperationRequest request,
            @Nullable PatternError error,
            @Nullable BlockPos failurePos,
            @NotNull String expected,
            @NotNull String actual) {
        BlockPos pos = StructureRuntimeHelper.resolveFailurePos(failurePos, request.requireControllerPos());
        StructureFailureTrace.Kind kind = StructureRuntimeHelper.resolveDetectorFailureKind(
                error instanceof CountLimitError);
        StructureFailureTrace failure = failureTrace(
                request, kind,
                pos, expected, actual, Collections.emptyMap(), Collections.emptyMap());
        if (error != null) {
            MultiblockControllerBase controller = request.getController();
            StructureFailureTrace.Builder builder = new StructureFailureTrace.Builder(
                    StructureRuntimeHelper.resolveControllerId(
                            controller == null ? null : controller.getMetaName()),
                    request.requireControllerPos().toImmutable())
                    .formed(controller != null && controller.isStructureFormed())
                    .orientation(request.requireOrientation())
                    .path("runtime-detector")
                    .operation("CHECK")
                    .result(kind.getTraceName())
                    .kind(kind)
                    .piece("runtime")
                    .cell(pos.toString())
                    .error(error)
                    .progressDepth(0);
            if (!"runtime detector matched".equals(expected)) {
                builder.expected(expected);
            }
            if (!"runtime detector rejected the structure".equals(actual)) {
                builder.actual(actual);
            }
            failure = builder.build();
        }
        return StructureCheckResult.fromDefinition(StructureCheckState.Result.failure(
                actual, failure, Collections.emptyMap(), Collections.emptyMap(),
                request.requireOrientation().isFlipped()))
                .withTraceContext("runtime-detector", actual);
    }

    @NotNull
    private static StructureFailureTrace failureTrace(
            @NotNull StructureOperationRequest request,
            @NotNull StructureFailureTrace.Kind kind,
            @NotNull BlockPos pos,
            @NotNull String expected,
            @NotNull String actual,
            @NotNull Map<MultiblockAbility<?>, Integer> missingAbilities,
            @NotNull Map<MultiblockAbility<?>, Integer> abilityCounts) {
        MultiblockControllerBase controller = request.getController();
        return new StructureFailureTrace.Builder(
                StructureRuntimeHelper.resolveControllerId(
                        controller == null ? null : controller.getMetaName()),
                request.requireControllerPos().toImmutable())
                .formed(controller != null && controller.isStructureFormed())
                .orientation(request.requireOrientation())
                .path("runtime-detector")
                .operation("CHECK")
                .result(kind.getTraceName())
                .kind(kind)
                .piece("runtime")
                .cell(pos.toString())
                .errorPosition(pos)
                .expected(expected)
                .actual(actual)
                .missingAbilities(missingAbilities)
                .abilityCounts(abilityCounts)
                .progressDepth(0)
                .build();
    }
}
