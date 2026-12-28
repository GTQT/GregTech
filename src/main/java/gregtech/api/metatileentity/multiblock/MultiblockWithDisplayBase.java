package gregtech.api.metatileentity.multiblock;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IDistinctBusController;
import gregtech.api.capability.IMaintenanceHatch;
import gregtech.api.capability.IMufflerHatch;
import gregtech.api.capability.ISideUI;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.gui.widgets.AdvancedTextWidget;
import gregtech.api.gui.widgets.ImageCycleButtonWidget;
import gregtech.api.gui.widgets.ImageWidget;
import gregtech.api.gui.widgets.IndicatorImageWidget;
import gregtech.api.gui.widgets.ProgressWidget;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIFactory;
import gregtech.api.mui.widget.side.SideOverviewPage;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.ConfigHolder;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.Tuple;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import static gregtech.api.capability.GregtechDataCodes.IS_WORKING;
import static gregtech.api.capability.GregtechDataCodes.STORE_TAPED;

public abstract class MultiblockWithDisplayBase extends MultiblockControllerBase implements IMaintenance,ISideUI {

    private static final String NBT_VOIDING_MODE = "VoidingMode";
    private static final String NBT_VOIDING_ITEMS = "VoidingItems";
    private static final String NBT_VOIDING_FLUIDS = "VoidingFluids";
    private MultiblockUIFactory uiFactory;

    private boolean voidingItems = false;
    private boolean voidingFluids = false;
    private VoidingMode voidingMode;
    private boolean fluidInfSink = false;
    private boolean itemInfSink = false;

    // Held since it is frequently accessed
    private IMaintenanceHatch maintenanceHatch;

    /**
     * Items to recover in a muffler hatch
     */
    protected final List<ItemStack> recoveryItems = new ArrayList<>(
            Collections.singleton(OreDictUnifier.get(OrePrefix.dustTiny, Materials.Ash)));

    private int timeActive;

    /**
     * This value stores whether each of the 5 maintenance problems have been fixed.
     * A value of 0 means the problem is not fixed, else it is fixed
     * Value positions correspond to the following from left to right: 0=Wrench, 1=Screwdriver, 2=Soft Mallet, 3=Hard
     * Hammer, 4=Wire Cutter, 5=Crowbar
     */
    protected byte maintenance_problems;

    /**
     * Flux contamination accumulated while the machine is exposed to a Thaumcraft rift.
     * 0-100. Values at or above 75 lock the machine until it is cleaned.
     */
    protected float fluxContamination;

    // Used for tracking if this is the initial state of the machine, for maintenance hatches which automatically fix
    // initial issues.
    private boolean initialMaintenanceDone;

    // Used for data preservation with Maintenance Hatch
    private boolean storedTaped = false;

    protected List<BlockPos> variantActiveBlocks;
    protected boolean lastActive;

    public MultiblockWithDisplayBase(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
        this.maintenance_problems = 0b000000;
        this.voidingMode = VoidingMode.VOID_NONE;
    }

    @Override
    public byte getMaintenanceProblems() {
        return hasMaintenanceMechanics() ? maintenance_problems : IMaintenance.NO_PROBLEMS;
    }

    @Override
    public void setMaintenance(byte maintenance) {
        this.maintenance_problems = maintenance;
    }

    public float getFluxContamination() {
        return fluxContamination;
    }

    public void setFluxContamination(float fluxContamination) {
        this.fluxContamination = Math.max(0.0F, Math.min(100.0F, fluxContamination));
    }

    public void addFluxContamination(float amount) {
        setFluxContamination(this.fluxContamination + amount);
    }

    public boolean isFluxLocked() {
        return this.fluxContamination >= 75.0F;
    }

    /**
     * 咒波污染造成的能耗惩罚：0% 时 1.0，100% 时 2.0。
     * 只在配方逻辑中乘到 EU/t 上，不改变配方本身。
     */
    public double getFluxContaminationPenalty() {
        return 1.0D + Math.min(1.0D, this.fluxContamination / 100.0D);
    }

