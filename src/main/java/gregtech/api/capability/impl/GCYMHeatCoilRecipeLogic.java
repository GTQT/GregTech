package gregtech.api.capability.impl;

import gregtech.api.capability.IHeatingCoil;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.OverclockingLogic;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.impl.TemperatureProperty;

import org.jetbrains.annotations.NotNull;

public class GCYMHeatCoilRecipeLogic extends GCYMMultiblockRecipeLogic {

    public GCYMHeatCoilRecipeLogic(RecipeMapMultiblockController tileEntity) {
        this(tileEntity, false);
    }

    public GCYMHeatCoilRecipeLogic(RecipeMapMultiblockController tileEntity, boolean hasPerfectOC) {
        super(tileEntity, hasPerfectOC);
        if (!(metaTileEntity instanceof IHeatingCoil)) {
            throw new IllegalArgumentException("MetaTileEntity must be instanceof IHeatingCoil");
        }
    }

    protected void modifyOverclockPre(@NotNull OCParams ocParams, @NotNull RecipePropertyStorage storage) {
        super.modifyOverclockPre(ocParams, storage);
        ocParams.setEut(OverclockingLogic.applyCoilEUtDiscount(ocParams.eut(),
                ((IHeatingCoil) this.metaTileEntity).getCurrentTemperature(),
                storage.get(TemperatureProperty.getInstance(), 0)));
    }

    protected void runOverclockingLogic(@NotNull OCParams ocParams, @NotNull OCResult ocResult,
                                        @NotNull RecipePropertyStorage propertyStorage, long maxVoltage) {
        int currentTemperature = ((IHeatingCoil) this.metaTileEntity).getCurrentTemperature();
        int requiredTemperature = propertyStorage.get(TemperatureProperty.getInstance(), 0);
        if (isSubTickOverclockingEnabled()) {
            OverclockingLogic.heatingCoilOC(ocParams, ocResult, maxVoltage, currentTemperature, requiredTemperature);
        } else {
            OverclockingLogic.heatingCoilNonSubTickOC(ocParams, ocResult, maxVoltage, currentTemperature,
                    requiredTemperature);
        }
    }
}
