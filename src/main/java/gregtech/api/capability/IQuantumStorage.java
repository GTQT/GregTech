package gregtech.api.capability;

import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.world.ChunkUnloadChecks;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public interface IQuantumStorage<T> extends CoverableView {

    Type getType();

    void setConnected(IQuantumController controller);

    void setDisconnected();

    BlockPos getControllerPos();

    @Nullable
    IQuantumController getQuantumController();

    BlockPos getPos();

    default boolean isQuantumOnline() {
        return isValid() && !ChunkUnloadChecks.isUnloadQueued(getWorld(), getPos());
    }

    default boolean canConnectToQuantumNetwork() {
        return true;
    }

    default void onChunkUnloading() {}

    default boolean isConnected() {
        // use controllerPos here because it is synced
        // on both sides, where controller is not
        return getControllerPos() != null;
    }

    default void tryFindNetwork() {
        World world = getWorld();
        BlockPos selfPos = getPos();
        if (world == null || world.isRemote || selfPos == null || !isQuantumOnline() ||
                !canConnectToQuantumNetwork() || isConnected()) {
            return;
        }
        Set<IQuantumController> triedControllers = null;
        for (EnumFacing facing : EnumFacing.VALUES) {
            var offset = selfPos.offset(facing);
            if (!ChunkUnloadChecks.isBlockActiveAndLoaded(world, offset)) continue;
            var state = world.getBlockState(offset);
            if (state.getBlock().isAir(state, world, offset)) continue;
            MetaTileEntity mte;
            if (world.getTileEntity(offset) instanceof IGregTechTileEntity gtte) {
                mte = gtte.getMetaTileEntity();
            } else {
                continue;
            }

            IQuantumController candidate = null;
            if (mte instanceof IQuantumStorage<?> storage) {
                if (storage.isQuantumOnline() && storage.isConnected()) {
                    IQuantumController controller = storage.getQuantumController();
                    if (isConnected() || !isQuantumOnline() || !canConnectToQuantumNetwork()) {
                        return;
                    }
                    if (controller != null && controller.isQuantumOnline() && controller.canConnect(this)) {
                        candidate = controller;
                    }
                }
            } else if (mte instanceof IQuantumController quantumController) {
                if (quantumController.isQuantumOnline() && quantumController.canConnect(this)) {
                    candidate = quantumController;
                }
            }
            if (candidate != null && (triedControllers == null || !triedControllers.contains(candidate))) {
                candidate.rebuildNetwork();
                if (isConnected() || !isQuantumOnline() || !canConnectToQuantumNetwork()) {
                    return;
                }
                if (triedControllers == null) {
                    triedControllers = new ReferenceOpenHashSet<>();
                }
                triedControllers.add(candidate);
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
