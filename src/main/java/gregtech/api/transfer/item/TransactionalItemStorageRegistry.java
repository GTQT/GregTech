package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;

import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Registry of optional {@link IItemHandler} adapters for {@link TransactionalItemStorage#of(IItemHandler)}.
 * <p>
 * Mod integrations (such as Storage Drawers) can register an adapter returning a specialized
 * {@link TransactionalItemStorage} when it recognizes a handler, or {@code null} to let resolution continue.
 */
public final class TransactionalItemStorageRegistry {

    private static final int MAX_DELEGATE_UNWRAP_DEPTH = 16;
    private static final List<Function<IItemHandler, @Nullable TransactionalItemStorage>> ADAPTERS = new ArrayList<>();

    private TransactionalItemStorageRegistry() {}

    /**
     * Registers a custom adapter checked before built-in composite decomposition and generic overlay fallback.
     */
    public static void register(@NotNull Function<IItemHandler, @Nullable TransactionalItemStorage> adapter) {
        Objects.requireNonNull(adapter, "Adapter must not be null.");
        if (!ADAPTERS.contains(adapter)) {
            ADAPTERS.add(adapter);
        }
    }

    /**
     * Unregisters a previously registered custom adapter.
     *
     * @return {@code true} if the adapter was present and removed
     */
    public static boolean unregister(@NotNull Function<IItemHandler, @Nullable TransactionalItemStorage> adapter) {
        Objects.requireNonNull(adapter, "Adapter must not be null.");
        return ADAPTERS.remove(adapter);
    }

    /**
     * Resolves {@code handler} into a {@link TransactionalItemStorage}:
     * <ol>
     * <li>Registered custom adapters in registration order.</li>
     * <li>Pure passthrough {@link ItemHandlerDelegate} unwrapping (filtering subclasses are preserved via overlay).</li>
     * <li>Recursive {@link ItemHandlerList} wrapping into {@link CompositeTransactionalItemStorage}.</li>
     * <li>Handler-owned {@link TransactionalItemStorage.Provider} or fallback to {@link OverlayItemHandlerStorage}.</li>
     * </ol>
     */
    @NotNull
    public static TransactionalItemStorage wrap(@NotNull IItemHandler handler) {
        return wrap(handler, 0);
    }

    @NotNull
    private static TransactionalItemStorage wrap(@NotNull IItemHandler handler, int delegateDepth) {
        Objects.requireNonNull(handler, "IItemHandler must not be null.");
        for (int i = 0; i < ADAPTERS.size(); i++) {
            TransactionalItemStorage adapted = ADAPTERS.get(i).apply(handler);
            if (adapted != null) {
                return adapted;
            }
        }
        if (handler.getClass() == ItemHandlerDelegate.class) {
            IItemHandler delegate = ((ItemHandlerDelegate) handler).delegate;
            if (delegate != null) {
                if (delegateDepth >= MAX_DELEGATE_UNWRAP_DEPTH) {
                    throw new IllegalStateException("Cyclic or excessively nested ItemHandlerDelegate chain.");
                }
                return wrap(delegate, delegateDepth + 1);
            }
        }
        if (handler instanceof ItemHandlerList) {
            return CompositeTransactionalItemStorage.fromItemHandlerList((ItemHandlerList) handler);
        }
        if (handler instanceof TransactionalItemStorage.Provider provider) {
            return provider.transactionalStorage();
        }
        return new OverlayItemHandlerStorage(handler);
    }
}
