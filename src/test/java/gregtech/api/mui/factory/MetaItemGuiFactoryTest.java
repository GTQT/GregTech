package gregtech.api.mui.factory;

import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.mui.factory.MetaItemGuiFactory.MetaItemHandGuiData;
import gregtech.api.mui.factory.MetaItemGuiFactory.Support;
import gregtech.api.util.GTLog;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.network.ModularNetwork;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaItemGuiFactoryTest {

    private static StandardMetaItem testMetaItem;
    private static ItemUIFactory factoryA, factoryB;
    private Logger previousLogger;
    private List<String> warnLogs;

    @BeforeAll
    static void registerTestMetaItem() {
        factoryA = uiFactory("meta_ui_a");
        factoryB = uiFactory("meta_ui_b");
        testMetaItem = new StandardMetaItem();
        testMetaItem.setRegistryName(new ResourceLocation("gt_meta_gui_factory_test", "meta_item"));
        testMetaItem.addItem(1, "ui_item_a").addComponents(factoryA);
        testMetaItem.addItem(2, "ui_item_b").addComponents(factoryB);
        testMetaItem.addItem(3, "no_ui_item");
        ForgeRegistries.ITEMS.register(testMetaItem);
    }
    @BeforeEach
    void captureWarnings() {
        previousLogger = GTLog.logger;
        warnLogs = new ArrayList<>();
        GTLog.logger = mock(Logger.class, inv -> {
            if ("warn".equals(inv.getMethod().getName())) warnLogs.add(Arrays.toString(inv.getArguments()));
            return inv.getMethod().getReturnType() == boolean.class ? Boolean.FALSE : null;
        });
    }
    @AfterEach
    void restoreLogger() { GTLog.logger = previousLogger; }

    @Test
    void validMetaItemResolvesFactoryAndRoundTripsExpectedIdentity() {
        TestPlayer player = new TestPlayer(new MinimalWorld(false));
        ItemStack stackA = new ItemStack(testMetaItem, 1, 1);
        player.inventory.currentItem = 2;
        player.setHeldItem(EnumHand.MAIN_HAND, stackA);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        Support.writeGuiData(new MetaItemHandGuiData(player, EnumHand.MAIN_HAND, 2, testMetaItem, 1), buf);
        HandGuiData decoded = Support.readGuiData(player, buf);
        assertEquals(0, buf.readableBytes());
        assertSame(factoryA, Support.getGuiHolder(decoded));
        assertTrue(Support.canInteractWith(player, decoded));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("storedTime", 123);
        stackA.setTagCompound(tag);
        assertTrue(Support.canInteractWith(player, decoded));
        assertTrue(warnLogs.isEmpty());
    }

    @Test
    void staleSwappedClientDismissesLocallyWithoutClosingServerChestB() {
        TestPlayer serverPlayer = new TestPlayer(new MinimalWorld(false));
        Container chestB = mock(Container.class);
        serverPlayer.openContainer = chestB;
        EntityPlayerSP clientPlayer = mock(EntityPlayerSP.class);
        clientPlayer.world = new MinimalWorld(true);
        clientPlayer.inventory = new InventoryPlayer(clientPlayer);
        clientPlayer.inventoryContainer = mock(Container.class);
        when(clientPlayer.getHeldItem(EnumHand.MAIN_HAND)).thenReturn(new ItemStack(Items.STICK));
        when(clientPlayer.getName()).thenReturn("client_sp");

        MetaItemHandGuiData staleData = new MetaItemHandGuiData(clientPlayer, EnumHand.MAIN_HAND, 0, testMetaItem, 1);
        IGuiHolder<HandGuiData> holder = Support.getGuiHolder(staleData);
        assertNotSame(factoryA, holder);
        assertSame(holder, Support.getGuiHolder(staleData));
        assertEquals(1, warnLogs.size());
        assertFalse(Support.canInteractWith(clientPlayer, staleData));

        ModularSyncManager clientSync = new ModularSyncManager(true);
        ModularContainer staleClient = buildStaleContainer(holder, staleData, clientPlayer, clientSync);
        clientPlayer.openContainer = staleClient;
        ModularNetwork.CLIENT.activate(9001, clientSync);
        try { clientSync.onOpen(); } finally { ModularNetwork.CLIENT.closeAll(clientPlayer, false); }
        verify(clientPlayer, never()).closeScreen();
        verify(clientPlayer).closeScreenAndDropStack();
        assertTrue(clientSync.isDisposed());
        assertSame(clientPlayer.inventoryContainer, clientPlayer.openContainer);
        assertSame(chestB, serverPlayer.openContainer);
        assertEquals(0, serverPlayer.closeCount);

        MetaItemHandGuiData serverData = new MetaItemHandGuiData(serverPlayer, EnumHand.MAIN_HAND, 0, testMetaItem, 1);
        ModularContainer staleServer = buildStaleContainer(holder, serverData, serverPlayer, new ModularSyncManager(false));
        staleServer.onModularContainerOpened();
        assertSame(chestB, serverPlayer.openContainer);
        assertEquals(0, serverPlayer.closeCount);
        serverPlayer.openContainer = staleServer;
        staleServer.onModularContainerOpened();
        assertEquals(1, serverPlayer.closeCount);
    }

    @Test
    void staleDifferentMetaItemOrHotbarSlotAbortsSafely() {
        TestPlayer player = new TestPlayer(new MinimalWorld(false));
        player.inventory.currentItem = 0;
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(testMetaItem, 1, 2));
        MetaItemHandGuiData expectedA = new MetaItemHandGuiData(player, EnumHand.MAIN_HAND, 0, testMetaItem, 1);
        IGuiHolder<HandGuiData> swappedMetaHolder = Support.getGuiHolder(expectedA);
        assertNotSame(factoryA, swappedMetaHolder);
        assertNotSame(factoryB, swappedMetaHolder);
        assertFalse(Support.canInteractWith(player, expectedA));
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(testMetaItem, 1, 1));
        player.inventory.currentItem = 3;
        MetaItemHandGuiData wrongSlot = new MetaItemHandGuiData(player, EnumHand.MAIN_HAND, 0, testMetaItem, 1);
        assertNotSame(factoryA, Support.getGuiHolder(wrongSlot));
        assertFalse(Support.canInteractWith(player, wrongSlot));
        assertEquals(null, Support.prepareServerOpen(player, EnumHand.MAIN_HAND));
        assertEquals(3, warnLogs.size());
    }

    private static ModularContainer buildStaleContainer(IGuiHolder<HandGuiData> holder, HandGuiData data, EntityPlayer player, ModularSyncManager sync) {
        UISettings settings = new UISettings();
        ModularPanel panel = holder.buildUI(data, new PanelSyncManager(sync, true), settings);
        assertFalse(settings.canPlayerInteractWithUI(player));
        assertTrue(settings.hasCustomContainer());
        ModularContainer container = settings.createContainer();
        container.construct(player, sync, settings, panel.getName(), data);
        return container;
    }

    private static ItemUIFactory uiFactory(String name) {
        return new ItemUIFactory() {
            @Override public ModularPanel buildUI(HandGuiData d, PanelSyncManager s, UISettings u) { return ModularPanel.defaultPanel(name, 100, 100); }
        };
    }
    private static final class TestPlayer extends EntityPlayer {
        private int closeCount;
        private TestPlayer(World world) { super(world, new GameProfile(UUID.randomUUID(), "meta_gui_test")); }
        @Override public void closeScreen() { closeCount++; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
    }
    private static final class MinimalWorld extends World {
        private MinimalWorld(boolean remote) { super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(), new Profiler(), remote); }
        @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }
}
