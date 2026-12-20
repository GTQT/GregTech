package gregtech.api.pattern.element.impl;

import gregtech.api.block.VariantActiveBlock;
import gregtech.api.pattern.CountLimitError;
import gregtech.api.pattern.PatternStringError;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureMatchCollector;
import gregtech.api.pattern.casing.ICasing;
import gregtech.api.pattern.casing.ICasingGroup;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Direct element for a declarative tiered casing group.
 */
public final class TieredCasingElement implements ITypedStructureElement<Object> {

    private static final String TIER_MISMATCH_ERROR =
            "gregtech.multiblock.pattern.error.casing_tier_mismatch";

    private final Map<IBlockState, ICasing> casings = new LinkedHashMap<>();
    private final String channelName;
    private final boolean requiresUniformTier;
    private final int minGlobalCount;
    private final int maxGlobalCount;
    private final StructureElementPreview preview;

    public TieredCasingElement(@NotNull ICasingGroup group, @NotNull String channelName) {
        this(group, channelName, 0, -1);
    }

    public TieredCasingElement(@NotNull ICasingGroup group, @NotNull String channelName,
                               int minGlobalCount, int maxGlobalCount) {
        Objects.requireNonNull(group, "group must not be null");
        Objects.requireNonNull(channelName, "channelName must not be null");
        ElementCountPolicyHelper.validateCountBounds(minGlobalCount, maxGlobalCount, "TieredCasingElement");
        for (ICasing casing : group.getCasings()) {
            casings.put(casing.getBlockState(), casing);
        }
        this.channelName = channelName;
        this.requiresUniformTier = group.requiresUniformTier();
        this.minGlobalCount = ElementCountPolicyHelper.normalizeMinCount(minGlobalCount);
        this.maxGlobalCount = maxGlobalCount;
        StructureElementPreview.CandidateGroup.Builder groupBuilder =
                StructureElementPreview.CandidateGroup.builder(this::getCandidates)
                        .channel(channelName);
        boolean hasCountConstraint = this.minGlobalCount > 0 || this.maxGlobalCount >= 0;
        if (hasCountConstraint) {
            groupBuilder.global(this.minGlobalCount, this.maxGlobalCount);
        }

        StructureElementPreview.Builder previewBuilder = StructureElementPreview.builder();
        if (hasCountConstraint) {
            previewBuilder.limited(groupBuilder.build());
        } else {
            previewBuilder.common(groupBuilder.build());
        }
        this.preview = previewBuilder.build();
    }

    @Override
    public Set<StructureElementCapability> getCapabilities() {
        return StructureElementCapability.snapshotSafe();
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        ICasing matched = casings.get(context.getBlockState());
        if (matched == null) {
            return false;
        }

        return context.transaction(transactionContext -> {
            StructureMatchCollector collector = transactionContext.getCollector();
            if (transactionContext.getBlockState().getBlock() instanceof VariantActiveBlock) {
                collector.recordVariantActiveBlock(transactionContext.getPos());
            }
            if (!collector.recordChannelAggregate(channelName, matched, requiresUniformTier)) {
                transactionContext.setError(new PatternStringError(TIER_MISMATCH_ERROR));
                return false;
            }
            if (matched.isTiered()) {
                collector.recordChannelValue(channelName, matched.getTier(), requiresUniformTier);
            }
            if (!collector.recordCount(this)) {
                transactionContext.setError(new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxGlobalCount));
                return false;
            }
            return true;
        });
    }

    @Override
    public BlockInfo[] getCandidates() {
        return casings.keySet().stream()
                .map(state -> new BlockInfo(state, null))
                .toArray(BlockInfo[]::new);
    }

    @Override
    public StructureElementPreview getPreview() {
        return preview;
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player) {
        return placeBlock(context, player, ItemStack.EMPTY);
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player,
                              @NotNull ItemStack matchedStack) {
        World world = context.getWorld();
        if (world == null || !world.isBlockLoaded(context.getPos(), false)) {
            return false;
        }
        BlockInfo[] candidates = getCandidates();
        if (candidates.length == 0 || candidates[0] == null || candidates[0].getBlockState() == null) {
            return false;
        }
        IBlockState chosen = candidates[0].getBlockState();
        if (!matchedStack.isEmpty()) {
            for (IBlockState state : casings.keySet()) {
                Item item = Item.getItemFromBlock(state.getBlock());
                if (item != null && ItemStack.areItemsEqual(
                        new ItemStack(item, 1, state.getBlock().damageDropped(state)), matchedStack)) {
                    chosen = state;
                    break;
                }
            }
        }
        return world.setBlockState(context.getPos(), chosen);
    }

    @Override
    public int getMinGlobalCount() {
        return minGlobalCount;
    }

    @Override
    public int getMaxGlobalCount() {
        return maxGlobalCount;
    }

    @Override
    public void collectRequirements(@NotNull StructureEvaluationContext<Object> context) {
        context.getCollector().declareCount(
                this, minGlobalCount, maxGlobalCount,
                () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minGlobalCount),
                () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxGlobalCount));
    }
}
