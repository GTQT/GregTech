package gregtech.integration.tconstruct.traits;

import gregtech.integration.tconstruct.materials.MaterialNature;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Gem tools cut ore blocks cleanly: mining a GT ore has a chance to drop the ore block itself instead of its normal
 * drops.
 */
public class TraitCrystalline extends AbstractTrait {

    public TraitCrystalline() {
        super("gregtech_crystalline", 0x9FE6FF);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || event.isSilkTouching()) return;
        if (!TraitResourceHelper.isOreBlock(event)) return;
        if (!TraitMathHelper.rollChance(random.nextFloat(), MaterialNature.CRYSTALLINE_CHANCE)) return;

        ItemStack blockItem = TraitResourceHelper.blockItem(event);
        if (blockItem.isEmpty()) return;

        event.getDrops().clear();
        event.getDrops().add(blockItem);
    }
}
