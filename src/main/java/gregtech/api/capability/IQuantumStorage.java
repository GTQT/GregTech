package gregtech.api.capability;

import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

public interface IQuantumStorage<T> extends CoverableView {

    Type getType();

    void setConnected(IQuantumController controller);

    void setDisconnected();

    BlockPos getControllerPos();

    @Nullable
    IQuantumController getQuantumController();

    BlockPos getPos();

    default boolean isQuantumOnline() {
        return true;
    }

    default boolean isConnected() {
        // use controllerPos here because it is synced
        // on both sides, where controller is not
        return getControllerPos() != null;
    }

    default void tryFindNetwork() {
        World world = getWorld();
        if (world == null || world.isRemote || !isQuantumOnline() || isConnected()) return;
        for (EnumFacing facing : EnumFacing.VALUES) {
            var offset = getPos().offset(facing);
            if (!world.isBlockLoaded(offset, false)) continue;
            var state = world.getBlockState(offset);
            if (state.getBlock().isAir(state, world, offset)) continue;
            if (!(getNeighbor(facing) instanceof IGregTechTileEntity gtte)) continue;
            MetaTileEntity mte = gtte.getMetaTileEntity();
            if (mte == null || !mte.isValid()) continue;

            IQuantumController candidate = null;
            if (mte instanceof IQuantumStorage<?> storage) {
                BlockPos controllerPos = storage.getControllerPos();
                if (!storage.isQuantumOnline() || controllerPos == null || !world.isBlockLoaded(controllerPos, false)) continue;
                MetaTileEntity controllerMte = GTUtility.getMetaTileEntity(world, controllerPos);
                if (controllerMte instanceof IQuantumController controller && controllerMte.isValid() &&
                        controller.containsStorage(offset)) {
                    candidate = controller;
                }
            } else if (mte instanceof IQuantumController quantumController) {
                candidate = quantumController;
            }
            if (candidate != null && candidate.isQuantumOnline() && candidate.canConnect(this)) {
                candidate.rebuildNetwork();
                return;
            }
        }
    }

    T getTypeValue();

    enum Type {

        ITEM,
        FLUID,
        EXTENDER,
        PROXY,
        ENERGY;

        public static final Type[] VALUES = values();
    }
}
