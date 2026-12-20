package gregtech.api.pattern.element.impl;

import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.Set;

/**
 * Element that matches one or more specific block states.
 */
public class BlockElement implements ITypedStructureElement<Object> {

    private final IBlockState[] states;
    private final StructureElementPreview preview;

    public BlockElement(IBlockState... states) {
        Objects.requireNonNull(states, "BlockElement states must not be null");
        this.states = states.clone();
        for (IBlockState state : this.states) {
            Objects.requireNonNull(state, "BlockElement state must not be null");
        }
        this.preview = StructureElementPreview.of(this::getCandidates);
    }

    @Override
    public boolean check(StructureEvaluationContext<Object> context) {
        IBlockState worldState = context.getBlockState();
        for (IBlockState state : states) {
            if (Objects.equals(worldState, state)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Set<StructureElementCapability> getCapabilities() {
        return StructureElementCapability.snapshotSafe();
    }

    @Override
    public BlockInfo[] getCandidates() {
        BlockInfo[] infos = new BlockInfo[states.length];
        for (int i = 0; i < states.length; i++) {
            infos[i] = new BlockInfo(states[i], null);
        }
        return infos;
    }

    @Override
    public StructureElementPreview getPreview() {
        return preview;
    }

    @Override
    public boolean placeBlock(StructureEvaluationContext<Object> context,
                              EntityPlayer player) {
        World world = context.getWorld();
        if (world == null || states.length == 0 || !world.isBlockLoaded(context.getPos(), false)) {
            return false;
        }
        return world.setBlockState(context.getPos(), states[0]);
    }

    @Override
    public boolean placeBlock(@NotNull StructureEvaluationContext<Object> context,
                              @NotNull EntityPlayer player,
                              @NotNull ItemStack matchedStack) {
        World world = context.getWorld();
        if (world == null || states.length == 0 || !world.isBlockLoaded(context.getPos(), false)) {
            return false;
        }
        IBlockState chosen = states[0];
        if (!matchedStack.isEmpty()) {
            for (IBlockState candidate : states) {
                Item item = Item.getItemFromBlock(candidate.getBlock());
                if (item != null && ItemStack.areItemsEqual(
                        new ItemStack(item, 1, candidate.getBlock().damageDropped(candidate)), matchedStack)) {
                    chosen = candidate;
                    break;
                }
            }
        }
        return world.setBlockState(context.getPos(), chosen);
    }
}
