package gregtech.common.items.behaviors.monitorplugin;

import gregtech.common.items.behaviors.monitorplugin.MonitorView.Action;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorViewTest {

    private static MonitorView machine(long revision, int progress, boolean enabled) {
        return MonitorView.machine(revision, new BlockPos(-11, 64, 23), "machine.name", true, true, true,
                enabled, progress, 100, 1L << 34, 1L << 40);
    }

    @Test
    void partIndicesUseCommittedMembersInHashThenPackedPositionOrder() {
        BlockPos host = BlockPos.ORIGIN;
        BlockPos first = new BlockPos(-1, 0, 0);
        BlockPos second = new BlockPos(0, 1, 0);
        BlockPos third = new BlockPos(31, 0, 0);
        assertEquals(second.hashCode(), third.hashCode());
        assertTrue(second.toLong() < third.toLong());
        List<BlockPos> parts = Arrays.asList(third, first, second);
        Function<BlockPos, BlockPos> pos = Function.identity();
        assertSame(host, MonitorViewProvider.select(host, 0, false, parts, pos));
        assertSame(first, MonitorViewProvider.select(host, 1, true, parts, pos));
        assertSame(second, MonitorViewProvider.select(host, 2, true, parts, pos));
        assertSame(third, MonitorViewProvider.select(host, 3, true, parts, pos));
        assertNull(MonitorViewProvider.select(host, 1, false, parts, pos));
        assertNull(MonitorViewProvider.select(host, -1, true, parts, pos));
        assertNull(MonitorViewProvider.select(host, 4, true, parts, pos));
    }

    @Test
    void unavailableProvidersNeverReuseReplacementRevisionsOrOfferActions() {
        FakeGuiPluginBehavior plugin = new FakeGuiPluginBehavior();
        MonitorViewProvider provider = new MonitorViewProvider();
        MonitorView first = provider.capture(plugin, 0);
        MonitorView replacement = new MonitorViewProvider().capture(new FakeGuiPluginBehavior(), 0);
        assertFalse(first.available());
        assertNull(first.pos);
        assertNull(first.hit(false, true, 0.5, 0.5));
        assertFalse(first.accepts(first.revision, Action.OPEN, Action.OPEN, false, true, true, true, true));
        assertNotEquals(first.revision, replacement.revision);
        assertEquals(first.revision, provider.capture(plugin, 0).revision);
        provider.invalidate();
        assertNotEquals(first.revision, provider.capture(plugin, 0).revision);
    }

    @Test
    void displayedControlUsesTheSameCenteredCoordinatesForHoverAndBothSneakClicks() {
        MonitorView enabled = machine(3, 5, true);
        MonitorView disabled = machine(4, 5, false);
        assertTrue(enabled.overButton(0.5, 0.7));
        assertFalse(enabled.overButton(0.5, 0.6));
        assertEquals(Action.DISABLE, enabled.hit(true, true, 0.5, 0.7));
        assertEquals(Action.ENABLE, disabled.hit(true, false, 0.5, 0.7));
        assertEquals(Action.OPEN, enabled.hit(false, true, 0.5, 0.7));
        assertNull(enabled.hit(false, false, 0.5, 0.7));
        assertNull(enabled.hit(false, true, 0.5, 0.1));
        assertNull(enabled.hit(true, true, 0.5, 0.6));
        assertNull(enabled.hit(true, false, Double.NaN, 0.7));
    }

    @Test
    void actionsRequireCurrentRevisionMatchingHitReachAndAllPermissions() {
        MonitorView live = machine(17, 2, false);
        Action action = Action.ENABLE;
        assertTrue(live.accepts(17, action, action, false, true, true, true, true));
        assertFalse(live.accepts(16, action, action, false, true, true, true, true));
        assertFalse(live.accepts(17, action, Action.OPEN, false, true, true, true, true));
        assertFalse(live.accepts(17, action, action, true, true, true, true, true));
        assertFalse(live.accepts(17, action, action, false, false, true, true, true));
        assertFalse(live.accepts(17, action, action, false, true, false, true, true));
        assertFalse(live.accepts(17, action, action, false, true, true, false, true));
        assertFalse(live.accepts(17, action, action, false, true, true, true, false));
        assertFalse(live.accepts(17, Action.DISABLE, Action.DISABLE, false, true, true, true, true));
        assertNull(Action.fromWire(255));
        assertTrue(live.accepts(17, Action.OPEN, Action.OPEN, false, true, true, true, true));
    }

    @Test
    void initialAndIncrementalSnapshotsPreserveIdentityAndIgnoreStaleUpdates() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            MonitorView first = machine(8, 1, true);
            first.write(buf, null);
            MonitorView current = MonitorView.read(buf, MonitorView.unavailable(0));
            assertEquals(first.pos, current.pos);
            assertEquals(first.title, current.title);
            assertEquals(0, first.changes(current));
            MonitorView next = machine(8, 12, true);
            next.write(buf, first);
            assertEquals(18, buf.readableBytes());
            MonitorView updated = MonitorView.read(buf, current);
            assertEquals(12, updated.progress);
            assertEquals(1L << 34, updated.energy);
            assertEquals(1L << 40, updated.capacity);
            next.write(buf, first);
            MonitorView replacement = machine(9, 1, true);
            assertSame(replacement, MonitorView.read(buf, replacement));
            first.write(buf, null);
            assertSame(replacement, MonitorView.read(buf, replacement));
            MonitorView.unavailable(10).write(buf, replacement);
            assertFalse(MonitorView.read(buf, replacement).available());
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void fullSnapshotsBoundTheTitleAndRejectUnknownFields() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            String title = new String(new char[512]).replace('\0', 'm');
            MonitorView first = MonitorView.machine(5, BlockPos.ORIGIN, title, false, false,
                    false, false, 0, 0, 8, 12);
            first.write(buf, null);
            MonitorView current = MonitorView.read(buf, MonitorView.unavailable(0));
            assertEquals(128, current.title.length());
            assertNull(current.hit(false, true, 0.5, 0.5));
            assertNull(current.hit(true, true, 0.5, 0.7));
            buf.writeBoolean(false).writeLong(5).writeByte(128);
            assertThrows(DecoderException.class, () -> MonitorView.read(buf, current));
        } finally {
            buf.release();
        }
    }

    @Test
    void itemPartConfigurationRejectsNegativeUnknownAndMalformedWrites() {
        FakeGuiPluginBehavior plugin = new FakeGuiPluginBehavior();
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("part", -1);
        plugin.readFromNBT(data);
        plugin.writeToNBT(data);
        assertEquals(0, data.getInteger("part"));
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeInt(12);
            plugin.applyConfig(0, buf);
            assertEquals(12, data.getInteger("part"));
            plugin.setConfig(-1);
            buf.writeInt(1);
            plugin.applyConfig(1, buf);
            buf.writeByte(1);
            plugin.applyConfig(0, buf);
            assertEquals(12, data.getInteger("part"));
        } finally {
            buf.release();
        }
    }
}
