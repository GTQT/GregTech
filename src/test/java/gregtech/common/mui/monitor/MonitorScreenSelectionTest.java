package gregtech.common.mui.monitor;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.util.FacingPos;
import gregtech.common.items.behaviors.monitorplugin.TextPluginBehavior;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorScreenSelectionTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void selectedCoverKeepsItsBlockAndFaceAcrossReordering() {
        BlockPos pos = new BlockPos(-32, 78, 129);
        FacingPos north = new FacingPos(pos, EnumFacing.NORTH);
        FacingPos south = new FacingPos(pos, EnumFacing.SOUTH);
        List<FacingPos> options = Arrays.asList(north, south, new FacingPos(pos.up(), EnumFacing.NORTH));
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            MonitorScreenSync.writeKey(buf, options.get(0));
            Collections.reverse(options);
            FacingPos decoded = MonitorScreenSync.readKey(buf);
            assertEquals(north, decoded);
            assertEquals(2, options.indexOf(decoded));
            assertFalse(Collections.singleton(south).contains(decoded));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test
    void invalidFacesAreNeverWrappedAndTruncatedKeysAreRejected() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeBlockPos(BlockPos.ORIGIN);
            assertNull(MonitorScreenSync.readKey(buf));
            buf.writeByte(6);
            assertNull(MonitorScreenSync.readKey(buf));
            buf.writeBlockPos(BlockPos.ORIGIN);
            buf.writeByte(-1);
            assertNull(MonitorScreenSync.readKey(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void generationAndBothIdentitiesMustMatchEvenWhenReinstallingTheSameType() {
        MonitorPluginBaseBehavior first = new TextPluginBehavior().createPlugin();
        MonitorPluginBaseBehavior second = first.createPlugin();
        ItemStack stack = new ItemStack(Items.PAPER);
        assertTrue(PluginSyncHandler.matches(3, 3, first, first, stack, stack));
        assertFalse(PluginSyncHandler.matches(3, 4, first, first, stack, stack));
        assertFalse(PluginSyncHandler.matches(3, 3, first, second, stack, stack));
        assertFalse(PluginSyncHandler.matches(3, 3, first, first, stack, stack.copy()));
        stack.setCount(0);
        assertFalse(PluginSyncHandler.matches(3, 3, first, first, stack, stack));
    }
}
