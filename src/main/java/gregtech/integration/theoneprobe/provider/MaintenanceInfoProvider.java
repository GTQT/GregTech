package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.metatileentity.multiblock.IMaintenance;
import gregtech.api.unification.material.Materials;
import gregtech.common.ConfigHolder;
import gregtech.common.items.ToolItems;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.ElementAlignment;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;

public class MaintenanceInfoProvider extends CapabilityInfoProvider<IMaintenance> {

    private static final ItemStack WRENCH = ToolItems.WRENCH.get(Materials.Neutronium);
    private static final ItemStack SCREWDRIVER = ToolItems.SCREWDRIVER.get(Materials.Neutronium);
    private static final ItemStack SOFT_MALLET = ToolItems.SOFT_MALLET.get(Materials.Neutronium);
    private static final ItemStack HARD_HAMMER = ToolItems.HARD_HAMMER.get(Materials.Neutronium);
    private static final ItemStack WIRE_CUTTERS = ToolItems.WIRE_CUTTER.get(Materials.Neutronium);
    private static final ItemStack CROWBAR = ToolItems.CROWBAR.get(Materials.Neutronium);

    @Override
    public String getID() {
        return GTValues.MODID + ":multiblock_maintenance_provider";
    }

    @NotNull
    @Override
    protected Capability<IMaintenance> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_MAINTENANCE;
    }

    @Override
    protected void addProbeInfo(IMaintenance capability, IProbeInfo probeInfo, EntityPlayer player,
                                TileEntity tileEntity, IProbeHitData data) {
        if (ConfigHolder.machines.enableMaintenance && capability.hasMaintenanceMechanics()) {
            if (tileEntity.hasCapability(GregtechCapabilities.CAPABILITY_MULTIBLOCK_CONTROLLER, null)) {
                // noinspection ConstantConditions
                if (tileEntity.getCapability(GregtechCapabilities.CAPABILITY_MULTIBLOCK_CONTROLLER, null)
                        .isStructureFormed()) {
                    if (capability.hasMaintenanceProblems()) {
                        if (player.isSneaking()) {
                            for (int problemIndex : ProbeStatusHelper.missingMaintenanceToolIndices(
                                    capability.getMaintenanceProblems())) {
                                String text = ProbeStatusHelper.maintenanceToolKey(problemIndex);
                                if (text == null) continue;
                                IProbeInfo horizontal = probeInfo.horizontal(
                                        probeInfo.defaultLayoutStyle().alignment(ElementAlignment.ALIGN_CENTER));
                                horizontal.item(toolStackForProblem(problemIndex))
                                        .text(TextFormatting.RED + IProbeInfo.STARTLOC + text + IProbeInfo.ENDLOC);
                            }
                        } else {
                            probeInfo.text(TextFormatting.RED + "{*gregtech.top.maintenance_broken*}");
                        }
                    } else {
                        probeInfo.text(TextStyleClass.OK + "{*gregtech.top.maintenance_fixed*}");
                    }
                }
            }
        }
    }

    private static ItemStack toolStackForProblem(int problemIndex) {
        switch (problemIndex) {
            case 0:
                return WRENCH;
            case 1:
                return SCREWDRIVER;
            case 2:
                return SOFT_MALLET;
            case 3:
                return HARD_HAMMER;
            case 4:
                return WIRE_CUTTERS;
            case 5:
                return CROWBAR;
            default:
                return ItemStack.EMPTY;
        }
    }
}
