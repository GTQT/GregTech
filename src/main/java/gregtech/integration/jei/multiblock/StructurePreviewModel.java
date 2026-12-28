package gregtech.integration.jei.multiblock;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.AbilityGroupLimit;
import gregtech.api.pattern.AbilityPlacementTracker;
import gregtech.api.pattern.MultiPiecePattern;
import gregtech.api.pattern.RepeatGroupPiece;
import gregtech.api.pattern.StructureCellOverrides;
import gregtech.api.pattern.StructureElementPreviewEntry;
import gregtech.api.pattern.StructurePiece;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.StructureElementPreview.CandidateGroup;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.PostUhvVisibility;
import gregtech.client.renderer.scene.StructurePreviewRenderer;
import gregtech.integration.jei.multiblock.MultiblockInfoRecipeWrapper.AbilityCountControl;
import gregtech.integration.jei.multiblock.MultiblockInfoRecipeWrapper.CandidateChoice;
import gregtech.integration.jei.multiblock.MultiblockInfoRecipeWrapper.PreviewCandidate;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.client.util.ITooltipFlag.TooltipFlags;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.google.common.collect.Iterables;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenCustomHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * Holds non-GL multiblock preview state: channels, ability limits, cell overrides,
 * selection/candidates, highlights, part visibility, and tooltip/item resolution.
 */
public final class StructurePreviewModel {

    private static final long CANDIDATE_CYCLE_INTERVAL_MS = 1000L;
    private static final ItemStackHashStrategy ITEM_AND_DAMAGE = ItemStackHashStrategy.builder()
            .compareItem(true).compareDamage(true).build();

    private final MultiblockControllerBase controller;
    private final List<ItemStack> ingredientInputs = new ArrayList<>();
    private final List<PreviewCandidate> previewCandidates = new ArrayList<>();
    private final List<PreviewCandidate> cachedCandidateGroups = new ArrayList<>();
    private final List<BlockInfo> cachedCandidateBlocks = new ArrayList<>();
    private final List<PreviewCandidate> cachedCandidateOwners = new ArrayList<>();
    private final Set<ItemStack> hiddenPreviewParts = new ObjectOpenCustomHashSet<>(ITEM_AND_DAMAGE);
    private final Map<String, Integer> channelValues = new HashMap<>();
    private final Map<BlockPos, ItemStack> cellOverrides = new HashMap<>();
    private final ChannelSliderDrag channelDrag = new ChannelSliderDrag();
    private final Set<BlockPos> partHighlightGreen = new HashSet<>();
    private final Set<BlockPos> partHighlightRed = new HashSet<>();

    private Map<BlockPos, StructureElementPreviewEntry> previewEntries = Collections.emptyMap();
    @Nullable
    private MultiPiecePattern previewPattern;
    @Nullable
    private BlockPos previewNormalizationOffset;
    private List<StructureChannel> supportedChannels = Collections.emptyList();
    private final Map<String, ChannelRange> channelRanges = new HashMap<>();
    private int compactControlsHeight = CompactPreviewLayout.CONTROLS_HEIGHT;
    @NotNull
    private Map<MultiblockAbility<?>, Integer> previewAbilityCounts = Collections.emptyMap();
    @NotNull
    private Map<MultiblockAbility<?>, Integer> previewAbilityGroupCounts = Collections.emptyMap();
    private boolean metadataInitialized;
    private boolean ingredientInputsInitialized;
    private boolean selectionHighlight = true;
    private boolean partHighlightMode;
    private int layerIndex = -1;
    @Nullable
    private BlockPos selected;
    @Nullable
    private List<String> previewTips;
    @Nullable
    private BlockPos lastTooltipPos;
    private ItemStack lastTooltipStack = ItemStack.EMPTY;
    private List<String> lastTooltip = Collections.emptyList();
    private int candidateCycleIndex;
    private long lastCandidateCycleTime;

    StructurePreviewModel(@NotNull MultiblockControllerBase controller) {
        this.controller = controller;
    }

