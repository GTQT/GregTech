package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IBatch;
import gregtech.api.capability.IHeatMachine;
import gregtech.api.capability.IRecipeControl;
import gregtech.api.capability.ISteamMachine;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.capability.impl.PrimitiveRecipeLogic;
import gregtech.api.capability.impl.RecipeFailure;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.unification.material.Materials;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;

public class RecipeLogicInfoProvider extends CapabilityInfoProvider<AbstractRecipeLogic> {

    @Override
    public String getID() {
        return GTValues.MODID + ":recipe_logic_provider";
    }

    @NotNull
    @Override
    protected Capability<AbstractRecipeLogic> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC;
    }

    @Override
    protected void addProbeInfo(@NotNull AbstractRecipeLogic capability, @NotNull IProbeInfo probeInfo,
                                @NotNull EntityPlayer player, @NotNull TileEntity tileEntity,
                                @NotNull IProbeHitData data) {
        // do not show energy usage on machines that do not use energy
        if (capability.isWorking()) {
            if (capability instanceof PrimitiveRecipeLogic) {
                return; // do not show info for primitive machines, as they are supposed to appear powerless
            }
            long eut = capability.getInfoProviderEUt();
            boolean isSteam = false;
            boolean isHeat = false;

            if (tileEntity instanceof IGregTechTileEntity gtTileEntity) {
                MetaTileEntity mte = gtTileEntity.getMetaTileEntity();
                isSteam = mte instanceof ISteamMachine;
                isHeat = mte instanceof IHeatMachine;

                if (mte instanceof IBatch iBatch) {
                    if (iBatch.isBatchAllowed())
                        probeInfo.text(TextStyleClass.INFO + (iBatch.isBatchEnable() ? "{*gregtech.top.batch_enable*}" :
                                    "{*gregtech.top.batch_disable*}"));
                }
                if (mte instanceof IRecipeControl recipeLock) {
                    if (recipeLock.enableExtendControl())
                        probeInfo.text(TextStyleClass.INFO + (recipeLock.isRecipeLocked() ? "{*gregtech.top.lock_enable*}" :
                                    "{*gregtech.top.lock_disable*}"));
                }
            }

            if (eut == 0) return; // do not display 0 eut

            String text = ProbeStatusHelper.formatRecipeEnergyValue(eut, isSteam, isHeat,
                    isSteam ? Materials.Steam.getUnlocalizedName() : null);

            if (capability.consumesEnergy()) {
                probeInfo.text(TextStyleClass.INFO + "{*gregtech.top.energy_consumption*} " + text);
            } else {
                probeInfo.text(TextStyleClass.INFO + "{*gregtech.top.energy_production*} " + text);
            }

            boolean active = capability.isActive();
            int parallel = active ? capability.getParallelLimit() : 0;
            if (ProbeStatusHelper.shouldDisplayParallel(active, parallel)) {
                probeInfo.text(TextStyleClass.INFO + "{*gregtech.top.parallel*} " +
                        TextFormatting.BLUE + parallel);
            }
        } else {
            addFailureProbeInfo(capability, probeInfo, player.isSneaking());
        }
    }

    static void addFailureProbeInfo(@NotNull AbstractRecipeLogic capability, @NotNull IProbeInfo probeInfo,
                                    boolean sneaking) {
        RecipeFailure failure = capability.getRecipeFailure();
        if (failure.isNone()) {
            return;
        }
        if (failure.getCode() == RecipeFailureCode.NO_RECIPE) {
            if (sneaking) {
                probeInfo.text(failure.toTextComponent());
            }
            return;
        }
        ITextComponent reason = failure.toTextComponent();
        reason.getStyle().setColor(TextFormatting.RED);
        probeInfo.text(new TextComponentTranslation("gregtech.top.recipe_failure.prefix", reason));
    }
}