    /**
     * 高污染区机器的产出损失：50% 以下不损失，100% 时损失 25%。
     */
    public double getFluxOutputLoss() {
        if (this.fluxContamination <= 50.0F) {
            return 0.0D;
        }
        return 0.25D * Math.min(1.0D, (this.fluxContamination - 50.0D) / 50.0D);
    }

    @Override
    public void causeMaintenanceProblems() {
        IMaintenance.super.causeMaintenanceProblems();
        this.getWorld().playSound(null, this.getPos().getX(), this.getPos().getY(), this.getPos().getZ(),
                this.getBreakdownSound(), SoundCategory.BLOCKS, 1.f, 1.f);
    }

    public boolean hasMufflerMechanics() {
        return false;
    }

    /**
     * Used to calculate whether a maintenance problem should happen based on machine time active
     */
    public void calculateMaintenance() {
        if (!ConfigHolder.machines.enableMaintenance || !hasMaintenanceMechanics() || maintenanceHatch == null)
            return;

        if (maintenanceHatch.isFullAuto()) {
            return;
        }

        if (++timeActive >= 1000 / maintenanceHatch.getTimeMultiplier()) {
            timeActive = 0;
            if (GTValues.RNG.nextInt(6000) == 0) {
                causeMaintenanceProblems();
                maintenanceHatch.setTaped(false);
            }
        }
    }

    /**
     * Configurable Maintenance modifier applied to external effects, like recipe durations.
     * Ranges from 0.9 to 1.1. Lower is a "better" effect than normal, higher is a "worse" effect than normal.
     */
    public double getMaintenanceDurationMultiplier() {
        if (!ConfigHolder.machines.enableMaintenance || !hasMaintenanceMechanics() || maintenanceHatch == null) {
            return 1.0;
        }
        return maintenanceHatch.getDurationMultiplier();
    }
    @Override
    public boolean isStructureObstructed() {
        return isFluxLocked() || (hasMufflerMechanics() && !isMufflerReady());
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        formStructureWithDisplay(formed);
    }

    protected final void formStructureWithDisplay(@NotNull FormedStructureView formed) {
        formStructureWithDisplay(new LinkedList<>(formed.getVariantActiveBlocks()));
    }

    private void formStructureWithDisplay(@NotNull List<BlockPos> variantActiveBlocks) {
        if (this.hasMaintenanceMechanics() && ConfigHolder.machines.enableMaintenance) { // nothing extra if no
            // maintenance
            if (getAbilities(MultiblockAbility.MAINTENANCE_HATCH).isEmpty())
                return;
            maintenanceHatch = getAbilities(MultiblockAbility.MAINTENANCE_HATCH).get(0);
            if (maintenanceHatch.startWithoutProblems() && !initialMaintenanceDone) {
                this.maintenance_problems = (byte) 0b111111;
                this.timeActive = 0;
                this.initialMaintenanceDone = true;
            }
            readMaintenanceData(maintenanceHatch);
            if (storedTaped) {
                maintenanceHatch.setTaped(true);
                storeTaped(false);
            }
        }
        // A valid part swap can re-form a running machine without an activity transition.
        if (lastActive && variantActiveBlocks.isEmpty() &&
                this.variantActiveBlocks != null && !this.variantActiveBlocks.isEmpty()) {
            // Clearing the old casings also clears lastActive on the client. Restore it after that packet.
            replaceVariantBlocksActive(false);
            setLastActive(true);
        }
        this.variantActiveBlocks = variantActiveBlocks;
        replaceVariantBlocksActive(lastActive);
    }

    @Override
    public void update() {
        super.update();
        if (!getWorld().isRemote) {
            boolean state = isActive();
            if (lastActive != state) {
                this.setLastActive(state);
                this.markDirty();
                this.replaceVariantBlocksActive(lastActive);
            }
            if (state) {
                calculateMaintenance();
            }
        }
    }

    public void setLastActive(boolean lastActive) {
        this.lastActive = lastActive;
        this.writeCustomData(IS_WORKING, buf -> buf.writeBoolean(lastActive));
    }

