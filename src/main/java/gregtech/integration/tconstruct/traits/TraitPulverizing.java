package gregtech.integration.tconstruct.traits;

import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Mines faster as the tool wears down, at the cost of occasionally losing drops. Ported from TAIGA's Pulverizing trait
 * and assigned to extremely durable materials.
 */
public class TraitPulverizing extends AbstractTrait {

    private static final float DROP_LOSS_CHANCE = 0.25f;

    public TraitPulverizing() {
        super("gregtech_pulverizing", 0x808080);
    }

    @Override
    public void miningSpeed(ItemStack tool, PlayerEvent.BreakSpeed event) {
        if (ToolHelper.isToolEffective2(tool, event.getState())) {
            event.setNewSpeed((float) (event.getNewSpeed() * miningBonus(tool)));
        }
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote) return;
        if (random.nextFloat() < DROP_LOSS_CHANCE) {
            event.getDrops().clear();
        }
    }

    private static double miningBonus(ItemStack tool) {
        int durability = ToolHelper.getCurrentDurability(tool);
        int maxDurability = ToolHelper.getMaxDurability(tool);
        if (maxDurability <= 0) return 1.0;
        return 1.0 + 0.9f * (maxDurability - durability) / (float) maxDurability;
    }
}
