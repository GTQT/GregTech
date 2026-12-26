package gregtech.integration.tconstruct.traits;

import gregtech.api.metatileentity.MachineBlockHighlighter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.BlockEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;

import java.util.List;

/**
 * Highlights nearby ores when an ore is broken, reusing GT's block highlighter. Assigned to high-tier materials.
 */
public class TraitOreInsight extends AbstractTrait {

    private static final int MAX_HIGHLIGHTED = 64;

    public TraitOreInsight() {
        super("gregtech_ore_insight", 0x8FD8FF);
    }

    @Override
    public void blockHarvestDrops(ItemStack tool, BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote || !TraitResourceHelper.isOreState(event.getState())) return;

        EntityPlayer player = event.getHarvester();
        if (player == null) return;

        int harvestLevel = TraitResourceHelper.getToolHarvestLevel(tool);
        int radius = TraitMathHelper.calcOreInsightRadius(harvestLevel);
        List<BlockPos> ores = TraitResourceHelper.collectNearbyOres(
                event.getWorld(), event.getPos(), radius, MAX_HIGHLIGHTED);
        for (BlockPos pos : ores) {
            MachineBlockHighlighter.highlight(player, pos);
        }
    }
}
