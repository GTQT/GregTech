package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ExplicitFrontFacingBlockInfo;
import gregtech.api.util.ExteriorFacingBlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Preview candidate selection and cell assembly collaborator extracted from {@link PieceRuntimeState}.
 */
final class PiecePreviewBuilder {

    private PiecePreviewBuilder() {}

    @NotNull
    static PieceRuntimeState.PreviewCells createPreviewCells(@NotNull PieceRuntimeState state,
                                                             @NotNull int[] repetition,
                                                             @Nullable Map<String, Integer> channelValues,
                                                             @NotNull StructureOrientation previewOrientation,
                                                             @Nullable AbilityPlacementTracker abilityTracker) {
        PreviewTraversalState previewState = new PreviewTraversalState();
        state.visitFixedStructureCells(repetition, BlockPos.ORIGIN, previewOrientation, 0, 0, 0,
                (cell, layerCounts) -> {
                    StructureElementPreview preview = cell.element.getPreview();
                    StructureElementPreview.CandidateGroup group = pickPreviewGroup(
                            preview, layerCounts, previewState, channelValues, abilityTracker);
                    BlockInfo info = selectPreviewBlockInfo(preview, group, previewState, channelValues, abilityTracker);
                    if (abilityTracker != null && isVisiblePreviewBlock(info)) {
                        abilityTracker.record(info);
                    }
                    previewState.record(cell.worldPos, info,
                            new StructureElementPreviewEntry(preview, previewTooltip(cell.element), group));
                });
        PreviewFacingResolver.orientExteriorFacingMetaTileEntities(previewState.blocks);
        return previewState.toCells(calculatePreviewCenter(state.getTemplate(), repetition, previewOrientation));
    }

    @NotNull
    static BlockInfo selectPreviewBlockInfo(@NotNull StructureElementPreview preview,
                                            @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                            @NotNull PreviewTraversalState previewState,
                                            @Nullable Map<String, Integer> channelValues,
                                            @Nullable AbilityPlacementTracker abilityTracker) {
        if (matchedGroup == null) {
            return BlockInfo.EMPTY;
        }
        BlockInfo[] infos = previewState.candidatesOf(matchedGroup);
        int candidateIdx = StructurePlacementDecision.getPlaceableCandidateIndex(
                matchedGroup, infos, channelValues, abilityTracker);
        BlockInfo info = candidateIdx < 0 || infos.length == 0 ? BlockInfo.EMPTY : infos[candidateIdx];
        if (StructureOperationRequest.isNoHatch(channelValues)
                && info.getTileEntity() instanceof IGregTechTileEntity) {
            BlockInfo fallback = findNonHatchPreviewCandidate(preview, previewState, channelValues, abilityTracker);
            if (fallback != null) {
                info = fallback;
            }
        }
        return copyPreviewTileEntity(info);
    }

