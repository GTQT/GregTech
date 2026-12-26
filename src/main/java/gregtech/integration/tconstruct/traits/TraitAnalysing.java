package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * Trades some loot for more experience. Ported from TAIGA's Analysing trait and assigned to high-sifter materials.
 */
public class TraitAnalysing extends AbstractTrait {

    public TraitAnalysing() {
        super("gregtech_analysing", 0x66CC66);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onXpDrop(LivingExperienceDropEvent event) {
        EntityPlayer player = event.getAttackingPlayer();
        if (player == null || event.getDroppedExperience() <= 0) return;
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(player.getHeldItemMainhand()), identifier)) return;
        event.setDroppedExperience(updateExperience(event.getDroppedExperience()));
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        EntityPlayer player = event.getPlayer();
        if (event.getWorld().isRemote || player == null || event.getExpToDrop() <= 0) return;
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(player.getHeldItemMainhand()), identifier)) return;
        event.setExpToDrop(updateExperience(event.getExpToDrop()));
    }

    @SubscribeEvent
    public void onMobDrops(LivingDropsEvent event) {
        if (!(event.getSource().getTrueSource() instanceof EntityPlayer player)) return;
        if (player.world.isRemote || !(event.getEntity() instanceof EntityMob)) return;
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(player.getHeldItemMainhand()), identifier)) return;
        if (random.nextFloat() < 0.1f) {
            event.getDrops().clear();
        }
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote) return;
        if (random.nextFloat() < 0.1f) {
            event.getDrops().clear();
        }
    }

    private int updateExperience(int experience) {
        if (experience <= 0) return 0;
        float exp = random.nextFloat() * random.nextFloat() * random.nextFloat() *
                (experience + random.nextInt(experience) * (1f + random.nextFloat()));
        return Math.round(exp);
    }
}
