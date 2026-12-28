package gregtech.common.mui;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityCloudComputationHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessController;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessEnergyHatch;
import gregtech.common.mui.widget.GTTextFieldWidget;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.animation.SequentialAnimator;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.DrawableStack;
import com.cleanroommc.modularui.drawable.Icon;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.TreeUtil;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.PagedWidget;
import com.cleanroommc.modularui.widgets.ScrollingTextWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class WirelessChannelPanelTest {

    private static void headless(Executable test) throws Throwable {
        var forge = FMLCommonHandler.instance();
        var previous = forge.getSidedDelegate();
        IFMLSidedHandler delegate = mock(IFMLSidedHandler.class);
        when(delegate.getSide()).thenReturn(Side.SERVER);
        var field = FMLCommonHandler.class.getDeclaredField("sidedDelegate");
        field.setAccessible(true);
        var overrides = new HashMap<>(WirelessTeamResolver.getOverrides());
        try {
            field.set(forge, delegate);
            UUID opener = new UUID(0L, 1L);
            WirelessTeamResolver.loadOverrides(Collections.singletonMap(opener, opener));
            test.execute();
        } finally {
            WirelessTeamResolver.loadOverrides(overrides);
            field.set(forge, previous);
        }
    }

    private static PagedWidget<?> build(MetaTileEntity machine, PanelSyncManager sync) {
        PosGuiData data = new PosGuiData(FluidSyncTestFixtures.newPlayer(sync.isClient()), 0, 0, 0);
        assertTrue(machine.usesMui2());
        var panel = machine.buildUI(data, sync, new UISettings());
        sync.initialize("wireless");
        assertTrue(panel instanceof WirelessChannelPanel);
        assertEquals(6, count(panel, ButtonWidget.class));
        PagedWidget<?> pages = (PagedWidget<?>) panel.getChildren().get(0);
        if (sync.isClient()) {
            var labels = TreeUtil.flatListByType(pages, ScrollingTextWidget.class);
            assertFalse(labels.isEmpty());
            for (ScrollingTextWidget label : labels) {
                new SequentialAnimator(label.getAnimator()); // Keep hover out of the global animation queue.
                assertDoesNotThrow(label::onMouseStartHover);
                assertDoesNotThrow(label::onMouseEndHover);
            }
            var theme = new WidgetThemeEntry<>(null, WidgetTheme.whiteTextShadow(176, 186, UITexture.DEFAULT));
            assertSame(IDrawable.NONE, panel.getThemeBackground(theme));
            pages.setEnabled(false);
            assertSame(UITexture.DEFAULT, panel.getThemeBackground(theme));
            pages.setEnabled(true);
        }
        return pages;
    }

    private static long count(IWidget parent, Class<?> type) {
        return parent.getChildren().stream().filter(type::isInstance).count();
    }

    private static void snapshot(PanelSyncManager client, PacketBuffer packet, int id, String name) throws IOException {
        PanelSyncManager server = new PanelSyncManager(new ModularSyncManager(false), true);
        MultiblockUIBuilder builder = new MultiblockUIBuilder();
        builder.sync("wireless_state", server);
        server.initialize("wireless");
        WirelessChannelSnapshot state = new WirelessChannelSnapshot();
        state.selected = id;
        state.name = name;
        state.sync(builder.getSyncer(), false);
        builder.getSyncer().writeBuffer(packet);
        client.receiveWidgetUpdate(PanelSyncManager.makeSyncKey("wireless_state", 0), false, 0, packet);
    }

    @Test
    void fluxLayersAndControlsUseAlphaBlending() {
        Icon background = (Icon) WirelessPanelTextures.BACKGROUND;
        IDrawable[] layers = ((DrawableStack) background.getWrappedDrawable()).getDrawables();
        assertEquals(2, layers.length);
        for (IDrawable layer : layers) assertTrue(((UITexture) layer).nonOpaque);
        assertTrue(((UITexture) WirelessPanelTextures.BAR).nonOpaque);
        assertTrue(((UITexture) WirelessPanelTextures.tab(0, true)).nonOpaque);
        assertTrue(((UITexture) WirelessPanelTextures.row(false)).nonOpaque);
        assertTrue(((UITexture) WirelessPanelTextures.inventory(1, true)).nonOpaque);
    }

    @Test
    void machinesBuildSixPagesOnBothSidesWithOnlyTheirSupportedControls() throws Throwable {
        headless(() -> {
            MetaTileEntity[] machines = {
                    new MetaTileEntityWirelessEnergyHatch(new ResourceLocation("gregtech", "test_energy"), 1, 2, true),
                    new MetaTileEntityWirelessController(new ResourceLocation("gregtech", "test_controller"), 3),
                    new MetaTileEntityCloudComputationHatch(new ResourceLocation("gregtech", "test_cloud"), 4, false)
            };
            for (MetaTileEntity machine : machines) {
                boolean cloud = machine instanceof MetaTileEntityCloudComputationHatch;
                for (boolean client : new boolean[] { true, false }) {
                    PagedWidget<?> pages = build(machine, new PanelSyncManager(new ModularSyncManager(client), true));
                    assertEquals(6, pages.getPages().size());
                    assertEquals(10, count(pages.getPages().get(1), ButtonWidget.class));
                    assertEquals(!cloud, pages.getPages().get(2) instanceof SlotGroupWidget);
                    assertEquals(cloud ? 0 : 7, count(pages.getPages().get(2), ButtonWidget.class));
                    assertEquals(cloud ? 2 : 3, count(pages.getPages().get(4), ButtonWidget.class));
                    assertEquals(1, count(pages.getPages().get(5), ButtonWidget.class));
                }
            }
        });
    }

    @Test
    void settingsAcceptLateInitialStateAndPreserveDraftsUntilPageReentry() throws Throwable {
        headless(() -> {
            PanelSyncManager sync = new PanelSyncManager(new ModularSyncManager(true), true);
            var pages = build(new MetaTileEntityWirelessController(new ResourceLocation("gregtech:test"), 3), sync);
            var edit = TreeUtil.flatListByType(pages.getPages().get(4), GTTextFieldWidget.class).get(0);
            var create = TreeUtil.flatListByType(pages.getPages().get(5), GTTextFieldWidget.class).get(0);
            PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
            try {
                pages.setPage(4);
                snapshot(sync, packet, 4, "Original");
                assertEquals("Original", edit.getText());
                edit.setText("Draft");
                snapshot(sync, packet, 7, "Other");
                assertEquals("Draft", edit.getText());
                pages.setPage(5);
                create.setText("New");
                pages.setPage(4);
                assertEquals("Other", edit.getText());
                pages.setPage(5);
                assertEquals("", create.getText());
                packet.writeVarInt(1);
                sync.receiveWidgetUpdate("wireless_page", true, 0, packet);
                assertEquals(1, pages.getCurrentPageIndex());
            } finally {
                packet.release();
            }
        });
    }

    @Test
    void deleteNeedsTwoDistinctShiftPressesAndResetsOnInterruption() {
        WirelessChannelPanel.DeleteConfirmation confirmation = new WirelessChannelPanel.DeleteConfirmation();
        confirmation.press(true);
        confirmation.press(true);
        assertFalse(confirmation.armed());
        confirmation.release();
        confirmation.press(true);
        assertTrue(confirmation.armed());
        confirmation.press(false);
        assertFalse(confirmation.armed());
        confirmation.press(true);
        confirmation.release();
        confirmation.reset();
        confirmation.press(true);
        assertFalse(confirmation.armed());
    }
}
