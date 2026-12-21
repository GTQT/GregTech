package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Deals bonus damage against armored targets.
 *
 * <p>
 * Assigned to materials whose GT harvest level is ≥ 5 (Cobalt tier and above). The rationale is that super-hard
 * materials can physically pierce armour plating.
 */
public class TraitPiercer extends AbstractTrait {

    public TraitPiercer() {
        super("gregtech_piercer", 0xA9A9A9);
    }

    @Override
    public float damage(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                        float damage, float newDamage, boolean isCritical) {
        return TraitMathHelper.calcPiercerDamage(damage, newDamage, target.getTotalArmorValue());
    }
}
