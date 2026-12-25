package gregtech.api.metatileentity.multiblock.ui;

import gregtech.api.capability.IBatch;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IDistinctBusController;
import gregtech.api.capability.IGenerator;
import gregtech.api.capability.IRecipeControl;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.metatileentity.multiblock.ProgressBarMultiblock;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.sync.MultiblockPartsSyncHandler;
import gregtech.api.mui.widget.GTPageButton;
import gregtech.api.mui.widget.MultiblockPartsWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.util.GTLambdaUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.KeyUtil;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.mui.widget.ScrollableTextWidget;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.value.IBoolValue;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.drawable.Icon;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.BoolValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.PagedWidget;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public class MultiblockUIFactory {

    private static final Consumer<MultiblockUIBuilder> NO_OP = b -> {};
    private static final IBoolValue<Boolean> ALWAYS_ON = new BoolValue.Dynamic(() -> true, b -> {});

    private final MultiblockWithDisplayBase mte;
    protected Consumer<MultiblockUIBuilder> displayText, warningText, errorText;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton = (guiData, syncManager) -> null;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> gcymButton = (guiData, syncManager) -> null;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> parallelButton = (guiData, syncManager) -> null;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> threadButton = (guiData, syncManager) -> null;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> overclockButton = (guiData, syncManager) -> null;
    protected BiFunction<PosGuiData, PanelSyncManager, IWidget> accelerateButton = (guiData, syncManager) -> null;
    private final List<BiFunction<PosGuiData, PanelSyncManager, IWidget>> extraSideButtons = new ArrayList<>();
    private int width = 198, height = 202;
    private int screenHeight = 109;
    private ScreenFunction screenFunction;
    private boolean disableDisplay = false;
    private boolean disableIndicator = false;
    private boolean disableButtons = false;

    public MultiblockUIFactory(@NotNull MultiblockWithDisplayBase mte) {
        this.mte = mte;
        if (mte instanceof RecipeMapMultiblockController controller && controller.supportsRunSettings()) {
            createParallelButton((guiData, manager) -> RunSettingsPanel.button(controller, manager));
        }
        configureDisplayText(builder -> builder.title(mte.getMetaFullName())
                .structureFormed(mte.isStructureFormed())
                .addMissingStructureAbilities(mte.getMissingStructureAbilities()));
    }

    private static int calculateRows(int count) {
        if (count <= 3) {
            return 1;
        }

        if (count <= 8) {
            return 2;
        }

        throw new UnsupportedOperationException("Cannot compute progress bar rows for count " + count);
    }

    private static int calculateCols(int count, int row) {
        return switch (count) {
            case 0, 1, 2, 3 -> count;
            case 4 -> 2;
            case 5 -> row == 0 ? 3 : 2;
            case 6 -> 3;
            case 7 -> row == 0 ? 4 : 3;
            case 8 -> 4;
            default -> throw new UnsupportedOperationException("Cannot compute progress bar cols for count " + count);
        };
    }

    public static MultiblockUIBuilder builder() {
        return new MultiblockUIBuilder();
    }

    public static MultiblockUIBuilder builder(String key, PanelSyncManager syncManager) {
        var b = builder();
        b.sync(key, syncManager);
        return b;
    }

    private Widget<?> createIndicator(PanelSyncManager syncManager) {
        if (warningText == NO_OP && errorText == NO_OP) {
            return new Widget<>()
                    .name("indicator_none")
                    .size(18)
                    .pos(174 - 5, screenHeight - 18 - 3)
                    .overlay(GTGuiTextures.GREGTECH_LOGO_DARK);
        }

        MultiblockUIBuilder error = builder();
        error.sync("error", syncManager);
        error.setAction(this.errorText);

        MultiblockUIBuilder warning = builder();
        warning.sync("warning", syncManager);
        warning.setAction(this.warningText);
        warning.onRebuild(() -> warning.updateFormed(mte.isStructureFormed()));

        IDrawable indicator = new DynamicDrawable(() -> {
            if (!error.isEmpty()) {
                return GTGuiTextures.GREGTECH_LOGO_BLINKING_RED;
            } else if (!warning.isEmpty()) {
                return GTGuiTextures.GREGTECH_LOGO_BLINKING_YELLOW;
            } else {
                return GTGuiTextures.GREGTECH_LOGO_DARK;
            }
        });

        return new Widget<>()
                .name("indicator")
                .size(18)
                .pos(174 - 5, screenHeight - 18 - 3)
                .overlay(indicator)
                .tooltipAutoUpdate(true)
                .tooltipBuilder(t -> {
                    if (!error.isEmpty()) {
                        error.build(t);
                    } else if (!warning.isEmpty()) {
                        warning.build(t);
                    }
                });
    }

    /**
     * Returns a list of text indicating any current warnings in this Multiblock. <br /> Recommended to only display
     * warnings if the structure is already formed. <br /> This is called every tick on the client-side
     */
    public MultiblockUIFactory configureWarningText(boolean merge, Consumer<MultiblockUIBuilder> warningText) {
        this.warningText = merge ? GTLambdaUtils.mergeConsumers(this.warningText, warningText) : warningText;
        return this;
    }

    /**
     * Returns a list of text indicating any current warnings in this Multiblock. <br /> Recommended to only display
     * warnings if the structure is already formed. <br /> This is called every tick on the client-side
     */
    public MultiblockUIFactory configureWarningText(Consumer<MultiblockUIBuilder> warningText) {
        return configureWarningText(true, warningText);
    }

    public MultiblockUIFactory disableWarningText() {
        this.warningText = NO_OP;
        return this;
    }

    /**
     * Returns a list of translation keys indicating any current errors in this Multiblock. <br /> Prioritized over any
     * warnings provided by {@link #configureWarningText(Consumer)}.<br /> This is called every tick on the client-side
     */
    public MultiblockUIFactory configureErrorText(boolean merge, Consumer<MultiblockUIBuilder> errorText) {
        this.errorText = merge ? GTLambdaUtils.mergeConsumers(this.errorText, errorText) : errorText;
        return this;
    }

    /**
     * Returns a list of translation keys indicating any current errors in this Multiblock. <br /> Prioritized over any
     * warnings provided by {@link #configureWarningText(Consumer)}.<br /> This is called every tick on the client-side
     */
    public MultiblockUIFactory configureErrorText(Consumer<MultiblockUIBuilder> errorText) {
        return configureErrorText(true, errorText);
    }

    public MultiblockUIFactory disableErrorText() {
        this.errorText = NO_OP;
        return this;
    }

    /**
     * Called per tick on client side <br /> Each element of list is displayed on new line <br /> To use translation,
     * use {@link KeyUtil#lang(TextFormatting, String, Object...)} or {@link KeyUtil#lang(String, Object...)}
     */
    public MultiblockUIFactory configureDisplayText(boolean merge, Consumer<MultiblockUIBuilder> displayText) {
        this.displayText = merge ? GTLambdaUtils.mergeConsumers(this.displayText, displayText) : displayText;
        return this;
    }

    /**
     * Called per tick on client side <br /> Each element of list is displayed on new line <br /> To use translation,
     * use {@link KeyUtil#lang(TextFormatting, String, Object...)} or {@link KeyUtil#lang(String, Object...)}
     */
    public MultiblockUIFactory configureDisplayText(Consumer<MultiblockUIBuilder> displayText) {
        return configureDisplayText(true, displayText);
    }

    public MultiblockUIFactory disableDisplayText() {
        this.displayText = NO_OP;
        return this;
    }

    public MultiblockUIFactory disableDisplay() {
        disableDisplayText();
        this.disableDisplay = true;
        return disableIndicator();
    }

    public MultiblockUIFactory disableIndicator() {
        disableWarningText();
        disableErrorText();
        this.disableIndicator = true;
        return this;
    }

    public MultiblockUIFactory disableButtons() {
        this.disableButtons = true;
        return this;
    }

    /**
     * Add a custom third button to the Multiblock UI. By default, this is a placeholder stating that there is no
     * additional functionality for this Multiblock. <br/> Size will be 18x18. <br/> Return {@code null} in the function
     * to indicate no flex button
     */
    public MultiblockUIFactory createFlexButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.flexButton = flexButton;
        return this;
    }

    public MultiblockUIFactory createGcymButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.gcymButton = flexButton;
        return this;
    }

    public MultiblockUIFactory createParallelButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.parallelButton = flexButton;
        return this;
    }

    public MultiblockUIFactory createThreadButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.threadButton = flexButton;
        return this;
    }

    public MultiblockUIFactory createOverclockButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.overclockButton = flexButton;
        return this;
    }

    public MultiblockUIFactory createAccelerateButton(BiFunction<PosGuiData, PanelSyncManager, IWidget> flexButton) {
        this.accelerateButton = flexButton;
        return this;
    }

    public MultiblockUIFactory setSize(int width, int height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public MultiblockUIFactory setScreenHeight(int height) {
        int diff = height - this.screenHeight;
        this.height += diff;
        this.screenHeight += diff;
        return this;
    }

    public MultiblockUIFactory addScreenChildren(ScreenFunction function) {
        this.screenFunction = function;
        return this;
    }

    /**
     * Constructs the multiblock ui panel<br />
     * <i>It is not recommended to override this method</i>
     */
    public @NotNull ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager) {
        ProgressBarMultiblock progressBarMultiblock = null;
        int barRows = 0;
        if (mte instanceof ProgressBarMultiblock progressBar && progressBar.hasBars()) {
            progressBarMultiblock = progressBar;
            barRows = calculateRows(progressBar.getProgressBarCount());
        }
        int totalHeight = height + (progressBarMultiblock != null ? Bars.HEIGHT * barRows - 2 : 0);

        var panel = GTGuis.createPanel(mte, width, totalHeight);

        var pageController = new PagedWidget.Controller();
        var partsSyncHandler = new MultiblockPartsSyncHandler(mte);
        panelSyncManager.syncValue("multiblock_parts", 0, partsSyncHandler);

        var pages = new PagedWidget<>()
                .name("multiblock_pages")
                .pos(0, 0)
                .size(width, totalHeight)
                .controller(pageController);

        var infoPage = new ParentWidget<>()
                .name("multiblock_info_page")
                .pos(0, 0)
                .size(width, totalHeight);
        if (!disableDisplay) {
            infoPage.child(createScreen(panelSyncManager));
        }
        if (progressBarMultiblock != null) {
            infoPage.child(createBars(progressBarMultiblock, panelSyncManager));
        }

        // TODO createExtras() hook for overrides?
        if (disableDisplay && screenFunction != null) {
            this.screenFunction.addWidgets(infoPage, panelSyncManager);
        }

        pages.addPage(infoPage);
        pages.addPage(createPartsPage(partsSyncHandler, totalHeight));
        pages.addPage(createPreviewPage(panelSyncManager, totalHeight));
        panel.child(pages);

        var playerInv = SlotGroupWidget.playerInventory(false);
        if (disableButtons) {
            playerInv.leftRel(0.5f).anchorLeft(0.5f);
        } else {
            playerInv.left(4);
        }

        // 原来夹在信息区和玩家背包之间的按钮行，改成面板右侧的竖排侧边栏
        if (mte.hasSideUI() || !extraSideButtons.isEmpty()) {
            SidePanel sidePanel = SidePanel.resolve(guiData, panelSyncManager, panel);
            if (!disableButtons) {
                List<IWidget> sideButtons = createSideButtonWidgets(panel, panelSyncManager, guiData);
                // SidePanel 的列是 reverseLayout，按从下到上注册；这里倒序添加以保持原来从左到右的顺序
                for (int i = sideButtons.size() - 1; i >= 0; i--) {
                    sidePanel.add(sideButtons.get(i));
                }
            }
            sidePanel.attachTo(panel);
        }

        panel.child(Flow.row()
                .name("bottom_row")
                .bottom(7)
                .coverChildrenHeight()
                .margin(4, 0)
                .crossAxisAlignment(Alignment.CrossAxis.CENTER)
                .child(playerInv)
                .childIf(!disableButtons, () -> createButtons(panel, panelSyncManager, guiData))
        );

        // 页签条悬在面板上沿之外：页签 0 是原有的信息页，页签 1 是仓室索引页
        // 与单方块机器/仓保持一致，页签从面板左沿开始排布；居中会让页签随面板宽度飘移
        panel.child(Flow.row()
                .name("tab_row")
                .coverChildrenWidth()
                .left(0)
                .coverChildrenHeight()
                .topRel(0f, 3, 1f)
                .child(new GTPageButton(0, pageController)
                        .tab(GuiTextures.TAB_TOP, 0)
                        .addTooltipLine(IKey.lang("gregtech.multiblock.tab.info"))
                        .overlay(new ItemDrawable(mte.getStackForm()).asIcon().size(16)))
                .child(new GTPageButton(1, pageController)
                        .tab(GuiTextures.TAB_TOP, 0)
                        .addTooltipLine(IKey.lang("gregtech.multiblock.tab.parts"))
                        .overlay(new ItemDrawable(MetaTileEntities.ITEM_IMPORT_BUS[0].getStackForm())
                                .asIcon().size(16)))
                .child(new GTPageButton(2, pageController)
                        .tab(GuiTextures.TAB_TOP, 0)
                        .addTooltipLine(IKey.lang("gregtech.multiblock.tab.preview"))
                        .overlay(GTGuiTextures.BUTTON_STRUCTURE.asIcon().size(16))));

        return panel;
    }

    private IWidget createPartsPage(MultiblockPartsSyncHandler partsSyncHandler, int totalHeight) {
        var root = new ParentWidget<>();
        // 只有主控页（信息页）需要背景，其余页签保持干净
        root.name("parts_root")
                .size(190, screenHeight)
                .pos(4, 4);
        root.child(new MultiblockPartsWidget(partsSyncHandler)
                .pos(2, 2)
                .size(186, screenHeight - 4));

        var page = new ParentWidget<>();
        page.name("multiblock_parts_page")
                .pos(0, 0)
                .size(width, totalHeight);
        page.child(root);
        return page;
    }

    /**
     * 朝向预览页：把原来侧边栏里的"机器朝向预览"搬进页签。
     * <p>
     * 预览的同步值只能注册一次，所以 {@link MultiblockWithDisplayBase} 那边同时把侧边按钮关掉了。
     * 预览不可用（配置关闭 / 客户端没有世界）时给一段提示，页签本身仍然存在，避免页签下标错位。
     */
    private IWidget createPreviewPage(PanelSyncManager panelSyncManager, int totalHeight) {
        var page = new ParentWidget<>();
        page.name("multiblock_preview_page")
                .pos(0, 0)
                .size(width, totalHeight);

        IWidget content = mte.createWorldPreviewPage(panelSyncManager, 190, screenHeight);
        if (content != null) {
            page.child(new ParentWidget<>()
                    .name("preview_root")
                    .size(190, screenHeight)
                    .pos(4, 4)
                    .child(content));
        } else {
            page.child(IKey.lang("gregtech.multiblock.tab.preview.unavailable").asWidget().pos(8, 8));
        }
        return page;
    }

    /**
     * @param progressMulti    the multiblock with progress bars
     * @param panelSyncManager the sync manager for synchronizing widgets
     */
    @Nullable
    protected Flow createBars(@NotNull ProgressBarMultiblock progressMulti,
                              @NotNull PanelSyncManager panelSyncManager) {
        final int count = progressMulti.getProgressBarCount();
        final int calculatedRows = calculateRows(count);

        Flow column = Flow.column()
                .name("bar_col")
                .margin(4, 0)
                .top(5 + screenHeight)
                .widthRel(1f)
                .height(Bars.HEIGHT * calculatedRows);

        List<UnaryOperator<TemplateBarBuilder>> barBuilders = new ArrayList<>(progressMulti.getProgressBarCount());
        progressMulti.registerBars(barBuilders, panelSyncManager);

        for (int r = 0; r < calculatedRows; r++) {

            final int calculatedCols = calculateCols(count, r);

            Flow row = Flow.row()
                    .name("bar_row:" + r)
                    .widthRel(1f)
                    .mainAxisAlignment(Alignment.MainAxis.SPACE_BETWEEN)
                    .height(Bars.HEIGHT);

            // the numbers for the given row of bars
            int from = r * (count - calculatedCols);
            int to = from + calculatedCols;

            // calculate bar width
            int barCount = Math.max(1, to - from);
            int barWidth = (Bars.FULL_WIDTH / barCount) - (barCount - 1);

            for (int i = from; i < to; i++) {
                ProgressWidget widget;
                if (i < barBuilders.size()) {
                    widget = barBuilders.get(i)
                            .apply(new TemplateBarBuilder())
                            .build();
                } else {
                    widget = new ProgressWidget()
                            .addTooltipLine("Error! no bar for index: " + i)
                            .background(new Rectangle().color(Color.RED.main));
                }

                row.child(widget.size(barWidth, Bars.HEIGHT)
                        .name(mte.getClass().getSimpleName() + ":bar:" + i)
                        .direction(ProgressWidget.Direction.RIGHT));
            }

            column.child(row);
        }
        return column;
    }

    protected Widget<?> createScreen(PanelSyncManager syncManager) {
        var parent = new ParentWidget<>();

        if (displayText != NO_OP) {
            MultiblockUIBuilder display = builder();
            if (mte instanceof RecipeMapMultiblockController controller && controller.supportsRunSettings()) {
                display.setRunController(controller);
            }
            display.setAction(this.displayText);
            display.sync("display", syncManager);

            parent.child(new ScrollableTextWidget()
                    .name("display_text")
                    .sizeRel(1f)
                    .alignment(Alignment.TopLeft)
                    .margin(4)
                    .autoUpdate(true)
                    .textBuilder(display::build));
        }

        if (this.screenFunction != null) {
            this.screenFunction.addWidgets(parent, syncManager);
        }

        return parent.childIf(!disableIndicator, () -> createIndicator(syncManager))
                .name("display_root")
                .background(getDisplayBackground())
                .size(190, screenHeight)
                .pos(4, 4);
    }

    private UITexture getDisplayBackground() {
        return mte.getUITheme().getDisplayBackground();
    }

    @NotNull
    protected Flow createButtons(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager,
                                 PosGuiData guiData) {
        IWidget flexButton = this.flexButton.apply(guiData, panelSyncManager);
        if (flexButton == null) {
            flexButton = new ToggleButton()
                    .name("flex_none")
                    .value(ALWAYS_ON)
                    .overlay(GTGuiTextures.OVERLAY_NO_FLEX)
                    .size(18)
                    .addTooltipLine(IKey.lang("gregtech.multiblock.universal.no_flex_button"));
        }
        var powerButton = createPowerButton(mainPanel, panelSyncManager);

        return Flow.column()
                .name("button_col")
                .right(4)
                .coverChildren()
                .child(createDistinctButton(mainPanel, panelSyncManager))
                .child(createVoidingButton(mainPanel, panelSyncManager))
                .child(flexButton)
                .childIf(powerButton != null, () -> powerButton);
    }
    protected IWidget createDistinctButton(@NotNull ModularPanel mainPanel,
                                           @NotNull PanelSyncManager panelSyncManager) {
        if (!(mte instanceof IDistinctBusController distinct) || !distinct.canBeDistinct()) {
            return new ToggleButton()
                    .name("distinct_none")
                    .value(ALWAYS_ON)
                    .size(18)
                    .overlay(GTGuiTextures.OVERLAY_DISTINCT_BUSES[0])
                    .addTooltipLine(IKey.lang("gregtech.multiblock.universal.distinct_not_supported"));
        }

        return new ToggleButton()
                .name("distinct_button")
                .size(18)
                .value(new BooleanSyncValue(distinct::isDistinct, distinct::setDistinct))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_DISTINCT_BUSES[1])
                .overlay(false, GTGuiTextures.OVERLAY_DISTINCT_BUSES[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.distinct_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.distinct_disabled"));
    }

    protected IWidget createVoidingButton(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager) {
        if (!mte.shouldShowVoidingModeButton()) {
            return new ToggleButton()
                    .name("voiding_none")
                    .value(ALWAYS_ON)
                    .size(18)
                    .overlay(GTGuiTextures.OVERLAY_VOID_NONE)
                    .addTooltipLine(IKey.lang("gregtech.gui.multiblock_voiding_not_supported"));
        }

        IntSyncValue voidingValue = new IntSyncValue(mte::getVoidingMode, mte::setVoidingMode);

        return new CycleButtonWidget()
                .name("voiding_button")
                .size(18)
                .value(voidingValue)
                .length(4)
                .stateOverlay(0, GTGuiTextures.MULTIBLOCK_VOID[0])
                .stateOverlay(1, GTGuiTextures.MULTIBLOCK_VOID[1])
                .stateOverlay(2, GTGuiTextures.MULTIBLOCK_VOID[2])
                .stateOverlay(3, GTGuiTextures.MULTIBLOCK_VOID[3])
                .tooltipBuilder(t -> t.addLine(
                        IKey.lang(MultiblockWithDisplayBase.getVoidingModeTooltip(voidingValue.getIntValue()))));
    }

    @NotNull
    protected Flow createSideButtons(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager,
                                     PosGuiData guiData) {
        return Flow.row()
                .name("side_col")
                .coverChildren()
                .posRel(Alignment.CenterLeft)
                .children(createSideButtonWidgets(mainPanel, panelSyncManager, guiData));
    }

    /**
     * 侧边栏里那排按钮的完整列表（原来的横向按钮行，现在挪到面板右侧竖排）。
     * <p>
     * 顺序与旧版的从左到右一致；调用方负责按竖排方向摆放。
     */
    @NotNull
    protected List<IWidget> createSideButtonWidgets(@NotNull ModularPanel mainPanel,
                                                   @NotNull PanelSyncManager panelSyncManager,
                                                   PosGuiData guiData) {
        List<IWidget> buttons = new ArrayList<>();
        // 结构调整按钮对所有多方块都可用
        buttons.add(createStructureDelayCheckButton(mainPanel, panelSyncManager));
        if (mte instanceof IBatch batch && batch.isBatchAllowed()) {
            buttons.add(createBatchButton(mainPanel, panelSyncManager));
        }
        if (mte instanceof IRecipeControl recipeControl && recipeControl.enableExtendControl()) {
            buttons.add(lockRecipesButton(mainPanel, panelSyncManager));
            buttons.add(lackEnergyWarningButton(mainPanel, panelSyncManager));
        }
        if (mte instanceof IGenerator) {
            buttons.add(overFlowButton(mainPanel, panelSyncManager));
        }
        addIfNotNull(buttons, subTickOverclockingButton());
        // 这些按钮由具体多方块通过 configure*Button 提供，没提供就不显示（不再放空按钮占位）
        addIfNotNull(buttons, this.gcymButton.apply(guiData, panelSyncManager));
        addIfNotNull(buttons, this.parallelButton.apply(guiData, panelSyncManager));
        addIfNotNull(buttons, this.threadButton.apply(guiData, panelSyncManager));
        addIfNotNull(buttons, this.overclockButton.apply(guiData, panelSyncManager));
        addIfNotNull(buttons, this.accelerateButton.apply(guiData, panelSyncManager));
        for (BiFunction<PosGuiData, PanelSyncManager, IWidget> factory : this.extraSideButtons) {
            addIfNotNull(buttons, factory.apply(guiData, panelSyncManager));
        }
        return buttons;
    }

    public MultiblockUIFactory addSideButton(@NotNull BiFunction<PosGuiData, PanelSyncManager, IWidget> buttonFactory) {
        this.extraSideButtons.add(buttonFactory);
        return this;
    }

    private static void addIfNotNull(@NotNull List<IWidget> buttons, @Nullable IWidget button) {
        if (button != null) {
            buttons.add(button);
        }
    }


    protected IWidget createBatchButton(@NotNull ModularPanel mainPanel,
                                        @NotNull PanelSyncManager panelSyncManager) {
        if (!(mte instanceof IBatch controllable) || !controllable.isBatchAllowed()) {
            return new ToggleButton()
                    .name("distinct_none")
                    .size(18)
                    .value(ALWAYS_ON)
                    .overlay(GTGuiTextures.OVERLAY_BATCH[0])
                    .addTooltipLine(IKey.lang("gregtech.gui.multiblock_batch_not_supported"));
        }

        return new ToggleButton()
                .name("batch_button")
                .size(18)
                .value(new BooleanSyncValue(controllable::isBatchEnable, controllable::setBatchEnable))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_BATCH[1])
                .overlay(false, GTGuiTextures.OVERLAY_BATCH[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.batch_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.batch_disabled"));
    }

    //lockRecipesButton
    protected IWidget lockRecipesButton(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager) {
        if (!(mte instanceof IRecipeControl controllable) || !controllable.enableExtendControl()) {
            return new ToggleButton()
                    .name("lock_none")
                    .size(18)
                    .value(ALWAYS_ON)
                    .overlay(GTGuiTextures.OVERLAY_RECIPE_LOCK[0])
                    .addTooltipLine(IKey.lang("gregtech.gui.multiblock_lock_not_supported"));
        }

        return new ToggleButton()
                .name("lock_button")
                .size(18)
                .value(new BooleanSyncValue(controllable::isRecipeLocked, controllable::setRecipeLocked))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_RECIPE_LOCK[1])
                .overlay(false, GTGuiTextures.OVERLAY_RECIPE_LOCK[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.lock_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.lock_disabled"));
    }

    protected IWidget lackEnergyWarningButton(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager) {
        if (!(mte instanceof IRecipeControl controllable) || !controllable.enableExtendControl()) {
            return new ToggleButton()
                    .name("lack_energy_none")
                    .size(18)
                    .value(ALWAYS_ON)
                    .overlay(GTGuiTextures.OVERLAY_LACK_ENERGY[0])
                    .addTooltipLine(IKey.lang("gregtech.gui.multiblock_lack_not_supported"));
        }

        return new ToggleButton()
                .name("lack_energy")
                .size(18)
                .value(new BooleanSyncValue(controllable::isEnergyLackWarningEnabled, controllable::setEnergyLackWarningEnabled))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_LACK_ENERGY[1])
                .overlay(false, GTGuiTextures.OVERLAY_LACK_ENERGY[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.lack_energy_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.lack_energy_disabled"));
    }

    protected IWidget overFlowButton(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager) {
        if (!(mte instanceof IGenerator controllable)) {
            return new ToggleButton()
                    .name("over_flow_none")
                    .size(18)
                    .value(ALWAYS_ON)
                    .overlay(GTGuiTextures.OVERLAY_LACK_ENERGY[0])
                    .addTooltipLine(IKey.lang("gregtech.gui.multiblock_over_flow_not_supported"));
        }

        return new ToggleButton()
                .name("over_flow")
                .size(18)
                .value(new BooleanSyncValue(controllable::isEnergyOverFlow, controllable::setEnergyOverFlowMode))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_LACK_ENERGY[1])
                .overlay(false, GTGuiTextures.OVERLAY_LACK_ENERGY[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.over_flow_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.over_flow_disabled"));
    }

    /**
     * 切换超频是否使用子刻处理：开启时耗时低于 1t 的超频会转成并行，关闭时按标准超频在 1t 停止。
     * 只有支持运行设置且其超频逻辑允许切换的多方块才显示。
     */
    @Nullable
    protected IWidget subTickOverclockingButton() {
        if (!(mte instanceof RecipeMapMultiblockController controller)) {
            return null;
        }
        MultiblockRecipeLogic logic = controller.getRecipeMapWorkable();
        if (!logic.isAllowOverclocking() || !logic.supportsSubTickOverclocking()) {
            return null;
        }
        return new ToggleButton()
                .name("sub_tick_overclocking")
                .size(18)
                .value(new BooleanSyncValue(logic::isSubTickOverclockingEnabled, logic::setSubTickOverclockingEnabled))
                .disableHoverBackground()
                .overlay(true, GTGuiTextures.OVERLAY_TICK_CROSS[1])
                .overlay(false, GTGuiTextures.OVERLAY_TICK_CROSS[0])
                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.sub_tick_oc_enabled"))
                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.sub_tick_oc_disabled"));
    }

    protected IWidget createStructureDelayCheckButton(@NotNull ModularPanel mainPanel,
                                                 @NotNull PanelSyncManager panelSyncManager) {

        var throttlePanel = panelSyncManager.syncedPanel("structure_button", true, this::createStructureCheckPanel);
        // 配置按钮 - 打开结构调整UI
        return new ButtonWidget<>()
                .size(18)
                .overlay( new ItemDrawable(mte.getStackForm()).asIcon().size(16))
                .addTooltipLine(IKey.lang("结构调整"))
                .onMousePressed(mouseButton -> {
                    if (throttlePanel.isPanelOpen()) {
                        throttlePanel.closePanel();
                    } else {
                        throttlePanel.openPanel();
                    }
                    return true;
                });
    }

    protected ModularPanel createStructureCheckPanel(PanelSyncManager syncManager, IPanelHandler syncHandler) {
        //两个按钮 一个开启延迟检测 一个进行多方块成型检查
        BooleanSyncValue delayCheckSync = new BooleanSyncValue(mte::isDelayCheck, mte::setDelayCheck);
        IntSyncValue delayStructureCheckStandbyValue = new IntSyncValue(mte::getDelayStructureCheckStandby, mte::setDelayStructureCheckStandby);
        IntSyncValue delayStructureCheckWorkValue = new IntSyncValue(mte::getDelayStructureCheckWork, mte::setDelayStructureCheckWork);
        syncManager.syncValue("delay_standby", delayStructureCheckStandbyValue);
        syncManager.syncValue("delay_work", delayStructureCheckWorkValue);
        syncManager.registerSyncedAction("structure_check", false, true, buf -> {
            mte.checkStructurePattern();
            EntityPlayer player = syncManager.getPlayer();
            if (player != null) {
                player.sendMessage(new TextComponentTranslation(
                        "位于" + mte.getPos() + "的" + mte.getStackForm().getDisplayName() + "结构" +
                                (mte.isStructureFormed() ? "成型" : "不成型")));
            }
        });

        // 为待机延迟创建字符串同步值
        StringSyncValue standbyDelayStringValue = new StringSyncValue(
                () -> "待机延迟: " + mte.getDelayStructureCheckStandby() + "t",
                str -> {}
        );

        // 为工作延迟创建字符串同步值
        StringSyncValue workDelayStringValue = new StringSyncValue(
                () -> "工作延迟: " + mte.getDelayStructureCheckWork() + "t",
                str -> {}
        );

        return GTGuis.createPopupPanel("structure_button", 180, 100)
                .child(Flow.row()
                        .pos(4, 4)
                        .height(16)
                        .coverChildrenWidth()
                        .child(new ItemDrawable(mte.getStackForm())
                                .asWidget()
                                .size(16)
                                .marginRight(4))
                        .child(IKey.lang("设备结构模式")
                                .asWidget()
                                .heightRel(1.0f)))

                .child(Flow.row()
                        .pos(4, 24)
                        .height(18)
                        .child(new ButtonWidget<>()
                                .name("structure_check_button")
                                .size(18)
                                .onMousePressed(mouseButton -> {
                                    syncManager.callSyncedAction("structure_check");
                                    return true;
                                })
                                .overlay(GTGuiTextures.BUTTON_STRUCTURE)
                                .addTooltipLine(IKey.lang("gregtech.multiblock.universal.structure_check"))
                                .disableHoverBackground())

                        .child(new ToggleButton()
                                .name("delay_check_button")
                                .size(18)
                                .disableHoverBackground()
                                .overlay(true,  GTGuiTextures.BUTTON_POWER[1])
                                .overlay(false,  GTGuiTextures.BUTTON_POWER[0])
                                .value(delayCheckSync)
                                .addTooltipLine(IKey.str("延迟检测多方块（延长多方块成型检测的时间间隔）"))
                                .disableHoverBackground()
                        )
                )

                // 添加待机检测延迟控制行
                .child(Flow.row()
                        .top(48)
                        .height(20)
                        .child(new ButtonWidget<>()
                                .left(5).width(40)
                                .height(18)
                                .tooltip(tooltip -> tooltip
                                        .addLine(IKey.str("减小待机检测延迟")))
                                .onMousePressed(mouseButton -> {
                                    delayStructureCheckStandbyValue.setValue(MathHelper.clamp(
                                            delayStructureCheckStandbyValue.getValue() -
                                                    GTUtility.getIncrementValue(MouseData.create(mouseButton)),
                                            20, 1200));
                                    return true;
                                })
                                .onUpdateListener(widget -> widget.overlay(GTUtility.createAdjustOverlay(false)))
                        )
                        .child(new TextFieldWidget()
                                .left(50)
                                .width(76)
                                .height(18)
                                .setValidator(str -> standbyDelayStringValue.getValue())
                                .value(standbyDelayStringValue)
                                .background(GTGuiTextures.DISPLAY)
                                .setTextColor(0x404040)
                        )
                        .child(new ButtonWidget<>()
                                .left(131)
                                .width(40)
                                .height(18)
                                .tooltip(tooltip -> tooltip
                                        .addLine(IKey.str("增大待机检测延迟")))
                                .onMousePressed(mouseButton -> {
                                    delayStructureCheckStandbyValue.setValue(MathHelper.clamp(
                                            delayStructureCheckStandbyValue.getValue() +
                                                    GTUtility.getIncrementValue(MouseData.create(mouseButton)),
                                            20, 1200));
                                    return true;
                                })
                                .onUpdateListener(widget -> widget.overlay(GTUtility.createAdjustOverlay(true)))
                        )
                )

                // 添加工作检测延迟控制行
                .child(Flow.row()
                        .top(72)
                        .height(20)
                        .child(new ButtonWidget<>()
                                .left(5).width(40)
                                .height(18)
                                .tooltip(tooltip -> tooltip
                                        .addLine(IKey.str("减小工作检测延迟")))
                                .onMousePressed(mouseButton -> {
                                    delayStructureCheckWorkValue.setValue(MathHelper.clamp(
                                            delayStructureCheckWorkValue.getValue() -
                                                    GTUtility.getIncrementValue(MouseData.create(mouseButton)),
                                            20, 1200));
                                    return true;
                                })
                                .onUpdateListener(widget -> widget.overlay(GTUtility.createAdjustOverlay(false)))
                        )
                        .child(new TextFieldWidget()
                                .left(50)
                                .width(76)
                                .height(18)
                                .setValidator(str -> workDelayStringValue.getValue())
                                .value(workDelayStringValue)
                                .background(GTGuiTextures.DISPLAY)
                                .setTextColor(0x404040)
                        )
                        .child(new ButtonWidget<>()
                                .left(131)
                                .width(40)
                                .height(18)
                                .tooltip(tooltip -> tooltip
                                        .addLine(IKey.str("增大工作检测延迟")))
                                .onMousePressed(mouseButton -> {
                                    delayStructureCheckWorkValue.setValue(MathHelper.clamp(
                                            delayStructureCheckWorkValue.getValue() +
                                                    GTUtility.getIncrementValue(MouseData.create(mouseButton)),
                                            20, 1200));
                                    return true;
                                })
                                .onUpdateListener(widget -> widget.overlay(GTUtility.createAdjustOverlay(true)))
                        )
                );
    }

    @Nullable
    protected Widget<?> createPowerButton(@NotNull ModularPanel mainPanel, @NotNull PanelSyncManager panelSyncManager) {
        if (mte instanceof IControllable controllable) {
            Icon detail = GTGuiTextures.BUTTON_POWER_DETAIL.asIcon().size(18, 6).marginTop(24);
            BooleanSyncValue controllableSync = new BooleanSyncValue(controllable::isWorkingEnabled,
                    controllable::setWorkingEnabled);

            return new ToggleButton()
                    .name("power_button")
                    .size(18)
                    .disableHoverBackground()
                    .overlay(true, detail, GTGuiTextures.BUTTON_POWER[1])
                    .overlay(false, detail, GTGuiTextures.BUTTON_POWER[0])
                    .value(controllableSync)
                    .marginTop(4);
        }

        return null;
    }

    @FunctionalInterface
    public interface ScreenFunction {

        void addWidgets(ParentWidget<?> parent, PanelSyncManager syncManager);
    }

    public static final class Screen {

        public static int WIDTH = 190;

        private Screen() {}
    }

    public static final class Bars {

        public static int FULL_WIDTH = Screen.WIDTH;
        public static int HEIGHT = 7;

        private Bars() {}
    }
}
