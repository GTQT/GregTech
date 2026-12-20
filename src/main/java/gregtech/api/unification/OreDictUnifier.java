package gregtech.api.unification;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.ItemAndMetadata;
import gregtech.api.unification.stack.ItemVariantMap;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.MultiItemVariantMap;
import gregtech.api.unification.stack.SingleItemVariantMap;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.CustomModPriorityComparator;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.OreDictionary.OreRegisterEvent;

import com.google.common.collect.Sets;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static gregtech.api.GTValues.M;

public class OreDictUnifier {

    private OreDictUnifier() {}

    private static final Map<ItemAndMetadata, UnificationEntry> stackUnificationInfo = new Object2ObjectOpenHashMap<>();
    private static final Map<UnificationEntry, ArrayList<ItemAndMetadata>> stackUnificationItems = new Object2ObjectOpenHashMap<>();
    private static final Map<Item, ItemVariantMap.Mutable<Set<String>>> stackOreDictName = new Object2ObjectOpenHashMap<>();
    private static final Map<String, List<ItemStack>> oreDictNameStacks = new Object2ObjectOpenHashMap<>();

    @Nullable
    private static Comparator<ItemAndMetadata> stackComparator;

    public static Comparator<ItemAndMetadata> getSimpleItemStackComparator() {
        if (stackComparator == null) {
            List<String> modPriorities = Arrays.asList(ConfigHolder.compat.modPriorities);
            if (modPriorities.isEmpty()) {
                stackComparator = Comparator.comparing(stack -> stack.item.getRegistryName(),
                        OreDictUnifierHelper::compareByModNamespace);
            } else {
                stackComparator = Collections.reverseOrder(new CustomModPriorityComparator(modPriorities));
            }
        }
        return stackComparator;
    }

    public static Comparator<ItemStack> getItemStackComparator() {
        Comparator<ItemAndMetadata> comparator = getSimpleItemStackComparator();
        return (first, second) -> comparator.compare(new ItemAndMetadata(first), new ItemAndMetadata(second));
    }

    public static void registerOre(ItemStack itemStack, OrePrefix orePrefix, @Nullable Material material) {
        registerOre(itemStack, orePrefix.name(), material);
    }

    public static void registerOre(ItemStack itemStack, String customOrePrefix, @Nullable Material material) {
        if (itemStack.isEmpty()) return;
        OreDictionary.registerOre(customOrePrefix + (material == null ? "" : material.toCamelCaseString()), itemStack);
    }

    public static void registerOre(ItemStack itemStack, String oreDict) {
        if (itemStack.isEmpty()) return;
        OreDictionary.registerOre(oreDict, itemStack);
    }

    public static void init() {
        for (String registeredOreName : OreDictionary.getOreNames()) {
            for (ItemStack itemStack : OreDictionary.getOres(registeredOreName)) {
                onItemRegistration(new OreRegisterEvent(registeredOreName, itemStack));
            }
        }
        MinecraftForge.EVENT_BUS.register(OreDictUnifier.class);
    }

