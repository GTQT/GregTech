package gregtech.core.unification.material.internal;

import gregtech.api.unification.material.Material;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class MaterialRegistryHelper {

    private MaterialRegistryHelper() {}

    static @Nullable String[] splitMaterialKey(@Nullable String name, @NotNull String defaultModid) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        int index = name.indexOf(':');
        if (index >= 0) {
            return new String[] { name.substring(0, index), name.substring(index + 1) };
        }
        return new String[] { defaultModid, name };
    }

    static @NotNull List<String> findDuplicateMaterialNames(@NotNull Collection<Material> materials) {
        Map<String, List<Material>> materialsByName = new LinkedHashMap<>();
        for (Material material : materials) {
            materialsByName.computeIfAbsent(material.toCamelCaseString(), ignored -> new ArrayList<>()).add(material);
        }
        List<String> duplicates = new ArrayList<>();
        for (Map.Entry<String, List<Material>> entry : materialsByName.entrySet()) {
            if (entry.getValue().size() > 1) {
                duplicates.add(entry.getKey() + "=" + entry.getValue());
            }
        }
        return duplicates;
    }

    static @NotNull String formatDuplicateSample(@NotNull List<String> duplicates, int maxSamples) {
        int sampleCount = Math.min(Math.max(0, maxSamples), duplicates.size());
        return String.join(", ", duplicates.subList(0, sampleCount));
    }
}
