package gregtech.integration.tconstruct.traits;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Organic materials slowly repair themselves near grass or leaves and slowly wear elsewhere. Ported from TAIGA's
 * Naturebound trait and assigned to flammable or sticky materials.
 */
public class TraitNatureBound extends AbstractTrait {

    public TraitNatureBound() {
        super("gregtech_naturebound", 0x7FBF7F);
    }

    @Override
    public void onUpdate(ItemStack tool, World world, Entity entity, int itemSlot, boolean isSelected) {
        if (world.isRemote || !(entity instanceof EntityLivingBase player)) return;
        if (random.nextInt(400) != 0) return;

        net.minecraft.block.material.Material below = world.getBlockState(entity.getPosition().down()).getMaterial();
        if (below == net.minecraft.block.material.Material.GRASS ||
                below == net.minecraft.block.material.Material.LEAVES) {
            ToolHelper.healTool(tool, random.nextInt(2) + 1, player);
        } else {
            ToolHelper.damageTool(tool, 1, player);
        }
    }
}
