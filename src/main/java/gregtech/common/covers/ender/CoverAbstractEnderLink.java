package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.drawable.GTObjectDrawable;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.common.mui.widget.GTTextFieldWidget;
import gregtech.integration.ftb.utility.FTBTeamHelper;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.util.Constants;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

@SuppressWarnings("SameParameterValue")
public abstract class CoverAbstractEnderLink<T extends VirtualEntry> extends CoverBase
        implements CoverWithUI, ITickable, IControllable {

    protected static final Pattern COLOR_INPUT_PATTERN = Pattern.compile("[0-9a-fA-F]*");

    protected @Nullable T activeEntry = null;
    protected int color = VirtualEntry.DEFAULT_COLOR_INT;
    private String cachedColorStr = VirtualEntry.DEFAULT_COLOR;
    private @Nullable String cachedChannelName;
    protected @Nullable UUID playerUUID = null;
    private boolean isPrivate = false;
    private boolean workingEnabled = true;
    private boolean ioEnabled = false;

    public CoverAbstractEnderLink(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                                  @NotNull EnumFacing attachedSide) {
        super(definition, coverableView, attachedSide);
    }

    protected abstract EntryTypes<T> getType();

    protected abstract String identifier();

    protected abstract void onActiveEntryChanged(@Nullable T entry);

    protected int getPanelHeight() {
        return 204;
    }

    @Override
    public boolean allowsCopyPasteTool() {
        return false;
    }

    public int getColor() {
        return this.color;
    }

    public String getColorStr() {
        return this.cachedColorStr;
    }

    private void setColorInternal(int newColor) {
        if (this.color != newColor) {
            this.color = newColor;
            this.cachedColorStr = VirtualEntry.formatColor(newColor);
            this.cachedChannelName = null;
        }
    }

    public boolean isDisabledColor() {
        return VirtualEntry.isDisabledColor(this.color);
    }

    protected final String createName() {
        if (this.cachedChannelName == null) {
            this.cachedChannelName = identifier() + this.cachedColorStr;
        }
        return this.cachedChannelName;
    }

    protected final @Nullable UUID getOwner() {
        return isPrivate ? playerUUID : null;
    }

    protected final @Nullable UUID getPlayerUUID() {
        return playerUUID;
    }

    protected boolean isAttachedToHost() {
        CoverableView view = getCoverableView();
        if (!view.isValid()) return false;
        if (view.getCoverAtSide(getAttachedSide()) == this) return true;
        if (view instanceof PipeCoverableImplementation pipeView) {
            TileEntity te = pipeView.getTileEntityHere();
            if (te instanceof IPipeTile<?, ?> pipe) {
                return pipe.isValidTile() && pipe.getCoverableImplementation().getCoverAtSide(getAttachedSide()) == this;
            }
        }
        return false;
    }

    protected boolean hasValidBindingConfig() {
        if (isDisabledColor()) return false;
        return !this.isPrivate || this.playerUUID != null;
    }

    public boolean isLinked() {
        if (VirtualEnderRegistry.isCorrupted()) {
            return false;
        }
        if (VirtualEnderRegistry.isServerSessionActive(getWorld())) {
            return resolveServerEntry(false) != null;
        }
        return hasValidBindingConfig();
    }

    protected final @Nullable T resolveServerEntry(boolean createIfMissing) {
        if (!isAttachedToHost() || !VirtualEnderRegistry.isServerSessionActive(getWorld())) {
            setActiveEntry(null);
            return null;
        }
        if (!hasValidBindingConfig()) {
            setActiveEntry(null);
            return null;
        }
        String name = createName();
        UUID owner = getOwner();
        T entry = VirtualEnderRegistry.getEntry(owner, getType(), name);
        if (entry == null && createIfMissing) {
            entry = VirtualEnderRegistry.getOrCreateEntry(owner, getType(), name);
            entry.setColor(this.color);
        }
        if (entry != null && entry.isInvalidated()) {
            entry = null;
        }
        setActiveEntry(entry);
        return entry;
    }

    private void setActiveEntry(@Nullable T entry) {
        if (this.activeEntry != entry) {
            this.activeEntry = entry;
            onActiveEntryChanged(entry);
        } else if (entry == null) {
            onActiveEntryChanged(null);
        }
    }

    boolean applyServerBindingChange(int newColor, boolean newPrivate, @Nullable UUID newOwner,
                                     boolean createIfMissing) {
        if (!isAttachedToHost() || !VirtualEnderRegistry.isServerSessionActive(getWorld())) {
            return false;
        }
        boolean configChanged = this.color != newColor ||
                this.isPrivate != newPrivate ||
                !Objects.equals(this.playerUUID, newOwner);
        setColorInternal(newColor);
        this.isPrivate = newPrivate;
        this.playerUUID = newOwner;
        resolveServerEntry(createIfMissing);
        if (configChanged) {
            markDirty();
            syncBindingToClients();
        }
        return true;
    }

    private void syncBindingToClients() {
        if (getWorld() != null && !getWorld().isRemote && isAttachedToHost()) {
            writeCustomData(GregtechDataCodes.UPDATE_PRIVATE, this::writeInitialSyncData);
        }
    }

    private void applyClientBindingSnapshot(@Nullable UUID uuid, boolean priv, int col) {
        this.playerUUID = uuid;
        this.isPrivate = priv;
        setColorInternal(col);
    }

    protected boolean canAccess(@Nullable UUID other) {
        if (!this.isPrivate) {
            return true;
        }
        if (this.playerUUID == null || other == null) {
            return false;
        }
        return this.playerUUID.equals(other) || isSameTeam(this.playerUUID, other);
    }

    protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) {
        return FTBTeamHelper.isSameTeam(owner, other);
    }

    @Override
    public void readCustomData(int discriminator, @NotNull PacketBuffer buf) {
        super.readCustomData(discriminator, buf);
        if (discriminator == GregtechDataCodes.UPDATE_PRIVATE) {
            readInitialSyncData(buf);
        }
    }

    @Override
    public @NotNull EnumActionResult onScrewdriverClick(@NotNull EntityPlayer playerIn, @NotNull EnumHand hand,
                                                        @NotNull CuboidRayTraceResult hitResult) {
        if (getWorld() != null && !getWorld().isRemote) {
            openUI((EntityPlayerMP) playerIn);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    public void onAttachment(@NotNull CoverableView coverableView, @NotNull EnumFacing side,
                             @Nullable EntityPlayer player, @NotNull ItemStack itemStack) {
        super.onAttachment(coverableView, side, player, itemStack);
        if (player != null) {
            this.playerUUID = player.getUniqueID();
        }
    }

    public void updateColor(String str) {
        if (!VirtualEntry.isValidHexColor(str)) {
            return;
        }
        int parsed = VirtualEntry.parseColorStrict(str);
        if (VirtualEnderRegistry.isServerSessionActive(getWorld())) {
            applyServerBindingChange(parsed, this.isPrivate, this.playerUUID, true);
        } else if (getWorld() != null && getWorld().isRemote) {
            setColorInternal(parsed);
        }
    }

    void onUiColorChanged(String str, UUID viewerUuid, boolean isClient) {
        if (!VirtualEntry.isValidHexColor(str)) return;
        int parsed = VirtualEntry.parseColorStrict(str);
        if (parsed == this.color) return;
        if (isClient) {
            if (!this.isPrivate || viewerUuid.equals(this.playerUUID)) {
                setColorInternal(parsed);
            }
            return;
        }
        if (!isAttachedToHost() || !canAccess(viewerUuid)) return;
        applyServerBindingChange(parsed, this.isPrivate, this.playerUUID, true);
    }

    private void onUiPrivateChanged(boolean newPrivate, UUID viewerUuid, boolean isClient) {
        if (isClient) {
            if (!this.isPrivate || viewerUuid.equals(this.playerUUID)) {
                if (newPrivate && !this.isPrivate) {
                    this.playerUUID = viewerUuid;
                }
                this.isPrivate = newPrivate;
            }
            return;
        }
        if (!isAttachedToHost() || !canAccess(viewerUuid)) return;
        UUID nextOwner = (newPrivate && !this.isPrivate) ? viewerUuid : this.playerUUID;
        applyServerBindingChange(this.color, newPrivate, nextOwner, true);
    }

    private void onUiIoChanged(boolean newIo, UUID viewerUuid, boolean isClient) {
        if (isClient) {
            if (!this.isPrivate || viewerUuid.equals(this.playerUUID)) {
                this.ioEnabled = newIo;
            }
            return;
        }
        if (!isAttachedToHost() || !canAccess(viewerUuid)) return;
        setIoEnabled(newIo);
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        settings.canInteractWith(player -> player != null &&
                player.world == getWorld() &&
                isAttachedToHost() &&
                getPos() != null &&
                player.getDistanceSq(getPos().getX() + 0.5, getPos().getY() + 0.5, getPos().getZ() + 0.5) <= 64.0);
        if (!guiData.isClient()) {
            resolveServerEntry(false);
        }
        return GTGuis.createPanel(this, 176, getPanelHeight())
                .child(CoverWithUI.createTitleRow(getPickItem()))
                .child(createWidgets(guiData, guiSyncManager))
                .bindPlayerInventory();
    }

    protected Flow createWidgets(GuiData data, PanelSyncManager syncManager) {
        UUID uuid = data.getPlayer().getUniqueID();
        boolean isClient = data.isClient();

        BooleanSyncValue corruptedSync = new BooleanSyncValue(VirtualEnderRegistry::isCorrupted);
        syncManager.syncValue("registry_corrupted", corruptedSync);

        StringSyncValue colorSync = new StringSyncValue(this::getColorStr,
                str -> onUiColorChanged(str, uuid, isClient));
        IPanelHandler entrySelectorSH = syncManager.syncedPanel("entry_selector", true,
                entrySelector(getType(), uuid));

        Flow topRow = Flow.row().marginBottom(2)
                .coverChildrenHeight()
                .child(createPrivateButton(uuid, isClient))
                .child(createColorIcon(corruptedSync))
                .child(new TextFieldWidget()
                        .height(18)
                        .value(colorSync)
                        .setTextColor(Color.WHITE.main)
                        .setPattern(COLOR_INPUT_PATTERN)
                        .setValidator(s -> VirtualEntry.isValidHexColor(s) ? s.toUpperCase(Locale.ROOT) : getColorStr())
                        .widthRel(0.5f)
                        .marginRight(2));

        IWidget inlineSlot = createInlineEntrySlot(data, syncManager, uuid);
        if (inlineSlot != null) {
            topRow.child(inlineSlot);
        }

        topRow.child(new ButtonWidget<>()
                .overlay(GTGuiTextures.MENU_OVERLAY)
                .background(GTGuiTextures.MC_BUTTON)
                .disableHoverBackground()
                .addTooltipLine(IKey.lang("cover.generic.ender.open_selector"))
                .onMousePressed(i -> {
                    if (entrySelectorSH.isPanelOpen()) {
                        entrySelectorSH.closePanel();
                    } else {
                        entrySelectorSH.openPanel();
                    }
                    return true;
                }));

        Flow column = Flow.column().coverChildrenHeight().top(24)
                .margin(7, 0).widthRel(1f)
                .child(IKey.lang("cover.generic.ender.corrupted_warning")
                        .color(0xCC3333)
                        .asWidget()
                        .height(10)
                        .widthRel(1f)
                        .marginBottom(1)
                        .setEnabledIf(w -> corruptedSync.getBoolValue()))
                .child(topRow);

        IWidget contentRow = createContentRow(data, syncManager, uuid);
        if (contentRow != null) {
            column.child(contentRow);
        }

        return column.child(createIoRow(uuid, isClient));
    }

    protected @Nullable IWidget createInlineEntrySlot(GuiData data, PanelSyncManager syncManager, UUID viewerUuid) {
        return null;
    }

    protected @Nullable IWidget createContentRow(GuiData data, PanelSyncManager syncManager, UUID viewerUuid) {
        return null;
    }

    protected IWidget createColorIcon(BooleanSyncValue corruptedSync) {
        return new DynamicDrawable(() -> new Rectangle()
                .color(this.color)
                .asIcon().size(16))
                .asWidget()
                .background(GTGuiTextures.SLOT)
                .tooltipAutoUpdate(true)
                .tooltipBuilder(tooltip -> {
                    if (corruptedSync.getBoolValue()) {
                        tooltip.addLine(IKey.lang("cover.generic.ender.corrupted_warning"));
                    } else if (isDisabledColor()) {
                        tooltip.addLine(IKey.lang("cover.generic.ender.disabled"));
                    } else {
                        tooltip.addLine(IKey.str("#" + getColorStr()));
                    }
                })
                .size(18)
                .marginRight(2);
    }

    protected IWidget createPrivateButton(UUID uniqueID, boolean isClient) {
        BooleanSyncValue syncValue = new BooleanSyncValue(this::isPrivate,
                val -> onUiPrivateChanged(val, uniqueID, isClient));
        return new ToggleButton()
                .value(syncValue)
                .background(GTGuiTextures.PRIVATE_MODE_BUTTON[0])
                .hoverBackground(GTGuiTextures.PRIVATE_MODE_BUTTON[0])
                .selectedBackground(GTGuiTextures.PRIVATE_MODE_BUTTON[1])
                .selectedHoverBackground(GTGuiTextures.PRIVATE_MODE_BUTTON[1])
                .addTooltip(true, IKey.lang("cover.generic.ender.private.tooltip.enabled"))
                .addTooltip(false, IKey.lang("cover.generic.ender.private.tooltip.disabled"))
                .marginRight(2);
    }

    protected IWidget createIoRow(UUID uuid, boolean isClient) {
        BooleanSyncValue syncValue = new BooleanSyncValue(this::isIoEnabled,
                val -> onUiIoChanged(val, uuid, isClient));
        return Flow.row().marginBottom(2)
                .coverChildrenHeight()
                .child(new ToggleButton()
                        .value(syncValue)
                        .overlay(true, IKey.lang("behaviour.soft_hammer.enabled")
                                .color(Color.WHITE.main))
                        .overlay(false, IKey.lang("behaviour.soft_hammer.disabled")
                                .color(Color.WHITE.main))
                        .widthRel(0.6f)
                        .left(0));
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean isActivationAllowed) {
        if (this.workingEnabled != isActivationAllowed) {
            this.workingEnabled = isActivationAllowed;
            markDirty();
        }
    }

    public boolean isIoEnabled() {
        return ioEnabled;
    }

    protected void setIoEnabled(boolean ioEnabled) {
        if (this.ioEnabled != ioEnabled) {
            this.ioEnabled = ioEnabled;
            markDirty();
        }
    }

    protected boolean isPrivate() {
        return isPrivate;
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        packetBuffer.writeBoolean(this.playerUUID != null);
        if (this.playerUUID != null) {
            packetBuffer.writeUniqueId(this.playerUUID);
        }
        packetBuffer.writeBoolean(this.isPrivate);
        packetBuffer.writeInt(this.color);
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        UUID uuid = packetBuffer.readBoolean() ? packetBuffer.readUniqueId() : null;
        boolean priv = packetBuffer.readBoolean();
        int col = packetBuffer.readInt();
        applyClientBindingSnapshot(uuid, priv, col);
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.ioEnabled = nbt.getBoolean("IOAllowed");
        this.isPrivate = nbt.getBoolean("Private");
        this.workingEnabled = !nbt.hasKey("WorkingAllowed", Constants.NBT.TAG_BYTE) ||
                nbt.getBoolean("WorkingAllowed");
        this.playerUUID = parseUuidSafe(nbt.getString("PlacedUUID"));
        if (nbt.hasKey("Frequency", Constants.NBT.TAG_INT)) {
            setColorInternal(nbt.getInteger("Frequency"));
        } else {
            setColorInternal(VirtualEntry.DEFAULT_COLOR_INT);
        }
        this.activeEntry = null;
        onActiveEntryChanged(null);
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setBoolean("IOAllowed", this.ioEnabled);
        nbt.setBoolean("Private", this.isPrivate);
        nbt.setBoolean("WorkingAllowed", this.workingEnabled);
        if (this.playerUUID != null) {
            nbt.setString("PlacedUUID", this.playerUUID.toString());
        }
        nbt.setInteger("Frequency", this.color);
    }

    private static @Nullable UUID parseUuidSafe(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    protected PanelSyncHandler.IPanelBuilder entrySelector(EntryTypes<T> type, UUID viewerUuid) {
        return (syncManager, panelSyncHandler) -> {
            EnderSelectorSyncHandler<T> handler = new EnderSelectorSyncHandler<>(this, type, viewerUuid);
            syncManager.syncValue("channels", handler);

            GTTextFieldWidget editorField = new GTTextFieldWidget()
                    .value(handler.getDraftValue())
                    .setMaxLength(VirtualEntry.MAX_DESCRIPTION_LENGTH)
                    .setTextColor(Color.WHITE.main)
                    .onTextAccept(handler::submitEdit)
                    .width(112)
                    .height(18)
                    .marginRight(2);

            Flow rowsColumn = Flow.column()
                    .background(GTGuiTextures.DISPLAY.asIcon().size(164, 84))
                    .padding(3, 3)
                    .size(164, 84)
                    .left(6)
                    .top(22);

            for (int rowIndex = 0; rowIndex < EnderSelectorSyncHandler.PAGE_SIZE; rowIndex++) {
                rowsColumn.child(createFixedSelectorRow(rowIndex, handler, editorField));
            }

            Flow headerRow = Flow.row()
                    .size(148, 14)
                    .left(6)
                    .top(6)
                    .child(IKey.lang("cover.generic.ender.known_channels")
                            .color(UI_TITLE_COLOR)
                            .asWidget()
                            .width(96)
                            .height(12))
                    .child(new ButtonWidget<>()
                            .size(12, 12)
                            .background(GTGuiTextures.MC_BUTTON)
                            .overlay(IKey.str("<").color(Color.WHITE.main))
                            .setEnabledIf(w -> handler.getClientPage() > 0)
                            .onMousePressed(b -> {
                                handler.requestPageChange(-1);
                                return true;
                            }))
                    .child(IKey.dynamic(() -> (handler.getClientPage() + 1) + "/" + handler.getClientTotalPages())
                            .color(UI_TITLE_COLOR)
                            .alignment(Alignment.Center)
                            .asWidget()
                            .size(26, 12))
                    .child(new ButtonWidget<>()
                            .size(12, 12)
                            .background(GTGuiTextures.MC_BUTTON)
                            .overlay(IKey.str(">").color(Color.WHITE.main))
                            .setEnabledIf(w -> handler.getClientPage() + 1 < handler.getClientTotalPages())
                            .onMousePressed(b -> {
                                handler.requestPageChange(1);
                                return true;
                            }));

            IWidget statusWidget = IKey.dynamic(() -> formatSelectorStatus(handler))
                    .color(() -> handler.isStatusError() ? 0xCC3333 : UI_TITLE_COLOR)
                    .alignment(Alignment.CenterLeft)
                    .asWidget()
                    .size(164, 12)
                    .left(6)
                    .top(109);

            Flow editorRow = Flow.row()
                    .size(164, 18)
                    .left(6)
                    .top(124)
                    .setEnabledIf(w -> handler.isEditing())
                    .child(editorField)
                    .child(new ButtonWidget<>()
                            .size(24, 18)
                            .marginRight(2)
                            .background(GTGuiTextures.MC_BUTTON)
                            .overlay(IKey.lang("cover.generic.ender.save").color(Color.WHITE.main))
                            .onMousePressed(b -> {
                                handler.submitEdit(editorField.getText());
                                return true;
                            }))
                    .child(new ButtonWidget<>()
                            .size(24, 18)
                            .background(GTGuiTextures.MC_BUTTON)
                            .overlay(IKey.lang("cover.generic.ender.cancel").color(Color.WHITE.main))
                            .onMousePressed(b -> {
                                handler.cancelEdit();
                                editorField.setText("");
                                return true;
                            }));

            return GTGuis.createPopupPanel("entry_selector", 176, 154, true)
                    .child(headerRow)
                    .child(rowsColumn)
                    .child(statusWidget)
                    .child(editorRow);
        };
    }

    private IWidget createFixedSelectorRow(int rowIndex, EnderSelectorSyncHandler<T> handler,
                                           GTTextFieldWidget editorField) {
        return Flow.row()
                .height(18)
                .width(158)
                .marginBottom(1)
                .setEnabledIf(row -> handler.hasRow(rowIndex))
                .child(new DynamicDrawable(() -> {
                    EnderSelectorSyncHandler.RowSnapshot row = handler.getRow(rowIndex);
                    int swatchColor = row == null ? VirtualEntry.DEFAULT_COLOR_INT : row.color;
                    return new Rectangle().color(swatchColor).asIcon().size(14);
                }).asWidget()
                        .background(GTGuiTextures.SLOT)
                        .size(18)
                        .marginRight(2))
                .child(new ButtonWidget<>()
                        .size(76, 18)
                        .marginRight(2)
                        .background(GTGuiTextures.MC_BUTTON)
                        .overlay(IKey.dynamic(() -> formatRowLabel(handler.getRow(rowIndex)))
                                .alignment(Alignment.CenterLeft)
                                .color(Color.WHITE.main))
                        .tooltipAutoUpdate(true)
                        .tooltipBuilder(tooltip -> {
                            EnderSelectorSyncHandler.RowSnapshot row = handler.getRow(rowIndex);
                            if (row == null) return;
                            tooltip.addLine(IKey.str("#" + VirtualEntry.formatColor(row.color)));
                            if (!row.description.isEmpty()) {
                                tooltip.addLine(IKey.str(row.description));
                            }
                        })
                        .onMousePressed(b -> {
                            handler.requestSelect(rowIndex);
                            return true;
                        }))
                .child(new ButtonWidget<>()
                        .size(18, 18)
                        .marginRight(2)
                        .overlay(GuiTextures.GEAR)
                        .setEnabledIf(w -> handler.isClientCanEdit() && handler.hasRow(rowIndex))
                        .addTooltipLine(IKey.lang("cover.generic.ender.set_description.tooltip"))
                        .onMousePressed(b -> {
                            handler.beginEdit(rowIndex);
                            editorField.setText(handler.getDraftValue().getStringValue());
                            return true;
                        }))
                .child(new DynamicDrawable(() -> createRowPreviewDrawable(handler.getRow(rowIndex)))
                        .asWidget()
                        .background(getType() == EntryTypes.ENDER_FLUID ? GTGuiTextures.FLUID_SLOT : GTGuiTextures.SLOT)
                        .size(18)
                        .marginRight(2)
                        .tooltipAutoUpdate(true)
                        .tooltipBuilder(tooltip -> buildPreviewTooltip(handler.getRow(rowIndex), tooltip)))
                .child(new ButtonWidget<>()
                        .size(18, 18)
                        .overlay(GTGuiTextures.BUTTON_CROSS)
                        .setEnabledIf(w -> handler.canDeleteRow(rowIndex))
                        .addTooltipLine(IKey.lang("cover.generic.ender.delete_entry"))
                        .onMousePressed(b -> {
                            handler.requestDelete(rowIndex);
                            return true;
                        }));
    }

    private static String formatSelectorStatus(EnderSelectorSyncHandler<?> handler) {
        String key = handler.getStatusLangKey();
        if (key != null) {
            String arg = handler.getStatusArg();
            return arg != null ? IKey.lang(key, arg).get() : IKey.lang(key).get();
        }
        if (handler.isEditing()) {
            return IKey.lang("cover.generic.ender.set_description.title",
                    VirtualEntry.formatColor(handler.getEditingColor())).get();
        }
        if (handler.isClientCorrupted()) {
            return IKey.lang("cover.generic.ender.corrupted_warning").get();
        }
        return IKey.lang("cover.generic.ender.edit_hint").get();
    }

    private static String formatRowLabel(@Nullable EnderSelectorSyncHandler.RowSnapshot row) {
        if (row == null) return "";
        if (!row.description.isEmpty()) {
            return row.description.length() > 11 ? row.description.substring(0, 10) + "…" : row.description;
        }
        return VirtualEntry.formatColor(row.color);
    }

    private static IDrawable createRowPreviewDrawable(@Nullable EnderSelectorSyncHandler.RowSnapshot row) {
        if (row == null) return IDrawable.EMPTY;
        if (row.previewKind == EnderSelectorSyncHandler.PREVIEW_ITEM && !row.previewItem.isEmpty()) {
            GTObjectDrawable drawable = new GTObjectDrawable(row.previewItem, row.previewItem.getCount());
            drawable.setDrawBackground($ -> false);
            return drawable;
        }
        if (row.previewKind == EnderSelectorSyncHandler.PREVIEW_FLUID && row.previewFluid != null) {
            GTObjectDrawable drawable = new GTObjectDrawable(row.previewFluid, row.previewFluid.amount);
            drawable.setDrawBackground($ -> false);
            return drawable;
        }
        return IDrawable.EMPTY;
    }

    private static void buildPreviewTooltip(@Nullable EnderSelectorSyncHandler.RowSnapshot row,
                                            com.cleanroommc.modularui.screen.RichTooltip tooltip) {
        if (row == null) return;
        if (row.previewKind == EnderSelectorSyncHandler.PREVIEW_ITEM && !row.previewItem.isEmpty()) {
            tooltip.addLine(IKey.str(row.previewItem.getDisplayName() + " x" + row.previewItem.getCount()));
            tooltip.addLine(IKey.lang("cover.generic.ender.slots_used", row.occupiedSlots, VirtualChest.DEFAULT_SIZE));
        } else if (row.previewKind == EnderSelectorSyncHandler.PREVIEW_FLUID && row.previewFluid != null) {
            tooltip.addLine(IKey.str(row.previewFluid.getLocalizedName() + " (" + row.previewFluid.amount + " mB)"));
        } else {
            tooltip.addLine(IKey.lang("cover.generic.ender.channel_empty"));
        }
    }
}
