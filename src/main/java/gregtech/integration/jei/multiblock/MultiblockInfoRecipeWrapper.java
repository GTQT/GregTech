package gregtech.integration.jei.multiblock;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.pattern.MultiPiecePattern;
import gregtech.api.pattern.StructureElementPreviewEntry;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.PostUhvVisibility;
import gregtech.client.renderer.scene.StructurePreviewRenderer;
import gregtech.client.utils.TrackedDummyWorld;
import gregtech.common.ConfigHolder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.recipes.RecipeLayout;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;

/**
 * JEI recipe wrapper and compact-preview coordinator for multiblock structure previews.
 * Screens access {@link #model}, {@link #camera}, and {@link #scene} directly; this class
 * owns compact JEI layout/rendering and cross-collaborator regeneration actions.
 */
@SideOnly(Side.CLIENT)
public class MultiblockInfoRecipeWrapper implements IRecipeWrapper {

    private static final int SLOT_SIZE = 18;
    private static final int ICON_SIZE = 20;
    private static final int RIGHT_PADDING = 5;
    private static final int INFO_ICON_Y = CompactPreviewLayout.CONTROLS_Y + 3;
    private static final int CHANNEL_TOP = CompactPreviewLayout.CONTROLS_Y + 4;
    private static final int CHANNEL_ROWS = CompactPreviewLayout.CHANNEL_ROWS;
    private static final int CANDIDATE_SLOT_START_Y = 20;
    private static final int CANDIDATES_PER_COL = 6;
    private static final int MAX_CANDIDATES = CANDIDATES_PER_COL;
    private static final int CANDIDATE_SLOT_BASE = -MAX_CANDIDATES;

    private static ItemStack tooltipBlockStack;
    private static long lastRender;
    private static MultiblockInfoRecipeWrapper lastWrapper;

    public final StructurePreviewModel model;
    public final PreviewCameraController camera = new PreviewCameraController();
    @SideOnly(Side.CLIENT)
    public final PreviewSceneLoader scene;

    private final Map<GuiButton, Runnable> buttons = new HashMap<>();
    private final GuiButton nextLayerButton;

    private int channelPage;
    private int initializedPartsCount;
    private int initializedCandidateCount;
    private boolean candidateTooltipRegistered;
    private boolean previewLayoutInitialized;
    private boolean resetViewWhenPreviewReady = true;
    private int pendingMouseWheel;
    @Nullable
    private RecipeLayout recipeLayout;
    private IDrawable slot;
    private IDrawable infoIcon;
    private boolean drawInfoIcon;

    public MultiblockInfoRecipeWrapper(@NotNull MultiblockControllerBase controller) {
        this.model = new StructurePreviewModel(controller);
        this.scene = new PreviewSceneLoader(controller, model);
        this.nextLayerButton = new GuiButton(0, 176 - (2 * ICON_SIZE + RIGHT_PADDING + 2), INFO_ICON_Y,
                ICON_SIZE, ICON_SIZE, "");
        this.buttons.put(nextLayerButton, this::toggleNextLayer);
        GuiButton channelPageButton = new GuiButton(1, 176 - (3 * ICON_SIZE + RIGHT_PADDING + 4), INFO_ICON_Y,
                20, 20, ">>");
        this.buttons.put(channelPageButton, () -> {
            int pages = Math.max(1, (model.getSupportedChannels().size() + CHANNEL_ROWS - 1) / CHANNEL_ROWS);
            channelPage = (channelPage + 1) % pages;
        });
    }

    public static ItemStack getHoveredItemStack() {
        return lastRender > System.currentTimeMillis() - 100 ? tooltipBlockStack : null;
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputs(VanillaTypes.ITEM, model.getIngredientInputs());
        ingredients.setOutput(VanillaTypes.ITEM, model.getController().getStackForm());
    }

    @Nullable
    public StructurePreviewRenderer getCurrentRenderer() {
        return scene.getCurrentRenderer();
    }

    public int getCompactPartCount() {
        return scene.getPreviewParts().size();
    }

    public int getCompactControlsHeight() {
        return model.getCompactControlsHeight();
    }

