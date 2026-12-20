package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ExplicitFrontFacingBlockInfo;
import gregtech.api.util.GTLog;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.RelativeDirection;

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Auto-build and hint traversal collaborator extracted from {@link PieceRuntimeState}.
 */
final class PieceAutoBuilder {

    private PieceAutoBuilder() {}

    @NotNull
    static StructureBuildResult autoBuild(@NotNull PieceRuntimeState state,
                                          @NotNull EntityPlayer player,
                                          @NotNull MultiblockControllerBase controllerBase,
                                          @NotNull StructureCellTraversal traversal,
                                          @Nullable Map<String, Integer> channelValues,
                                          @Nullable AbilityPlacementTracker abilityTracker,
                                          @NotNull StructureEvaluationContext.Operation operation,
                                          @NotNull ItemStack triggerStack,
                                          @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                          boolean useNetworkStock) {
        return autoBuild(state, player, controllerBase, traversal, channelValues, abilityTracker,
                operation, triggerStack, cellOverrides, useNetworkStock, null);
    }

    @NotNull
    static StructureBuildResult autoBuild(@NotNull PieceRuntimeState state,
                                          @NotNull EntityPlayer player,
                                          @NotNull MultiblockControllerBase controllerBase,
                                          @NotNull StructureCellTraversal traversal,
                                          @Nullable Map<String, Integer> channelValues,
                                          @Nullable AbilityPlacementTracker abilityTracker,
                                          @NotNull StructureEvaluationContext.Operation operation,
                                          @NotNull ItemStack triggerStack,
                                          @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                          boolean useNetworkStock,
                                          @Nullable Object2IntOpenCustomHashMap<ItemStack> sharedDryRunConsumed) {
        World world = player.world;
        BuildTraversalState buildState = new BuildTraversalState(
                cellOverrides == null ? Collections.emptyMap() : cellOverrides,
                useNetworkStock, sharedDryRunConsumed);
        buildState.result.recordAttemptedTraversal();
        buildState.blocks.put(controllerBase.getPos(), controllerBase);
        int[] repetitions = state.calculateRepetitionsFromChannels(channelValues);

        state.visitFixedStructureCells(repetitions, traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(),
                (cell, layerCounts) -> autoBuildCell(
                        cell, layerCounts, player, controllerBase, channelValues,
                        abilityTracker, buildState, operation));

        if (operation.isCreativeBuild() && abilityTracker != null
                && !StructureOperationRequest.isNoHatch(channelValues)) {
            upgradeRequiredAbilities(state, player, controllerBase, abilityTracker, buildState, operation,
                    repetitions, traversal);
        }

        orientPlacedMetaTileEntities(world, controllerBase, buildState);
        return buildState.result.build();
    }

    static void preScanExistingAbilities(@NotNull MultiPiecePattern pattern,
                                         @NotNull int[] compiledPieceIndices,
                                         @NotNull World world,
                                         @NotNull MultiblockControllerBase controller,
                                         @NotNull StructureOrientation orientation,
                                         @Nullable Map<String, Integer> channelValues,
                                         @NotNull PieceRuntimes runtimes,
                                         @NotNull AbilityPlacementTracker abilityTracker) {
        Map<String, int[]> priorRepeats = new HashMap<>();
        Map<String, BlockPos> priorCenters = new HashMap<>();
        for (int compiledIndex : compiledPieceIndices) {
            if (compiledIndex < 1 || compiledIndex > pattern.getPieceCount()) {
                continue;
            }
            StructurePiece piece = pattern.getPieceList().get(compiledIndex - 1);
            PieceRuntime runtime = runtimes.get(piece);
            if (runtime == null) {
                continue;
            }
            FormedStructureMetadata prior = FormedStructureMetadata.fromCheckResult(
                    new HashMap<>(priorRepeats), Collections.emptyMap(), new HashMap<>(priorCenters));
            StructureActivationContext<MultiblockControllerBase> activation =
                    new StructureActivationContext<>(controller, world, controller.getPos(), prior, null);
            if (!piece.isActive(activation)) {
                continue;
            }
            BlockPos pieceCenter = piece.getCenterPos(controller.getPos(), orientation, prior);
            int[] extReps = piece instanceof RepeatGroupPiece rp
                    ? RepeatGroupMathHelper.resolveRepetitions(
                            rp.getRepeatRanges(), rp.getRepeatChannelNames(), channelValues)
                    : new int[0];
            if (piece instanceof RepeatGroupPiece rp) {
                rp.visitRepeatOffsets(extReps, local -> {
                    scanSliceAbilities(runtime.getState(), world, pieceCenter, orientation,
                            local[0], local[1], local[2], channelValues, abilityTracker);
                    return true;
                });
                priorRepeats.put(piece.getName(), extReps);
            } else {
                scanSliceAbilities(runtime.getState(), world, pieceCenter, orientation,
                        0, 0, 0, channelValues, abilityTracker);
            }
            priorCenters.put(piece.getName(), pieceCenter);
        }
    }

