package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Mining an ore has a chance to restore a little durability. The chance and restored amount scale with the GT harvest
 * level. Assigned to ore materials without declared byproducts, giving that group a different identity from
 * prospector materials.
 */
public class TraitEarthEmissary extends AbstractTrait {

    public TraitEarthEmissary() {
        super("gregtech_earth_emissary", 0x7FBF7F);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreState(event.getState())) return;

        EntityPlayer player = event.getHarvester();
        if (player == null || player.capabilities.isCreativeMode) return;
        if (ToolHelper.isBroken(tool)) return;

        int current = ToolHelper.getCurrentDurability(tool);
        int max = ToolHelper.getMaxDurability(tool);
        if (current >= max || max <= 0) return;

        int harvestLevel = TraitResourceHelper.getToolHarvestLevel(tool);
        if (!TraitMathHelper.rollChance(random.nextFloat(), TraitMathHelper.calcEarthEmissaryChance(harvestLevel))) {
            return;
        }

        int restore = Math.min(max - current, TraitMathHelper.calcEarthEmissaryRestore(harvestLevel));
        if (restore > 0) {
            ToolHelper.healTool(tool, restore, player);
        }
    }
}
