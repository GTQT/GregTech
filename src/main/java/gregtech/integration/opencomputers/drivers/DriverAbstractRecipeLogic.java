package gregtech.integration.opencomputers.drivers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IWorkable;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.prefab.DriverSidedTileEntity;

import java.util.Map;

public class DriverAbstractRecipeLogic extends DriverSidedTileEntity {

    @Override
    public Class<?> getTileEntityClass() {
        return AbstractRecipeLogic.class;
    }

    @Override
    public boolean worksWith(World world, BlockPos pos, EnumFacing side) {
        TileEntity tileEntity = world.getTileEntity(pos);
        if (tileEntity instanceof IGregTechTileEntity) {
            return tileEntity.hasCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, side);
        }
        return false;
    }

    @Override
    public ManagedEnvironment createEnvironment(World world, BlockPos pos, EnumFacing side) {
        TileEntity tileEntity = world.getTileEntity(pos);
        if (tileEntity instanceof IGregTechTileEntity) {
            IWorkable capability = tileEntity.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, side);
            if (capability instanceof AbstractRecipeLogic)
                return new EnvironmentAbstractRecipeLogic((IGregTechTileEntity) tileEntity,
                        (AbstractRecipeLogic) capability);
        }
        return null;
    }

    public final static class EnvironmentAbstractRecipeLogic extends EnvironmentMetaTileEntity<AbstractRecipeLogic> {

        public EnvironmentAbstractRecipeLogic(IGregTechTileEntity holder, AbstractRecipeLogic capability) {
            super(holder, capability, "gt_recipeLogic");
        }

        @Callback(doc = "function():table -- Returns previous recipe.")
        public Object[] getCurrentRecipe(final Context context, final Arguments args) {
            Map<String, Object> recipe = RecipeLogicFormatHelper.formatCurrentRecipe(
                    tileEntity.getPreviousRecipe(), tileEntity.isActive());
            return new Object[] { recipe };
        }
    }
}