    public void setRecipeLayout(RecipeLayout layout, IGuiHelper guiHelper) {
        boolean layoutChanged = this.recipeLayout != layout;
        this.recipeLayout = layout;
        if (layoutChanged) {
            initializedPartsCount = 0;
            initializedCandidateCount = 0;
            candidateTooltipRegistered = false;
            previewLayoutInitialized = false;
        }
        boolean switchedWrapper = lastWrapper != this;
        if (layoutChanged || switchedWrapper) model.cancelChannelDrag();
        if (lastWrapper != null && lastWrapper != this) lastWrapper.releasePreviewResources();

        this.slot = guiHelper.drawableBuilder(GTGuiTextures.SLOT.getLocation(), 0, 0, SLOT_SIZE, SLOT_SIZE)
                .setTextureSize(SLOT_SIZE, SLOT_SIZE).build();
        this.infoIcon = guiHelper.drawableBuilder(GTGuiTextures.INFO_ICON.getLocation(), 0, 0, ICON_SIZE, ICON_SIZE)
                .setTextureSize(ICON_SIZE, ICON_SIZE).build();

        IDrawable border = layout.getRecipeCategory().getBackground();
        preparePlaceForParts();
        pendingMouseWheel = Mouse.getEventDWheel();
        resetViewWhenPreviewReady = pendingMouseWheel == 0 || switchedWrapper;
        this.nextLayerButton.x = border.getWidth() - (2 * ICON_SIZE + RIGHT_PADDING + 2);
        this.nextLayerButton.y = INFO_ICON_Y;
        if (resetViewWhenPreviewReady) {
            model.clearSelectionState();
            lastWrapper = this;
        }
        ensurePreviewLoading();
        configureLoadedPreviewLayout();
        if (scene.hasLivePreview()) updateParts();
        MultiblockInfoCategory.setRecipeHeight(CompactPreviewLayout.CONTROLS_Y + getCompactControlsHeight());
        scene.applyHiddenRenderBlock();
    }

    public void ensurePreviewLoading() {
        if (scene.ensureLoadStarted()) onLoadStarted();
    }

    private void onLoadStarted() {
        camera.resetDrag();
        camera.setFrameApplied(false);
        previewLayoutInitialized = false;
        clearParts();
    }

    private void regeneratePatterns() {
        clearSelection();
        model.clearHiddenParts(getCurrentRenderer());
        model.resetForRegenerate();
        resetViewWhenPreviewReady = true;
        onLoadStarted();
        scene.startLoading();
    }

    private void releasePreviewResources() {
        model.cancelChannelDrag();
        camera.resetDrag();
        model.clearSelectionState();
        previewLayoutInitialized = false;
        camera.setFrameApplied(false);
        scene.releaseAll();
        if (lastWrapper == this) lastWrapper = null;
    }

