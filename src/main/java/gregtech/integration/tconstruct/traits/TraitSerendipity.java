package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Mining an ore has a chance to drop an additional random raw ore. Assigned to materials with high-sifter-output or
 * multiple declared ore byproducts.
 */
public class TraitSerendipity extends AbstractTrait {

    public TraitSerendipity() {
        super("gregtech_serendipity", 0xE8B4C8);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreState(event.getState())) return;

        EntityPlayer player = event.getHarvester();
        if (player == null || player.capabilities.isCreativeMode) return;

        int harvestLevel = TraitResourceHelper.getToolHarvestLevel(tool);
        if (!TraitMathHelper.rollChance(random.nextFloat(), TraitMathHelper.calcSerendipityChance(harvestLevel))) {
            return;
        }

        ItemStack bonus = TraitResourceHelper.randomOreDrop(random);
        if (!bonus.isEmpty()) {
            event.getDrops().add(bonus);
        }
    }
}
