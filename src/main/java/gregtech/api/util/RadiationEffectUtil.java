package gregtech.api.util;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Radiation debuff mechanics: when a player carries radioactive items without
 * sufficient protection, one random missing debuff (out of six) is applied.
 * Duration and potency scale with the radiation strength of the source.
 * <p>
 * Called from {@link Hazard#RADIATION}'s hit effect; the per-tick debounce keeps
 * multiple carried stacks from stacking several debuffs in the same tick.
 */
public final class RadiationEffectUtil {

    /** The six possible radiation debuffs. */
    private static final Potion[] RADIATION_EFFECTS = {
            MobEffects.SLOWNESS,
            MobEffects.MINING_FATIGUE,
            MobEffects.NAUSEA,
            MobEffects.WEAKNESS,
            MobEffects.HUNGER,
            MobEffects.POISON
    };

    private static final Random RANDOM = new Random();
    private static final WeakHashMap<EntityPlayer, Long> LAST_APPLIED_TICK = new WeakHashMap<>();

    private RadiationEffectUtil() {}

    /**
     * Applies a random missing radiation debuff to the player, if any.
     *
     * @param player    the affected player
     * @param radiation strength of the radiation source (radioactivity or
     *                   fission decay damage)
     */
    public static void applyDebuff(EntityPlayer player, float radiation) {
        if (!HazardMath.isRadiationDebuffEligible(radiation, 1.0f)) return;
        if (player.isCreative() || player.isSpectator()) return;
        if (player.world.isRemote) return;

        // Sufficient armor protection makes the player immune to debuffs
        float resistance = Hazard.RADIATION.armorResistanceOf(player);
        if (!HazardMath.isRadiationDebuffEligible(radiation, resistance)) return;

        // Debounce: only one debuff per tick per player, no matter how many stacks are carried
        long worldTime = player.world.getTotalWorldTime();
        Long lastTick = LAST_APPLIED_TICK.get(player);
        if (lastTick != null && lastTick == worldTime) return;

        // Collect the debuffs the player does not currently have
        List<Potion> missing = new ArrayList<>();
        for (Potion effect : RADIATION_EFFECTS) {
            if (player.getActivePotionEffect(effect) == null) {
                missing.add(effect);
            }
        }
        if (missing.isEmpty()) return;

        // Grade by radiation strength: tier 1..4 → duration and potency
        int tier = HazardMath.getRadiationTier(radiation);
        int duration = HazardMath.getRadiationDurationTicks(tier);
        int amplifier = HazardMath.getRadiationAmplifier(tier);

        Potion chosen = missing.get(RANDOM.nextInt(missing.size()));
        player.addPotionEffect(new PotionEffect(chosen, duration, amplifier, false, true));
        LAST_APPLIED_TICK.put(player, worldTime);
    }
}