    @SubscribeEvent
    public static void onItemRegistration(OreRegisterEvent event) {
        String oreName = event.getName();
        // cache this registration by name
        ItemVariantMap.Mutable<Set<String>> entry = stackOreDictName.computeIfAbsent(event.getOre().getItem(),
                item -> item.getHasSubtypes() ? new MultiItemVariantMap<>() : new SingleItemVariantMap<>());
        Set<String> set = entry.get(event.getOre());
        if (set == null) {
            set = new ObjectOpenHashSet<>();
            entry.put(event.getOre(), set);
        }
        set.add(oreName);
        List<ItemStack> itemStackListForOreDictName = oreDictNameStacks.computeIfAbsent(oreName,
                k -> new ArrayList<>());
        addAndSort(itemStackListForOreDictName, event.getOre().copy(), getItemStackComparator());

        // and try to transform registration name into OrePrefix + Material pair
        OrePrefix orePrefix = OrePrefix.getPrefix(oreName);
        Material material = null;
        if (orePrefix == null) {
            for (MaterialRegistry registry : GregTechAPI.materialManager.getRegistries()) {
                UnificationEntry resolved = OreDictUnifierHelper.resolveOreName(oreName, OrePrefix::getPrefix,
                        underscoreName -> {
                            Material possibleMaterial = registry.getObject(underscoreName);
                            return possibleMaterial != null ? possibleMaterial :
                                    GregTechAPI.markerMaterialRegistry.getMarkerMaterial(underscoreName);
                        });
                if (resolved != null) {
                    orePrefix = resolved.orePrefix;
                    material = resolved.material;
                    break;
                }
            }
        }

        // finally register item
        if (orePrefix != null && (material != null || orePrefix.isSelfReferencing)) {
            ItemAndMetadata key = new ItemAndMetadata(event.getOre());
            UnificationEntry unificationEntry = new UnificationEntry(orePrefix, material);
            ArrayList<ItemAndMetadata> itemListForUnifiedEntry = stackUnificationItems.computeIfAbsent(unificationEntry,
                    p -> new ArrayList<>());
            addUniqueAndSort(itemListForUnifiedEntry, key, getSimpleItemStackComparator());

            if (!unificationEntry.orePrefix.isMarkerPrefix()) {
                stackUnificationInfo.put(key, unificationEntry);
            }
            orePrefix.processOreRegistration(material);
        }
    }

    @NotNull
    public static Set<String> getOreDictionaryNames(@NotNull ItemStack itemStack) {
        if (itemStack.isEmpty()) return Collections.emptySet();
        ItemVariantMap<Set<String>> nameEntry = stackOreDictName.get(itemStack.getItem());
        if (nameEntry == null) return Collections.emptySet();
        short itemDamage = (short) itemStack.getItemDamage();
        Set<String> names = nameEntry.get(itemDamage);
        Set<String> wildcardNames = itemDamage == GTValues.W ? null : nameEntry.get(GTValues.W);
        if (names == null) {
            return wildcardNames == null ? Collections.emptySet() : Collections.unmodifiableSet(wildcardNames);
        } else if (wildcardNames == null || names == wildcardNames) { // single variant items have identical entries
            return Collections.unmodifiableSet(names);
        } else {
            return Sets.union(names, wildcardNames);
        }
    }

    @Nullable
    public static ItemVariantMap<Set<String>> getOreDictionaryEntry(@NotNull Item item) {
        ItemVariantMap.Mutable<Set<String>> entry = stackOreDictName.get(item);
        return entry == null ? null : ItemVariantMap.unmodifiableSetView(entry);
    }

    @NotNull
    public static ItemVariantMap<Set<String>> getOreDictionaryEntryOrEmpty(@NotNull Item item) {
        ItemVariantMap.Mutable<Set<String>> entry = stackOreDictName.get(item);
        return entry == null ? ItemVariantMap.empty() : ItemVariantMap.unmodifiableSetView(entry);
    }

    public static boolean hasOreDictionaryEntry(@NotNull Item item) {
        return stackOreDictName.containsKey(item);
    }

    public static boolean hasOreDictionary(@NotNull ItemStack itemStack, @NotNull String oreDictName) {
        if (itemStack.isEmpty()) return false;
        ItemVariantMap<Set<String>> nameEntry = stackOreDictName.get(itemStack.getItem());
        if (nameEntry == null) return false;

        short itemDamage = (short) itemStack.getItemDamage();
        Set<String> names = nameEntry.get(itemDamage);
        if (names != null && names.contains(oreDictName)) return true;

        if (itemDamage == GTValues.W) return false;

        Set<String> wildcardNames = nameEntry.get(GTValues.W);
        return wildcardNames != null && wildcardNames != names && wildcardNames.contains(oreDictName);
    }

    public static @NotNull List<@NotNull ItemStack> getAllWithOreDictionaryName(@NotNull String oreDictionaryName) {
        var stacks = oreDictNameStacks.get(oreDictionaryName);
        if (stacks == null) {
            return Collections.emptyList();
        }

        return stacks.stream()
                .map(ItemStack::copy)
                .collect(Collectors.toList());
    }