    private void configureLoadedPreviewLayout() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null || recipeLayout == null) return;
        if (!previewLayoutInitialized || resetViewWhenPreviewReady) {
            if (resetViewWhenPreviewReady) {
                if (!camera.isFrameApplied()) {
                    camera.applyDefaultFraming(renderer, scene.getPreviewControllerFacing(), -1);
                }
                setLayer(-1);
            } else {
                camera.adjustZoom(pendingMouseWheel);
                setLayer(model.getLayerIndex());
                if (!model.getCandidates().isEmpty()) setItemStackGroup();
            }
            camera.resetCenter((TrackedDummyWorld) renderer.world, renderer, model.getLayerIndex());
            updateParts();
            previewLayoutInitialized = true;
        } else if (pendingMouseWheel != 0) {
            camera.adjustZoom(pendingMouseWheel);
            setLayer(model.getLayerIndex());
            if (!model.getCandidates().isEmpty()) setItemStackGroup();
        }
        resetViewWhenPreviewReady = false;
        pendingMouseWheel = 0;
    }

    private void toggleNextLayer() {
        int max = scene.getMaxLayerIndex();
        if (max < 0) return;
        int next = model.getLayerIndex() + 1;
        setLayer(next > max ? -1 : next);
    }

    public void setLayer(int layer) {
        if (layer != model.getLayerIndex()) clearSelection();
        this.nextLayerButton.displayString = "L:" + (layer == -1 ? "A" : Integer.toString(layer + 1));
        scene.applyLayer(layer, camera);
    }

    public void selectBlock(@NotNull BlockPos pos) {
        if (model.selectBlock(pos)) scene.applyHiddenRenderBlock();
    }

    public void clearSelection() {
        model.clearSelectionState();
        clearCandidateSlots();
        scene.applyHiddenRenderBlock();
    }

    private void clearCandidateSlots() {
        if (recipeLayout == null || initializedCandidateCount <= 0) return;
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        for (int i = 0; i < initializedCandidateCount; i++) {
            itemStackGroup.set(i + CANDIDATE_SLOT_BASE, ItemStack.EMPTY);
        }
    }

    private void preparePlaceForParts() {
        if (recipeLayout == null) return;
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        int count = getCompactPartCount();
        for (int i = count; i < initializedPartsCount; i++) itemStackGroup.set(i, (ItemStack) null);
        for (int i = 0; i < count; i++) {
            itemStackGroup.init(i, true, CompactPreviewLayout.partSlotX(i), CompactPreviewLayout.partSlotY(i));
        }
        initializedPartsCount = count;
    }

    private void updateParts() {
        if (recipeLayout == null) return;
        preparePlaceForParts();
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        List<ItemStack> parts = scene.getPreviewParts();
        for (int i = 0; i < parts.size(); i++) itemStackGroup.set(i, parts.get(i));
    }

    private void clearParts() {
        if (recipeLayout == null) return;
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        for (int i = 0; i < initializedPartsCount; i++) itemStackGroup.set(i, (ItemStack) null);
    }

    private void setItemStackGroup() {
        List<PreviewCandidate> candidates = model.getCandidates();
        if (candidates.isEmpty() || recipeLayout == null) return;
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        int recipeWidth = recipeLayout.getRecipeCategory().getBackground().getWidth();
        clearCandidateSlots();

        int count = Math.min(candidates.size(), MAX_CANDIDATES);
        for (int i = 0; i < count; i++) {
            int slotX = recipeWidth - RIGHT_PADDING - (i / CANDIDATES_PER_COL + 1) * SLOT_SIZE;
            int slotY = (i % CANDIDATES_PER_COL) * SLOT_SIZE + CANDIDATE_SLOT_START_Y;
            itemStackGroup.init(i + CANDIDATE_SLOT_BASE, true, slotX, slotY);
            PreviewCandidate candidate = candidates.get(i);
            if (candidate != null && !candidate.getItemCandidates().isEmpty()) {
                itemStackGroup.set(i + CANDIDATE_SLOT_BASE, candidate.getItemCandidates());
            } else {
                itemStackGroup.set(i + CANDIDATE_SLOT_BASE, ItemStack.EMPTY);
            }
        }
        initializedCandidateCount = Math.max(initializedCandidateCount, count);

        if (!candidateTooltipRegistered) {
            candidateTooltipRegistered = true;
            itemStackGroup.addTooltipCallback((slotIndex, input, itemStack, tooltip) -> {
                List<PreviewCandidate> active = model.getCandidates();
                int idx = slotIndex - CANDIDATE_SLOT_BASE;
                if (idx >= 0 && idx < Math.min(MAX_CANDIDATES, active.size())) {
                    tooltip.addAll(active.get(idx).getTooltip());
                }
            });
        }
    }

    // ---- Compact JEI rendering & input ----

    @Override
    public void drawInfo(@NotNull Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        boolean draggingChannel = model.isDraggingChannel();
        updateChannelDrag(mouseX, Mouse.isButtonDown(0));
        ensurePreviewLoading();
        scene.advanceLoading();
        model.advanceCandidateCycle();
        if (!scene.hasLivePreview()) {
            drawPreviewLoading(minecraft, recipeWidth, CompactPreviewLayout.HEIGHT);
            tooltipBlockStack = null;
            model.setPreviewTips(null);
            lastRender = System.currentTimeMillis();
            return;
        }
        configureLoadedPreviewLayout();
        if (getCurrentRenderer() == null) {
            drawPreviewLoading(minecraft, recipeWidth, CompactPreviewLayout.HEIGHT);
            return;
        }

        int sceneWidth = CompactPreviewLayout.WIDTH;
        int sceneHeight = CompactPreviewLayout.HEIGHT;
        int panelBackground = 0xFF000000 | ConfigHolder.client.multiblockPreviewColor;
        int partCount = getCompactPartCount();
        if (partCount > 0) {
            int px = CompactPreviewLayout.partsX(partCount);
            int pw = CompactPreviewLayout.partsWidth(partCount);
            int ph = CompactPreviewLayout.partsHeight(partCount);
            Gui.drawRect(px, 0, px + pw, ph, panelBackground);
            drawPreviewFrame(px, 0, pw, ph);
        }
        int controlsHeight = getCompactControlsHeight();
        Gui.drawRect(0, CompactPreviewLayout.CONTROLS_Y, recipeWidth,
                CompactPreviewLayout.CONTROLS_Y + controlsHeight, panelBackground);
        drawPreviewFrame(0, CompactPreviewLayout.CONTROLS_Y, recipeWidth, controlsHeight);

        boolean overButton = false;
        for (GuiButton button : buttons.keySet()) {
            if (mouseX >= button.x && mouseX <= button.x + button.width &&
                    mouseY >= button.y && mouseY <= button.y + button.height) {
                overButton = true;
                break;
            }
        }
        boolean insideView = mouseX >= 0 && mouseY >= 0 && mouseX < sceneWidth && mouseY < sceneHeight &&
                !overButton && !draggingChannel;

        CameraDragMode dragMode = insideView
                ? (Mouse.isButtonDown(1) ? CameraDragMode.PAN : (Mouse.isButtonDown(0) ? CameraDragMode.ROTATE : null))
                : null;
        camera.updateDrag(dragMode, mouseX, mouseY, sceneHeight, getCurrentRenderer(), model.getLayerIndex());

        scene.renderScene(0, 0, sceneWidth, sceneHeight, mouseX, mouseY, false);
        drawPreviewFrame(0, 0, sceneWidth, sceneHeight);
        drawMultiblockName(recipeWidth);
        drawMultiblockTier(recipeWidth);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        int iconX = recipeWidth - (ICON_SIZE + RIGHT_PADDING);
        this.infoIcon.draw(minecraft, iconX, INFO_ICON_Y);
        this.drawInfoIcon = mouseX >= iconX && mouseX <= iconX + ICON_SIZE &&
                mouseY >= INFO_ICON_Y && mouseY <= INFO_ICON_Y + ICON_SIZE;

        for (int i = 0; i < partCount; ++i) {
            this.slot.draw(minecraft, CompactPreviewLayout.partSlotX(i), CompactPreviewLayout.partSlotY(i));
        }
        List<PreviewCandidate> candidates = model.getCandidates();
        for (int i = 0; i < candidates.size() && i < MAX_CANDIDATES; i++) {
            int slotX = recipeWidth - RIGHT_PADDING - (i / CANDIDATES_PER_COL + 1) * SLOT_SIZE;
            int slotY = (i % CANDIDATES_PER_COL) * SLOT_SIZE + CANDIDATE_SLOT_START_Y;
            this.slot.draw(minecraft, slotX, slotY);
        }

        int channelCount = model.getSupportedChannels().size();
        for (GuiButton button : buttons.keySet()) {
            if (button.id == 1) {
                button.visible = channelCount > CHANNEL_ROWS;
                button.displayString = (channelPage + 1) + "/" +
                        Math.max(1, (channelCount + CHANNEL_ROWS - 1) / CHANNEL_ROWS);
            }
            button.drawButton(minecraft, mouseX, mouseY, 0.0f);
        }

        updateHoverState(minecraft, mouseX, mouseY, insideView);
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
    }

    private void drawPreviewLoading(@NotNull Minecraft minecraft, int recipeWidth, int recipeHeight) {
        drawMultiblockName(recipeWidth);
        FontRenderer fontRenderer = minecraft.fontRenderer;
        int barWidth = Math.min(132, Math.max(80, recipeWidth - 44));
        int barX = (recipeWidth - barWidth) / 2;
        int barY = Math.max(42, (recipeHeight - 8) / 2);
        float progress = scene.getProgress();
        int percent = Math.max(0, Math.min(100, Math.round(progress * 100.0F)));
        String stageKey = scene.getLoadingStageTranslationKey();
        String status = scene.hasFailure()
                ? I18n.format("gregtech.multiblock.preview.loading_failed")
                : stageKey != null
                        ? I18n.format("gregtech.multiblock.preview.loading_progress", I18n.format(stageKey), percent)
                        : I18n.format("gregtech.multiblock.preview.loading_prepare");

        Gui.drawRect(barX - 1, barY - 1, barX + barWidth + 1, barY + 9, 0xFF1C1C1C);
        Gui.drawRect(barX, barY, barX + barWidth, barY + 8, 0xFF595959);
        Gui.drawRect(barX, barY, barX + Math.round(barWidth * progress), barY + 8, 0xFF4A9F5A);
        fontRenderer.drawString(status, (recipeWidth - fontRenderer.getStringWidth(status)) / 2,
                barY - fontRenderer.FONT_HEIGHT - 4, 0xF0F0F0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawMultiblockName(int recipeWidth) {
        FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
        List<String> lines = fontRenderer.listFormattedStringToWidth(model.getMultiblockName(), recipeWidth - 8);
        for (int i = 0; i < lines.size(); i++) {
            fontRenderer.drawString(lines.get(i), (recipeWidth - fontRenderer.getStringWidth(lines.get(i))) / 2,
                    fontRenderer.FONT_HEIGHT * i, ConfigHolder.client.multiblockPreviewFontColor);
        }
    }

    private void drawMultiblockTier(int recipeWidth) {
        List<StructureChannel> channels = model.getSupportedChannels();
        if (channels.isEmpty()) return;
        FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
        int sliderWidth = getSliderWidth(recipeWidth);
        int sliderX = 5;
        int end = Math.min(channels.size(), (channelPage + 1) * CHANNEL_ROWS);
        for (int i = channelPage * CHANNEL_ROWS; i < end; i++) {
            StructureChannel channel = channels.get(i);
            StructurePreviewModel.ChannelRange range = model.rangeFor(i);
            int value = model.getChannelValue(channel);
            int rowY = CHANNEL_TOP + (i - channelPage * CHANNEL_ROWS) * 16;

            fontRenderer.drawString(fontRenderer.trimStringToWidth(I18n.format(channel.getDefaultTooltip()),
                    sliderWidth - 28), sliderX, rowY, ConfigHolder.client.multiblockPreviewFontColor);

            int trackY = rowY + fontRenderer.FONT_HEIGHT + 1;
            Gui.drawRect(sliderX, trackY, sliderX + sliderWidth, trackY + 4, 0xFF56646E);
            int stepCount = range.steps();
            int sliderIndex = range.indexOf(value);
            int handleX = sliderX + (int) ((stepCount == 0 ? 0.0F : (float) sliderIndex / stepCount) * (sliderWidth - 4));
            Gui.drawRect(handleX, trackY - 1, handleX + 4, trackY + 5, 0xFF4488CC);

            String valueText = value == 0 ? "Auto" : String.valueOf(value);
            fontRenderer.drawString(valueText, sliderX + sliderWidth - fontRenderer.getStringWidth(valueText),
                    rowY, ConfigHolder.client.multiblockPreviewFontColor);
        }
    }

    private static void drawPreviewFrame(int x, int y, int width, int height) {
        int color = 0x33FFFFFF;
        Gui.drawRect(x, y, x + width, y + 1, color);
        Gui.drawRect(x, y + height - 1, x + width, y + height, color);
        Gui.drawRect(x, y, x + 1, y + height, color);
        Gui.drawRect(x + width - 1, y, x + width, y + height, color);
    }

    private int getSliderTrackY(int channelIdx) {
        return CHANNEL_TOP + (channelIdx - channelPage * CHANNEL_ROWS) * 16 +
                Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT + 1;
    }

    private static int getSliderWidth(int recipeWidth) {
        return recipeWidth - 3 * ICON_SIZE - RIGHT_PADDING - 14;
    }

    @Override
    public boolean handleClick(@NotNull Minecraft minecraft, int mouseX, int mouseY, int mouseButton) {
        ensurePreviewLoading();
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null) return false;
        if (mouseButton == 0 && recipeLayout != null) {
            int iconX = recipeLayout.getRecipeCategory().getBackground().getWidth() - (ICON_SIZE + RIGHT_PADDING);
            if (mouseX >= iconX && mouseX <= iconX + ICON_SIZE &&
                    mouseY >= INFO_ICON_Y && mouseY <= INFO_ICON_Y + ICON_SIZE) {
                minecraft.addScheduledTask(() -> openPreviewScreen(false));
                return true;
            }
        }
        List<StructureChannel> channels = model.getSupportedChannels();
        if (mouseButton == 0 && !channels.isEmpty()) {
            int sliderX = 5, sliderWidth = getSliderWidth(176);
            int end = Math.min(channels.size(), (channelPage + 1) * CHANNEL_ROWS);
            for (int i = channelPage * CHANNEL_ROWS; i < end; i++) {
                int trackY = getSliderTrackY(i);
                if (mouseX >= sliderX && mouseX <= sliderX + sliderWidth &&
                        mouseY >= trackY - 3 && mouseY <= trackY + 7) {
                    model.beginChannelDrag(i, sliderX, sliderWidth, mouseX);
                    return true;
                }
            }
        }
        for (Entry<GuiButton, Runnable> button : buttons.entrySet()) {
            if (button.getKey().mousePressed(minecraft, mouseX, mouseY)) {
                button.getValue().run();
                return true;
            }
        }
        if (mouseButton == 0 || mouseButton == 1) {
            if (!CompactPreviewLayout.containsViewport(mouseX, mouseY)) return false;
            List<PreviewCandidate> candidates = model.getCandidates();
            if (!candidates.isEmpty() && mouseX >= 176 - RIGHT_PADDING - SLOT_SIZE &&
                    mouseY >= CANDIDATE_SLOT_START_Y &&
                    mouseY < CANDIDATE_SLOT_START_Y + Math.min(MAX_CANDIDATES, candidates.size()) * SLOT_SIZE) {
                return false;
            }
            scene.pick(mouseX, mouseY, 0, 0, CompactPreviewLayout.WIDTH, CompactPreviewLayout.HEIGHT);
            if (renderer.getLastTraceResult() == null) {
                boolean hadSelection = model.getSelectedBlock() != null;
                clearSelection();
                return hadSelection;
            }
            BlockPos target = renderer.getLastTraceResult().getBlockPos();
            if (!Objects.equals(model.getSelectedBlock(), target)) {
                clearSelection();
                selectBlock(target);
                setItemStackGroup();
            }
            return true;
        }
        return false;
    }

    @NotNull
    @Override
    public List<String> getTooltipStrings(int mouseX, int mouseY) {
        if (!scene.hasLivePreview()) return Collections.emptyList();
        List<StructureChannel> channels = model.getSupportedChannels();
        if (!channels.isEmpty()) {
            int sliderX = 5, sliderWidth = getSliderWidth(176);
            int end = Math.min(channels.size(), (channelPage + 1) * CHANNEL_ROWS);
            for (int i = channelPage * CHANNEL_ROWS; i < end; i++) {
                int rowY = CHANNEL_TOP + (i - channelPage * CHANNEL_ROWS) * 16;
                if (mouseX >= sliderX && mouseX <= sliderX + sliderWidth &&
                        mouseY >= rowY && mouseY <= getSliderTrackY(i) + 7) {
                    return buildChannelTooltip(channels.get(i), model.getChannelRangeUnchecked(i));
                }
            }
        }
        if (drawInfoIcon) {
            return Arrays.asList(
                    I18n.format("gregtech.multiblock.preview.zoom"),
                    I18n.format("gregtech.multiblock.preview.rotate"),
                    I18n.format("gregtech.multiblock.preview.select"));
        }
        return getBlockTooltip();
    }

    @NotNull
    private List<String> buildChannelTooltip(@NotNull StructureChannel channel, int[] range) {
        int value = model.getChannelValue(channel);
        List<String> tips = new ArrayList<>();
        tips.add(TextFormatting.WHITE + I18n.format(channel.getDefaultTooltip()));
        tips.add(TextFormatting.GRAY + I18n.format("gregtech.multiblock.preview.channel_range", range[0], range[1]));
        if (value > 0) {
            ItemStack indicator = channel.getIndicatorItem(value);
            if (!indicator.isEmpty() && !PostUhvVisibility.isStackHidden(indicator)) {
                tips.add(TextFormatting.AQUA + I18n.format("gregtech.multiblock.preview.channel_current",
                        indicator.getDisplayName()));
            }
        } else {
            tips.add(TextFormatting.YELLOW + I18n.format("gregtech.multiblock.preview.channel_auto"));
        }
        tips.add(TextFormatting.DARK_GRAY + I18n.format("gregtech.multiblock.preview.channel_click"));
        if (Minecraft.getMinecraft().gameSettings.advancedItemTooltips) {
            tips.add(TextFormatting.DARK_GRAY + "Key: " + channel.getName());
        }
        return tips;
    }

    // ---- Cross-collaborator actions ----

    public void openBuilderPreview() {
        openPreviewScreen(true);
    }

    private void openPreviewScreen(boolean builderMode) {
        model.initializeMetadata();
        ensurePreviewLoading();
        MultiblockInfoFullscreenScreen screen = new MultiblockInfoFullscreenScreen(this, builderMode);
        screen.initFullscreenView();
        screen.openFromCurrentScreen();
    }

    public void updateHoverState(@NotNull Minecraft minecraft, int mouseX, int mouseY, boolean insideView) {
        tooltipBlockStack = null;
        model.setPreviewTips(null);
        StructurePreviewRenderer renderer = getCurrentRenderer();
        lastRender = System.currentTimeMillis();
        if (renderer == null || !insideView || Mouse.isButtonDown(0) || Mouse.isButtonDown(1)) return;
        RayTraceResult hit = renderer.getLastTraceResult();
        if (hit == null || renderer.world.isAirBlock(hit.getBlockPos())) return;
        BlockPos pos = hit.getBlockPos();
        ItemStack stack = model.getPreviewBlockStack(renderer.world, pos, renderer.world.getBlockState(pos),
                hit, minecraft.player);
        PreviewCandidate cycling = model.getCyclingCandidateAt(pos);
        model.setPreviewTips(cycling != null ? cycling.getTooltip() : model.previewTooltipFor(pos, stack));
        if (!stack.isEmpty()) tooltipBlockStack = stack;
    }

    @NotNull
    public List<String> getBlockTooltip() {
        return Mouse.isButtonDown(0) ? Collections.emptyList()
                : StructurePreviewModel.formatBlockTooltip(tooltipBlockStack, model.getSelectionTips());
    }

    public boolean applyChoice(@NotNull CandidateChoice choice) {
        String channelName = choice.candidate.getChannelName();
        if (channelName == null || channelName.isEmpty() || choice.index < 0) return false;
        setPreviewChannel(channelName, choice.index + 1);
        return true;
    }

    public void applyDefaultCameraFraming() {
        StructurePreviewRenderer renderer = getCurrentRenderer();
        if (renderer == null) return;
        camera.applyDefaultFraming(renderer, scene.getPreviewControllerFacing(), model.getLayerIndex());
        previewLayoutInitialized = true;
    }

    public void setCellOverride(@NotNull BlockPos pos, @NotNull ItemStack stack) {
        if (model.setCellOverride(pos, stack)) regeneratePatterns();
    }

    public void clearCellOverride(@NotNull BlockPos pos) {
        if (model.clearCellOverride(pos)) regeneratePatterns();
    }

    public void togglePartVisibility(@NotNull ItemStack stack) {
        model.togglePartVisibility(stack, getCurrentRenderer());
    }

    public void stepAbilityCount(@NotNull String key, int delta) {
        if (model.stepAbilityCount(key, delta)) regeneratePatterns();
    }

    public void setPreviewChannel(@NotNull String name, int value) {
        if (model.commitChannelValue(name, value)) regeneratePatterns();
    }

    public void stepPreviewChannel(int channelIndex, int delta) {
        if (model.stepChannel(channelIndex, delta)) regeneratePatterns();
    }

    public void updateChannelDrag(int mouseX, boolean held) {
        model.updateChannelDrag(mouseX, held, (channelIdx, sliderIdx) -> {
            if (model.applyChannelSliderValue(channelIdx, sliderIdx)) regeneratePatterns();
        });
    }

    public void restoreCompactLayout() {
        if (recipeLayout == null) return;
        preparePlaceForParts();
        if (scene.hasLivePreview()) updateParts();
        if (!model.getCandidates().isEmpty()) setItemStackGroup();
    }

    // ---- Public value types ----

    public enum CameraDragMode {
        ROTATE,
        PAN
    }

    public static final class AbilityCountControl {

        private final String key;
        private final MultiblockAbility<?> ability;
        private final String translationKey;
        private final int min;
        private final int max;
        private final int value;

        AbilityCountControl(@NotNull String key, @NotNull MultiblockAbility<?> ability, int min, int max, int value) {
            this.key = key;
            this.ability = ability;
            this.translationKey = "gregtech.multiblock.ability." + ability;
            this.min = min;
            this.max = max;
            this.value = value;
        }

        @NotNull public String getKey() { return key; }
        @NotNull public MultiblockAbility<?> getAbility() { return ability; }
        @NotNull public String getTranslationKey() { return translationKey; }
        public int getMin() { return min; }
        public int getMax() { return max; }
        public int getValue() { return value; }
    }

    public static final class CandidateChoice {

        private final PreviewCandidate candidate;
        private final int index;
        private final ItemStack stack;

        CandidateChoice(@NotNull PreviewCandidate candidate, int index, @NotNull ItemStack stack) {
            this.candidate = candidate;
            this.index = index;
            this.stack = stack;
        }

        @NotNull
        PreviewCandidate getCandidate() {
            return candidate;
        }

        @NotNull
        public ItemStack getStack() {
            return stack;
        }
    }

    public static final class PreviewCandidate {

        private final BlockInfo[] blockCandidates;
        private final List<ItemStack> itemCandidates;
        private final List<String> tooltip;
        private final String displayName;
        @Nullable
        private final String channelName;

        private PreviewCandidate(@NotNull BlockInfo[] blockCandidates, @NotNull List<ItemStack> itemCandidates,
                                 @NotNull List<String> tooltip, @NotNull String displayName,
                                 @Nullable String channelName) {
            this.blockCandidates = blockCandidates;
            this.itemCandidates = itemCandidates;
            this.tooltip = tooltip;
            this.displayName = displayName;
            this.channelName = channelName;
        }

        @SideOnly(Side.CLIENT)
        @NotNull
        static PreviewCandidate fromGroup(@NotNull StructureElementPreviewEntry entry,
                                          @NotNull StructureElementPreview.CandidateGroup group,
                                          @Nullable MultiPiecePattern pattern) {
            BlockInfo[] infos = group.getCandidates();
            List<String> tooltip = StructurePreviewModel.localizeTooltip(
                    StructurePreviewModel.buildPreviewTooltipKeys(entry, group, pattern));
            List<ItemStack> items = StructurePreviewModel.itemCandidatesFrom(infos);
            if (PostUhvVisibility.isPostUhvHidden()) items.removeIf(PostUhvVisibility::isStackHidden);
            return new PreviewCandidate(infos, items, tooltip, displayNameOf(infos), group.getChannelName());
        }

        @NotNull
        private static String displayNameOf(@NotNull BlockInfo[] infos) {
            for (BlockInfo info : infos) {
                if (info == null || info.getBlockState() == null || info.getBlockState().getBlock() == Blocks.AIR) {
                    continue;
                }
                ItemStack stack = StructurePreviewModel.blockInfoToItemStack(info, false);
                if (PostUhvVisibility.isStackHidden(stack)) continue;
                if (!stack.isEmpty() && !stack.getDisplayName().startsWith("tile.")) {
                    return stack.getDisplayName();
                }
                String blockName = info.getBlockState().getBlock().getLocalizedName();
                return blockName == null ? "" : blockName;
            }
            return "";
        }

        boolean hasCandidates() { return !itemCandidates.isEmpty(); }
        @NotNull public BlockInfo[] getBlockCandidates() { return blockCandidates; }
        @NotNull public List<ItemStack> getItemCandidates() { return itemCandidates; }
        @NotNull public List<String> getTooltip() { return tooltip; }
        @NotNull public String getDisplayName() { return displayName; }
        @Nullable public String getChannelName() { return channelName; }
    }
}
