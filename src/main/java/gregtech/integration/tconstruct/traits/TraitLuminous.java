package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Grants Night Vision while the tool is held. Assigned to materials that emit light or radiation, so a radioactive
 * pickaxe doubles as a cave light source.
 */
public class TraitLuminous extends AbstractTrait {

    private static final int DURATION_TICKS = 220;
    private static final int REFRESH_BELOW_TICKS = 100;

    public TraitLuminous() {
        super("gregtech_luminous", 0xB8F05A);
    }

    @Override
    public void onUpdate(ItemStack tool, World world, Entity entity, int itemSlot, boolean isSelected) {
        if (world.isRemote || !(entity instanceof EntityPlayer player)) return;
        if (player.getHeldItemMainhand() != tool && player.getHeldItemOffhand() != tool) return;

        PotionEffect current = player.getActivePotionEffect(MobEffects.NIGHT_VISION);
        if (current == null || current.getDuration() < REFRESH_BELOW_TICKS) {
            player.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, DURATION_TICKS, 0, true, false));
        }
    }
}
