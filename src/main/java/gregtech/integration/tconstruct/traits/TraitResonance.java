package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Successful hits have a chance to knock the target away. Ported from TAIGA's Resonance trait and assigned to
 * exceptionally fast materials.
 */
public class TraitResonance extends AbstractTrait {

    private static final float CHANCE = 0.33f;

    public TraitResonance() {
        super("gregtech_resonance", 0x55E6E6);
    }

    @Override
    public void afterHit(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                         float damageDealt, boolean wasCritical, boolean wasHit) {
        if (!wasHit || !target.isEntityAlive() || target.world.isRemote) return;
        if (random.nextFloat() <= CHANCE) {
            target.knockBack(target, random.nextFloat() * random.nextFloat() * 10f,
                    player.posX - target.posX, player.posZ - target.posZ);
        }
    }
}