    private static void scanSliceAbilities(@NotNull PieceRuntimeState state,
                                           @NotNull World world,
                                           @NotNull BlockPos center,
                                           @NotNull StructureOrientation orientation,
                                           int ox, int oy, int oz,
                                           @Nullable Map<String, Integer> channelValues,
                                           @NotNull AbilityPlacementTracker abilityTracker) {
        int[] repetitions = state.calculateRepetitionsFromChannels(channelValues);
        state.visitFixedStructureCells(repetitions, center, orientation, ox, oy, oz, (cell, layerCounts) -> {
            if (!world.isBlockLoaded(cell.worldPos, false)) {
                return;
            }
            TileEntity te = world.getTileEntity(cell.worldPos);
            if (te != null) {
                abilityTracker.recordWorldTile(cell.worldPos, te);
            }
        });
    }

    /**
     * Creative only: the regular pass never replaces a solid block, so walls that already hold plain
     * casings would never receive the hatches the structure still requires. This pass upgrades them.
     */
    private static void upgradeRequiredAbilities(@NotNull PieceRuntimeState state,
                                                 @NotNull EntityPlayer player,
                                                 @NotNull MultiblockControllerBase controllerBase,
                                                 @NotNull AbilityPlacementTracker abilityTracker,
                                                 @NotNull BuildTraversalState buildState,
                                                 @NotNull StructureEvaluationContext.Operation operation,
                                                 int[] repetitions,
                                                 @NotNull StructureCellTraversal traversal) {
        if (player.isSpectator() || !player.capabilities.allowEdit) {
            return;
        }
        World world = player.world;
        state.visitFixedStructureCells(repetitions, traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(), (cell, layerCounts) -> {
                    BlockPos pos = cell.worldPos;
                    if (!world.isBlockLoaded(pos, false) || !canEditBuildCell(operation, player, world, pos)) return;
                    buildState.worldState.update(world, pos, null);
                    buildState.evaluationContext.update(controllerBase, null, buildState.worldState, operation);
                    if (!buildState.evaluationContext.probe(eval -> elementMatches(cell.element, eval))) {
                        return;
                    }
                    if (world.getTileEntity(pos) != null) {
                        return;
                    }
                    BlockInfo replacement = findRequiredAbilityCandidate(cell, abilityTracker, buildState);
                    if (replacement == null) {
                        return;
                    }
                    IBlockState previousState = world.getBlockState(pos);
                    if (!world.setBlockState(pos, replacement.getBlockState())) {
                        return;
                    }
                    if (replacement.getTileEntity() instanceof IGregTechTileEntity igtteInfo) {
                        TileEntity holder = world.getTileEntity(pos);
                        if (holder instanceof IGregTechTileEntity igtte) {
                            MetaTileEntity sample = igtteInfo.getMetaTileEntity();
                            if (sample != null) {
                                MetaTileEntity placed = igtte.setMetaTileEntity(sample, null, null);
                                if (placed != null) {
                                    placed.onPlacement(player);
                                    abilityTracker.record(replacement);
                                    buildState.result.recordPlacedCell();
                                    buildState.blocks.put(pos, placed);
                                    return;
                                }
                            }
                        }
                    }
                    world.setBlockState(pos, previousState);
                    buildState.result.recordPlacementFailureCell();
                });
    }

    @Nullable
    private static BlockInfo findRequiredAbilityCandidate(@NotNull PieceRuntimeState.FixedStructureCell cell,
                                                          @NotNull AbilityPlacementTracker abilityTracker,
                                                          @NotNull BuildTraversalState buildState) {
        StructureElementPreview preview = getElementPreview(cell.element, buildState.evaluationContext);
        if (preview == null) {
            return null;
        }
        for (StructureElementPreview.CandidateGroup group : preview.getLimited()) {
            for (BlockInfo info : buildState.candidatesOf(group)) {
                if (info.getTileEntity() instanceof IGregTechTileEntity
                        && abilityTracker.isStillRequired(info)
                        && abilityTracker.canPlace(info)) {
                    return info;
                }
            }
        }
        return null;
    }

