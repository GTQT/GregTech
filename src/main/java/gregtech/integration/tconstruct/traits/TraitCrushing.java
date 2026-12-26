package gregtech.integration.tconstruct.traits;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * Mining stone has a chance to yield sand, gravel, cobblestone, or the original stone. Ported from TAIGA's Crushing
 * trait and assigned to exceptionally heavy materials.
 */
public class TraitCrushing extends AbstractTrait {

    public TraitCrushing() {
        super("gregtech_crushing", 0x9A9A9A);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote) return;
        if (!event.getState().equals(Blocks.STONE.getDefaultState())) return;

        event.getDrops().clear();
        float roll = random.nextFloat();
        if (roll < 0.3f) {
            event.getDrops().add(new ItemStack(Blocks.SAND));
        } else if (roll < 0.6f) {
            event.getDrops().add(new ItemStack(Blocks.GRAVEL));
        } else if (roll <= 0.9f) {
            event.getDrops().add(new ItemStack(Blocks.COBBLESTONE));
        } else {
            event.getDrops().add(new ItemStack(Blocks.STONE));
        }
    }
}
