package gregtech.core.advancement.internal;

import gregtech.api.advancement.IAdvancementCriterion;

import net.minecraft.advancements.ICriterionTrigger.Listener;
import net.minecraft.entity.player.EntityPlayerMP;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Function;

/**
 * Pure Java 8 listener registry, registration guard, and criterion evaluation helper for advancements.
 */
public final class AdvancementTriggerHelper {

    public static final int REGISTER_OK = 0;
    public static final int REGISTER_PAST_PRE_INIT = 1;
    public static final int REGISTER_INVALID_ARG = 2;

    private AdvancementTriggerHelper() {}

    public static int validateRegistration(boolean pastPreInit, @Nullable String id, @Nullable Object criterion) {
        if (pastPreInit) {
            return REGISTER_PAST_PRE_INIT;
        }
        if (id == null || id.isEmpty() || criterion == null) {
            return REGISTER_INVALID_ARG;
        }
        return REGISTER_OK;
    }

    public static boolean shouldTriggerDeath(boolean playerPresent, boolean entityAlive) {
        return playerPresent && !entityAlive;
    }

    public static <K, T extends IAdvancementCriterion> void addListener(
            @NotNull Map<K, AdvancementListeners<T>> map, @NotNull K key,
            @NotNull Function<K, AdvancementListeners<T>> factory, @NotNull Listener<T> listener) {
        AdvancementListeners<T> bucket = map.get(key);
        if (bucket == null) {
            bucket = factory.apply(key);
            map.put(key, bucket);
        }
        bucket.add(listener);
    }

    public static <K, T extends IAdvancementCriterion> void removeListener(
            @NotNull Map<K, AdvancementListeners<T>> map, @NotNull K key, @NotNull Listener<T> listener) {
        AdvancementListeners<T> bucket = map.get(key);
        if (bucket != null) {
            bucket.remove(listener);
            if (bucket.isEmpty()) {
                map.remove(key);
            }
        }
    }

    public static <K, T extends IAdvancementCriterion> void removeAllListeners(
            @NotNull Map<K, AdvancementListeners<T>> map, @NotNull K key) {
        map.remove(key);
    }

    public static <K, T extends IAdvancementCriterion> boolean trigger(
            @NotNull Map<K, AdvancementListeners<T>> map, @Nullable K key, @Nullable EntityPlayerMP player) {
        if (key == null) {
            return false;
        }
        AdvancementListeners<T> bucket = map.get(key);
        if (bucket == null) {
            return false;
        }
        bucket.trigger(player);
        return true;
    }
}