    @NotNull
    public MultiblockControllerBase getController() {
        return controller;
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    public String getMultiblockName() {
        return I18n.format(controller.getMetaFullName());
    }

    public boolean hasWorldController() {
        return controller.getWorld() != null && controller.getPos() != null;
    }

    @Nullable
    public MultiPiecePattern getMultiPiecePattern() {
        if (previewPattern != null) return previewPattern;
        StructureRuntime runtime = controller.getOrCreateStructureRuntime();
        return runtime == null ? null : runtime.getMultiPiecePattern();
    }

    void initializeMetadata() {
        if (metadataInitialized) return;
        this.supportedChannels = controller.getSupportedChannels();
        Map<String, List<CandidateGroup>> groups = supportedChannels.isEmpty() ? Collections.emptyMap() :
                candidateChannels(hasWorldController(), controller::getStructureDefinitionForTooling);
        for (StructureChannel channel : supportedChannels) {
            String name = channel.getName();
            ChannelRange range = new ChannelRange(controller.getChannelRange(channel),
                    groups.getOrDefault(name, Collections.emptyList()));
            channelRanges.put(name, range);
            if (channelValues.containsKey(name)) commitChannelValue(name, channelValues.get(name));
        }
        this.compactControlsHeight = CompactPreviewLayout.controlsHeight(supportedChannels.size());
        this.metadataInitialized = true;
    }

    static Map<String, List<CandidateGroup>> candidateChannels(boolean worldController,
                                                              Supplier<StructureDefinition<?>> source) {
        // The builder sends its channel values to the server, including saved selections above UHV.
        if (worldController || !PostUhvVisibility.isPostUhvHidden()) return Collections.emptyMap();
        StructureDefinition<?> definition = source.get();
        Map<String, List<CandidateGroup>> groups = new HashMap<>();
        definition.forEachToolingPreviewGroup(group -> {
            String name = group.getChannelName();
            if (name != null && !name.isEmpty()) {
                groups.computeIfAbsent(name, key -> new ArrayList<>()).add(group);
            }
        });
        groups.remove(GTStructureChannels.STRUCTURE_PIECE.getName());
        if (groups.isEmpty()) return groups;
        for (StructurePiece piece : definition.getCompiledPattern().getPieceList()) {
            for (String axis : piece.getTemplate().getAisleChannelNames()) groups.remove(axis);
            if (piece instanceof RepeatGroupPiece) {
                String[] axes = ((RepeatGroupPiece) piece).getRepeatChannelNames();
                if (axes != null) {
                    for (String axis : axes) groups.remove(axis);
                }
            }
        }
        return groups;
    }

    void applyMinimumAbilityCounts() {
        MultiPiecePattern current = hasWorldController() ? getMultiPiecePattern() : null;
        if (current == null) return;
        Set<MultiblockAbility<?>> grouped = groupedAbilities(current);
        for (Map.Entry<MultiblockAbility<?>, int[]> entry : current.getAbilityLimits().entrySet()) {
            if (!grouped.contains(entry.getKey())) {
                clampAbilityCount(AbilityPlacementTracker.channelKey(entry.getKey()), entry.getValue());
            }
        }
        for (AbilityGroupLimit group : current.getAbilityGroupLimits()) {
            clampAbilityCount(AbilityPlacementTracker.channelKey(group.getDisplayAbility()),
                    new int[] { group.getMin(), group.getMax() });
        }
    }

    @NotNull
    private static Set<MultiblockAbility<?>> groupedAbilities(@NotNull MultiPiecePattern pattern) {
        Set<MultiblockAbility<?>> grouped = new HashSet<>();
        for (AbilityGroupLimit group : pattern.getAbilityGroupLimits()) {
            grouped.addAll(group.getAbilities());
        }
        return grouped;
    }

    private void clampAbilityCount(@NotNull String key, int[] range) {
        if (range == null || range.length < 2 || range[1] < 0) return;
        Integer configured = channelValues.get(key);
        if (configured == null) {
            if (range[0] > 0) channelValues.put(key, range[0]);
        } else {
            channelValues.put(key, Math.max(range[0], Math.min(range[1], configured)));
        }
    }

    @NotNull
    List<ItemStack> getIngredientInputs() {
        if (!ingredientInputsInitialized) {
            Set<ItemStack> inputs = new ObjectOpenCustomHashSet<>(ItemStackHashStrategy.comparingAllButCount());
            controller.getStructureDefinitionForTooling().forEachToolingPreviewGroup(group -> {
                for (BlockInfo info : group.getCandidates()) {
                    ItemStack stack = blockInfoToItemStack(info, false);
                    if (!stack.isEmpty()) inputs.add(stack);
                }
            });
            if (PostUhvVisibility.isPostUhvHidden()) inputs.removeIf(PostUhvVisibility::isStackHidden);
            ingredientInputs.addAll(inputs);
            ingredientInputsInitialized = true;
        }
        return ingredientInputs;
    }

    void resetForReload() {
        clearSelectionState();
        previewPattern = null;
        previewEntries = Collections.emptyMap();
        previewAbilityCounts = Collections.emptyMap();
        previewAbilityGroupCounts = Collections.emptyMap();
    }

    void resetForRegenerate() {
        resetForReload();
        clearPartHighlight();
        previewNormalizationOffset = null;
        initializeMetadata();
    }

    void onPreviewAssembled(@Nullable BlockPos normalizationOffset) {
        this.previewNormalizationOffset = normalizationOffset;
    }

    void onPreviewLoaded(@NotNull MultiPiecePattern pattern,
                         @NotNull Map<BlockPos, StructureElementPreviewEntry> entries,
                         @NotNull Map<MultiblockAbility<?>, Integer> abilityCounts,
                         @NotNull Map<MultiblockAbility<?>, Integer> abilityGroupCounts) {
        clearTooltipCache();
        this.previewPattern = pattern;
        this.previewEntries = new HashMap<>(entries);
        this.previewAbilityCounts = abilityCounts;
        this.previewAbilityGroupCounts = abilityGroupCounts;
    }

    // ---- Channels & sliders ----

    @NotNull
    public List<StructureChannel> getSupportedChannels() {
        initializeMetadata();
        return supportedChannels;
    }

    int getCompactControlsHeight() {
        return compactControlsHeight;
    }

    int[] getChannelRangeUnchecked(int index) {
        return rangeFor(index).bounds;
    }

    ChannelRange rangeFor(int index) {
        return channelRanges.get(supportedChannels.get(index).getName());
    }

    @NotNull
    Map<String, Integer> getChannelValues() {
        Map<String, Integer> effective = channelValues;
        for (Map.Entry<String, ChannelRange> entry : channelRanges.entrySet()) {
            ChannelRange range = entry.getValue();
            if (range.visible == null || range.bounds[0] <= 1 || channelValues.containsKey(entry.getKey())) continue;
            // Auto normally assembles candidate one. Keep Auto selected if the preview needs a different default.
            if (effective == channelValues) effective = new HashMap<>(channelValues);
            effective.put(entry.getKey(), range.bounds[0]);
        }
        return effective;
    }

    @NotNull
    public Map<String, Integer> copyPreviewChannels() {
        return new TreeMap<>(channelValues);
    }

    public void seedPreviewChannels(@NotNull Map<String, Integer> values) {
        for (Map.Entry<String, Integer> entry : values.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                commitChannelValue(entry.getKey(), entry.getValue());
            }
        }
    }

