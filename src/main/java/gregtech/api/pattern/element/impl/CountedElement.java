package gregtech.api.pattern.element.impl;

import gregtech.api.pattern.CountLimitError;
import gregtech.api.pattern.StructureDependency;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureHintRenderResult;
import gregtech.api.pattern.StructureIncrementalSupport;
import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * V3 wrapper that applies count and preview limits to any structure element.
 */
public final class CountedElement implements IStructureElement<Object> {

    private final IStructureElement delegate;
    private final int minGlobalCount;
    private final int maxGlobalCount;
    private final int minLayerCount;
    private final int maxLayerCount;
    private final int previewCount;
    @Nullable
    private volatile StructureElementPreview cachedDelegatePreview;
    @Nullable
    private volatile StructureElementPreview cachedLimitedPreview;

    public CountedElement(@NotNull IStructureElement delegate,
                          int minGlobalCount, int maxGlobalCount,
                          int minLayerCount, int maxLayerCount,
                          int previewCount) {
        this.delegate = Objects.requireNonNull(delegate, "CountedElement delegate must not be null");
        ElementCountPolicyHelper.validateCountBounds(minGlobalCount, maxGlobalCount, "CountedElement global");
        ElementCountPolicyHelper.validateCountBounds(minLayerCount, maxLayerCount, "CountedElement layer");
        this.minGlobalCount = ElementCountPolicyHelper.normalizeMinCount(minGlobalCount);
        this.maxGlobalCount = maxGlobalCount;
        this.minLayerCount = ElementCountPolicyHelper.normalizeMinCount(minLayerCount);
        this.maxLayerCount = maxLayerCount;
        this.previewCount = previewCount;
    }

    @NotNull
    @Override
    public Set<StructureElementCapability> getCapabilities() {
        return delegate.getCapabilities();
    }

    /** @return the wrapped element */
    @NotNull
    public IStructureElement getDelegate() {
        return delegate;
    }

    @NotNull
    @Override
    public StructureIncrementalSupport getIncrementalSupport() {
        return delegate.getIncrementalSupport();
    }

    @NotNull
    @Override
    public Set<StructureDependency> getDependencies() {
        return delegate.getDependencies();
    }

    @Override
    public boolean hasExplicitIncrementalContract() {
        return delegate.hasExplicitIncrementalContract();
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        return context.transaction(transactionContext ->
                delegate.check(transactionContext) && recordCount(transactionContext));
    }

