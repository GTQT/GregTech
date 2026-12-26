package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Radiation signature for moderately radioactive materials. Successful hits inflict Wither I and make the target
 * glow, giving radioactive tools a combat identity distinct from ordinary metals.
 */
public class TraitIrradiated extends AbstractTrait {

    private static final int WITHER_TICKS = 60;
    private static final int GLOWING_TICKS = 100;

    public TraitIrradiated() {
        super("gregtech_irradiated", 0x9CFF57);
    }

    @Override
    public void afterHit(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                         float damageDealt, boolean wasCritical, boolean wasHit) {
        if (!wasHit || !target.isEntityAlive() || target.world.isRemote) return;
        target.addPotionEffect(new PotionEffect(MobEffects.WITHER, WITHER_TICKS, 0));
        target.addPotionEffect(new PotionEffect(MobEffects.GLOWING, GLOWING_TICKS, 0));
    }
}
