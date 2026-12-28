package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.DualHandler;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.capability.impl.CircuitRecipeInput;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.GhostCircuitSlotWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TaskScheduler;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.mui.widget.GTFluidSlot;

import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Grid;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public class MetaTileEntityComplexDualHatch extends MetaTileEntityMultiblockPart
        implements IMultiblockAbilityPart<DualHandler>, IControllable, ICircuitRecipeInput, IGhostSlotConfigurable {

    //item
    @Nullable
    protected GhostCircuitItemStackHandler circuitInventory;
    @Nullable
    protected IItemHandlerModifiable commonItems;
    @Nullable
    protected FluidTankList commonFluids;
    @Nullable
    private IItemHandlerModifiable actualImportItems;
    private boolean workingEnabled;
    private boolean autoCollapse;

    public MetaTileEntityComplexDualHatch(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId, tier);
        this.workingEnabled = true;
        initializeInventory();
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityComplexDualHatch(metaTileEntityId, getTier());
    }

    @Override
    protected void initializeInventory() {
        this.importItems = createImportItemHandler();
        this.exportItems = createExportItemHandler();

        this.circuitInventory = new GhostCircuitItemStackHandler(this);

        this.commonItems = createCommonItemHandler();
        this.importItems = commonItems;
        this.exportItems = commonItems;
        this.itemInventory = new ItemHandlerProxy(importItems, exportItems);

        this.commonFluids = new FluidTankList(false, createTanks());
        this.importFluids = commonFluids;
        this.exportFluids = commonFluids;
        this.fluidInventory = new FluidHandlerProxy(importFluids, exportFluids);

        this.actualImportItems = new ItemHandlerList(Arrays.asList(this.commonItems, this.circuitInventory));
    }

    protected IFluidTank[] createTanks() {
        int size = getTankSize();
        IFluidTank[] tanks = new IFluidTank[size];
        for (int index = 0; index < tanks.length; index++) {
            tanks[index] = new DirtyTrackingFluidTank(getTankCapacity(), this, null, false);
        }
        return tanks;
    }

    protected int getTankSize() {
        return HatchTierConfigMath.squareGridSide(getTier(), GTValues.UHV);
    }

    protected int getItemSize() {
        return HatchTierConfigMath.squareInventorySlots(getTier(), GTValues.UHV);
    }

    protected int getTankCapacity() {
        return HatchTierConfigMath.fluidHatchCapacity(8_000, getTier());
    }

    protected IItemHandlerModifiable createCommonItemHandler() {
        return new NotifiableItemStackHandler(this, getItemSize(), null, false);
    }

    @Override
    public IItemHandlerModifiable getImportItems() {
        return this.actualImportItems == null ? super.getImportItems() : this.actualImportItems;
    }

    @Override
    public IItemHandlerModifiable getExportItems() {
        return commonItems;
    }

    @Override
    public FluidTankList getImportFluids() {
        return commonFluids;
    }

    @Override
    public FluidTankList getExportFluids() {
        return commonFluids;
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote && getOffsetTimer() % 5 == 0) {
            if (circuitInventory != null && circuitInventory.isReserved()) return;
            if (workingEnabled) {
                long timer = getOffsetTimer() / 5;
                if (timer % 2 == 0) {
                    // 偶数时刻执行push操作
                    pushItemsIntoNearbyHandlers(getFrontFacing());
                    pushFluidsIntoNearbyHandlers(getFrontFacing());
                } else {
                    // 奇数时刻执行pull操作
                    pullItemsFromNearbyHandlers(getFrontFacing());
                    pullFluidsFromNearbyHandlers(getFrontFacing());
                }
            }
            // Only attempt to auto collapse the inventory contents once the bus has been notified
            if (isAutoCollapse()) {
                // Exclude the ghost circuit inventory from the auto collapse, so it does not extract any ghost circuits
                // from the slot
                IItemHandlerModifiable inventory = commonItems;
                if (!isAttachedToMultiBlock() || (this.getNotifiedItemInputList().contains(inventory))) {
                    GTUtility.collapseInventorySlotContents(inventory);
                }
            }
        }
    }

    @Override
    public boolean hasGhostCircuitInventory() {
        return true;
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
        if (!hasGhostCircuitInventory() || circuitInventory == null) return null;
        return new CircuitRecipeInput(this, circuitInventory, commonItems, commonFluids);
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
    public @NotNull List<MultiblockAbility<?>> getAbilities() {
        return Arrays.asList(
                MultiblockAbility.IMPORT_FLUIDS,
                MultiblockAbility.IMPORT_ITEMS,
                MultiblockAbility.EXPORT_FLUIDS,
                MultiblockAbility.EXPORT_ITEMS
        );
    }

    @Override
    public void addToMultiBlock(MultiblockControllerBase controller) {
        super.addToMultiBlock(controller);
        forEachInputNotifier(handler -> handler.addNotifiableMetaTileEntity(controller));
    }

    @Override
    public void removeFromMultiBlock(MultiblockControllerBase controller) {
        forEachInputNotifier(handler -> handler.removeNotifiableMetaTileEntity(controller));
        super.removeFromMultiBlock(controller);
    }

    private void forEachInputNotifier(Consumer<INotifiableHandler> action) {
        action.accept(circuitInventory);
        if (commonItems instanceof INotifiableHandler items) action.accept(items);
        for (var tank : commonFluids) {
            if (tank.getDelegate() instanceof INotifiableHandler handler) action.accept(handler);
        }
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        if (abilityInstances.isKey(MultiblockAbility.EXPORT_ITEMS)) {
            abilityInstances.add(this.commonItems);
        }
        if (abilityInstances.isKey(MultiblockAbility.IMPORT_ITEMS)) {
            abilityInstances.add(this.actualImportItems);
        }
        if (abilityInstances.isKey(MultiblockAbility.EXPORT_FLUIDS) ||
                abilityInstances.isKey(MultiblockAbility.IMPORT_FLUIDS)) {
            abilityInstances.add(this.commonFluids);
        }
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        int rowSize = getTankSize();
        guiSyncManager.registerSlotGroup("item_inv", rowSize);

        int backgroundWidth = Math.max(
                9 * 18 + 14,            // Player Inv width
                rowSize * 18 + 14); // Bus Inv width
        int backgroundHeight = 18 + 18 * rowSize + 94;

        List<List<IWidget>> widgets = new ArrayList<>();
        for (int i = 0; i < rowSize; i++) {
            widgets.add(new ArrayList<>());
            for (int j = 0; j < rowSize; j++) {
                int index = i * rowSize + j;
                widgets.get(i).add(new ItemSlot().slot(itemSlot(index)));
            }
            widgets.get(i).add(new GTFluidSlot()
                    .syncHandler(GTFluidSlot.sync(commonFluids.getTankAt(i))
                            .accessibility(true, true))
            );
        }

        return GTGuis.createPanel(this, backgroundWidth, backgroundHeight)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(5, 5))
                .child(SlotGroupWidget.playerInventory(false).left(7).bottom(7))
                .child(createPlayerInventoryLogo(17))
                .child(new Grid()
                        .top(18).height(rowSize * 18)
                        .minElementMargin(0, 0)
                        .minColWidth(18).minRowHeight(18)
                        .leftRel(0.5f)
                        .matrix(widgets));
    }

    ModularSlot itemSlot(int index) {
        return MetaTileEntityItemBus.trackedSlot(commonItems, index, true, this::markDirty).slotGroup("item_inv");
    }

    @Override
    protected void registerSidePanelButtons(@NotNull SidePanel sidePanel) {
        BooleanSyncValue workingValue = new BooleanSyncValue(this::isWorkingEnabled, this::setWorkingEnabled);
        sidePanel.add(new ToggleButton()
                .value(workingValue)
                .overlay(GTGuiTextures.BUTTON_DUAL_OUTPUT)
                .tooltipBuilder(t -> t.setAutoUpdate(true)
                        .addLine(workingValue.getBoolValue() ?
                                IKey.lang("gregtech.gui.complex_dual_auto_io.tooltip.enabled") :
                                IKey.lang("gregtech.gui.complex_dual_auto_io.tooltip.disabled"))));
        BooleanSyncValue collapseValue = new BooleanSyncValue(() -> autoCollapse, val -> autoCollapse = val);
        sidePanel.add(new ToggleButton()
                .value(collapseValue)
                .overlay(GTGuiTextures.BUTTON_DUAL_COLLAPSE)
                .tooltipBuilder(t -> t.setAutoUpdate(true)
                        .addLine(collapseValue.getBoolValue() ?
                                IKey.lang("gregtech.gui.dual_auto_collapse.tooltip.enabled") :
                                IKey.lang("gregtech.gui.dual_auto_collapse.tooltip.disabled"))));
        if (hasGhostCircuitInventory() && circuitInventory != null) {
            sidePanel.add(new GhostCircuitSlotWidget()
                    .slot(circuitInventory, 0)
                    .background(GTGuiTextures.SLOT, GTGuiTextures.INT_CIRCUIT_OVERLAY));
        }
        super.registerSidePanelButtons(sidePanel);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            SimpleOverlayRenderer overlay = Textures.COMPLEX_DUAL_HATCH;
            overlay.renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeBoolean(workingEnabled);
        buf.writeBoolean(autoCollapse);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.workingEnabled = buf.readBoolean();
        this.autoCollapse = buf.readBoolean();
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
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return super.getCapability(capability, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setBoolean("workingEnabled", workingEnabled);
        data.setBoolean("autoCollapse", autoCollapse);
        if (this.circuitInventory != null) {
            this.circuitInventory.write(data);
        }

        GTUtility.writeItems(commonItems, "commonItems", data);
        data.setTag("commonFluids", commonFluids.serializeNBT());

        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (data.hasKey("workingEnabled")) {
            this.workingEnabled = data.getBoolean("workingEnabled");
        }
        if (data.hasKey("autoCollapse")) {
            this.autoCollapse = data.getBoolean("autoCollapse");
        }
        GTUtility.readItems(commonItems, "commonItems", data);
        commonFluids.deserializeNBT(data.getCompoundTag("commonFluids"));
        if (this.circuitInventory != null) {
            this.circuitInventory.read(data);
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
                addNotifiedInput(commonItems);
                addNotifiedOutput(commonItems);
            }
            writeCustomData(GregtechDataCodes.TOGGLE_COLLAPSE_ITEMS,
                    packetBuffer -> packetBuffer.writeBoolean(autoCollapse));
            notifyBlockUpdate();
            markDirty();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        tooltip.add(I18n.format("gregtech.machine.complex_dual_hatch.tooltip.1"));
        tooltip.add(I18n.format("gregtech.machine.complex_dual_hatch.tooltip.2"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.item_storage_capacity", getItemSize()));
        tooltip.add(I18n.format("gregtech.universal.tooltip.fluid_storage_capacity_mult", getTankSize(),
                getTankCapacity()));
        tooltip.add(I18n.format("gregtech.universal.enabled"));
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
    public void getSubItems(CreativeTabs creativeTab, NonNullList<ItemStack> subItems) {
        // override here is gross, but keeps things in order despite
        // IDs being out of order, due to UEV+ being added later
        if (this == MetaTileEntities.COMPLEX_DUAL_HATCH[0]) {
            for (var hatch : MetaTileEntities.COMPLEX_DUAL_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
        } else if (this.getClass() != MetaTileEntityComplexDualHatch.class) {
            // let subclasses fall through this override
            super.getSubItems(creativeTab, subItems);
        }
    }
}
