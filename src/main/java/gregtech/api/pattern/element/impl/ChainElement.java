package gregtech.api.pattern.element.impl;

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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Element that chains multiple alternative elements together (any may match).
 */
public class ChainElement implements IStructureElement<Object> {

    private final IStructureElement[] elements;

    public ChainElement(IStructureElement... elements) {
        Objects.requireNonNull(elements, "ChainElement elements must not be null");
        if (elements.length == 0) {
            throw new IllegalArgumentException("ChainElement requires at least one element");
        }
        this.elements = elements.clone();
        for (IStructureElement element : this.elements) {
            Objects.requireNonNull(element, "ChainElement element must not be null");
        }
    }

    /** @return the alternatives chained by this element (never null) */
    @NotNull
    public IStructureElement[] getElements() {
        return elements.clone();
    }

    @NotNull
    @Override
    public Set<StructureElementCapability> getCapabilities() {
        EnumSet<StructureElementCapability> capabilities =
                EnumSet.allOf(StructureElementCapability.class);
        for (IStructureElement element : elements) {
            capabilities.retainAll(element.getCapabilities());
        }
        return Collections.unmodifiableSet(capabilities);
    }

    @NotNull
    @Override
    public StructureIncrementalSupport getIncrementalSupport() {
        StructureIncrementalSupport support = StructureIncrementalSupport.TYPED_CONTRIBUTION;
        for (IStructureElement element : elements) {
            StructureIncrementalSupport childSupport = element.getIncrementalSupport();
            if (childSupport == StructureIncrementalSupport.OPAQUE) {
                return StructureIncrementalSupport.OPAQUE;
            }
            if (childSupport == StructureIncrementalSupport.MATCH_ONLY) {
                support = StructureIncrementalSupport.MATCH_ONLY;
            }
        }
        return support;
    }

    @NotNull
    @Override
    public Set<StructureDependency> getDependencies() {
        Set<StructureDependency> dependencies = new LinkedHashSet<>();
        for (IStructureElement element : elements) {
            dependencies.addAll(element.getDependencies());
        }
        return Collections.unmodifiableSet(dependencies);
    }

