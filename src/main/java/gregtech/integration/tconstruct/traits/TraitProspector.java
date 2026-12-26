package gregtech.integration.tconstruct.traits;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.integration.tconstruct.materials.MaterialNature;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

import java.util.List;

/**
 * Mining a GT ore has a chance to drop one of this material's own ore byproducts as a dust.
 *
 * <p>
 * Only materials that are themselves ores with declared byproducts receive this trait. The byproducts come from the
 * tool material, so a tin pickaxe occasionally yields the metals associated with tin ore.
 */
public class TraitProspector extends AbstractTrait {

    public TraitProspector() {
        super("gregtech_prospector", 0xC08A4B);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreBlock(event)) return;

        Material gtMaterial = TraitResourceHelper.findGtToolMaterial(tool);
        if (gtMaterial == null) return;

        List<Material> pool = MaterialNature.getProspectorPool(gtMaterial);
        if (pool.isEmpty() ||
                !TraitMathHelper.rollChance(random.nextFloat(), MaterialNature.PROSPECTOR_CHANCE)) {
            return;
        }

        Material chosen = pool.get(random.nextInt(pool.size()));
        ItemStack drop = OreDictUnifier.get(OrePrefix.dust, chosen);
        if (!drop.isEmpty()) {
            event.getDrops().add(drop);
        }
    }
}