    @NotNull
    @SuppressWarnings("unchecked")
    static StructureHintResult spawnHints(@NotNull PieceRuntimeState state,
                                          @NotNull World world,
                                          @NotNull MultiblockControllerBase controllerBase,
                                          @NotNull StructureCellTraversal traversal,
                                          @Nullable Map<String, Integer> channelValues,
                                          @NotNull ItemStack triggerStack) {
        BlockWorldState worldState = new BlockWorldState();
        StructureEvaluationContext<Object> evaluationContext = new StructureEvaluationContext<>();
        StructureHintResult.Builder result = StructureHintResult.builder();
        result.recordAttemptedTraversal();
        int[] repetitions = state.calculateRepetitionsFromChannels(channelValues);

        state.visitFixedStructureCells(repetitions, traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(), (cell, layerCounts) -> {
                    result.recordVisitedCell();
                    if (!world.isBlockLoaded(cell.worldPos, false)) return;
                    worldState.update(world, cell.worldPos, null);
                    evaluationContext.update(controllerBase, null, worldState,
                            StructureEvaluationContext.Operation.HINT);
                    IStructureElement<Object> typedElement = (IStructureElement<Object>) cell.element;
                    StructureHintRenderResult triggerResult =
                            typedElement.spawnHintWithResult(evaluationContext, triggerStack);
                    int action = PieceAutoBuilderHelper.resolveHintAction(
                            triggerResult.skipped(),
                            triggerResult.getSource() == StructureHintRenderResult.Source.CONTEXT);
                    if (action == PieceAutoBuilderHelper.HINT_TRIGGER_HANDLED) {
                        result.recordTriggerHandledCell();
                        result.recordRenderOutcome(triggerResult);
                        return;
                    }
                    if (action == PieceAutoBuilderHelper.HINT_DONE) {
                        result.recordRenderOutcome(triggerResult);
                        return;
                    }
                    result.recordContextFallbackCell();
                    result.recordRenderOutcome(typedElement.spawnHintWithResult(evaluationContext));
                });
        return result.build();
    }

    private static void autoBuildCell(@NotNull PieceRuntimeState.FixedStructureCell cell,
                                      @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
                                      @NotNull EntityPlayer player,
                                      @NotNull MultiblockControllerBase controllerBase,
                                      @Nullable Map<String, Integer> channelValues,
                                      @Nullable AbilityPlacementTracker abilityTracker,
                                      @NotNull BuildTraversalState buildState,
                                      @NotNull StructureEvaluationContext.Operation operation) {
        World world = player.world;
        BlockPos pos = cell.worldPos;
        buildState.result.recordVisitedCell();
        if (!world.isBlockLoaded(pos, false)) {
            buildState.result.recordPlacementBudget();
            buildState.result.recordPlacementFailureCell();
            return;
        }

        buildState.worldState.update(world, pos, null);
        buildState.evaluationContext.update(controllerBase, null, buildState.worldState, operation);
        if (buildState.evaluationContext.probe(eval -> elementMatches(cell.element, eval))) {
            buildState.result.recordExistingCell();
            buildState.blocks.put(pos, world.getBlockState(pos));
            if (abilityTracker != null) {
                abilityTracker.recordWorldTile(pos, world.getTileEntity(pos));
            }
            return;
        }
        if (!canEditBuildCell(operation, player, world, pos)) {
            buildState.result.recordPlacementBudget();
            buildState.result.recordPlacementFailureCell();
            return;
        }
        IBlockState existingState = world.getBlockState(pos);
        boolean replaceable = existingState.getMaterial().isReplaceable();
        TileEntity existingTile = replaceable ? null : world.getTileEntity(pos);
        if (!replaceable && !operation.isCreativeBuild()) {
            buildState.result.recordPlacementBudget();
            buildState.result.recordPlacementFailureCell();
            return;
        }

        StructureElementPreview preview = getElementPreview(cell.element, buildState.evaluationContext);
        CandidateResolution resolved = resolveBuildCandidates(
                cell, preview, cacheLayer, abilityTracker, buildState, channelValues, controllerBase, pos);
        if (resolved.candidates.isEmpty()) {
            buildState.result.recordPlacementBudget();
            if (abilityTracker != null && resolved.availableCandidateCount > 0) {
                buildState.result.recordAbilityLimitBlockedCell();
            } else {
                buildState.result.recordMissingCandidateCell();
            }
            return;
        }

        buildState.result.recordPlacementBudget();
        ItemStack representativeRequired = operation.isSurvivalBuild() || operation.isDryRun()
                ? StructurePlacementDecision.representativeRequiredStack(
                        resolved.infos, resolved.candidates, resolved.matchedGroup, channelValues, abilityTracker,
                        resolved.preferredIndexOverride)
                : ItemStack.EMPTY;
        if (representativeRequired == null) {
            representativeRequired = ItemStack.EMPTY;
        }

        StructurePlacementDecision.Selection selection = StructurePlacementDecision.select(
                player, resolved.infos, resolved.candidates, resolved.matchedGroup, channelValues,
                abilityTracker, operation, buildState.useNetworkStock, buildState.dryRunConsumed,
                resolved.preferredIndexOverride);
        if (selection == null) {
            buildState.result.recordUnavailableItemCell();
            if (!representativeRequired.isEmpty()) {
                buildState.result.recordRequiredItem(representativeRequired);
                buildState.result.recordMissingItem(representativeRequired);
            }
            return;
        }

        commitBuildPlacement(world, pos, existingState, existingTile, player, controllerBase,
                abilityTracker, buildState, operation, selection, cacheLayer, resolved.matchedGroup);
    }

