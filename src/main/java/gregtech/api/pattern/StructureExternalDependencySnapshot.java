package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Captured values for a plan's external dependencies.
 */
public final class StructureExternalDependencySnapshot {

    public static final class ChangeSet {

        @NotNull
        private final Set<StructureExternalDependencyKey<?>> changedKeys;

        private ChangeSet(@NotNull Set<StructureExternalDependencyKey<?>> changedKeys) {
            this.changedKeys = changedKeys.isEmpty()
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(changedKeys);
        }

        @NotNull
        public Set<StructureExternalDependencyKey<?>> getChangedKeys() {
            return changedKeys;
        }
    }

    @NotNull
    private final Map<StructureExternalDependencyKey<?>, Object> values;

    private StructureExternalDependencySnapshot(
            @NotNull Map<StructureExternalDependencyKey<?>, Object> values) {
        this.values = values.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(values);
    }

    @NotNull
    public static StructureExternalDependencySnapshot capture(
            @NotNull Collection<StructureExternalDependencyKey<?>> keys,
            @Nullable MultiblockControllerBase controller) {
        if (keys.isEmpty()) {
            return new StructureExternalDependencySnapshot(Collections.emptyMap());
        }
        Map<StructureExternalDependencyKey<?>, Object> values = new LinkedHashMap<>(keys.size());
        Map<String, StructureExternalDependencyKey<?>> seenById = new LinkedHashMap<>(keys.size());
        for (StructureExternalDependencyKey<?> key : keys) {
            StructureExternalDependencyKey<?> existing = seenById.putIfAbsent(key.getId(), key);
            if (existing != null && existing != key) {
                throw new IllegalArgumentException(
                        "External dependency key id collision: '" + key.getId() + "'");
            }
            values.put(key, key.snapshot(controller));
        }
        return new StructureExternalDependencySnapshot(values);
    }

    @NotNull
    public Map<StructureExternalDependencyKey<?>, Object> getValues() {
        return values;
    }

    @Nullable
    public Object get(@NotNull StructureExternalDependencyKey<?> key) {
        return values.get(key);
    }

    public boolean isEquivalentTo(@NotNull StructureExternalDependencySnapshot previous) {
        return changedKeys(previous).isEmpty();
    }

    @NotNull
    public Set<StructureExternalDependencyKey<?>> changedKeys(
            @NotNull StructureExternalDependencySnapshot previous) {
        return changesFrom(previous).getChangedKeys();
    }

    @NotNull
    public ChangeSet changesFrom(@NotNull StructureExternalDependencySnapshot previous) {
        if (values.isEmpty() && previous.values.isEmpty()) {
            return new ChangeSet(Collections.emptySet());
        }
        LinkedHashSet<StructureExternalDependencyKey<?>> keys = new LinkedHashSet<>(
                previous.values.size() + values.size());
        keys.addAll(previous.values.keySet());
        keys.addAll(values.keySet());

        LinkedHashSet<StructureExternalDependencyKey<?>> changed = new LinkedHashSet<>();
        for (StructureExternalDependencyKey<?> key : keys) {
            if (!previous.values.containsKey(key) || !values.containsKey(key)) {
                changed.add(key);
                continue;
            }
            StructureExternalDependencyKey<?> prevKey = findExactKey(previous.values, key.getId());
            StructureExternalDependencyKey<?> currKey = findExactKey(values, key.getId());
            if (prevKey != currKey) {
                throw new IllegalArgumentException(
                        "External dependency key id collision: '" + key.getId() + "'");
            }
            if (!key.equivalentObjects(previous.values.get(key), values.get(key))) {
                changed.add(key);
            }
        }
        return new ChangeSet(changed);
    }

    @Nullable
    private static StructureExternalDependencyKey<?> findExactKey(
            @NotNull Map<StructureExternalDependencyKey<?>, Object> map,
            @NotNull String id) {
        for (StructureExternalDependencyKey<?> candidate : map.keySet()) {
            if (candidate.getId().equals(id)) {
                return candidate;
            }
        }
        return null;
    }

    @NotNull
    public String describe() {
        ArrayList<String> parts = new ArrayList<>(values.size());
        for (Map.Entry<StructureExternalDependencyKey<?>, Object> entry : values.entrySet()) {
            parts.add(entry.getKey().getId() + "=" + entry.getValue());
        }
        return String.join(", ", parts);
    }
}
