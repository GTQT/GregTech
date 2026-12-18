package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IActiveOutputSide;
import gregtech.api.capability.IFilter;
import gregtech.api.capability.IFilteredFluidContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FilteredItemHandler;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.cover.CoverRayTracer;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.custom.QuantumStorageRenderer;
import gregtech.common.mui.widget.GTFluidSlot;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.animation.Animator;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.Interpolation;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ScrollingTextWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.google.common.base.Preconditions;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.UPDATE_FLUID;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_FLUID_AMOUNT;
import static net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack.FLUID_NBT_KEY;

public class MetaTileEntityQuantumMultiTank extends MetaTileEntityQuantumStorage<FluidTankList>
        implements ITieredMetaTileEntity, IActiveOutputSide, IFastRenderMetaTileEntity {

    private static final IFluidTankProperties[] EMPTY_TANK_PROPERTIES = new IFluidTankProperties[0];
    private static final int TANK_COUNT = 4;  // 4个流体槽
    private static final String LOCKED_FLUID_PREFIX = "LockedFluid_";
    private static final String LEGACY_RESIDUAL_FLUID_KEY = "LegacyResidualFluid";
    private final int tier;
    private final int maxFluidCapacity;
    protected FluidTankList fluidTanks;
    protected IFluidHandler outputFluidInventory;

    @Nullable
    protected FluidStack[] previousFluids;
    @Nullable
    private FluidStack[] lockedFluids;
    @Nullable
    private FluidStack legacyResidualFluid;

    public MetaTileEntityQuantumMultiTank(ResourceLocation metaTileEntityId, int tier, int maxFluidCapacity) {
        super(metaTileEntityId);
        this.tier = tier;
        this.maxFluidCapacity = maxFluidCapacity;
        initializeInventory();
    }

    @Override
    public int getTier() {
        return tier;
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        FluidTank[] tanks = new FluidTank[TANK_COUNT];
        for (int i = 0; i < TANK_COUNT; i++) {
            tanks[i] = new QuantumFluidTank(maxFluidCapacity, i);
        }
        this.fluidTanks = new FluidTankList(false, tanks);
        this.fluidInventory = fluidTanks;
        this.importFluids = fluidTanks;
        this.exportFluids = fluidTanks;

        this.outputFluidInventory = new FluidHandlerProxy(new FluidTankList(false), exportFluids);

        this.previousFluids = new FluidStack[TANK_COUNT];
        this.lockedFluids = new FluidStack[TANK_COUNT];
    }

    protected FluidTank getTankAt(int index) {
        IMultipleTankHandler.ITankEntry entry = fluidTanks.getTankAt(index);
        IFluidTank delegate = entry.getDelegate();
        if (delegate instanceof FluidTank) {
            return (FluidTank) delegate;
        }
        return null;
    }

    @Override
    public void update() {
        super.update();
        EnumFacing currentOutputFacing = getOutputFacing();
        if (!getWorld().isRemote && isQuantumOnline()) {
            fillContainerFromInternalTank();
            fillInternalTankFromFluidContainer();
            if (isAutoOutputFluids()) {
                pushFluidsIntoNearbyHandlers(currentOutputFacing);
            }

            for (int i = 0; i < TANK_COUNT; i++) {
                checkFluidSlotChanges(i);
            }
        }
    }

    protected void checkFluidSlotChanges(int slotIndex) {
        FluidTank tank = getTankAt(slotIndex);
        if (tank == null) return;

        FluidStack currentFluid = tank.getFluid();
        FluidStack previousFluid = previousFluids[slotIndex];

        if (!GTUtility.areFluidStacksEqual(currentFluid, previousFluid)) {
            updatePreviousFluid(slotIndex, currentFluid);
        } else if (currentFluid != null && previousFluid.amount != currentFluid.amount) {
            int capacity = tank.getCapacity();
            if (capacity <= 0) return;
            int currentFill = (int) (16L * currentFluid.amount / capacity);
            int previousFill = (int) (16L * previousFluid.amount / capacity);
            if (currentFill != previousFill) {
                previousFluid.amount = currentFluid.amount;
                writeCustomData(UPDATE_FLUID_AMOUNT, buf -> {
                    buf.writeInt(slotIndex);
                    buf.writeInt(currentFluid.amount);
                    buf.writeBoolean(true);
                });
            }
        }
    }

    // should only be called on the server
    protected void updatePreviousFluid(int slotIndex, FluidStack currentFluid) {
        previousFluids[slotIndex] = currentFluid == null ? null : currentFluid.copy();
        writeCustomData(UPDATE_FLUID, buf -> {
            buf.writeInt(slotIndex);
            buf.writeCompoundTag(currentFluid == null ? null : currentFluid.writeToNBT(new NBTTagCompound()));
        });
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        NBTTagList tankList = new NBTTagList();
        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            if (tank != null) {
                NBTTagCompound tankTag = new NBTTagCompound();
                tank.writeToNBT(tankTag);
                tankList.appendTag(tankTag);
            }
        }
        data.setTag("FluidTanks", tankList);

        if (locked || hasAnyLockedFluid()) {
            NBTTagList lockedList = new NBTTagList();
            for (int i = 0; i < TANK_COUNT; i++) {
                NBTTagCompound lockTag = new NBTTagCompound();
                if (lockedFluids[i] != null) {
                    lockedFluids[i].writeToNBT(lockTag);
                }
                lockedList.appendTag(lockTag);
            }
            data.setTag("LockedFluids", lockedList);
        }
        if (this.legacyResidualFluid != null && this.legacyResidualFluid.amount > 0) {
            data.setTag(LEGACY_RESIDUAL_FLUID_KEY, this.legacyResidualFluid.writeToNBT(new NBTTagCompound()));
        }
        return data;
    }

    private boolean hasAnyLockedFluid() {
        if (lockedFluids == null) {
            return false;
        }
        for (FluidStack fluid : lockedFluids) {
            if (fluid != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);

        NBTTagList tankList = data.getTagList("FluidTanks", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < Math.min(tankList.tagCount(), TANK_COUNT); i++) {
            FluidTank tank = getTankAt(i);
            if (tank != null) {
                tank.readFromNBT(tankList.getCompoundTagAt(i));
            }
        }

        this.lockedFluids = new FluidStack[TANK_COUNT];
        if (data.hasKey("LockedFluids", Constants.NBT.TAG_LIST)) {
            NBTTagList lockedList = data.getTagList("LockedFluids", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < Math.min(lockedList.tagCount(), TANK_COUNT); i++) {
                NBTTagCompound lockTag = lockedList.getCompoundTagAt(i);
                if (!lockTag.isEmpty()) {
                    lockedFluids[i] = FluidStack.loadFluidStackFromNBT(lockTag);
                }
            }
        }
        this.legacyResidualFluid = data.hasKey(LEGACY_RESIDUAL_FLUID_KEY, Constants.NBT.TAG_COMPOUND) ?
                loadPositiveFluid(data.getCompoundTag(LEGACY_RESIDUAL_FLUID_KEY)) : null;
    }

    static boolean hasLegacyItemFluid(@Nullable NBTTagCompound tag) {
        return tag != null && tag.hasKey(FLUID_NBT_KEY, Constants.NBT.TAG_COMPOUND);
    }

    @Nullable
    private static FluidStack loadPositiveFluid(@NotNull NBTTagCompound compound) {
        FluidStack loaded = FluidStack.loadFluidStackFromNBT(compound);
        return loaded != null && loaded.getFluid() != null && loaded.amount > 0 ? loaded : null;
    }

    @Nullable
    private static FluidStack loadLockedSlotFluid(@Nullable NBTTagCompound tag, int slot) {
        if (tag == null) {
            return null;
        }
        String key = LOCKED_FLUID_PREFIX + slot;
        if (!tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        FluidStack loaded = FluidStack.loadFluidStackFromNBT(tag.getCompoundTag(key));
        return loaded != null && loaded.getFluid() != null ? loaded : null;
    }

    static FluidStack[] resolveEffectiveItemFluids(@Nullable NBTTagCompound tag,
                                                   int slotCapacity,
                                                   int tankCount,
                                                   @Nullable FluidStack[] residualOut) {
        return resolveEffectiveItemFluids(tag, slotCapacity, tankCount, residualOut, null);
    }

    static FluidStack[] resolveEffectiveItemFluids(@Nullable NBTTagCompound tag,
                                                   int slotCapacity,
                                                   int tankCount,
                                                   @Nullable FluidStack[] residualOut,
                                                   boolean @Nullable [] populatedFromLegacyOut) {
        FluidStack[] slots = new FluidStack[tankCount];
        if (tag == null) {
            return slots;
        }
        for (int i = 0; i < tankCount; i++) {
            String key = FLUID_NBT_KEY + "_" + i;
            if (tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                slots[i] = loadPositiveFluid(tag.getCompoundTag(key));
            }
        }
        if (!hasLegacyItemFluid(tag)) {
            return slots;
        }
        FluidStack legacy = loadPositiveFluid(tag.getCompoundTag(FLUID_NBT_KEY));
        if (legacy == null) {
            return slots;
        }
        int remaining = legacy.amount;
        for (int i = 0; i < tankCount && remaining > 0; i++) {
            FluidStack existing = slots[i];
            if (existing != null && existing.isFluidEqual(legacy)) {
                FluidStack lock = loadLockedSlotFluid(tag, i);
                if (lock == null || legacy.isFluidEqual(lock)) {
                    int add = Math.min(remaining, Math.max(0, slotCapacity - existing.amount));
                    if (add > 0) {
                        existing.amount += add;
                        remaining -= add;
                    }
                }
            }
        }
        for (int i = 0; i < tankCount && remaining > 0; i++) {
            if (slots[i] == null) {
                FluidStack lock = loadLockedSlotFluid(tag, i);
                if (lock != null && legacy.isFluidEqual(lock)) {
                    int add = Math.min(remaining, slotCapacity);
                    if (add > 0) {
                        slots[i] = new FluidStack(legacy, add);
                        remaining -= add;
                    }
                }
            }
        }
        for (int i = 0; i < tankCount && remaining > 0; i++) {
            if (slots[i] == null && loadLockedSlotFluid(tag, i) == null) {
                int add = Math.min(remaining, slotCapacity);
                if (add > 0) {
                    slots[i] = new FluidStack(legacy, add);
                    if (populatedFromLegacyOut != null && i < populatedFromLegacyOut.length) {
                        populatedFromLegacyOut[i] = true;
                    }
                    remaining -= add;
                }
            }
        }
        if (remaining > 0 && residualOut != null && residualOut.length > 0) {
            residualOut[0] = new FluidStack(legacy, remaining);
        }
        return slots;
    }

    @Override
    public void initFromItemStackData(NBTTagCompound tag) {
        super.initFromItemStackData(tag);

        if (tag.getBoolean(IS_VOIDING) || tag.getBoolean("IsPartialVoiding")) {
            if (getWorld() != null) {
                setVoiding(true);
            } else {
                this.voiding = true;
            }
        }

        this.lockedFluids = new FluidStack[TANK_COUNT];
        this.locked = tag.getBoolean(IS_LOCKED);
        for (int i = 0; i < TANK_COUNT; i++) {
            String key = LOCKED_FLUID_PREFIX + i;
            if (tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                this.lockedFluids[i] = GTUtility.copy(1, FluidStack.loadFluidStackFromNBT(tag.getCompoundTag(key)));
            }
        }

        FluidStack[] residual = new FluidStack[1];
        boolean[] populatedFromLegacy = new boolean[TANK_COUNT];
        FluidStack[] resolved = resolveEffectiveItemFluids(
                tag, maxFluidCapacity, TANK_COUNT, residual, populatedFromLegacy);
        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            FluidStack loaded = resolved[i];
            if (tank != null && loaded != null && loaded.amount > 0) {
                tank.setFluid(loaded);
                if (this.locked && populatedFromLegacy[i] && this.lockedFluids[i] == null) {
                    this.lockedFluids[i] = GTUtility.copy(1, loaded);
                }
            }
        }
        this.legacyResidualFluid = residual[0] != null && residual[0].amount > 0 ? residual[0].copy() : null;
        if (this.legacyResidualFluid != null) {
            GTLog.logger.error("Quantum multi-tank item had {} L of unabsorbable legacy fluid {} upon placement at {}",
                    this.legacyResidualFluid.amount, this.legacyResidualFluid.getFluid().getName(), getPos());
            if (getWorld() != null && !getWorld().isRemote) {
                markDirty();
            }
        }
    }

    @Override
    public void writeItemStackData(NBTTagCompound tag) {
        super.writeItemStackData(tag);

        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            if (tank != null) {
                FluidStack stack = getRawFluidAt(tank);
                if (stack != null && stack.amount > 0) {
                    tag.setTag(FLUID_NBT_KEY + "_" + i, stack.writeToNBT(new NBTTagCompound()));
                }
            }
        }
        if (this.legacyResidualFluid != null && this.legacyResidualFluid.amount > 0) {
            tag.setTag(FLUID_NBT_KEY, this.legacyResidualFluid.writeToNBT(new NBTTagCompound()));
        }

        if (this.voiding) {
            tag.setBoolean(IS_VOIDING, true);
        }

        if (this.locked) {
            tag.setBoolean(IS_LOCKED, true);
        }
        for (int i = 0; i < TANK_COUNT; i++) {
            if (this.lockedFluids[i] != null) {
                tag.setTag(LOCKED_FLUID_PREFIX + i, this.lockedFluids[i].writeToNBT(new NBTTagCompound()));
            }
        }
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityQuantumMultiTank(metaTileEntityId, tier, maxFluidCapacity);
    }

    @Override
    protected IItemHandlerModifiable createImportItemHandler() {
        return new FilteredItemHandler(this, 4).setFillPredicate(
                FilteredItemHandler.getCapabilityFilter(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY));
    }

    @Override
    protected IItemHandlerModifiable createExportItemHandler() {
        return new GTItemStackHandler(this, 4);
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        Textures.QUANTUM_STORAGE_RENDERER.renderMachine(renderState, translation,
                ArrayUtils.add(pipeline,
                        new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering()))),
                this);
        Textures.QUANTUM_TANK_OVERLAY.renderSided(EnumFacing.UP, renderState, translation, pipeline);
        if (outputFacing != null) {
            Textures.PIPE_OUT_OVERLAY.renderSided(outputFacing, renderState, translation, pipeline);
            if (isAutoOutputFluids()) {
                Textures.FLUID_OUTPUT_OVERLAY.renderSided(outputFacing, renderState, translation, pipeline);
            }
        }
        renderMultiTankFluids(renderState, translation, pipeline);
        renderIndicatorOverlay(renderState, translation, pipeline);
    }

    protected void renderMultiTankFluids(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        FluidTank[] tanks = new FluidTank[TANK_COUNT];
        for (int i = 0; i < TANK_COUNT; i++) {
            tanks[i] = getTankAt(i);
        }
        QuantumStorageRenderer.renderMultiTankFluids(renderState, translation, pipeline,
                tanks, getWorld(), getPos(), getFrontFacing());
    }

    @Override
    public void renderMetaTileEntity(double x, double y, double z, float partialTicks) {
        long[] amounts = new long[TANK_COUNT];
        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            if (tank != null && tank.getFluid() != null) {
                amounts[i] = tank.getFluid().amount;
            }
        }
        QuantumStorageRenderer.renderMultiTankAmount(x, y, z, getFrontFacing(), amounts);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.VOLTAGE_CASINGS[tier].getParticleSprite(), getPaintingColorForRendering());
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.machine.quantum_tank.tooltip"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.fluid_storage_capacity_mult", 4, maxFluidCapacity));

        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) {
            FluidStack[] residual = new FluidStack[1];
            FluidStack[] resolved = resolveEffectiveItemFluids(tag, maxFluidCapacity, TANK_COUNT, residual);
            for (int i = 0; i < TANK_COUNT; i++) {
                FluidStack fluidStack = resolved[i];
                if (fluidStack != null && fluidStack.amount > 0) {
                    tooltip.add(I18n.format("gregtech.universal.tooltip.fluid_stored",
                            fluidStack.getLocalizedName(), fluidStack.amount));
                }
            }
            if (residual[0] != null && residual[0].amount > 0) {
                tooltip.add(I18n.format("gregtech.universal.tooltip.fluid_stored",
                        residual[0].getLocalizedName(), residual[0].amount));
            }
            if (tag.getBoolean(IS_VOIDING) || tag.getBoolean("IsPartialVoiding")) {
                tooltip.add(I18n.format("gregtech.machine.quantum_tank.tooltip.voiding_enabled"));
            }
        }
    }

    @Override
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.auto_output_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        var panel = GTGuis.createPanel(this, 176, 166 + 2 * 18);
        createWidgets(panel, guiSyncManager);
        return panel.padding(4)
                .child(IKey.lang(getMetaFullName()).asWidget())
                .child(createQuantumIO(importItems, exportItems))
                .child(createQuantumButtonRow())
                .child(createConnectionButton()
                        .right(9)
                        .top(18 + 45 + 2 * 18))
                .child(SlotGroupWidget.playerInventory(false)
                        .left(7)
                        .bottom(7));
    }

    public ParentWidget<?> createQuantumIO(IItemHandlerModifiable importHandler,
                                           IItemHandlerModifiable exportHandler) {
        return Flow.row()
                .pos(79, 18 + 45 + 2 * 18)
                .coverChildren()
                .child(new ItemSlot()
                        .background(GTGuiTextures.SLOT, GTGuiTextures.IN_SLOT_OVERLAY)
                        .slot(new ModularSlot(importHandler, 0)
                                .accessibility(true, true)
                                .singletonSlotGroup(200))
                        .marginRight(18))
                .child(new ItemSlot()
                        .background(GTGuiTextures.SLOT, GTGuiTextures.OUT_SLOT_OVERLAY)
                        .slot(new ModularSlot(exportHandler, 0)
                                .accessibility(false, true)));
    }

    public Flow createQuantumButtonRow() {
        boolean isFluid = getType() == Type.FLUID;

        return Flow.row()
                .coverChildren()
                .pos(7, 63 + 2 * 18)
                // fluid
                .childIf(isFluid, () -> new ToggleButton()
                        .overlay(GTGuiTextures.BUTTON_FLUID_OUTPUT)
                        .addTooltip(true, IKey.lang("gregtech.gui.fluid_auto_output.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.fluid_auto_output.tooltip.disabled"))
                        .value(new BooleanSyncValue(this::isAutoOutputFluids, this::setAutoOutput)))
                .childIf(isFluid, () -> new ToggleButton()
                        .overlay(GTGuiTextures.FLUID_LOCK_OVERLAY)
                        .addTooltip(true, IKey.lang("gregtech.gui.fluid_lock.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.fluid_lock.tooltip.disabled"))
                        .value(new BooleanSyncValue(this::isLocked, this::setLocked)))
                .childIf(isFluid, () -> new ToggleButton()
                        .addTooltip(true, IKey.lang("gregtech.gui.fluid_voiding.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.fluid_voiding.tooltip.disabled"))
                        .overlay(isFluid ? GTGuiTextures.FLUID_VOID_OVERLAY : GTGuiTextures.ITEM_VOID_OVERLAY)
                        .value(new BooleanSyncValue(this::isVoiding, this::setVoiding)))
                // item
                .childIf(!isFluid, () -> new ToggleButton()
                        .overlay(GTGuiTextures.BUTTON_ITEM_OUTPUT)
                        .addTooltip(true, IKey.lang("gregtech.gui.item_auto_output.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.item_auto_output.tooltip.disabled"))
                        .value(new BooleanSyncValue(this::isAutoOutputItems, this::setAutoOutput)))
                .childIf(!isFluid, () -> new ToggleButton()
                        .overlay(GTGuiTextures.FLUID_LOCK_OVERLAY)
                        .addTooltip(true, IKey.lang("gregtech.gui.item_lock.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.item_lock.tooltip.disabled"))
                        .value(new BooleanSyncValue(this::isLocked, this::setLocked)))
                .childIf(!isFluid, () -> new ToggleButton()
                        .addTooltip(true, IKey.lang("gregtech.gui.item_voiding.tooltip.enabled"))
                        .addTooltip(false, IKey.lang("gregtech.gui.item_voiding.tooltip.disabled"))
                        .overlay(isFluid ? GTGuiTextures.FLUID_VOID_OVERLAY : GTGuiTextures.ITEM_VOID_OVERLAY)
                        .value(new BooleanSyncValue(this::isVoiding, this::setVoiding)));
    }

    @Override
    protected void createWidgets(ModularPanel mainPanel, PanelSyncManager syncManager) {
        mainPanel.child(
                Flow.column()
                        .background(GTGuiTextures.DISPLAY)
                        .padding(4)
                        .height(46 + 2 * 18)
                        .top(16));

        for (int i = 0; i < TANK_COUNT; i++) {
            final int slotIndex = i;
            FluidTank tank = getTankAt(slotIndex);
            GTFluidSyncHandler fluidSyncHandler = GTFluidSlot.sync(tank);

            mainPanel.child(new ScrollingTextWidget(IKey.dynamic(() -> {
                FluidStack fluid = fluidSyncHandler.getFluid();
                if (fluid == null) {
                    return String.valueOf(IKey.str("空流体 0L"));
                } else {
                    String amount = TextFormattingUtil.formatNumbers(fluid.amount);
                    return String.valueOf(IKey.lang(fluidSyncHandler.getFluidLocalizedName() + " " + amount + "L"));
                }
            }))
                    .animator(new Animator().curve(Interpolation.SINE_INOUT))
                    .alignment(Alignment.CenterLeft)
                    .color(Color.WHITE.main)
                    .pos(10, 20 + i * 18)
                    .widthRel(0.75f)
                    .height(20)
                    .marginBottom(2));

            mainPanel.child(new GTFluidSlot()
                    .pos(148, 20 + i * 18)
                    .syncHandler(fluidSyncHandler
                            .accessibility(true, false)
                            .handleLocking(
                                    () -> lockedFluids[slotIndex],
                                    fluidStack -> setSlotLockedFluid(slotIndex, fluidStack),
                                    locked -> setSlotLocked(slotIndex, locked),
                                    () -> isSlotLocked(slotIndex)

                            )
                            .showAmount(false, false)
                    ));
        }

    }

    @Override
    protected void setLocked(boolean locked) {
        if (locked == this.isLocked()) return;
        if (getWorld() != null) {
            super.setLocked(locked);
        } else {
            this.locked = locked;
        }
        if (locked) {
            for (int i = 0; i < TANK_COUNT; i++) {
                FluidTank tank = getTankAt(i);
                FluidStack fluid = tank instanceof QuantumFluidTank quantumTank ?
                        quantumTank.getFluidUnchecked() :
                        (tank != null ? tank.getFluid() : null);
                if (fluid != null && fluid.amount > 0) {
                    this.lockedFluids[i] = GTUtility.copy(1, fluid);
                }
            }
        } else {
            Arrays.fill(this.lockedFluids, null);
            tryAbsorbLegacyResidual();
        }
    }

    private void setSlotLockedFluid(int slotIndex, @Nullable FluidStack fluidStack) {
        if (lockedFluids == null || slotIndex < 0 || slotIndex >= lockedFluids.length) {
            return;
        }
        FluidStack normalized = GTUtility.copy(1, fluidStack);
        FluidStack previous = this.lockedFluids[slotIndex];
        this.lockedFluids[slotIndex] = normalized;
        tryAbsorbLegacyResidual();
        if (!GTUtility.areFluidStacksEqual(previous, normalized) && getWorld() != null && !getWorld().isRemote) {
            markDirty();
        }
    }

    private void tryAbsorbLegacyResidual() {
        if (this.legacyResidualFluid == null || this.legacyResidualFluid.amount <= 0) {
            this.legacyResidualFluid = null;
            return;
        }
        if (getWorld() != null && getWorld().isRemote) {
            return;
        }
        boolean absorbed = false;
        for (int i = 0; i < TANK_COUNT && this.legacyResidualFluid.amount > 0; i++) {
            FluidTank tank = getTankAt(i);
            FluidStack existing = getRawFluidAt(tank);
            if (tank != null && existing != null && existing.amount > 0 &&
                    existing.isFluidEqual(this.legacyResidualFluid)) {
                FluidStack lock = this.lockedFluids != null ? this.lockedFluids[i] : null;
                if (lock == null || this.legacyResidualFluid.isFluidEqual(lock)) {
                    int add = Math.min(this.legacyResidualFluid.amount,
                            Math.max(0, tank.getCapacity() - existing.amount));
                    if (add > 0) {
                        existing.amount += add;
                        this.legacyResidualFluid.amount -= add;
                        absorbed = true;
                    }
                }
            }
        }
        for (int i = 0; i < TANK_COUNT && this.legacyResidualFluid.amount > 0; i++) {
            FluidTank tank = getTankAt(i);
            FluidStack existing = getRawFluidAt(tank);
            if (tank != null && (existing == null || existing.amount <= 0)) {
                FluidStack lock = this.lockedFluids != null ? this.lockedFluids[i] : null;
                if (lock != null && this.legacyResidualFluid.isFluidEqual(lock)) {
                    int add = Math.min(this.legacyResidualFluid.amount, tank.getCapacity());
                    if (add > 0) {
                        tank.setFluid(new FluidStack(this.legacyResidualFluid, add));
                        this.legacyResidualFluid.amount -= add;
                        absorbed = true;
                    }
                }
            }
        }
        for (int i = 0; i < TANK_COUNT && this.legacyResidualFluid.amount > 0; i++) {
            FluidTank tank = getTankAt(i);
            FluidStack existing = getRawFluidAt(tank);
            if (tank != null && (existing == null || existing.amount <= 0)) {
                FluidStack lock = this.lockedFluids != null ? this.lockedFluids[i] : null;
                if (lock == null) {
                    int add = Math.min(this.legacyResidualFluid.amount, tank.getCapacity());
                    if (add > 0) {
                        FluidStack filled = new FluidStack(this.legacyResidualFluid, add);
                        tank.setFluid(filled);
                        if (this.locked && this.lockedFluids != null) {
                            this.lockedFluids[i] = GTUtility.copy(1, filled);
                        }
                        this.legacyResidualFluid.amount -= add;
                        absorbed = true;
                    }
                }
            }
        }
        if (this.legacyResidualFluid.amount <= 0) {
            this.legacyResidualFluid = null;
        }
        if (absorbed && getWorld() != null && !getWorld().isRemote) {
            markDirty();
        }
    }

    @Nullable
    private static FluidStack getRawFluidAt(@Nullable FluidTank tank) {
        if (tank == null) {
            return null;
        }
        return tank instanceof QuantumFluidTank quantumTank ? quantumTank.getFluidUnchecked() : tank.getFluid();
    }

    protected void setSlotLocked(int slotIndex, boolean locked) {
        if (lockedFluids == null || slotIndex < 0 || slotIndex >= lockedFluids.length) {
            return;
        }
        if (locked == isSlotLocked(slotIndex)) return;
        FluidTank tank = getTankAt(slotIndex);
        FluidStack current = tank instanceof QuantumFluidTank quantumTank ?
                quantumTank.getFluidUnchecked() :
                (tank != null ? tank.getFluid() : null);
        setSlotLockedFluid(slotIndex, locked ? current : null);
    }

    protected boolean isSlotLocked(int slotIndex) {
        return lockedFluids != null && slotIndex >= 0 && slotIndex < lockedFluids.length &&
                lockedFluids[slotIndex] != null;
    }

    @Override
    public void receiveCustomData(int dataId, @NotNull PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == UPDATE_FLUID) {
            try {
                int slotIndex = buf.readInt();
                if (slotIndex < 0 || slotIndex >= TANK_COUNT) {
                    int remaining = buf.readableBytes();
                    GTLog.logger.error(
                            "Invalid fluid update slot {} ({} unread bytes) for quantum multi-tank at {}",
                            slotIndex, remaining, getPos());
                    // Drain only this isolated invalid entry so truncated and full payloads never trip checkData.
                    if (remaining > 0) {
                        buf.skipBytes(remaining);
                    }
                    return;
                }
                FluidTank tank = getTankAt(slotIndex);
                FluidStack loaded = FluidStack.loadFluidStackFromNBT(buf.readCompoundTag());
                if (tank != null) {
                    tank.setFluid(loaded != null && loaded.amount > 0 ? loaded : null);
                }
                scheduleRenderUpdate();
            } catch (IOException e) {
                GTLog.logger.error("Failed to load fluid from NBT in a quantum multi-tank at {}", this.getPos(), e);
            }
        } else if (dataId == UPDATE_FLUID_AMOUNT) {
            int slotIndex = buf.readInt();
            int amount = buf.readInt();
            boolean updateRendering = buf.readBoolean();
            if (slotIndex < 0 || slotIndex >= TANK_COUNT || amount < 0) {
                GTLog.logger.error("Invalid fluid amount {} for slot {} in quantum multi-tank at {}",
                        amount, slotIndex, getPos());
                return;
            }
            FluidTank tank = getTankAt(slotIndex);
            if (tank != null) {
                FluidStack stack = tank.getFluid();
                if (stack != null) {
                    if (amount == 0) {
                        tank.setFluid(null);
                    } else {
                        stack.amount = Math.min(amount, tank.getCapacity());
                    }
                    if (updateRendering) {
                        scheduleRenderUpdate();
                    }
                }
            }
        }
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return super.isValidFrontFacing(facing) && facing != outputFacing;
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            FluidStack fluid = tank != null ? tank.getFluid() : null;
            writeSyncFluid(buf, fluid);
            writeSyncFluid(buf, this.lockedFluids[i]);
        }
    }

    @Override
    public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
        super.receiveInitialSyncData(buf);

        if (this.frontFacing == EnumFacing.UP) {
            if (this.outputFacing != EnumFacing.DOWN) {
                this.frontFacing = this.outputFacing.getOpposite();
            } else {
                this.frontFacing = EnumFacing.NORTH;
            }
        }

        this.lockedFluids = new FluidStack[TANK_COUNT];
        for (int i = 0; i < TANK_COUNT; i++) {
            FluidTank tank = getTankAt(i);
            if (tank != null) {
                tank.setFluid(readSyncFluid(buf));
            } else {
                readSyncFluid(buf);
            }
            this.lockedFluids[i] = readSyncFluid(buf);
        }
    }

    private static void writeSyncFluid(@NotNull PacketBuffer buf, @Nullable FluidStack fluid) {
        buf.writeBoolean(fluid == null);
        if (fluid != null) {
            buf.writeCompoundTag(fluid.writeToNBT(new NBTTagCompound()));
        }
    }

    @Nullable
    private static FluidStack readSyncFluid(@NotNull PacketBuffer buf) {
        if (buf.readBoolean()) {
            return null;
        }
        try {
            return FluidStack.loadFluidStackFromNBT(buf.readCompoundTag());
        } catch (IOException e) {
            GTLog.logger.error("Failed to read sync fluid in quantum multi-tank", e);
            return null;
        }
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE) {
            if (side == getOutputFacing()) {
                return GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE.cast(this);
            }
            return null;
        } else if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            if (!isQuantumOnline()) return null;
            IFluidHandler fluidHandler = (side == getOutputFacing() && !isAllowInputFromOutputSideFluids()) ?
                    outputFluidInventory : fluidInventory;
            if (fluidHandler.getTankProperties().length > 0) {
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(fluidHandler);
            }
            return null;
        }
        return super.getCapability(capability, side);
    }

    @Override
    public ICapabilityProvider initItemStackCapabilities(ItemStack itemStack) {
        return new MultiTankFluidHandlerItemStack(itemStack, maxFluidCapacity, TANK_COUNT);
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                 CuboidRayTraceResult hitResult) {
        if (!playerIn.isSneaking()) {
            if (getOutputFacing() == facing || getFrontFacing() == facing) {
                return false;
            }
            if (!getWorld().isRemote) {
                setOutputFacing(facing);
            }
            return true;
        }
        return super.onWrenchClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public boolean onScrewdriverClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                      CuboidRayTraceResult hitResult) {
        EnumFacing hitFacing = CoverRayTracer.determineGridSideHit(hitResult);
        if (facing == getOutputFacing() || (hitFacing == getOutputFacing() && playerIn.isSneaking())) {
            if (!getWorld().isRemote) {
                if (isAllowInputFromOutputSideFluids()) {
                    setAllowInputFromOutputSide(false);
                    playerIn.sendStatusMessage(
                            new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.disallow"),
                            true);
                } else {
                    setAllowInputFromOutputSide(true);
                    playerIn.sendStatusMessage(
                            new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.allow"), true);
                }
            }
            return true;
        }
        return super.onScrewdriverClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public ItemStack getPickItem(EntityPlayer player) {
        if (!player.isCreative()) return super.getPickItem(player);

        ItemStack baseItemStack = getStackForm();
        NBTTagCompound tag = new NBTTagCompound();
        this.writeItemStackData(tag);
        if (!tag.isEmpty()) {
            baseItemStack.setTagCompound(tag);
        }
        return baseItemStack;
    }

    @Override
    public boolean needsSneakToRotate() {
        return true;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(getPos());
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    public int getTankSize() {
        return maxFluidCapacity;
    }

    public int getTankCount() {
        return TANK_COUNT;
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        if (playerIn.getHeldItem(hand).hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return getWorld().isRemote ||
                    (!playerIn.isSneaking() && FluidUtil.interactWithFluidHandler(playerIn, hand, fluidTanks));
        }
        return super.onRightClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public Type getType() {
        return Type.FLUID;
    }

    @Override
    public FluidTankList getTypeValue() {
        return fluidTanks;
    }

    private class QuantumFluidTank extends FluidTank implements IFilteredFluidContainer, IFilter<FluidStack> {

        private final int slotIndex;

        public QuantumFluidTank(int capacity, int slotIndex) {
            super(capacity);
            this.slotIndex = slotIndex;
        }

        @Nullable
        FluidStack getFluidUnchecked() {
            return super.getFluid();
        }

        @Nullable
        @Override
        public FluidStack getFluid() {
            return isQuantumOnline() ? super.getFluid() : null;
        }

        @Override
        public int getFluidAmount() {
            return isQuantumOnline() ? super.getFluidAmount() : 0;
        }

        @Override
        public boolean canFill() {
            return isQuantumOnline() && super.canFill();
        }

        @Override
        public boolean canDrain() {
            return isQuantumOnline() && super.canDrain();
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return isQuantumOnline() ? super.getTankProperties() : EMPTY_TANK_PROPERTIES;
        }

        @Override
        public int fillInternal(FluidStack resource, boolean doFill) {
            if (!isQuantumOnline() || resource == null || resource.amount <= 0) {
                return 0;
            }
            // 检查是否锁定且流体不匹配
            if (lockedFluids[slotIndex] != null && !resource.isFluidEqual(lockedFluids[slotIndex])) {
                return 0;
            }

            int accepted = super.fillInternal(resource, doFill);
            if (accepted == 0 && (!voiding || !resource.isFluidEqual(getFluid()))) {
                return 0;
            }

            boolean dirty = doFill && accepted > 0;
            if (doFill && locked && lockedFluids[slotIndex] == null) {
                lockedFluids[slotIndex] = GTUtility.copy(1, resource);
                dirty = true;
            }

            if (dirty && getWorld() != null && !getWorld().isRemote) {
                markDirty();
            }

            return voiding ? resource.amount : accepted;
        }

        @Nullable
        @Override
        public FluidStack drainInternal(FluidStack resource, boolean doDrain) {
            if (!isQuantumOnline()) {
                return null;
            }
            return super.drainInternal(resource, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drainInternal(int maxDrain, boolean doDrain) {
            if (!isQuantumOnline()) {
                return null;
            }
            FluidStack drained = super.drainInternal(maxDrain, doDrain);
            if (doDrain && drained != null && drained.amount > 0) {
                tryAbsorbLegacyResidual();
                if (getWorld() != null && !getWorld().isRemote) {
                    markDirty();
                }
            }
            return drained;
        }

        @Override
        public boolean canFillFluidType(FluidStack fluid) {
            return isQuantumOnline() && test(fluid);
        }

        @Override
        public IFilter<FluidStack> getFilter() {
            return this;
        }

        @Override
        public boolean test(@NotNull FluidStack fluidStack) {
            return lockedFluids[slotIndex] == null || fluidStack.isFluidEqual(lockedFluids[slotIndex]);
        }

        @Override
        public int getPriority() {
            return lockedFluids[slotIndex] == null ? IFilter.noPriority() : IFilter.whitelistPriority(1);
        }
    }

    static final class MultiTankFluidHandlerItemStack implements IFluidHandlerItem, ICapabilityProvider {

        @NotNull
        private final ItemStack container;
        private final int slotCapacity;
        private final int tankCount;
        @Nullable
        private IFluidTankProperties[] properties;

        MultiTankFluidHandlerItemStack(@NotNull ItemStack container, int slotCapacity, int tankCount) {
            Preconditions.checkNotNull(container, "container");
            Preconditions.checkArgument(slotCapacity > 0, "slotCapacity must be positive");
            Preconditions.checkArgument(tankCount > 0, "tankCount must be positive");
            this.container = container;
            this.slotCapacity = slotCapacity;
            this.tankCount = tankCount;
        }

        @NotNull
        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Nullable
        private FluidStack getFluidInSlot(int slot) {
            NBTTagCompound tag = container.getTagCompound();
            if (tag == null) {
                return null;
            }
            if (hasLegacyItemFluid(tag)) {
                return resolveEffectiveItemFluids(tag, slotCapacity, tankCount, null)[slot];
            }
            String key = FLUID_NBT_KEY + "_" + slot;
            if (!tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                return null;
            }
            return loadPositiveFluid(tag.getCompoundTag(key));
        }

        private void materializeLegacyFluid() {
            NBTTagCompound tag = container.getTagCompound();
            if (!hasLegacyItemFluid(tag)) {
                return;
            }
            FluidStack[] residual = new FluidStack[1];
            boolean[] populatedFromLegacy = new boolean[tankCount];
            FluidStack[] resolved = resolveEffectiveItemFluids(
                    tag, slotCapacity, tankCount, residual, populatedFromLegacy);
            for (int i = 0; i < tankCount; i++) {
                setFluidInSlot(i, resolved[i]);
                if (resolved[i] != null && populatedFromLegacy[i]) {
                    autoLockSlotIfNeeded(i, resolved[i]);
                }
            }
            writeFluidTag(FLUID_NBT_KEY, residual[0]);
        }

        @Nullable
        private FluidStack getLockedFluidInSlot(int slot) {
            NBTTagCompound tag = container.getTagCompound();
            String key = LOCKED_FLUID_PREFIX + slot;
            if (tag == null || !tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                return null;
            }
            FluidStack loaded = FluidStack.loadFluidStackFromNBT(tag.getCompoundTag(key));
            return loaded != null && loaded.getFluid() != null ? loaded : null;
        }

        private boolean canFillSlot(int slot, @NotNull FluidStack resource) {
            FluidStack lock = getLockedFluidInSlot(slot);
            return lock == null || resource.isFluidEqual(lock);
        }

        private boolean isGloballyLocked() {
            NBTTagCompound tag = container.getTagCompound();
            return tag != null && tag.getBoolean(IS_LOCKED);
        }

        private void writeFluidTag(@NotNull String key, @Nullable FluidStack fluid) {
            NBTTagCompound tag = container.getTagCompound();
            if (fluid == null || fluid.amount <= 0) {
                if (tag != null) {
                    tag.removeTag(key);
                    if (tag.isEmpty()) {
                        container.setTagCompound(null);
                    }
                }
                return;
            }
            if (tag == null) {
                tag = new NBTTagCompound();
                container.setTagCompound(tag);
            }
            tag.setTag(key, fluid.writeToNBT(new NBTTagCompound()));
        }

        private void setFluidInSlot(int slot, @Nullable FluidStack fluid) {
            writeFluidTag(FLUID_NBT_KEY + "_" + slot, fluid);
        }

        private void setLockedFluidInSlot(int slot, @Nullable FluidStack fluid) {
            writeFluidTag(LOCKED_FLUID_PREFIX + slot, GTUtility.copy(1, fluid));
        }

        private void autoLockSlotIfNeeded(int slot, @NotNull FluidStack resource) {
            if (isGloballyLocked() && getLockedFluidInSlot(slot) == null) {
                setLockedFluidInSlot(slot, resource);
            }
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            if (properties == null) {
                properties = new IFluidTankProperties[tankCount];
                for (int i = 0; i < tankCount; i++) {
                    properties[i] = new SlotTankProperties(i);
                }
            }
            NBTTagCompound tag = container.getTagCompound();
            if (hasLegacyItemFluid(tag)) {
                FluidStack[] residual = new FluidStack[1];
                resolveEffectiveItemFluids(tag, slotCapacity, tankCount, residual);
                if (residual[0] != null) {
                    IFluidTankProperties[] withResidual = Arrays.copyOf(properties, tankCount + 1);
                    withResidual[tankCount] = new ResidualTankProperties(residual[0]);
                    return withResidual;
                }
            }
            return properties;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            if (container.getCount() != 1 || resource == null || resource.getFluid() == null || resource.amount <= 0) {
                return 0;
            }

            int remaining = resource.amount;
            int totalFilled = 0;
            boolean foundMatching = false;

            for (int i = 0; i < tankCount; i++) {
                FluidStack existing = getFluidInSlot(i);
                if (existing != null && existing.isFluidEqual(resource)) {
                    foundMatching = true;
                    if (canFillSlot(i, resource)) {
                        int space = Math.max(0, slotCapacity - existing.amount);
                        int toFill = Math.min(space, remaining);
                        if (toFill > 0) {
                            if (doFill) {
                                materializeLegacyFluid();
                                existing.amount += toFill;
                                setFluidInSlot(i, existing);
                                autoLockSlotIfNeeded(i, resource);
                            }
                            totalFilled += toFill;
                            remaining -= toFill;
                            if (remaining <= 0) {
                                return totalFilled;
                            }
                        }
                    }
                }
            }

            if (foundMatching) {
                return totalFilled;
            }

            int lockedMatchSlot = -1;
            int unlockedEmptySlot = -1;
            for (int i = 0; i < tankCount; i++) {
                if (getFluidInSlot(i) != null) {
                    continue;
                }
                FluidStack lock = getLockedFluidInSlot(i);
                if (lock != null) {
                    if (lockedMatchSlot == -1 && resource.isFluidEqual(lock)) {
                        lockedMatchSlot = i;
                    }
                } else if (unlockedEmptySlot == -1) {
                    unlockedEmptySlot = i;
                }
            }

            int targetSlot = lockedMatchSlot != -1 ? lockedMatchSlot : unlockedEmptySlot;
            if (targetSlot == -1) {
                return 0;
            }

            int toFill = Math.min(slotCapacity, resource.amount);
            if (doFill && toFill > 0) {
                materializeLegacyFluid();
                setFluidInSlot(targetSlot, new FluidStack(resource, toFill));
                autoLockSlotIfNeeded(targetSlot, resource);
            }
            return toFill;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            if (resource == null || resource.getFluid() == null) {
                return null;
            }
            return drainMatching(resource, resource.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return drainMatching(null, maxDrain, doDrain);
        }

        @Nullable
        private FluidStack drainMatching(@Nullable FluidStack targetFluid, int maxDrain, boolean doDrain) {
            if (container.getCount() != 1 || maxDrain <= 0) {
                return null;
            }
            int remaining = maxDrain;
            FluidStack totalDrained = null;
            boolean materialized = false;
            for (int i = 0; i < tankCount; i++) {
                FluidStack existing = getFluidInSlot(i);
                if (existing == null) {
                    continue;
                }
                FluidStack matchTarget = totalDrained != null ? totalDrained : targetFluid;
                if (matchTarget != null && !matchTarget.isFluidEqual(existing)) {
                    continue;
                }
                int toDrain = Math.min(existing.amount, remaining);
                if (toDrain <= 0) {
                    continue;
                }
                if (doDrain) {
                    if (!materialized) {
                        materializeLegacyFluid();
                        materialized = true;
                    }
                    if (toDrain >= existing.amount) {
                        setFluidInSlot(i, null);
                    } else {
                        existing.amount -= toDrain;
                        setFluidInSlot(i, existing);
                    }
                }
                if (totalDrained == null) {
                    totalDrained = new FluidStack(existing, toDrain);
                } else {
                    totalDrained.amount += toDrain;
                }
                remaining -= toDrain;
                if (remaining <= 0) {
                    break;
                }
            }
            if (remaining > 0 && hasLegacyItemFluid(container.getTagCompound())) {
                FluidStack residualFluid;
                if (materialized) {
                    residualFluid = loadPositiveFluid(container.getTagCompound().getCompoundTag(FLUID_NBT_KEY));
                } else {
                    FluidStack[] residual = new FluidStack[1];
                    resolveEffectiveItemFluids(container.getTagCompound(), slotCapacity, tankCount, residual);
                    residualFluid = residual[0];
                }
                FluidStack matchTarget = totalDrained != null ? totalDrained : targetFluid;
                if (residualFluid != null && (matchTarget == null || matchTarget.isFluidEqual(residualFluid))) {
                    int toDrain = Math.min(residualFluid.amount, remaining);
                    if (toDrain > 0) {
                        if (doDrain) {
                            if (!materialized) {
                                materializeLegacyFluid();
                            }
                            if (toDrain >= residualFluid.amount) {
                                writeFluidTag(FLUID_NBT_KEY, null);
                            } else {
                                residualFluid.amount -= toDrain;
                                writeFluidTag(FLUID_NBT_KEY, residualFluid);
                            }
                        }
                        if (totalDrained == null) {
                            totalDrained = new FluidStack(residualFluid, toDrain);
                        } else {
                            totalDrained.amount += toDrain;
                        }
                    }
                }
            }
            return totalDrained;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        }

        @SuppressWarnings("unchecked")
        @Nullable
        @Override
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) this : null;
        }

        private final class SlotTankProperties implements IFluidTankProperties {

            private final int slot;

            private SlotTankProperties(int slot) {
                this.slot = slot;
            }

            @Nullable
            @Override
            public FluidStack getContents() {
                return getFluidInSlot(slot);
            }

            @Override
            public int getCapacity() {
                return slotCapacity;
            }

            @Override
            public boolean canFill() {
                return true;
            }

            @Override
            public boolean canDrain() {
                return true;
            }

            @Override
            public boolean canFillFluidType(FluidStack fluidStack) {
                return fluidStack != null && fluidStack.getFluid() != null && canFillSlot(slot, fluidStack);
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluidStack) {
                return true;
            }
        }

        private final class ResidualTankProperties implements IFluidTankProperties {

            private final FluidStack residual;

            private ResidualTankProperties(FluidStack residual) {
                this.residual = residual;
            }

            @Nullable
            @Override
            public FluidStack getContents() {
                return residual.copy();
            }

            @Override
            public int getCapacity() {
                return Math.max(slotCapacity, residual.amount);
            }

            @Override
            public boolean canFill() {
                return false;
            }

            @Override
            public boolean canDrain() {
                return true;
            }

            @Override
            public boolean canFillFluidType(FluidStack fluidStack) {
                return false;
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluidStack) {
                return fluidStack != null && fluidStack.isFluidEqual(residual);
            }
        }
    }
}
