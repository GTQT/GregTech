package gregtech.api.unification.material.info;

import gregtech.api.util.GTUtility;

import net.minecraft.util.ResourceLocation;

import com.google.common.base.CaseFormat;
import com.google.common.collect.Table;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

final class MaterialIconPathResolver {

    private MaterialIconPathResolver() {}

    static @NotNull String normalizeIconTypeName(@NotNull String name) {
        return CaseFormat.LOWER_CAMEL.to(CaseFormat.LOWER_UNDERSCORE, name);
    }

    static @NotNull ResourceLocation resolveIconsetPath(@NotNull MaterialIconType type,
                                                        @NotNull MaterialIconSet iconSet,
                                                        @NotNull Table<MaterialIconType, MaterialIconSet, ResourceLocation> cache,
                                                        @NotNull String fullPath,
                                                        @NotNull String path,
                                                        boolean checkResourcePack,
                                                        @NotNull Predicate<ResourceLocation> resourceExists) {
        if (cache.contains(type, iconSet)) {
            return cache.get(type, iconSet);
        }
        if (checkResourcePack && !iconSet.isRootIconset && iconSet.parentIconset != null) {
            ResourceLocation fullLocation = GTUtility.gregtechId(String.format(fullPath, iconSet.name, type.name));
            if (!resourceExists.test(fullLocation)) {
                ResourceLocation iconSetPath = resolveIconsetPath(type, iconSet.parentIconset, cache, fullPath, path,
                        true, resourceExists);
                cache.put(type, iconSet, iconSetPath);
                return iconSetPath;
            }
        }
        ResourceLocation iconSetPath = GTUtility.gregtechId(String.format(path, iconSet.name, type.name));
        cache.put(type, iconSet, iconSetPath);
        return iconSetPath;
    }
}
