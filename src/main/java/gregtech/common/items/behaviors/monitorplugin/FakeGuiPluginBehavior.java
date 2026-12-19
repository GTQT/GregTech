package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.IUIHolder;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.impl.FakeModularGui;
import gregtech.api.gui.impl.FakeModularGuiContainer;
import gregtech.api.gui.widgets.ClickButtonWidget;
import gregtech.api.gui.widgets.ImageWidget;
import gregtech.api.gui.widgets.LabelWidget;
import gregtech.api.gui.widgets.SimpleTextWidget;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.items.behavior.ProxyHolderPluginBehavior;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.StructureLifecycleState;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.GTLog;
import gregtech.api.util.GregFakePlayer;
import gregtech.common.gui.impl.FakeModularUIPluginContainer;
import gregtech.common.gui.widget.monitor.WidgetPluginConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import org.jetbrains.annotations.Nullable;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class FakeGuiPluginBehavior extends ProxyHolderPluginBehavior {

    private int partIndex;

    // run-time
    @SideOnly(Side.CLIENT)
    private FakeModularGui fakeModularGui;
    private BlockPos partPos;
    private BlockPos syncedPartPos;
    private FakeModularUIPluginContainer fakeModularUIContainer;
    private GregFakePlayer fakePlayer;
    private int nextSyncId;
    private @Nullable PendingInitialGuiSync pendingInitialGuiSync;
    private static final Method methodCreateUI = ObfuscationReflectionHelper.findMethod(MetaTileEntity.class,
            "createUI", ModularUI.class, EntityPlayer.class);
    static {
        methodCreateUI.setAccessible(true);
    }

    public void setConfig(int partIndex) {
        if (this.partIndex == partIndex || partIndex < 0) return;
        this.partIndex = partIndex;
        this.partPos = null;
        syncPartSelection();
        if (this.screen != null && this.screen.getWorld() != null && !this.screen.getWorld().isRemote) {
            this.fakeModularUIContainer = null;
            createFakeGui();
        }
        markAsDirty();
    }

    int allocateNextSyncId() {
        return ++this.nextSyncId;
    }

    public MetaTileEntity getRealMTE() {
        if (this.holder == null) {
            return null;
        }
        MetaTileEntity target = this.holder.getMetaTileEntity();
        if (target instanceof MultiblockControllerBase multi && partIndex > 0) {
            if (partPos != null) {
                TileEntity entity = this.screen.getWorld().getTileEntity(partPos);
                if (entity instanceof IGregTechTileEntity) {
                    return ((IGregTechTileEntity) entity).getMetaTileEntity();
                } else {
                    partPos = null;
                    return null;
                }
            }
            StructureRuntime runtime = multi.getStructureRuntime();
            if (runtime == null) {
                return null;
            }
            StructureLifecycleState lifecycleState = runtime.getLifecycleState();
            if (!lifecycleState.isFormed()) {
                return null;
            }
            List<IMultiblockPart> parts = new ArrayList<>(lifecycleState.getParts());
            parts.sort((a, b) -> {
                if (a instanceof MetaTileEntity && b instanceof MetaTileEntity) {
                    BlockPos posA = ((MetaTileEntity) a).getPos();
                    BlockPos posB = ((MetaTileEntity) b).getPos();
                    int cmp = Integer.compare(posA.hashCode(), posB.hashCode());
                    return cmp != 0 ? cmp : Long.compare(posA.toLong(), posB.toLong());
                }
                return Boolean.compare(!(a instanceof MetaTileEntity), !(b instanceof MetaTileEntity));
            });
            if (parts.size() > partIndex - 1 && parts.get(partIndex - 1) instanceof MetaTileEntity) {
                target = (MetaTileEntity) parts.get(partIndex - 1);
                partPos = target.getPos();
            } else {
                return null;
            }
        }
        return target;
    }

    private void syncPartSelection() {
        if (this.screen == null || this.screen.getWorld() == null || this.screen.getWorld().isRemote) {
            return;
        }
        if (this.partIndex > 0) {
            MetaTileEntity target = getRealMTE();
            this.partPos = target == null ? null : target.getPos();
        }
        this.syncedPartPos = this.partPos;
        writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, this::writePartSelection);
    }

    private void writePartSelection(PacketBuffer buf) {
        buf.writeVarInt(this.partIndex);
        buf.writeBoolean(this.partPos != null);
        if (this.partPos != null) {
            buf.writeBlockPos(this.partPos);
        }
    }

    private void readPartSelection(PacketBuffer buf) {
        this.partIndex = Math.max(0, buf.readVarInt());
        this.partPos = buf.readBoolean() ? buf.readBlockPos() : null;
        this.syncedPartPos = this.partPos;
    }

    private @Nullable ModularUI buildFilteredFakeUI(MetaTileEntity mte, GregFakePlayer player)
            throws IllegalAccessException, InvocationTargetException {
        ModularUI ui = (ModularUI) methodCreateUI.invoke(mte, player);
        if (ui == null) {
            return null;
        }
        List<Widget> widgets = new ArrayList<>();
        boolean hasPlayerInventory = false;
        for (Widget widget : ui.guiWidgets.values()) {
            if (widget instanceof SlotWidget) {
                IInventory handler = ((SlotWidget) widget).getHandle().inventory;
                if (handler instanceof PlayerMainInvWrapper || handler instanceof InventoryPlayer) {
                    hasPlayerInventory = true;
                    continue;
                }
            }
            widgets.add(widget);
        }
        ModularUI.Builder builder = new ModularUI.Builder(ui.backgroundPath, ui.getWidth(),
                ui.getHeight() - (hasPlayerInventory ? 80 : 0));
        for (Widget widget : widgets) {
            builder.widget(widget);
        }
        return builder.build(ui.holder, ui.entityPlayer);
    }

    private void clearFakeGuiState() {
        fakeModularUIContainer = null;
        if (this.screen != null && this.screen.getWorld() != null && this.screen.getWorld().isRemote) {
            clearClientGui();
        }
    }

    public void createFakeGui() {
        if (this.holder == null || this.screen == null || !this.screen.isValid()) return;
        try {
            fakePlayer = new GregFakePlayer(this.screen.getWorld());
            MetaTileEntity mte = getRealMTE();
            if (mte == null || (this.partIndex > 0 && this.holder.getMetaTileEntity() == mte)) {
                clearFakeGuiState();
                return;
            }
            ModularUI ui = buildFilteredFakeUI(mte, fakePlayer);
            if (ui == null) {
                clearFakeGuiState();
                return;
            }
            fakeModularUIContainer = new FakeModularUIPluginContainer(ui, this);
            if (this.screen.getWorld().isRemote) {
                createClientGui(ui, fakeModularUIContainer);
                applyPendingInitialGuiSync();
            } else {
                fakeModularUIContainer.syncId = allocateNextSyncId();
            }
        } catch (IllegalAccessException | InvocationTargetException e) {
            GTLog.logger.error(e);
        }
    }

    @SideOnly(Side.CLIENT)
    private void clearClientGui() {
        fakeModularGui = null;
    }

    @SideOnly(Side.CLIENT)
    private void createClientGui(ModularUI ui, FakeModularUIPluginContainer container) {
        fakeModularGui = new FakeModularGui(ui, container);
    }

    @SideOnly(Side.CLIENT)
    private void updateClientGui() {
        if (fakeModularGui != null) {
            fakeModularGui.updateScreen();
        }
    }

    @SideOnly(Side.CLIENT)
    private void handleClientWidgetUpdate(int windowID, int widgetID, PacketBuffer buf) {
        if (fakeModularGui != null) {
            fakeModularGui.handleWidgetUpdate(windowID, widgetID, buf);
        }
    }

    @SideOnly(Side.CLIENT)
    private void handleClientPluginClick(int entityId, int mouseX, int mouseY, int button, int syncID) {
        if (Minecraft.getMinecraft().player == null || Minecraft.getMinecraft().player.getEntityId() != entityId) {
            return;
        }
        if (fakeModularGui != null && fakeModularUIContainer != null) {
            fakeModularUIContainer.syncId = syncID;
            fakeModularGui.mouseClicked(mouseX, mouseY, button);
        }
    }

    static boolean canExecuteFakeGuiAction(boolean hasWorld, boolean spectator, boolean screenModifiable,
                                           boolean hasTarget, boolean targetModifiable) {
        return hasWorld && !spectator && screenModifiable && hasTarget && targetModifiable;
    }

    @Override
    public void readPluginAction(EntityPlayerMP player, int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.ACTION_PLUGIN_CONFIG) {
            createFakeGui();
        }
        if (id == GregtechDataCodes.ACTION_FAKE_GUI) {
            World world = this.screen == null ? null : this.screen.getWorld();
            MetaTileEntity mte = getRealMTE();
            boolean allowed = world != null && player != null && mte != null &&
                    canExecuteFakeGuiAction(true, player.isSpectator(),
                            world.isBlockModifiable(player, this.screen.getPos()),
                            true, world.isBlockModifiable(player, mte.getPos()));
            if (!allowed) {
                GTLog.logger.error("Rejected protected fake GUI action from {} at screen {} target {}",
                        player == null ? "<null>" : player.getName(),
                        this.screen == null ? null : this.screen.getPos(),
                        mte == null ? null : mte.getPos());
                return;
            }
            if (this.fakeModularUIContainer != null) {
                fakeModularUIContainer.handleClientAction(buf);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setInteger("part", partIndex);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        partIndex = data.hasKey("part") ? Math.max(0, data.getInteger("part")) : 0;
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        if (this.partIndex > 0) {
            MetaTileEntity target = getRealMTE();
            this.partPos = target == null ? null : target.getPos();
        }
        writePartSelection(buf);
        this.syncedPartPos = this.partPos;
        writeInitialGuiSnapshot(buf);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        readPartSelection(buf);
        this.pendingInitialGuiSync = readInitialGuiSnapshot(buf);
        createFakeGui();
    }

    private void writeInitialGuiSnapshot(PacketBuffer buf) {
        if (this.screen != null && this.screen.getWorld() != null && !this.screen.getWorld().isRemote &&
                this.fakeModularUIContainer == null && this.holder != null && this.screen.isValid()) {
            createFakeGui();
        }
        if (this.fakeModularUIContainer == null) {
            buf.writeBoolean(false);
            return;
        }
        List<SlotSnapshot> slots = new ArrayList<>(this.fakeModularUIContainer.inventorySlots.size());
        for (int i = 0; i < this.fakeModularUIContainer.inventorySlots.size(); i++) {
            slots.add(new SlotSnapshot(i, this.fakeModularUIContainer.inventorySlots.get(i).getStack()));
        }
        writeInitialGuiSnapshotData(buf, slots, captureInitialWidgetUpdates());
    }

    private List<WidgetSyncSnapshot> captureInitialWidgetUpdates() {
        if (this.holder == null || this.screen == null || this.screen.getWorld() == null) {
            return Collections.emptyList();
        }
        MetaTileEntity mte = getRealMTE();
        if (mte == null || (this.partIndex > 0 && this.holder.getMetaTileEntity() == mte)) {
            return Collections.emptyList();
        }
        try {
            ModularUI snapshotUi = buildFilteredFakeUI(mte, new GregFakePlayer(this.screen.getWorld()));
            if (snapshotUi == null) {
                return Collections.emptyList();
            }
            List<WidgetSyncSnapshot> updates = new ArrayList<>();
            SnapshotWidgetAccess capture = new SnapshotWidgetAccess(snapshotUi, updates);
            capture.detectAndSendChanges();
            return updates;
        } catch (IllegalAccessException | InvocationTargetException e) {
            GTLog.logger.error(e);
            return Collections.emptyList();
        }
    }

    static void writeInitialGuiSnapshotData(PacketBuffer buf, List<SlotSnapshot> slots,
                                            List<WidgetSyncSnapshot> widgetUpdates) {
        buf.writeBoolean(true);
        buf.writeVarInt(slots.size());
        for (SlotSnapshot slot : slots) {
            buf.writeVarInt(slot.slotIndex);
            buf.writeItemStack(slot.stack);
        }
        buf.writeVarInt(widgetUpdates.size());
        for (WidgetSyncSnapshot update : widgetUpdates) {
            buf.writeVarInt(update.widgetId);
            buf.writeVarInt(update.updateId);
            buf.writeVarInt(update.payload.length);
            buf.writeBytes(update.payload);
        }
    }

    static @Nullable PendingInitialGuiSync readInitialGuiSnapshot(PacketBuffer buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        int slotCount = buf.readVarInt();
        if (slotCount < 0 || slotCount > buf.readableBytes()) {
            throw new DecoderException("Invalid initial FakeGui slot count: " + slotCount);
        }
        List<SlotSnapshot> slots = new ArrayList<>(slotCount);
        try {
            for (int i = 0; i < slotCount; i++) {
                int slotIndex = buf.readVarInt();
                ItemStack stack = buf.readItemStack();
                slots.add(new SlotSnapshot(slotIndex, stack));
            }
        } catch (IOException e) {
            GTLog.logger.error("Could not read initial FakeGui slot sync data", e);
            return null;
        }
        int widgetCount = buf.readVarInt();
        if (widgetCount < 0 || widgetCount > buf.readableBytes()) {
            throw new DecoderException("Invalid initial FakeGui widget update count: " + widgetCount);
        }
        List<WidgetSyncSnapshot> widgets = new ArrayList<>(widgetCount);
        for (int i = 0; i < widgetCount; i++) {
            int widgetId = buf.readVarInt();
            int updateId = buf.readVarInt();
            int len = buf.readVarInt();
            if (len < 0 || len > buf.readableBytes()) {
                throw new DecoderException("Invalid initial FakeGui widget payload length: " + len);
            }
            byte[] payload = new byte[len];
            buf.readBytes(payload);
            widgets.add(new WidgetSyncSnapshot(widgetId, updateId, payload));
        }
        return new PendingInitialGuiSync(slots, widgets);
    }

    @SideOnly(Side.CLIENT)
    private void applyPendingInitialGuiSync() {
        PendingInitialGuiSync sync = this.pendingInitialGuiSync;
        if (sync == null || this.fakeModularUIContainer == null) {
            return;
        }
        this.pendingInitialGuiSync = null;
        for (SlotSnapshot slot : sync.slots) {
            if (slot.slotIndex >= 0 && slot.slotIndex < this.fakeModularUIContainer.inventorySlots.size()) {
                this.fakeModularUIContainer.inventorySlots.get(slot.slotIndex).putStack(slot.stack);
            }
        }
        for (WidgetSyncSnapshot update : sync.widgetUpdates) {
            PacketBuffer widgetBuf = new PacketBuffer(Unpooled.buffer());
            try {
                widgetBuf.writeVarInt(update.updateId);
                widgetBuf.writeBytes(update.payload);
                handleClientWidgetUpdate(0, update.widgetId, widgetBuf);
            } finally {
                widgetBuf.release();
            }
        }
    }

    static final class SlotSnapshot {

        final int slotIndex;
        final ItemStack stack;

        SlotSnapshot(int slotIndex, ItemStack stack) {
            this.slotIndex = slotIndex;
            this.stack = stack;
        }
    }

    static final class WidgetSyncSnapshot {

        final int widgetId;
        final int updateId;
        final byte[] payload;

        WidgetSyncSnapshot(int widgetId, int updateId, byte[] payload) {
            this.widgetId = widgetId;
            this.updateId = updateId;
            this.payload = payload;
        }
    }

    static final class PendingInitialGuiSync {

        final List<SlotSnapshot> slots;
        final List<WidgetSyncSnapshot> widgetUpdates;

        PendingInitialGuiSync(List<SlotSnapshot> slots, List<WidgetSyncSnapshot> widgetUpdates) {
            this.slots = slots;
            this.widgetUpdates = widgetUpdates;
        }
    }

    private static final class SnapshotWidgetAccess extends FakeModularGuiContainer {

        private final List<WidgetSyncSnapshot> updates;

        private SnapshotWidgetAccess(ModularUI modularUI, List<WidgetSyncSnapshot> updates) {
            super(modularUI);
            this.updates = updates;
        }

        @Override
        public boolean detectSyncedPacket(PacketBuffer buffer) {
            return false;
        }

        @Override
        public void detectAndSendChanges() {
            modularUI.guiWidgets.values().forEach(Widget::detectAndSendChanges);
        }

        @Override
        public void writeClientAction(Widget widget, int updateId, Consumer<PacketBuffer> payloadWriter) {}

        @Override
        public void writeUpdateInfo(Widget widget, int updateId, Consumer<PacketBuffer> payloadWriter) {
            Integer widgetId = modularUI.guiWidgets.inverse().get(widget);
            if (widgetId == null) {
                return;
            }
            PacketBuffer payloadBuf = new PacketBuffer(Unpooled.buffer());
            try {
                payloadWriter.accept(payloadBuf);
                byte[] payload = new byte[payloadBuf.readableBytes()];
                payloadBuf.readBytes(payload);
                updates.add(new WidgetSyncSnapshot(widgetId, updateId, payload));
            } finally {
                payloadBuf.release();
            }
        }
    }

    @Override
    public void onHolderChanged(IGregTechTileEntity lastHolder) {
        if (holder == null) {
            if (this.screen != null && this.screen.getWorld() != null && this.screen.getWorld().isRemote) {
                clearClientGui();
            }
            fakeModularUIContainer = null;
            fakePlayer = null;
        } else if (this.screen != null && this.screen.getWorld() != null) {
            createFakeGui();
        }
    }

    @Override
    public void update() {
        super.update();
        if (this.screen.getWorld().isRemote) {
            if (partIndex > 0 && fakeModularUIContainer == null && this.screen.getOffsetTimer() % 20 == 0) {
                createFakeGui();
            }
            updateClientGui();
        } else {
            if (partIndex > 0 && this.screen.getOffsetTimer() % 20 == 0) {
                MetaTileEntity target = getRealMTE();
                BlockPos targetPos = target == null ? null : target.getPos();
                if (!Objects.equals(this.syncedPartPos, targetPos)) {
                    this.partPos = targetPos;
                    syncPartSelection();
                    createFakeGui();
                }
                if (fakeModularUIContainer != null && target == null) {
                    fakeModularUIContainer = null;
                }
            }
            if (fakeModularUIContainer == null && this.holder != null && this.screen.getOffsetTimer() % 20 == 0) {
                createFakeGui();
            }
            if (fakeModularUIContainer != null)
                fakeModularUIContainer.detectAndSendChanges();
        }
    }

    @Override
    public MonitorPluginBaseBehavior createPlugin() {
        return new FakeGuiPluginBehavior();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {
        if (fakeModularGui != null) {
            double[] result = this.screen.checkLookingAt(rayTraceResult);
            GlStateManager.translate(0, 0, 0.01);
            if (result == null)
                fakeModularGui.drawScreen(0, 0, partialTicks);
            else
                fakeModularGui.drawScreen(result[0], result[1], partialTicks);
        }
    }

    @Override
    public boolean onClickLogic(EntityPlayer playerIn, EnumHand hand, EnumFacing facing, boolean isRight, double x,
                                double y) {
        if (this.screen.getWorld().isRemote) return true;
        if (fakeModularUIContainer == null && holder != null) {
            createFakeGui();
        }
        if (fakeModularUIContainer != null && fakeModularUIContainer.modularUI != null &&
                !ToolHelper.isTool(playerIn.getHeldItemMainhand(), ToolClasses.SCREWDRIVER)) {
            int width = fakeModularUIContainer.modularUI.getWidth();
            int height = fakeModularUIContainer.modularUI.getHeight();
            int mouseX = MonitorPluginMath.computeFakeGuiMouse(x, width, height);
            int mouseY = MonitorPluginMath.computeFakeGuiMouse(y, height, width);
            MetaTileEntity mte = getRealMTE();
            if (mte != null && 0 <= mouseX && mouseX <= width && 0 <= mouseY && mouseY <= height) {
                if (playerIn.isSneaking()) {
                    writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CLICK, buf -> {
                        buf.writeVarInt(playerIn.getEntityId());
                        buf.writeVarInt(mouseX);
                        buf.writeVarInt(mouseY);
                        buf.writeVarInt(isRight ? 1 : 0);
                        buf.writeVarInt(fakeModularUIContainer.syncId);
                    });
                } else {
                    return isRight && mte.onRightClick(playerIn, hand, facing, null);
                }
            }
        }
        return false;
    }

    @Override
    public void readPluginData(int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) {
            this.pendingInitialGuiSync = null;
            readPartSelection(buf);
            createFakeGui();
        } else if (id == GregtechDataCodes.UPDATE_FAKE_GUI) {
            int windowID = buf.readVarInt();
            int widgetID = buf.readVarInt();
            handleClientWidgetUpdate(windowID, widgetID, buf);
        } else if (id == GregtechDataCodes.UPDATE_FAKE_GUI_DETECT) {
            if (fakeModularUIContainer != null)
                fakeModularUIContainer.handleSlotUpdate(buf);
        } else if (id == GregtechDataCodes.UPDATE_PLUGIN_CLICK) {
            int entityId = buf.readVarInt();
            int mouseX = buf.readVarInt();
            int mouseY = buf.readVarInt();
            int button = buf.readVarInt();
            int syncID = buf.readVarInt();
            handleClientPluginClick(entityId, mouseX, mouseY, button, syncID);
        }
    }

    @Override
    public WidgetPluginConfig customUI(WidgetPluginConfig widgetGroup, IUIHolder holder, EntityPlayer entityPlayer) {
        return widgetGroup.setSize(170, 50)
                .widget(new LabelWidget(20, 20, "Part:", 0xFFFFFFFF))
                .widget(new ClickButtonWidget(55, 15, 20, 20, "-1", (data) -> setConfig(this.partIndex - 1)))
                .widget(new ClickButtonWidget(135, 15, 20, 20, "+1", (data) -> setConfig(this.partIndex + 1)))
                .widget(new ImageWidget(75, 15, 60, 20, GuiTextures.DISPLAY))
                .widget(new SimpleTextWidget(105, 25, "", 16777215, () -> Integer.toString(this.partIndex)));
    }
}
