package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.StructureEvaluationContext.Operation;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.GTLog;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Shared candidate and item-source decision logic for creative and survival
 * auto-build. The caller still owns world mutation; this class only decides
 * which candidate should be placed and, for survival, commits the item drain
 * after placement has succeeded.
 */
final class StructurePlacementDecision {

    private StructurePlacementDecision() {}

    @Nullable
    static Selection select(@NotNull EntityPlayer player,
                            @NotNull BlockInfo[] infos,
                            @NotNull List<ItemStack> candidates,
                            @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                            @Nullable Map<String, Integer> channelValues,
                            @Nullable AbilityPlacementTracker abilityTracker,
                            @NotNull Operation operation,
                            boolean allowExternalStock) {
        return select(player, infos, candidates, matchedGroup, channelValues, abilityTracker,
                operation, allowExternalStock, null);
    }

    @Nullable
    static Selection select(@NotNull EntityPlayer player,
                            @NotNull BlockInfo[] infos,
                            @NotNull List<ItemStack> candidates,
                            @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                            @Nullable Map<String, Integer> channelValues,
                            @Nullable AbilityPlacementTracker abilityTracker,
                            @NotNull Operation operation,
                            boolean allowExternalStock,
                            @Nullable Object2IntMap<ItemStack> dryRunConsumed) {
        return select(player, infos, candidates, matchedGroup, channelValues, abilityTracker,
                operation, allowExternalStock, dryRunConsumed, -1);
    }

    @Nullable
    static Selection select(@NotNull EntityPlayer player,
                            @NotNull BlockInfo[] infos,
                            @NotNull List<ItemStack> candidates,
                            @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                            @Nullable Map<String, Integer> channelValues,
                            @Nullable AbilityPlacementTracker abilityTracker,
                            @NotNull Operation operation,
                            boolean allowExternalStock,
                            @Nullable Object2IntMap<ItemStack> dryRunConsumed,
                            int preferredIndexOverride) {
        int preferredCandidateIndex = preferredIndexOverride >= 0
                ? preferredIndexOverride
                : getPreferredCandidateIndex(matchedGroup, infos, channelValues);
        int requiredAbilityIndex = findRequiredAbilityCandidate(infos, abilityTracker, preferredCandidateIndex);
        if (StructurePlacementDecisionHelper.shouldUseSurvivalSelection(
                operation.isSurvivalBuild(), operation.isDryRun(), player.isCreative())) {
            int encoded = StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                    candidates.size(),
                    requiredAbilityIndex,
                    preferredCandidateIndex,
                    allowExternalStock,
                    i -> !candidates.get(i).isEmpty(),
                    i -> hasInInventory(player, candidates.get(i), dryRunConsumed),
                    i -> findExternalSource(player, candidates.get(i)) != null);
            if (encoded > 0) {
                int idx = encoded - StructurePlacementDecisionHelper.CHOICE_INVENTORY_BASE;
                return Selection.inventory(candidates.get(idx), infos[idx]);
            }
            if (encoded < 0) {
                int idx = (-encoded) - StructurePlacementDecisionHelper.CHOICE_EXTERNAL_BASE;
                StructureItemSource source = findExternalSource(player, candidates.get(idx));
                if (source != null) {
                    return Selection.external(candidates.get(idx), infos[idx], source);
                }
            }
            return null;
        }

