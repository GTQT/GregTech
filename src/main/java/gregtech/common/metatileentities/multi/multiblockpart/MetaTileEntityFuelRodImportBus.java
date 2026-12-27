package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.IControllable;
import gregtech.api.capability.IFuelRodHandler;
import gregtech.api.items.itemhandlers.LockableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IFissionReactorHatch;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.SCMultiblockAbility;
import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionFuelRegistry;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.unification.material.properties.IFissionFuelStats;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.blocks.BlockFissionCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.sync.DoubleSyncValue;
import com.cleanroommc.modularui.value.sync.GenericSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.FISSION_LOCK_UPDATE;

public class MetaTileEntityFuelRodImportBus extends MetaTileEntityMultiblockNotifiablePart
        implements IMultiblockAbilityPart<IFuelRodHandler>, IFuelRodHandler,
        IControllable, IFissionReactorHatch {

    public MetaTileEntityFuelRodExportBus pairedHatch;
    private boolean workingEnabled;
    private IFissionFuelStats fuelProperty;
    private IFissionFuelStats partialFuel;
    private FuelRod internalFuelRod;
    private double depletionPoint;
    private IItemHandlerModifiable partialFuelDisplay;

    public MetaTileEntityFuelRodImportBus(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, 4, false);
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean isWorkingAllowed) {
        this.workingEnabled = isWorkingAllowed;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityFuelRodImportBus(metaTileEntityId);
    }

    @Override
    protected IItemHandlerModifiable createExportItemHandler() {
        return new ItemStackHandler(1);
    }

    @Override
    protected IItemHandlerModifiable createImportItemHandler() {
        return new LockableItemStackHandler(this, false);
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        syncManager.registerSlotGroup("item_inv", 1);
        DoubleSyncValue depletion = new DoubleSyncValue(this::getCurrentDepletionRatio);
        GenericSyncValue<ItemStack> depleted = GenericSyncValue.forItem(this::getDepletedFuel, null);
        syncManager.syncValue("depletion", depletion);
        syncManager.syncValue("depleted_rod", depleted);
        syncManager.registerSyncedAction("void_partial_fuel", false, true, buffer -> voidPartialFuel());

        ModularSlot fuel = new ModularSlot(importItems, 0) {
            @Override
            public boolean canTakeStack(EntityPlayer player) {
                return !isLocked() && super.canTakeStack(player);
            }
        };
        MetaTileEntityItemBus.trackedSlot(fuel, importItems, true, this::markDirty, null).slotGroup("item_inv");
        ModularSlot display = new ModularSlot(partialFuelDisplay, 0)
                .accessibility(false, false).canDragInto(false);

        return GTGuis.defaultPanel(this)
                .child(IKey.lang(getMetaFullName()).alignment(Alignment.CenterLeft).asWidget()
                        .pos(10, 5).size(156, 10))
                .child(new ItemSlot().slot(fuel).pos(40, 18).background(GTGuiTextures.SLOT))
                .child(new Rectangle().color(0x80404040).asWidget().pos(41, 19).size(16)
                        .disableHoverThemeBackground(true).setEnabledIf(widget -> isLocked()))
                .child(new ItemSlot().slot(display).pos(118, 18).background(GTGuiTextures.MAINTENANCE_ICON)
                        .disableHoverThemeBackground(true))
                .child(new ButtonWidget<>().name("void_partial_fuel").pos(140, 18).size(18)
                        .background(GTGuiTextures.OVERLAY_VOID_NONE).disableHoverThemeBackground(true)
                        .addTooltipLine(IKey.lang("gregtech.gui.void_fuel"))
                        .onMousePressed(button -> {
                            syncManager.callSyncedAction("void_partial_fuel");
                            return true;
                        }))
                .child(IKey.lang("gregtech.gui.fission.depletion",
                        () -> new Object[] { String.format("%.2f", depletion.getDoubleValue() * 100) })
                        .color(0xFF000000).shadow(false).alignment(Alignment.CenterLeft).asWidget()
                        .pos(10, 43).size(156, 10))
                .child(IKey.lang("gregtech.gui.fission.depleted_rod", () -> {
                    ItemStack stack = depleted.getValue();
                    String name = stack.getItem().getItemStackDisplayName(stack);
                    return new Object[] { name.substring(0, Math.min(name.length(), 18)) + "..." };
                }).color(0xFF000000).shadow(false).alignment(Alignment.CenterLeft).asWidget()
                        .pos(10, 60).size(156, 10))
                .bindPlayerInventory();
    }

    public double getCurrentDepletionRatio() {
        if (this.partialFuel == null)
            return 0;
        boolean reactorLocked = this.getController() instanceof MetaTileEntityFissionReactor reactor &&
                reactor.isLocked() && this.internalFuelRod != null;
        double totalDepletion = reactorLocked ?
                ((MetaTileEntityFissionReactor) this.getController()).getTotalDepletion() : 0.0D;
        double rodWeight = reactorLocked ? this.internalFuelRod.getWeight() : 0.0D;
        return HatchTierConfigMath.fuelDepletionRatio(this.depletionPoint, this.partialFuel.getDuration(),
                reactorLocked, totalDepletion, rodWeight);
    }

    public void voidPartialFuel() {
        if (this.getController() instanceof MetaTileEntityFissionReactor reactor && reactor.isLocked())
            return;
        setPartialFuel(null);
        depletionPoint = 0;
        setLock(false);
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        partialFuelDisplay = new ItemStackHandler(1) {

            @Override
            public @NotNull ItemStack getStackInSlot(int slot) {
                World world = getWorld();
                return world != null && world.isRemote ? super.getStackInSlot(slot) : getLockedObject();
            }
        };
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote && getOffsetTimer() % 5 == 0) {
            pullItemsFromNearbyHandlers(getFrontFacing());
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            Textures.PIPE_IN_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
            Textures.ITEM_HATCH_INPUT_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @Override
    public ICubeRenderer getBaseTexture() {
        return Textures.FISSION_REACTOR_TEXTURE;
    }

    @Override
    public MultiblockAbility<IFuelRodHandler> getAbility() {
        return SCMultiblockAbility.IMPORT_FUEL_ROD;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(this);
    }

    @Override
    public boolean checkValidity(int depth) {
        this.pairedHatch = getExportHatch(depth);
        return pairedHatch != null;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (data.hasKey("locked")) {
            getLockedImport().setLock(data.getBoolean("locked"));
        } else if (data.hasKey("locked_import")){
            getLockedImport().deserializeNBT(data.getCompoundTag("locked_import"));
        }

        if (data.hasKey("partialFuel")) {
            this.partialFuel = FissionFuelRegistry.getFissionFuel(data.getString("partialFuel"));
        }
        depletionPoint = data.getDouble("depletionPoint");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        data.setTag("locked_import", getLockedImport().serializeNBT());

        if (partialFuel != null) data.setString("partialFuel", this.partialFuel.getId());
        data.setDouble("depletionPoint", depletionPoint);
        return super.writeToNBT(data);
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeItemStack(getLockedImport().getStackInSlot(0));
        buf.writeBoolean(getLockedImport().isLocked());
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        try {
            getLockedImport().setStackInSlot(0, buf.readItemStack());
        } catch (IOException e) { // ignored
        }
        getLockedImport().setLock(buf.readBoolean());
    }

    private LockableItemStackHandler getLockedImport() {
        return (LockableItemStackHandler) importItems;
    }

    @Override
    public void setLock(boolean isLocked) {
        if (depletionPoint == 0) {
            getLockedImport().setLock(isLocked);
            writeCustomData(FISSION_LOCK_UPDATE, (packetBuffer -> {
                packetBuffer.writeBoolean(isLocked);
            }));
        }
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == FISSION_LOCK_UPDATE) {
            getLockedImport().setLock(buf.readBoolean());
        }
    }

    @Override
    public boolean isLocked() {
        return getLockedImport().isLocked();
    }

    @Override
    public ItemStack getLockedObject() {
        return getLockedImport().getLockedObject();
    }

    @Override
    public IFissionFuelStats getFuel() {
        return this.fuelProperty;
    }

    @Override
    public void setFuel(IFissionFuelStats prop) {
        this.fuelProperty = prop;
    }

    @Override
    public IFissionFuelStats getPartialFuel() {
        return this.partialFuel;
    }

    @Override
    public boolean setPartialFuel(IFissionFuelStats prop) {
        if (prop == this.partialFuel) {
            return false;
        }
        this.partialFuel = prop;
        if (prop == null) {
            this.internalFuelRod = null;
        } else if (this.internalFuelRod != null) {
            this.internalFuelRod.setFuel(prop);
        }
        return true;
    }

    @Override
    public void setInternalFuelRod(FuelRod rod) {
        this.internalFuelRod = rod;
    }

    @Override
    public boolean isDepleted(double totalDepletion) {
        if (this.internalFuelRod == null) {
            return false;
        }
        return HatchTierConfigMath.isFuelDepleted(this.depletionPoint, totalDepletion, this.internalFuelRod.getWeight());
    }

    @Override
    public void markUndepleted() {
        if (this.partialFuel != null) {
            this.depletionPoint += this.partialFuel.getDuration();
        }
    }

    @Override
    public LockableItemStackHandler getInputStackHandler() {
        return this.getLockedImport();
    }

    public IItemHandlerModifiable getOutputStackHandler(int depth) {
        return this.getExportHatch(depth).getExportItems();
    }

    @Override
    public void resetDepletion(double fuelDepletion) {
        if (this.internalFuelRod == null) {
            // Only happens when the reactor fails to form
            return;
        }
        this.depletionPoint -= fuelDepletion * this.internalFuelRod.getWeight();
    }

    @Override
    public ItemStack getDepletedFuel() {
        if (this.internalFuelRod == null) {
            return ItemStack.EMPTY;
        }
        return this.internalFuelRod.getDepletedFuel();
    }

    @Override
    public double getDepletionPoint() {
        return this.depletionPoint;
    }

    public MetaTileEntityFuelRodExportBus getExportHatch(int depth) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(this.getPos());
        for (int i = 1; i < depth; i++) {
            if (getWorld().getBlockState(pos.move(this.frontFacing.getOpposite())) !=
                    MetaBlocks.FISSION_CASING.getState(BlockFissionCasing.FissionCasingType.FUEL_CHANNEL)) {
                return null;
            }
        }
        if (getWorld().getTileEntity(pos.move(this.frontFacing.getOpposite())) instanceof IGregTechTileEntity gtTe) {
            MetaTileEntity mte = gtTe.getMetaTileEntity();
            if (mte instanceof MetaTileEntityFuelRodExportBus) {
                return (MetaTileEntityFuelRodExportBus) mte;
            }
        }
        return null;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.machine.nuclear.locking.item"));
    }
}
