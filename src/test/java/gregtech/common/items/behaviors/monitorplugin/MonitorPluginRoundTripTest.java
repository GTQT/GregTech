package gregtech.common.items.behaviors.monitorplugin;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonitorPluginRoundTripTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void onlinePicPlugin_roundTripsValidNbt() {
        OnlinePicPluginBehavior plugin = new OnlinePicPluginBehavior();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("url", "https://example.com/b.png");
        tag.setFloat("rotation", 45.0F);
        tag.setFloat("scaleX", 0.5F);
        tag.setFloat("scaleY", 0.75F);
        tag.setBoolean("flippedX", true);
        tag.setBoolean("flippedY", true);
        plugin.readFromNBT(tag);
        assertEquals(45.0F, plugin.rotation);
        assertEquals(0.5F, plugin.scaleX);
        assertEquals(0.75F, plugin.scaleY);
        assertTrue(plugin.flippedX);
        assertTrue(plugin.flippedY);
        NBTTagCompound saved = new NBTTagCompound();
        plugin.writeToNBT(saved);
        assertEquals("https://example.com/b.png", saved.getString("url"));
        assertEquals(45.0F, saved.getFloat("rotation"));
        assertEquals(0.5F, saved.getFloat("scaleX"));
        assertEquals(0.75F, saved.getFloat("scaleY"));
        assertTrue(saved.getBoolean("flippedX"));
        assertTrue(saved.getBoolean("flippedY"));
    }

    @Test
    void onlinePicPlugin_resetsNonFiniteNbtValuesAndAppliesDefaults() {
        OnlinePicPluginBehavior plugin = new OnlinePicPluginBehavior();
        NBTTagCompound bad = new NBTTagCompound();
        bad.setFloat("rotation", Float.POSITIVE_INFINITY);
        bad.setFloat("scaleX", Float.NaN);
        bad.setFloat("scaleY", Float.NEGATIVE_INFINITY);
        bad.setBoolean("flippedX", false);
        bad.setBoolean("flippedY", false);
        plugin.readFromNBT(bad);
        assertEquals(0.0F, plugin.rotation);
        assertEquals(1.0F, plugin.scaleX);
        assertEquals(1.0F, plugin.scaleY);
        assertFalse(plugin.flippedX);
        assertFalse(plugin.flippedY);
        plugin.readFromNBT(new NBTTagCompound());
        assertEquals("", plugin.url);
        assertEquals(0.0F, plugin.rotation);
        assertEquals(1.0F, plugin.scaleX);
        assertEquals(1.0F, plugin.scaleY);
    }

    @Test
    void advancedMonitor_roundTripsValidNbtAndAppliesDefaultsOnEmptyTag() {
        AdvancedMonitorPluginBehavior plugin = new AdvancedMonitorPluginBehavior();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setFloat("scale", 1.5F);
        tag.setInteger("rY", 120);
        tag.setInteger("rX", -30);
        tag.setFloat("spin", 1.5F);
        tag.setBoolean("connect", true);
        plugin.readFromNBT(tag);
        NBTTagCompound saved = new NBTTagCompound();
        plugin.writeToNBT(saved);
        assertEquals(1.5F, saved.getFloat("scale"));
        assertEquals(120, saved.getInteger("rY"));
        assertEquals(-30, saved.getInteger("rX"));
        assertEquals(1.5F, saved.getFloat("spin"));
        assertTrue(saved.getBoolean("connect"));
        tag.setFloat("spin", 15.0F);
        plugin.readFromNBT(tag);
        plugin.writeToNBT(saved);
        assertEquals(0.0F, saved.getFloat("spin"));
        plugin.readFromNBT(new NBTTagCompound());
        plugin.writeToNBT(saved);
        assertEquals(0.6F, saved.getFloat("scale"));
        assertEquals(45, saved.getInteger("rY"));
        assertEquals(0, saved.getInteger("rX"));
        assertEquals(0.0F, saved.getFloat("spin"));
        assertFalse(saved.getBoolean("connect"));
    }
}