        int chosenIndex = StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                candidates.size(),
                preferredCandidateIndex,
                requiredAbilityIndex,
                i -> !candidates.get(i).isEmpty());
        if (chosenIndex >= 0) {
            return Selection.creative(candidates.get(chosenIndex), infos[chosenIndex]);
        }
        return null;
    }

    @Nullable
    static ItemStack representativeRequiredStack(@NotNull BlockInfo[] infos,
                                                 @NotNull List<ItemStack> candidates,
                                                 @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                                 @Nullable Map<String, Integer> channelValues,
                                                 @Nullable AbilityPlacementTracker abilityTracker) {
        return representativeRequiredStack(infos, candidates, matchedGroup, channelValues, abilityTracker, -1);
    }

    @Nullable
    static ItemStack representativeRequiredStack(@NotNull BlockInfo[] infos,
                                                 @NotNull List<ItemStack> candidates,
                                                 @Nullable StructureElementPreview.CandidateGroup matchedGroup,
                                                 @Nullable Map<String, Integer> channelValues,
                                                 @Nullable AbilityPlacementTracker abilityTracker,
                                                 int preferredIndexOverride) {
        int preferredCandidateIndex = preferredIndexOverride >= 0
                ? preferredIndexOverride
                : getPreferredCandidateIndex(matchedGroup, infos, channelValues);
        int requiredAbilityIndex = findRequiredAbilityCandidate(infos, abilityTracker, preferredCandidateIndex);
        int chosenIndex = StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                candidates.size(),
                preferredCandidateIndex,
                requiredAbilityIndex,
                i -> !candidates.get(i).isEmpty());
        return chosenIndex >= 0 ? one(candidates.get(chosenIndex)) : null;
    }

    @NotNull
    static BlockInfo[] filterPlaceable(@Nullable BlockInfo[] infos,
                                       @Nullable AbilityPlacementTracker abilityTracker) {
        if (infos == null) {
            return new BlockInfo[0];
        }
        return Arrays.stream(infos)
                .filter(info -> info != null)
                .filter(info -> info.getBlockState() != null)
                .filter(info -> info.getBlockState().getBlock() != Blocks.AIR)
                .filter(info -> abilityTracker == null || abilityTracker.canPlace(info))
                .toArray(BlockInfo[]::new);
    }

    static int countPlaceable(@Nullable BlockInfo[] infos) {
        if (infos == null) {
            return 0;
        }
        return (int) Arrays.stream(infos)
                .filter(info -> info != null)
                .filter(info -> info.getBlockState() != null)
                .filter(info -> info.getBlockState().getBlock() != Blocks.AIR)
                .count();
    }

    @NotNull
    static List<ItemStack> toItemStacks(@NotNull BlockInfo[] infos) {
        return Arrays.stream(infos)
                .map(StructurePlacementDecision::getStackForBlockInfo)
                .collect(Collectors.toList());
    }

    @NotNull
    static ItemStack getStackForBlockInfo(@Nullable BlockInfo info) {
        if (info == null || info.getBlockState() == null || info.getBlockState().getBlock() == null) {
            return ItemStack.EMPTY;
        }
        IBlockState blockState = info.getBlockState();
        MetaTileEntity metaTileEntity = info.getTileEntity() instanceof IGregTechTileEntity ?
                ((IGregTechTileEntity) info.getTileEntity()).getMetaTileEntity() : null;
        if (metaTileEntity != null) {
            return one(metaTileEntity.getStackForm());
        }
        Item item = Item.getItemFromBlock(blockState.getBlock());
        if (item == null) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, 1, blockState.getBlock().damageDropped(blockState));
    }

    static int getChannelCandidateIndex(@Nullable StructureElementPreview.CandidateGroup group,
                                        @Nullable BlockInfo[] infos,
                                        @Nullable Map<String, Integer> channelValues) {
        int preferredIndex = getPreferredCandidateIndex(group, infos, channelValues);
        if (preferredIndex >= 0) return preferredIndex;
        return 0;
    }

    static int getPlaceableCandidateIndex(@Nullable StructureElementPreview.CandidateGroup group,
                                          @Nullable BlockInfo[] infos,
                                          @Nullable Map<String, Integer> channelValues,
                                          @Nullable AbilityPlacementTracker abilityTracker) {
        if (infos == null || infos.length == 0) {
            return -1;
        }
        int preferredIndex = getPreferredCandidateIndex(group, infos, channelValues);
        int requiredAbilityIndex = findRequiredPlaceableAbilityCandidate(
                infos, abilityTracker, preferredIndex);
        return StructurePlacementDecisionHelper.selectPlaceableIndex(
                infos.length, preferredIndex, requiredAbilityIndex,
                i -> canPlaceCandidate(infos[i], abilityTracker));
    }

    static int getPreferredCandidateIndex(@Nullable StructureElementPreview.CandidateGroup group,
                                          @Nullable BlockInfo[] infos,
                                          @Nullable Map<String, Integer> channelValues) {
        int channelIndex = getPreferredChannelCandidateIndex(group, infos, channelValues);
        int defaultIndex = -1;
        if (channelIndex < 0 && group != null && infos != null && group.getDefaultCandidate() != null) {
            MetaTileEntity preferred = group.getDefaultCandidate().get();
            if (preferred != null) {
                for (int i = 0; i < infos.length; i++) {
                    BlockInfo info = infos[i];
                    if (info == null) continue;
                    TileEntity tileEntity = info.getTileEntity();
                    if (tileEntity instanceof IGregTechTileEntity gregTechTile) {
                        MetaTileEntity candidate = gregTechTile.getMetaTileEntity();
                        if (candidate != null && preferred.metaTileEntityId.equals(candidate.metaTileEntityId)) {
                            defaultIndex = i;
                            break;
                        }
                    }
                }
            }
        }
        return StructurePlacementDecisionHelper.selectPreferredIndex(channelIndex, defaultIndex);
    }

    static int getPreferredChannelCandidateIndex(@Nullable StructureElementPreview.CandidateGroup group,
                                                 @Nullable BlockInfo[] infos,
                                                 @Nullable Map<String, Integer> channelValues) {
        if (group == null || infos == null) {
            return -1;
        }
        return StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                infos.length, group.getChannelName(), channelValues);
    }

    private static int findRequiredAbilityCandidate(@NotNull BlockInfo[] infos,
                                                    @Nullable AbilityPlacementTracker abilityTracker,
                                                    int preferredCandidateIndex) {
        if (abilityTracker == null) return -1;
        return StructurePlacementDecisionHelper.findRequiredIndex(
                infos.length, preferredCandidateIndex,
                i -> infos[i] != null && abilityTracker.isStillRequired(infos[i]),
                i -> true);
    }

    private static int findRequiredPlaceableAbilityCandidate(@NotNull BlockInfo[] infos,
                                                             @Nullable AbilityPlacementTracker abilityTracker,
                                                             int preferredCandidateIndex) {
        if (abilityTracker == null) return -1;
        return StructurePlacementDecisionHelper.findRequiredIndex(
                infos.length, preferredCandidateIndex,
                i -> infos[i] != null && abilityTracker.isStillRequired(infos[i]),
                i -> infos[i] != null && abilityTracker.canPlace(infos[i]));
    }

    private static boolean canPlaceCandidate(@Nullable BlockInfo info,
                                             @Nullable AbilityPlacementTracker abilityTracker) {
        return info != null && (abilityTracker == null || isEmptyBlockInfo(info) || abilityTracker.canPlace(info));
    }

    private static boolean isEmptyBlockInfo(@NotNull BlockInfo info) {
        return info == BlockInfo.EMPTY
                || info.getBlockState() == null
                || info.getBlockState().getBlock() == Blocks.AIR;
    }

    @Nullable
    private static StructureItemSource findExternalSource(@NotNull EntityPlayer player,
                                                          @NotNull ItemStack candidate) {
        for (StructureItemSource source : StructureItemSourceRegistry.getSources()) {
            try {
                if (source.extract(player, candidate, true)) {
                    return source;
                }
            } catch (RuntimeException e) {
                GTLog.logger.error("External StructureItemSource {} threw during simulated extract of {} for {}",
                        source.getClass().getName(), candidate, player.getName(), e);
            }
        }
        return null;
    }

    private static boolean hasInInventory(@NotNull EntityPlayer player,
                                          @NotNull ItemStack candidate,
                                          @Nullable Object2IntMap<ItemStack> dryRunConsumed) {
        int alreadyReserved = dryRunConsumed == null ? 0 : dryRunConsumed.getInt(candidate);
        int available = 0;
        for (ItemStack itemStack : player.inventory.mainInventory) {
            if (itemMatches(candidate, itemStack)) {
                available += itemStack.getCount();
                if (available > alreadyReserved) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean takeFromInventory(@NotNull EntityPlayer player,
                                             @NotNull ItemStack candidate) {
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            ItemStack itemStack = player.inventory.mainInventory.get(i);
            if (itemMatches(candidate, itemStack)) {
                itemStack.shrink(1);
                if (itemStack.isEmpty()) {
                    player.inventory.mainInventory.set(i, ItemStack.EMPTY);
                }
                player.inventory.markDirty();
                return true;
            }
        }
        return false;
    }

    private static boolean itemMatches(@NotNull ItemStack expected,
                                       @Nullable ItemStack actual) {
        return !expected.isEmpty()
                && actual != null
                && !actual.isEmpty()
                && expected.isItemEqual(actual)
                && ItemStack.areItemStackTagsEqual(expected, actual);
    }

    @NotNull
    private static ItemStack one(@NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack copy = stack.copy();
        copy.setCount(1);
        return copy;
    }

    static final class Selection {

        @NotNull
        private final ItemStack requiredStack;
        @NotNull
        private final BlockInfo matchedInfo;
        @NotNull
        private final Source source;
        @Nullable
        private final StructureItemSource externalSource;

        private Selection(@NotNull ItemStack requiredStack,
                          @NotNull BlockInfo matchedInfo,
                          @NotNull Source source) {
            this(requiredStack, matchedInfo, source, null);
        }

        private Selection(@NotNull ItemStack requiredStack,
                          @NotNull BlockInfo matchedInfo,
                          @NotNull Source source,
                          @Nullable StructureItemSource externalSource) {
            this.requiredStack = one(requiredStack);
            this.matchedInfo = matchedInfo;
            this.source = source;
            this.externalSource = externalSource;
        }

        @NotNull
        static Selection creative(@NotNull ItemStack requiredStack,
                                  @NotNull BlockInfo matchedInfo) {
            return new Selection(requiredStack, matchedInfo, Source.CREATIVE);
        }

        @NotNull
        static Selection inventory(@NotNull ItemStack requiredStack,
                                   @NotNull BlockInfo matchedInfo) {
            return new Selection(requiredStack, matchedInfo, Source.INVENTORY);
        }

        @NotNull
        static Selection external(@NotNull ItemStack requiredStack,
                                  @NotNull BlockInfo matchedInfo,
                                  @NotNull StructureItemSource source) {
            return new Selection(requiredStack, matchedInfo, Source.EXTERNAL, source);
        }

        @NotNull
        ItemStack getRequiredStack() {
            return requiredStack.copy();
        }

        @NotNull
        BlockInfo getMatchedInfo() {
            return matchedInfo;
        }

        boolean consumesItem() {
            return source != Source.CREATIVE;
        }

        boolean consumesFromInventory() {
            return source == Source.INVENTORY;
        }

        boolean consume(@NotNull EntityPlayer player) {
            if (source == Source.CREATIVE) {
                return true;
            }
            if (source == Source.INVENTORY) {
                return takeFromInventory(player, requiredStack);
            }
            if (source == Source.EXTERNAL && externalSource != null) {
                try {
                    return externalSource.extract(player, requiredStack, false);
                } catch (RuntimeException e) {
                    GTLog.logger.error("External StructureItemSource {} threw during extract of {} for {}",
                            externalSource.getClass().getName(), requiredStack, player.getName(), e);
                    return false;
                }
            }
            return false;
        }
    }

    private enum Source {
        CREATIVE,
        INVENTORY,
        EXTERNAL
    }
}