    public int getChannelValue(@NotNull StructureChannel channel) {
        int index = supportedChannels.indexOf(channel);
        int committed = channelValues.getOrDefault(channel.getName(), 0);
        if (index < 0) return committed;
        ChannelRange range = rangeFor(index);
        return range.valueAt(channelDrag.indexFor(index, range.indexOf(committed)));
    }

    public int getPreviewChannelValue(@NotNull String name) {
        return channelValues.getOrDefault(name, 0);
    }

    boolean commitChannelValue(@NotNull String name, int value) {
        ChannelRange range = channelRanges.get(name);
        if (range != null && range.visible != null) value = range.valueAt(range.indexOf(value));
        if (value <= 0) {
            return channelValues.remove(name) != null;
        }
        if (channelValues.getOrDefault(name, 0) == value) {
            return false;
        }
        channelValues.put(name, value);
        return true;
    }

    boolean stepChannel(int channelIndex, int delta) {
        if (channelIndex < 0 || channelIndex >= supportedChannels.size()) return false;
        String name = supportedChannels.get(channelIndex).getName();
        ChannelRange range = rangeFor(channelIndex);
        int currentIndex = range.indexOf(channelValues.getOrDefault(name, 0));
        return commitChannelValue(name, range.valueAt(currentIndex + delta));
    }

    boolean applyChannelSliderValue(int channelIndex, int sliderIndex) {
        if (channelIndex < 0 || channelIndex >= supportedChannels.size()) return false;
        return commitChannelValue(supportedChannels.get(channelIndex).getName(),
                rangeFor(channelIndex).valueAt(sliderIndex));
    }

    void beginChannelDrag(int channelIndex, int trackX, int trackWidth, int mouseX) {
        int steps = channelIndex < 0 || channelIndex >= supportedChannels.size() ? 0 : rangeFor(channelIndex).steps();
        channelDrag.begin(channelIndex, trackX, trackWidth, steps, mouseX);
    }

    boolean isDraggingChannel() {
        return channelDrag.isActive();
    }

    void updateChannelDrag(int mouseX, boolean held, @NotNull BiConsumer<Integer, Integer> commit) {
        channelDrag.update(mouseX, held, commit);
    }

    public void cancelChannelDrag() {
        channelDrag.cancel();
    }

    static int getSliderStepCount(int min, int max) {
        int firstValue = Math.max(1, min);
        return max < firstValue ? 0 : max - firstValue + 1;
    }

    static int channelValueToSliderIndex(int value, int min, int max) {
        int firstValue = Math.max(1, min);
        if (value <= 0 || max < firstValue) return 0;
        return Math.max(firstValue, Math.min(max, value)) - firstValue + 1;
    }

    static int sliderIndexToChannelValue(int index, int min, int max) {
        int firstValue = Math.max(1, min);
        return index <= 0 || max < firstValue ? 0 : Math.min(max, firstValue + index - 1);
    }

    static final class ChannelRange {

        final int[] bounds;
        private final int[] visible;

