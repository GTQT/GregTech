package gregtech.common.mui.monitor;

import gregtech.api.GregTechAPI;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.sound.ISoundManager;
import gregtech.common.items.behaviors.monitorplugin.OnlinePicPluginBehavior;
import gregtech.common.items.behaviors.monitorplugin.TextPluginBehavior;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class PluginSyncHandlerTest {

    private static StandardMetaItem plugins;

    @BeforeAll
    static void createItems() {
        plugins = new StandardMetaItem();
        plugins.addItem(1, "test_monitor_text").addComponents(new TextPluginBehavior());
        plugins.addItem(2, "test_monitor_picture").addComponents(new OnlinePicPluginBehavior());
    }

    private static MetaTileEntityMonitorScreen screen() {
        return new MetaTileEntityMonitorScreen(new ResourceLocation("gregtech", "monitor_screen_test"));
    }

    private static PluginSyncHandler handler(MetaTileEntityMonitorScreen screen, boolean client) {
        PanelSyncManager manager = new PanelSyncManager(new ModularSyncManager(client), true);
        ModularPanel panel = ModularPanel.defaultPanel("test", 1, 1);
        PluginSyncHandler handler = PluginSyncHandler.installed(screen, manager, panel);
        manager.initialize("test");
        return handler;
    }

    @Test
    void initialGenerationCarriesOnlyItemIdentityAndLiveConfigThenRemovalClearsAvailability() throws IOException {
        MetaTileEntityMonitorScreen source = screen();
        MetaTileEntityMonitorScreen target = screen();
        PluginSyncHandler server = handler(source, false);
        PluginSyncHandler client = handler(target, true);
        installWireItem(source);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            assertTrue(server.updateGeneration(true));
            server.writeGeneration(buf);
            NBTTagCompound config = verifySnapshot(new PacketBuffer(buf.duplicate()), source);
            client.readOnClient(PluginSyncHandler.GENERATION, buf);
            assertTrue(client.isAvailable());
            assertFalse(buf.isReadable());
            client.syncClientPlugin(new ItemStack(plugins, 1, 1), config);
            assertEquals("live", assertInstanceOf(TextPluginBehavior.class, target.plugin).texts[0]);
            assertFalse(server.updateGeneration(false));
            source.syncClientPlugin(ItemStack.EMPTY, null);
            assertTrue(server.updateGeneration(false));
            buf.clear();
            server.writeGeneration(buf);
            assertEquals(Long.BYTES + 1, buf.readableBytes());
            client.readOnClient(PluginSyncHandler.GENERATION, buf);
            assertFalse(client.isAvailable());
            assertFalse(buf.isReadable());
            assertNull(target.plugin);
        } finally {
            buf.release();
        }
    }

    private static void installWireItem(MetaTileEntityMonitorScreen source) {
        // Use a registered vanilla wire ID and resolve the test meta item locally, without changing Forge's registry.
        ItemStack item = new ItemStack(Items.DYE, 4, 1);
        item.getOrCreateSubCompound("monitor_plugin").setString("t0", "old");
        ((IItemHandlerModifiable) source.getItemInventory()).setStackInSlot(0, item);
        source.plugin = new TextPluginBehavior().createPlugin();
        ((TextPluginBehavior) source.plugin).texts[0] = "live";
    }

    private static NBTTagCompound verifySnapshot(PacketBuffer buf, MetaTileEntityMonitorScreen source)
            throws IOException {
        assertEquals(source.getPluginGeneration(), buf.readLong());
        assertTrue(buf.readBoolean());
        ItemStack identity = buf.readItemStack();
        assertSame(Items.DYE, identity.getItem());
        assertEquals(1, identity.getCount());
        assertEquals(1, identity.getMetadata());
        assertFalse(identity.hasTagCompound());
        NBTTagCompound config = buf.readCompoundTag();
        assertEquals("live", config.getString("t0"));
        assertEquals(16, config.getIntArray("color").length);
        assertFalse(buf.isReadable());
        return config;
    }

    @Test
    void sparseSlotMirrorsAndExplicitSnapshotsPreserveTheInstalledInstance() {
        MetaTileEntityMonitorScreen screen = screen();
        ItemStack item = new ItemStack(plugins, 1, 1);
        NBTTagCompound tag = item.getOrCreateSubCompound("monitor_plugin");
        tag.setString("t0", "first");
        screen.syncClientPlugin(item, null);
        TextPluginBehavior text = assertInstanceOf(TextPluginBehavior.class, screen.plugin);
        int[] originalColors = text.colors;
        assertSame(screen, text.getScreen());
        assertEquals("first", text.texts[0]);
        screen.syncClientPlugin(item.copy(), null);
        assertSame(text, screen.plugin);
        assertSame(originalColors, text.colors);
        NBTTagCompound full = new NBTTagCompound();
        text.writeToNBT(full);
        screen.syncClientPlugin(item, full);
        assertSame(originalColors, text.colors);
        tag.setString("t0", "second");
        screen.syncClientPlugin(item, null);
        assertSame(text, screen.plugin);
        assertEquals("second", text.texts[0]);
        NBTTagCompound config = new NBTTagCompound();
        config.setString("t0", "server");
        screen.syncClientPlugin(item, config);
        assertSame(text, screen.plugin);
        assertEquals("server", text.texts[0]);
        assertEquals("second", tag.getString("t0"));
    }

    @Test
    void typeChangeDetachesOldPluginAndEmptyOrInvalidItemsUnloadOnce() {
        MetaTileEntityMonitorScreen screen = screen();
        new QueuedUnloadTestWorld(true).placeMte(BlockPos.ORIGIN, screen);
        screen.syncClientPlugin(new ItemStack(plugins, 1, 1), null);
        MonitorPluginBaseBehavior old = screen.plugin;
        screen.syncClientPlugin(new ItemStack(plugins, 1, 2), null);
        assertNull(old.getScreen());
        OnlinePicPluginBehavior picture = assertInstanceOf(OnlinePicPluginBehavior.class, screen.plugin);
        assertSame(screen, picture.getScreen());
        screen.syncClientPlugin(ItemStack.EMPTY, null);
        assertNull(screen.plugin);
        assertNull(picture.getScreen());
        long generation = screen.getPluginGeneration();
        screen.syncClientPlugin(ItemStack.EMPTY, null);
        assertEquals(generation, screen.getPluginGeneration());
        screen.syncClientPlugin(new ItemStack(plugins, 1, 1), null);
        screen.syncClientPlugin(new ItemStack(Items.PAPER), null);
        assertNull(screen.plugin);
    }

    @Test
    void panelCanResolveReplacementEvenAfterOriginalLosesItsHolder() {
        MetaTileEntityMonitorScreen original = screen();
        QueuedUnloadTestWorld.TestHolder holder = new QueuedUnloadTestWorld(true).placeMte(BlockPos.ORIGIN, original);
        PluginSyncHandler client = handler(original, true);
        MetaTileEntityMonitorScreen replacement = screen();
        ISoundManager previous = GregTechAPI.soundManager;
        try {
            GregTechAPI.soundManager = mock(ISoundManager.class);
            holder.replace(replacement);
            assertNull(original.getWorld());
            assertSame(replacement, client.liveScreen());
            client.syncClientPlugin(new ItemStack(plugins, 1, 1), null);
            assertNull(original.plugin);
            assertSame(replacement, replacement.plugin.getScreen());
        } finally {
            GregTechAPI.soundManager = previous;
        }
    }

    @Test
    void clientReconciliationCannotInstallOnServer() {
        MetaTileEntityMonitorScreen screen = screen();
        new QueuedUnloadTestWorld().placeMte(BlockPos.ORIGIN, screen);
        screen.syncClientPlugin(new ItemStack(plugins, 1, 1), null);
        assertNull(screen.plugin);
        assertEquals(0, screen.getPluginGeneration());
    }
}
