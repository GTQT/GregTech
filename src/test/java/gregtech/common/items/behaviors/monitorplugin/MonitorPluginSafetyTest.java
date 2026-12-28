package gregtech.common.items.behaviors.monitorplugin;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorPluginSafetyTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void advancedMonitorGuardsInteractionAndRefreshesLifecycleGeneration() {
        assertTrue(AdvancedMonitorPluginBehavior.canModifyInteraction(false, true, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(true, true, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(false, false, true));
        assertFalse(AdvancedMonitorPluginBehavior.canModifyInteraction(false, true, false));

        assertTrue(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(false, 1L, 1L));
        assertFalse(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(true, 4L, 4L));
        assertTrue(AdvancedMonitorPluginBehavior.shouldRefreshFormedPositions(true, 5L, 4L));
    }

    @Test
    void textEditsBindToOneLineAndKeepSixteenArgbValues() {
        TextPluginBehavior plugin = (TextPluginBehavior) new TextPluginBehavior().createPlugin();
        NBTTagCompound data = new NBTTagCompound();
        plugin.readFromNBT(data);
        String limit = new String(new char[100]).replace('\0', 'x');
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            plugin.applyConfig(30, buf.writeString(limit));
            buf.clear();
            buf.writeInt(0x80123456);
            plugin.applyConfig(31, buf);
            plugin.setText(15, limit + "x", 0);
            plugin.applyConfig(32, buf.writeString("invalid"));
            assertEquals(limit, data.getString("t15"));
            assertFalse(data.hasKey("t16"));
            assertEquals(16, data.getIntArray("color").length);
            TextPluginBehavior restored = new TextPluginBehavior();
            restored.readFromNBT(data);
            assertEquals("", restored.texts[0]);
            assertEquals(limit, restored.texts[15]);
            assertEquals(0x80123456, restored.colors[15]);
        } finally {
            buf.release();
        }
    }

    @Test
    void pictureUpdatesRejectOutOfRangeValuesAndPersistConfirmedUrl() {
        OnlinePicPluginBehavior plugin = new OnlinePicPluginBehavior();
        NBTTagCompound data = new NBTTagCompound();
        plugin.readFromNBT(data);
        String limit = new String(new char[200]).replace('\0', 'x');
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            plugin.applyConfig(0, buf.writeString(limit));
            plugin.setConfig(limit, 180, 0.05f, 1, true, false);
            plugin.setConfig(limit + "x", 0, 1, 1, false, true);
            buf.writeFloat(181);
            plugin.applyConfig(1, buf);
            buf.writeFloat(-1);
            plugin.applyConfig(2, buf);
            buf.writeByte(2);
            plugin.applyConfig(5, buf);
            OnlinePicPluginBehavior restored = new OnlinePicPluginBehavior();
            restored.readFromNBT(data);
            assertEquals(limit, restored.url);
            assertEquals(180f, restored.rotation);
            assertEquals(0.05f, restored.scaleX);
            assertTrue(restored.flippedX);
            assertFalse(restored.flippedY);
        } finally {
            buf.release();
        }
    }

    @Test
    void invalidStringPrefixesAndTrailingBytesCannotCommitDrafts() {
        TextPluginBehavior text = (TextPluginBehavior) new TextPluginBehavior().createPlugin();
        OnlinePicPluginBehavior pic = new OnlinePicPluginBehavior();
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeLong(-1L);
            text.applyConfig(0, buf);
            buf.clear();
            buf.writeString("not confirmed").writeByte(1);
            pic.applyConfig(0, buf);
            buf.clear();
            text.applyConfig(0, buf.writeString(new String(new char[101]).replace('\0', 'x')));
            assertEquals("", text.texts[0]);
            assertEquals("", pic.url);
        } finally {
            buf.release();
        }
    }

    @Test
    void oversizedSavedValuesCannotEscapeOntoTheWire() {
        NBTTagCompound data = new NBTTagCompound();
        String longString = new String(new char[201]).replace('\0', 'x');
        data.setString("url", longString);
        data.setString("t0", longString);
        data.setFloat("scaleY", 1.01f);
        TextPluginBehavior text = new TextPluginBehavior();
        OnlinePicPluginBehavior pic = new OnlinePicPluginBehavior();
        text.readFromNBT(data);
        pic.readFromNBT(data);
        assertEquals(100, text.texts[0].length());
        assertEquals("", pic.url);
        assertEquals(1f, pic.scaleY);
    }
}