    @NotNull
    private static CandidateResolution resolveBuildCandidates(
            @NotNull PieceRuntimeState.FixedStructureCell cell,
            @NotNull StructureElementPreview preview,
            @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
            @Nullable AbilityPlacementTracker abilityTracker,
            @NotNull BuildTraversalState buildState,
            @Nullable Map<String, Integer> channelValues,
            @Nullable MultiblockControllerBase controllerBase,
            @NotNull BlockPos pos) {
        BlockPos overridePos = controllerBase == null ? pos : pos.subtract(controllerBase.getPos());
        ItemStack cellOverride = StructureCellOverrides.find(buildState.cellOverrides, overridePos);
        if (cellOverride != null) {
            CandidateResolution overridden = findOverrideInPreview(preview, cellOverride, abilityTracker, buildState);
            if (overridden != null) {
                return overridden;
            }
        }

        GroupSelection groupSelection = selectCandidateGroup(preview, cacheLayer, abilityTracker, buildState);
        BlockInfo[] infos = groupSelection.infos;
        StructureElementPreview.CandidateGroup matchedGroup = groupSelection.matchedGroup;

        int availableCandidateCount = StructurePlacementDecision.countPlaceable(infos);
        infos = StructurePlacementDecision.filterPlaceable(infos, abilityTracker);
        if (infos.length == 0 && !groupSelection.matchedExplicitly) {
            BlockInfo[] directCandidates = getElementCandidates(cell.element, buildState.evaluationContext);
            availableCandidateCount = StructurePlacementDecision.countPlaceable(directCandidates);
            infos = StructurePlacementDecision.filterPlaceable(directCandidates, abilityTracker);
            matchedGroup = null;
        }

        List<ItemStack> candidates = StructurePlacementDecision.toItemStacks(infos);
        if (candidates.isEmpty()) {
            return new CandidateResolution(infos, candidates, matchedGroup, availableCandidateCount);
        }

        if (StructureOperationRequest.isNoHatch(channelValues)) {
            CandidateResolution filtered = filterNoHatchCandidates(
                    infos, candidates, matchedGroup, preview, buildState, availableCandidateCount, channelValues);
            infos = filtered.infos;
            candidates = filtered.candidates;
            matchedGroup = filtered.matchedGroup;
        }
        return new CandidateResolution(infos, candidates, matchedGroup, availableCandidateCount);
    }

    @Nullable
    private static CandidateResolution findOverrideInPreview(
            @NotNull StructureElementPreview preview,
            @NotNull ItemStack override,
            @Nullable AbilityPlacementTracker abilityTracker,
            @NotNull BuildTraversalState buildState) {
        for (StructureElementPreview.CandidateGroup group : preview.getLimited()) {
            CandidateResolution hit = matchOverrideInGroup(group, override, abilityTracker, buildState);
            if (hit != null) return hit;
        }
        for (StructureElementPreview.CandidateGroup group : preview.getCommon()) {
            CandidateResolution hit = matchOverrideInGroup(group, override, abilityTracker, buildState);
            if (hit != null) return hit;
        }
        return null;
    }

    @Nullable
    private static CandidateResolution matchOverrideInGroup(
            @NotNull StructureElementPreview.CandidateGroup group,
            @NotNull ItemStack override,
            @Nullable AbilityPlacementTracker abilityTracker,
            @NotNull BuildTraversalState buildState) {
        BlockInfo[] groupInfos = buildState.candidatesOf(group);
        for (BlockInfo info : groupInfos) {
            if (info == null || info.getBlockState() == null
                    || info.getBlockState().getBlock() == Blocks.AIR) {
                continue;
            }
            if (abilityTracker != null && !abilityTracker.canPlace(info)) {
                continue;
            }
            if (StructureCellOverrides.matches(
                    StructurePlacementDecision.getStackForBlockInfo(info), override)) {
                return new CandidateResolution(
                        new BlockInfo[]{info},
                        Collections.singletonList(override.copy()),
                        group,
                        StructurePlacementDecision.countPlaceable(groupInfos));
            }
        }
        return null;
    }

