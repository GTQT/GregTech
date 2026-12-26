package gregtech.integration.tconstruct.traits;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * Glowing materials occasionally grant Night Vision while working, and make the holder glow while held. Ported from
 * TAIGA's Glimmer trait.
 */
public class TraitGlimmer extends AbstractTrait {

    public TraitGlimmer() {
        super("gregtech_glimmer", 0xFFE875);
    }

    @Override
    public void onUpdate(ItemStack tool, World world, Entity entity, int itemSlot, boolean isSelected) {
        if (world.isRemote || !(entity instanceof EntityPlayer player)) return;
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(player.getHeldItemMainhand()), identifier)) return;
        PotionEffect current = player.getActivePotionEffect(MobEffects.GLOWING);
        if (current == null || current.getDuration() < 20) {
            player.addPotionEffect(new PotionEffect(MobEffects.GLOWING, 100));
        }
    }

    @Override
    public void afterBlockBreak(ItemStack tool, World world, IBlockState state, BlockPos pos,
                                EntityLivingBase player, boolean wasEffective) {
        if (!world.isRemote && random.nextFloat() <= 0.05f) {
            player.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, random.nextInt(600) + 300));
        }
    }

    @Override
    public void afterHit(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                         float damageDealt, boolean wasCritical, boolean wasHit) {
        if (!wasHit || player.world.isRemote) return;
        if (random.nextFloat() <= 0.05f) {
            player.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, random.nextInt(600) + 300));
        }
    }
}