    @Nullable
    static StructureElementPreview.CandidateGroup pickPreviewGroup(
            @NotNull StructureElementPreview preview,
            @NotNull Map<StructureElementPreview.CandidateGroup, Integer> cacheLayer,
            @NotNull PreviewTraversalState previewState,
            @Nullable Map<String, Integer> channelValues,
            @Nullable AbilityPlacementTracker abilityTracker) {
        List<StructureElementPreview.CandidateGroup> limited = preview.getLimited();
        List<StructureElementPreview.CandidateGroup> common = preview.getCommon();
        int limitedSize = limited.size();
        int commonSize = common.size();
        int[] lMinL = new int[limitedSize];
        int[] lMaxL = new int[limitedSize];
        int[] lMinG = new int[limitedSize];
        int[] lMaxG = new int[limitedSize];
        int[] lPrev = new int[limitedSize];
        int[] lUsedL = new int[limitedSize];
        int[] lUsedG = new int[limitedSize];
        for (int i = 0; i < limitedSize; i++) {
            StructureElementPreview.CandidateGroup g = limited.get(i);
            lMinL[i] = g.getMinLayerCount();
            lMaxL[i] = g.getMaxLayerCount();
            lMinG[i] = g.getMinGlobalCount();
            lMaxG[i] = g.getMaxGlobalCount();
            lPrev[i] = g.getPreviewCount();
            lUsedL[i] = cacheLayer.getOrDefault(g, 0);
            lUsedG[i] = previewState.cacheGlobal.getOrDefault(g, 0);
        }
        int[] cPrev = new int[commonSize];
        int[] cUsedG = new int[commonSize];
        for (int i = 0; i < commonSize; i++) {
            StructureElementPreview.CandidateGroup g = common.get(i);
            cPrev[i] = g.getPreviewCount();
            cUsedG[i] = previewState.cacheGlobal.getOrDefault(g, 0);
        }
        int picked = StructurePreviewHelper.pickPreviewGroup(
                limitedSize, commonSize,
                lMinL, lMaxL, lMinG, lMaxG, lPrev, lUsedL, lUsedG,
                cPrev, cUsedG,
                i -> hasPreviewCandidate(limited.get(i),
                        previewState.candidatesOf(limited.get(i)), channelValues, abilityTracker),
                i -> hasPreviewCandidate(common.get(i),
                        previewState.candidatesOf(common.get(i)), channelValues, abilityTracker));
        if (picked < 0) {
            return null;
        }
        if (picked < limitedSize) {
            StructureElementPreview.CandidateGroup chosen = limited.get(picked);
            cacheLayer.put(chosen, lUsedL[picked]);
            previewState.cacheGlobal.put(chosen, lUsedG[picked]);
            return chosen;
        }
        StructureElementPreview.CandidateGroup chosen = common.get(picked - limitedSize);
        previewState.cacheGlobal.put(chosen, cUsedG[picked - limitedSize]);
        return chosen;
    }

    @Nullable
    private static BlockInfo findNonHatchPreviewCandidate(
            @NotNull StructureElementPreview preview,
            @NotNull PreviewTraversalState previewState,
            @Nullable Map<String, Integer> channelValues,
            @Nullable AbilityPlacementTracker abilityTracker) {
        BlockInfo fromCommon = firstNonHatchInGroups(preview.getCommon(), previewState, channelValues, abilityTracker);
        return fromCommon != null
                ? fromCommon
                : firstNonHatchInGroups(preview.getLimited(), previewState, channelValues, abilityTracker);
    }

