package gregtech.common.items.behaviors;

import gregtech.api.cover.CoverRayTracer;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.util.input.KeyBind;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import org.jetbrains.annotations.NotNull;

/**
 * Logic from Susy-Core:
 * <a href=
 * "https://https://github.com/SymmetricDevs/Susy-Core/blob/main/src/main/java/supersymmetry/common/item/behavior/PipeNetPainterBehavior.java">...</a>
 */
public class PipeNetPainterBehavior extends AbstractUsableBehaviour {

    private final ItemStack empty;
    private final int color;

    public PipeNetPainterBehavior(int totalUses, ItemStack empty, int color) {
        super(totalUses);
        this.empty = empty;
        this.color = color;
    }

    void onActionDone(ItemStack stack, EntityPlayer player, EnumHand hand, int walked) {
        if (walked <= 0 || player.capabilities.isCreativeMode) {
            return;
        }
        int remaining = ItemBehaviorMath.usesLeftAfterConsume(getUsesLeft(stack), walked);
        if (remaining <= 0) {
            player.setHeldItem(hand, empty.copy());
            return;
        }
        setUsesLeft(stack, remaining);
    }

    @Override
    public EnumActionResult onItemUseFirst(@NotNull EntityPlayer player,
                                           @NotNull World world,
                                           @NotNull BlockPos pos,
                                           @NotNull EnumFacing side,
                                           float hitX, float hitY, float hitZ,
                                           @NotNull EnumHand hand) {
        if (KeyBind.TOOL_AOE_CHANGE.isKeyDown(player)) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof IPipeTile<?, ?>pipe) {
                if (world.isRemote) return EnumActionResult.SUCCESS;
                ItemStack toolStack = player.getHeldItem(hand);
                if (!player.canPlayerEdit(pos, side, toolStack) || !world.isBlockModifiable(player, pos)) {
                    return EnumActionResult.FAIL;
                }

                var block = pipe.getPipeBlock();

                CuboidRayTraceResult rayTraceResult = block.getServerCollisionRayTrace(player, pos, world);

                if (rayTraceResult == null) return EnumActionResult.FAIL;

                EnumFacing gridSide = CoverRayTracer.traceCoverSide(rayTraceResult);

                if (gridSide == null) return EnumActionResult.FAIL;

                ITraverseOption option = TraverseOptions.COLORING.get(color);
                if (option == null) return EnumActionResult.FAIL;

                int maxWalks = getUsesLeft(toolStack);
                if (maxWalks <= 0) return EnumActionResult.FAIL;

                int walkedBlocks = PipeOperationWalker.collectPipeNet(world, pos, pipe, gridSide,
                        option, maxWalks);

                onActionDone(toolStack, player, hand, walkedBlocks);

                return EnumActionResult.SUCCESS;
            }
        }
        return EnumActionResult.PASS;
    }
}
