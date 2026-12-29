package gregtech.common.items.behaviors;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.common.mui.clipboard.ClipboardData;
import gregtech.common.mui.clipboard.ClipboardEditor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;

import codechicken.lib.raytracer.RayTracer;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import static gregtech.common.metatileentities.MetaTileEntities.CLIPBOARD_TILE;

public class ClipboardBehavior implements IItemBehaviour, ItemUIFactory {

    public static final int MAX_PAGES = ClipboardData.MAX_PAGES;

    @Override
    public ModularPanel buildUI(HandGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        return ClipboardEditor.held(guiData, syncManager, settings);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack heldItem = player.getHeldItem(hand);
        if (!world.isRemote && !player.isSpectator() && MetaItems.CLIPBOARD.isItemEqual(heldItem)) {
            RayTraceResult hit = RayTracer.retrace(player);
            if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
                if (ClipboardData.initialize(heldItem)) player.inventory.markDirty();
                MetaItemGuiFactory.open(player, hand);
            }
        }
        return ActionResult.newResult(EnumActionResult.SUCCESS, heldItem);
    }

    @Override
    public ActionResult<ItemStack> onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                             EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        if (world.isRemote || facing.getAxis() == EnumFacing.Axis.Y || player.isSpectator() ||
                !MetaItems.CLIPBOARD.isItemEqual(held)) {
            return ActionResult.newResult(EnumActionResult.PASS, held);
        }
        IBlockState support = world.getBlockState(pos);
        BlockPos target = pos.offset(facing);
        if (support.getBlock().isAir(support, world, pos) || !support.isSideSolid(world, pos, facing) ||
                !world.isAirBlock(target) || !world.isBlockModifiable(player, target) ||
                !player.canPlayerEdit(target, facing, held)) {
            return ActionResult.newResult(EnumActionResult.PASS, held);
        }
        IBlockState state = GregTechAPI.mteManager.getRegistry(GTValues.MODID).getBlock().getDefaultState();
        if (!world.setBlockState(target, state)) return ActionResult.newResult(EnumActionResult.FAIL, held);
        if (!(world.getTileEntity(target) instanceof IGregTechTileEntity holder) ||
                !(holder.setMetaTileEntity(CLIPBOARD_TILE) instanceof MetaTileEntityClipboard clipboard)) {
            if (world.getBlockState(target).getBlock() == state.getBlock()) world.setBlockToAir(target);
            return ActionResult.newResult(EnumActionResult.FAIL, held);
        }
        ItemStack placed = held.copy();
        placed.setCount(1);
        clipboard.initializeClipboard(placed);
        clipboard.setFrontFacing(facing.getOpposite());
        if (!player.isCreative()) held.shrink(1);
        return ActionResult.newResult(EnumActionResult.SUCCESS, held);
    }
}
