package gregtech.api.creativetab;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Pure Java 8 helper for {@link BaseCreativeTab} with zero static initialization.
 */
public final class BaseCreativeTabHelper {

    public static final String SEARCH_BAR_BACKGROUND = "item_search.png";

    private BaseCreativeTabHelper() {}

    @Nullable
    public static String resolveBackgroundImageName(boolean hasSearchBar) {
        return hasSearchBar ? SEARCH_BAR_BACKGROUND : null;
    }

    @NotNull
    public static <T> T resolveIcon(@Nullable Supplier<T> iconSupplier,
                                    @NotNull Predicate<T> isEmpty,
                                    @NotNull Supplier<T> fallbackSupplier,
                                    @NotNull Consumer<String> errorLogger,
                                    @Nullable String tabLabel) {
        if (iconSupplier == null) {
            errorLogger.accept("Icon supplier was null for CreativeTab " + tabLabel);
            return fallbackSupplier.get();
        }
        T stack = iconSupplier.get();
        if (stack == null) {
            errorLogger.accept("Icon supplier return null for CreativeTab " + tabLabel);
            return fallbackSupplier.get();
        }
        if (isEmpty.test(stack)) {
            errorLogger.accept("Icon built from iconSupplied is EMPTY for CreativeTab " + tabLabel);
            return fallbackSupplier.get();
        }
        return stack;
    }
}
