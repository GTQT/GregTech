package gregtech.common.metatileentities.steam.boiler;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.CommonFluidFilters;
import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.IDataInfoProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuiTheme;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.particle.VanillaParticleEffects;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleSidedCubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.core.sound.GTSoundEvents;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.DoubleSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static gregtech.api.capability.GregtechDataCodes.IS_WORKING;

public abstract class SteamBoiler extends MetaTileEntity implements IDataInfoProvider {

    private static final int FUEL_INTERVAL = 12;
    private static final Pattern STRING_SUBSTITUTION_PATTERN = Pattern.compile("%s", Pattern.LITERAL);

    private static final EnumFacing[] STEAM_PUSH_DIRECTIONS = ArrayUtils.add(EnumFacing.HORIZONTALS, EnumFacing.UP);

    public final TextureArea bronzeSlotBackgroundTexture;

    public final TextureArea slotFurnaceBackground;

    protected final boolean isHighPressure;
    private final ICubeRenderer renderer;
    private final ItemStackHandler containerInventory;
    protected FluidTank waterFluidTank;
    protected FluidTank steamFluidTank;
    private int fuelBurnTimeLeft;
    private int fuelMaxBurnTime;
    private int ignitionPhase;
    private int currentTemperature;
    private boolean hasNoWater;
    private int timeBeforeCoolingDown;
    private boolean isBurning;
    private boolean wasBurningAndNeedsUpdate;

    public SteamBoiler(ResourceLocation metaTileEntityId, boolean isHighPressure, ICubeRenderer renderer) {
        super(metaTileEntityId);
        this.renderer = renderer;
        this.isHighPressure = isHighPressure;
        this.bronzeSlotBackgroundTexture = getGuiTexture("slot_%s");
        this.slotFurnaceBackground = getGuiTexture("slot_%s_furnace_background");
        this.containerInventory = new GTItemStackHandler(this, 2);
    }

    public int getCurrentTemperature() {
        return currentTemperature;
    }

    public boolean isBurning() {
        return isBurning;
    }

    public void setBurning(boolean burning) {
        this.isBurning = burning;
        if (!getWorld().isRemote) {
            markDirty();
            writeCustomData(IS_WORKING, buf -> buf.writeBoolean(burning));
        }
    }

    @Override
    public boolean isActive() {
        return isBurning;
    }

    @SideOnly(Side.CLIENT)
    protected SimpleSidedCubeRenderer getBaseRenderer() {
        if (isHighPressure) {
            return Textures.STEAM_BRICKED_CASING_STEEL;
        } else {
            return Textures.STEAM_BRICKED_CASING_BRONZE;
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(getBaseRenderer().getParticleSprite(), getPaintingColorForRendering());
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        IVertexOperation[] colouredPipeline = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        getBaseRenderer().render(renderState, translation, colouredPipeline);
        renderer.renderOrientedState(renderState, translation, pipeline, getFrontFacing(), isBurning(), true);
    }

    @Override
    public int getDefaultPaintingColor() {
        return 0xFFFFFF;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setInteger("FuelBurnTimeLeft", fuelBurnTimeLeft);
        data.setInteger("FuelMaxBurnTime", fuelMaxBurnTime);
        data.setInteger("CurrentTemperature", currentTemperature);
        data.setBoolean("HasNoWater", hasNoWater);
        data.setTag("ContainerInventory", containerInventory.serializeNBT());
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.fuelBurnTimeLeft = data.getInteger("FuelBurnTimeLeft");
        this.fuelMaxBurnTime = data.getInteger("FuelMaxBurnTime");
        // A reloaded holder has a new tick offset, so only the nominal batch duration is known.
        this.ignitionPhase = 0;
        this.currentTemperature = data.getInteger("CurrentTemperature");
        this.hasNoWater = data.getBoolean("HasNoWater");
        this.containerInventory.deserializeNBT(data.getCompoundTag("ContainerInventory"));
        this.isBurning = fuelBurnTimeLeft > 0;
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeBoolean(isBurning);
        buf.writeVarInt(currentTemperature);
    }

    @Override
    public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.isBurning = buf.readBoolean();
        this.currentTemperature = buf.readVarInt();
    }

