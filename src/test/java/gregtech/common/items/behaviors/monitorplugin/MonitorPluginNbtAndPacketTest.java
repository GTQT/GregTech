package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MonitorPluginNbtAndPacketTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void textPlugin_createInitializesNonNullAndSetTextRejectsOutOfBounds() {
        TextPluginBehavior plugin = (TextPluginBehavior) new TextPluginBehavior().createPlugin();
        assertEquals(16, plugin.texts.length);
        assertEquals(16, plugin.colors.length);
        for (int i = 0; i < 16; i++) {
            assertEquals("", plugin.texts[i]);
            assertEquals(0xFFFFFFFF, plugin.colors[i]);
        }
        plugin.setText(-1, "bad", 0);
        plugin.setText(16, "bad", 0);
        plugin.setText(0, null, 0xFF00FF00);
        assertEquals("", plugin.texts[0]);
        assertEquals(0xFF00FF00, plugin.colors[0]);
    }

    @Test
    void textPlugin_readPluginDataRejectsMalformedCountsAndPreservesState() {
        TextPluginBehavior plugin = (TextPluginBehavior) new TextPluginBehavior().createPlugin();
        plugin.texts[0] = "keep";
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeInt(-5);
            plugin.readPluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buf);
            assertEquals("keep", plugin.texts[0]);

            buf.clear();
            buf.writeInt(Integer.MAX_VALUE);
            plugin.readPluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buf);
            assertEquals("keep", plugin.texts[0]);

            buf.clear();
            buf.writeInt(1);
            buf.writeString("hello");
            buf.writeInt(0x11223344);
            plugin.readPluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buf);
            assertArrayEquals(new String[] { "hello" }, plugin.texts);
            assertArrayEquals(new int[] { 0x11223344 }, plugin.colors);
        } finally {
            buf.release();
        }
    }

    @Test
    void textPlugin_readFromNbtNormalizesMismatchedColorArrayLength() {
        TextPluginBehavior plugin = new TextPluginBehavior();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("t0", "line0");
        tag.setIntArray("color", new int[] { 0x123456 });
        plugin.readFromNBT(tag);
        assertEquals(16, plugin.texts.length);
        assertEquals(16, plugin.colors.length);
        assertEquals("line0", plugin.texts[0]);
        assertEquals(0x123456, plugin.colors[0]);
        assertEquals(0xFFFFFFFF, plugin.colors[1]);
    }

    @Test
    void onlinePicPlugin_defaultsNonNullAnnotatesRenderAndRejectsInvalidConfig() throws Exception {
        OnlinePicPluginBehavior plugin = new OnlinePicPluginBehavior();
        assertEquals("", plugin.url);
        Method render = OnlinePicPluginBehavior.class.getMethod("renderPlugin", float.class, RayTraceResult.class);
        SideOnly sideOnly = render.getAnnotation(SideOnly.class);
        assertNotNull(sideOnly);
        assertEquals(Side.CLIENT, sideOnly.value());

        plugin.setConfig(null, 0.0F, 1.0F, 1.0F, false, false);
        plugin.setConfig(new String(new char[201]).replace('\0', 'a'), 0.0F, 1.0F, 1.0F, false, false);
        plugin.setConfig("https://example.com/a.png", Float.NaN, 1.0F, 1.0F, false, false);
        plugin.setConfig("https://example.com/a.png", 0.0F, Float.POSITIVE_INFINITY, 1.0F, false, false);
        plugin.setConfig("https://example.com/a.png", 0.0F, 1.0F, Float.NaN, false, false);
        assertEquals("", plugin.url);

        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("url", "https://example.com/a.png");
        nbt.setFloat("scaleX", Float.NaN);
        plugin.readFromNBT(nbt);
        assertEquals("https://example.com/a.png", plugin.url);
        assertEquals(1.0F, plugin.scaleX);
    }

    @Test
    void advancedMonitor_sanitizesInvalidNbtValues() {
        AdvancedMonitorPluginBehavior plugin = new AdvancedMonitorPluginBehavior();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setFloat("scale", 0.0F);
        tag.setInteger("rY", 999);
        tag.setInteger("rX", -999);
        tag.setFloat("spin", Float.NaN);
        plugin.readFromNBT(tag);

        NBTTagCompound saved = new NBTTagCompound();
        plugin.writeToNBT(saved);
        assertEquals(0.6F, saved.getFloat("scale"));
        assertEquals(360, saved.getInteger("rY"));
        assertEquals(-90, saved.getInteger("rX"));
        assertEquals(0.0F, saved.getFloat("spin"));
    }

    @Test
    void advancedMonitor_rejectsInvalidConfigAndOversizedValidPosPackets() {
        AdvancedMonitorPluginBehavior plugin = new AdvancedMonitorPluginBehavior();
        NBTTagCompound seed = new NBTTagCompound();
        plugin.readFromNBT(seed);

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(500);
            plugin.readPluginData(GregtechDataCodes.UPDATE_ADVANCED_VALID_POS, buf);
            assertNull(plugin.validPos);

            buf.clear();
            buf.writeFloat(Float.NaN);
            buf.writeVarInt(10).writeVarInt(10).writeFloat(0.0F).writeBoolean(true);
            plugin.readPluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buf);
            NBTTagCompound afterBad = new NBTTagCompound();
            plugin.writeToNBT(afterBad);
            assertEquals(0.6F, afterBad.getFloat("scale"));
        } finally {
            buf.release();
        }
    }
}
