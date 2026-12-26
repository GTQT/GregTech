package gregtech.common.mui;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.impl.LockableFluidTank;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.widgets.FluidContainerSlotWidget;
import gregtech.api.gui.widgets.ImageWidget;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.gui.widgets.TankWidget;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.SCMultiblockAbility;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.mui.widget.GTFluidSlot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.widgets.RichTextWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

public final class CoolantHatchPanel {

    private CoolantHatchPanel() {}

    public static ModularPanel build(MetaTileEntity hatch, LockableFluidTank tank, boolean export) {
        int slotX = export ? 90 : 140;
        GTFluidSyncHandler gauge = GTFluidSlot.sync(tank)
                .showAmount(false, false)
                .accessibility(false, false);

        return GTGuis.defaultPanel(hatch)
                .child(IKey.lang(hatch.getMetaFullName()).asWidget().pos(6, 6))
                .child(GTGuiTextures.DISPLAY.asWidget().pos(7, 16).size(slotX - 9, 55))
                .child(new RichTextWidget()
                        .pos(10, 20).size(slotX - 15, 47)
                        .textColor(Color.WHITE.main)
                        .alignment(Alignment.TopLeft)
                        .autoUpdate(true)
                        .textBuilder(text -> {
                            text.addLine(IKey.lang("gregtech.gui.fluid_amount"));
                            text.addLine(IKey.str(gauge.getFormattedFluidAmount()));
                            text.addLine(gauge.getFluidNameKey());
                            if (!export && tank.isLocked()) text.addLine(IKey.lang("gregtech.gui.locked"));
                        }))
                .child(new GTFluidSlot().syncHandler(gauge)
                        .disableBackground().removeAllTooltips()
                        .pos(slotX - 21, 52).size(18))
                .child(new ItemSlot()
                        .pos(slotX, 16)
                        .background(GTGuiTextures.SLOT, GTGuiTextures.IN_SLOT_OVERLAY)
                        .slot(containerInput(hatch.getImportItems(), hatch::markDirty)))
                .child(GTGuiTextures.TANK_ICON.asWidget().pos(slotX + 1, 36).size(14, 15))
                .child(new ItemSlot()
                        .pos(slotX, 53)
                        .background(GTGuiTextures.SLOT, GTGuiTextures.OUT_SLOT_OVERLAY)
                        .slot(new ModularSlot(hatch.getExportItems(), 0)
                                .accessibility(false, true).canDragInto(false)
                                .changeListener((stack, amountOnly, client, init) -> {
                                    if (!client && !init) hatch.markDirty();
                                })))
                .bindPlayerInventory();
    }

    static ModularSlot containerInput(IItemHandlerModifiable importItems, Runnable markDirty) {
        return MachineSlotPanel.trackedSlot(importItems, 0, true, markDirty)
                .singletonSlotGroup()
                .filter(stack -> FluidUtil.getFluidHandler(stack) != null);
    }

    public interface LegacyTankUI {

        IItemHandlerModifiable getImportItems();

        IItemHandlerModifiable getExportItems();

        MultiblockAbility<ICoolantHandler> getAbility();

        boolean isLocked();

        @Deprecated
        default ModularUI.Builder createTankUI(IFluidTank fluidTank, String title, EntityPlayer player) {
            boolean input = getAbility() == SCMultiblockAbility.IMPORT_COOLANT;
            int slotX = input ? 140 : 90;
            TankWidget tank = new TankWidget(fluidTank, slotX - 21, 52, 18, 18)
                    .setHideTooltip(true).setAlwaysShowFull(true);
            return ModularUI.defaultBuilder()
                    .image(7, 16, slotX - 9, 55, GuiTextures.DISPLAY)
                    .widget(tank)
                    .label(11, 20, "gregtech.gui.fluid_amount", 0xFFFFFF)
                    .dynamicLabel(11, 30, tank::getFormattedFluidAmount, 0xFFFFFF)
                    .dynamicLabel(11, 40, () -> input && isLocked() ?
                            tank.getFluidLocalizedName() + " " + LocalizationUtils.format("gregtech.gui.locked") :
                            tank.getFluidLocalizedName(), 0xFFFFFF)
                    .label(6, 6, title)
                    .widget(new FluidContainerSlotWidget(getImportItems(), 0, slotX, 16, false)
                            .setBackgroundTexture(GuiTextures.SLOT, GuiTextures.IN_SLOT_OVERLAY))
                    .widget(new ImageWidget(slotX + 1, 36, 14, 15, GuiTextures.TANK_ICON))
                    .widget(new SlotWidget(getExportItems(), 0, slotX, 53, true, false)
                            .setBackgroundTexture(GuiTextures.SLOT, GuiTextures.OUT_SLOT_OVERLAY))
                    .bindPlayerInventory(player.inventory);
        }
    }
}
