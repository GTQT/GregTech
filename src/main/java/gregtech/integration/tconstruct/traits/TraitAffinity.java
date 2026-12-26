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
 * Mining a GT ore has a chance to drop a tiny dust of one of this alloy's components.
 *
 * <p>
 * The alloy keeps shedding traces of what it is made of, giving alloy tools a reason to mine ores beyond their raw
 * digging speed.
 */
public class TraitAffinity extends AbstractTrait {

    public TraitAffinity() {
        super("gregtech_affinity", 0xD4A017);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreBlock(event)) return;

        Material gtMaterial = TraitResourceHelper.findGtToolMaterial(tool);
        if (gtMaterial == null) return;

        List<Material> pool = MaterialNature.getAffinityPool(gtMaterial);
        if (pool.isEmpty() || !TraitMathHelper.rollChance(random.nextFloat(), MaterialNature.AFFINITY_CHANCE)) {
            return;
        }

        Material chosen = pool.get(random.nextInt(pool.size()));
        ItemStack drop = OreDictUnifier.get(OrePrefix.dustTiny, chosen);
        if (!drop.isEmpty()) {
            event.getDrops().add(drop);
        }
    }
}
