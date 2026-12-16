package gregtech.integration.storagedrawers;

import gregtech.api.util.GTLog;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Compile-safe reflective bridge to Storage Drawers 1.12.2's {@code DrawerItemHandler},
 * {@code IDrawerGroup}, {@code IDrawer}, and {@code IFractionalDrawer} APIs.
 * <p>
 * Never references {@code com.jaquadro.minecraft.storagedrawers.*} classes at compile time,
 * guaranteeing zero classloading when Storage Drawers is absent on client or dedicated server.
 */
final class StorageDrawersReflector {

    private static final String PKG = "com.jaquadro.minecraft.storagedrawers.";

    private final Class<?> drawerItemHandlerClass;
    private final Field groupField;

    private final Method getDrawerCountMethod;
    private final Method getDrawerMethod;
    private final Method getAccessibleDrawerSlotsMethod;

    private final Method isEnabledMethod;
    private final Method isEmptyMethod;
    private final Method getStoredItemPrototypeMethod;
    private final Method getStoredItemCountMethod;
    private final Method adjustStoredItemCountMethod;
    private final Method setStoredItemMethod;
    private final Method getMaxCapacityMethod;
    private final Method getMaxCapacityForStackMethod;
    private final Method getAcceptingMaxCapacityMethod;
    private final Method getRemainingCapacityMethod;
    private final Method getAcceptingRemainingCapacityMethod;
    private final Method canItemBeStoredMethod;

    private final Class<?> fractionalDrawerClass;
    private final Method getConversionRateMethod;
    private final Method isSmallestUnitMethod;

    // Optional hooks for multi-pool controllers, lock inspection, and virtual slot 0 config
    @Nullable
    private final Class<?> fractionalDrawerImplClass;
    @Nullable
    private final Field fractionalStorageField;
    @Nullable
    private final Class<?> controllerClass;
    @Nullable
    private final Method getGroupForDrawerSlotMethod;
    @Nullable
    private final Class<?> slaveClass;
    @Nullable
    private final Method slaveGetControllerMethod;

    @Nullable
    private final Field drawerAttributesCapabilityField;
    @Nullable
    private final Method isItemLockedMethod;
    @Nullable
    private final Object lockPopulatedEnum;
    @Nullable
    private final Object lockEmptyEnum;

    @Nullable
    private final Field configField;
    @Nullable
    private final Field configCacheField;
    @Nullable
    private final Field enableItemConversionField;