        ChannelRange(int[] original, List<CandidateGroup> groups) {
            BitSet hidden = new BitSet();
            for (CandidateGroup group : groups) {
                Iterator<ItemStack> stacks = group.getItemCandidates().iterator();
                for (int value = 1; value <= original[1] && stacks.hasNext(); value++) {
                    if (PostUhvVisibility.isStackHidden(stacks.next())) hidden.set(value);
                }
            }
            if (hidden.isEmpty()) {
                bounds = original;
                visible = null;
                return;
            }
            // A channel value indexes the original block array. Only slider positions may be renumbered.
            visible = IntStream.rangeClosed(Math.max(1, original[0]), original[1])
                    .filter(value -> !hidden.get(value)).toArray();
            bounds = visible.length == 0 ? new int[] { 0, 0 } : new int[] { visible[0], visible[visible.length - 1] };
        }

        int steps() {
            return visible == null ? getSliderStepCount(bounds[0], bounds[1]) : visible.length;
        }

        int indexOf(int value) {
            if (visible == null) return channelValueToSliderIndex(value, bounds[0], bounds[1]);
            if (value <= 0 || visible.length == 0) return 0;
            int index = Arrays.binarySearch(visible, value);
            return index >= 0 ? index + 1 : Math.max(1, -index - 1);
        }

        int valueAt(int index) {
            if (visible == null) return sliderIndexToChannelValue(index, bounds[0], bounds[1]);
            return index <= 0 || visible.length == 0 ? 0 : visible[Math.min(index, visible.length) - 1];
        }
    }

    // ---- Ability counts ----

    @NotNull
    public List<AbilityCountControl> getAbilityCountControls() {
        MultiPiecePattern pattern = getMultiPiecePattern();
        if (pattern == null) return Collections.emptyList();
        Map<String, AbilityCountControl> byKey = new HashMap<>();
        Set<MultiblockAbility<?>> grouped = groupedAbilities(pattern);
        for (Map.Entry<MultiblockAbility<?>, int[]> entry : pattern.getAbilityLimits().entrySet()) {
            int[] range = entry.getValue();
            if (range != null && range[1] > range[0] && !grouped.contains(entry.getKey())) {
                addAbilityControl(byKey, entry.getKey(), range[0], range[1], previewAbilityCounts);
            }
        }
        for (AbilityGroupLimit group : pattern.getAbilityGroupLimits()) {
            if (group.getMax() > group.getMin()) {
                addAbilityControl(byKey, group.getDisplayAbility(), group.getMin(), group.getMax(),
                        previewAbilityGroupCounts);
            }
        }
        List<AbilityCountControl> controls = new ArrayList<>(byKey.values());
        controls.sort((one, two) -> one.getTranslationKey().compareToIgnoreCase(two.getTranslationKey()));
        return controls;
    }

    private void addAbilityControl(@NotNull Map<String, AbilityCountControl> byKey,
                                   @NotNull MultiblockAbility<?> ability, int min, int max,
                                   @NotNull Map<MultiblockAbility<?>, Integer> counts) {
        String key = AbilityPlacementTracker.channelKey(ability);
        if (byKey.containsKey(key)) return;
        Integer configured = channelValues.get(key);
        int value = configured != null ? configured : Math.max(min, counts.getOrDefault(ability, min));
        byKey.put(key, new AbilityCountControl(key, ability, min, max, value));
    }

    boolean stepAbilityCount(@NotNull String key, int delta) {
        for (AbilityCountControl control : getAbilityCountControls()) {
            if (control.getKey().equals(key)) {
                int value = Math.max(control.getMin(), Math.min(control.getMax(), control.getValue() + delta));
                Integer existing = channelValues.get(key);
                if (existing != null && existing == value) return false;
                channelValues.put(key, value);
                return true;
            }
        }
        return false;
    }

    @NotNull
    public Map<String, Integer> getPreviewAbilityCountsByName() {
        return toAbilityNameMap(previewAbilityCounts);
    }

    @NotNull
    public Map<String, Integer> getPreviewAbilityGroupCountsByName() {
        return toAbilityNameMap(previewAbilityGroupCounts);
    }

    @NotNull
    private static Map<String, Integer> toAbilityNameMap(@NotNull Map<MultiblockAbility<?>, Integer> source) {
        Map<String, Integer> counts = new HashMap<>(source.size());
        for (Map.Entry<MultiblockAbility<?>, Integer> entry : source.entrySet()) {
            counts.put(entry.getKey().toString(), entry.getValue());
        }
        return counts;
    }

    // ---- Cell overrides & part visibility ----

    @NotNull
    Map<BlockPos, ItemStack> getCellOverrides() {
        return cellOverrides;
    }

    @NotNull
    public Map<BlockPos, ItemStack> copyCellOverrides() {
        return new HashMap<>(cellOverrides);
    }

    @NotNull
    private BlockPos toStructurePos(@NotNull BlockPos previewPos) {
        return previewNormalizationOffset == null ? previewPos : previewPos.add(previewNormalizationOffset);
    }

    boolean setCellOverride(@NotNull BlockPos pos, @NotNull ItemStack stack) {
        ItemStack normalized = StructureCellOverrides.normalize(stack);
        if (normalized.isEmpty()) return false;
        cellOverrides.put(toStructurePos(pos), normalized);
        return true;
    }