    @Nullable
    private static BlockInfo firstNonHatchInGroups(
            @NotNull List<StructureElementPreview.CandidateGroup> groups,
            @NotNull PreviewTraversalState previewState,
            @Nullable Map<String, Integer> channelValues,
            @Nullable AbilityPlacementTracker abilityTracker) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            BlockInfo[] candidates = StructurePlacementDecision.filterPlaceable(
                    previewState.candidatesOf(group), abilityTracker);
            int preferred = StructurePlacementDecision.getPreferredChannelCandidateIndex(
                    group, candidates, channelValues);
            if (preferred >= 0 && preferred < candidates.length
                    && !(candidates[preferred].getTileEntity() instanceof IGregTechTileEntity)) {
                return candidates[preferred];
            }
            for (BlockInfo info : candidates) {
                if (!(info.getTileEntity() instanceof IGregTechTileEntity)) {
                    return info;
                }
            }
        }
        return null;
    }

    @NotNull
    static BlockInfo copyPreviewTileEntity(@NotNull BlockInfo info) {
        if (info.getTileEntity() instanceof MetaTileEntityHolder sourceHolder) {
            MetaTileEntity sourceMte = sourceHolder.getMetaTileEntity();
            if (sourceMte == null) {
                return info;
            }
            EnumFacing previousFacing = sourceMte.getFrontFacing();
            MetaTileEntityHolder holder = new MetaTileEntityHolder();
            holder.setMetaTileEntity(sourceMte);
            MetaTileEntity copied = holder.getMetaTileEntity();
            if (copied == null) {
                return info;
            }
            copied.onPlacement();
            if (info instanceof ExteriorFacingBlockInfo) {
                return new ExteriorFacingBlockInfo(copied.getBlock().getDefaultState(), holder);
            }
            if (info instanceof ExplicitFrontFacingBlockInfo explicitInfo) {
                return new ExplicitFrontFacingBlockInfo(
                        copied.getBlock().getDefaultState(), holder, explicitInfo::getFrontFacing);
            }
            if (previousFacing != null && copied.isValidFrontFacing(previousFacing)) {
                copied.setFrontFacing(previousFacing);
            }
            return new BlockInfo(copied.getBlock().getDefaultState(), holder);
        }
        return info;
    }

    private static boolean hasPreviewCandidate(@Nullable StructureElementPreview.CandidateGroup group,
                                               @Nullable BlockInfo[] infos,
                                               @Nullable Map<String, Integer> channelValues,
                                               @Nullable AbilityPlacementTracker abilityTracker) {
        return StructurePlacementDecision.getPlaceableCandidateIndex(
                group, infos, channelValues, abilityTracker) >= 0;
    }

    static boolean isVisiblePreviewBlock(@Nullable BlockInfo info) {
        return info != null
                && info.getBlockState() != null
                && info.getBlockState().getBlock() != Blocks.AIR;
    }

    @NotNull
    static List<String> previewTooltip(@NotNull IStructureElement<?> element) {
        List<String> tooltip = new ArrayList<>();
        element.addPreviewTooltip(tooltip);
        return tooltip;
    }

    @NotNull
    private static BlockPos calculatePreviewCenter(@NotNull PieceTemplate template,
                                                   @NotNull int[] repetition,
                                                   @NotNull StructureOrientation orientation) {
        PieceTemplate.CenterOffset centerOffset = template.getCenterOffset();
        int finger = StructurePreviewHelper.calculatePreviewCenterFinger(
                centerOffset.z(), centerOffset.maxZ(), repetition);
        return RelativeDirection.setActualRelativeOffset(
                0, 0, finger,
                orientation.getStructureFront(), orientation.getUp(),
                orientation.isFlipped(), template.getStructureDir());
    }

    static final class PreviewTraversalState {

        final Map<StructureElementPreview.CandidateGroup, BlockInfo[]> cacheInfos = new HashMap<>();
        final Map<StructureElementPreview.CandidateGroup, Integer> cacheGlobal = new HashMap<>();
        final Map<BlockPos, BlockInfo> blocks = new HashMap<>();
        final Map<BlockPos, StructureElementPreviewEntry> previewEntries = new HashMap<>();
        private int minX = Integer.MAX_VALUE;
        private int minY = Integer.MAX_VALUE;
        private int minZ = Integer.MAX_VALUE;
        private int maxX = Integer.MIN_VALUE;
        private int maxY = Integer.MIN_VALUE;
        private int maxZ = Integer.MIN_VALUE;

        @NotNull
        BlockInfo[] candidatesOf(@NotNull StructureElementPreview.CandidateGroup group) {
            return cacheInfos.computeIfAbsent(group, StructureElementPreview.CandidateGroup::getCandidates);
        }

        void record(@NotNull BlockPos pos, @NotNull BlockInfo info,
                    @NotNull StructureElementPreviewEntry previewEntry) {
            BlockPos immutable = pos.toImmutable();
            blocks.put(immutable, info);
            previewEntries.put(immutable, previewEntry);
            int[] bounds = new int[]{minX, minY, minZ, maxX, maxY, maxZ};
            StructurePreviewHelper.expandBounds(bounds, immutable.getX(), immutable.getY(), immutable.getZ());
            minX = bounds[0];
            minY = bounds[1];
            minZ = bounds[2];
            maxX = bounds[3];
            maxY = bounds[4];
            maxZ = bounds[5];
        }

        @NotNull
        PieceRuntimeState.PreviewCells toCells(@NotNull BlockPos center) {
            if (blocks.isEmpty()) {
                return new PieceRuntimeState.PreviewCells(Collections.emptyMap(), Collections.emptyMap(),
                        center, 0, 0, 0, 0, 0, 0);
            }
            return new PieceRuntimeState.PreviewCells(blocks, previewEntries, center,
                    minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