    private StorageDrawersReflector(@NotNull Class<?> drawerItemHandlerClass,
                                    @NotNull Field groupField,
                                    @NotNull Class<?> drawerGroupClass,
                                    @NotNull Class<?> drawerClass,
                                    @NotNull Class<?> fractionalDrawerClass,
                                    @Nullable Class<?> fractionalDrawerImplClass,
                                    @Nullable Field fractionalStorageField,
                                    @Nullable Class<?> controllerClass,
                                    @Nullable Method getGroupForDrawerSlotMethod,
                                    @Nullable Class<?> slaveClass,
                                    @Nullable Method slaveGetControllerMethod,
                                    @Nullable Field drawerAttributesCapabilityField,
                                    @Nullable Method isItemLockedMethod,
                                    @Nullable Object lockPopulatedEnum,
                                    @Nullable Object lockEmptyEnum,
                                    @Nullable Field configField,
                                    @Nullable Field configCacheField,
                                    @Nullable Field enableItemConversionField)
            throws NoSuchMethodException {
        this.drawerItemHandlerClass = drawerItemHandlerClass;
        this.groupField = groupField;
        this.groupField.setAccessible(true);

        this.getDrawerCountMethod = drawerGroupClass.getMethod("getDrawerCount");
        this.getDrawerMethod = drawerGroupClass.getMethod("getDrawer", int.class);
        this.getAccessibleDrawerSlotsMethod = drawerGroupClass.getMethod("getAccessibleDrawerSlots");

        this.isEnabledMethod = drawerClass.getMethod("isEnabled");
        this.isEmptyMethod = drawerClass.getMethod("isEmpty");
        this.getStoredItemPrototypeMethod = drawerClass.getMethod("getStoredItemPrototype");
        this.getStoredItemCountMethod = drawerClass.getMethod("getStoredItemCount");
        this.adjustStoredItemCountMethod = drawerClass.getMethod("adjustStoredItemCount", int.class);
        this.setStoredItemMethod = drawerClass.getMethod("setStoredItem", ItemStack.class);
        this.getMaxCapacityMethod = drawerClass.getMethod("getMaxCapacity");
        this.getMaxCapacityForStackMethod = drawerClass.getMethod("getMaxCapacity", ItemStack.class);
        this.getAcceptingMaxCapacityMethod = drawerClass.getMethod("getAcceptingMaxCapacity", ItemStack.class);
        this.getRemainingCapacityMethod = drawerClass.getMethod("getRemainingCapacity");
        this.getAcceptingRemainingCapacityMethod = drawerClass.getMethod("getAcceptingRemainingCapacity");
        this.canItemBeStoredMethod = drawerClass.getMethod("canItemBeStored", ItemStack.class);

        this.fractionalDrawerClass = fractionalDrawerClass;
        this.getConversionRateMethod = fractionalDrawerClass.getMethod("getConversionRate");
        this.isSmallestUnitMethod = fractionalDrawerClass.getMethod("isSmallestUnit");

        this.fractionalDrawerImplClass = fractionalDrawerImplClass;
        this.fractionalStorageField = fractionalStorageField;
        if (this.fractionalStorageField != null) {
            this.fractionalStorageField.setAccessible(true);
        }
        this.controllerClass = controllerClass;
        this.getGroupForDrawerSlotMethod = getGroupForDrawerSlotMethod;
        if (this.getGroupForDrawerSlotMethod != null) {
            this.getGroupForDrawerSlotMethod.setAccessible(true);
        }
        this.slaveClass = slaveClass;
        this.slaveGetControllerMethod = slaveGetControllerMethod;

        this.drawerAttributesCapabilityField = drawerAttributesCapabilityField;
        this.isItemLockedMethod = isItemLockedMethod;
        this.lockPopulatedEnum = lockPopulatedEnum;
        this.lockEmptyEnum = lockEmptyEnum;

        this.configField = configField;
        this.configCacheField = configCacheField;
        this.enableItemConversionField = enableItemConversionField;
    }

