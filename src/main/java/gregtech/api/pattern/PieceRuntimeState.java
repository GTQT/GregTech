package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Array;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Per-piece mutable matcher/cache state for multiblock pattern checking.
 *
 * <p>Auto-build/hint execution lives in {@link PieceAutoBuilder} and preview block selection lives in
 * {@link PiecePreviewBuilder}. External callers should go through {@link StructureRuntime}.
 */
@ApiStatus.Internal
public final class PieceRuntimeState {

    private static final StructureOrientation DEFAULT_PREVIEW_ORIENTATION = StructureOrientation.of(
            EnumFacing.SOUTH, EnumFacing.SOUTH, EnumFacing.UP, false, false);

    private final PieceTemplate template;
    private final BlockWorldState worldState = new BlockWorldState();
    private final StructureEvaluationContext<Object> evaluationContext = new StructureEvaluationContext<>();
    @NotNull
    private Map<MultiblockAbility<?>, Integer> missingAbilities = Collections.emptyMap();

    /** Cache of formed structure block positions -> block info */
    public final Long2ObjectMap<BlockInfo> cache = new Long2ObjectOpenHashMap<>();

    private int cachedXOffset;
    private int cachedYOffset;
    private int cachedZOffset;
    private boolean cacheOffsetsRecorded;

    /** The repetitions per aisle along the axis of repetition (filled after successful pattern check) */
    public int[] formedRepetitionCount;

    public PieceRuntimeState(@NotNull PieceTemplate template) {
        this.template = template;
        this.formedRepetitionCount = new int[template.getAisles().length];
    }

    @NotNull
    public PieceTemplate getTemplate() {
        return template;
    }

    @Nullable
    public PatternError getError() {
        return worldState.error;
    }

    @NotNull
    public Map<MultiblockAbility<?>, Integer> getMissingAbilities() {
        return missingAbilities;
    }

    public void clearCache() {
        cache.clear();
        cacheOffsetsRecorded = false;
    }

    void clearFormedRepetitionCount() {
        for (int i = 0; i < formedRepetitionCount.length; i++) {
            formedRepetitionCount[i] = 0;
        }
    }

    @NotNull
    Checkpoint checkpoint() {
        return new Checkpoint(this);
    }

    void restoreTo(@NotNull Checkpoint checkpoint) {
        cache.clear();
        cache.putAll(checkpoint.cache);
        cachedXOffset = checkpoint.cachedXOffset;
        cachedYOffset = checkpoint.cachedYOffset;
        cachedZOffset = checkpoint.cachedZOffset;
        cacheOffsetsRecorded = checkpoint.cacheOffsetsRecorded;
        if (formedRepetitionCount.length != checkpoint.formedRepetitionCount.length) {
            formedRepetitionCount = checkpoint.formedRepetitionCount.clone();
        } else {
            System.arraycopy(checkpoint.formedRepetitionCount, 0,
                    formedRepetitionCount, 0, formedRepetitionCount.length);
        }
        missingAbilities = checkpoint.missingAbilities;
    }

    public boolean probeCacheAt(@NotNull World world, boolean doRandomCheck,
                                int xOffset, int yOffset, int zOffset) {
        if (cache.isEmpty() || !cacheOffsetsRecorded
                || xOffset != cachedXOffset || yOffset != cachedYOffset || zOffset != cachedZOffset) {
            return false;
        }
        if (!doRandomCheck || cache.size() < 512) {
            for (Long2ObjectMap.Entry<BlockInfo> entry : cache.long2ObjectEntrySet()) {
                if (!probeCacheEntry(world, entry.getLongKey(), entry.getValue())) {
                    return false;
                }
            }
            return true;
        }

        int cacheSize = cache.size();
        int sampleCount = (int) Math.ceil(cacheSize * ConfigHolder.machines.delayStructureCheckSample);
        Iterator<Long2ObjectMap.Entry<BlockInfo>> iterator = cache.long2ObjectEntrySet().iterator();
        int step = Math.max(1, cacheSize / sampleCount);

        while (iterator.hasNext() && sampleCount > 0) {
            int skip = ThreadLocalRandom.current().nextInt(step);
            for (int i = 0; i < skip && iterator.hasNext(); i++) {
                iterator.next();
            }
            if (!iterator.hasNext()) break;
            Long2ObjectMap.Entry<BlockInfo> entry = iterator.next();
            sampleCount--;
            if (!probeCacheEntry(world, entry.getLongKey(), entry.getValue())) {
                return false;
            }
            for (int i = 0; i < step - skip - 1 && iterator.hasNext(); i++) {
                iterator.next();
            }
        }
        return true;
    }

