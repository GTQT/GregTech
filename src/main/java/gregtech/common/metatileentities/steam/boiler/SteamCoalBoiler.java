package gregtech.common.metatileentities.steam.boiler;

import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.category.ICategoryOverride;
import gregtech.api.util.LocalizationUtils;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public class SteamCoalBoiler extends SteamBoiler implements ICategoryOverride {

    private static final int STANDARD_COAL_BURN_TIME = 1_600;

    public SteamCoalBoiler(ResourceLocation metaTileEntityId, boolean isHighPressure) {
        super(metaTileEntityId, isHighPressure, Textures.COAL_BOILER_OVERLAY);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new SteamCoalBoiler(metaTileEntityId, isHighPressure);
    }

    @Override
    protected int getBaseSteamOutput() {
        return isHighPressure ? 300 : 120;
    }

    @Override
    protected void tryConsumeNewFuel() {
        ItemStack fuelInSlot = importItems.extractItem(0, 1, true);
        if (fuelInSlot.isEmpty()) return;
        // Prevent consuming buckets with burn time
        if (FluidUtil.getFluidHandler(fuelInSlot) != null) {
            return;
        }
        int burnTime = TileEntityFurnace.getItemBurnTime(fuelInSlot);
        if (burnTime <= 0) return;
        importItems.extractItem(0, 1, false);
        ItemStack remainderAsh = ModHandler.getBurningFuelRemainder(fuelInSlot);
        if (!remainderAsh.isEmpty()) { // we don't care if we can't insert ash - it's chanced anyway
            exportItems.insertItem(0, remainderAsh, false);
        }
        setFuelMaxBurnTime(burnTime);
    }

    @Override
    protected int getCooldownInterval() {
        return isHighPressure ? 40 : 45;
    }

    @Override
    protected int getCoolDownRate() {
        return 1;
    }

    @Override
    public IItemHandlerModifiable createExportItemHandler() {
        return new GTItemStackHandler(this, 1);
    }

    @Override
    public IItemHandlerModifiable createImportItemHandler() {
        return new GTItemStackHandler(this, 1) {

            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (TileEntityFurnace.getItemBurnTime(stack) <= 0)
                    return stack;
                return super.insertItem(slot, stack, simulate);
            }
        };
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        long coalTicks = fuelDurationTicks(STANDARD_COAL_BURN_TIME);
        tooltip.add(LocalizationUtils.format("gregtech.machine.steam_boiler_coal.duration",
                coalTicks / STANDARD_COAL_BURN_TIME, coalTicks / 20L));
        tooltip.add(LocalizationUtils.format("gregtech.machine.steam_boiler_coal.full_tank"));
    }

    private static String formatSeconds(long ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager panelSyncManager, UISettings settings) {
        LongSyncValue remaining = new LongSyncValue(this::getRemainingFuelTicks);
        LongSyncValue total = new LongSyncValue(this::getTotalFuelTicks);
        panelSyncManager.syncValue("fuel_ticks_remaining", remaining);
        panelSyncManager.syncValue("fuel_ticks_total", total);
        return super.buildUI(guiData, panelSyncManager, settings)
                .child(new ItemSlot()
                        .slot(this.importItems, 0)
                        .pos(115, 62))
                .child(new ItemSlot()
                        .slot(new ModularSlot(this.exportItems, 0)
                                .accessibility(false, true))
                        .pos(115, 26))
                .child(new ProgressWidget()
                        .progress(() -> total.getLongValue() == 0L ? 0.0 :
                                (double) remaining.getLongValue() / total.getLongValue())
                        .tooltipAutoUpdate(true)
                        .tooltipBuilder(tooltip -> tooltip.addLine(IKey.lang("gregtech.gui.boiler.burn_time",
                                formatSeconds(remaining.getLongValue()), formatSeconds(total.getLongValue()))))
                        .pos(115, 44)
                        .size(18)
                        .texture(isHighPressure ?
                                GTGuiTextures.PROGRESS_BAR_BOILER_FUEL_STEEL :
                                GTGuiTextures.PROGRESS_BAR_BOILER_FUEL_BRONZE, 18)
                        .direction(ProgressWidget.Direction.UP));
    }

    @Override
    public @NotNull String @NotNull [] getJEICategoryOverrides() {
        return new String[] { "minecraft.fuel" };
    }
}
