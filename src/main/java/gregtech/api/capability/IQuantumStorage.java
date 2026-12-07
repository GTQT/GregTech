package gregtech.api.capability;

import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

public interface IQuantumStorage<T> extends CoverableView {

    Type getType();

    void setConnected(IQuantumController controller);

    void setDisconnected();

    BlockPos getControllerPos();

    @Nullable
    IQuantumController getQuantumController();

    BlockPos getPos();

    default boolean isConnected() {
        // use controllerPos here because it is synced
        // on both sides, where controller is not
        return getControllerPos() != null;
    }

    @Nullable
    static IQuantumController resolveQuantumController(IQuantumStorage<?> self,
                                                       WeakReference<IQuantumController> cachedRef) {
        BlockPos controllerPos = self.getControllerPos();
        if (controllerPos == null) return null;
        World world = self.getWorld();
        if (world == null || !world.isBlockLoaded(controllerPos, false)) {
            cachedRef.clear();
            return null;
        }
        IQuantumController cached = cachedRef.get();
        if (cached != null && controllerPos.equals(cached.getPos()) &&
                (!(cached instanceof MetaTileEntity mte) || mte.isValid())) {
            return cached;
        }
        MetaTileEntity mte = GTUtility.getMetaTileEntity(world, controllerPos);
        if (mte instanceof IQuantumController quantumController && mte.isValid()) {
            return quantumController;
        }
        cachedRef.clear();
        self.setDisconnected();
        self.tryFindNetwork();
        return null;
    }

    default void tryFindNetwork() {
        if (getWorld() == null) return;
        for (EnumFacing facing : EnumFacing.VALUES) {
            var offset = getPos().offset(facing);
            if (!getWorld().isBlockLoaded(offset, false)) continue;
            var state = getWorld().getBlockState(offset);
            if (state.getBlock().isAir(state, getWorld(), offset)) continue;
            MetaTileEntity mte;
            if (getNeighbor(facing) instanceof IGregTechTileEntity gtte) {
                mte = gtte.getMetaTileEntity();
            } else {
                continue;
            }

            IQuantumController candidate = null;
            if (mte instanceof IQuantumStorage<?>storage) {
                if (storage.isConnected()) {
                    IQuantumController controller = storage.getQuantumController();
                    if (controller != null && controller.canConnect(this)) {
                        candidate = controller;
                    }
                }
            } else if (mte instanceof IQuantumController quantumController) {
                if (quantumController.canConnect(this)) {
                    candidate = quantumController;
                }
            }
            if (candidate != null) {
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
