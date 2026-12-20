package gregtech.modules;

import gregtech.api.modules.GregTechModule;
import gregtech.api.modules.IGregTechModule;
import gregtech.api.modules.IModuleContainer;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class ModuleConfigHelper {

    private ModuleConfigHelper() {}

    static @NotNull String formatModuleComment(@NotNull String description,
                                               @NotNull Collection<ResourceLocation> dependencies,
                                               @Nullable String[] modDependencies) {
        StringBuilder builder = new StringBuilder(description);
        if (!dependencies.isEmpty()) {
            builder.append("\nModule Dependencies: [ ");
            boolean first = true;
            for (ResourceLocation dep : dependencies) {
                if (!first) builder.append(", ");
                builder.append(dep);
                first = false;
            }
            builder.append(" ]");
        }
        if (modDependencies != null && modDependencies.length > 0) {
            builder.append("\nMod Dependencies: [ ");
            for (int i = 0; i < modDependencies.length; i++) {
                if (i > 0) builder.append(", ");
                builder.append(modDependencies[i]);
            }
            builder.append(" ]");
        }
        return builder.toString();
    }

    static @NotNull IGregTechModule findUniqueCoreModule(@NotNull String containerID,
                                                         @NotNull Iterable<IGregTechModule> modules) {
        IGregTechModule found = null;
        for (IGregTechModule module : modules) {
            GregTechModule annotation = module.getClass().getAnnotation(GregTechModule.class);
            if (annotation.coreModule()) {
                if (found != null) {
                    throw new IllegalStateException("Multiple core modules found for module container " +
                            containerID + ": " + found.getClass().getName() + " and " + module.getClass().getName());
                }
                found = module;
            }
        }
        if (found == null) {
            throw new IllegalStateException("Could not find core module for module container " + containerID);
        }
        return found;
    }

    static @NotNull List<IGregTechModule> sortModulesByAnnotation(@NotNull Collection<IGregTechModule> instances) {
        List<IGregTechModule> sorted = new ArrayList<>(instances);
        sorted.sort(Comparator.comparing(
                m -> m.getClass().getAnnotation(GregTechModule.class),
                Comparator.comparing(GregTechModule::containerID).thenComparing(GregTechModule::moduleID)));
        return sorted;
    }

    static @NotNull Map<ResourceLocation, IGregTechModule> resolveEnabledModules(
            @NotNull Collection<IModuleContainer> sortedContainers,
            @NotNull Map<String, List<IGregTechModule>> modulesByContainer,
            @NotNull Predicate<IGregTechModule> isEnabled,
            @NotNull List<ResourceLocation> outSkipped,
            @NotNull Map<ResourceLocation, Set<ResourceLocation>> outDependencies) {
        Map<ResourceLocation, IGregTechModule> enabled = new LinkedHashMap<>();
        for (IModuleContainer container : sortedContainers) {
            String containerID = container.getID();
            List<IGregTechModule> source = modulesByContainer.getOrDefault(containerID, Collections.emptyList());
            List<IGregTechModule> containerModules = new ArrayList<>(source);
            IGregTechModule coreModule = findUniqueCoreModule(containerID, containerModules);
            containerModules.remove(coreModule);
            containerModules.add(0, coreModule);

            for (IGregTechModule module : containerModules) {
                if (!isEnabled.test(module)) {
                    continue;
                }
                GregTechModule annotation = module.getClass().getAnnotation(GregTechModule.class);
                ResourceLocation id = new ResourceLocation(containerID, annotation.moduleID());
                if (enabled.put(id, module) != null) {
                    throw new IllegalStateException("Duplicate module " + id);
                }
                outDependencies.put(id, module.getDependencyUids());
            }
        }

        Map<ResourceLocation, IGregTechModule> ordered = new LinkedHashMap<>();
        for (ResourceLocation id : ModuleDependencies.order(outDependencies)) {
            ordered.put(id, enabled.get(id));
        }
        for (ResourceLocation id : enabled.keySet()) {
            if (!ordered.containsKey(id)) {
                outSkipped.add(id);
            }
        }
        return ordered;
    }
}
