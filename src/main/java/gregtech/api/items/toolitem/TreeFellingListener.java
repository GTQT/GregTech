package gregtech.api.items.toolitem;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public final class TreeFellingListener {

    private static final int MAX_TREE_BLOCKS = 4096;

    private final EntityPlayerMP player;
    private final World world;
    private final ItemStack tool;
    private final Deque<BlockPos> orderedBlocks;

    private TreeFellingListener(EntityPlayerMP player, World world, ItemStack tool, Deque<BlockPos> orderedBlocks) {
        this.player = player;
        this.world = world;
        this.tool = tool;
        this.orderedBlocks = orderedBlocks;
    }

    public static void start(@NotNull IBlockState state, ItemStack tool, BlockPos start,
                             @NotNull EntityPlayerMP player) {
        World world = player.world;
        Block block = state.getBlock();
        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        List<BlockPos> visited = ToolStatMath.collectTreeOffsets(start.getX(), start.getY(), start.getZ(),
                (x, y, z) -> {
                    mutablePos.setPos(x, y, z);
                    return world.isBlockLoaded(mutablePos, false) && block == world.getBlockState(mutablePos).getBlock();
                }, MAX_TREE_BLOCKS);

        if (!visited.isEmpty()) {
            MinecraftForge.EVENT_BUS.register(
                    new TreeFellingListener(player, world, tool, new ArrayDeque<>(visited)));
        }
    }

    @SubscribeEvent
    public void onWorldTick(@NotNull TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.side == Side.SERVER) {
            if (player.isDead || player.hasDisconnected() || player.world != world || orderedBlocks.isEmpty() ||
                    tool.isEmpty()) {
                MinecraftForge.EVENT_BUS.unregister(this);
                return;
            }
            if (event.world == world) {
                ToolHelper.breakBlockRoutine(player, tool, orderedBlocks.removeLast());
            }
        }
    }
}