    boolean clearCellOverride(@NotNull BlockPos pos) {
        return cellOverrides.remove(toStructurePos(pos)) != null;
    }

    public boolean isPartHidden(@NotNull ItemStack stack) {
        return hiddenPreviewParts.contains(stack);
    }

    @SideOnly(Side.CLIENT)
    void togglePartVisibility(@NotNull ItemStack stack, @Nullable StructurePreviewRenderer renderer) {
        if (!hiddenPreviewParts.remove(stack)) {
            hiddenPreviewParts.add(stack.copy());
        }
        applyHiddenParts(renderer);
    }

    @SideOnly(Side.CLIENT)
    void clearHiddenParts(@Nullable StructurePreviewRenderer renderer) {
        if (!hiddenPreviewParts.isEmpty()) {
            hiddenPreviewParts.clear();
            applyHiddenParts(renderer);
        }
    }

    @SideOnly(Side.CLIENT)
    private void applyHiddenParts(@Nullable StructurePreviewRenderer renderer) {
        if (renderer == null) return;
        if (hiddenPreviewParts.isEmpty()) {
            renderer.setHiddenBlocks(Collections.emptySet());
            return;
        }
        Set<BlockPos> hidden = new HashSet<>();
        for (BlockPos pos : renderer.renderedBlocks) {
            IBlockState state = renderer.world.getBlockState(pos);
            if (state.getBlock() != Blocks.AIR && hiddenPreviewParts.contains(GTUtility.toItem(state))) {
                hidden.add(pos);
            }
        }
        renderer.setHiddenBlocks(hidden);
    }

    // ---- Highlights ----

    public boolean isSelectionHighlightEnabled() {
        return selectionHighlight;
    }

    public void setSelectionHighlightEnabled(boolean enabled) {
        this.selectionHighlight = enabled;
    }

    public boolean isPartHighlightMode() {
        return partHighlightMode;
    }

    public void togglePartHighlightMode() {
        this.partHighlightMode = !this.partHighlightMode;
        if (!this.partHighlightMode) clearPartHighlight();
    }

    public void setHighlightedPart(@Nullable ItemStack part) {
        partHighlightGreen.clear();
        partHighlightRed.clear();
        if (part == null || part.isEmpty()) return;
        ItemStack reference = part.copy();
        reference.setCount(1);
        for (Map.Entry<BlockPos, StructureElementPreviewEntry> entryPair : previewEntries.entrySet()) {
            StructureElementPreviewEntry entry = entryPair.getValue();
            if (entry == null) continue;
            Set<ItemStack> candidates = collectCellCandidates(entry);
            if (candidates.isEmpty()) continue;
            if (candidates.contains(reference)) {
                partHighlightGreen.add(entryPair.getKey());
            } else if (hasAbilityPartCandidate(entry)) {
                partHighlightRed.add(entryPair.getKey());
            }
        }
    }

    void clearPartHighlight() {
        partHighlightGreen.clear();
        partHighlightRed.clear();
    }

    @NotNull
    Set<BlockPos> getPartHighlightGreen() {
        return partHighlightGreen;
    }

    @NotNull
    Set<BlockPos> getPartHighlightRed() {
        return partHighlightRed;
    }

    private static boolean hasAbilityPartCandidate(@NotNull StructureElementPreviewEntry entry) {
        return hasAbilityPartCandidate(entry.getPreview().getLimited()) ||
                hasAbilityPartCandidate(entry.getPreview().getCommon());
    }

