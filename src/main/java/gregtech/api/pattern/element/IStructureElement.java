package gregtech.api.pattern.element;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.PieceTemplateCompiler;
import gregtech.api.pattern.StructureDependency;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureHintRenderResult;
import gregtech.api.pattern.StructureIncrementalSupport;
import gregtech.api.util.BlockInfo;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Single-position matching rule for structure elements.
 * Each element defines how a single position in a structure piece is matched,
 * previewed, and auto-built.
 *
 * <p>This interface is the single canonical concept for cell-level matching
 * in the StructureDefinition path.
 */
public interface IStructureElement<T> {

    /**
     * Operations this element can execute safely. Snapshot matching is opt-in
     * because tile-entity reads and opaque side effects are not thread-safe by
     * default.
     */
    @NotNull
    default Set<StructureElementCapability> getCapabilities() {
        return StructureElementCapability.standard();
    }

    default boolean supports(@NotNull StructureElementCapability capability) {
        return getCapabilities().contains(capability);
    }

    /**
     * Whether this element can participate in contribution-aware evaluation.
     * Elements with side effects or hidden inputs should report opaque support.
     */
    @NotNull
    StructureIncrementalSupport getIncrementalSupport();

    /**
     * Typed inputs that can affect this element's match or contribution result.
     *
     * <p>Direct elements that read previously formed piece metadata, controller
     * mode, configured channels, upgrades, or other non-block state must declare
     * those inputs here.
     */
    @NotNull
    Set<StructureDependency> getDependencies();

    /**
     * Whether this direct element explicitly declares its incremental support
     * and typed dependencies. Every direct element must provide this contract.
     */
    @ApiStatus.Internal
    boolean hasExplicitIncrementalContract();

    /**
     * Low-level runtime check entry. Compiled templates call
     * {@link #match(StructureEvaluationContext)} for normal formation matching;
     * direct callers can use this method when they intentionally need a check
     * without deferred requirement collection.
     */
    boolean check(@NotNull StructureEvaluationContext<T> context);

    /**
     * Canonical runtime match entry for one structure cell. The default
     * preserves the existing contract by collecting requirements before the
     * element check; composite elements may override this to make requirement
     * collection branch-local.
     */
    default boolean match(@NotNull StructureEvaluationContext<T> context) {
        collectRequirements(context);
        return check(context);
    }

    /**
     * Get the candidate blocks for preview and auto-build.
     *
     * @return array of candidate BlockInfo, or empty array if not applicable
     */
    BlockInfo[] getCandidates();

    /**
     * Canonical candidate entry for preview and both build modes.
     */
    default BlockInfo[] getCandidates(@NotNull StructureEvaluationContext<T> context) {
        return getCandidates();
    }

    /**
     * Direct preview/build metadata for this element.
     *
     * <p>New elements should override this when candidate selection needs
     * channel preferences, preview counts, default candidates, or count-limited
     * candidate groups. The default exposes {@link #getCandidates()} as one
     * common group.
     */
    @NotNull
    default StructureElementPreview getPreview() {
        return StructureElementPreview.of(this::getCandidates);
    }

    /**
     * Context-aware direct preview/build metadata.
     */
    @NotNull
    default StructureElementPreview getPreview(@NotNull StructureEvaluationContext<T> context) {
        return getPreview();
    }

