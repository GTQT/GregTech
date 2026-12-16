package gregtech.api.util.virtualregistry;

import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

public class VirtualRegistryMap implements INBTSerializable<NBTTagCompound> {

    private final Map<EntryTypes<?>, Map<String, VirtualEntry>> registryMap = new HashMap<>();

    public VirtualRegistryMap(NBTTagCompound tag) {
        deserializeNBT(tag);
    }

    public VirtualRegistryMap() {}

    @SuppressWarnings("unchecked")
    public @Nullable <T extends VirtualEntry> T getEntry(EntryTypes<T> type, String name) {
        Map<String, VirtualEntry> entries = registryMap.get(type);
        if (entries == null) return null;
        return (T) entries.get(name);
    }

    public void addEntry(String name, VirtualEntry entry) {
        registryMap.computeIfAbsent(entry.getType(), k -> new HashMap<>())
                .put(name, entry);
    }

    public boolean contains(EntryTypes<?> type, String name) {
        Map<String, VirtualEntry> entries = registryMap.get(type);
        return entries != null && entries.containsKey(name);
    }

    public @Nullable VirtualEntry deleteEntry(EntryTypes<?> type, String name) {
        Map<String, VirtualEntry> entries = registryMap.get(type);
        if (entries == null) return null;
        VirtualEntry removed = entries.remove(name);
        if (entries.isEmpty()) {
            registryMap.remove(type);
        }
        return removed;
    }

    public void clear() {
        registryMap.clear();
    }

    public boolean isEmpty() {
        return registryMap.isEmpty();
    }

    public Set<String> getEntryNames(EntryTypes<?> type) {
        Map<String, VirtualEntry> entries = registryMap.get(type);
        if (entries == null || entries.isEmpty()) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(new TreeSet<>(entries.keySet()));
    }

    int entryCount() {
        int count = 0;
        for (Map<String, VirtualEntry> entries : registryMap.values()) {
            count += entries.size();
        }
        return count;
    }

    void forEachEntry(Consumer<VirtualEntry> consumer) {
        for (Map<String, VirtualEntry> entries : registryMap.values()) {
            for (VirtualEntry entry : entries.values()) {
                consumer.accept(entry);
            }
        }
    }

    void invalidateAll() {
        forEachEntry(VirtualEntry::invalidate);
        registryMap.clear();
    }

