package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.capability.impl.CircuitRecipeInput;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.items.itemhandlers.FilteredExportItemHandler;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IColorChannelPart;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.GhostCircuitSlotWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.TaskScheduler;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;
import gregtech.common.covers.filter.ItemFilterContainer;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Grid;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

import static gregtech.api.util.GTUtility.collapseInventorySlotContents;
import static net.minecraft.util.text.TextFormatting.GREEN;

public class MetaTileEntityHugeItemBus extends MetaTileEntityMultiblockNotifiablePart
        implements IMultiblockAbilityPart<IItemHandlerModifiable>, IControllable,
                   ICircuitRecipeInput, IGhostSlotConfigurable, IColorChannelPart {

    @Nullable
    protected GhostCircuitItemStackHandler circuitInventory;
    private LargeSlotItemStackHandler largeSlotItemStackHandler;
    private IItemHandlerModifiable actualImportItems;

    private boolean workingEnabled;
    private boolean autoCollapse;

    private final int slotCount;

    @Nullable
    private ItemFilterContainer itemFilterContainer;
    private IItemHandlerModifiable filteredExportHandler;

    public MetaTileEntityHugeItemBus(ResourceLocation metaTileEntityId, int tier, boolean isExportHatch,
                                     int slotCount) {
        super(metaTileEntityId, tier, isExportHatch);
        this.slotCount = slotCount;
        this.workingEnabled = true;
        if (this.isExportHatch) {
            this.itemFilterContainer = new ItemFilterContainer(this::markDirty);
        }
        initializeInventory();
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityHugeItemBus(metaTileEntityId, getTier(), isExportHatch, slotCount);
    }

    @Override
    protected void initializeInventory() {
        this.largeSlotItemStackHandler = new LargeSlotItemStackHandler(this, getInventorySize(), null,
                this.isExportHatch, this::getSlotCapacity);

        if (this.hasGhostCircuitInventory()) {
            this.circuitInventory = new GhostCircuitItemStackHandler(this);
            this.actualImportItems = new ItemHandlerList(
                    Arrays.asList(largeSlotItemStackHandler, this.circuitInventory));
        } else {
            this.actualImportItems = null;
        }

        super.initializeInventory();
    }

    @Override
    public IItemHandlerModifiable getImportItems() {
        return this.actualImportItems == null ? super.getImportItems() : this.actualImportItems;
    }

    @Override
    public IItemHandlerModifiable getExportItems() {
        IItemHandlerModifiable raw = this.largeSlotItemStackHandler != null ?
                this.largeSlotItemStackHandler : super.getExportItems();
        if (isExportHatch && itemFilterContainer != null) {
            if (filteredExportHandler == null) {
                filteredExportHandler = new FilteredExportItemHandler(raw, itemFilterContainer);
            }
            return filteredExportHandler;
        }
        return raw;
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote && getOffsetTimer() % 5 == 0) {
            if (circuitInventory != null && circuitInventory.isReserved()) return;
            if (workingEnabled) {
                if (isExportHatch) {
                    pushItemsIntoNearbyHandlers(getFrontFacing());
                } else {
                    pullItemsFromNearbyHandlers(getFrontFacing());
                }
            }
            // Only attempt to auto collapse the inventory contents once the bus has been notified
            if (isAutoCollapse()) {
                // Exclude the ghost circuit inventory from the auto collapse, so it does not extract any ghost circuits
                // from the slot
                IItemHandlerModifiable inventory = largeSlotItemStackHandler;
                if (!isAttachedToMultiBlock() || (isExportHatch ? this.getNotifiedItemOutputList().contains(inventory) :
                        this.getNotifiedItemInputList().contains(inventory))) {
                    collapseInventorySlotContents(inventory);
                }
            }
        }
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean workingEnabled) {
        if (this.workingEnabled == workingEnabled) return;
        this.workingEnabled = workingEnabled;
        World world = getWorld();
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;
        markDirty();
        writeCustomData(GregtechDataCodes.WORKING_ENABLED, buf -> buf.writeBoolean(workingEnabled));
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability.equals(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)) {
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.largeSlotItemStackHandler);
        }
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return super.getCapability(capability, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            SimpleOverlayRenderer renderer = isExportHatch ? Textures.PIPE_OUT_OVERLAY : Textures.PIPE_IN_OVERLAY;
            renderer.renderSided(getFrontFacing(), renderState, translation, pipeline);
            Textures.PIPE_ITEM_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
            SimpleOverlayRenderer overlay = isExportHatch ? Textures.ITEM_HATCH_OUTPUT_OVERLAY :
                    Textures.ITEM_HATCH_INPUT_OVERLAY;
            overlay.renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    public int getInventorySize() {
        return slotCount;
    }

    protected int getRowSize() {
        return (int) Math.sqrt(slotCount);
    }

    protected int getSlotCapacity() {
        return HatchTierConfigMath.hugeSlotCapacity(getTier());
    }

    @Override
    protected IItemHandlerModifiable createExportItemHandler() {
        return isExportHatch ? largeSlotItemStackHandler : new GTItemStackHandler(this, 0);
    }

    @Override
    protected IItemHandlerModifiable createImportItemHandler() {
        return isExportHatch ? new GTItemStackHandler(this, 0) :
                new LargeSlotItemStackHandler(this, getInventorySize(), getController(), false,
                        this::getSlotCapacity);
    }

    @Override
    public MultiblockAbility<IItemHandlerModifiable> getAbility() {
        return isExportHatch ? MultiblockAbility.EXPORT_ITEMS : MultiblockAbility.IMPORT_ITEMS;
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeBoolean(workingEnabled);
        buf.writeBoolean(autoCollapse);
        boolean hasFilter = itemFilterContainer != null;
        buf.writeBoolean(hasFilter);
        if (hasFilter) {
            itemFilterContainer.writeInitialSyncData(buf);
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.workingEnabled = buf.readBoolean();
        this.autoCollapse = buf.readBoolean();
        if (buf.readerIndex() < buf.writerIndex()) {
            if (buf.readBoolean() && itemFilterContainer != null) {
                itemFilterContainer.readInitialSyncData(buf);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setTag("largeSlotItemStackHandler", this.largeSlotItemStackHandler.serializeNBT());
        data.setBoolean("workingEnabled", workingEnabled);
        data.setBoolean("autoCollapse", autoCollapse);
        if (this.circuitInventory != null && !this.isExportHatch) {
            this.circuitInventory.write(data);
        }
        if (itemFilterContainer != null) {
            data.setTag("OutputFilter", itemFilterContainer.serializeNBT());
        }
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.largeSlotItemStackHandler.deserializeNBT(data.getCompoundTag("largeSlotItemStackHandler"));
        if (data.hasKey("workingEnabled")) {
            this.workingEnabled = data.getBoolean("workingEnabled");
        }
        if (data.hasKey("autoCollapse")) {
            this.autoCollapse = data.getBoolean("autoCollapse");
        }
        if (this.circuitInventory != null && !this.isExportHatch) {
            this.circuitInventory.read(data);
        }
        if (data.hasKey("OutputFilter") && itemFilterContainer != null) {
            itemFilterContainer.deserializeNBT(data.getCompoundTag("OutputFilter"));
        }
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == GregtechDataCodes.TOGGLE_COLLAPSE_ITEMS) {
            this.autoCollapse = buf.readBoolean();
        } else if (dataId == GregtechDataCodes.WORKING_ENABLED) {
            this.workingEnabled = buf.readBoolean();
        }
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        if (this.hasGhostCircuitInventory() && this.actualImportItems != null) {
            abilityInstances.add(isExportHatch ? getExportItems() : this.actualImportItems);
        } else {
            abilityInstances.add(isExportHatch ? getExportItems() : this.importItems);
        }
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager, UISettings settings) {
        int rowSize = getRowSize();
        panelSyncManager.registerSlotGroup("item_inv", rowSize);

        int backgroundWidth = Math.max(
                9 * 18 + 14,            // Player Inv width
                rowSize * 18 + 14);      // Bus Inv width
        int gridTop = 18 + (isExportHatch ? 22 : 0);

        int backgroundHeight = gridTop + rowSize * 18 + 94;

        ModularPanel panel = GTGuis.createPanel(this, backgroundWidth, backgroundHeight)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(5, 5))
                .child(SlotGroupWidget.playerInventory(false).left(7).bottom(7))
                .child(createPlayerInventoryLogo(17));

        if (isExportHatch && itemFilterContainer != null) {
            Widget<?> filterRow = (Widget<?>) itemFilterContainer.initUI(guiData, panelSyncManager);
            filterRow.left(7).top(18).right(7).height(18);
            panel.child(filterRow);
        }

        panel.child(new Grid()
                        .top(gridTop).height(rowSize * 18)
                        .minElementMargin(0, 0)
                        .minColWidth(18).minRowHeight(18)
                        .alignX(0.5f)
                        .mapTo(rowSize, rowSize * rowSize, index -> new ItemSlot().slot(itemSlot(index))));

        return panel;
    }

    ModularSlot itemSlot(int index) {
        ModularSlot slot = new ModularSlot(largeSlotItemStackHandler, index) {
            @Override
            public int getSlotStackLimit() {
                return getSlotCapacity();
            }
        };
        return MetaTileEntityItemBus.trackedSlot(slot, largeSlotItemStackHandler, !isExportHatch, this::markDirty, null)
                .ignoreMaxStackSize(true).slotGroup("item_inv");
    }

    @Override
    protected void registerSidePanelButtons(@NotNull SidePanel sidePanel) {
        BooleanSyncValue workingValue = new BooleanSyncValue(this::isWorkingEnabled, this::setWorkingEnabled);
        String workKey = isExportHatch ?
                "gregtech.gui.item_auto_output.tooltip" :
                "gregtech.gui.item_auto_input.tooltip";
        sidePanel.add(new ToggleButton()
                .value(workingValue)
                .overlay(GTGuiTextures.BUTTON_ITEM_OUTPUT)
                .tooltipAutoUpdate(true)
                .tooltipBuilder(tooltip -> tooltip.addLine(workingValue.getBoolValue() ?
                        IKey.lang(workKey + ".enabled") :
                        IKey.lang(workKey + ".disabled"))));
        BooleanSyncValue collapseValue = new BooleanSyncValue(this::isAutoCollapse, this::setAutoCollapse);
        sidePanel.add(new ToggleButton()
                .value(collapseValue)
                .overlay(GTGuiTextures.BUTTON_AUTO_COLLAPSE)
                .tooltipAutoUpdate(true)
                .tooltipBuilder(tooltip -> tooltip.addLine(collapseValue.getBoolValue() ?
                        IKey.lang("gregtech.gui.item_auto_collapse.tooltip.enabled") :
                        IKey.lang("gregtech.gui.item_auto_collapse.tooltip.disabled"))));
        if (hasGhostCircuitInventory() && this.circuitInventory != null) {
            sidePanel.add(new GhostCircuitSlotWidget()
                    .slot(circuitInventory, 0)
                    .background(GTGuiTextures.SLOT, GTGuiTextures.INT_CIRCUIT_OVERLAY));
        }
        super.registerSidePanelButtons(sidePanel);
    }

    @Override
    public boolean hasGhostCircuitInventory() {
        return !this.isExportHatch;
    }

    @Override
    public boolean onScrewdriverClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                      CuboidRayTraceResult hitResult) {
        setAutoCollapse(!this.autoCollapse);

        if (!getWorld().isRemote) {
            if (this.autoCollapse) {
                playerIn.sendStatusMessage(new TextComponentTranslation("gregtech.bus.collapse_true"), true);
            } else {
                playerIn.sendStatusMessage(new TextComponentTranslation("gregtech.bus.collapse_false"), true);
            }
        }
        return true;
    }

    public boolean isAutoCollapse() {
        return autoCollapse;
    }

    public void setAutoCollapse(boolean inverted) {
        autoCollapse = inverted;
        if (!getWorld().isRemote) {
            if (autoCollapse) {
                if (isExportHatch) {
                    addNotifiedOutput(this.getExportItems());
                } else {
                    addNotifiedInput(this.getImportItems());
                }
            }
            writeCustomData(GregtechDataCodes.TOGGLE_COLLAPSE_ITEMS,
                    packetBuffer -> packetBuffer.writeBoolean(autoCollapse));
            notifyBlockUpdate();
            markDirty();
        }
    }

    @Override
    public void setGhostCustomStack(@NotNull ItemStack stack) {
        if (this.circuitInventory == null) {
            return;
        }
        this.circuitInventory.setCustomStack(stack);
        if (!getWorld().isRemote) {
            markDirty();
        }
    }

    @Override
    public @Nullable CircuitRecipeInput getCircuitInput() {
        if (getAbility() != MultiblockAbility.IMPORT_ITEMS || !hasGhostCircuitInventory() || circuitInventory == null) {
            return null;
        }
        return new CircuitRecipeInput(this, circuitInventory, largeSlotItemStackHandler, importFluids);
    }

    @Override
    public int getGhostCircuitConfig() {
        if (this.circuitInventory == null) {
            return 0;
        }
        return this.circuitInventory.getCircuitValue();
    }

    @Override
    public void setGhostCircuitConfig(int config) {
        if (this.circuitInventory == null || this.circuitInventory.getCircuitValue() == config) {
            return;
        }
        this.circuitInventory.setCircuitValue(config);
        if (!getWorld().isRemote) {
            markDirty();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        if (this.isExportHatch)
            tooltip.add(I18n.format("gregtech.machine.item_bus.export.tooltip"));
        else
            tooltip.add(I18n.format("gregtech.machine.item_bus.import.tooltip"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.item_storage_capacity", getInventorySize()));
        tooltip.add(I18n.format("gregtech.universal.enabled"));
        tooltip.add(GREEN + I18n.format("gregtech.machine.huge_item_bus.tooltip"));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.access_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.auto_collapse"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        GTTransferUtils.dropInventoryItems(getWorld(), getPos(), largeSlotItemStackHandler);
    }

    @Override
    public boolean showColorChannelPatch() {
        return !isExportHatch;
    }
}