    /**
     * Stores the taped state of the maintenance hatch
     *
     * @param isTaped is whether the maintenance hatch is taped or not
     */
    @Override
    public void storeTaped(boolean isTaped) {
        this.storedTaped = isTaped;
        writeCustomData(STORE_TAPED, buf -> buf.writeBoolean(isTaped));
    }

    /**
     * reads maintenance data from a maintenance hatch
     *
     * @param hatch is the hatch to read the data from
     */
    private void readMaintenanceData(IMaintenanceHatch hatch) {
        if (hatch.hasMaintenanceData()) {
            Tuple<Byte, Integer> data = hatch.readMaintenanceData();
            this.maintenance_problems = data.getFirst();
            this.timeActive = data.getSecond();
        }
    }

    /**
     * @return whether every muffler hatch is present, has a free front face, and is not full
     */
    public boolean isMufflerReady(){
        if (!isStructureFormed() || !hasMufflerMechanics()) {
            return false;
        }
        List<IMufflerHatch> hatches = getAbilities(MultiblockAbility.MUFFLER_HATCH);
        if (hatches.isEmpty()) {
            return false;
        }
        for (IMufflerHatch hatch : hatches) {
            if (!hatch.isFrontFaceFree() || hatch.isMufflerFull()) {
                return false;
            }
        }
        return true;
    }

    public boolean isMufflerFaceFree() {
        if (!isStructureFormed() || !hasMufflerMechanics()) {
            return false;
        }
        List<IMufflerHatch> hatches = getAbilities(MultiblockAbility.MUFFLER_HATCH);
        if (hatches.isEmpty()) {
            return false;
        }
        for (IMufflerHatch hatch : hatches) {
            if (!hatch.isFrontFaceFree()) {
                return false;
            }
        }
        return true;
    }

    public boolean isMufflerEmpty() {
        if (!isStructureFormed() || !hasMufflerMechanics()) {
            return false;
        }
        List<IMufflerHatch> hatches = getAbilities(MultiblockAbility.MUFFLER_HATCH);
        if (hatches.isEmpty()) {
            return false;
        }
        for (IMufflerHatch hatch : hatches) {
            if (hatch.isMufflerFull()) {
                return false;
            }
        }
        return true;
    }

    @SideOnly(Side.CLIENT)
    public @NotNull EnumParticleTypes getMufflerParticle() {
        return EnumParticleTypes.SMOKE_LARGE;
    }

    /**
     * Sets the recovery items of this multiblock
     *
     * @param recoveryItems is the items to set
     */
    public void setRecoveryItems(ItemStack... recoveryItems) {
        this.recoveryItems.clear();
        this.recoveryItems.addAll(Arrays.asList(recoveryItems));
    }

    public void setRecoveryItems(List<ItemStack> recoveryItems) {
        this.recoveryItems.clear();
        this.recoveryItems.addAll(recoveryItems);
    }

    /**
     * @return whether the current multiblock is active or not
     */
    public boolean isActive() {
        return isStructureFormed();
    }

    @Override
    public void invalidateStructure() {
        if (hasMaintenanceMechanics() && ConfigHolder.machines.enableMaintenance) { // nothing extra if no maintenance
            if (!getAbilities(MultiblockAbility.MAINTENANCE_HATCH).isEmpty())
                getAbilities(MultiblockAbility.MAINTENANCE_HATCH).get(0)
                        .storeMaintenanceData(maintenance_problems, timeActive);
        }
        this.lastActive = false;
        this.replaceVariantBlocksActive(false);
        this.fluidInfSink = false;
        this.itemInfSink = false;
        this.maintenanceHatch = null;
        super.invalidateStructure();
    }

    protected void replaceVariantBlocksActive(boolean isActive) {
        if (variantActiveBlocks != null && !variantActiveBlocks.isEmpty()) {
            int id = getWorld().provider.getDimension();

            // Only the tracking client owns the render cache, including in an integrated server.
            VariantRenderUpdate update = new VariantRenderUpdate(id, isActive, variantActiveBlocks);
            writeCustomData(GregtechDataCodes.VARIANT_RENDER_UPDATE, update::write);
        }
    }

