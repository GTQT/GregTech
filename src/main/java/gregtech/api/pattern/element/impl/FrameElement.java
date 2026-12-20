package gregtech.api.pattern.element.impl;

import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.unification.material.Material;
import gregtech.api.util.BlockInfo;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Objects;

/**
 * Direct element for frame blocks and framed pipes.
 */
public class FrameElement implements ITypedStructureElement<Object> {

    private final Material[] frameMaterials;
    private final IBlockState[] frameStates;
    private final StructureElementPreview preview;

    public FrameElement(Material... frameMaterials) {
        Objects.requireNonNull(frameMaterials, "frameMaterials must not be null");
        this.frameMaterials = Arrays.stream(frameMaterials)
                .filter(Objects::nonNull)
                .toArray(Material[]::new);
        this.frameStates = new IBlockState[this.frameMaterials.length];
        for (int i = 0; i < this.frameMaterials.length; i++) {
            Material material = this.frameMaterials[i];
            if (!MetaBlocks.FRAMES.containsKey(material)) {
                throw new IllegalArgumentException("Unregistered frame material: " + material);
            }
            this.frameStates[i] = MetaBlocks.FRAMES.get(material).getBlock(material);
        }
        this.preview = StructureElementPreview.of(this::getCandidates);
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        if (ArrayUtils.contains(frameStates, context.getBlockState())) {
            return true;
        }
        return isFramePipe(context.getTileEntity());
    }

    @Override
    public BlockInfo[] getCandidates() {
        return Arrays.stream(frameStates)
                .map(state -> new BlockInfo(state, null))
                .toArray(BlockInfo[]::new);
    }

    @Override
    public StructureElementPreview getPreview() {
        return preview;
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player) {
        return placeBlock(context, player, ItemStack.EMPTY);
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player,
                              @NotNull ItemStack matchedStack) {
        World world = context.getWorld();
        if (world == null || frameStates.length == 0 || !world.isBlockLoaded(context.getPos(), false)) {
            return false;
        }
        IBlockState chosen = frameStates[0];
        if (!matchedStack.isEmpty()) {
            for (IBlockState state : frameStates) {
                Item item = Item.getItemFromBlock(state.getBlock());
                if (item != null && ItemStack.areItemsEqual(
                        new ItemStack(item, 1, state.getBlock().damageDropped(state)), matchedStack)) {
                    chosen = state;
                    break;
                }
            }
        }
        return world.setBlockState(context.getPos(), chosen);
    }

    private boolean isFramePipe(TileEntity tileEntity) {
        if (!(tileEntity instanceof IPipeTile<?, ?>)) {
            return false;
        }
        return ArrayUtils.contains(frameMaterials, ((IPipeTile<?, ?>) tileEntity).getFrameMaterial());
    }
}
