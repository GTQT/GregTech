package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.IControllable;
import gregtech.api.capability.IDistinctBusController;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.ISteamMachine;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.SteamMultiWorkable;
import gregtech.api.capability.impl.SteamMultiblockRecipeLogic;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIFactory;
import gregtech.api.mui.GTGuiTheme;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.util.KeyUtil;
import gregtech.api.util.tooltips.TooltipBuilder;
import gregtech.common.ConfigHolder;
import gregtech.common.gui.widgets.SteamGaugeWidget;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class RecipeMapSteamMultiblockController extends MultiblockWithDisplayBase implements IControllable,
                                                                                                      IDistinctBusController,
                                                                                                      ISteamMachine {

    protected static final double CONVERSION_RATE = ConfigHolder.machines.multiblockSteamToEU;

    public final RecipeMap<?> recipeMap;
    protected SteamMultiWorkable recipeMapWorkable;
    protected IItemHandlerModifiable inputInventory;
    protected IItemHandlerModifiable outputInventory;
    protected IMultipleTankHandler steamFluidTank;
    protected IMultipleTankHandler inputFluidInventory;
    protected IMultipleTankHandler combinedInputFluidInventory;
    protected IMultipleTankHandler outputFluidInventory;
    ParallelLogicType type;
    private boolean isDistinct = false;

    public RecipeMapSteamMultiblockController(ResourceLocation metaTileEntityId, RecipeMap<?> recipeMap,
                                              double conversionRate, ParallelLogicType type) {
        super(metaTileEntityId);
        this.recipeMap = recipeMap;
        this.type = type;
        this.recipeMapWorkable = new SteamMultiWorkable(this, conversionRate, type);
        resetTileAbilities();
    }

    @Override
    public boolean canBeDistinct() {
        return false;
    }

    @Override
    public boolean isDistinct() {
        return isDistinct;
    }

    @Override
    public void setDistinct(boolean isDistinct) {
        boolean changed = this.isDistinct != isDistinct;
        this.isDistinct = isDistinct;
        recipeMapWorkable.onDistinctChanged();
        getMultiblockParts().forEach(part -> part.onDistinctChange(isDistinct));
        // mark buses as changed on distinct toggle
        if (this.isDistinct) {
            this.notifiedItemInputList.addAll(this.getAbilities(MultiblockAbility.IMPORT_ITEMS));
        } else {
            this.notifiedItemInputList.add(this.inputInventory);
        }
        if (changed) {
            markDirty();
            notifyStructureConfigChanged();
        }
    }

    @NotNull
    @Override
    @SuppressWarnings("unchecked")
    protected Object getStructureConfigDependencyValue() {
        Map<String, Object> values = new LinkedHashMap<>(
                (Map<String, Object>) super.getStructureConfigDependencyValue());
        values.put("distinct", isDistinct);
        values.put("parallelLogicType", type == null ? null : type.name());
        return values;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        TooltipBuilder.create().addParallelLogicType(type).build(this, tooltip);
    }

    public IItemHandlerModifiable getInputInventory() {
        return inputInventory;
    }

    public IItemHandlerModifiable getOutputInventory() {
        return outputInventory;
    }

    public IMultipleTankHandler getSteamFluidTank() {
        return steamFluidTank;
    }

    public IMultipleTankHandler getInputFluidInventory() {return inputFluidInventory;}

    public IMultipleTankHandler getCombinedInputFluidInventory() {
        return combinedInputFluidInventory;
    }

    public IMultipleTankHandler getOutputFluidInventory() {return outputFluidInventory;}

    /**
     * Performs extra checks for validity of given recipe before multiblock will start it's processing.
     */
    public boolean checkRecipe(Recipe recipe, boolean consumeIfProcess) {
        return true;
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        formSteamRecipeMapStructure(formed);
    }

    protected final void formSteamRecipeMapStructure(@NotNull FormedStructureView formed) {
        formStructureWithDisplay(formed);
        initializeAbilities();
    }

    @Override
    public void invalidateStructure() {
        super.invalidateStructure();
        resetTileAbilities();
    }

    @Override
    protected void updateFormedValid() {
        recipeMapWorkable.update();
    }

    protected void initializeAbilities() {
        this.steamFluidTank = new FluidTankList(true, getAbilities(MultiblockAbility.STEAM));

        List<IItemHandlerModifiable> steamImportItems = getAbilities(MultiblockAbility.STEAM_IMPORT_ITEMS);
        this.inputInventory = new ItemHandlerList(steamImportItems);

        this.inputFluidInventory = new FluidTankList(true, getAbilities(MultiblockAbility.STEAM_IMPORT_FLUID));
        this.combinedInputFluidInventory = RecipeAbilityManager.mergeDualFluidTanks(
                this.inputFluidInventory, getAbilities(MultiblockAbility.IMPORT_ITEMS), true, true);

        List<IItemHandlerModifiable> steamExportItems = getAbilities(MultiblockAbility.STEAM_EXPORT_ITEMS);
        this.outputInventory = new ItemHandlerList(steamExportItems);

        IMultipleTankHandler baseOutputFluids = new FluidTankList(false,
                getAbilities(MultiblockAbility.STEAM_EXPORT_FLUID));
        this.outputFluidInventory = RecipeAbilityManager.mergeDualFluidTanks(
                baseOutputFluids, getAbilities(MultiblockAbility.EXPORT_ITEMS), false, false);
    }

    private void resetTileAbilities() {
        this.inputInventory = new GTItemStackHandler(this, 0);
        this.inputFluidInventory = new FluidTankList(true);
        this.combinedInputFluidInventory = this.inputFluidInventory;
        this.outputInventory = new GTItemStackHandler(this, 0);
        this.outputFluidInventory = new FluidTankList(true);
        this.steamFluidTank = new FluidTankList(true);
    }

    @Override
    protected void configureDisplayText(MultiblockUIBuilder builder) {
        builder.setWorkingStatus(recipeMapWorkable.isWorkingEnabled(), recipeMapWorkable.isActive())
                .addCustom((keyManager, syncer) -> {
                    // custom steam tank line
                    IFluidTank steamFluidTank = recipeMapWorkable.getSteamFluidTankCombined();
                    int stored = syncer.syncInt(steamFluidTank.getFluidAmount());
                    int capacity = syncer.syncInt(steamFluidTank.getCapacity());
                    if (capacity > 0) {
                        IKey steamInfo = KeyUtil.string(TextFormatting.BLUE, "%s/%s L",
                                KeyUtil.number(stored),
                                KeyUtil.number(capacity));
                        IKey steamStored = KeyUtil.lang(TextFormatting.GRAY,
                                "gregtech.multiblock.steam.steam_stored", steamInfo);
                        keyManager.add(steamStored);
                    }
                })
                .addParallelsLine(recipeMapWorkable.getParallelLimit())
                .addWorkingStatusLine()
                .addProgressLine(recipeMapWorkable.getProgress(), recipeMapWorkable.getMaxProgress())
                .addRecipeOutputLine(recipeMapWorkable);
    }

    @Override
    protected void configureWarningText(MultiblockUIBuilder builder) {
        builder.addCustom((list, syncer) -> {
            boolean noEnergy = syncer.syncBoolean(recipeMapWorkable.isHasNotEnoughEnergy());
            if (isStructureFormed() && noEnergy) {
                list.add(KeyUtil.lang(TextFormatting.YELLOW, "gregtech.multiblock.steam.low_steam"));
            }
        });
        super.configureWarningText(builder);
    }

    @Override
    public GTGuiTheme getUITheme() {
        return GTGuiTheme.BRONZE;
    }

    @Override
    protected MultiblockUIFactory createUIFactory() {
        return super.createUIFactory()
                .addScreenChildren((parent, syncManager) -> {
                    IntSyncValue steamStored = new IntSyncValue(
                                    () -> recipeMapWorkable.getSteamFluidTankCombined().getFluidAmount());
                    syncManager.syncValue("steam_stored_multi", steamStored);
                    IntSyncValue steamMax = new IntSyncValue(
                                    () -> recipeMapWorkable.getSteamFluidTankCombined().getCapacity());
                    syncManager.syncValue("steam_max_multi", steamMax);
                    parent.child(new SteamGaugeWidget(steamStored, steamMax, false)
                            .left(-52)
                            .top(0));
                });
    }

    @Override
    protected boolean shouldUpdate(MTETrait trait) {
        return !(trait instanceof SteamMultiblockRecipeLogic);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        this.getFrontOverlay().renderOrientedState(renderState, translation, pipeline, getFrontFacing(),
                recipeMapWorkable.isActive(), recipeMapWorkable.isWorkingEnabled());
    }

    @Override
    public SoundEvent getSound() {
        return recipeMap.getSound();
    }

    @Override
    public boolean isActive() {
        return super.isActive() && recipeMapWorkable.isActive() && recipeMapWorkable.isWorkingEnabled();
    }

    @Override
    public boolean isWorkingEnabled() {
        return recipeMapWorkable.isWorkingEnabled();
    }

    @Override
    public void setWorkingEnabled(boolean isWorkingAllowed) {
        boolean changed = recipeMapWorkable.isWorkingEnabled() != isWorkingAllowed;
        recipeMapWorkable.setWorkingEnabled(isWorkingAllowed);
        if (changed) {
            notifyStructureControllerModeChanged();
        }
    }
}
