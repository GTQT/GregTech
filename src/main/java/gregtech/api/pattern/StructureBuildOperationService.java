package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

final class StructureBuildOperationService {

    @NotNull
    private final StructureOperationContext context;

    StructureBuildOperationService(@NotNull StructureOperationContext context) {
        this.context = context;
    }

    @NotNull
    StructureBuildResult buildSingle(@NotNull StructureOperationRequest request) {
        request.requireBuildKind();
        if (request.getEvaluationOperation().isCreativeBuild()) {
            return creativeBuildSingle(request);
        }
        return survivalBuildSingle(request);
    }

    @NotNull
    StructureBuildResult buildAllPieces(@NotNull StructureOperationRequest request) {
        request.requireBuildKind();
        return request.getEvaluationOperation().isCreativeBuild()
                ? creativeBuildAllPieces(request)
                : survivalBuildAllPieces(request);
    }

    @NotNull
    StructureBuildResult buildPiece(@NotNull StructureOperationRequest request) {
        request.requireBuildKind();
        return request.getEvaluationOperation().isCreativeBuild()
                ? creativeBuildPiece(request)
                : survivalBuildPiece(request);
    }

    void creativeBuildSingle(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @Nullable Map<String, Integer> channelValues) {
        creativeBuildSingle(player, controller, StructureOrientation.fromController(controller),
                channelValues);
    }

    void creativeBuildSingle(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @NotNull StructureOrientation orientation,
            @Nullable Map<String, Integer> channelValues) {
        creativeBuildSingle(StructureOperationRequest.creativeBuild(
                player, controller, orientation, channelValues));
    }