    public static @Nullable MaterialStack getMaterial(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return null;
        }

        ItemAndMetadata key = new ItemAndMetadata(itemStack);
        UnificationEntry entry = GTUtility.getOrWildcardMeta(stackUnificationInfo, key);
        if (entry != null) {
            Material entryMaterial = entry.material;
            if (entryMaterial == null) {
                entryMaterial = entry.orePrefix.materialType;
            }
            if (entryMaterial != null) {
                return new MaterialStack(entryMaterial, entry.orePrefix.getMaterialAmount(entryMaterial));
            }
        }
        return null;
    }

    public static @Nullable OrePrefix getPrefix(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return null;
        }
        UnificationEntry entry = GTUtility.getOrWildcardMeta(stackUnificationInfo, new ItemAndMetadata(itemStack));
        return entry != null ? entry.orePrefix : null;
    }

    public static @Nullable UnificationEntry getUnificationEntry(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return null;
        }
        return GTUtility.getOrWildcardMeta(stackUnificationInfo, new ItemAndMetadata(itemStack));
    }

    public static ItemStack getUnificated(ItemStack itemStack) {
        if (itemStack.isEmpty()) return ItemStack.EMPTY;
        UnificationEntry unificationEntry = getUnificationEntry(itemStack);
        if (unificationEntry == null || !stackUnificationItems.containsKey(unificationEntry) ||
                !unificationEntry.orePrefix.isUnificationEnabled)
            return itemStack;
        ArrayList<ItemAndMetadata> keys = stackUnificationItems.get(unificationEntry);
        return keys.size() > 0 ? keys.get(0).toItemStack(itemStack.getCount()) : itemStack;
    }

    public static ItemStack get(UnificationEntry unificationEntry) {
        return get(unificationEntry.orePrefix, unificationEntry.material);
    }

    public static ItemStack get(OrePrefix orePrefix, Material material) {
        return get(orePrefix, material, 1);
    }

    public static ItemStack get(OrePrefix orePrefix, Material material, int stackSize) {
        UnificationEntry unificationEntry = new UnificationEntry(orePrefix, material);
        if (!stackUnificationItems.containsKey(unificationEntry))
            return ItemStack.EMPTY;
        ArrayList<ItemAndMetadata> keys = stackUnificationItems.get(unificationEntry);
        return keys.size() > 0 ? keys.get(0).toItemStack(stackSize) : ItemStack.EMPTY;
    }

    public static ItemStack get(String oreDictName) {
        List<ItemStack> itemStacks = oreDictNameStacks.get(oreDictName);
        if (itemStacks == null || itemStacks.size() == 0) return ItemStack.EMPTY;
        return itemStacks.get(0).copy();
    }

    public static List<ItemStack> getAll(UnificationEntry unificationEntry) {
        if (!stackUnificationItems.containsKey(unificationEntry))
            return Collections.emptyList();
        ArrayList<ItemAndMetadata> keys = stackUnificationItems.get(unificationEntry);
        return keys.stream().map(ItemAndMetadata::toItemStack).collect(Collectors.toList());
    }

    public static ItemStack getDust(Material material, long materialAmount) {
        if (material == null || !material.hasProperty(PropertyKey.DUST) || materialAmount <= 0)
            return ItemStack.EMPTY;
        int form = OreDictUnifierHelper.selectDustForm(materialAmount, M);
        int count = OreDictUnifierHelper.computeDustCount(form, materialAmount, M);
        if (form == OreDictUnifierHelper.FORM_DUST)
            return get(OrePrefix.dust, material, count);
        else if (form == OreDictUnifierHelper.FORM_DUST_SMALL)
            return get(OrePrefix.dustSmall, material, count);
        else if (form == OreDictUnifierHelper.FORM_DUST_TINY)
            return get(OrePrefix.dustTiny, material, count);
        return ItemStack.EMPTY;
    }

    public static ItemStack getDust(MaterialStack materialStack) {
        return getDust(materialStack.material, materialStack.amount);
    }

    public static ItemStack getIngot(Material material, long materialAmount) {
        if (material == null || !material.hasProperty(PropertyKey.INGOT) || materialAmount <= 0)
            return ItemStack.EMPTY;
        int form = OreDictUnifierHelper.selectIngotForm(materialAmount, M);
        int count = OreDictUnifierHelper.computeIngotCount(form, materialAmount, M);
        if (form == OreDictUnifierHelper.FORM_BLOCK)
            return get(OrePrefix.block, material, count);
        if (form == OreDictUnifierHelper.FORM_INGOT)
            return get(OrePrefix.ingot, material, count);
        else if (form == OreDictUnifierHelper.FORM_NUGGET)
            return get(OrePrefix.nugget, material, count);
        return ItemStack.EMPTY;
    }

    public static ItemStack getIngot(MaterialStack materialStack) {
        return getIngot(materialStack.material, materialStack.amount);
    }

    /**
     * Returns an Ingot of the material if it exists. Otherwise it returns a Dust.
     * Returns ItemStack.EMPTY if neither exist.
     */
    public static ItemStack getIngotOrDust(Material material, long materialAmount) {
        ItemStack ingotStack = getIngot(material, materialAmount);
        if (!ingotStack.isEmpty()) return ingotStack;
        return getDust(material, materialAmount);
    }

    public static ItemStack getIngotOrDust(MaterialStack materialStack) {
        return getIngotOrDust(materialStack.material, materialStack.amount);
    }

    public static ItemStack getGem(MaterialStack materialStack) {
        if (materialStack == null || materialStack.material == null) {
            return ItemStack.EMPTY;
        }
        if (materialStack.material.hasProperty(PropertyKey.GEM) && !OrePrefix.gem.isIgnored(materialStack.material) &&
                materialStack.amount == OrePrefix.gem.getMaterialAmount(materialStack.material)) {
            return get(OrePrefix.gem, materialStack.material,
                    OreDictUnifierHelper.clampStackSize(materialStack.amount / M));
        }
        return getDust(materialStack);
    }

    static void unregisterOre(String oreName, ItemStack stack, @Nullable UnificationEntry entry) {
        if (!stack.isEmpty()) {
            ItemVariantMap.Mutable<Set<String>> map = stackOreDictName.get(stack.getItem());
            if (map != null) {
                Set<String> names = map.get(stack);
                if (names != null) {
                    names.remove(oreName);
                    if (names.isEmpty()) {
                        map.put(stack, null);
                    }
                }
                if (map.isEmpty()) {
                    stackOreDictName.remove(stack.getItem());
                }
            }
            List<ItemStack> stacks = oreDictNameStacks.get(oreName);
            if (stacks != null) {
                stacks.removeIf(existing -> ItemStack.areItemStacksEqual(existing, stack));
                if (stacks.isEmpty()) {
                    oreDictNameStacks.remove(oreName);
                }
            }
        }
        if (entry != null) {
            ItemAndMetadata key = new ItemAndMetadata(stack);
            ArrayList<ItemAndMetadata> items = stackUnificationItems.get(entry);
            if (items != null) {
                items.remove(key);
                if (items.isEmpty()) {
                    stackUnificationItems.remove(entry);
                }
            }
            if (entry.equals(stackUnificationInfo.get(key))) {
                stackUnificationInfo.remove(key);
            }
        }
    }

    static void resetStackComparator() {
        stackComparator = null;
    }

    synchronized private static <T> void addUniqueAndSort(List<T> list, T itemToAdd, Comparator<T> comparator) {
        if (!list.contains(itemToAdd)) {
            addAndSort(list, itemToAdd, comparator);
        }
    }

    synchronized private static <T> void addAndSort(List<T> list, T itemToAdd, Comparator<T> comparator) {
        list.add(itemToAdd);

        if (list.size() > 1)
            list.sort(comparator);
    }
}
