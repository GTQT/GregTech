package gregtech.integration.opencomputers.drivers;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IRecipeMapHolder;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandlerModifiable;

import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.ManagedEnvironment;
import li.cil.oc.api.prefab.DriverSidedTileEntity;
import org.jetbrains.annotations.NotNull;

public class DriverRecipeMapMultiblockController extends DriverSidedTileEntity {

    @Override
    public Class<?> getTileEntityClass() {
        return MultiblockRecipeLogic.class;
    }

    @Override
    public boolean worksWith(World world, BlockPos pos, EnumFacing side) {
        TileEntity tileEntity = world.getTileEntity(pos);
        if (tileEntity instanceof IGregTechTileEntity gtte) {
            return gtte.getMetaTileEntity() instanceof IRecipeMapHolder;
        }
        return false;
    }

    @Override
    public ManagedEnvironment createEnvironment(World world, BlockPos pos, EnumFacing side) {
        TileEntity tileEntity = world.getTileEntity(pos);
        if (tileEntity instanceof IGregTechTileEntity) {
            if (((IGregTechTileEntity) tileEntity).getMetaTileEntity() instanceof IRecipeMapHolder)
                return new EnvironmentMultiblockRecipeLogic((IGregTechTileEntity) tileEntity,
                        (IRecipeMapHolder) ((IGregTechTileEntity) tileEntity).getMetaTileEntity());
        }
        return null;
    }

    public final static class EnvironmentMultiblockRecipeLogic extends
                                                               EnvironmentMetaTileEntity<IRecipeMapHolder> {

        public EnvironmentMultiblockRecipeLogic(IGregTechTileEntity holder, IRecipeMapHolder capability) {
            super(holder, capability, "gt_multiblockRecipeLogic");
        }

        @Callback(doc = "function():number --  Returns the amount of electricity contained in this Block, in EU units!")
        public Object[] getEnergyStored(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getEnergyStored() };
        }

        @Callback(doc = "function():number --  " +
                "Returns the amount of electricity containable in this Block, in EU units!")
        public Object[] getEnergyCapacity(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getEnergyCapacity() };
        }

        @Callback(doc = "function():number --  Gets the Output in EU/p.")
        public Object[] getOutputVoltage(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getOutputVoltage() };
        }

        @Callback(doc = "function():number -- Gets the amount of Energy Packets per tick.")
        public Object[] getOutputAmperage(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getOutputAmperage() };
        }

        @Callback(doc = "function():number -- Gets the maximum Input in EU/p.")
        public Object[] getInputVoltage(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getInputVoltage() };
        }

        @Callback(doc = "function():number -- Gets the amount of Energy Packets per tick.")
        public Object[] getInputAmperage(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getInputAmperage() };
        }

        @Callback(doc = "function():number -- Gets the energy input per second.")
        public Object[] getInputPerSec(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getInputPerSec() };
        }

        @Callback(doc = "function():number -- Gets the energy output per second.")
        public Object[] getOutputPerSec(final Context context, final Arguments args) {
            return new Object[] { tileEntity.getEnergyContainer().getOutputPerSec() };
        }

        @NotNull
        private Object[] getInventory(IItemHandlerModifiable handler) {
            return new Object[] { RecipeLogicFormatHelper.formatInventory(handler) };
        }

        @Callback(doc = "function():table -- Gets the Input Inventory.")
        public Object[] getInputInventory(final Context context, final Arguments args) {
            return getInventory(tileEntity.getInputInventory());
        }

        @Callback(doc = "function():table -- Gets the Output Inventory.")
        public Object[] getOutputInventory(final Context context, final Arguments args) {
            return getInventory(tileEntity.getOutputInventory());
        }

        @NotNull
        private Object[] getTank(IMultipleTankHandler handler) {
            return new Object[] { RecipeLogicFormatHelper.formatTanks(handler) };
        }

        @Callback(doc = "function():table -- Gets the Input Tank.")
        public Object[] getInputTank(final Context context, final Arguments args) {
            return getTank(tileEntity.getInputFluidInventory());
        }

        @Callback(doc = "function():table -- Gets the Output Tank.")
        public Object[] getOutputTank(final Context context, final Arguments args) {
            return getTank(tileEntity.getOutputFluidInventory());
        }

        @Callback(doc = "function():number -- Gets the number of maintenance problems.")
        public Object[] getMaintenanceProblems(final Context context, final Arguments args) {
            if (tileEntity instanceof MultiblockWithDisplayBase multiblock) {
                return new Object[] { multiblock.getNumMaintenanceProblems() };
            }
            return new Object[] { 0 };
        }
    }
}