    @Override
    public boolean match(@NotNull StructureEvaluationContext<Object> context) {
        if (hasGlobalLimit()) {
            context.getCollector().declareCount(
                    this,
                    minGlobalCount,
                    maxGlobalCount,
                    () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minGlobalCount),
                    () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxGlobalCount));
        }
        return context.transaction(transactionContext ->
                delegate.match(transactionContext) && recordCount(transactionContext));
    }

    private boolean recordCount(@NotNull StructureEvaluationContext<Object> context) {
        if (!hasGlobalLimit()) {
            return true;
        }
        if (!context.getCollector().recordCount(this)) {
            context.setError(new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxGlobalCount));
            return false;
        }
        return true;
    }

    private boolean hasGlobalLimit() {
        return minGlobalCount > 0 || maxGlobalCount >= 0;
    }

    @Override
    public BlockInfo[] getCandidates() {
        return delegate.getCandidates();
    }

    @Override
    public BlockInfo[] getCandidates(@NotNull StructureEvaluationContext<Object> context) {
        return delegate.getCandidates(context);
    }

    @NotNull
    @Override
    public StructureElementPreview getPreview() {
        return getOrBuildPreview(delegate.getPreview());
    }

    @NotNull
    @Override
    public StructureElementPreview getPreview(@NotNull StructureEvaluationContext<Object> context) {
        StructureElementPreview preview = context.probeValue(delegate::getPreview);
        return getOrBuildPreview(preview);
    }

    @NotNull
    private StructureElementPreview getOrBuildPreview(@NotNull StructureElementPreview preview) {
        if (!hasAnyLimit()) {
            return preview;
        }
        if (cachedDelegatePreview == preview && cachedLimitedPreview != null) {
            return cachedLimitedPreview;
        }
        StructureElementPreview built = limitedPreview(preview);
        cachedDelegatePreview = preview;
        cachedLimitedPreview = built;
        return built;
    }

    @NotNull
    private StructureElementPreview limitedPreview(StructureElementPreview preview) {
        StructureElementPreview.Builder builder = StructureElementPreview.builder();
        boolean hasDelegateGroups = !preview.getLimited().isEmpty() || !preview.getCommon().isEmpty();
        if (!hasDelegateGroups) {
            builder.limited(applyCountLimits(StructureElementPreview.CandidateGroup.builder(this::getCandidates)).build());
            return builder.build();
        }
        for (StructureElementPreview.CandidateGroup delegateGroup : preview.getLimited()) {
            builder.limited(wrapGroupWithLimits(delegateGroup));
        }
        for (StructureElementPreview.CandidateGroup delegateGroup : preview.getCommon()) {
            builder.limited(wrapGroupWithLimits(delegateGroup));
        }
        return builder.build();
    }

    @NotNull
    private StructureElementPreview.CandidateGroup wrapGroupWithLimits(
            @NotNull StructureElementPreview.CandidateGroup delegateGroup) {
        StructureElementPreview.CandidateGroup.Builder group =
                StructureElementPreview.CandidateGroup.builder(delegateGroup::getCandidates)
                        .channel(delegateGroup.getChannelName())
                        .abilities(delegateGroup.getAbilities())
                        .defaultCandidate(delegateGroup.getDefaultCandidate())
                        .candidateStates(delegateGroup::getCandidateStates)
                        .itemCandidates(delegateGroup::getItemCandidates)
                        .tooltip(delegateGroup::getTooltip);
        return applyCountLimits(group).build();
    }

    @NotNull
    private StructureElementPreview.CandidateGroup.Builder applyCountLimits(
            @NotNull StructureElementPreview.CandidateGroup.Builder group) {
        if (hasGlobalLimit()) {
            group.global(minGlobalCount, maxGlobalCount);
        }
        if (hasLayerLimit()) {
            group.layer(minLayerCount, maxLayerCount);
        }
        if (previewCount >= 0) {
            group.previewCount(previewCount);
        }
        return group;
    }

    private boolean hasAnyLimit() {
        return hasGlobalLimit() || hasLayerLimit() || previewCount >= 0;
    }

    private boolean hasLayerLimit() {
        return minLayerCount > 0 || maxLayerCount >= 0;
    }

    @Nullable
    @Override
    public BlocksToPlace getBlocksToPlace(@NotNull StructureEvaluationContext<Object> context,
                                          @NotNull ItemStack trigger,
                                          @NotNull AutoPlaceEnvironment env) {
        return delegate.getBlocksToPlace(context, trigger, env);
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player) {
        return delegate.placeBlock(context, player);
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player,
                              @NotNull ItemStack matchedStack) {
        return delegate.placeBlock(context, player, matchedStack);
    }

    @NotNull
    @Override
    public PlaceResult survivalPlaceBlock(@NotNull StructureEvaluationContext<Object> context,
                                          @NotNull ItemStack trigger,
                                          @NotNull AutoPlaceEnvironment env) {
        return delegate.survivalPlaceBlock(context, trigger, env);
    }

    @NotNull
    @Override
    public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<Object> context,
                                                         @NotNull ItemStack trigger) {
        return delegate.spawnHintWithResult(context, trigger);
    }

    @NotNull
    @Override
    public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<Object> context) {
        return delegate.spawnHintWithResult(context);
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
    public int getMinLayerCount() {
        return minLayerCount;
    }

    @Override
    public int getMaxLayerCount() {
        return maxLayerCount;
    }

    @Override
    public boolean isCenter() {
        return delegate.isCenter();
    }

    @Override
    public void addTooltip(List<String> tooltip) {
        delegate.addTooltip(tooltip);
    }

    @Override
    public void addPreviewTooltip(@NotNull List<String> tooltip) {
        delegate.addPreviewTooltip(tooltip);
    }

    @Nullable
    @Override
    public List<String> getDescription(@Nullable Object context) {
        return delegate.getDescription(context);
    }

    @Override
    public void collectRequirements(@NotNull StructureEvaluationContext<Object> context) {
        delegate.collectRequirements(context);
        if (hasGlobalLimit()) {
            context.getCollector().declareCount(
                    this,
                    minGlobalCount,
                    maxGlobalCount,
                    () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minGlobalCount),
                    () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxGlobalCount));
        }
    }
}
