package gregtech.common.blocks.properties;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.StoneType;

import com.google.common.base.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * Pure Java 8 name codec and value-resolution helper for {@link PropertyMaterial} and {@link PropertyStoneType}
 * with zero static initialization.
 */
public final class BlockPropertyHelper {

    public static final String MATERIAL_SEPARATOR = "__";

    private BlockPropertyHelper() {}

    @NotNull
    public static String decodeMaterialName(@NotNull String value) {
        int index = value.indexOf(MATERIAL_SEPARATOR);
        return index < 0 ? value : value.substring(0, index) + ':' + value.substring(index + 2);
    }

    @NotNull
    public static String formatMaterialName(@NotNull String modid, @NotNull String name) {
        return modid + MATERIAL_SEPARATOR + name;
    }

    @NotNull
    public static Optional<Material> resolveMaterialValue(@Nullable Material candidate,
                                                          @NotNull Collection<Material> allowedValues,
                                                          @NotNull Material fallback) {
        if (candidate != null && allowedValues.contains(candidate)) {
            return Optional.of(candidate);
        }
        return Optional.of(fallback);
    }

    @NotNull
    public static Optional<StoneType> resolveStoneTypeValue(@Nullable StoneType candidate,
                                                            @NotNull Collection<StoneType> allowedValues) {
        if (candidate != null && allowedValues.contains(candidate)) {
            return Optional.of(candidate);
        }
        return Optional.absent();
    }
}
