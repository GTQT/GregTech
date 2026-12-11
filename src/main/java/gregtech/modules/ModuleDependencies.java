package gregtech.modules;

import net.minecraft.util.ResourceLocation;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

final class ModuleDependencies {

    private ModuleDependencies() {}

    static Set<ResourceLocation> order(Map<ResourceLocation, Set<ResourceLocation>> dependencies) {
        Map<ResourceLocation, Set<ResourceLocation>> pending = new LinkedHashMap<>(dependencies);
        // A disabled optional dependency disables its dependents transitively, including across containers.
        while (pending.values().removeIf(required -> !pending.keySet().containsAll(required))) {
            // Repeat until removing a later dependency no longer invalidates an earlier module.
        }

        Set<ResourceLocation> ordered = new LinkedHashSet<>();
        while (!pending.isEmpty()) {
            Iterator<Map.Entry<ResourceLocation, Set<ResourceLocation>>> it = pending.entrySet().iterator();
            int before = pending.size();
            while (it.hasNext()) {
                Map.Entry<ResourceLocation, Set<ResourceLocation>> entry = it.next();
                if (ordered.containsAll(entry.getValue())) {
                    ordered.add(entry.getKey());
                    it.remove();
                    // Restart to preserve the original priority among all currently available modules.
                    break;
                }
            }
            if (before == pending.size()) throw new IllegalStateException("Cyclic module dependencies: " + pending);
        }
        return ordered;
    }
}