    @Override
    public boolean hasExplicitIncrementalContract() {
        for (IStructureElement element : elements) {
            if (!element.hasExplicitIncrementalContract()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        for (IStructureElement e : elements) {
            if (context.transaction(e::check)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean match(@NotNull StructureEvaluationContext<Object> context) {
        for (IStructureElement e : elements) {
            if (context.transaction(e::match)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public BlockInfo[] getCandidates() {
        List<BlockInfo> all = new ArrayList<>();
        for (IStructureElement e : elements) {
            BlockInfo[] c = e.getCandidates();
            if (c != null) {
                all.addAll(Arrays.asList(c));
            }
        }
        return all.toArray(new BlockInfo[0]);
    }

    @Override
    public BlockInfo[] getCandidates(@NotNull StructureEvaluationContext<Object> context) {
        List<BlockInfo> all = new ArrayList<>();
        for (IStructureElement e : elements) {
            BlockInfo[] c = context.probeValue(e::getCandidates);
            if (c != null) {
                all.addAll(Arrays.asList(c));
            }
        }
        return all.toArray(new BlockInfo[0]);
    }

    @NotNull
    @Override
    public StructureElementPreview getPreview() {
        StructureElementPreview.Builder builder = StructureElementPreview.builder();
        for (IStructureElement e : elements) {
            StructureElementPreview preview = e.getPreview();
            for (StructureElementPreview.CandidateGroup group : preview.getLimited()) {
                builder.limited(group);
            }
            for (StructureElementPreview.CandidateGroup group : preview.getCommon()) {
                builder.common(group);
            }
        }
        return builder.build();
    }

    @NotNull
    @Override
    public StructureElementPreview getPreview(@NotNull StructureEvaluationContext<Object> context) {
        StructureElementPreview.Builder builder = StructureElementPreview.builder();
        for (IStructureElement e : elements) {
            StructureElementPreview preview = context.probeValue(e::getPreview);
            for (StructureElementPreview.CandidateGroup group : preview.getLimited()) {
                builder.limited(group);
            }
            for (StructureElementPreview.CandidateGroup group : preview.getCommon()) {
                builder.common(group);
            }
        }
        return builder.build();
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player) {
        for (IStructureElement e : elements) {
            if (context.transaction(childContext ->
                    e.placeBlock(childContext, player))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player,
                              @NotNull ItemStack matchedStack) {
        for (IStructureElement e : elements) {
            if (context.transaction(childContext ->
                    e.placeBlock(childContext, player, matchedStack))) {
                return true;
            }
        }
        return false;
    }

    @NotNull
    @Override
    public PlaceResult survivalPlaceBlock(@NotNull StructureEvaluationContext<Object> context,
                                          @NotNull ItemStack trigger,
                                          @NotNull AutoPlaceEnvironment env) {
        for (IStructureElement e : elements) {
            if (context.probe(e::check)) {
                return PlaceResult.SKIP;
            }
        }
        boolean allContinue = true;
        for (IStructureElement e : elements) {
            PlaceResult result = context.transactionValue(
                    childContext -> e.survivalPlaceBlock(childContext, trigger, env),
                    ChainElement::isCommittedSurvivalResult);
            if (result == PlaceResult.REJECT_CONTINUE) {
                continue;
            }
            if (result == PlaceResult.REJECT) {
                allContinue = false;
                continue;
            }
            return result;
        }
        return allContinue ? PlaceResult.REJECT_CONTINUE : PlaceResult.REJECT;
    }

    private static boolean isCommittedSurvivalResult(@NotNull PlaceResult result) {
        return result != PlaceResult.REJECT_CONTINUE && result != PlaceResult.REJECT;
    }

    @NotNull
    @Override
    public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<Object> context) {
        for (IStructureElement e : elements) {
            StructureHintRenderResult result = context.probeValue(e::spawnHintWithResult);
            if (result.rendered() || result.failed()) {
                return result;
            }
        }
        return StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT);
    }

    @NotNull
    @Override
    public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<Object> context,
                                                         @NotNull ItemStack trigger) {
        for (IStructureElement e : elements) {
            StructureHintRenderResult result = context.probeValue(probeContext ->
                    e.spawnHintWithResult(probeContext, trigger));
            if (result.rendered() || result.failed()) {
                return result;
            }
        }
        return StructureHintRenderResult.skipped(StructureHintRenderResult.Source.TRIGGER);
    }

    @Override
    public int getMinGlobalCount() {
        int max = 0;
        for (IStructureElement e : elements) {
            max = Math.max(max, e.getMinGlobalCount());
        }
        return max;
    }

    @Override
    public int getMaxGlobalCount() {
        for (IStructureElement e : elements) {
            if (e.getMaxGlobalCount() == -1) {
                return -1;
            }
        }
        int max = 0;
        for (IStructureElement e : elements) {
            max = Math.max(max, e.getMaxGlobalCount());
        }
        return max;
    }

    @Override
    public int getMinLayerCount() {
        int max = 0;
        for (IStructureElement e : elements) {
            max = Math.max(max, e.getMinLayerCount());
        }
        return max;
    }

    @Override
    public int getMaxLayerCount() {
        for (IStructureElement e : elements) {
            if (e.getMaxLayerCount() == -1) {
                return -1;
            }
        }
        int max = 0;
        for (IStructureElement e : elements) {
            max = Math.max(max, e.getMaxLayerCount());
        }
        return max;
    }

    @Override
    public boolean isCenter() {
        for (IStructureElement e : elements) {
            if (e.isCenter()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void addTooltip(List<String> tooltip) {
        for (IStructureElement e : elements) {
            e.addTooltip(tooltip);
        }
    }

    @Override
    public void addPreviewTooltip(@NotNull List<String> tooltip) {
        for (IStructureElement e : elements) {
            e.addPreviewTooltip(tooltip);
        }
    }

    @Nullable
    @Override
    public List<String> getDescription(@Nullable Object context) {
        Set<String> descriptions = new LinkedHashSet<>();
        for (IStructureElement e : elements) {
            List<String> desc = e.getDescription(context);
            if (desc != null) {
                descriptions.addAll(desc);
            }
        }
        return descriptions.isEmpty() ? null : new ArrayList<>(descriptions);
    }

    @Override
    public void collectRequirements(@NotNull StructureEvaluationContext<Object> context) {
        for (IStructureElement e : elements) {
            e.collectRequirements(context);
        }
    }
}
