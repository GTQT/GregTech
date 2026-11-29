package gregtech.common.items.behaviors;

import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockRelocator;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Multiblock mover item behavior: translates clicks into server mover session actions (select, confirm, cancel).
 */
public final class MultiblockMoverBehavior implements IItemBehaviour {

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack mover = player.getHeldItem(hand);
        if (!world.isRemote && player instanceof EntityPlayerMP serverPlayer) {
            if (player.isSneaking()) {
                MoverSessionManager.INSTANCE.cancel(serverPlayer, mover, true,
                        "gregtech.multiblock_mover.cancelled");
            } else if (MoverSessionManager.INSTANCE.hasSession(serverPlayer)) {
                MoverSessionManager.INSTANCE.confirm(serverPlayer, mover,
                        MoverTransform.resolveTarget(serverPlayer, null, 1.0F));
            } else {
                return pass(mover);
            }
        }
        return success(mover);
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos,
                                           EnumFacing side, float hitX, float hitY, float hitZ,
                                           EnumHand hand) {
        ItemStack mover = player.getHeldItem(hand);
        if (world.isRemote) {
            return MoverSessionManager.hasBinding(mover) || isControllerAt(world, pos)
                    ? EnumActionResult.SUCCESS
                    : EnumActionResult.PASS;
        }
        if (!(player instanceof EntityPlayerMP serverPlayer)) return EnumActionResult.FAIL;

        if (player.isSneaking()) {
            MoverSessionManager.INSTANCE.cancel(serverPlayer, mover, true,
                    "gregtech.multiblock_mover.cancelled");
        } else if (MoverSessionManager.INSTANCE.hasSession(serverPlayer)) {
            MoverSessionManager.INSTANCE.confirm(serverPlayer, mover, pos.offset(side));
        } else {
            MoverSessionManager.INSTANCE.select(serverPlayer, mover, pos);
        }
        return EnumActionResult.SUCCESS;
    }

    private static boolean isControllerAt(World world, BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        return tile instanceof IGregTechTileEntity gregTechTile
                && gregTechTile.getMetaTileEntity() instanceof MultiblockControllerBase;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, List<String> lines) {
        lines.add(LocalizationUtils.format("gregtech.multiblock_tool.mover.tooltip.air_target",
                ConfigHolder.multiblockMover.airTargetDistance));
        lines.add(LocalizationUtils.format("gregtech.multiblock_tool.mover.tooltip.energy",
                MultiblockRelocator.ENERGY_CAPACITY));
        lines.add(LocalizationUtils.format("gregtech.multiblock_tool.mover.tooltip.rotation"));
    }
}
