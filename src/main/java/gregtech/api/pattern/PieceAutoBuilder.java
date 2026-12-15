package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ExplicitFrontFacingBlockInfo;
import gregtech.api.util.RelativeDirection;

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
        World world = player.world;
        BuildTraversalState buildState = new BuildTraversalState(
                cellOverrides == null ? Collections.emptyMap() : cellOverrides, useNetworkStock);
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
                    if (!triggerResult.skipped()) {
                        result.recordTriggerHandledCell();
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
                        resolved.infos, resolved.candidates, resolved.matchedGroup, channelValues, abilityTracker)
                : ItemStack.EMPTY;
        if (representativeRequired == null) {
            representativeRequired = ItemStack.EMPTY;
        }

        StructurePlacementDecision.Selection selection = StructurePlacementDecision.select(
                player, resolved.infos, resolved.candidates, resolved.matchedGroup, channelValues,
                abilityTracker, operation, buildState.useNetworkStock);
        if (selection == null) {
            buildState.result.recordUnavailableItemCell();
            if (!representativeRequired.isEmpty()) {
                buildState.result.recordRequiredItem(representativeRequired);
                buildState.result.recordMissingItem(representativeRequired);
            }
            return;
        }

        commitBuildPlacement(world, pos, existingState, existingTile, player, controllerBase,
                abilityTracker, buildState, operation, selection);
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
                    infos, candidates, matchedGroup, preview, buildState, availableCandidateCount);
            infos = filtered.infos;
            candidates = filtered.candidates;
            matchedGroup = filtered.matchedGroup;
        }

        BlockPos overridePos = controllerBase == null ? pos : pos.subtract(controllerBase.getPos());
        ItemStack cellOverride = StructureCellOverrides.find(buildState.cellOverrides, overridePos);
        if (cellOverride != null) {
            for (BlockInfo info : infos) {
                if (StructureCellOverrides.matches(
                        StructurePlacementDecision.getStackForBlockInfo(info), cellOverride)) {
                    infos = new BlockInfo[]{info};
                    candidates = Collections.singletonList(cellOverride.copy());
                    break;
                }
            }
        }
        return new CandidateResolution(infos, candidates, matchedGroup, availableCandidateCount);
    }

    @NotNull
    private static GroupSelection selectCandidateGroup(
            @NotNull StructureElementPreview preview,
            @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
            @Nullable AbilityPlacementTracker abilityTracker,
            @NotNull BuildTraversalState buildState) {
        // Pass 1: satisfy per-layer minimums
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getMinLayerCount() <= 0) continue;
            int current = cacheLayer.getOrDefault(limit, 0);
            if (current >= limit.getMinLayerCount() ||
                    (limit.getMaxLayerCount() != -1 && current >= limit.getMaxLayerCount())) {
                continue;
            }
            BlockInfo[] infos = buildState.candidatesOf(limit);
            if (!hasPlaceableCandidate(infos, abilityTracker)) continue;
            cacheLayer.put(limit, current + 1);
            return new GroupSelection(infos, limit, true);
        }
        // Pass 2: satisfy global minimums
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getMinGlobalCount() <= 0) continue;
            int current = buildState.cacheGlobal.getOrDefault(limit, 0);
            if (current >= limit.getMinGlobalCount() ||
                    (limit.getMaxGlobalCount() != -1 && current >= limit.getMaxGlobalCount())) {
                continue;
            }
            BlockInfo[] infos = buildState.candidatesOf(limit);
            if (!hasPlaceableCandidate(infos, abilityTracker)) continue;
            buildState.cacheGlobal.put(limit, current + 1);
            return new GroupSelection(infos, limit, true);
        }
        // Pass 3: satisfy explicit preview counts
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            int previewCount = limit.getPreviewCount();
            if (previewCount <= 0) continue;
            int global = buildState.cacheGlobal.getOrDefault(limit, 0);
            int layer = cacheLayer.getOrDefault(limit, 0);
            if (global >= previewCount ||
                    (limit.getMaxGlobalCount() != -1 && global >= limit.getMaxGlobalCount()) ||
                    (limit.getMaxLayerCount() != -1 && layer >= limit.getMaxLayerCount())) {
                continue;
            }
            BlockInfo[] infos = buildState.candidatesOf(limit);
            if (!hasPlaceableCandidate(infos, abilityTracker)) continue;
            buildState.cacheGlobal.put(limit, global + 1);
            cacheLayer.put(limit, layer + 1);
            return new GroupSelection(infos, limit, true);
        }
        // Pass 4: remaining allowed limited groups + common groups
        BlockInfo[] infos = new BlockInfo[0];
        StructureElementPreview.CandidateGroup matchedGroup = null;
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getMaxLayerCount() != -1 &&
                    cacheLayer.getOrDefault(limit, Integer.MAX_VALUE) == limit.getMaxLayerCount()) continue;
            if (limit.getMaxGlobalCount() != -1 &&
                    buildState.cacheGlobal.getOrDefault(limit, Integer.MAX_VALUE) == limit.getMaxGlobalCount()) continue;
            BlockInfo[] groupInfos = buildState.candidatesOf(limit);
            if (!hasPlaceableCandidate(groupInfos, abilityTracker)) continue;
            cacheLayer.put(limit, cacheLayer.getOrDefault(limit, 0) + 1);
            buildState.cacheGlobal.put(limit, buildState.cacheGlobal.getOrDefault(limit, 0) + 1);
            infos = ArrayUtils.addAll(infos, groupInfos);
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
            int availableCandidateCount) {
        List<BlockInfo> nonHatchInfos = new ArrayList<>();
        List<ItemStack> nonHatchCandidates = new ArrayList<>();
        boolean hadHatchCandidates = false;
        int candidateIdx = 0;
        for (BlockInfo info : infos) {
            if (info.getBlockState().getBlock() == Blocks.AIR) continue;
            if (info.getTileEntity() instanceof IGregTechTileEntity) {
                hadHatchCandidates = true;
            } else {
                nonHatchInfos.add(info);
                nonHatchCandidates.add(candidates.get(candidateIdx));
            }
            candidateIdx++;
        }
        boolean keepMatchedGroup = !nonHatchInfos.isEmpty();
        if (nonHatchInfos.isEmpty()) {
            collectFallbackNonHatches(preview.getLimited(), buildState, true, nonHatchInfos);
            if (nonHatchInfos.isEmpty()) {
                collectFallbackNonHatches(preview.getCommon(), buildState, false, nonHatchInfos);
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
        return new CandidateResolution(
                nonHatchInfos.toArray(new BlockInfo[0]),
                nonHatchCandidates,
                keepMatchedGroup ? matchedGroup : null,
                availableCandidateCount);
    }

    private static void collectFallbackNonHatches(
            @NotNull List<StructureElementPreview.CandidateGroup> groups,
            @NotNull BuildTraversalState buildState,
            boolean checkMaxGlobal,
            @NotNull List<BlockInfo> target) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            if (checkMaxGlobal && group.getMaxGlobalCount() != -1 &&
                    buildState.cacheGlobal.getOrDefault(group, 0) >= group.getMaxGlobalCount()) {
                continue;
            }
            for (BlockInfo info : buildState.candidatesOf(group)) {
                if (info.getBlockState().getBlock() != Blocks.AIR &&
                        !(info.getTileEntity() instanceof IGregTechTileEntity)) {
                    target.add(info);
                }
            }
            if (!target.isEmpty()) {
                return;
            }
        }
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
                                             @NotNull StructurePlacementDecision.Selection selection) {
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
            return;
        }
        IBlockState previousState = world.getBlockState(pos);
        if (!world.setBlockState(pos, matchedInfo.getBlockState())) {
            buildState.result.recordPlacementFailureCell();
            return;
        }
        if (!selection.consume(player)) {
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
                    placed.onPlacement(player);
                    buildState.blocks.put(pos, placed);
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
            for (EnumFacing facing : facings) {
                if (metaTileEntity.isValidFrontFacing(facing)
                        && !buildState.blocks.containsKey(pos.offset(facing))) {
                    metaTileEntity.setFrontFacing(facing);
                    return;
                }
            }
            for (EnumFacing facing : RelativeDirection.ALL_FACINGS) {
                if (world.isAirBlock(pos.offset(facing)) && metaTileEntity.isValidFrontFacing(facing)) {
                    metaTileEntity.setFrontFacing(facing);
                    return;
                }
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
        if (existingState.getMaterial().isReplaceable()) {
            return true;
        }
        if (!operation.isCreativeBuild() || existingTile != null || targetInfo.getTileEntity() != null) {
            return false;
        }
        IBlockState targetState = targetInfo.getBlockState();
        return targetState.getBlock() != Blocks.AIR && existingState.getBlock() == targetState.getBlock();
    }

    static boolean canEditBuildCell(@NotNull StructureEvaluationContext.Operation operation,
                                    boolean spectator,
                                    boolean allowEdit,
                                    @NotNull BooleanSupplier blockModifiable) {
        return operation.isDryRun() || (!spectator && allowEdit && blockModifiable.getAsBoolean());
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

        private BuildTraversalState(@NotNull Map<BlockPos, ItemStack> cellOverrides, boolean useNetworkStock) {
            this.cellOverrides = cellOverrides;
            this.useNetworkStock = useNetworkStock;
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

        private CandidateResolution(@NotNull BlockInfo[] infos,
                                    @NotNull List<ItemStack> candidates,
                                    @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                    int availableCandidateCount) {
            this.infos = infos;
            this.candidates = candidates;
            this.matchedGroup = matchedGroup;
            this.availableCandidateCount = availableCandidateCount;
        }
    }
}