    /**
     * Return candidate item stacks for survival construction. The default maps
     * block candidates to their dropped item form and is intentionally advisory:
     * specialised elements can still accept/place blocks not represented here.
     */
    @Nullable
    default BlocksToPlace getBlocksToPlace(@NotNull StructureEvaluationContext<T> context,
                                           @NotNull ItemStack trigger,
                                           @NotNull AutoPlaceEnvironment env) {
        BlockInfo[] candidates = getCandidates(context);
        if (candidates == null || candidates.length == 0) {
            return null;
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockInfo info : candidates) {
            if (info == null) {
                continue;
            }
            if (info.getTileEntity() instanceof IGregTechTileEntity holder) {
                MetaTileEntity mte = holder.getMetaTileEntity();
                if (mte != null) {
                    ItemStack form = mte.getStackForm();
                    if (form != null && !form.isEmpty()) {
                        stacks.add(form);
                    }
                    continue;
                }
            }
            IBlockState state = info.getBlockState();
            if (state == null || state.getBlock() == null) {
                continue;
            }
            Block block = state.getBlock();
            Item item = Item.getItemFromBlock(block);
            if (item == null || item == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(item, 1, block.damageDropped(state));
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        return stacks.isEmpty() ? null : BlocksToPlace.create(stacks);
    }

    /**
     * Canonical placement entry. The operation in the evaluation context
     * distinguishes creative and survival construction.
     */
    default boolean placeBlock(@NotNull StructureEvaluationContext<T> context,
                               @NotNull EntityPlayer player) {
        return false;
    }

    /**
     * Variant-aware placement entry invoked by survival auto-placement once a specific
     * candidate stack has been matched in the item source.
     */
    default boolean placeBlock(@NotNull StructureEvaluationContext<T> context,
                               @NotNull EntityPlayer player,
                               @NotNull ItemStack matchedStack) {
        return placeBlock(context, player);
    }

    /**
     * Survival construction entry point. This mirrors StructureLib's richer
     * placement result contract while keeping the old boolean creative placement
     * hook available for existing elements.
     */
    @NotNull
    default PlaceResult survivalPlaceBlock(@NotNull StructureEvaluationContext<T> context,
                                           @NotNull ItemStack trigger,
                                           @NotNull AutoPlaceEnvironment env) {
        if (context.probe(this::check)) {
            return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                    true, false, false, false, false, false));
        }

        BlocksToPlace blocksToPlace = context.probeValue(probeContext ->
                getBlocksToPlace(probeContext, trigger, env));
        IItemSource source = env.getSource();
        EntityPlayer actor = env.getActor();
        if (blocksToPlace == null || source == null || actor == null) {
            return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                    false, blocksToPlace != null, source != null && actor != null, false, false, false));
        }

        if (blocksToPlace.getStacks() == null) {
            ItemStack taken = source.takeOne(blocksToPlace.getPredicate(), true);
            if (taken == null || taken.isEmpty()) {
                return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                        false, true, true, false, false, false));
            }
            boolean placed = placeBlock(context, actor, taken);
            if (!placed) {
                return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                        false, true, true, true, false, false));
            }
            ItemStack consumed = source.takeOne(blocksToPlace.getPredicate(), false);
            return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                    false, true, true, true, true, consumed != null && !consumed.isEmpty()));
        }

        List<ItemStack> validStacks = StructureElementLogicHelper.filterNonNullNonEmpty(
                blocksToPlace.getStacks(), ItemStack::isEmpty);
        for (ItemStack stack : validStacks) {
            ItemStack one = stack.copy();
            one.setCount(1);
            if (!source.takeOne(one, true)) continue;
            boolean placed = placeBlock(context, actor, one);
            if (!placed) {
                return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                        false, true, true, true, false, false));
            }
            boolean consumed = source.takeOne(one, false);
            return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                    false, true, true, true, true, consumed));
        }
        return toPlaceResult(StructureElementLogicHelper.resolveSurvivalStep(
                false, true, true, false, false, false));
    }

    static PlaceResult toPlaceResult(int stepCode) {
        if (stepCode == StructureElementLogicHelper.SURVIVAL_SKIP) {
            return PlaceResult.SKIP;
        }
        if (stepCode == StructureElementLogicHelper.SURVIVAL_REJECT_CONTINUE) {
            return PlaceResult.REJECT_CONTINUE;
        }
        if (stepCode == StructureElementLogicHelper.SURVIVAL_ACCEPT) {
            return PlaceResult.ACCEPT;
        }
        return PlaceResult.REJECT;
    }

    /**
     * Canonical hint entry.
     */
    default void spawnHint(@NotNull StructureEvaluationContext<T> context) {
        spawnHintWithResult(context);
    }

    /**
     * Trigger-aware hint entry with an explicit rendering outcome.
     */
    @NotNull
    default StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<T> context,
                                                          @NotNull ItemStack trigger) {
        return spawnHintWithResult(context);
    }

    /**
     * Canonical hint entry with an explicit rendering outcome.
     */
    @NotNull
    default StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<T> context) {
        return StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT);
    }

    /**
     * Human-readable accepted block descriptions for diagnostics.
     */
    @Nullable
    default List<String> getDescription(@Nullable T context) {
        return null;
    }

    /**
     * Register deferred requirements for this element before the current cell is
     * matched. Runtime side effects still belong in {@link #check(StructureEvaluationContext)}.
     */
    default void collectRequirements(@NotNull StructureEvaluationContext<T> context) {}

    /**
     * Compile this declaration to the immutable element executed by templates.
     */
    @NotNull
    default CompiledStructureElement<T> compile() {
        return CompiledStructureElement.compile(this);
    }

    /** Minimum global count for this element (0 = no minimum). */
    default int getMinGlobalCount() {
        return 0;
    }

    /** Maximum global count for this element (-1 = no maximum). */
    default int getMaxGlobalCount() {
        return -1;
    }

    /** Minimum per-layer count for this element (0 = no minimum). */
    default int getMinLayerCount() {
        return 0;
    }

    /** Maximum per-layer count for this element (-1 = no maximum). */
    default int getMaxLayerCount() {
        return -1;
    }

    /** Whether this element marks the controller center position. */
    default boolean isCenter() {
        return false;
    }

    /** Add tooltip lines for this element. */
    default void addTooltip(List<String> tooltip) {}

    /** Return this element wrapped with preview tooltip lines. */
    @NotNull
    default IStructureElement<T> addTooltips(String... tips) {
        return ElementUtility.withTooltips(this, tips);
    }

    /** Return this element wrapped with one preview tooltip line. */
    @NotNull
    default IStructureElement<T> addTooltip(String tip) {
        return addTooltips(tip);
    }

    /** Return this element wrapped with one preview tooltip line and simple textual arguments. */
    @NotNull
    default IStructureElement<T> addTooltip(String tip, Object... args) {
        return addTooltip(StructureElementLogicHelper.formatTooltipLine(tip, args));
    }

    /**
     * Direct tooltip entry for preview/projector/tooling surfaces.
     *
     * <p>This is the preferred entry for attaching tooltip text to preview
     * metadata. The default delegates to {@link #addTooltip(List)}.
     */
    default void addPreviewTooltip(@NotNull List<String> tooltip) {
        addTooltip(tooltip);
    }

    /**
     * Register this element into a {@link PieceTemplateCompiler} under the
     * given symbol.
     *
     * @param symbol    the single-character symbol this element was bound to
     * @param compiler  the target template compiler (in build state)
     */
    default void applyTo(@NotNull String symbol, @NotNull PieceTemplateCompiler compiler) {
        compiler.whereElement(symbol, this);
    }

    default IStructureElementNoPlacement<T> noPlacement() {
        return new IStructureElementNoPlacement<T>() {
            @Override
            public boolean check(@NotNull StructureEvaluationContext<T> context) {
                return IStructureElement.this.check(context);
            }

            @Override
            public boolean match(@NotNull StructureEvaluationContext<T> context) {
                return IStructureElement.this.match(context);
            }

            @Override
            public BlockInfo[] getCandidates() {
                return IStructureElement.this.getCandidates();
            }

            @Override
            public BlockInfo[] getCandidates(@NotNull StructureEvaluationContext<T> context) {
                return context.probeValue(probeContext ->
                        IStructureElement.this.getCandidates(probeContext));
            }

            @NotNull
            @Override
            public StructureElementPreview getPreview() {
                return IStructureElement.this.getPreview();
            }

            @NotNull
            @Override
            public StructureElementPreview getPreview(@NotNull StructureEvaluationContext<T> context) {
                return context.probeValue(probeContext ->
                        IStructureElement.this.getPreview(probeContext));
            }

            @NotNull
            @Override
            public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<T> context,
                                                                 @NotNull ItemStack trigger) {
                return context.probeValue(probeContext ->
                        IStructureElement.this.spawnHintWithResult(probeContext, trigger));
            }

            @Override
            public void spawnHint(@NotNull StructureEvaluationContext<T> context) {
                spawnHintWithResult(context);
            }

            @NotNull
            @Override
            public StructureHintRenderResult spawnHintWithResult(@NotNull StructureEvaluationContext<T> context) {
                return context.probeValue(IStructureElement.this::spawnHintWithResult);
            }

            @Nullable
            @Override
            public List<String> getDescription(@Nullable T context) {
                return IStructureElement.this.getDescription(context);
            }

            @Override
            public void addTooltip(List<String> tooltip) {
                IStructureElement.this.addTooltip(tooltip);
            }

            @Override
            public void addPreviewTooltip(@NotNull List<String> tooltip) {
                IStructureElement.this.addPreviewTooltip(tooltip);
            }

            @Override
            public int getMinGlobalCount() {
                return IStructureElement.this.getMinGlobalCount();
            }

            @Override
            public int getMaxGlobalCount() {
                return IStructureElement.this.getMaxGlobalCount();
            }

            @Override
            public int getMinLayerCount() {
                return IStructureElement.this.getMinLayerCount();
            }

            @Override
            public int getMaxLayerCount() {
                return IStructureElement.this.getMaxLayerCount();
            }

            @Override
            public boolean isCenter() {
                return IStructureElement.this.isCenter();
            }

            @Override
            public void collectRequirements(@NotNull StructureEvaluationContext<T> context) {
                IStructureElement.this.collectRequirements(context);
            }

            @NotNull
            @Override
            public Set<StructureElementCapability> getCapabilities() {
                return StructureElementCapability.withoutPlacement(
                        IStructureElement.this.getCapabilities());
            }

            @NotNull
            @Override
            public StructureIncrementalSupport getIncrementalSupport() {
                return IStructureElement.this.getIncrementalSupport();
            }

            @NotNull
            @Override
            public Set<StructureDependency> getDependencies() {
                Set<StructureDependency> dependencies = IStructureElement.this.getDependencies();
                if (dependencies.isEmpty()) {
                    return Collections.emptySet();
                }
                return Collections.unmodifiableSet(new LinkedHashSet<>(dependencies));
            }

            @Override
            public boolean hasExplicitIncrementalContract() {
                return IStructureElement.this.hasExplicitIncrementalContract();
            }
        };
    }

    enum PlaceResult {
        /** The position is already valid; no placement needed. */
        SKIP,
        /** This element tried and failed; callers should usually surface an error. */
        REJECT,
        /** This element cannot handle placement but another fallback may. */
        REJECT_CONTINUE,
        /** Autoplace should pause and retry next tick/pass. */
        STOP,
        /** One block was placed successfully. */
        ACCEPT,
        /** One block was placed successfully and autoplace should pause. */
        ACCEPT_STOP
    }

    final class BlocksToPlace {

        public static final BlocksToPlace EMPTY = create();

        private final Predicate<ItemStack> predicate;

        @Nullable
        private final Iterable<ItemStack> stacks;

        public static BlocksToPlace create(ItemStack... stacks) {
            if (stacks == null || stacks.length == 0) {
                return new BlocksToPlace(stack -> false, Collections.emptyList());
            }
            List<ItemStack> copies = new ArrayList<>(stacks.length);
            for (ItemStack stack : stacks) {
                if (stack != null && !stack.isEmpty()) {
                    copies.add(stack.copy());
                }
            }
            return create(copies);
        }

        public static BlocksToPlace create(@NotNull Iterable<ItemStack> stacks) {
            List<ItemStack> copies = new ArrayList<>();
            for (ItemStack stack : stacks) {
                if (stack != null && !stack.isEmpty()) {
                    copies.add(stack.copy());
                }
            }
            List<ItemStack> snapshot = Collections.unmodifiableList(copies);
            return new BlocksToPlace(stack -> {
                if (stack == null || stack.isEmpty()) {
                    return false;
                }
                for (ItemStack candidate : snapshot) {
                    if (itemStacksEqual(candidate, stack)) {
                        return true;
                    }
                }
                return false;
            }, snapshot);
        }

        public static BlocksToPlace create(@NotNull Predicate<ItemStack> predicate) {
            return new BlocksToPlace(predicate, null);
        }

        private BlocksToPlace(@NotNull Predicate<ItemStack> predicate,
                              @Nullable Iterable<ItemStack> stacks) {
            this.predicate = predicate;
            this.stacks = stacks;
        }

        @NotNull
        public Predicate<ItemStack> getPredicate() {
            return predicate;
        }

        @Nullable
        public Iterable<ItemStack> getStacks() {
            return stacks;
        }

        private static boolean itemStacksEqual(@Nullable ItemStack expected, @Nullable ItemStack actual) {
            if (expected == null || expected.isEmpty() || actual == null || actual.isEmpty()) {
                return false;
            }
            return ItemStack.areItemsEqual(expected, actual)
                    && ItemStack.areItemStackTagsEqual(expected, actual);
        }
    }

    static Consumer<ITextComponent> playerChatter(@Nullable EntityPlayer player) {
        if (player == null) {
            return component -> {};
        }
        return component -> player.sendMessage(component == null ? new TextComponentString("") : component);
    }
}