    public void writeVariantRenderTag(@NotNull NBTTagCompound tag) {
        // A new tracker starts dark. Existing trackers still receive explicit stop transitions.
        if (!lastActive) return;
        World world = getWorld();
        if (world == null || world.isRemote || !isStructureFormed() || variantActiveBlocks == null) return;
        new VariantRenderUpdate(world.provider.getDimension(), true, variantActiveBlocks).writeTag(tag);
    }

    /** INITIALIZE_MTE replaces the client controller without sending a chunk update tag. */
    public void resendActiveVariants() {
        if (lastActive && isStructureFormed()) replaceVariantBlocksActive(true);
    }

    public void readVariantRenderTag(@NotNull NBTTagCompound tag) {
        World world = getWorld();
        if (world == null || !world.isRemote || !isStructureFormed()) return;
        applyVariantRenderUpdate(VariantRenderUpdate.readTag(tag, world.provider.getDimension()));
    }

    private void applyVariantRenderUpdate(@Nullable VariantRenderUpdate update) {
        if (update == null) return;
        List<BlockPos> previous = variantActiveBlocks;
        lastActive = update.active();
        variantActiveBlocks = update.active() ? update.positions() : null;
        update.replace(getPos(), previous, getWorld()::markBlockRangeForRenderUpdate);
    }

    // The render cache is static and can outlive a client world or the controller that populated it.
    public void clearClientVariants() {
        World world = getWorld();
        if (world == null || !world.isRemote || variantActiveBlocks == null) return;
        new VariantRenderUpdate(world.provider.getDimension(), false, variantActiveBlocks)
                .apply(getPos(), world::markBlockRangeForRenderUpdate);
        variantActiveBlocks = null;
        lastActive = false;
    }

    @Override
    public void invalidate() {
        clearClientVariants();
        super.invalidate();
    }

    public boolean shouldShowVoidingModeButton() {
        return true;
    }

    public final int getVoidingMode() {
        return voidingMode.ordinal();
    }

    public final void setVoidingMode(int mode) {
        int previousMode = getVoidingMode();
        this.voidingMode = VoidingMode.VALUES[mode];

        this.voidingFluids = mode >= 2;

        this.voidingItems = mode == 1 || mode == 3;

        // After changing the voiding mode, reset the notified buses in case a recipe can run now that voiding mode has
        // been changed
        for (IFluidTank tank : this.getAbilities(MultiblockAbility.IMPORT_FLUIDS)) {
            addNotifiedInput(tank);
        }
        for (IItemHandlerModifiable bus : this.getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
            addNotifiedInput(bus);
        }

        markDirty();
        if (previousMode != mode) {
            notifyStructureConfigChanged();
        }
    }

    @NotNull
    @Override
    @SuppressWarnings("unchecked")
    protected Object getStructureConfigDependencyValue() {
        Map<String, Object> values = new LinkedHashMap<>(
                (Map<String, Object>) super.getStructureConfigDependencyValue());
        values.put("voidingMode", getVoidingMode());
        values.put("voidingItems", voidingItems);
        values.put("voidingFluids", voidingFluids);
        return values;
    }

    public static @NotNull String getVoidingModeTooltip(int mode) {
        return VoidingMode.VALUES[mode].getName();
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    protected void configureDisplayText(MultiblockUIBuilder builder) {}

    protected void configureErrorText(MultiblockUIBuilder builder) {
        builder.structureFormed(isStructureFormed())
                .addMissingStructureAbilities(getMissingStructureAbilities())
                .addStructureError(getLastStructureError());
        if (hasMufflerMechanics()) {
            builder.addMufflerObstructedLine(!isMufflerFaceFree());
            builder.addMufflerFullLine(!isMufflerEmpty());
        }
        if (hasMaintenanceMechanics())
            builder.addMaintenanceProblemLines(getMaintenanceProblems(), false);
    }

    protected void configureWarningText(MultiblockUIBuilder builder) {
        if (hasMaintenanceMechanics())
            builder.addMaintenanceProblemLines(getMaintenanceProblems(), true);
    }

    protected MultiblockUIFactory createUIFactory() {
        return new MultiblockUIFactory(this)
                .configureDisplayText(this::configureDisplayText)
                .configureWarningText(this::configureWarningText)
                .configureErrorText(this::configureErrorText);
    }

    @Override
    public final ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager, UISettings settings) {
        if (uiFactory == null) uiFactory = createUIFactory();
        return this.uiFactory.buildUI(guiData, panelSyncManager);
    }