    /**
     * Resolves Storage Drawers 1.12.2 classes on the live runtime classpath.
     * Returns {@code null} (and logs at ERROR) if Storage Drawers internals do not match expectations.
     */
    @Nullable
    static StorageDrawersReflector resolveDefault() {
        try {
            ClassLoader cl = StorageDrawersReflector.class.getClassLoader();
            Class<?> handlerClass = Class.forName(PKG + "capabilities.DrawerItemHandler", false, cl);
            Field groupField = handlerClass.getDeclaredField("group");
            Class<?> groupClass = Class.forName(PKG + "api.storage.IDrawerGroup", false, cl);
            Class<?> drawerClass = Class.forName(PKG + "api.storage.IDrawer", false, cl);
            Class<?> fractionalClass = Class.forName(PKG + "api.storage.IFractionalDrawer", false, cl);

            Class<?> fracImplClass = findOptionalClass(cl,
                    PKG + "block.tile.tiledata.FractionalDrawerGroup$FractionalDrawer");
            Field fracStorageField = findOptionalDeclaredField(fracImplClass, "storage");

            Class<?> ctrlClass = findOptionalClass(cl, PKG + "block.tile.TileEntityController");
            Method groupForSlotMethod = findOptionalDeclaredMethod(ctrlClass, "getGroupForDrawerSlot", int.class);

            Class<?> slvClass = findOptionalClass(cl, PKG + "block.tile.TileEntitySlave");
            Method slvControllerMethod = findOptionalMethod(slvClass, "getController");

            Class<?> attrCapClass = findOptionalClass(cl, PKG + "capabilities.CapabilityDrawerAttributes");
            Field attrCapField = findOptionalField(attrCapClass, "DRAWER_ATTRIBUTES_CAPABILITY");
            Class<?> attrClass = findOptionalClass(cl, PKG + "api.storage.IDrawerAttributes");
            Class<?> lockAttrClass = findOptionalClass(cl, PKG + "api.storage.attribute.LockAttribute");
            Method lockedMethod = (attrClass != null && lockAttrClass != null) ?
                    findOptionalMethod(attrClass, "isItemLocked", lockAttrClass) : null;
            Object lockPopulated = findOptionalEnumConstant(lockAttrClass, "LOCK_POPULATED");
            Object lockEmpty = findOptionalEnumConstant(lockAttrClass, "LOCK_EMPTY");

            Class<?> sdMainClass = findOptionalClass(cl, PKG + "StorageDrawers");
            Field cfgField = findOptionalField(sdMainClass, "config");
            Class<?> cfgClass = cfgField != null ? cfgField.getType() : null;
            Field cacheField = findOptionalField(cfgClass, "cache");
            Class<?> cacheClass = cacheField != null ? cacheField.getType() : null;
            Field convField = findOptionalField(cacheClass, "enableItemConversion");

            return new StorageDrawersReflector(handlerClass, groupField, groupClass, drawerClass, fractionalClass,
                    fracImplClass, fracStorageField, ctrlClass, groupForSlotMethod, slvClass, slvControllerMethod,
                    attrCapField, lockedMethod, lockPopulated, lockEmpty, cfgField, cacheField, convField);
        } catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException | SecurityException e) {
            GTLog.logger.error("Failed to bind Storage Drawers reflective API; falling back to generic item storage",
                    e);
            return null;
        }
    }

    /**
     * Package-private factory for binding the reflective adapter to custom/test-double classes.
     */
    @NotNull
    static StorageDrawersReflector forClasses(@NotNull Class<?> drawerItemHandlerClass,
                                              @NotNull Class<?> drawerGroupClass,
                                              @NotNull Class<?> drawerClass,
                                              @NotNull Class<?> fractionalDrawerClass,
                                              @Nullable Class<?> fractionalDrawerImplClass,
                                              @Nullable Class<?> controllerClass,
                                              @Nullable Class<?> attrCapClass,
                                              @Nullable Class<?> attrClass,
                                              @Nullable Class<?> lockAttrClass) {
        return forClasses(drawerItemHandlerClass, drawerGroupClass, drawerClass, fractionalDrawerClass,
                fractionalDrawerImplClass, controllerClass, null, attrCapClass, attrClass, lockAttrClass, null);
    }

    @NotNull
    static StorageDrawersReflector forClasses(@NotNull Class<?> drawerItemHandlerClass,
                                              @NotNull Class<?> drawerGroupClass,
                                              @NotNull Class<?> drawerClass,
                                              @NotNull Class<?> fractionalDrawerClass,
                                              @Nullable Class<?> fractionalDrawerImplClass,
                                              @Nullable Class<?> controllerClass,
                                              @Nullable Class<?> slaveClass,
                                              @Nullable Class<?> attrCapClass,
                                              @Nullable Class<?> attrClass,
                                              @Nullable Class<?> lockAttrClass,
                                              @Nullable Class<?> mainConfigClass) {
        try {
            Field groupField = drawerItemHandlerClass.getDeclaredField("group");
            Field storageField = findOptionalDeclaredField(fractionalDrawerImplClass, "storage");
            Method groupForSlot = findOptionalDeclaredMethod(controllerClass, "getGroupForDrawerSlot", int.class);
            Method slvControllerMethod = findOptionalMethod(slaveClass, "getController");
            Field attrCapField = findOptionalField(attrCapClass, "DRAWER_ATTRIBUTES_CAPABILITY");
            Method lockedMethod = (attrClass != null && lockAttrClass != null) ?
                    findOptionalMethod(attrClass, "isItemLocked", lockAttrClass) : null;
            Object lockPopulated = findOptionalEnumConstant(lockAttrClass, "LOCK_POPULATED");
            Object lockEmpty = findOptionalEnumConstant(lockAttrClass, "LOCK_EMPTY");
            Field cfgField = findOptionalField(mainConfigClass, "config");
            Class<?> cfgClass = cfgField != null ? cfgField.getType() : null;
            Field cacheField = findOptionalField(cfgClass, "cache");
            Class<?> cacheClass = cacheField != null ? cacheField.getType() : null;
            Field convField = findOptionalField(cacheClass, "enableItemConversion");
            return new StorageDrawersReflector(drawerItemHandlerClass, groupField, drawerGroupClass, drawerClass,
                    fractionalDrawerClass, fractionalDrawerImplClass, storageField, controllerClass, groupForSlot,
                    slaveClass, slvControllerMethod, attrCapField, lockedMethod, lockPopulated, lockEmpty,
                    cfgField, cacheField, convField);
        } catch (NoSuchFieldException | NoSuchMethodException e) {
            throw new IllegalArgumentException("Invalid Storage Drawers class bindings", e);
        }
    }

    boolean isDrawerItemHandler(@NotNull IItemHandler handler) {
        return drawerItemHandlerClass.isInstance(handler);
    }

    @Nullable
    Object unwrapDrawerGroup(@NotNull IItemHandler handler) {
        if (!drawerItemHandlerClass.isInstance(handler)) {
            return null;
        }
        return readField(groupField, handler);
    }

    int getDrawerCount(@NotNull Object group) {
        return (Integer) invoke(getDrawerCountMethod, group);
    }

    @NotNull
    int[] getAccessibleDrawerSlots(@NotNull Object group) {
        int[] order = (int[]) invoke(getAccessibleDrawerSlotsMethod, group);
        return order != null ? order : new int[0];
    }

    @Nullable
    Object getDrawer(@NotNull Object group, int drawerSlot) {
        return invoke(getDrawerMethod, group, drawerSlot);
    }

    boolean isFractionalDrawer(@NotNull Object drawer) {
        return fractionalDrawerClass.isInstance(drawer);
    }

    @NotNull
    Object getFractionalPoolKey(@NotNull Object group, int orderedSlot, @NotNull Object drawer) {
        if (fractionalStorageField != null && fractionalDrawerImplClass != null &&
                fractionalDrawerImplClass.isInstance(drawer)) {
            Object storage = readField(fractionalStorageField, drawer);
            if (storage != null) {
                return storage;
            }
        }
        Object ownerGroup = resolveOwnerGroup(group, orderedSlot);
        return ownerGroup != null ? ownerGroup : group;
    }

    boolean isEnabled(@NotNull Object drawer) {
        return (Boolean) invoke(isEnabledMethod, drawer);
    }

    boolean isEmpty(@NotNull Object drawer) {
        return (Boolean) invoke(isEmptyMethod, drawer);
    }

    @NotNull
    ItemStack getStoredItemPrototype(@NotNull Object drawer) {
        ItemStack stack = (ItemStack) invoke(getStoredItemPrototypeMethod, drawer);
        return stack != null ? stack : ItemStack.EMPTY;
    }

    int getStoredItemCount(@NotNull Object drawer) {
        return (Integer) invoke(getStoredItemCountMethod, drawer);
    }

    int adjustStoredItemCount(@NotNull Object drawer, int amount) {
        return (Integer) invoke(adjustStoredItemCountMethod, drawer, amount);
    }

    @NotNull
    Object setStoredItem(@NotNull Object drawer, @NotNull ItemStack prototype) {
        Object result = invoke(setStoredItemMethod, drawer, prototype);
        return result != null ? result : drawer;
    }

    int getMaxCapacity(@NotNull Object drawer) {
        return (Integer) invoke(getMaxCapacityMethod, drawer);
    }

    int getMaxCapacity(@NotNull Object drawer, @NotNull ItemStack prototype) {
        return (Integer) invoke(getMaxCapacityForStackMethod, drawer, prototype);
    }

    int getAcceptingMaxCapacity(@NotNull Object drawer, @NotNull ItemStack prototype) {
        return (Integer) invoke(getAcceptingMaxCapacityMethod, drawer, prototype);
    }

    int getRemainingCapacity(@NotNull Object drawer) {
        return (Integer) invoke(getRemainingCapacityMethod, drawer);
    }

    int getAcceptingRemainingCapacity(@NotNull Object drawer) {
        return (Integer) invoke(getAcceptingRemainingCapacityMethod, drawer);
    }

    boolean canItemBeStored(@NotNull Object drawer, @NotNull ItemStack prototype) {
        return (Boolean) invoke(canItemBeStoredMethod, drawer, prototype);
    }

    int getConversionRate(@NotNull Object fractionalDrawer) {
        return (Integer) invoke(getConversionRateMethod, fractionalDrawer);
    }

    boolean isSmallestUnit(@NotNull Object fractionalDrawer) {
        return (Boolean) invoke(isSmallestUnitMethod, fractionalDrawer);
    }

    boolean isVirtualSlotInsertEnabled() {
        if (configField == null || configCacheField == null || enableItemConversionField == null) {
            return true;
        }
        Object config = readField(configField, null);
        if (config == null) {
            return true;
        }
        Object cache = readField(configCacheField, config);
        if (cache == null) {
            return true;
        }
        Object value = readField(enableItemConversionField, cache);
        return !(value instanceof Boolean) || (Boolean) value;
    }

    boolean isLockedPopulated(@NotNull Object group, int orderedSlot) {
        return isItemLocked(group, orderedSlot, lockPopulatedEnum);
    }

    boolean isLockedEmpty(@NotNull Object group, int orderedSlot) {
        return isItemLocked(group, orderedSlot, lockEmptyEnum);
    }

    private boolean isItemLocked(@NotNull Object group, int orderedSlot, @Nullable Object lockAttr) {
        if (drawerAttributesCapabilityField == null || isItemLockedMethod == null || lockAttr == null) {
            return false;
        }
        Object rawCap = readField(drawerAttributesCapabilityField, null);
        if (!(rawCap instanceof Capability<?>)) {
            return false;
        }
        Object target = resolveOwnerGroup(group, orderedSlot);
        if (target == null) {
            target = group;
        }
        if (!(target instanceof ICapabilityProvider provider)) {
            return false;
        }
        Object attrs = provider.getCapability((Capability<?>) rawCap, null);
        if (attrs == null) {
            return false;
        }
        return (Boolean) invoke(isItemLockedMethod, attrs, lockAttr);
    }

    @Nullable
    private Object resolveOwnerGroup(@NotNull Object group, int orderedSlot) {
        Object ctrl = group;
        if (slaveClass != null && slaveGetControllerMethod != null && slaveClass.isInstance(ctrl)) {
            ctrl = invoke(slaveGetControllerMethod, ctrl);
        }
        if (controllerClass != null && getGroupForDrawerSlotMethod != null && controllerClass.isInstance(ctrl)) {
            return invoke(getGroupForDrawerSlotMethod, ctrl, orderedSlot);
        }
        return null;
    }

    private static Object invoke(@NotNull Method method, @NotNull Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to invoke Storage Drawers method " + method.getName(), e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Storage Drawers method " + method.getName() + " threw exception", cause);
        }
    }

    @Nullable
    private static Object readField(@NotNull Field field, @Nullable Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to read Storage Drawers field " + field.getName(), e);
        }
    }

    @Nullable
    private static Class<?> findOptionalClass(@NotNull ClassLoader cl, @NotNull String name) {
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    @Nullable
    private static Field findOptionalDeclaredField(@Nullable Class<?> owner, @NotNull String name) {
        if (owner == null) return null;
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    @Nullable
    private static Field findOptionalField(@Nullable Class<?> owner, @NotNull String name) {
        if (owner == null) return null;
        try {
            return owner.getField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    @Nullable
    private static Method findOptionalDeclaredMethod(@Nullable Class<?> owner, @NotNull String name,
                                                     Class<?>... params) {
        if (owner == null) return null;
        try {
            return owner.getDeclaredMethod(name, params);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    @Nullable
    private static Method findOptionalMethod(@Nullable Class<?> owner, @NotNull String name, Class<?>... params) {
        if (owner == null) return null;
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    @Nullable
    private static Object findOptionalEnumConstant(@Nullable Class<?> enumClass, @NotNull String name) {
        if (enumClass == null || !enumClass.isEnum()) return null;
        Object[] constants = enumClass.getEnumConstants();
        if (constants == null) return null;
        for (Object constant : constants) {
            if (name.equals(((Enum<?>) constant).name())) {
                return constant;
            }
        }
        return null;
    }
}