    private static boolean hasAbilityPartCandidate(@NotNull List<StructureElementPreview.CandidateGroup> groups) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            for (BlockInfo info : group.getCandidates()) {
                if (info != null && info.getTileEntity() instanceof IGregTechTileEntity gtte &&
                        gtte.getMetaTileEntity() instanceof IMultiblockAbilityPart) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- Selection, candidates, layer & tooltips ----

    public int getLayerIndex() {
        return layerIndex;
    }

    void setLayerIndex(int layerIndex) {
        this.layerIndex = layerIndex;
    }

    @Nullable
    public BlockPos getSelectedBlock() {
        return selected;
    }

    @NotNull
    public List<PreviewCandidate> getCandidates() {
        return previewCandidates;
    }

    @NotNull
    public List<String> getSelectionTips() {
        return previewTips == null ? Collections.emptyList() : previewTips;
    }

    void setPreviewTips(@Nullable List<String> tips) {
        this.previewTips = tips;
    }

    void clearSelectionState() {
        clearTooltipCache();
        cachedCandidateGroups.clear();
        cachedCandidateBlocks.clear();
        cachedCandidateOwners.clear();
        selected = null;
        candidateCycleIndex = 0;
        lastCandidateCycleTime = 0L;
        previewCandidates.clear();
        previewTips = null;
    }

    @SideOnly(Side.CLIENT)
    boolean selectBlock(@NotNull BlockPos pos) {
        if (Objects.equals(this.selected, pos)) return false;
        previewCandidates.clear();
        this.selected = pos;
        this.candidateCycleIndex = 0;
        this.lastCandidateCycleTime = 0L;
        previewCandidates.addAll(loadPreviewCandidates(pos));
        return true;
    }

    public void advanceCandidateCycle() {
        if (previewCandidates.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastCandidateCycleTime >= CANDIDATE_CYCLE_INTERVAL_MS) {
            lastCandidateCycleTime = now;
            candidateCycleIndex++;
        }
    }

    @Nullable
    BlockInfo getCurrentCyclingCandidateBlock() {
        int index = currentCandidateIndex();
        return index < 0 ? null : cachedCandidateBlocks.get(index);
    }

    @Nullable
    PreviewCandidate getCyclingCandidateAt(@NotNull BlockPos pos) {
        if (!pos.equals(selected)) return null;
        int index = currentCandidateIndex();
        return index < 0 ? null : cachedCandidateOwners.get(index);
    }

    private int currentCandidateIndex() {
        if (previewCandidates.isEmpty()) return -1;
        if (!cachedCandidateGroups.equals(previewCandidates)) {
            cachedCandidateGroups.clear();
            cachedCandidateGroups.addAll(previewCandidates);
            cachedCandidateBlocks.clear();
            cachedCandidateOwners.clear();
            for (PreviewCandidate candidate : previewCandidates) {
                for (BlockInfo info : candidate.getBlockCandidates()) {
                    if (info != null && info.getBlockState().getBlock() != Blocks.AIR) {
                        if (PostUhvVisibility.isPostUhvHidden() &&
                                PostUhvVisibility.isStackHidden(blockInfoToItemStack(info, true))) continue;
                        cachedCandidateBlocks.add(info);
                        cachedCandidateOwners.add(candidate);
                    }
                }
            }
        }
        return cachedCandidateBlocks.isEmpty() ? -1 : Math.floorMod(candidateCycleIndex, cachedCandidateBlocks.size());
    }

    @NotNull
    public List<ItemStack> getCellCandidates(@NotNull BlockPos pos) {
        StructureElementPreviewEntry entry = previewEntries.get(pos);
        return entry == null ? Collections.emptyList() : new ArrayList<>(collectCellCandidates(entry));
    }

    @Nullable
    public ItemStack getDominantPartAt(@NotNull BlockPos pos) {
        StructureElementPreviewEntry entry = previewEntries.get(pos);
        if (entry == null) return null;
        Set<ItemStack> candidates = collectCellCandidates(entry);
        return candidates.isEmpty() ? null : candidates.iterator().next();
    }

    @NotNull
    private static Set<ItemStack> collectCellCandidates(@NotNull StructureElementPreviewEntry entry) {
        Set<ItemStack> out = new ObjectLinkedOpenCustomHashSet<>(ITEM_AND_DAMAGE);
        appendCellCandidates(out, entry.getPreview().getLimited());
        appendCellCandidates(out, entry.getPreview().getCommon());
        if (PostUhvVisibility.isPostUhvHidden()) out.removeIf(PostUhvVisibility::isStackHidden);
        return out;
    }

    private static void appendCellCandidates(@NotNull Set<ItemStack> out,
                                             @NotNull List<StructureElementPreview.CandidateGroup> groups) {
        for (StructureElementPreview.CandidateGroup group : groups) {
            for (BlockInfo info : group.getCandidates()) {
                ItemStack stack = blockInfoToItemStack(info, true);
                if (!stack.isEmpty()) out.add(stack);
            }
        }
    }

    @NotNull
    public List<CandidateChoice> getCandidateChoices() {
        List<CandidateChoice> choices = new ArrayList<>();
        for (PreviewCandidate candidate : previewCandidates) {
            String channelName = candidate.getChannelName();
            if (channelName == null || channelName.isEmpty()) continue;
            // applyChoice converts the original index to a one-based structure channel value.
            BlockInfo[] infos = candidate.getBlockCandidates();
            for (int i = 0; i < infos.length; i++) {
                ItemStack stack = blockInfoToItemStack(infos[i], true);
                if (!stack.isEmpty() && !PostUhvVisibility.isStackHidden(stack)) {
                    choices.add(new CandidateChoice(candidate, i, stack));
                }
            }
        }
        return choices;
    }

    private void clearTooltipCache() {
        lastTooltipPos = null;
        lastTooltipStack = ItemStack.EMPTY;
        lastTooltip = Collections.emptyList();
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    List<String> previewTooltipFor(@NotNull BlockPos pos, @NotNull ItemStack stack) {
        if (pos.equals(lastTooltipPos) && ITEM_AND_DAMAGE.equals(stack, lastTooltipStack)) return lastTooltip;
        StructureElementPreviewEntry entry = previewEntries.get(pos);
        if (entry == null) {
            if (GTLog.logger.isDebugEnabled()) {
                GTLog.logger.debug("Missing typed JEI preview tooltip for {} at {} channels={}",
                        controller.metaTileEntityId, pos, channelValues);
            }
            lastTooltip = Collections.emptyList();
        } else {
            CandidateGroup group = findMatchingGroup(entry, stack);
            lastTooltip = localizeTooltip(buildPreviewTooltipKeys(entry, group, getMultiPiecePattern()));
        }
        lastTooltipPos = pos.toImmutable();
        lastTooltipStack = stack.copy();
        return lastTooltip;
    }

    @Nullable
    static CandidateGroup findMatchingGroup(@NotNull StructureElementPreviewEntry entry, @NotNull ItemStack stack) {
        if (stack.isEmpty()) return null;
        CandidateGroup selected = entry.getSelectedGroup();
        if (selected != null && matchesStack(selected, stack)) return selected;
        for (CandidateGroup group : entry.getPreview().getLimited()) {
            if (group != selected && matchesStack(group, stack)) return group;
        }
        for (CandidateGroup group : entry.getPreview().getCommon()) {
            if (group != selected && matchesStack(group, stack)) return group;
        }
        return null;
    }

    private static boolean matchesStack(@NotNull CandidateGroup group, @NotNull ItemStack stack) {
        return group.getItemCandidates().anyMatch(candidate -> ITEM_AND_DAMAGE.equals(candidate, stack));
    }

    @NotNull
    public static List<String> buildPreviewTooltipKeys(@NotNull StructureElementPreviewEntry entry,
                                                       @Nullable CandidateGroup group,
                                                       @Nullable MultiPiecePattern pattern) {
        Set<String> keys = new LinkedHashSet<>(entry.getTooltip());
        if (group != null) {
            keys.addAll(group.getTooltip());
            appendCountLimits(keys, group, pattern);
        }
        appendCellHints(keys, entry.getPreview());
        return new ArrayList<>(keys);
    }

    private static void appendCountLimits(Set<String> keys, CandidateGroup group, @Nullable MultiPiecePattern pattern) {
        int min = group.getMinGlobalCount();
        int max = group.getMaxGlobalCount();
        List<MultiblockAbility<?>> abilities = group.getAbilities();
        if (pattern != null && !abilities.isEmpty()) {
            if (abilities.size() == 1) {
                int[] limit = pattern.getAbilityLimits().get(abilities.get(0));
                if (limit != null) {
                    min = Math.max(min, limit[0]);
                    max = stricterMaximum(max, limit[1]);
                }
            }
            for (AbilityGroupLimit limit : pattern.getAbilityGroupLimits()) {
                if (abilities.containsAll(limit.getAbilities()) && limit.getAbilities().containsAll(abilities)) {
                    min = Math.max(min, limit.getMin());
                    max = stricterMaximum(max, limit.getMax());
                }
            }
        }
        if (min == max && max >= 0) {
            keys.add("gregtech.multiblock.pattern.error.limited_exact " + min);
        } else if (min > 0 && min < max) {
            keys.add("gregtech.multiblock.pattern.error.limited_within " + min + " " + max);
        } else {
            if (min > 0) keys.add("gregtech.multiblock.pattern.error.limited.1 " + min);
            if (max >= 0) keys.add("gregtech.multiblock.pattern.error.limited.0 " + max);
        }
        if (group.getMinLayerCount() > 0) {
            keys.add("gregtech.multiblock.pattern.error.limited.3 " + group.getMinLayerCount());
        }
        if (group.getMaxLayerCount() >= 0) {
            keys.add("gregtech.multiblock.pattern.error.limited.2 " + group.getMaxLayerCount());
        }
    }

    private static int stricterMaximum(int first, int second) {
        return first < 0 ? second : second < 0 ? first : Math.min(first, second);
    }

    private static void appendCellHints(Set<String> keys, StructureElementPreview preview) {
        int nonAirGroups = 0;
        boolean air = false;
        for (CandidateGroup group : Iterables.concat(preview.getLimited(), preview.getCommon())) {
            boolean nonAir = false;
            var states = group.getCandidateStates().iterator();
            while (states.hasNext()) {
                IBlockState state = states.next();
                if (state == null) continue;
                if (state.getBlock() == Blocks.AIR || (Blocks.AIR == null && state.getMaterial() == Material.AIR)) {
                    air = true;
                } else {
                    nonAir = true;
                }
                if (air && nonAir) break;
            }
            if (nonAir) nonAirGroups++;
            if (nonAirGroups > 1 && air) break;
        }
        if (nonAirGroups == 1) keys.add("gregtech.multiblock.pattern.single");
        if (air) keys.add("gregtech.multiblock.pattern.replaceable_air");
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    private List<PreviewCandidate> loadPreviewCandidates(@NotNull BlockPos pos) {
        StructureElementPreviewEntry entry = previewEntries.get(pos);
        if (entry != null && !entry.getPreview().isEmpty()) {
            List<PreviewCandidate> candidates = new ArrayList<>();
            MultiPiecePattern pattern = getMultiPiecePattern();
            appendPreviewCandidates(candidates, entry, entry.getPreview().getCommon(), pattern);
            appendPreviewCandidates(candidates, entry, entry.getPreview().getLimited(), pattern);
            if (!candidates.isEmpty()) return candidates;
        }
        if (GTLog.logger.isDebugEnabled()) {
            GTLog.logger.debug("Missing typed JEI preview candidate for {} at {} channels={}",
                    controller.metaTileEntityId, pos, channelValues);
        }
        return Collections.emptyList();
    }

    @SideOnly(Side.CLIENT)
    private static void appendPreviewCandidates(@NotNull List<PreviewCandidate> out,
                                                @NotNull StructureElementPreviewEntry entry,
                                                @NotNull List<CandidateGroup> groups,
                                                @Nullable MultiPiecePattern pattern) {
        for (CandidateGroup group : groups) {
            PreviewCandidate candidate = PreviewCandidate.fromGroup(entry, group, pattern);
            if (candidate.hasCandidates()) out.add(candidate);
        }
    }

    @NotNull
    ItemStack getPreviewBlockStack(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState blockState,
                                   @NotNull RayTraceResult hitResult, @Nullable EntityPlayer player) {
        if (pos.equals(selected)) {
            BlockInfo displayed = getCurrentCyclingCandidateBlock();
            if (displayed != null) return blockInfoToItemStack(displayed, false);
        }
        ItemStack teStack = stackFromTileEntity(world.getTileEntity(pos));
        return !teStack.isEmpty() ? teStack
                : blockState.getBlock().getPickBlock(blockState, hitResult, world, pos, player);
    }

    @NotNull
    static ItemStack stackFromTileEntity(@Nullable TileEntity tileEntity) {
        if (tileEntity instanceof IGregTechTileEntity gregTechTile) {
            MetaTileEntity metaTileEntity = gregTechTile.getMetaTileEntity();
            if (metaTileEntity != null) return metaTileEntity.getStackForm();
        }
        return ItemStack.EMPTY;
    }

    @NotNull
    static ItemStack blockInfoToItemStack(@Nullable BlockInfo info, boolean useDamageDropped) {
        if (info == null || info.getBlockState() == null || info.getBlockState().getBlock() == Blocks.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack teStack = stackFromTileEntity(info.getTileEntity());
        if (!teStack.isEmpty()) return teStack;
        IBlockState state = info.getBlockState();
        if (!useDamageDropped) return GTUtility.toItem(state);
        Item item = Item.getItemFromBlock(state.getBlock());
        return item == null ? ItemStack.EMPTY : new ItemStack(item, 1, state.getBlock().damageDropped(state));
    }

    @NotNull
    static List<ItemStack> itemCandidatesFrom(@NotNull BlockInfo[] infos) {
        List<ItemStack> result = new ArrayList<>();
        for (BlockInfo info : infos) {
            ItemStack stack = blockInfoToItemStack(info, true);
            if (!stack.isEmpty()) result.add(stack);
        }
        return result;
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    static List<String> formatBlockTooltip(@Nullable ItemStack stack, @Nullable List<String> extraTips) {
        if (stack == null || stack.isEmpty()) return Collections.emptyList();
        Minecraft minecraft = Minecraft.getMinecraft();
        ITooltipFlag flag = minecraft.gameSettings.advancedItemTooltips ? TooltipFlags.ADVANCED : TooltipFlags.NORMAL;
        List<String> tooltip = new ArrayList<>(stack.getTooltip(minecraft.player, flag));
        EnumRarity rarity = stack.getRarity();
        for (int i = 0; i < tooltip.size(); i++) {
            tooltip.set(i, i == 0 ? rarity.color + tooltip.get(i) : TextFormatting.GRAY + tooltip.get(i));
        }
        if (extraTips != null) tooltip.addAll(extraTips);
        return tooltip;
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    static List<String> localizeTooltip(@NotNull List<String> tooltip) {
        List<String> localized = new ArrayList<>(tooltip.size());
        for (String line : tooltip) {
            if (line != null && !line.isEmpty()) localized.add(localizeTooltipLine(line));
        }
        return localized;
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    private static String localizeTooltipLine(@NotNull String line) {
        int separator = line.indexOf(' ');
        String key = separator < 0 ? line : line.substring(0, separator);
        if (!I18n.hasKey(key)) return line;
        return separator < 0 ? I18n.format(key)
                : I18n.format(key, parseTooltipArguments(line.substring(separator + 1)));
    }

    @SideOnly(Side.CLIENT)
    @NotNull
    private static Object[] parseTooltipArguments(@NotNull String arguments) {
        String[] tokens = arguments.split(" ");
        Object[] parsed = new Object[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            try {
                parsed[i] = Integer.valueOf(tokens[i]);
            } catch (NumberFormatException ignored) {
                parsed[i] = tokens[i];
            }
        }
        return parsed;
    }
}
