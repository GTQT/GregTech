package gregtech.api.capability;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.jetbrains.annotations.Nullable;

// ICapabilityProvider is needed because getCapability is called in the quantum proxy against this interface
public interface IQuantumController extends ICapabilityProvider {

    /**
     * Constructs the network upon placement and when storages are added/removed
     * <br />
     */
    void rebuildNetwork();

    /**
     * Return whether this storage block can connect. Can be used to implement a maximum distance from controller for
     * example.
     */
    boolean canConnect(IQuantumStorage<?> storage);

    default boolean containsStorage(BlockPos pos) {
        return true;
    }

    default boolean isActiveStorage(BlockPos pos) {
        return containsStorage(pos);
    }

    default @Nullable Object getInventoryIdentity() {
        return null;
    }

    default boolean isQuantumOnline() {
        return true;
    }

    default void onMemberUnloaded(BlockPos pos, IQuantumStorage<?> member) {}

    default void onMemberLoaded(BlockPos pos, IQuantumStorage<?> member) {}

    BlockPos getPos();

    DualHandler getHandler();

    boolean isPowered();

    long getEnergyUsage();

    int getCount(IQuantumStorage.Type type);

    long getTypeEnergy(IQuantumStorage<?> storage);

    void onHandlerUpdate();

    interface InventoryView {

        @Nullable Object getInventoryIdentity();

        boolean isDirectControllerView();
    }
}
