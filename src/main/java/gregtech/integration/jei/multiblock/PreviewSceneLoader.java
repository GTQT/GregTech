package gregtech.integration.jei.multiblock;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.registry.MBPattern;
import gregtech.api.pattern.MultiPiecePreviewAssembler;
import gregtech.api.pattern.StructureElementPreviewEntry;
import gregtech.api.pattern.StructureFailureTrace;
import gregtech.api.pattern.StructureOrientation;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.GregFakePlayer;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.client.renderer.handler.MetaTileEntityRenderer;
import gregtech.client.renderer.scene.PreviewBlockAccess;
import gregtech.client.renderer.scene.StructurePreviewRenderer;
import gregtech.client.renderer.scene.WorldSceneRenderer;
import gregtech.client.utils.RenderUtil;
import gregtech.client.utils.TrackedDummyWorld;
import gregtech.common.ConfigHolder;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.BlockRenderer;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Translation;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import javax.vecmath.Vector3f;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Client-side incremental loader, {@link MBPattern} / {@link StructurePreviewRenderer} owner,
 * layer filter, and 3D scene/overlay renderer for multiblock previews.
 */
@SideOnly(Side.CLIENT)
public final class PreviewSceneLoader {

    private static final long FRAME_BUDGET_NANOS = 6_000_000L;
    private static final int ASSEMBLY_BATCH = 512;
    private static final int WORLD_BATCH = 256;
    private static final int PARTS_BATCH = 64;
    private static final int VBO_BATCH = 128;

    private final MultiblockControllerBase controller;
    private final StructurePreviewModel model;

    @Nullable
    private MBPattern[] patterns;
    @Nullable
    private StructurePreviewRenderer previewRenderer;
    @Nullable
    private MultiblockControllerBase previewController;
    @Nullable
    private PreviewLoadTask loadTask;
    @Nullable
    private String loadFailure;
    private boolean rendererContainsFullStructure;
    @NotNull
    private EnumFacing previewControllerFacing = EnumFacing.SOUTH;
    @Nullable
    private Runnable previewReadyListener;
    private long lastClickDiagnostic;

    PreviewSceneLoader(@NotNull MultiblockControllerBase controller, @NotNull StructurePreviewModel model) {
        this.controller = controller;
        this.model = model;
    }

    public boolean hasLivePreview() {
        return patterns != null && patterns.length > 0 && !patterns[0].isDisposed();
    }

    @Nullable
    public StructurePreviewRenderer getCurrentRenderer() {
        return hasLivePreview() ? previewRenderer : null;
    }

    @NotNull
    public List<ItemStack> getPreviewParts() {
        return hasLivePreview() ? patterns[0].getParts() : Collections.emptyList();
    }

    public int getPreviewBlockCount() {
        int total = 0;
        for (ItemStack stack : getPreviewParts()) {
            if (stack != null && !stack.isEmpty()) total += stack.getCount();
        }
        return total;
    }

