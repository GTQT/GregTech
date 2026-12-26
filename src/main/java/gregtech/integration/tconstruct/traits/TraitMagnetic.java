package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

import java.util.List;

/**
 * Places mined drops directly into the player's inventory, mirroring GregTech's own magnetic tool behaviour.
 *
 * <p>
 * This intentionally replaces TiC's native {@code magnetic} trait for GT materials: TiC's version applies a short
 * item-attraction potion after a hit, while GT's magnetic flag relocates harvested drops straight into the inventory.
 */
public class TraitMagnetic extends AbstractTrait {

    public TraitMagnetic() {
        super("gregtech_magnetic", 0x9E9E9E);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        EntityPlayer player = event.getHarvester();
        if (player == null || event.getWorld().isRemote) return;

        List<ItemStack> drops = event.getDrops();
        for (int i = drops.size() - 1; i >= 0; i--) {
            ItemStack drop = drops.get(i);
            if (drop.isEmpty()) {
                drops.remove(i);
                continue;
            }
            if (player.addItemStackToInventory(drop) || drop.isEmpty()) {
                drops.remove(i);
            }
        }
    }
}