    private static boolean probeCacheEntry(@NotNull World world, long posLong, @NotNull BlockInfo cached) {
        BlockPos pos = BlockPos.fromLong(posLong);
        if (!world.isBlockLoaded(pos, false) || world.getBlockState(pos) != cached.getBlockState()) {
            return false;
        }
        TileEntity cachedTileEntity = cached.getTileEntity();
        if (cachedTileEntity == null) {
            return true;
        }
        TileEntity tileEntity = world.getTileEntity(pos);
        if (cachedTileEntity instanceof IGregTechTileEntity) {
            if (!(tileEntity instanceof IGregTechTileEntity gtte)) {
                return false;
            }
            Object cachedInfo = cached.getInfo();
            if (cachedInfo instanceof CachedMetaTileEntityInfo mteInfo) {
                MetaTileEntity current = gtte.getMetaTileEntity();
                if (current == null || !mteInfo.matches(current)) {
                    return false;
                }
            }
        }
        return tileEntity == cachedTileEntity;
    }

    public boolean checkPatternAtExact(@NotNull World world, @NotNull BlockPos centerPos,
                                       @NotNull StructureOrientation orientation,
                                       int xOffset, int yOffset, int zOffset,
                                       @Nullable StructureMatchSession session) {
        return checkPatternAtExact(world,
                StructureCellTraversal.at(centerPos, orientation).withLocalOffset(xOffset, yOffset, zOffset),
                session);
    }

    public boolean checkPatternAtExact(@NotNull World world,
                                       @NotNull StructureCellTraversal traversal,
                                       @Nullable StructureMatchSession session) {
        boolean result = checkFixedStructureCells(world, null,
                traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(),
                session, StructureEvaluationContext.Operation.MATCH_WORLD, true);
        if (!result) {
            clearCache();
        }
        return result;
    }

    public boolean checkPatternAtSnapshotExact(@NotNull IBlockAccess blockAccess,
                                               @NotNull BlockPos centerPos,
                                               @NotNull StructureOrientation orientation,
                                               int xOffset, int yOffset, int zOffset,
                                               @Nullable StructureMatchSession session) {
        return checkPatternAtSnapshotExact(blockAccess,
                StructureCellTraversal.at(centerPos, orientation).withLocalOffset(xOffset, yOffset, zOffset),
                session);
    }

    public boolean checkPatternAtSnapshotExact(@NotNull IBlockAccess blockAccess,
                                               @NotNull StructureCellTraversal traversal,
                                               @Nullable StructureMatchSession session) {
        return checkFixedStructureCells(null, blockAccess,
                traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(),
                session, StructureEvaluationContext.Operation.MATCH_SNAPSHOT, false);
    }

