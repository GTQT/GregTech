package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * Killing a mob has a chance to duplicate one of its drops. Ported from TAIGA's Slaughtering trait and assigned to
 * high-attack materials.
 */
public class TraitSlaughtering extends AbstractTrait {

    public TraitSlaughtering() {
        super("gregtech_slaughtering", 0xA83232);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onMobDrops(LivingDropsEvent event) {
        if (event.getDrops().isEmpty()) return;
        if (!(event.getSource().getTrueSource() instanceof EntityPlayer player)) return;
        if (player.world.isRemote) return;
        if (!(event.getEntity() instanceof EntityLiving dropSource)) return;
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(player.getHeldItemMainhand()), identifier)) return;

        ItemStack drop = event.getDrops().get(random.nextInt(event.getDrops().size())).getItem();
        for (ItemStack armor : dropSource.getArmorInventoryList()) {
            if (drop.isItemEqual(armor)) return;
        }
        if (dropSource.getHeldItemMainhand().isItemEqual(drop)) return;
        if (dropSource.getHeldItemOffhand().isItemEqual(drop)) return;

        World world = event.getEntity().getEntityWorld();
        event.getDrops().add(new EntityItem(world, event.getEntity().posX, event.getEntity().posY,
                event.getEntity().posZ, new ItemStack(drop.getItem(), random.nextInt(4) + 1, drop.getMetadata(),
                        drop.getTagCompound())));
    }
}