    @Deprecated
    protected ModularUI createUI(EntityPlayer entityPlayer) {
        return createUITemplate(entityPlayer).build(getHolder(), entityPlayer);
    }

    @Deprecated
    protected ModularUI.Builder createUITemplate(EntityPlayer entityPlayer) {
        ModularUI.Builder builder = ModularUI.builder(GuiTextures.BACKGROUND, 198, 208);

        // Display
        if (this instanceof IProgressBarMultiblock progressMulti && progressMulti.showProgressBar()) {
            builder.image(4, 4, 190, 109, GuiTextures.DISPLAY);

            if (progressMulti.getNumProgressBars() == 3) {
                // triple bar
                ProgressWidget progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(0),
                        4, 115, 62, 7,
                        progressMulti.getProgressBarTexture(0), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 0));
                builder.widget(progressBar);

                progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(1),
                        68, 115, 62, 7,
                        progressMulti.getProgressBarTexture(1), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 1));
                builder.widget(progressBar);

                progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(2),
                        132, 115, 62, 7,
                        progressMulti.getProgressBarTexture(2), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 2));
                builder.widget(progressBar);
            } else if (progressMulti.getNumProgressBars() == 2) {
                // double bar
                ProgressWidget progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(0),
                        4, 115, 94, 7,
                        progressMulti.getProgressBarTexture(0), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 0));
                builder.widget(progressBar);

                progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(1),
                        100, 115, 94, 7,
                        progressMulti.getProgressBarTexture(1), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 1));
                builder.widget(progressBar);
            } else {
                // single bar
                ProgressWidget progressBar = new ProgressWidget(
                        () -> progressMulti.getFillPercentage(0),
                        4, 115, 190, 7,
                        progressMulti.getProgressBarTexture(0), ProgressWidget.MoveType.HORIZONTAL)
                        .setHoverTextConsumer(list -> progressMulti.addBarHoverText(list, 0));
                builder.widget(progressBar);
            }
            builder.widget(new IndicatorImageWidget(174, 93, 17, 17, getLogo())
                    .setWarningStatus(getWarningLogo(), this::addWarningText)
                    .setErrorStatus(getErrorLogo(), this::addErrorText));
        } else {
            builder.image(4, 4, 190, 117, GuiTextures.DISPLAY);
            builder.widget(new IndicatorImageWidget(174, 101, 17, 17, getLogo())
                    .setWarningStatus(getWarningLogo(), this::addWarningText)
                    .setErrorStatus(getErrorLogo(), this::addErrorText));
        }

        builder.label(9, 9, getMetaFullName(), 0xFFFFFF);
        builder.widget(new AdvancedTextWidget(9, 20, this::addDisplayText, 0xFFFFFF)
                .setMaxWidthLimit(181)
                .setClickHandler(this::handleDisplayClick));

        // Power Button
        // todo in the future, refactor so that this class is instanceof IControllable.
        IControllable controllable = getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null);
        if (controllable != null) {
            builder.widget(new ImageCycleButtonWidget(173, 183, 18, 18, GuiTextures.BUTTON_POWER,
                    controllable::isWorkingEnabled, controllable::setWorkingEnabled));
            builder.widget(new ImageWidget(173, 201, 18, 6, GuiTextures.BUTTON_POWER_DETAIL));
        }

        // Voiding Mode Button
        if (shouldShowVoidingModeButton()) {
            builder.widget(new ImageCycleButtonWidget(173, 161, 18, 18, GuiTextures.BUTTON_VOID_MULTIBLOCK,
                    4, this::getVoidingMode, this::setVoidingMode)
                    .setTooltipHoverString(MultiblockWithDisplayBase::getVoidingModeTooltip));
        } else {
            builder.widget(new ImageWidget(173, 161, 18, 18, GuiTextures.BUTTON_VOID_NONE)
                    .setTooltip("gregtech.gui.multiblock_voiding_not_supported"));
        }

        // Distinct Buses Button
        if (this instanceof IDistinctBusController distinct && distinct.canBeDistinct()) {
            builder.widget(new ImageCycleButtonWidget(173, 143, 18, 18, GuiTextures.BUTTON_DISTINCT_BUSES,
                    distinct::isDistinct, distinct::setDistinct)
                    .setTooltipHoverString(i -> "gregtech.multiblock.universal.distinct_" +
                            (i == 0 ? "disabled" : "enabled")));
        } else {
            builder.widget(new ImageWidget(173, 143, 18, 18, GuiTextures.BUTTON_NO_DISTINCT_BUSES)
                    .setTooltip("gregtech.multiblock.universal.distinct_not_supported"));
        }

        // Flex Button
        builder.widget(getFlexButton(173, 125, 18, 18));

        builder.bindPlayerInventory(entityPlayer.inventory, 125);
        return builder;
    }

    public void outputRecoveryItems(int parallel) {
        for(IMufflerHatch muffler : getAbilities(MultiblockAbility.MUFFLER_HATCH))
        {
            if(muffler.mufflerWaste()) muffler.recoverItemsTable(recoveryItems,parallel);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setByte("Maintenance", maintenance_problems);
        data.setBoolean("InitialMaintenance", initialMaintenanceDone);
        data.setInteger("ActiveTimer", timeActive);
        data.setFloat("FluxContamination", fluxContamination);
        data.setBoolean(NBT_VOIDING_ITEMS, voidingItems);
        data.setBoolean(NBT_VOIDING_FLUIDS, voidingFluids);
        data.setInteger(NBT_VOIDING_MODE, voidingMode.ordinal());
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        maintenance_problems = data.getByte("Maintenance");
        initialMaintenanceDone = data.getBoolean("InitialMaintenance");
        timeActive = data.getInteger("ActiveTimer");
        fluxContamination = data.getFloat("FluxContamination");
        if (data.hasKey(NBT_VOIDING_ITEMS)) {
            voidingItems = data.getBoolean(NBT_VOIDING_ITEMS);
        }

        if (data.hasKey(NBT_VOIDING_FLUIDS)) {
            voidingFluids = data.getBoolean(NBT_VOIDING_FLUIDS);
        }

        if (data.hasKey(NBT_VOIDING_MODE)) {
            voidingMode = VoidingMode.values()[data.getInteger(NBT_VOIDING_MODE)];
        }
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeByte(maintenance_problems);
        buf.writeInt(timeActive);
        buf.writeBoolean(voidingFluids);
        buf.writeBoolean(voidingItems);
        buf.writeInt(voidingMode.ordinal());
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        maintenance_problems = buf.readByte();
        timeActive = buf.readInt();
        voidingFluids = buf.readBoolean();
        voidingItems = buf.readBoolean();
        voidingMode = VoidingMode.values()[buf.readInt()];
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == STORE_TAPED) {
            storedTaped = buf.readBoolean();
        }
        if (dataId == GregtechDataCodes.VARIANT_RENDER_UPDATE) {
            applyVariantRenderUpdate(VariantRenderUpdate.read(buf, getWorld().provider.getDimension()));
        }
        if (dataId == IS_WORKING) {
            lastActive = buf.readBoolean();
        }
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        T capabilityResult = super.getCapability(capability, side);
        if (capabilityResult != null) return capabilityResult;
        if (capability == GregtechTileCapabilities.CAPABILITY_MAINTENANCE) {
            if (this.hasMaintenanceMechanics() && ConfigHolder.machines.enableMaintenance) {
                return GregtechTileCapabilities.CAPABILITY_MAINTENANCE.cast(this);
            }
        }
        return null;
    }

    @Override
    public boolean canVoidRecipeFluidOutputs() {
        return voidingFluids || fluidInfSink;
    }

    @Override
    public boolean canVoidRecipeItemOutputs() {
        return voidingItems || itemInfSink;
    }

    public void enableFluidInfSink() {
        this.fluidInfSink = true;
    }

    public void enableItemInfSink() {
        this.itemInfSink = true;
    }

    @Deprecated
    protected @NotNull TextureArea getLogo() {
        return GuiTextures.GREGTECH_LOGO_DARK;
    }

    @Deprecated
    protected @NotNull TextureArea getWarningLogo() {
        return GuiTextures.GREGTECH_LOGO_BLINKING_YELLOW;
    }

    @Deprecated
    protected @NotNull TextureArea getErrorLogo() {
        return GuiTextures.GREGTECH_LOGO_BLINKING_RED;
    }
    /**
     * Returns a list of text indicating any current warnings in this Multiblock.
     * Recommended to only display warnings if the structure is already formed.
     */
    @Deprecated
    protected void addWarningText(List<ITextComponent> textList) {
        MultiblockDisplayText.builder(textList, isStructureFormed(), false)
                .addMaintenanceProblemLines(getMaintenanceProblems());
    }

    /**
     * Returns a list of translation keys indicating any current errors in this Multiblock.
     * Prioritized over any warnings provided by {@link MultiblockWithDisplayBase#addWarningText}.
     */
    @Deprecated
    protected void addErrorText(List<ITextComponent> textList) {
        if(hasMufflerMechanics()) {
            MultiblockDisplayText.builder(textList, isStructureFormed())
                    .addMufflerObstructedLine(!isMufflerFaceFree())
                    .addMufflerFullLine(!isMufflerEmpty());
        }

    }

    /**
     * Called serverside to obtain text displayed in GUI
     * each element of list is displayed on new line
     * to use translation, use TextComponentTranslation
     */
    @Deprecated
    protected void addDisplayText(List<ITextComponent> textList) {
        MultiblockDisplayText.builder(textList, isStructureFormed());
        if (isStructureFormed() && fluxContamination > 0.0F) {
            TextFormatting color = isFluxLocked() ? TextFormatting.RED : TextFormatting.GRAY;
            textList.add(new TextComponentTranslation(
                    "gregtech.multiblock.flux_contamination",
                    String.format("%.1f", fluxContamination))
                            .setStyle(new Style().setColor(color)));
        }
        addMissingStructureAbilityText(textList);
    }

    private void addMissingStructureAbilityText(List<ITextComponent> textList) {
        Map<String, Integer> missingAbilities = getMissingStructureAbilities();
        if (isStructureFormed() || missingAbilities.isEmpty()) return;

        textList.add(new TextComponentTranslation(
                "gregtech.multiblock.missing_ability_header")
                        .setStyle(new Style().setColor(TextFormatting.RED)));
        for (Map.Entry<String, Integer> entry : missingAbilities.entrySet()) {
            textList.add(new TextComponentTranslation(
                    "gregtech.multiblock.missing_ability",
                    entry.getValue(),
                    new TextComponentTranslation(
                            "gregtech.multiblock.ability." + entry.getKey()))
                                    .setStyle(new Style().setColor(TextFormatting.RED)));
        }
    }

    /**
     * Called on serverside when client is clicked on the specific text component
     * with special click event handler
     * Data is the data specified in the component
     */
    @Deprecated
    protected void handleDisplayClick(String componentData, Widget.ClickData clickData) {}

    @Deprecated
    protected Widget getFlexButton(int x, int y, int width, int height) {
        return new ImageWidget(x, y, width, height, GuiTextures.BUTTON_NO_FLEX)
                .setTooltip("gregtech.multiblock.universal.no_flex_button");
    }

    @Override
    public boolean hasSideUI() {
        return false;
    }

    /**
     * 侧面总览页签的内容。配置里关掉了世界预览、或者客户端还没拿到世界时返回 {@code null}。
     */
    public @Nullable IWidget createWorldPreviewPage(@NotNull PanelSyncManager syncManager, int width, int height) {
        World world = getWorld();
        if (world == null) return null;
        IWidget page = SideOverviewPage.create(syncManager, this, width, height, 0, false);
        return world.isRemote && !ConfigHolder.client.enableMachineWorldPreview ? null : page;
    }
}
