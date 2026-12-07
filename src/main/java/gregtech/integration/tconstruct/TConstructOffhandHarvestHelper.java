package gregtech.integration.tconstruct;

import gregtech.api.items.toolitem.IGTTool;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import slimeknights.tconstruct.library.tools.TinkerToolCore;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Isolated Tinkers' Construct off-hand harvest helper so early mixins on {@link EntityPlayer} and
 * {@link net.minecraftforge.common.ForgeHooks} never resolve TiC classes when Tinkers' Construct is not installed.
 */
public final class TConstructOffhandHarvestHelper {

    private TConstructOffhandHarvestHelper() {}

    public static boolean canOffHandHarvest(EntityPlayer player, IBlockState state) {
        ItemStack mainhand = player.getHeldItemMainhand();
        ItemStack offhand = player.getHeldItemOffhand();
        if (offhand.isEmpty()) return false;
        return mainhand.getItem() instanceof IGTTool &&
                offhand.getItem() instanceof TinkerToolCore &&
                ToolHelper.canHarvest(offhand, state);
    }

    public static boolean canOffHandHarvest(EntityPlayer player, IBlockAccess world, BlockPos pos) {
        if (pos == null) return false;
        ItemStack mainhand = player.getHeldItemMainhand();
        ItemStack offhand = player.getHeldItemOffhand();
        if (offhand.isEmpty()) return false;
        if (mainhand.getItem() instanceof IGTTool && offhand.getItem() instanceof TinkerToolCore) {
            return ToolHelper.canHarvest(offhand, world.getBlockState(pos));
        }
        return false;
    }
}
