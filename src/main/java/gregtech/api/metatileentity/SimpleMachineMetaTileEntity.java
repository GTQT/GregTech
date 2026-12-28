package gregtech.api.metatileentity;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IActiveOutputSide;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.capability.impl.CircuitRecipeInput;
import gregtech.api.capability.impl.EnergyContainerHandler;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.cover.Cover;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.GhostCircuitSlotWidget;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.client.particle.IMachineParticleEffect;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.utils.RenderUtil;

import net.minecraft.block.Block;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import static gregtech.api.capability.GregtechDataCodes.UPDATE_AUTO_OUTPUT_FLUIDS;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_AUTO_OUTPUT_ITEMS;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_DISALLOW_SAME_ITEM;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_OUTPUT_FACING;

public class SimpleMachineMetaTileEntity extends WorkableTieredMetaTileEntity
        implements IActiveOutputSide, ICircuitRecipeInput, IGhostSlotConfigurable, IUpgradeSlots {

    protected final GTItemStackHandler chargerInventory;
    /** 升级插件槽位；界面入口由 {@link MetaTileEntity#registerSidePanelButtons} 挂到侧边栏上。 */
    protected final GTItemStackHandler upgradeInventory;
    @Nullable // particle run every tick when the machine is active
    protected final IMachineParticleEffect tickingParticle;
    @Nullable // particle run in randomDisplayTick() when the machine is active
    protected final IMachineParticleEffect randomParticle;
    private final boolean hasFrontFacing;
    @Nullable
    protected GhostCircuitItemStackHandler circuitInventory;
    protected IItemHandler outputItemInventory;
    protected IFluidHandler outputFluidInventory;
    private EnumFacing outputFacingItems;
    private EnumFacing outputFacingFluids;
    private boolean autoOutputItems;
    private boolean autoOutputFluids;
    private boolean allowInputFromOutputSideItems = false;
    private boolean allowInputFromOutputSideFluids = false;
    private boolean disallowSameItemInsert = false;
    private IItemHandlerModifiable actualImportItems;

    public SimpleMachineMetaTileEntity(ResourceLocation metaTileEntityId, RecipeMap<?> recipeMap,
                                       ICubeRenderer renderer, int tier, boolean hasFrontFacing) {
        this(metaTileEntityId, recipeMap, renderer, tier, hasFrontFacing, GTUtility.defaultTankSizeFunction);
    }

    public SimpleMachineMetaTileEntity(ResourceLocation metaTileEntityId, RecipeMap<?> recipeMap,
                                       ICubeRenderer renderer, int tier, boolean hasFrontFacing,
                                       Function<Integer, Integer> tankScalingFunction) {
        this(metaTileEntityId, recipeMap, renderer, tier, hasFrontFacing, tankScalingFunction, null, null);
    }

    public SimpleMachineMetaTileEntity(ResourceLocation metaTileEntityId, RecipeMap<?> recipeMap,
                                       ICubeRenderer renderer, int tier, boolean hasFrontFacing,
                                       Function<Integer, Integer> tankScalingFunction,
                                       @Nullable IMachineParticleEffect tickingParticle,
                                       @Nullable IMachineParticleEffect randomParticle) {
        super(metaTileEntityId, recipeMap, renderer, tier, tankScalingFunction);
        this.hasFrontFacing = hasFrontFacing;
        this.chargerInventory = new GTItemStackHandler(this, 1);
        this.upgradeInventory = new GTItemStackHandler(this, IUpgradeSlots.UPGRADE_SLOT_COUNT);
        this.tickingParticle = tickingParticle;
        this.randomParticle = randomParticle;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new SimpleMachineMetaTileEntity(metaTileEntityId, workable.getRecipeMap(), renderer, getTier(),
                hasFrontFacing, getTankScalingFunction(), tickingParticle, randomParticle);
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        this.outputItemInventory = new ItemHandlerProxy(new GTItemStackHandler(this, 0), exportItems);
        this.outputFluidInventory = new FluidHandlerProxy(new FluidTankList(false), exportFluids);
        if (this.hasGhostCircuitInventory()) {
            this.circuitInventory = new GhostCircuitItemStackHandler(this);
        }

        this.actualImportItems = null;

        // 初始化是否允许输入相同物品的状态
        if (super.getImportItems() instanceof GTItemStackHandler handler) {
            handler.setAllowSameItemInsert(!disallowSameItemInsert);
        }
    }

    @Override
    public IItemHandlerModifiable getImportItems() {
        if (this.actualImportItems == null) {
            this.actualImportItems = this.circuitInventory == null ?
                    super.getImportItems() :
                    new ItemHandlerList(Arrays.asList(super.getImportItems(), this.circuitInventory));
        }
        return this.actualImportItems;
    }

    @Override
    public @NotNull IItemHandlerModifiable getUpgradeInventory() {
        return this.upgradeInventory;
    }

    @Override
    public boolean hasFrontFacing() {
        return hasFrontFacing;
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                 CuboidRayTraceResult hitResult) {
        if (!playerIn.isSneaking()) {
            // TODO Separate into two output getters
            if (getOutputFacing() == facing) return false;
            if (hasFrontFacing() && facing == getFrontFacing()) return false;
            if (!getWorld().isRemote) {
                // TODO Separate into two output setters
                setOutputFacing(facing);
            }
            return true;
        }
        return super.onWrenchClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public void addCover(@NotNull EnumFacing side, @NotNull Cover cover) {
        super.addCover(side, cover);
        if (cover.canInteractWithOutputSide()) {
            if (getOutputFacingItems() == side) {
                setAllowInputFromOutputSideItems(true);
            }
            if (getOutputFacingFluids() == side) {
                setAllowInputFromOutputSideFluids(true);
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (outputFacingFluids != null && getExportFluids().getTanks() > 0) {
            Textures.PIPE_OUT_OVERLAY.renderSided(outputFacingFluids, renderState,
                    RenderUtil.adjustTrans(translation, outputFacingFluids, 2), pipeline);
        }
        if (outputFacingItems != null && getExportItems().getSlots() > 0) {
            Textures.PIPE_OUT_OVERLAY.renderSided(outputFacingItems, renderState,
                    RenderUtil.adjustTrans(translation, outputFacingItems, 2), pipeline);
        }
        if (isAutoOutputItems() && outputFacingItems != null) {
            Textures.ITEM_OUTPUT_OVERLAY.renderSided(outputFacingItems, renderState,
                    RenderUtil.adjustTrans(translation, outputFacingItems, 2), pipeline);
        }
        if (isAutoOutputFluids() && outputFacingFluids != null) {
            Textures.FLUID_OUTPUT_OVERLAY.renderSided(outputFacingFluids, renderState,
                    RenderUtil.adjustTrans(translation, outputFacingFluids, 2), pipeline);
        }
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote) {
            ItemStack stack = chargerInventory.getStackInSlot(0);
            if (!stack.isEmpty() && energyContainer.getEnergyStored() < energyContainer.getEnergyCapacity()) {
                if (stack.isItemEqual(OreDictUnifier.get(OrePrefix.dust, Materials.Redstone))) {
                    stack.shrink(1);
                    energyContainer.addEnergy(1920);
                    markDirty();
                } else ((EnergyContainerHandler) this.energyContainer).dischargeOrRechargeEnergyContainers(stack);
            }
            if (getOffsetTimer() % 5 == 0) {
                if (isAutoOutputFluids()) {
                    pushFluidsIntoNearbyHandlers(getOutputFacingFluids());
                }
                if (isAutoOutputItems()) {
                    pushItemsIntoNearbyHandlers(getOutputFacingItems());
                }
            }
        } else if (this.tickingParticle != null && isActive()) {
            tickingParticle.runEffect(this);
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void randomDisplayTick() {
        if (this.randomParticle != null && isActive()) {
            randomParticle.runEffect(this);
        }
    }

    @Override
    public boolean onScrewdriverClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                      CuboidRayTraceResult hitResult) {
        if (!getWorld().isRemote) {
            if (isAllowInputFromOutputSideItems()) {
                setAllowInputFromOutputSideItems(false);
                setAllowInputFromOutputSideFluids(false);
                playerIn.sendStatusMessage(
                        new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.disallow"), true);
            } else {
                setAllowInputFromOutputSideItems(true);
                setAllowInputFromOutputSideFluids(true);
                playerIn.sendStatusMessage(
                        new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.allow"), true);
            }
        }
        return true;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            IFluidHandler fluidHandler = (side == getOutputFacingFluids() && !isAllowInputFromOutputSideFluids()) ?
                    outputFluidInventory : fluidInventory;
            if (fluidHandler.getTankProperties().length > 0) {
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(fluidHandler);
            }
            return null;
        } else if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            IItemHandler itemHandler = (side == getOutputFacingItems() && !isAllowInputFromOutputSideItems()) ?
                    outputItemInventory : itemInventory;
            if (itemHandler.getSlots() > 0) {
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(itemHandler);
            }
            return null;
        } else if (capability == GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE) {
            if (side == getOutputFacingItems() || side == getOutputFacingFluids()) {
                return GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE.cast(this);
            }
            return null;
        }
        return super.getCapability(capability, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setTag("ChargerInventory", chargerInventory.serializeNBT());
        data.setTag("UpgradeInventory", upgradeInventory.serializeNBT());
        if (this.circuitInventory != null) {
            this.circuitInventory.write(data);
        }
        data.setInteger("OutputFacing", getOutputFacingItems().getIndex());
        data.setInteger("OutputFacingF", getOutputFacingFluids().getIndex());
        data.setBoolean("AutoOutputItems", autoOutputItems);
        data.setBoolean("AutoOutputFluids", autoOutputFluids);
        data.setBoolean("AllowInputFromOutputSide", allowInputFromOutputSideItems);
        data.setBoolean("AllowInputFromOutputSideF", allowInputFromOutputSideFluids);
        data.setBoolean("DisallowSameItemInsert", disallowSameItemInsert);
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.chargerInventory.deserializeNBT(data.getCompoundTag("ChargerInventory"));
        this.upgradeInventory.deserializeNBT(data.getCompoundTag("UpgradeInventory"));
        if (this.circuitInventory != null) {
            if (data.hasKey("CircuitInventory", Constants.NBT.TAG_COMPOUND)) {
                // legacy save support - move items in circuit inventory to importItems inventory, if possible
                ItemStackHandler legacyCircuitInventory = new ItemStackHandler();
                legacyCircuitInventory.deserializeNBT(data.getCompoundTag("CircuitInventory"));
                for (int i = 0; i < legacyCircuitInventory.getSlots(); i++) {
                    ItemStack stack = legacyCircuitInventory.getStackInSlot(i);
                    if (stack.isEmpty()) continue;
                    stack = GTTransferUtils.insertItem(this.importItems, stack, false);
                    // If there's no space left in importItems, just set it as ghost circuit and void the item
                    this.circuitInventory.setCircuitValueFromStack(stack);
                }
            } else {
                this.circuitInventory.read(data);
            }
        }
        this.outputFacingItems = facingFromIndex(data.getInteger("OutputFacing"));
        this.outputFacingFluids = facingFromIndex(data.getInteger("OutputFacingF"));
        this.autoOutputItems = data.getBoolean("AutoOutputItems");
        this.autoOutputFluids = data.getBoolean("AutoOutputFluids");
        this.allowInputFromOutputSideItems = data.getBoolean("AllowInputFromOutputSide");
        this.allowInputFromOutputSideFluids = data.getBoolean("AllowInputFromOutputSideF");
        this.disallowSameItemInsert = data.getBoolean("DisallowSameItemInsert");
        // 同步更新底层 GTItemStackHandler 的状态
        if (super.getImportItems() instanceof GTItemStackHandler handler) {
            handler.setAllowSameItemInsert(!disallowSameItemInsert);
        }
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeByte(getOutputFacingItems().getIndex());
        buf.writeByte(getOutputFacingFluids().getIndex());
        buf.writeBoolean(autoOutputItems);
        buf.writeBoolean(autoOutputFluids);
        buf.writeBoolean(disallowSameItemInsert);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.outputFacingItems = facingFromIndex(buf.readByte());
        this.outputFacingFluids = facingFromIndex(buf.readByte());
        this.autoOutputItems = buf.readBoolean();
        this.autoOutputFluids = buf.readBoolean();
        this.disallowSameItemInsert = buf.readBoolean();
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == UPDATE_OUTPUT_FACING) {
            this.outputFacingItems = facingFromIndex(buf.readByte());
            this.outputFacingFluids = facingFromIndex(buf.readByte());
            scheduleRenderUpdate();
        } else if (dataId == UPDATE_AUTO_OUTPUT_ITEMS) {
            this.autoOutputItems = buf.readBoolean();
            scheduleRenderUpdate();
        } else if (dataId == UPDATE_AUTO_OUTPUT_FLUIDS) {
            this.autoOutputFluids = buf.readBoolean();
            scheduleRenderUpdate();
        } else if (dataId == UPDATE_DISALLOW_SAME_ITEM) {
            this.disallowSameItemInsert = buf.readBoolean();
        }
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        // use direct outputFacing field instead of getter method because otherwise
        // it will just return SOUTH for null output facing
        return super.isValidFrontFacing(facing) && facing != outputFacingItems && facing != outputFacingFluids;
    }

    @Override
    public @Nullable CircuitRecipeInput getCircuitInput() {
        if (!hasGhostCircuitInventory() || circuitInventory == null) return null;
        return new CircuitRecipeInput(this, circuitInventory, importItems, importFluids);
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
    public void setFrontFacing(EnumFacing frontFacing) {
        super.setFrontFacing(frontFacing);
        if (this.outputFacingItems == null || this.outputFacingFluids == null) {
            // set initial output facing as opposite to front
            setOutputFacing(frontFacing.getOpposite());
        }
    }

    @Deprecated
    public EnumFacing getOutputFacing() {
        return getOutputFacingItems();
    }

    public void setOutputFacing(EnumFacing outputFacing) {
        setOutputFacings(outputFacing, outputFacing);
    }

    private void setOutputFacings(@Nullable EnumFacing items, @Nullable EnumFacing fluids) {
        if (outputFacingItems == items && outputFacingFluids == fluids) return;
        EnumFacing previousItems = getOutputFacingItems();
        EnumFacing previousFluids = getOutputFacingFluids();
        outputFacingItems = items;
        outputFacingFluids = fluids;
        if (getWorld() == null || getWorld().isRemote) return;

        EnumFacing newItems = getOutputFacingItems();
        EnumFacing newFluids = getOutputFacingFluids();
        if (previousItems != newItems && previousFluids != newFluids) {
            notifyPipeEndpointsChanged(previousItems, previousFluids, newItems, newFluids);
        } else if (previousItems != newItems) {
            notifyPipeEndpointsChanged(previousItems, newItems);
        } else if (previousFluids != newFluids) {
            notifyPipeEndpointsChanged(previousFluids, newFluids);
        }
        notifyBlockUpdate();
        writeCustomData(UPDATE_OUTPUT_FACING, buf -> {
            buf.writeByte(facingIndex(outputFacingItems));
            buf.writeByte(facingIndex(outputFacingFluids));
        });
        markDirty();
    }

    public EnumFacing getOutputFacingItems() {
        return outputFacingItems == null ? EnumFacing.SOUTH : outputFacingItems;
    }

    @Override
    public @Nullable EnumFacing getConfiguredOutputFacingItems() {
        return outputFacingItems;
    }

    public void setOutputFacingItems(EnumFacing outputFacing) {
        setOutputFacings(outputFacing, outputFacingFluids);
    }

    public EnumFacing getOutputFacingFluids() {
        return outputFacingFluids == null ? EnumFacing.SOUTH : outputFacingFluids;
    }

    @Override
    public @Nullable EnumFacing getConfiguredOutputFacingFluids() {
        return outputFacingFluids;
    }

    private static int facingIndex(@Nullable EnumFacing facing) {
        return facing == null ? EnumFacing.VALUES.length : facing.getIndex();
    }

    private static @Nullable EnumFacing facingFromIndex(int index) {
        return index < 0 || index >= EnumFacing.VALUES.length ? null : EnumFacing.VALUES[index];
    }

    public void setOutputFacingFluids(EnumFacing outputFacing) {
        setOutputFacings(outputFacingItems, outputFacing);
    }

    public boolean isAutoOutputItems() {
        return autoOutputItems;
    }

    public void setAutoOutputItems(boolean autoOutputItems) {
        this.autoOutputItems = autoOutputItems;
        if (!getWorld().isRemote) {
            writeCustomData(UPDATE_AUTO_OUTPUT_ITEMS, buf -> buf.writeBoolean(autoOutputItems));
            markDirty();
        }
    }

    public boolean isAutoOutputFluids() {
        return autoOutputFluids;
    }

    public void setAutoOutputFluids(boolean autoOutputFluids) {
        this.autoOutputFluids = autoOutputFluids;
        if (!getWorld().isRemote) {
            writeCustomData(UPDATE_AUTO_OUTPUT_FLUIDS, buf -> buf.writeBoolean(autoOutputFluids));
            markDirty();
        }
    }

    @Override
    public boolean supportsAutoOutputItems() {
        return getExportItems().getSlots() > 0;
    }

    @Override
    public boolean supportsAutoOutputFluids() {
        return getExportFluids().getTanks() > 0;
    }

    @Override
    public boolean supportsAllowInputFromOutputSideItems() {
        return supportsAutoOutputItems();
    }

    @Override
    public boolean supportsAllowInputFromOutputSideFluids() {
        return supportsAutoOutputFluids();
    }

    public boolean isAllowInputFromOutputSideItems() {
        return allowInputFromOutputSideItems;
    }

    public void setAllowInputFromOutputSideItems(boolean allowInputFromOutputSide) {
        if (this.allowInputFromOutputSideItems == allowInputFromOutputSide) return;
        this.allowInputFromOutputSideItems = allowInputFromOutputSide;
        if (getWorld() != null && !getWorld().isRemote) {
            notifyPipeEndpointChanged(getOutputFacingItems());
            markDirty();
        }
    }

    public boolean isAllowInputFromOutputSideFluids() {
        return allowInputFromOutputSideFluids;
    }

    public void setAllowInputFromOutputSideFluids(boolean allowInputFromOutputSide) {
        if (this.allowInputFromOutputSideFluids == allowInputFromOutputSide) return;
        this.allowInputFromOutputSideFluids = allowInputFromOutputSide;
        if (getWorld() != null && !getWorld().isRemote) {
            notifyPipeEndpointChanged(getOutputFacingFluids());
            markDirty();
        }
    }

    public boolean isDisallowSameItemInsert() {
        return disallowSameItemInsert;
    }

    public void setDisallowSameItemInsert(boolean disallowSameItemInsert) {
        this.disallowSameItemInsert = disallowSameItemInsert;
        if (!getWorld().isRemote) {
            // 同步更新底层 GTItemStackHandler 的状态，穿透 ItemHandlerList 代理
            IItemHandlerModifiable handler = getImportItems();
            if (handler instanceof ItemHandlerList list) {
                for (IItemHandler h : list.getBackingHandlers()) {
                    if (h instanceof GTItemStackHandler gtHandler) {
                        gtHandler.setAllowSameItemInsert(!disallowSameItemInsert);
                    }
                }
            } else if (handler instanceof GTItemStackHandler gtHandler) {
                gtHandler.setAllowSameItemInsert(!disallowSameItemInsert);
            }
            writeCustomData(UPDATE_DISALLOW_SAME_ITEM, buf -> buf.writeBoolean(disallowSameItemInsert));
            markDirty();
        }
    }

    @Override
    public void clearMachineInventory(@NotNull List<@NotNull ItemStack> itemBuffer) {
        super.clearMachineInventory(itemBuffer);
        clearInventory(itemBuffer, chargerInventory);
        clearInventory(itemBuffer, upgradeInventory);
    }

    @Override
    public boolean usesMui2() {
        RecipeMap<?> map = getRecipeMap();
        return map != null && map.getRecipeMapUI().usesMui2();
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager, UISettings settings) {
        RecipeMap<?> workableRecipeMap = Objects.requireNonNull(workable.getRecipeMap(), "recipe map is null");

        panelSyncManager.syncedPanel("mte_setting", true, this::makeThrottlePanel);

        BooleanSyncValue hasNoEnergy = new BooleanSyncValue(workable::isHasNotEnoughEnergy);
        panelSyncManager.syncValue("has_energy", hasNoEnergy);

        int panelHeight = 170;

        ModularPanel panel = workableRecipeMap.getRecipeMapUI()
                .constructPanel(this, builder -> builder
                        .calculateOffset()
                        .setMaxSize(176, panelHeight)
                        .setInputs(importItems, importFluids)
                        .setOutputs(exportItems, exportFluids)
                        .inventorySlotGroups()
                        .progressWidget(workable::getProgressPercent, widget -> widget
                                // todo add tooltip for no energy?
                                .overlay(new DynamicDrawable(() -> hasNoEnergy.getBoolValue() ?
                                        GTGuiTextures.INDICATOR_NO_ENERGY : IDrawable.NONE)
                                        .asIcon().size(18).marginTop(50))))
                .child(IKey.lang(getMetaFullName()).asWidget().pos(5, 5))
                .child(SlotGroupWidget.playerInventory(true).left(7))
                .child(createPlayerInventoryLogo(17));

        return panel;
    }

    /**
     * 单方块机器自己的侧边栏按钮：电源开关、设备设置、电路槽、充电槽。
     *
     * <p>
     * 这些按钮以前挤在主面板右侧的一列里，现在改为挂在侧边栏最上方；
     * 世界预览、升级插件、覆盖板仍由 {@code super} 追加在下面。
     */
    @Override
    protected void registerSidePanelButtons(@NotNull SidePanel sidePanel) {
        // 电源开关
        sidePanel.add(new ToggleButton()
                .size(18)
                .overlay(true, GTGuiTextures.BUTTON_POWER[1])
                .overlay(false, GTGuiTextures.BUTTON_POWER[0])
                .value(new BooleanSyncValue(
                        workable::isWorkingEnabled,
                        val -> {
                            if (!getWorld().isRemote) {
                                workable.setWorkingEnabled(val);
                            }
                        }))
                .addTooltipLine("电源开关"));

        // 设备设置
        addPanelButton(sidePanel, "mte_setting", GTGuiTextures.FILTER_SETTINGS_OVERLAY, "设备设置");
        // 电路
        if (hasGhostCircuitInventory() && circuitInventory != null) {
            sidePanel.add(new GhostCircuitSlotWidget()
                    .slot(circuitInventory, 0)
                    .background(GTGuiTextures.SLOT, GTGuiTextures.INT_CIRCUIT_OVERLAY));
        }

        // 充电槽
        sidePanel.add(new ItemSlot()
                .name("charger.slot")
                .slot(new ModularSlot(chargerInventory, 0))
                .background(GTGuiTextures.SLOT, GTGuiTextures.CHARGER_OVERLAY)
                .addTooltipLine(IKey.lang("gregtech.gui.charger_slot.tooltip",
                        GTValues.VNF[getTier()], GTValues.VNF[getTier()])));

        super.registerSidePanelButtons(sidePanel);
    }

    /**
     * 侧边栏上打开/关闭某个子面板的按钮。
     */
    private void addPanelButton(@NotNull SidePanel sidePanel, @NotNull String panelName,
            @NotNull IDrawable icon, @NotNull String tooltip) {
        IPanelHandler handler = sidePanel.getSyncManager().findPanelHandlerNullable(panelName);
        if (handler == null) {
            return;
        }
        sidePanel.add(new ButtonWidget<>()
                .size(18)
                .overlay(icon.asIcon().size(16))
                .addTooltipLine(tooltip)
                .onMousePressed(i -> {
                    if (handler.isPanelOpen()) {
                        handler.closePanel();
                    } else {
                        handler.openPanel();
                    }
                    return true;
                }));
    }

    public String getEnumFacingName(EnumFacing facing) {
        World world = this.getWorld();
        BlockPos offsetPos = getPos().offset(facing);
        if (world == null || !world.isBlockLoaded(offsetPos, false)) {
            return "";
        }
        TileEntity tileEntity = world.getTileEntity(offsetPos);
        if (tileEntity instanceof IGregTechTileEntity igtte) {
            MetaTileEntity mte = igtte.getMetaTileEntity();
            return IKey.lang(mte.getMetaFullName()).toString();
        }
        Block block = world.getBlockState(offsetPos).getBlock();
        return block.getLocalizedName();
    }

    /**
     * 设备设置面板：静音、配方锁、禁止同物品插入。
     */
    private ModularPanel makeThrottlePanel(PanelSyncManager syncManager, IPanelHandler syncHandler) {
        return GTGuis.createPopupPanel("mte_setting", 180, 60)
                .child(GTGuis.popupTitle(getStackForm(), "设备设置"))
                .child(Flow.row()
                        /// ///////////////////////////////////////////////////////////////////////
                        // 开关 静音
                        .child(new ToggleButton()
                                .pos(20, 25)
                                .overlay(true, GTGuiTextures.SOUND_STATE[1])
                                .overlay(false, GTGuiTextures.SOUND_STATE[0])
                                .value(new BooleanSyncValue(
                                        this::isMuffled,
                                        val -> {
                                            if (getWorld() != null && !getWorld().isRemote) {
                                                setMuffled(val);
                                                syncManager.getPlayer()
                                                        .sendStatusMessage(new TextComponentTranslation(isMuffled() ?
                                                                "gregtech.machine.muffle.on" :
                                                                "gregtech.machine.muffle.off"), true);
                                            }
                                        }))
                                .addTooltipLine("设置静音开关")
                        )
                        // 配方锁
                        .child(new ToggleButton()
                                .pos(40, 25)
                                .value(new BooleanSyncValue(
                                        workable::isRecipeLockEnable,
                                        val -> {
                                            if (!getWorld().isRemote) {
                                                workable.setRecipeLockEnable(val);
                                            }
                                        }))
                                .overlay(true, GTGuiTextures.OVERLAY_RECIPE_LOCK[1])
                                .overlay(false, GTGuiTextures.OVERLAY_RECIPE_LOCK[0])
                                .addTooltip(true, IKey.lang("gregtech.multiblock.universal.lock_enabled"))
                                .addTooltip(false, IKey.lang("gregtech.multiblock.universal.lock_disabled"))
                        )
                        // 禁止同物品插入
                        .child(new ToggleButton()
                                .pos(60, 25)
                                .overlay(true, GTGuiTextures.BUTTON_LOCK)
                                .overlay(false, GTGuiTextures.BUTTON_LOCK)
                                .value(new BooleanSyncValue(
                                        this::isDisallowSameItemInsert,
                                        this::setDisallowSameItemInsert))
                                .addTooltip(true, IKey.lang("gregtech.machine.disallow_same_item.enabled"))
                                .addTooltip(false, IKey.lang("gregtech.machine.disallow_same_item.disabled"))
                        )
                );
    }



    protected @NotNull TextureArea getLogo() {
        return GuiTextures.GREGTECH_LOGO;
    }

    protected @NotNull TextureArea getXmasLogo() {
        return GuiTextures.GREGTECH_LOGO_XMAS;
    }

    @Override
    public boolean hasGhostCircuitInventory() {
        return true;
    }

    // Method provided to override
    protected TextureArea getCircuitSlotOverlay() {
        return GuiTextures.INT_CIRCUIT_OVERLAY;
    }

    // Method provided to override
    protected void getCircuitSlotTooltip(SlotWidget widget) {
        String configString;
        if (circuitInventory == null || circuitInventory.getCircuitValue() == GhostCircuitItemStackHandler.NO_CONFIG) {
            configString = new TextComponentTranslation("gregtech.gui.configurator_slot.no_value").getFormattedText();
        } else {
            configString = String.valueOf(circuitInventory.getCircuitValue());
        }

        widget.setTooltipText("gregtech.gui.configurator_slot.tooltip", configString);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        String key = this.metaTileEntityId.getPath().split("\\.")[0];
        String mainKey = String.format("gregtech.machine.%s.tooltip", key);
        if (I18n.hasKey(mainKey)) {
            String formatted = I18n.format(mainKey);
            if (tooltip.isEmpty()) {
                tooltip.add(formatted);
            } else {
                tooltip.add(1, formatted);
            }
        }
    }

    @Override
    public boolean needsSneakToRotate() {
        return true;
    }

    @Override
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.auto_output_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        tooltip.add(I18n.format("gregtech.tool_action.soft_mallet.reset"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }
}
