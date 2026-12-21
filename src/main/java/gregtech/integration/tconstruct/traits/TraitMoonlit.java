package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Grants bonus mining speed and bonus damage during the night.
 *
 * <p>
 * Assigned to materials whose direct composition contains a precious metal (Gold, Platinum, Palladium, or Iridium). The
 * night-themed bonus reflects the lustrous, moonlight-reflecting nature of these metals.
 */
public class TraitMoonlit extends AbstractTrait {

    public TraitMoonlit() {
        super("gregtech_moonlit", 0xE8D44D);
    }

    @Override
    public void miningSpeed(ItemStack tool, PlayerEvent.BreakSpeed event) {
        boolean daytime = event.getEntityPlayer().world.isDaytime();
        float updated = TraitMathHelper.calcMoonlitSpeed(event.getNewSpeed(), daytime);
        if (updated != event.getNewSpeed()) {
            event.setNewSpeed(updated);
        }
    }

    @Override
    public float damage(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                        float damage, float newDamage, boolean isCritical) {
        return TraitMathHelper.calcMoonlitDamage(newDamage, player.world.isDaytime());
    }
}
