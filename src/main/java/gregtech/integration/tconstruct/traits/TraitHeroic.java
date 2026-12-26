package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Deals extra damage when the tool or player is close to the edge, but slightly less otherwise. Ported from TAIGA's
 * Heroic trait and assigned to brittle, hard-hitting materials.
 */
public class TraitHeroic extends AbstractTrait {

    public TraitHeroic() {
        super("gregtech_heroic", 0xE6C200);
    }

    @Override
    public float damage(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                        float baseDamage, float newDamage, boolean isCritical) {
        int durability = ToolHelper.getCurrentDurability(tool);
        int maxDurability = ToolHelper.getMaxDurability(tool);
        int safeDenominator = Math.max(1, maxDurability - durability - 1);

        long product = (long) durability * maxDurability;
        float bonusDamage = newDamage + (newDamage / 2f) * safeDenominator / (product == 0 ? 1f : product);
        boolean desperate = durability < maxDurability * 0.10f ||
                player.getHealth() < player.getMaxHealth() / 8f ||
                (target.getHealth() == target.getMaxHealth() && random.nextFloat() > 0.8f);
        return super.damage(tool, player, target, baseDamage, desperate ? bonusDamage : newDamage * 0.9f, isCritical);
    }
}
