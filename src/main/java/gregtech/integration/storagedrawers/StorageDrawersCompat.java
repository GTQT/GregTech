package gregtech.integration.storagedrawers;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.item.TransactionalItemStorageRegistry;
import gregtech.api.util.Mods;

import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Soft-compatibility entrypoint registering Storage Drawers' transactional storage adapter when
 * {@link Mods#StorageDrawers} is loaded.
 */
public final class StorageDrawersCompat {

    private static @Nullable Function<IItemHandler, @Nullable TransactionalItemStorage> registeredAdapter;

    private StorageDrawersCompat() {}

    /**
     * Registers the Storage Drawers adapter with {@link TransactionalItemStorageRegistry}.
     * Safe on both client and dedicated server; performs zero Storage Drawers classloading if the mod is absent.
     *
     * @return {@code true} if the adapter is active and registered
     */
    public static boolean register() {
        if (!Mods.StorageDrawers.isModLoaded()) {
            return false;
        }
        if (registeredAdapter != null) {
            return true;
        }
        StorageDrawersReflector reflector = StorageDrawersReflector.resolveDefault();
        if (reflector == null) {
            return false;
        }
        Function<IItemHandler, @Nullable TransactionalItemStorage> adapter = createAdapter(reflector);
        TransactionalItemStorageRegistry.register(adapter);
        registeredAdapter = adapter;
        return true;
    }

    @NotNull
    static Function<IItemHandler, @Nullable TransactionalItemStorage> createAdapter(
            @NotNull StorageDrawersReflector reflector) {
        return handler -> {
            Object group = reflector.unwrapDrawerGroup(handler);
            if (group == null) {
                return null;
            }
            return new StorageDrawersTransactionalStorage(handler, group, reflector);
        };
    }
}
