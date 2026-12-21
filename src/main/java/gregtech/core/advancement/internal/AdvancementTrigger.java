package gregtech.core.advancement.internal;

import gregtech.api.advancement.IAdvancementCriterion;
import gregtech.api.advancement.IAdvancementTrigger;
import gregtech.api.util.GTUtility;

import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;

import com.google.common.collect.Maps;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

public class AdvancementTrigger<T extends IAdvancementCriterion> implements IAdvancementTrigger<T> {

    private final ResourceLocation id;
    private final T criterion;
    private final Map<PlayerAdvancements, AdvancementListeners<T>> listeners = Maps.newHashMap();

    public AdvancementTrigger(String name, @NotNull T criterion) {
        this.id = GTUtility.gregtechId(name);
        this.criterion = criterion;
    }

    @NotNull
    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public void addListener(@NotNull PlayerAdvancements playerAdvancementsIn, @NotNull Listener<T> listener) {
        AdvancementTriggerHelper.addListener(listeners, playerAdvancementsIn, AdvancementListeners::new, listener);
    }

    @Override
    public void removeListener(@NotNull PlayerAdvancements playerAdvancementsIn, @NotNull Listener<T> listener) {
        AdvancementTriggerHelper.removeListener(listeners, playerAdvancementsIn, listener);
    }

    @Override
    public void removeAllListeners(@NotNull PlayerAdvancements playerAdvancementsIn) {
        AdvancementTriggerHelper.removeAllListeners(listeners, playerAdvancementsIn);
    }

    @NotNull
    @Override
    public T deserializeInstance(@NotNull JsonObject json, @NotNull JsonDeserializationContext context) {
        return criterion;
    }

    @Override
    public void trigger(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        AdvancementTriggerHelper.trigger(listeners, player.getAdvancements(), player);
    }
}
