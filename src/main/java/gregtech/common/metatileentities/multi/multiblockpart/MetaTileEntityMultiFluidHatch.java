package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.items.itemhandlers.FilteredFluidTank;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IColorChannelPart;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.mui.GTGuis;
import gregtech.api.util.TaskScheduler;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.mui.widget.GTFluidSlot;

import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.layout.Grid;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class MetaTileEntityMultiFluidHatch extends MetaTileEntityMultiblockNotifiablePart
        implements IMultiblockAbilityPart<IFluidTank>, IControllable, IColorChannelPart {

    private static final int BASE_TANK_SIZE = 8000;

    private final int numSlots;
    private final int tankSize;

    // only holding this for convenience
    private final FluidTankList fluidTankList;
    private boolean workingEnabled;

    @Nullable
    private FluidFilterContainer fluidFilterContainer;

    public MetaTileEntityMultiFluidHatch(ResourceLocation metaTileEntityId, int tier, int numSlots,
                                         boolean isExportHatch) {
        super(metaTileEntityId, tier, isExportHatch);
        this.workingEnabled = true;
        this.numSlots = numSlots;
        // Quadruple: 1/4th the capacity of a fluid hatch of this tier
        // Nonuple: 1/8th the capacity of a fluid hatch of this tier
        // Sixtenths: 1/16th the capacity of a fluid hatch of this tier

        this.tankSize = HatchTierConfigMath.multiFluidTankCapacity(BASE_TANK_SIZE, tier, numSlots);

        FluidTank[] fluidsHandlers = new FluidTank[numSlots];
        for (int i = 0; i < fluidsHandlers.length; i++) {
            fluidsHandlers[i] = new DirtyTrackingFluidTank(tankSize, this, this, isExportHatch);
        }
        this.fluidTankList = new FluidTankList(false, fluidsHandlers);
        if (this.isExportHatch) {
            this.fluidFilterContainer = new FluidFilterContainer(this::markDirty);
        }
        initializeInventory();
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity metaTileEntityHolder) {
        return new MetaTileEntityMultiFluidHatch(metaTileEntityId, this.getTier(), numSlots, this.isExportHatch);
    }

    @Override
    protected void initializeInventory() {
        if (this.fluidTankList == null) return;
        super.initializeInventory();
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote) {
            if (workingEnabled) {
                if (isExportHatch) {
                    pushFluidsIntoNearbyHandlers(getFrontFacing());
                } else {
                    pullFluidsFromNearbyHandlers(getFrontFacing());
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
        if (capability == GregtechTileCapabilities.CAPABILITY_CONTROLLABLE) {
            return GregtechTileCapabilities.CAPABILITY_CONTROLLABLE.cast(this);
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeBoolean(workingEnabled);
        for (var tank : fluidTankList.getFluidTanks()) {
            NetworkUtils.writeFluidStack(buf, tank.getFluid());
        }
        boolean hasFilter = fluidFilterContainer != null;
        buf.writeBoolean(hasFilter);
        if (hasFilter) {
            fluidFilterContainer.writeInitialSyncData(buf);
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.workingEnabled = buf.readBoolean();
        for (var tank : fluidTankList.getFluidTanks()) {
            var fluid = NetworkUtils.readFluidStack(buf);
            tank.fill(fluid, true);
        }
        if (buf.readerIndex() < buf.writerIndex()) {
            if (buf.readBoolean() && fluidFilterContainer != null) {
                fluidFilterContainer.readInitialSyncData(buf);
            }
        }
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == GregtechDataCodes.WORKING_ENABLED) {
            this.workingEnabled = buf.readBoolean();
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setBoolean("workingEnabled", workingEnabled);
        if (fluidFilterContainer != null) {
            data.setTag("OutputFilter", fluidFilterContainer.serializeNBT());
        }
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (data.hasKey("workingEnabled")) {
            this.workingEnabled = data.getBoolean("workingEnabled");
        }
        if (data.hasKey("OutputFilter") && fluidFilterContainer != null) {
            fluidFilterContainer.deserializeNBT(data.getCompoundTag("OutputFilter"));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            SimpleOverlayRenderer renderer = getOverlay();
            renderer.renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    public SimpleOverlayRenderer getOverlay() {
        if (numSlots == 4) return Textures.PIPE_4X_OVERLAY;
        if (numSlots == 9) return Textures.PIPE_9X_OVERLAY;
        return Textures.PIPE_16X_OVERLAY;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format(isExportHatch ? "gregtech.machine.fluid_hatch.export.tooltip" :
                "gregtech.machine.fluid_hatch.import.tooltip"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.fluid_storage_capacity_mult", numSlots, tankSize));
        tooltip.add(I18n.format("gregtech.universal.enabled"));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.access_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @Override
    public boolean showColorChannelPatch() {
        return !isExportHatch;
    }

    @Override
    protected FluidTankList createImportFluidHandler() {
        return isExportHatch ? new FluidTankList(false) : fluidTankList;
    }

    @Override
    protected FluidTankList createExportFluidHandler() {
        return isExportHatch ? fluidTankList : new FluidTankList(false);
    }

    @Override
    public MultiblockAbility<IFluidTank> getAbility() {
        return isExportHatch ? MultiblockAbility.EXPORT_FLUIDS : MultiblockAbility.IMPORT_FLUIDS;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        if (isExportHatch && fluidFilterContainer != null) {
            for (IFluidTank tank : fluidTankList.getFluidTanks()) {
                abilityInstances.add(new FilteredFluidTank(tank, fluidFilterContainer));
            }
        } else {
            abilityInstances.addAll(fluidTankList.getFluidTanks());
        }
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        int rowSize = (int) Math.sqrt(numSlots);

        List<GTFluidSlot> fluidSlots = new ArrayList<>();
        for (int i = 0; i < numSlots; i++) {
            fluidSlots.add(new GTFluidSlot());
        }

        boolean hasFilter = isExportHatch && fluidFilterContainer != null;
        int gridTop = 17 + (hasFilter ? 22 : 0);

        int panelHeight = gridTop + 18 * rowSize + 94;

        ModularPanel panel = GTGuis.createPanel(this, 176, panelHeight)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(5, 5));

        if (hasFilter) {
            Widget<?> filterRow = (Widget<?>) fluidFilterContainer.initUI(guiData, guiSyncManager);
            filterRow.left(7).top(17).right(7).height(18);
            panel.child(filterRow);
        }

        panel.child(new Grid()
                        .margin(0)
                        .leftRel(0.5f)
                        .top(gridTop)
                        .mapTo(rowSize, fluidSlots,
                                (i, slot) -> slot.syncHandler(GTFluidSlot.sync(fluidTankList.getTankAt(i))
                                        .accessibility(true, !isExportHatch)))
                        .coverChildren())
                .bindPlayerInventory();

        return panel;
    }

    @Override
    public void getSubItems(CreativeTabs creativeTab, NonNullList<ItemStack> subItems) {
        // override here is gross, but keeps things in order despite
        // IDs being out of order, due to IV+ hatches being added later
        if (this == MetaTileEntities.QUADRUPLE_IMPORT_HATCH[0]) {
            for (var hatch : MetaTileEntities.QUADRUPLE_IMPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
            for (var hatch : MetaTileEntities.QUADRUPLE_EXPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
            for (var hatch : MetaTileEntities.NONUPLE_IMPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
            for (var hatch : MetaTileEntities.NONUPLE_EXPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
            for (var hatch : MetaTileEntities.SIXTEEN_IMPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
            for (var hatch : MetaTileEntities.SIXTEEN_EXPORT_HATCH) {
                if (hatch != null) subItems.add(hatch.getStackForm());
            }
        } else if (this.getClass() != MetaTileEntityMultiFluidHatch.class) {
            // let subclasses fall through this override
            super.getSubItems(creativeTab, subItems);
        }
    }
}