    @Override
    public @NotNull NBTTagCompound serializeNBT() {
        var tag = new NBTTagCompound();
        for (var mapEntry : registryMap.entrySet()) {
            var entries = mapEntry.getValue();
            if (entries.isEmpty()) continue;
            var entriesTag = new NBTTagCompound();
            for (var entry : entries.entrySet()) {
                entriesTag.setTag(entry.getKey(), entry.getValue().serializeNBT());
            }
            tag.setTag(mapEntry.getKey().toString(), entriesTag);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        for (var entryType : nbt.getKeySet()) {
            EntryTypes<?> type = resolveEntryType(entryType);
            if (type == null) continue;

            var virtualEntries = nbt.getCompoundTag(entryType);
            for (var name : virtualEntries.getKeySet()) {
                if (VirtualEntry.isDisabledChannelName(name)) continue;
                var entryTag = virtualEntries.getCompoundTag(name);
                addEntry(name, type.createInstance(entryTag));
            }
        }
    }

    static VirtualRegistryMap deserializeStrict(NBTTagCompound nbt, int[] entryCounter, int maxEntries) {
        VirtualRegistryMap result = new VirtualRegistryMap();
        for (String entryTypeKey : nbt.getKeySet()) {
            if (nbt.getTagId(entryTypeKey) != Constants.NBT.TAG_COMPOUND) {
                throw new IllegalArgumentException("Entry type bucket is not a compound: " + entryTypeKey);
            }
            EntryTypes<?> type = resolveEntryType(entryTypeKey);
            if (type == null) {
                throw new IllegalArgumentException("Unknown virtual entry type: " + entryTypeKey);
            }

            NBTTagCompound virtualEntries = nbt.getCompoundTag(entryTypeKey);
            for (String name : virtualEntries.getKeySet()) {
                if (++entryCounter[0] > maxEntries) {
                    throw new IllegalArgumentException("Virtual registry exceeds max entry limit: " + maxEntries);
                }
                if (VirtualEntry.isDisabledChannelName(name)) {
                    throw new IllegalArgumentException("Invalid or disabled channel name in storage: " + name);
                }
                if (virtualEntries.getTagId(name) != Constants.NBT.TAG_COMPOUND) {
                    throw new IllegalArgumentException("Entry payload is not a compound: " + name);
                }
                NBTTagCompound entryTag = virtualEntries.getCompoundTag(name);
                validateEntryTag(type, name, entryTag);
                VirtualEntry instance = type.createInstance(entryTag);
                result.addEntry(name, instance);
            }
        }
        return result;
    }

    private static @Nullable EntryTypes<?> resolveEntryType(String entryType) {
        return entryType.contains(":") ? EntryTypes.fromLocation(entryType) : EntryTypes.fromString(entryType);
    }

    private static void validateEntryTag(EntryTypes<?> type, String name, NBTTagCompound entryTag) {
        if (!entryTag.hasKey(VirtualEntry.COLOR_KEY, Constants.NBT.TAG_STRING)) {
            throw new IllegalArgumentException("Missing color string for entry: " + name);
        }
        String colorStr = entryTag.getString(VirtualEntry.COLOR_KEY);
        if (!VirtualEntry.isCanonicalHexColor(colorStr) || VirtualEntry.isDisabledColor(colorStr)) {
            throw new IllegalArgumentException("Invalid color string '" + colorStr + "' for entry: " + name);
        }
        int sep = name.lastIndexOf('#');
        if (sep >= 0) {
            String suffix = name.substring(sep + 1);
            if (!colorStr.equals(suffix)) {
                throw new IllegalArgumentException("Entry name '" + name + "' does not match color '" + colorStr + "'");
            }
        }
        if (entryTag.hasKey(VirtualEntry.DESC_KEY)) {
            if (entryTag.getTagId(VirtualEntry.DESC_KEY) != Constants.NBT.TAG_STRING) {
                throw new IllegalArgumentException("Description tag is not a string for entry: " + name);
            }
            if (!VirtualEntry.isValidDescription(entryTag.getString(VirtualEntry.DESC_KEY))) {
                throw new IllegalArgumentException("Description exceeds limit for entry: " + name);
            }
        }

        if (type == EntryTypes.ENDER_ITEM) {
            validateChestTag(name, entryTag);
        } else if (type == EntryTypes.ENDER_FLUID) {
            validateTankTag(name, entryTag);
        }
    }

    private static void validateChestTag(String name, NBTTagCompound entryTag) {
        if (!entryTag.hasKey("handler", Constants.NBT.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Missing item handler compound for entry: " + name);
        }
        NBTTagCompound handlerTag = entryTag.getCompoundTag("handler");
        if (!handlerTag.hasKey("Size", Constants.NBT.TAG_INT) ||
                handlerTag.getInteger("Size") != VirtualChest.DEFAULT_SIZE) {
            throw new IllegalArgumentException("Invalid Ender Item slot count for entry: " + name);
        }
        if (handlerTag.hasKey("Items")) {
            NBTBase itemsBase = handlerTag.getTag("Items");
            if (!(itemsBase instanceof NBTTagList list)) {
                throw new IllegalArgumentException("Invalid Items tag type for entry: " + name);
            }
            if (!list.isEmpty() && list.getTagType() != Constants.NBT.TAG_COMPOUND) {
                throw new IllegalArgumentException("Invalid Items element type for entry: " + name);
            }
            boolean[] seen = new boolean[VirtualChest.DEFAULT_SIZE];
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound itemTag = list.getCompoundTagAt(i);
                if (!itemTag.hasKey("Slot", Constants.NBT.TAG_ANY_NUMERIC)) {
                    throw new IllegalArgumentException("Missing Slot index for entry: " + name);
                }
                int slot = itemTag.getInteger("Slot");
                if (slot < 0 || slot >= VirtualChest.DEFAULT_SIZE || seen[slot]) {
                    throw new IllegalArgumentException("Invalid or duplicate slot " + slot + " for entry: " + name);
                }
                if (!itemTag.hasKey("id", Constants.NBT.TAG_STRING) || itemTag.getString("id").isEmpty()) {
                    throw new IllegalArgumentException("Missing item id in slot " + slot + " for entry: " + name);
                }
                if (!itemTag.hasKey("Count", Constants.NBT.TAG_ANY_NUMERIC) || itemTag.getInteger("Count") <= 0) {
                    throw new IllegalArgumentException("Invalid item count in slot " + slot + " for entry: " + name);
                }
                if (new ItemStack(itemTag).isEmpty()) {
                    throw new IllegalArgumentException("Unresolved item in slot " + slot + " for entry: " + name);
                }
                seen[slot] = true;
            }
        }
    }

    private static void validateTankTag(String name, NBTTagCompound entryTag) {
        if (!entryTag.hasKey("capacity", Constants.NBT.TAG_INT)) {
            throw new IllegalArgumentException("Missing tank capacity for entry: " + name);
        }
        int capacity = entryTag.getInteger("capacity");
        if (capacity <= 0) {
            throw new IllegalArgumentException("Invalid tank capacity " + capacity + " for entry: " + name);
        }
        if (entryTag.hasKey("fluid")) {
            if (entryTag.getTagId("fluid") != Constants.NBT.TAG_COMPOUND) {
                throw new IllegalArgumentException("Invalid fluid tag type for entry: " + name);
            }
            NBTTagCompound fluidTag = entryTag.getCompoundTag("fluid");
            FluidStack loaded = FluidStack.loadFluidStackFromNBT(fluidTag);
            if (loaded == null || loaded.amount <= 0 || loaded.amount > capacity) {
                throw new IllegalArgumentException("Invalid or unresolved fluid stack for entry: " + name);
            }
        }
        if (capacity > VirtualTank.DEFAULT_CAPACITY * 1024) {
            throw new IllegalArgumentException("Unreasonable tank capacity " + capacity + " for entry: " + name);
        }
    }
}
