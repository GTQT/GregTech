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
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Direct element backed by a pure block-state predicate.
 */
public class BlockPredicateElement implements ITypedStructureElement<Object> {

    @NotNull
    private final Predicate<IBlockState> predicate;
    @Nullable
    private final Supplier<BlockInfo[]> candidates;
    @NotNull
    private final StructureElementPreview preview;

    public BlockPredicateElement(@NotNull Predicate<IBlockState> predicate,
                                 @Nullable Supplier<BlockInfo[]> candidates) {
        this.predicate = Objects.requireNonNull(predicate, "predicate must not be null");
        this.candidates = candidates;
        this.preview = candidates == null
                ? StructureElementPreview.empty()
                : StructureElementPreview.of(candidates);
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        return predicate.test(context.getBlockState());
    }

    @Override
    public Set<StructureElementCapability> getCapabilities() {
        return StructureElementCapability.snapshotSafe();
    }

    @Override
    public BlockInfo[] getCandidates() {
        if (candidates == null) {
            return new BlockInfo[0];
        }
        BlockInfo[] result = candidates.get();
        return result == null ? new BlockInfo[0] : result.clone();
    }

    @NotNull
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
        if (world == null || !world.isBlockLoaded(context.getPos(), false)) {
            return false;
        }
        BlockInfo[] infos = getCandidates();
        if (infos.length == 0) {
            return false;
        }
        IBlockState chosen = null;
        for (BlockInfo info : infos) {
            if (info == null || info.getBlockState() == null) {
                continue;
            }
            if (chosen == null) {
                chosen = info.getBlockState();
            }
            if (!matchedStack.isEmpty()) {
                IBlockState st = info.getBlockState();
                Item item = Item.getItemFromBlock(st.getBlock());
                if (item != null && ItemStack.areItemsEqual(
                        new ItemStack(item, 1, st.getBlock().damageDropped(st)), matchedStack)) {
                    chosen = st;
                    break;
                }
            }
        }
        return chosen != null && world.setBlockState(context.getPos(), chosen);
    }
}