    public boolean checkAxisBoundaryFastAtSnapshot(@NotNull IBlockAccess snap,
                                                   int axis,
                                                   @NotNull StructureCellTraversal traversal) {
        int boundaryIndex = switch (axis) {
            case 0 -> template.getXLength() - 1;
            case 1 -> template.getYLength() - 1;
            case 2 -> template.getZLength() - 1;
            default -> -1;
        };
        if (boundaryIndex < 0) {
            return false;
        }
        StructureMatchSession session = new StructureMatchSession();
        this.missingAbilities = Collections.emptyMap();

        return visitFixedStructureCellsWhere(
                traversal.getCenterPos(), traversal.getOrientation(),
                traversal.getXOffset(), traversal.getYOffset(), traversal.getZOffset(),
                (x, y, z) -> (axis == 0 ? x : axis == 1 ? y : z) == boundaryIndex,
                cell -> {
                    worldState.updateFromBlockAccess(snap, cell.worldPos, session, cell.previewEntry);
                    return checkElement(cell.element, session, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
                });
    }

    private boolean checkFixedStructureCells(@Nullable World world,
                                             @Nullable IBlockAccess blockAccess,
                                             @NotNull BlockPos centerPos,
                                             @NotNull StructureOrientation orientation,
                                             int xOffset, int yOffset, int zOffset,
                                             @Nullable StructureMatchSession session,
                                             @NotNull StructureEvaluationContext.Operation operation,
                                             boolean updateCache) {
        if (session == null) {
            StructureMatchSession internalSession = new StructureMatchSession(
                    Collections.emptyMap(), Collections.emptyList());
            if (!checkFixedStructureCells(world, blockAccess, centerPos, orientation,
                    xOffset, yOffset, zOffset, internalSession, operation, updateCache)) {
                return false;
            }
            return !failForMissingInternalSessionRequirements(internalSession);
        }

        int[][] aisleRepetitions = template.getAisleRepetitions();
        PieceTemplate.CenterOffset centerOffset = template.getCenterOffset();
        int fingerLength = template.getZLength();
        boolean findFirstAisle = false;
        int minZ = -centerOffset.maxZ();

        StructureMatchSession.Checkpoint initialCheckpoint = session.checkpoint();
        this.missingAbilities = Collections.emptyMap();
        if (updateCache) {
            cache.clear();
            this.cachedXOffset = xOffset;
            this.cachedYOffset = yOffset;
            this.cachedZOffset = zOffset;
            this.cacheOffsetsRecorded = true;
        }

        for (int c = 0, z = minZ++, r; c < fingerLength; c++) {
            int validRepetitions = 0;
            loop:
            for (r = 0; (findFirstAisle ? r < aisleRepetitions[c][1] : z <= -centerOffset.minZ()); r++) {
                if (!visitFixedStructureSlice(c, r, z, centerPos, orientation, xOffset, yOffset, zOffset,
                        cell -> checkFixedStructureCell(cell, world, blockAccess, session, operation, updateCache))) {
                    if (findFirstAisle) {
                        if (r < aisleRepetitions[c][0]) {
                            r = c = 0;
                            z = minZ++;
                            session.restoreTo(initialCheckpoint);
                            findFirstAisle = false;
                        }
                    } else {
                        z++;
                    }
                    continue loop;
                }
                findFirstAisle = true;
                z++;
                validRepetitions++;
            }
            if (validRepetitions < aisleRepetitions[c][0]) {
                if (!worldState.hasError()) {
                    worldState.setError(new PatternError());
                }
                return false;
            }
            formedRepetitionCount[c] = validRepetitions;
        }
        worldState.setError(null);
        return true;
    }

    private boolean checkFixedStructureCell(@NotNull FixedStructureCell cell,
                                            @Nullable World world,
                                            @Nullable IBlockAccess blockAccess,
                                            @Nullable StructureMatchSession session,
                                            @NotNull StructureEvaluationContext.Operation operation,
                                            boolean updateCache) {
        if (operation.readsSnapshot()) {
            if (blockAccess == null) {
                throw new IllegalArgumentException("Snapshot fixed-structure check requires an IBlockAccess");
            }
            worldState.updateFromBlockAccess(blockAccess, cell.worldPos, session, cell.previewEntry);
        } else {
            if (world == null) {
                throw new IllegalArgumentException("Live fixed-structure check requires a World");
            }
            worldState.update(world, cell.worldPos, session, cell.previewEntry);
            if (!world.isBlockLoaded(cell.worldPos, false)) {
                worldState.setError(new PatternStringError("gregtech.multiblock.pattern.error.unloaded"));
                return false;
            }
        }
        if (!checkElement(cell.element, session, operation)) {
            return false;
        }
        if (updateCache && !operation.readsSnapshot()) {
            recordLiveCacheCell(cell);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean checkElement(@NotNull IStructureElement<?> element,
                                 @Nullable StructureMatchSession session,
                                 @NotNull StructureEvaluationContext.Operation operation) {
        Object controller = session == null ? null : session.getControllerContext();
        evaluationContext.update(controller, session, worldState, operation);
        return evaluationContext.transaction(((IStructureElement<Object>) element)::match);
    }

    private boolean failForMissingInternalSessionRequirements(@NotNull StructureMatchSession session) {
        StructureMatchCollector.Validation validation =
                StructureMatchCollector.validate(session.getOperationState());
        if (validation.success) {
            missingAbilities = Collections.emptyMap();
            return false;
        }
        missingAbilities = validation.missingAbilities.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new HashMap<>(validation.missingAbilities));
        worldState.setError(validation.error == null
                ? new PatternStringError(validation.errorMessage == null
                        ? "gregtech.multiblock.pattern.error.requirements"
                        : validation.errorMessage)
                : validation.error);
        return true;
    }

    private void recordLiveCacheCell(@NotNull FixedStructureCell cell) {
        IBlockState blockState = worldState.getCachedBlockState();
        if (blockState == null) return;
        TileEntity tileEntity = blockState.getBlock().hasTileEntity(blockState)
                ? worldState.getTileEntity() : null;
        if (tileEntity instanceof IGregTechTileEntity gtte && !gtte.isValid()) {
            cache.put(cell.worldPos.toLong(), new BlockInfo(blockState, null));
            return;
        }
        Object cacheInfo = tileEntity instanceof IGregTechTileEntity gtte && gtte.getMetaTileEntity() != null
                ? new CachedMetaTileEntityInfo(gtte.getMetaTileEntity()) : null;
        cache.put(cell.worldPos.toLong(), new BlockInfo(blockState, tileEntity, cacheInfo));
    }

    public Map<BlockPos, BlockInfo> getAllStructureBlocks(@Nullable World world, @NotNull BlockPos centerPos,
                                                          @NotNull StructureOrientation orientation) {
        Map<BlockPos, BlockInfo> blocks = new HashMap<>();
        if (!cache.isEmpty()) {
            for (Long2ObjectMap.Entry<BlockInfo> entry : cache.long2ObjectEntrySet()) {
                BlockPos pos = BlockPos.fromLong(entry.getLongKey());
                if (pos.equals(centerPos) || (world != null && !world.isBlockLoaded(pos))) continue;
                if (entry.getValue().getBlockState().getBlock() != Blocks.AIR) {
                    blocks.put(pos, entry.getValue());
                }
            }
            return blocks;
        }
        PieceTemplate.AisleDef[] aisles = template.getAisles();
        int[] repetitions = new int[aisles.length];
        for (int c = 0; c < repetitions.length; c++) {
            repetitions[c] = (formedRepetitionCount != null && c < formedRepetitionCount.length)
                    ? formedRepetitionCount[c] : aisles[c].minRepeat();
        }
        visitFixedStructureCells(repetitions, centerPos, orientation, 0, 0, 0, (cell, layerCounts) -> {
            BlockPos pos = cell.worldPos;
            if (pos.equals(centerPos) || world == null || !world.isBlockLoaded(pos)) return;
            IBlockState blockState = world.getBlockState(pos);
            if (blockState.getBlock() != Blocks.AIR) {
                blocks.put(pos, new BlockInfo(blockState, world.getTileEntity(pos)));
            }
        });
        return blocks;
    }

    @NotNull
    public LongSet getFixedTemplateWorldPositions(@NotNull BlockPos centerPos,
                                                  @NotNull StructureOrientation orientation) {
        PieceTemplate.AisleDef[] aisles = template.getAisles();
        int[] repetitions = new int[aisles.length];
        for (int i = 0; i < aisles.length; i++) {
            if (aisles[i].minRepeat() != aisles[i].maxRepeat()) {
                throw new IllegalStateException("Cannot expand candidate positions for a repeatable template");
            }
            repetitions[i] = aisles[i].minRepeat();
        }
        LongOpenHashSet positions = new LongOpenHashSet();
        visitFixedStructureCells(repetitions, centerPos, orientation, 0, 0, 0,
                (cell, layerCounts) -> positions.add(cell.worldPos.toLong()));
        return positions;
    }

    // --- Delegated build / hint / preview entry points ---

    @NotNull
    public StructureBuildResult autoBuildAtWithResult(@NotNull EntityPlayer player,
                                                      @NotNull MultiblockControllerBase controllerBase,
                                                      @NotNull StructureCellTraversal traversal,
                                                      @Nullable Map<String, Integer> channelValues,
                                                      @Nullable AbilityPlacementTracker abilityTracker,
                                                      @NotNull StructureEvaluationContext.Operation operation,
                                                      @NotNull ItemStack triggerStack,
                                                      @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                                      boolean useNetworkStock) {
        return PieceAutoBuilder.autoBuild(this, player, controllerBase, traversal, channelValues,
                abilityTracker, operation, triggerStack, cellOverrides, useNetworkStock);
    }

    @NotNull
    public StructureHintResult spawnHintsAtWithResult(@NotNull World world,
                                                      @NotNull MultiblockControllerBase controllerBase,
                                                      @NotNull StructureCellTraversal traversal,
                                                      @Nullable Map<String, Integer> channelValues,
                                                      @NotNull ItemStack triggerStack) {
        return PieceAutoBuilder.spawnHints(this, world, controllerBase, traversal, channelValues, triggerStack);
    }

    @NotNull
    public PreviewCells createPreviewCells(@NotNull int[] repetition,
                                           @Nullable Map<String, Integer> channelValues,
                                           @Nullable AbilityPlacementTracker abilityTracker) {
        return createPreviewCells(repetition, channelValues, DEFAULT_PREVIEW_ORIENTATION, abilityTracker);
    }

    @NotNull
    public PreviewCells createPreviewCells(@NotNull int[] repetition,
                                           @Nullable Map<String, Integer> channelValues,
                                           @NotNull StructureOrientation previewOrientation,
                                           @Nullable AbilityPlacementTracker abilityTracker) {
        return PiecePreviewBuilder.createPreviewCells(
                this, repetition, channelValues, previewOrientation, abilityTracker);
    }

    @NotNull
    public PreviewCellTask createPreviewCellTask(@NotNull int[] repetition,
                                                 @Nullable Map<String, Integer> channelValues,
                                                 @NotNull StructureOrientation previewOrientation) {
        return new PreviewCellTask(repetition, channelValues, previewOrientation);
    }

    // --- Shared fixed-cell traversal helpers ---

    int[] calculateRepetitionsFromChannels(@Nullable Map<String, Integer> channelValues) {
        PieceTemplate.AisleDef[] aisles = template.getAisles();
        int[] repetitions = new int[aisles.length];
        for (int i = 0; i < aisles.length; i++) {
            repetitions[i] = aisles[i].maxRepeat();
        }
        if (channelValues == null || channelValues.isEmpty()) {
            return repetitions;
        }
        for (int i = 0; i < aisles.length; i++) {
            if (aisles[i].minRepeat() == aisles[i].maxRepeat()) continue;
            String channelName = aisles[i].channelName();
            if (channelName != null && channelValues.containsKey(channelName)) {
                repetitions[i] = resolveRepetitionValue(
                        channelValues.get(channelName), aisles[i].minRepeat(), aisles[i].maxRepeat());
            }
        }
        return repetitions;
    }

    public static int resolveRepetitionValue(int value, int min, int max) {
        if (value <= 0) return max;
        if (value == 1) return min;
        return Math.max(min, Math.min(max, value));
    }

    void visitFixedStructureCells(@NotNull int[] repetitions, @NotNull BlockPos centerPos,
                                  @NotNull StructureOrientation orientation,
                                  int xOffset, int yOffset, int zOffset,
                                  @NotNull FixedStructureCellVisitor visitor) {
        int fingerLength = template.getZLength();
        int z = -template.getCenterOffset().maxZ();
        for (int c = 0; c < fingerLength; c++) {
            int repetitionCount = c < repetitions.length ? repetitions[c] : 0;
            for (int r = 0; r < repetitionCount; r++) {
                Map<StructureElementPreview.CandidateGroup, Integer> previewLayerCounts = new HashMap<>();
                visitFixedStructureSlice(c, r, z, centerPos, orientation, xOffset, yOffset, zOffset, cell -> {
                    visitor.visit(cell, previewLayerCounts);
                    return true;
                });
                z++;
            }
        }
    }

    private boolean visitFixedStructureSlice(int aisleIndex, int repetitionIndex, int localZ,
                                             @NotNull BlockPos centerPos, @NotNull StructureOrientation orientation,
                                             int xOffset, int yOffset, int zOffset,
                                             @NotNull FixedStructureCellPredicate visitor) {
        PieceTemplate.CenterOffset centerOffset = template.getCenterOffset();
        int thumbLength = template.getYLength();
        int palmLength = template.getXLength();
        for (int b = 0, y = -centerOffset.y(); b < thumbLength; b++, y++) {
            for (int a = 0, x = -centerOffset.x(); a < palmLength; a++, x++) {
                if (!visitor.visit(createFixedStructureCell(
                        aisleIndex, repetitionIndex, a, b, x, y, localZ,
                        centerPos, orientation, xOffset, yOffset, zOffset))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean visitFixedStructureCellsWhere(@NotNull BlockPos centerPos,
                                                  @NotNull StructureOrientation orientation,
                                                  int xOffset, int yOffset, int zOffset,
                                                  @NotNull FixedStructureCellFilter filter,
                                                  @NotNull FixedStructureCellPredicate visitor) {
        PieceTemplate.CenterOffset centerOffset = template.getCenterOffset();
        for (int c = 0, localZ = -centerOffset.maxZ(); c < template.getZLength(); c++, localZ++) {
            for (int b = 0, y = -centerOffset.y(); b < template.getYLength(); b++, y++) {
                for (int a = 0, x = -centerOffset.x(); a < template.getXLength(); a++, x++) {
                    if (filter.includes(a, b, c) && !visitor.visit(createFixedStructureCell(
                            c, 0, a, b, x, y, localZ, centerPos, orientation, xOffset, yOffset, zOffset))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @NotNull
    private FixedStructureCell createFixedStructureCell(int aisleIndex, int repetitionIndex,
                                                        int elementX, int elementY,
                                                        int localX, int localY, int localZ,
                                                        @NotNull BlockPos centerPos,
                                                        @NotNull StructureOrientation orientation,
                                                        int xOffset, int yOffset, int zOffset) {
        IStructureElement<?> element = template.getElements()[aisleIndex][elementY][elementX];
        BlockPos pos = RelativeDirection.setActualRelativeOffset(
                        localX + xOffset, localY + yOffset, localZ + zOffset,
                        orientation.getStructureFront(), orientation.getUp(),
                        orientation.isFlipped(), template.getStructureDir())
                .add(centerPos);
        return new FixedStructureCell(pos, element,
                StructureElementPreviewEntry.of(element.getPreview(), PiecePreviewBuilder.previewTooltip(element)));
    }

    // --- Nested types ---

    @FunctionalInterface
    interface FixedStructureCellVisitor {
        void visit(@NotNull FixedStructureCell cell,
                   @NotNull Map<StructureElementPreview.CandidateGroup, Integer> layerCounts);
    }

    @FunctionalInterface
    private interface FixedStructureCellPredicate {
        boolean visit(@NotNull FixedStructureCell cell);
    }

    @FunctionalInterface
    private interface FixedStructureCellFilter {
        boolean includes(int elementXIndex, int elementYIndex, int aisleIndex);
    }

    static final class FixedStructureCell {
        @NotNull
        final BlockPos worldPos;
        @NotNull
        final IStructureElement<?> element;
        @NotNull
        final StructureElementPreviewEntry previewEntry;

        private FixedStructureCell(@NotNull BlockPos worldPos,
                                   @NotNull IStructureElement<?> element,
                                   @NotNull StructureElementPreviewEntry previewEntry) {
            this.worldPos = worldPos;
            this.element = element;
            this.previewEntry = previewEntry;
        }
    }

    static final class Checkpoint {

        private final Long2ObjectMap<BlockInfo> cache;
        private final int cachedXOffset;
        private final int cachedYOffset;
        private final int cachedZOffset;
        private final boolean cacheOffsetsRecorded;
        private final int[] formedRepetitionCount;
        private final Map<MultiblockAbility<?>, Integer> missingAbilities;

        private Checkpoint(@NotNull PieceRuntimeState state) {
            this.cache = new Long2ObjectOpenHashMap<>(state.cache);
            this.cachedXOffset = state.cachedXOffset;
            this.cachedYOffset = state.cachedYOffset;
            this.cachedZOffset = state.cachedZOffset;
            this.cacheOffsetsRecorded = state.cacheOffsetsRecorded;
            this.formedRepetitionCount = state.formedRepetitionCount.clone();
            this.missingAbilities = state.missingAbilities;
        }

        @NotNull
        Long2ObjectMap<BlockInfo> copyCache() {
            return new Long2ObjectOpenHashMap<>(cache);
        }
    }

    public static class PreviewCells {

        @NotNull
        private final Map<BlockPos, BlockInfo> blocks;
        @NotNull
        private final Map<BlockPos, StructureElementPreviewEntry> previewEntries;
        @NotNull
        private final BlockPos center;
        private final int minX, minY, minZ, maxX, maxY, maxZ;

        protected PreviewCells(@NotNull Map<BlockPos, BlockInfo> blocks,
                               @NotNull Map<BlockPos, StructureElementPreviewEntry> previewEntries,
                               @NotNull BlockPos center,
                               int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.blocks = blocks.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(blocks));
            this.previewEntries = previewEntries.isEmpty()
                    ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(previewEntries));
            this.center = center;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }

        @NotNull
        public Map<BlockPos, BlockInfo> getBlocks() { return blocks; }

        @NotNull
        public Map<BlockPos, StructureElementPreviewEntry> getPreviewEntries() { return previewEntries; }

        public boolean isEmpty() {
            for (BlockInfo info : blocks.values()) {
                if (PiecePreviewBuilder.isVisiblePreviewBlock(info)) {
                    return false;
                }
            }
            return true;
        }

        @NotNull
        public BlockPos getCenter() { return center; }

        @NotNull
        public BlockInfo[][][] toBlockArray() {
            if (blocks.isEmpty()) {
                return new BlockInfo[][][]{{{BlockInfo.EMPTY}}};
            }
            BlockInfo[][][] result = (BlockInfo[][][]) Array.newInstance(
                    BlockInfo.class, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
            blocks.forEach((pos, info) ->
                    result[pos.getX() - minX][pos.getY() - minY][pos.getZ() - minZ] = info);
            return result;
        }

        int minX() { return minX; }
        int minY() { return minY; }
        int minZ() { return minZ; }
        int maxX() { return maxX; }
        int maxY() { return maxY; }
        int maxZ() { return maxZ; }
    }

    @FunctionalInterface
    public interface PreviewCellConsumer {
        void accept(@NotNull BlockPos pos,
                    @NotNull BlockInfo info,
                    @NotNull StructureElementPreviewEntry previewEntry);
    }

    public final class PreviewCellTask {

        private final int[] repetition;
        @Nullable
        private final Map<String, Integer> channelValues;
        @NotNull
        private final StructureOrientation previewOrientation;
        private final PiecePreviewBuilder.PreviewTraversalState previewState =
                new PiecePreviewBuilder.PreviewTraversalState();
        private final int palmLength = template.getXLength();
        private final int thumbLength = template.getYLength();
        private final int fingerLength = template.getZLength();
        private final int centerX = template.getCenterOffset().x();
        private final int centerY = template.getCenterOffset().y();
        private int aisleIndex;
        private int repetitionIndex;
        private int elementX;
        private int elementY;
        private int localZ = -template.getCenterOffset().maxZ();
        private Map<StructureElementPreview.CandidateGroup, Integer> previewLayerCounts = new HashMap<>();
        private long processedCellCount;
        private final long totalCellCount;
        private boolean complete;

        private PreviewCellTask(@NotNull int[] repetition,
                                @Nullable Map<String, Integer> channelValues,
                                @NotNull StructureOrientation previewOrientation) {
            this.repetition = repetition.clone();
            this.channelValues = channelValues;
            this.previewOrientation = previewOrientation;
            long total = 0L;
            long cellsPerSlice = (long) palmLength * thumbLength;
            for (int i = 0; i < fingerLength; i++) {
                int reps = i < this.repetition.length ? this.repetition[i] : 0;
                total += Math.max(0, reps) * cellsPerSlice;
            }
            this.totalCellCount = total;
            this.complete = total == 0L;
        }

        public int advance(int maximumCells, @NotNull PreviewCellConsumer consumer) {
            if (complete || maximumCells <= 0) {
                return 0;
            }
            int processed = 0;
            while (processed < maximumCells && !complete) {
                skipFinishedAisles();
                if (aisleIndex >= fingerLength) {
                    complete = true;
                    break;
                }
                IStructureElement<?> element = template.getElements()[aisleIndex][elementY][elementX];
                StructureElementPreview preview = element.getPreview();
                if (!preview.isEmpty()) {
                    BlockInfo info = PiecePreviewBuilder.selectPreviewBlockInfo(
                            preview, previewLayerCounts, previewState, channelValues, null);
                    if (PiecePreviewBuilder.isVisiblePreviewBlock(info)) {
                        BlockPos pos = RelativeDirection.setActualRelativeOffset(
                                elementX - centerX, elementY - centerY, localZ,
                                previewOrientation.getStructureFront(), previewOrientation.getUp(),
                                previewOrientation.isFlipped(), template.getStructureDir());
                        consumer.accept(pos, info,
                                StructureElementPreviewEntry.of(preview, PiecePreviewBuilder.previewTooltip(element)));
                    }
                }
                advancePosition();
                processed++;
                processedCellCount++;
            }
            return processed;
        }

        public boolean isComplete() { return complete; }
        public long getProcessedCellCount() { return processedCellCount; }
        public long getTotalCellCount() { return totalCellCount; }

        public float getProgress() {
            return totalCellCount == 0L ? 1.0F : Math.min(1.0F, (float) processedCellCount / totalCellCount);
        }

        private void skipFinishedAisles() {
            while (aisleIndex < fingerLength) {
                int reps = aisleIndex < repetition.length ? repetition[aisleIndex] : 0;
                if (repetitionIndex < Math.max(0, reps)) return;
                aisleIndex++;
                repetitionIndex = 0;
                elementX = 0;
                elementY = 0;
            }
        }

        private void advancePosition() {
            if (++elementX < palmLength) return;
            elementX = 0;
            if (++elementY < thumbLength) return;
            elementY = 0;
            repetitionIndex++;
            localZ++;
            previewLayerCounts = new HashMap<>();
        }
    }

    private static final class CachedMetaTileEntityInfo {
        private final MetaTileEntity instance;
        private final ResourceLocation id;

        private CachedMetaTileEntityInfo(@NotNull MetaTileEntity instance) {
            this.instance = instance;
            this.id = instance.metaTileEntityId;
        }

        private boolean matches(@NotNull MetaTileEntity current) {
            return current == instance && id.equals(current.metaTileEntityId);
        }

        @Override
        public String toString() {
            return id.toString();
        }
    }
}