    @Override
    public void receiveCustomData(int dataId, @NotNull PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == IS_WORKING) {
            this.isBurning = buf.readBoolean();
            scheduleRenderUpdate();
        }
    }

    public void setFuelMaxBurnTime(int fuelMaxBurnTime) {
        this.fuelMaxBurnTime = fuelMaxBurnTime;
        this.fuelBurnTimeLeft = fuelMaxBurnTime;
        this.ignitionPhase = (int) Math.floorMod(getOffsetTimer(), (long) FUEL_INTERVAL);
        if (!getWorld().isRemote) {
            markDirty();
        }
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote) {
            updateCurrentTemperature();
            if (getOffsetTimer() % 10 == 0) {
                generateSteam();
            }

            GTTransferUtils.fillInternalTankFromFluidContainer(importFluids, containerInventory, 0, 1);

            if (getOffsetTimer() % 5 == 0) {
                pushFluidsIntoNearbyHandlers(STEAM_PUSH_DIRECTIONS);
            }

            if (fuelMaxBurnTime <= 0) {
                tryConsumeNewFuel();
                if (fuelBurnTimeLeft > 0) {
                    if (wasBurningAndNeedsUpdate) {
                        this.wasBurningAndNeedsUpdate = false;
                    } else setBurning(true);
                }
            }

            if (wasBurningAndNeedsUpdate) {
                this.wasBurningAndNeedsUpdate = false;
                setBurning(false);
            }
        }
    }

    void updateCurrentTemperature() {
        if (fuelMaxBurnTime > 0) {
            if (getOffsetTimer() % FUEL_INTERVAL == 0) {
                if ((isHighPressure || fuelBurnTimeLeft % 2 == 0) && currentTemperature < getMaxTemperate())
                    currentTemperature++;
                fuelBurnTimeLeft -= fuelPerInterval();
                if (fuelBurnTimeLeft <= 0) {
                    this.fuelBurnTimeLeft = 0;
                    this.fuelMaxBurnTime = 0;
                    this.timeBeforeCoolingDown = getCooldownInterval();
                    // boiler has no fuel now, so queue burning state update
                    this.wasBurningAndNeedsUpdate = true;
                }
            }
        } else if (timeBeforeCoolingDown == 0) {
            if (currentTemperature > 0) {
                currentTemperature -= getCoolDownRate();
                timeBeforeCoolingDown = getCooldownInterval();
            }
        } else --timeBeforeCoolingDown;
    }

    protected abstract int getBaseSteamOutput();

    /** Returns the current total steam output every 10 ticks. */
    public int getTotalSteamOutput() {
        if (currentTemperature < 100) return 0;
        return (int) (getBaseSteamOutput() * (currentTemperature / (getMaxTemperate() * 1.0)) / 2);
    }

    public boolean hasWater() {
        return !hasNoWater;
    }

    FluidStack getSteam(int amount) {
        return Materials.Steam.getFluid(amount);
    }

    void generateSteam() {
        int space = steamFluidTank.getCapacity() - steamFluidTank.getFluidAmount();
        int output = Math.min(space, getTotalSteamOutput());
        if (output > 0 && waterFluidTank.getFluidAmount() > 0) {
            FluidStack batch = getSteam(output);
            if (steamFluidTank.fill(batch, false) > 0 && waterFluidTank.drain(1, true) != null) {
                steamFluidTank.fill(batch, true);
            }
        }
        this.hasNoWater = waterFluidTank.getFluidAmount() == 0;
    }

    protected abstract void tryConsumeNewFuel();

    protected abstract int getCooldownInterval();

    protected abstract int getCoolDownRate();

    public int getMaxTemperate() {
        return isHighPressure ? 1000 : 500;
    }

    public double getTemperaturePercent() {
        return currentTemperature / (getMaxTemperate() * 1.0);
    }

    private int fuelPerInterval() {
        return isHighPressure ? 2 : 1;
    }

    long fuelDurationTicks(int burnTime) {
        int rate = fuelPerInterval();
        return (burnTime + (long) rate - 1) / rate * FUEL_INTERVAL;
    }

    long getTotalFuelTicks() {
        return fuelMaxBurnTime <= 0 ? 0L : fuelDurationTicks(fuelMaxBurnTime) - ignitionPhase;
    }

    long getRemainingFuelTicks() {
        if (fuelBurnTimeLeft <= 0) return 0L;
        // The holder advances its timer after updating the boiler, before the UI samples it.
        long elapsed = Math.floorMod(getOffsetTimer() - 1L, (long) FUEL_INTERVAL);
        return fuelDurationTicks(fuelBurnTimeLeft) - elapsed;
    }

    public double getFuelLeftPercent() {
        return fuelMaxBurnTime == 0 ? 0.0 : fuelBurnTimeLeft / (fuelMaxBurnTime * 1.0);
    }

    @Override
    protected FluidTankList createImportFluidHandler() {
        this.waterFluidTank = new FilteredFluidHandler(16000).setFilter(CommonFluidFilters.BOILER_FLUID);
        return new FluidTankList(false, waterFluidTank);
    }

    @Override
    protected FluidTankList createExportFluidHandler() {
        this.steamFluidTank = new FluidTank(16000);
        return new FluidTankList(false, steamFluidTank);
    }

    protected TextureArea getGuiTexture(String pathTemplate) {
        String type = isHighPressure ? "steel" : "bronze";
        return TextureArea.fullImage(String.format("textures/gui/steam/%s/%s.png",
                type, STRING_SUBSTITUTION_PATTERN.matcher(pathTemplate).replaceAll(Matcher.quoteReplacement(type))));
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager, UISettings settings) {
        IntSyncValue temp = new IntSyncValue(this::getCurrentTemperature);
        panelSyncManager.syncValue("temperature", temp);
        GTFluidSyncHandler waterSync = GTFluidSlot.sync(waterFluidTank)
                .showAmountOnSlot(false)
                .drawAlwaysFull(false)
                .accessibility(false, false);
        GTFluidSyncHandler steamSync = GTFluidSlot.sync(steamFluidTank)
                .showAmountOnSlot(false)
                .drawAlwaysFull(false)
                .accessibility(false, false);
        return GTGuis.defaultPanel(this)
                .child(IKey.lang(getMetaFullName()).asWidget().pos(5, 5))
                .child(new ProgressWidget()
                        .texture(getEmptyBarDrawable(), GTGuiTextures.PROGRESS_BAR_BOILER_HEAT, 54)
                        .direction(ProgressWidget.Direction.UP)
                        .name("temp")
                        .tooltipAutoUpdate(true)
                        .tooltipBuilder(
                                tooltip -> tooltip.addLine(IKey.lang("gregtech.machine.steam_boiler.heat_tooltip",
                                        temp.getIntValue(), getMaxTemperate())))
                        .value(new DoubleSyncValue(this::getTemperaturePercent))
                        .pos(96, 26)
                        .size(10, 54))
                .child(new GTFluidSlot()
                        .name("water")
                        .background(getEmptyBarDrawable())
                        .syncHandler(waterSync)
                        .tooltipBuilder(tooltip -> appendEmptyTankTooltip(tooltip, waterSync,
                                "gregtech.gui.boiler.water_tank"))
                        .pos(83, 26)
                        .size(10, 54))
                .child(new GTFluidSlot()
                        .name("steam")
                        .background(getEmptyBarDrawable())
                        .syncHandler(steamSync)
                        .tooltipBuilder(tooltip -> appendEmptyTankTooltip(tooltip, steamSync,
                                "gregtech.gui.boiler.steam_tank"))
                        .pos(70, 26)
                        .size(10, 54))
                .child(new ItemSlot()
                        .name("fluid in")
                        .background(getSlotBackground(false))
                        .slot(new ModularSlot(containerInventory, 0)
                                .singletonSlotGroup())
                        .pos(43, 26))
                .child(new ItemSlot()
                        .name("fluid out")
                        .background(getSlotBackground(true))
                        .slot(new ModularSlot(containerInventory, 1)
                                .accessibility(false, true))
                        .pos(43, 62))
                .child(new Widget<>()
                        .pos(43, 44)
                        .size(18)
                        .background(isHighPressure ? GTGuiTextures.CANISTER_OVERLAY_STEEL :
                                GTGuiTextures.CANISTER_OVERLAY_BRONZE))
                .bindPlayerInventory();
    }

    public static void appendEmptyTankTooltip(@NotNull IRichTextBuilder<?> tooltip,
                                              @NotNull GTFluidSyncHandler syncHandler,
                                              @NotNull String titleKey) {
        if (GTUtility.isEmpty(syncHandler.getFluid()) && GTUtility.isEmpty(syncHandler.getLockedFluid())) {
            tooltip.addLine(IKey.lang(titleKey));
            tooltip.addLine(IKey.lang("gregtech.fluid.empty").style(TextFormatting.GRAY));
            tooltip.addLine(IKey.lang("gregtech.fluid.amount", 0, syncHandler.getCapacity()));
        }
    }

    @Override
    public GTGuiTheme getUITheme() {
        return isHighPressure ? GTGuiTheme.STEEL : GTGuiTheme.BRONZE;
    }

    protected UITexture getEmptyBarDrawable() {
        return isHighPressure ? GTGuiTextures.PROGRESS_BAR_BOILER_EMPTY_STEEL :
                GTGuiTextures.PROGRESS_BAR_BOILER_EMPTY_BRONZE;
    }

    protected IDrawable getSlotBackground(boolean output) {
        UITexture base = isHighPressure ? GTGuiTextures.SLOT_STEEL : GTGuiTextures.SLOT_BRONZE;
        UITexture overlay;
        if (isHighPressure)
            overlay = output ? GTGuiTextures.OUT_SLOT_OVERLAY_STEEL : GTGuiTextures.IN_SLOT_OVERLAY_STEEL;
        else overlay = output ? GTGuiTextures.OUT_SLOT_OVERLAY_BRONZE : GTGuiTextures.IN_SLOT_OVERLAY_BRONZE;
        return IDrawable.of(base, overlay);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        tooltip.add(String.format("%s %s",
                I18n.format("gregtech.universal.tooltip.produces_fluid", getBaseSteamOutput() / 20),
                Materials.Steam.getLocalizedName()));
    }

    @Override
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.access_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @Override
    public SoundEvent getSound() {
        return GTSoundEvents.BOILER;
    }

    @Override
    public void clearMachineInventory(@NotNull List<@NotNull ItemStack> itemBuffer) {
        super.clearMachineInventory(itemBuffer);
        clearInventory(itemBuffer, containerInventory);
    }

    @NotNull
    @Override
    public List<ITextComponent> getDataInfo() {
        return Collections.singletonList(new TextComponentTranslation("gregtech.machine.steam_boiler.heat_amount",
                TextFormattingUtil.formatNumbers((int) (this.getTemperaturePercent() * 100))));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void randomDisplayTick() {
        if (this.isActive()) {
            EnumParticleTypes smokeParticle = isHighPressure ? EnumParticleTypes.SMOKE_LARGE :
                    EnumParticleTypes.SMOKE_NORMAL;
            VanillaParticleEffects.defaultFrontEffect(this, smokeParticle, EnumParticleTypes.FLAME);

            if (ConfigHolder.machines.machineSounds && GTValues.RNG.nextDouble() < 0.1) {
                BlockPos pos = getPos();
                getWorld().playSound(pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F,
                        SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 1.0F, 1.0F, false);
            }
        }
    }
}
