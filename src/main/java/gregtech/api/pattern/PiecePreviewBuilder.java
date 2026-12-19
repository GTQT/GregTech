package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ExplicitFrontFacingBlockInfo;
import gregtech.api.util.ExteriorFacingBlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.init.Blocks;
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
            BlockInfo fallback = findNonHatchPreviewCandidate(preview, previewState, abilityTracker);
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
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getMinLayerCount() <= 0) continue;
            if (!hasPreviewCandidate(limit, previewState.candidatesOf(limit), channelValues, abilityTracker)) continue;
            int layer = cacheLayer.getOrDefault(limit, 0);
            if (layer >= limit.getMinLayerCount()) continue;
            cacheLayer.put(limit, layer + 1);
            int global = previewState.cacheGlobal.getOrDefault(limit, 0);
            if (global < limit.getPreviewCount()) {
                previewState.cacheGlobal.put(limit, global + 1);
            }
            return limit;
        }
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getMinGlobalCount() == -1 && limit.getPreviewCount() == -1) continue;
            if (!hasPreviewCandidate(limit, previewState.candidatesOf(limit), channelValues, abilityTracker)) continue;
            int global = previewState.cacheGlobal.getOrDefault(limit, 0);
            if (global < limit.getPreviewCount()
                    || (limit.getMinGlobalCount() > 0 && global < limit.getMinGlobalCount())) {
                previewState.cacheGlobal.put(limit, global + 1);
                return limit;
            }
        }
        for (StructureElementPreview.CandidateGroup common : preview.getCommon()) {
            if (common.getPreviewCount() <= 0) continue;
            if (!hasPreviewCandidate(common, previewState.candidatesOf(common), channelValues, abilityTracker)) continue;
            int global = previewState.cacheGlobal.getOrDefault(common, 0);
            if (global >= common.getPreviewCount()) continue;
            previewState.cacheGlobal.put(common, global + 1);
            return common;
        }
        for (StructureElementPreview.CandidateGroup common : preview.getCommon()) {
            if (common.getPreviewCount() == -1
                    && hasPreviewCandidate(common, previewState.candidatesOf(common), channelValues, abilityTracker)) {
                return common;
            }
        }
        for (StructureElementPreview.CandidateGroup limit : preview.getLimited()) {
            if (limit.getPreviewCount() != -1) continue;
            if (!hasPreviewCandidate(limit, previewState.candidatesOf(limit), channelValues, abilityTracker)) continue;
            if (limit.getMaxGlobalCount() != -1 || limit.getMaxLayerCount() != -1) {
                int global = previewState.cacheGlobal.getOrDefault(limit, 0);
                if (limit.getMaxGlobalCount() != -1 && global < limit.getMaxGlobalCount()) {
                    previewState.cacheGlobal.put(limit, global + 1);
                } else {
                    int layer = cacheLayer.getOrDefault(limit, 0);
                    if (limit.getMaxLayerCount() != -1 && layer < limit.getMaxLayerCount()) {
                        cacheLayer.put(limit, layer + 1);
                    } else {
                        continue;
                    }
                }
            }
            return limit;
        }
        return null;
    }

    @Nullable
    private static BlockInfo findNonHatchPreviewCandidate(
            @NotNull StructureElementPreview preview,
            @NotNull PreviewTraversalState previewState,
            @Nullable AbilityPlacementTracker abilityTracker) {
        BlockInfo fromCommon = firstNonHatchInGroups(preview.getCommon(), previewState, abilityTracker);
        return fromCommon != null ? fromCommon : firstNonHatchInGroups(preview.getLimited(), previewState, abilityTracker);
    }

    @Nullable
    private static BlockInfo firstNonHatchInGroups(
            @NotNull List<StructureElementPreview.CandidateGroup> groups,
            @NotNull PreviewTraversalState previewState,
            @Nullable AbilityPlacementTracker abilityTracker) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            for (BlockInfo info : StructurePlacementDecision.filterPlaceable(
                    previewState.candidatesOf(group), abilityTracker)) {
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
            MetaTileEntityHolder holder = new MetaTileEntityHolder();
            holder.setMetaTileEntity(sourceHolder.getMetaTileEntity());
            holder.getMetaTileEntity().onPlacement();
            if (info instanceof ExteriorFacingBlockInfo) {
                return new ExteriorFacingBlockInfo(
                        holder.getMetaTileEntity().getBlock().getDefaultState(), holder);
            }
            if (info instanceof ExplicitFrontFacingBlockInfo explicitInfo) {
                return new ExplicitFrontFacingBlockInfo(
                        holder.getMetaTileEntity().getBlock().getDefaultState(), holder,
                        explicitInfo::getFrontFacing);
            }
            return new BlockInfo(holder.getMetaTileEntity().getBlock().getDefaultState(), holder);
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
        int finger = -centerOffset.maxZ();
        for (int i = 0; i < centerOffset.z() && i < repetition.length; i++) {
            finger += repetition[i];
        }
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
            blocks.put(pos, info);
            previewEntries.put(pos, previewEntry);
            minX = Math.min(pos.getX(), minX);
            minY = Math.min(pos.getY(), minY);
            minZ = Math.min(pos.getZ(), minZ);
            maxX = Math.max(pos.getX(), maxX);
            maxY = Math.max(pos.getY(), maxY);
            maxZ = Math.max(pos.getZ(), maxZ);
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
