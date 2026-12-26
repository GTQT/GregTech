package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Radiation signature for highly radioactive materials. Successful hits inflict Wither II and make the target glow
 * for longer, marking the strongest radioactive tool materials.
 */
public class TraitFissile extends AbstractTrait {

    private static final int WITHER_TICKS = 80;
    private static final int GLOWING_TICKS = 120;

    public TraitFissile() {
        super("gregtech_fissile", 0xFF5A36);
    }

    @Override
    public void afterHit(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                         float damageDealt, boolean wasCritical, boolean wasHit) {
        if (!wasHit || !target.isEntityAlive() || target.world.isRemote) return;
        target.addPotionEffect(new PotionEffect(MobEffects.WITHER, WITHER_TICKS, 1));
        target.addPotionEffect(new PotionEffect(MobEffects.GLOWING, GLOWING_TICKS, 0));
    }
}
