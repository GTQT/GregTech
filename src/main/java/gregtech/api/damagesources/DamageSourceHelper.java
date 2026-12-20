package gregtech.api.damagesources;

import gregtech.api.items.toolitem.IGTTool;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure death-message and tool-damage-source helpers extracted from {@link DamageSources}
 * and {@link DamageSourceTool}.
 */
public final class DamageSourceHelper {

    private DamageSourceHelper() {}

    public static @NotNull String formatToolDeathKey(@NotNull String toolId) {
        return "death.attack." + toolId;
    }

    public static @NotNull DamageSource createEntityDamageSource(@NotNull String type,
                                                                 @Nullable EntityLivingBase source,
                                                                 @NotNull ItemStack heldStack) {
        if (!heldStack.isEmpty() && heldStack.getItem() instanceof IGTTool tool) {
            return new DamageSourceTool(type, source, formatToolDeathKey(tool.getToolId()));
        }
        return new EntityDamageSource(type, source);
    }

    public static boolean shouldUseCustomDeathMessage(@Nullable String deathMessage,
                                                      @Nullable Entity sourceEntity,
                                                      boolean canTranslate) {
        return deathMessage != null && sourceEntity != null && canTranslate;
    }
}
