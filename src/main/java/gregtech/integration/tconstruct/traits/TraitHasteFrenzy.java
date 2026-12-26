package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Mining an ore grants a short Haste and Speed burst. The duration and amplifier scale with the GT harvest level.
 * Assigned to light or exceptionally fast materials so that speed-oriented materials feel different from heavy ones.
 */
public class TraitHasteFrenzy extends AbstractTrait {

    private static final int BASE_DURATION_SECONDS = 3;

    public TraitHasteFrenzy() {
        super("gregtech_haste_frenzy", 0xE6D94C);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreState(event.getState())) return;

        EntityPlayer player = event.getHarvester();
        if (player == null) return;

        int harvestLevel = TraitResourceHelper.getToolHarvestLevel(tool);
        int extraBound = TraitMathHelper.calcHasteFrenzyExtraSeconds(harvestLevel);
        int duration = (BASE_DURATION_SECONDS + random.nextInt(extraBound)) * 20;
        int amplifier = TraitMathHelper.calcHasteFrenzyAmplifier(harvestLevel);

        player.addPotionEffect(new PotionEffect(MobEffects.HASTE, duration, amplifier));
        player.addPotionEffect(new PotionEffect(MobEffects.SPEED, duration, amplifier));
    }
}