    @NotNull
    StructureBuildResult creativeBuildSingle(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.CREATIVE_BUILD);
        StructureBuildResult result = buildPieceThroughRuntime(request, 1, ItemStack.EMPTY);
        StructureTrace.debug(request.requireController(), "creative-build-single-result",
                result.describeCounts());
        return result;
    }

    void creativeBuildSingle(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            int tier) {
        creativeBuildSingle(StructureOperationRequest.creativeBuild(
                player, controller, StructureOrientation.fromController(controller),
                tierChannelValues(context.pattern().getPrimaryPiece().getTemplate(), tier)));
    }

    boolean creativeBuildPiece(
            int pieceIndex,
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @Nullable Map<String, Integer> channelValues,
            @NotNull AbilityPlacementTracker abilityTracker) {
        return creativeBuildPiece(
                pieceIndex, player, controller, StructureOrientation.fromController(controller),
                channelValues, abilityTracker);
    }

    boolean creativeBuildAllPieces(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @Nullable Map<String, Integer> channelValues) {
        return creativeBuildAllPieces(player, controller, StructureOrientation.fromController(controller),
                channelValues);
    }

    boolean creativeBuildAllPieces(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @NotNull StructureOrientation orientation,
            @Nullable Map<String, Integer> channelValues) {
        return creativeBuildAllPieces(StructureOperationRequest.creativeBuild(
                player, controller, orientation, channelValues)).isAttempted();
    }

    @NotNull
    StructureBuildResult creativeBuildAllPieces(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.CREATIVE_BUILD);
        MultiPiecePattern pattern = context.pattern();
        AbilityPlacementTracker abilityTracker = resolveAbilityTracker(request);
        int[] planned = PieceAutoBuilderHelper.planActiveToolingPieces(
                pattern.getToolingPieceCount(),
                idx -> StructureExclusions.isExcluded(request.getChannelValues(), idx),
                pattern::resolveToolingPieceIndex);
        PieceAutoBuilder.preScanExistingAbilities(
                pattern, planned, request.requirePlayer().world, request.requireController(),
                request.requireOrientation(), request.getChannelValues(), context.runtimes(), abilityTracker);
        StructureBuildResult.Builder result = StructureBuildResult.builder();
        for (int compiledPieceIndex : planned) {
            if (compiledPieceIndex < 1) {
                result.merge(StructureBuildResult.builder().recordInvalidPieceRequest().build());
                continue;
            }
            StructureBuildResult pieceResult = buildPieceThroughRuntime(
                    request, compiledPieceIndex, abilityTracker, ItemStack.EMPTY);
            StructureTrace.debug(request.requireController(), "creative-build-piece-result",
                    () -> "pieceIndex=" + compiledPieceIndex + ", " + pieceResult.describeCounts());
            result.merge(pieceResult);
        }
        StructureBuildResult buildResult = result.build();
        StructureTrace.debug(request.requireController(), "creative-build-all-pieces-result",
                buildResult.describeCounts());
        return buildResult;
    }

    boolean creativeBuildPiece(
            int pieceIndex,
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @NotNull StructureOrientation orientation,
            @Nullable Map<String, Integer> channelValues,
            @NotNull AbilityPlacementTracker abilityTracker) {
        return creativeBuildPiece(StructureOperationRequest.creativeBuildPiece(
                pieceIndex, player, controller, orientation, channelValues, abilityTracker)).isAttempted();
    }

    @NotNull
    StructureBuildResult creativeBuildPiece(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.CREATIVE_BUILD);
        StructureBuildResult result = buildPieceThroughRuntime(
                request, request.getPieceIndex(), ItemStack.EMPTY);
        StructureTrace.debug(request.requireController(), "creative-build-piece-result",
                "pieceIndex=" + request.getPieceIndex() + ", " + result.describeCounts());
        return result;
    }

    void survivalBuildSingle(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @NotNull StructureOrientation orientation,
            @Nullable Map<String, Integer> channelValues,
            @NotNull ItemStack triggerStack) {
        survivalBuildSingle(StructureOperationRequest.survivalBuild(
                player, controller, orientation, channelValues, triggerStack));
    }

    @NotNull
    StructureBuildResult survivalBuildSingle(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.SURVIVAL_BUILD);
        StructureTrace.debug(request.requireController(), "survival-build-single",
                "path=v3-typed-single, operation=" + request.getEvaluationOperation()
                        + ", noHatch=" + request.isNoHatch());
        StructureBuildResult result = buildPieceThroughRuntime(
                request, 1, request.requireTriggerStack());
        StructureTrace.debug(request.requireController(), "survival-build-single-result",
                result.describeCounts());
        return result;
    }

    boolean survivalBuildAllPieces(
            @NotNull EntityPlayer player,
            @NotNull MultiblockControllerBase controller,
            @NotNull StructureOrientation orientation,
            @Nullable Map<String, Integer> channelValues,
            @NotNull ItemStack triggerStack) {
        return survivalBuildAllPieces(StructureOperationRequest.survivalBuild(
                player, controller, orientation, channelValues, triggerStack)).isAttempted();
    }

    @NotNull
    StructureBuildResult survivalBuildAllPieces(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.SURVIVAL_BUILD);
        StructureTrace.debug(request.requireController(), "survival-build-all-pieces",
                "path=v3-typed-pattern, operation=" + request.getEvaluationOperation()
                        + ", noHatch=" + request.isNoHatch());
        MultiPiecePattern pattern = context.pattern();
        AbilityPlacementTracker abilityTracker = resolveAbilityTracker(request);
        int[] planned = PieceAutoBuilderHelper.planActiveToolingPieces(
                pattern.getToolingPieceCount(),
                idx -> StructureExclusions.isExcluded(request.getChannelValues(), idx),
                pattern::resolveToolingPieceIndex);
        PieceAutoBuilder.preScanExistingAbilities(
                pattern, planned, request.requirePlayer().world, request.requireController(),
                request.requireOrientation(), request.getChannelValues(), context.runtimes(), abilityTracker);
        StructureBuildResult.Builder result = StructureBuildResult.builder();
        for (int compiledPieceIndex : planned) {
            if (compiledPieceIndex < 1) {
                result.merge(StructureBuildResult.builder().recordInvalidPieceRequest().build());
                continue;
            }
            StructureTrace.debug(request.requireController(), "survival-build-piece",
                    () -> "path=v3-typed-pattern, pieceIndex=" + compiledPieceIndex
                            + ", operation=" + request.getEvaluationOperation()
                            + ", noHatch=" + request.isNoHatch());
            StructureBuildResult pieceResult = buildPieceThroughRuntime(
                    request, compiledPieceIndex, abilityTracker, request.requireTriggerStack());
            StructureTrace.debug(request.requireController(), "survival-build-piece-result",
                    () -> "pieceIndex=" + compiledPieceIndex + ", " + pieceResult.describeCounts());
            result.merge(pieceResult);
        }
        StructureBuildResult buildResult = result.build();
        StructureTrace.debug(request.requireController(), "survival-build-all-pieces-result",
                buildResult.describeCounts());
        return buildResult;
    }

    @NotNull
    StructureBuildResult survivalBuildPiece(@NotNull StructureOperationRequest request) {
        request.requireKind(StructureOperationRequest.Kind.SURVIVAL_BUILD);
        StructureTrace.debug(request.requireController(), "survival-build-piece",
                "path=v3-typed-pattern, pieceIndex=" + request.getPieceIndex()
                        + ", operation=" + request.getEvaluationOperation()
                        + ", noHatch=" + request.isNoHatch());
        StructureBuildResult result = buildPieceThroughRuntime(
                request, request.getPieceIndex(), request.requireTriggerStack());
        StructureTrace.debug(request.requireController(), "survival-build-piece-result",
                "pieceIndex=" + request.getPieceIndex() + ", " + result.describeCounts());
        return result;
    }

    @NotNull
    private StructureBuildResult buildPieceThroughRuntime(
            @NotNull StructureOperationRequest request,
            int pieceIndex,
            @NotNull ItemStack triggerStack) {
        return buildPieceThroughRuntime(request, pieceIndex, resolveAbilityTracker(request), triggerStack);
    }

    @NotNull
    private StructureBuildResult buildPieceThroughRuntime(
            @NotNull StructureOperationRequest request,
            int pieceIndex,
            @NotNull AbilityPlacementTracker abilityTracker,
            @NotNull ItemStack triggerStack) {
        return context.pattern().autoBuildPieceWithResult(
                pieceIndex, request.requirePlayer(), request.requireController(),
                request.requireOrientation(), request.getChannelValues(),
                context.runtimes(), abilityTracker,
                request.getEvaluationOperation(), triggerStack, request.getCellOverridesInternal(),
                request.isNetworkStock())
                .withDiagnostics(context.diagnostics(request.getEvaluationOperation()));
    }

    @NotNull
    private AbilityPlacementTracker resolveAbilityTracker(@NotNull StructureOperationRequest request) {
        AbilityPlacementTracker abilityTracker = request.getAbilityTracker();
        return abilityTracker != null
                ? abilityTracker
                : context.pattern().createAbilityPlacementTracker(request.getChannelValues());
    }

    @NotNull
    private static Map<String, Integer> tierChannelValues(@NotNull PieceTemplate template, int tier) {
        PieceTemplate.AisleDef[] aisles = template.getAisles();
        int[] mins = new int[aisles.length];
        int[] maxs = new int[aisles.length];
        String[] names = new String[aisles.length];
        for (int i = 0; i < aisles.length; i++) {
            mins[i] = aisles[i].minRepeat();
            maxs[i] = aisles[i].maxRepeat();
            names[i] = aisles[i].channelName();
        }
        return PieceAutoBuilderHelper.buildTierChannelValues(mins, maxs, names, tier);
    }
}