    public int getMaxLayerIndex() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        return renderer == null ? -1 : (int) ((TrackedDummyWorld) renderer.world).getSize().getY() - 1;
    }

    @Nullable
    public Vector3f getCameraEye() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        return renderer == null ? null : renderer.getEyePos();
    }

    public void markDirty() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer != null) renderer.markFBODirty();
    }

    public boolean hasFailure() {
        return loadFailure != null;
    }

    @NotNull
    public String getFailureMessage() {
        return loadFailure == null ? "" : loadFailure;
    }

    public boolean isLoading() {
        return loadTask != null;
    }

    @Nullable
    String getLoadingStageTranslationKey() {
        return loadTask == null ? null : loadTask.stage.translationKey;
    }

    public float getProgress() {
        PreviewLoadTask task = loadTask;
        return task == null ? (hasLivePreview() ? 1.0F : 0.0F) : task.getProgress();
    }

    public void setPreviewReadyListener(@Nullable Runnable listener) {
        this.previewReadyListener = listener;
    }

    @NotNull
    EnumFacing getPreviewControllerFacing() {
        return previewControllerFacing;
    }

    boolean ensureLoadStarted() {
        if (hasLivePreview() || loadTask != null || loadFailure != null) return false;
        startLoading();
        return true;
    }

    void startLoading() {
        long start = System.nanoTime();
        releasePatterns();
        cancelLoading();
        loadFailure = null;
        rendererContainsFullStructure = false;
        previewControllerFacing = EnumFacing.SOUTH;
        model.resetForReload();
        model.initializeMetadata();
        model.applyMinimumAbilityCounts();
        Map<String, Integer> channels = model.getChannelValues();
        loadTask = new PreviewLoadTask(model.hasWorldController()
                ? controller.beginIncrementalMultiPiecePreview(
                        channels, StructureOrientation.fromController(controller), model.getCellOverrides())
                : controller.beginIncrementalMultiPiecePreview(channels));
        GTLog.logger.debug("[JEIMultiblockPreview] started incremental loading controller={} channels={} ms={}",
                controller.metaTileEntityId, new TreeMap<>(channels), (System.nanoTime() - start) / 1_000_000L);
    }

    public void advanceLoading() {
        PreviewLoadTask task = loadTask;
        if (task == null) return;
        try {
            task.advance(System.nanoTime() + FRAME_BUDGET_NANOS);
        } catch (RuntimeException e) {
            task.dispose();
            loadTask = null;
            loadFailure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            GTLog.logger.error("[JEIMultiblockPreview] failed to incrementally initialize controller={} channels={}",
                    controller.metaTileEntityId, model.copyPreviewChannels(), e);
            return;
        }
        if (task.stage != PreviewLoadStage.COMPLETE || task.pattern == null) return;

        this.patterns = new MBPattern[] { task.pattern };
        this.previewRenderer = task.renderer;
        this.rendererContainsFullStructure = true;
        model.onPreviewLoaded(task.previewEntries, task.abilityCounts, task.abilityGroupCounts);
        GregTechAPI.addPatterns(controller.metaTileEntityId, patterns);
        loadTask = null;
        GTLog.logger.debug("[JEIMultiblockPreview] initialized controller={} channels={} blocks={} ms={}",
                controller.metaTileEntityId, model.copyPreviewChannels(),
                task.blockMap == null ? 0 : task.blockMap.size(),
                (System.nanoTime() - task.startedNanos) / 1_000_000L);
        if (previewReadyListener != null) previewReadyListener.run();
    }

    void cancelLoading() {
        if (loadTask != null) {
            loadTask.dispose();
            loadTask = null;
        }
    }

    void releasePatterns() {
        MBPattern[] previous = this.patterns;
        this.patterns = null;
        this.previewRenderer = null;
        if (previous == null) return;
        GregTechAPI.removePatterns(controller.metaTileEntityId, previous);
        for (MBPattern pattern : previous) {
            if (pattern != null) pattern.dispose();
        }
    }

    void releaseAll() {
        cancelLoading();
        loadFailure = null;
        rendererContainsFullStructure = false;
        releasePatterns();
    }

    void applyLayer(int newLayer, @NotNull PreviewCameraController camera) {
        model.setLayerIndex(newLayer);
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null) return;
        TrackedDummyWorld world = (TrackedDummyWorld) renderer.world;
        camera.resetCenter(world, renderer, newLayer);
        renderer.disableClipPlanes();
        if (newLayer == -1 && rendererContainsFullStructure) return;
        renderer.renderedBlocks.clear();
        int minY = (int) world.getMinPos().getY();
        Collection<BlockPos> renderBlocks = newLayer == -1
                ? world.renderedBlocks
                : world.renderedBlocks.stream()
                        .filter(pos -> pos.getY() - minY == newLayer)
                        .collect(Collectors.toSet());
        renderer.addRenderedBlocks(renderBlocks);
        rendererContainsFullStructure = newLayer == -1;
    }

    void applyHiddenRenderBlock() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null) return;
        BlockPos selected = model.getSelectedBlock();
        BlockPos hidden = selected != null && !model.getCandidates().isEmpty() ? selected : null;
        if (!Objects.equals(renderer.getHiddenBlock(), hidden)) {
            renderer.setHiddenBlock(hidden);
        }
    }

    @Nullable
    public RayTraceResult pick(int mouseX, int mouseY, int x, int y, int width, int height) {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        RayTraceResult hit = renderer == null ? null : renderer.pick(mouseX, mouseY, x, y, width, height);
        long now = System.currentTimeMillis();
        if (ConfigHolder.misc.debug && now - lastClickDiagnostic >= 5000) {
            GTLog.logger.info(
                    "[JEIMultiblockPreview] click controller={} mouse=({}, {}) viewport=({}, {}, {}, {}) hit={} blocks={}",
                    controller.metaTileEntityId, mouseX, mouseY, x, y, width, height,
                    hit == null ? "none" : hit.getBlockPos(),
                    renderer == null ? 0 : renderer.renderedBlocks.size());
            lastClickDiagnostic = now;
        }
        return hit;
    }

    public void renderScene(int x, int y, int width, int height, int mouseX, int mouseY, boolean cleanupLighting) {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null || width <= 0 || height <= 0) return;
        PreviewCameraController.matchBufferAspect(renderer, width, height);
        GlStateManager.pushMatrix();
        GlStateManager.pushAttrib();
        try {
            GlStateManager.enableRescaleNormal();
            renderer.render(x, y, width, height, mouseX, mouseY);
        } finally {
            GlStateManager.popAttrib();
            GlStateManager.popMatrix();
        }
        if (cleanupLighting) {
            GlStateManager.disableRescaleNormal();
            GlStateManager.disableLighting();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void renderBlockOverlay(@Nullable BlockPos pos, int r, int g, int b) {
        if (pos == null) return;
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GlStateManager.translate(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        GlStateManager.scale(1.01, 1.01, 1.01);

        GlStateManager.disableTexture2D();
        CCRenderState renderState = CCRenderState.instance();
        renderState.startDrawing(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR,
                Tessellator.getInstance().getBuffer());
        ColourMultiplier multiplier = new ColourMultiplier(0);
        renderState.setPipeline(new Translation(-0.5, -0.5, -0.5), multiplier);
        BlockRenderer.BlockFace blockFace = new BlockRenderer.BlockFace();
        renderState.setModel(blockFace);
        int packed = RenderUtil.packColor(r, g, b, 255);
        for (EnumFacing renderSide : EnumFacing.VALUES) {
            multiplier.colour = packed;
            blockFace.loadCuboidFace(Cuboid6.full, renderSide.getIndex());
            renderState.render();
        }
        renderState.draw();
        GlStateManager.scale(1 / 1.01, 1 / 1.01, 1 / 1.01);
        GlStateManager.translate(-(pos.getX() + 0.5), -(pos.getY() + 0.5), -(pos.getZ() + 0.5));
        GlStateManager.enableTexture2D();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1, 1, 1, 1);
    }

    private void renderCandidateBlockAtPosition(@NotNull World world, @NotNull BlockPos pos) {
        model.advanceCandidateCycle();
        BlockInfo candidateInfo = model.getCurrentCyclingCandidateBlock();
        if (candidateInfo == null) return;
        PreviewBlockAccess candidateAccess = new PreviewBlockAccess(world, pos, candidateInfo);
        IBlockState candidateState = candidateInfo.getBlockState().getActualState(candidateAccess, pos);

        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Minecraft mc = Minecraft.getMinecraft();
        mc.renderEngine.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        BlockRendererDispatcher dispatcher = mc.getBlockRendererDispatcher();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        BlockRenderLayer oldLayer = MinecraftForgeClient.getRenderLayer();
        TileEntity candidateTile = candidateInfo.getTileEntity();
        World previousWorld = candidateTile == null ? null : candidateTile.getWorld();
        BlockPos previousPos = candidateTile == null ? null : candidateTile.getPos();
        if (candidateTile != null) {
            candidateTile.setWorld(world);
            candidateTile.setPos(pos);
        }
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1.0F, -1.0F);
        try {
            for (BlockRenderLayer layer : BlockRenderLayer.values()) {
                ForgeHooksClient.setRenderLayer(layer);
                if (!candidateState.getBlock().canRenderInLayer(candidateState, layer)) continue;
                WorldSceneRenderer.setDefaultPassRenderState(layer == BlockRenderLayer.TRANSLUCENT ? 1 : 0);
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                if (candidateState.getRenderType() == MetaTileEntityRenderer.BLOCK_RENDER_TYPE) {
                    MetaTileEntityRenderer.INSTANCE.renderBlock(candidateAccess, pos, candidateState, buffer);
                } else {
                    dispatcher.renderBlock(candidateState, pos, candidateAccess, buffer);
                }
                Tessellator.getInstance().draw();
            }
        } finally {
            ForgeHooksClient.setRenderLayer(oldLayer);
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
            if (candidateTile != null) {
                candidateTile.setWorld(previousWorld);
                candidateTile.setPos(previousPos);
            }
        }
        GlStateManager.disableBlend();
    }

    @Nullable
    private MultiblockControllerBase resolvePreviewController(@NotNull Map<BlockPos, BlockInfo> blockMap) {
        MultiblockControllerBase matched = null;
        BlockPos matchedPos = null;
        MultiblockControllerBase fallback = null;
        BlockPos fallbackPos = null;
        for (Entry<BlockPos, BlockInfo> entry : blockMap.entrySet()) {
            if (!(entry.getValue().getTileEntity() instanceof IGregTechTileEntity gtte) ||
                    !(gtte.getMetaTileEntity() instanceof MultiblockControllerBase previewController)) {
                continue;
            }
            if (matchedPos == null && controller.metaTileEntityId.equals(previewController.metaTileEntityId)) {
                matched = previewController;
                matchedPos = entry.getKey();
                break;
            } else if (fallbackPos == null && controller.getClass().isInstance(previewController)) {
                fallback = previewController;
                fallbackPos = entry.getKey();
            }
        }
        if (matchedPos == null) {
            matched = fallback;
            matchedPos = fallbackPos;
        }
        if (matched != null) {
            this.previewController = matched;
            this.previewControllerFacing = matched.getFrontFacing();
            if (matchedPos != null && !controller.metaTileEntityId.equals(matched.metaTileEntityId)) {
                MetaTileEntity copy = controller.createMetaTileEntity(null);
                MetaTileEntityHolder holder = new MetaTileEntityHolder();
                holder.setMetaTileEntity(copy);
                holder.getMetaTileEntity().onPlacement();
                holder.getMetaTileEntity().setFrontFacing(matched.getFrontFacing());
                blockMap.put(matchedPos, new BlockInfo(copy.getBlock().getDefaultState(), holder));
                if (copy instanceof MultiblockControllerBase copyController) {
                    this.previewController = copyController;
                }
            }
        }
        return matched;
    }

    /**
     * 预览世界不会把成形结果反馈给玩家；这里把 dummy world 中主控的真实检查结果打到日志，
     * 便于区分“预览摆法不对”和“预览/现实检查条件不同”。
     */
    private void logPreviewStructureFailure() {
        MultiblockControllerBase preview = this.previewController;
        if (preview == null || preview.getWorld() == null) return;
        if (!preview.isStructureFormed()) {
            try {
                preview.checkStructurePattern();
            } catch (RuntimeException e) {
                GTLog.logger.warn("[JEIMultiblockPreview] controller={} structure check threw in dummy world at {}",
                        preview.metaTileEntityId, preview.getPos(), e);
                return;
            }
        }
        if (preview.isStructureFormed()) {
            GTLog.logger.debug("[JEIMultiblockPreview] controller={} formed in dummy world at {}",
                    preview.metaTileEntityId, preview.getPos());
            return;
        }

        StructureRuntime runtime = preview.getStructureRuntime();
        StructureFailureTrace failure = runtime == null ? null : runtime.getLastFailure();
        if (failure == null) {
            GTLog.logger.warn(
                    "[JEIMultiblockPreview] controller={} did NOT form in dummy world at {}; no failure trace (runtime={})",
                    preview.metaTileEntityId, preview.getPos(), runtime == null ? "null" : "present");
            return;
        }

        GTLog.logger.warn("[JEIMultiblockPreview] controller={} did NOT form in dummy world at {}: {}",
                preview.metaTileEntityId, preview.getPos(), failure.describeForCommand());
        GTLog.logger.warn("[JEIMultiblockPreview]   orientation={}", failure);
        GTLog.logger.warn("[JEIMultiblockPreview]   abilityLimits={}",
                preview.getStructureDefinitionForTooling().getCompiledPattern().getAbilityLimits());
        BlockPos errorPos = failure.getErrorPos();
        if (errorPos != null) {
            GTLog.logger.warn("[JEIMultiblockPreview]   errorPos={} actualBlock={}",
                    errorPos, preview.getWorld().getBlockState(errorPos));
        }
        GTLog.logger.warn("[JEIMultiblockPreview]   channels={}", model.copyPreviewChannels());
    }

    private static void collectStructureBlock(@NotNull World world, @NotNull BlockPos pos, @NotNull BlockInfo blockInfo,
                                              @NotNull Map<ItemStack, PartInfo> partsMap) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        ItemStack stack = StructurePreviewModel.stackFromTileEntity(world.getTileEntity(pos));
        if (stack.isEmpty()) {
            stack = block.getPickBlock(state, new RayTraceResult(Vec3d.ZERO, EnumFacing.UP, pos), world, pos,
                    new GregFakePlayer(world));
        }
        if (stack.isEmpty()) stack = GTUtility.toItem(state);
        if (stack.isEmpty()) {
            NonNullList<ItemStack> drops = NonNullList.create();
            block.getDrops(drops, world, pos, state, 0);
            if (!drops.isEmpty() && !drops.get(0).isEmpty()) stack = drops.get(0);
        }
        if (!stack.isEmpty()) {
            partsMap.computeIfAbsent(stack, key -> new PartInfo(key, blockInfo)).amount++;
        }
    }

    private enum PreviewLoadStage {
        ASSEMBLING("gregtech.multiblock.preview.loading_assemble"),
        POPULATING_WORLD("gregtech.multiblock.preview.loading_world"),
        COLLECTING_PARTS("gregtech.multiblock.preview.loading_parts"),
        UPLOADING_MESH("gregtech.multiblock.preview.loading_mesh"),
        COMPLETE("gregtech.multiblock.preview.loading_complete");

        final String translationKey;

        PreviewLoadStage(@NotNull String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private final class PreviewLoadTask {

        final MultiPiecePreviewAssembler.IncrementalPreview previewBuild;
        final long startedNanos = System.nanoTime();
        PreviewLoadStage stage = PreviewLoadStage.ASSEMBLING;
        Map<BlockPos, BlockInfo> blockMap;
        Map<BlockPos, StructureElementPreviewEntry> previewEntries = Collections.emptyMap();
        Iterator<Entry<BlockPos, BlockInfo>> worldBlocks;
        Iterator<Entry<BlockPos, BlockInfo>> partBlocks;
        TrackedDummyWorld world;
        StructurePreviewRenderer renderer;
        final Map<ItemStack, PartInfo> partsMap = new Object2ObjectOpenCustomHashMap<>(
                ItemStackHashStrategy.comparingAllButCount());
        int populatedBlocks;
        int collectedParts;
        MBPattern pattern;
        Map<MultiblockAbility<?>, Integer> abilityCounts = Collections.emptyMap();
        Map<MultiblockAbility<?>, Integer> abilityGroupCounts = Collections.emptyMap();

        PreviewLoadTask(@NotNull MultiPiecePreviewAssembler.IncrementalPreview previewBuild) {
            this.previewBuild = previewBuild;
        }

        void advance(long deadlineNanos) {
            while (System.nanoTime() < deadlineNanos && stage != PreviewLoadStage.COMPLETE) {
                switch (stage) {
                    case ASSEMBLING -> advanceAssembly();
                    case POPULATING_WORLD -> advanceWorld(deadlineNanos);
                    case COLLECTING_PARTS -> advanceParts(deadlineNanos);
                    case UPLOADING_MESH -> advanceMesh();
                    case COMPLETE -> { return; }
                }
                if (stage == PreviewLoadStage.ASSEMBLING || stage == PreviewLoadStage.UPLOADING_MESH) {
                    return;
                }
            }
        }

        private void advanceAssembly() {
            previewBuild.advance(ASSEMBLY_BATCH);
            if (!previewBuild.isComplete()) return;
            blockMap = new HashMap<>(previewBuild.getBlocks());
            previewEntries = new HashMap<>(previewBuild.getPreviewEntries());
            model.onPreviewAssembled(previewBuild.getNormalizationOffset());
            abilityCounts = previewBuild.getAbilityCounts();
            abilityGroupCounts = previewBuild.getAbilityGroupCounts();
            resolvePreviewController(blockMap);
            world = new TrackedDummyWorld();
            renderer = new StructurePreviewRenderer(world,
                    PreviewCameraController.PREVIEW_MAX_RESOLUTION, PreviewCameraController.PREVIEW_MAX_RESOLUTION);
            renderer.setClearColor(ConfigHolder.client.multiblockPreviewColor);
            worldBlocks = blockMap.entrySet().iterator();
            stage = PreviewLoadStage.POPULATING_WORLD;
        }

        private void advanceWorld(long deadlineNanos) {
            int batch = 0;
            while (worldBlocks.hasNext() && batch < WORLD_BATCH && System.nanoTime() < deadlineNanos) {
                Entry<BlockPos, BlockInfo> entry = worldBlocks.next();
                world.addBlock(entry.getKey(), entry.getValue());
                populatedBlocks++;
                batch++;
            }
            if (worldBlocks.hasNext()) return;
            configureRenderer();
            partBlocks = blockMap.entrySet().iterator();
            stage = PreviewLoadStage.COLLECTING_PARTS;
        }

        private void configureRenderer() {
            if (world.renderedBlocks.size() > 50) renderer.setCullInternalBlocks(true);
            renderer.addRenderedBlocks(world.renderedBlocks);
            renderer.setTileEntityFilter(te -> !(te instanceof IGregTechTileEntity gtte) ||
                    gtte.getMetaTileEntity() instanceof MultiblockControllerBase ||
                    gtte.getMetaTileEntity() instanceof IMultiblockAbilityPart);
            renderer.setMaxTileEntityRenderers(64);
            renderer.setMaxTileEntityRenderDistance(96.0);
            renderer.setAfterWorldRender(ignored -> {
                BlockPos look = renderer.getLastTraceResult() == null ? null
                        : renderer.getLastTraceResult().getBlockPos();
                BlockPos selected = model.getSelectedBlock();
                if (model.isSelectionHighlightEnabled()) {
                    if (look != null && look.equals(selected)) {
                        renderBlockOverlay(selected, 200, 75, 75);
                    } else {
                        renderBlockOverlay(look, 150, 150, 150);
                        renderBlockOverlay(selected, 255, 0, 0);
                    }
                }
                if (selected != null && !model.getCandidates().isEmpty()) {
                    renderCandidateBlockAtPosition(world, selected);
                }
                for (BlockPos pos : model.getPartHighlightGreen()) renderBlockOverlay(pos, 0, 200, 80);
                for (BlockPos pos : model.getPartHighlightRed()) renderBlockOverlay(pos, 200, 60, 60);
            });
            world.updateEntities();
            world.setRenderFilter(renderer.renderedBlocks::contains);
            logPreviewStructureFailure();
        }

        private void advanceParts(long deadlineNanos) {
            int batch = 0;
            while (partBlocks.hasNext() && batch < PARTS_BATCH && System.nanoTime() < deadlineNanos) {
                Entry<BlockPos, BlockInfo> entry = partBlocks.next();
                collectStructureBlock(world, entry.getKey(), entry.getValue(), partsMap);
                collectedParts++;
                batch++;
            }
            if (!partBlocks.hasNext()) stage = PreviewLoadStage.UPLOADING_MESH;
        }

        private void advanceMesh() {
            if (!renderer.uploadVBOChunk(VBO_BATCH)) return;
            List<ItemStack> sortedParts = partsMap.values().stream()
                    .sorted((one, two) -> {
                        if (one.isController != two.isController) return one.isController ? -1 : 1;
                        if (one.isTile != two.isTile) return one.isTile ? -1 : 1;
                        if (one.blockId != two.blockId) return two.blockId - one.blockId;
                        return two.amount - one.amount;
                    })
                    .map(PartInfo::getItemStack)
                    .collect(Collectors.toList());
            pattern = new MBPattern(renderer, sortedParts, previewEntries);
            stage = PreviewLoadStage.COMPLETE;
        }

        float getProgress() {
            int total = blockMap == null ? 0 : blockMap.size();
            return switch (stage) {
                case ASSEMBLING -> 0.55F * previewBuild.getProgress();
                case POPULATING_WORLD -> 0.55F + 0.20F * fraction(populatedBlocks, total);
                case COLLECTING_PARTS -> 0.75F + 0.12F * fraction(collectedParts, total);
                case UPLOADING_MESH -> 0.87F + 0.12F * (renderer == null ? 0.0F : renderer.getVBOUploadProgress());
                case COMPLETE -> 1.0F;
            };
        }

        private static float fraction(int completed, int total) {
            return total == 0 ? 1.0F : Math.min(1.0F, (float) completed / total);
        }

        void dispose() {
            if (pattern == null && renderer != null) renderer.dispose();
        }
    }

    private static final class PartInfo {

        final ItemStack itemStack;
        final int blockId;
        final boolean isController;
        final boolean isTile;
        int amount;

        PartInfo(ItemStack itemStack, BlockInfo blockInfo) {
            this.itemStack = itemStack;
            this.blockId = Block.getIdFromBlock(blockInfo.getBlockState().getBlock());
            TileEntity te = blockInfo.getTileEntity();
            this.isTile = te != null;
            this.isController = te instanceof IGregTechTileEntity gtte &&
                    gtte.getMetaTileEntity() instanceof MultiblockControllerBase;
        }

        ItemStack getItemStack() {
            ItemStack result = this.itemStack.copy();
            result.setCount(this.amount);
            return result;
        }
    }
}