    @NotNull
    private static GroupSelection selectCandidateGroup(
            @NotNull StructureElementPreview preview,
            @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
            @Nullable AbilityPlacementTracker abilityTracker,
            @NotNull BuildTraversalState buildState) {
        List<StructureElementPreview.CandidateGroup> limited = preview.getLimited();
        int count = limited.size();
        int[] minLayer = new int[count];
        int[] maxLayer = new int[count];
        int[] minGlobal = new int[count];
        int[] maxGlobal = new int[count];
        int[] previewCount = new int[count];
        int[] layerUsed = new int[count];
        int[] globalUsed = new int[count];
        for (int i = 0; i < count; i++) {
            StructureElementPreview.CandidateGroup g = limited.get(i);
            minLayer[i] = g.getMinLayerCount();
            maxLayer[i] = g.getMaxLayerCount();
            minGlobal[i] = g.getMinGlobalCount();
            maxGlobal[i] = g.getMaxGlobalCount();
            previewCount[i] = g.getPreviewCount();
            layerUsed[i] = cacheLayer.getOrDefault(g, 0);
            globalUsed[i] = buildState.cacheGlobal.getOrDefault(g, 0);
        }
        int chosen = PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                count, minLayer, maxLayer, minGlobal, maxGlobal, previewCount, layerUsed, globalUsed,
                i -> hasPlaceableCandidate(buildState.candidatesOf(limited.get(i)), abilityTracker));
        if (chosen >= 0) {
            StructureElementPreview.CandidateGroup group = limited.get(chosen);
            return new GroupSelection(buildState.candidatesOf(group), group, true);
        }
        // Pass 4: remaining allowed limited groups + common groups (no premature quota mutation)
        BlockInfo[] infos = new BlockInfo[0];
        StructureElementPreview.CandidateGroup matchedGroup = null;
        for (int i = 0; i < count; i++) {
            StructureElementPreview.CandidateGroup limit = limited.get(i);
            if (!PieceAutoBuilderHelper.isEligibleInPass4(
                    layerUsed[i], maxLayer[i], globalUsed[i], maxGlobal[i])) {
                continue;
            }
            BlockInfo[] groupInfos = buildState.candidatesOf(limit);
            if (!hasPlaceableCandidate(groupInfos, abilityTracker)) continue;
            infos = ArrayUtils.addAll(infos, groupInfos);
            if (matchedGroup == null) {
                matchedGroup = limit;
            }
        }
        for (StructureElementPreview.CandidateGroup common : preview.getCommon()) {
            infos = ArrayUtils.addAll(infos, buildState.candidatesOf(common));
            if ((common.getChannelName() != null || common.getDefaultCandidate() != null) &&
                    (matchedGroup == null ||
                            (matchedGroup.getChannelName() == null && common.getChannelName() != null))) {
                matchedGroup = common;
            }
        }
        return new GroupSelection(infos, matchedGroup, false);
    }

    @NotNull
    private static CandidateResolution filterNoHatchCandidates(
            @NotNull BlockInfo[] infos,
            @NotNull List<ItemStack> candidates,
            @Nullable StructureElementPreview.CandidateGroup matchedGroup,
            @NotNull StructureElementPreview preview,
            @NotNull BuildTraversalState buildState,
            int availableCandidateCount,
            @Nullable Map<String, Integer> channelValues) {
        boolean[] isAir = new boolean[infos.length];
        boolean[] isHatch = new boolean[infos.length];
        boolean hadHatchCandidates = false;
        for (int i = 0; i < infos.length; i++) {
            BlockInfo info = infos[i];
            if (info == null || info.getBlockState() == null
                    || info.getBlockState().getBlock() == Blocks.AIR) {
                isAir[i] = true;
            } else if (info.getTileEntity() instanceof IGregTechTileEntity) {
                isHatch[i] = true;
                hadHatchCandidates = true;
            }
        }
        int preferredBefore = StructurePlacementDecision.getPreferredCandidateIndex(
                matchedGroup, infos, channelValues);
        int[] kept = PieceAutoBuilderHelper.partitionNonHatch(isAir, isHatch);
        List<BlockInfo> nonHatchInfos = new ArrayList<>();
        List<ItemStack> nonHatchCandidates = new ArrayList<>();
        for (int originalIndex : kept) {
            nonHatchInfos.add(infos[originalIndex]);
            nonHatchCandidates.add(candidates.get(originalIndex));
        }
        StructureElementPreview.CandidateGroup resolvedGroup = matchedGroup;
        if (nonHatchInfos.isEmpty()) {
            resolvedGroup = collectFallbackNonHatches(preview.getLimited(), buildState, true, nonHatchInfos);
            if (nonHatchInfos.isEmpty()) {
                resolvedGroup = collectFallbackNonHatches(preview.getCommon(), buildState, false, nonHatchInfos);
            }
            for (BlockInfo info : nonHatchInfos) {
                nonHatchCandidates.add(StructurePlacementDecision.getStackForBlockInfo(info));
            }
        }
        if (nonHatchInfos.isEmpty()) {
            return new CandidateResolution(infos, candidates, matchedGroup, availableCandidateCount);
        }
        if (hadHatchCandidates) {
            buildState.result.recordSkippedHatchCell();
        }
        int remapped = PieceAutoBuilderHelper.remapPreferredIndex(preferredBefore, kept);
        int preferredIndexOverride = -1;
        if (remapped >= 0 && remapped < nonHatchInfos.size()) {
            BlockInfo chosenInfo = nonHatchInfos.remove(remapped);
            ItemStack chosenStack = nonHatchCandidates.remove(remapped);
            nonHatchInfos.add(0, chosenInfo);
            nonHatchCandidates.add(0, chosenStack);
            preferredIndexOverride = 0;
        }
        return new CandidateResolution(
                nonHatchInfos.toArray(new BlockInfo[0]),
                nonHatchCandidates,
                resolvedGroup,
                availableCandidateCount,
                preferredIndexOverride);
    }

    @Nullable
    private static StructureElementPreview.CandidateGroup collectFallbackNonHatches(
            @NotNull List<StructureElementPreview.CandidateGroup> groups,
            @NotNull BuildTraversalState buildState,
            boolean checkMaxGlobal,
            @NotNull List<BlockInfo> target) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            if (checkMaxGlobal && PieceAutoBuilderHelper.isQuotaReached(
                    buildState.cacheGlobal.getOrDefault(group, 0), group.getMaxGlobalCount())) {
                continue;
            }
            for (BlockInfo info : buildState.candidatesOf(group)) {
                if (info != null && info.getBlockState() != null
                        && info.getBlockState().getBlock() != Blocks.AIR
                        && !(info.getTileEntity() instanceof IGregTechTileEntity)) {
                    target.add(info);
                }
            }
            if (!target.isEmpty()) {
                return group;
            }
        }
        return null;
    }

    private static void commitBuildPlacement(@NotNull World world,
                                             @NotNull BlockPos pos,
                                             @NotNull IBlockState existingState,
                                             @Nullable TileEntity existingTile,
                                             @NotNull EntityPlayer player,
                                             @NotNull MultiblockControllerBase controllerBase,
                                             @Nullable AbilityPlacementTracker abilityTracker,
                                             @NotNull BuildTraversalState buildState,
                                             @NotNull StructureEvaluationContext.Operation operation,
                                             @NotNull StructurePlacementDecision.Selection selection,
                                             @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
                                             @Nullable StructureElementPreview.CandidateGroup matchedGroup) {
        ItemStack found = selection.getRequiredStack();
        BlockInfo matchedInfo = selection.getMatchedInfo();
        if (!canReplaceBuildTarget(existingState, existingTile, matchedInfo, operation)) {
            buildState.result.recordPlacementFailureCell();
            return;
        }
        if (operation.isSurvivalBuild() || operation.isDryRun()) {
            buildState.result.recordRequiredItem(found);
            recordRoleItems(buildState, matchedInfo, found);
        }
        if (operation.isDryRun()) {
            buildState.result.recordPlacedCell();
            if (abilityTracker != null) {
                abilityTracker.record(matchedInfo);
            }
            if (matchedGroup != null) {
                cacheLayer.put(matchedGroup, cacheLayer.getOrDefault(matchedGroup, 0) + 1);
                buildState.cacheGlobal.put(matchedGroup,
                        buildState.cacheGlobal.getOrDefault(matchedGroup, 0) + 1);
            }
            if (!player.isCreative() && selection.consumesFromInventory() && !found.isEmpty()) {
                buildState.dryRunConsumed.addTo(found.copy(), 1);
            }
            return;
        }
        IBlockState previousState = world.getBlockState(pos);
        if (!world.setBlockState(pos, matchedInfo.getBlockState())) {
            buildState.result.recordPlacementFailureCell();
            return;
        }
        boolean consumed;
        try {
            consumed = selection.consume(player);
        } catch (RuntimeException e) {
            world.setBlockState(pos, previousState);
            GTLog.logger.error("Failed to consume build item {} at {} for controller {}",
                    found, pos, controllerBase.metaTileEntityId, e);
            buildState.result.recordUnavailableItemCell();
            if (operation.isSurvivalBuild()) {
                buildState.result.recordMissingItem(found);
            }
            return;
        }
        if (!consumed) {
            world.setBlockState(pos, previousState);
            buildState.result.recordUnavailableItemCell();
            if (operation.isSurvivalBuild()) {
                buildState.result.recordMissingItem(found);
            }
            return;
        }
        buildState.result.recordPlacedCell();
        if (selection.consumesItem()) {
            buildState.result.recordConsumedItem(found);
        }
        if (abilityTracker != null) {
            abilityTracker.record(matchedInfo);
        }
        if (matchedGroup != null) {
            cacheLayer.put(matchedGroup, cacheLayer.getOrDefault(matchedGroup, 0) + 1);
            buildState.cacheGlobal.put(matchedGroup,
                    buildState.cacheGlobal.getOrDefault(matchedGroup, 0) + 1);
        }
        if (matchedInfo instanceof ExplicitFrontFacingBlockInfo explicitInfo) {
            buildState.explicitFrontFacings.put(pos, explicitInfo.getFrontFacing(controllerBase));
        }
        buildState.blocks.put(pos, matchedInfo.getBlockState());
        if (matchedInfo.getTileEntity() instanceof IGregTechTileEntity igtteInfo) {
            TileEntity holder = world.getTileEntity(pos);
            if (holder instanceof IGregTechTileEntity igtte) {
                MetaTileEntity sample = igtteInfo.getMetaTileEntity();
                if (sample != null) {
                    MetaTileEntity placed = igtte.setMetaTileEntity(sample, null, found.getTagCompound());
                    if (placed != null) {
                        placed.onPlacement(player);
                        buildState.blocks.put(pos, placed);
                    }
                }
            }
        }
    }

    private static void orientPlacedMetaTileEntities(@NotNull World world,
                                                     @NotNull MultiblockControllerBase controllerBase,
                                                     @NotNull BuildTraversalState buildState) {
        EnumFacing[] facings = ArrayUtils.addAll(
                new EnumFacing[]{controllerBase.getFrontFacing()}, RelativeDirection.ALL_FACINGS);
        buildState.blocks.forEach((pos, block) -> {
            if (!(block instanceof MetaTileEntity metaTileEntity) || block == controllerBase) {
                return;
            }
            EnumFacing explicitFacing = buildState.explicitFrontFacings.get(pos);
            if (explicitFacing != null && metaTileEntity.isValidFrontFacing(explicitFacing)) {
                metaTileEntity.setFrontFacing(explicitFacing);
                return;
            }
            int chosen = PieceAutoBuilderHelper.selectOrientationFacing(
                    facings.length,
                    i -> metaTileEntity.isValidFrontFacing(facings[i])
                            && !buildState.blocks.containsKey(pos.offset(facings[i])),
                    i -> {
                        BlockPos neighbor = pos.offset(facings[i]);
                        return world.isBlockLoaded(neighbor, false)
                                && world.isAirBlock(neighbor)
                                && metaTileEntity.isValidFrontFacing(facings[i]);
                    });
            if (chosen >= 0) {
                metaTileEntity.setFrontFacing(facings[chosen]);
            }
        });
    }

    private static void recordRoleItems(@NotNull BuildTraversalState buildState,
                                        @NotNull BlockInfo matchedInfo,
                                        @NotNull ItemStack found) {
        if (found.isEmpty() || !(matchedInfo.getTileEntity() instanceof IGregTechTileEntity gtte)) {
            return;
        }
        MetaTileEntity mte = gtte.getMetaTileEntity();
        if (!(mte instanceof IMultiblockAbilityPart<?> abilityPart)) {
            return;
        }
        for (MultiblockAbility<?> ability : abilityPart.getAbilities()) {
            if (ability != null) {
                buildState.result.recordRoleItem(AbilityPlacementTracker.channelKey(ability), found);
            }
        }
    }

    private static boolean canReplaceBuildTarget(@NotNull IBlockState existingState,
                                                 @Nullable TileEntity existingTile,
                                                 @NotNull BlockInfo targetInfo,
                                                 @NotNull StructureEvaluationContext.Operation operation) {
        IBlockState targetState = targetInfo.getBlockState();
        return PieceAutoBuilderHelper.canReplaceBuildTarget(
                existingState.getMaterial().isReplaceable(),
                operation.isCreativeBuild(),
                existingTile != null,
                targetInfo.getTileEntity() != null,
                targetState == null || targetState.getBlock() == Blocks.AIR,
                targetState != null && existingState.getBlock() == targetState.getBlock());
    }

    static boolean canEditBuildCell(@NotNull StructureEvaluationContext.Operation operation,
                                    boolean spectator,
                                    boolean allowEdit,
                                    @NotNull BooleanSupplier blockModifiable) {
        return PieceAutoBuilderHelper.canEditBuildCell(
                operation.isDryRun(), spectator, allowEdit, blockModifiable);
    }

    private static boolean canEditBuildCell(@NotNull StructureEvaluationContext.Operation operation,
                                            @NotNull EntityPlayer player,
                                            @NotNull World world,
                                            @NotNull BlockPos pos) {
        return canEditBuildCell(operation, player.isSpectator(), player.capabilities.allowEdit,
                () -> world.isBlockModifiable(player, pos));
    }

    private static boolean hasPlaceableCandidate(@Nullable BlockInfo[] infos,
                                                 @Nullable AbilityPlacementTracker abilityTracker) {
        if (infos == null) {
            return false;
        }
        for (BlockInfo info : infos) {
            if (info == null || info.getBlockState() == null
                    || info.getBlockState().getBlock() == Blocks.AIR) {
                continue;
            }
            if (abilityTracker == null || abilityTracker.canPlace(info)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static boolean elementMatches(@NotNull IStructureElement<?> element,
                                          @NotNull StructureEvaluationContext<Object> context) {
        return ((IStructureElement<Object>) element).match(context);
    }

    @SuppressWarnings("unchecked")
    @NotNull
    private static BlockInfo[] getElementCandidates(@NotNull IStructureElement<?> element,
                                                    @NotNull StructureEvaluationContext<Object> context) {
        BlockInfo[] candidates = ((IStructureElement<Object>) element).getCandidates(context);
        return candidates == null ? new BlockInfo[0] : candidates;
    }

    @SuppressWarnings("unchecked")
    @NotNull
    private static StructureElementPreview getElementPreview(@NotNull IStructureElement<?> element,
                                                             @NotNull StructureEvaluationContext<Object> context) {
        return ((IStructureElement<Object>) element).getPreview(context);
    }

    private static final class BuildTraversalState {

        final BlockWorldState worldState = new BlockWorldState();
        final StructureEvaluationContext<Object> evaluationContext = new StructureEvaluationContext<>();
        final Map<StructureElementPreview.CandidateGroup, BlockInfo[]> cacheInfos = new HashMap<>();
        final Map<StructureElementPreview.CandidateGroup, Integer> cacheGlobal = new HashMap<>();
        final Map<BlockPos, Object> blocks = new HashMap<>();
        final Map<BlockPos, EnumFacing> explicitFrontFacings = new HashMap<>();
        final StructureBuildResult.Builder result = StructureBuildResult.builder();
        final Map<BlockPos, ItemStack> cellOverrides;
        final boolean useNetworkStock;
        final Object2IntOpenCustomHashMap<ItemStack> dryRunConsumed;

        private BuildTraversalState(@NotNull Map<BlockPos, ItemStack> cellOverrides,
                                    boolean useNetworkStock,
                                    @Nullable Object2IntOpenCustomHashMap<ItemStack> sharedDryRunConsumed) {
            this.cellOverrides = cellOverrides;
            this.useNetworkStock = useNetworkStock;
            this.dryRunConsumed = sharedDryRunConsumed != null
                    ? sharedDryRunConsumed
                    : new Object2IntOpenCustomHashMap<>(ItemStackHashStrategy.comparingAllButCount());
        }

        @NotNull
        BlockInfo[] candidatesOf(@NotNull StructureElementPreview.CandidateGroup group) {
            return cacheInfos.computeIfAbsent(group, StructureElementPreview.CandidateGroup::getCandidates);
        }
    }

    private static final class GroupSelection {

        final BlockInfo[] infos;
        @Nullable
        final StructureElementPreview.CandidateGroup matchedGroup;
        final boolean matchedExplicitly;

        private GroupSelection(@NotNull BlockInfo[] infos,
                               @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                               boolean matchedExplicitly) {
            this.infos = infos;
            this.matchedGroup = matchedGroup;
            this.matchedExplicitly = matchedExplicitly;
        }
    }

    private static final class CandidateResolution {

        final BlockInfo[] infos;
        final List<ItemStack> candidates;
        @Nullable
        final StructureElementPreview.CandidateGroup matchedGroup;
        final int availableCandidateCount;
        final int preferredIndexOverride;

        private CandidateResolution(@NotNull BlockInfo[] infos,
                                    @NotNull List<ItemStack> candidates,
                                    @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                    int availableCandidateCount) {
            this(infos, candidates, matchedGroup, availableCandidateCount, -1);
        }

        private CandidateResolution(@NotNull BlockInfo[] infos,
                                    @NotNull List<ItemStack> candidates,
                                    @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                    int availableCandidateCount,
                                    int preferredIndexOverride) {
            this.infos = infos;
            this.candidates = candidates;
            this.matchedGroup = matchedGroup;
            this.availableCandidateCount = availableCandidateCount;
            this.preferredIndexOverride = preferredIndexOverride;
        }
    }
}
