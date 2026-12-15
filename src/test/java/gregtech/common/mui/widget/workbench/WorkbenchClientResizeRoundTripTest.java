package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.SyncFixture;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.chestTile;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.deliverSyncView;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.deliverTeResize;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.newClientHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.openUiFixture;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.placeServerHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.simpleWorld;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchClientResizeRoundTripTest {

    @BeforeAll static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }
    @AfterAll static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void queuedSize54ThenShrinkTo27BeforeSyncPreservesClientMarkerInSlot0(boolean useCover) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        ItemStackHandler chestA = new ItemStackHandler(27);
        chestA.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        tiles.put(BlockPos.ORIGIN.north(), chestTile(chestA));
        World world = simpleWorld(tiles);
        IWorkbenchHolder serverHolder = placeServerHolder(world, tiles, useCover);
        serverHolder.refreshInventoryCache();
        IWorkbenchHolder clientHolder = newClientHolder(useCover);

        AtomicInteger forceSyncs = new AtomicInteger();
        SyncFixture server = openUiFixture(serverHolder, false, forceSyncs);
        SyncFixture client = openUiFixture(clientHolder, true, new AtomicInteger());
        try {
            server.msm.detectAndSendChanges(true);
            deliverServerView(server, client);
            client.view.setStackInSlot(0, server.view.getStackInSlot(0).copy());
            assertEquals(Items.DIAMOND, client.view.getStackInSlot(0).getItem());
            assertEquals(8, client.view.getStackInSlot(0).getCount());
            forceSyncs.set(0);

            // Grow 27 -> 54 then shrink 54 -> 27 before detectAndSendChanges, queuing TE resizes [54, 27].
            tiles.put(BlockPos.ORIGIN.south(), chestTile(new ItemStackHandler(27)));
            assertTrue(serverHolder.refreshConnectedInventoryForClick());
            deliverTeResize(clientHolder, 54);
            tiles.remove(BlockPos.ORIGIN.south());
            assertTrue(serverHolder.refreshConnectedInventoryForClick());
            deliverTeResize(clientHolder, 27);

            server.msm.detectAndSendChanges(false);
            assertTrue(forceSyncs.get() > 0);
            deliverServerView(server, client);
            client.view.setStackInSlot(0, server.view.getStackInSlot(0).copy());
            assertEquals(Items.DIAMOND, client.view.getStackInSlot(0).getItem());
            assertEquals(8, client.view.getStackInSlot(0).getCount());
        } finally {
            client.close();
            server.close();
        }
    }

    @Test
    void refreshStructurePreservesOrderAndSearchWhenSizeUnchanged() {
        ItemStackHandler backing = new ItemStackHandler(4);
        backing.setStackInSlot(2, new ItemStack(Items.DIAMOND, 1));
        InventoryViewHandler view = new InventoryViewHandler(() -> backing, 4, 2);
        view.forceRebuild();
        int[] initialMapping = view.copySlotMapping();
        assertEquals(2, initialMapping[0]);

        backing.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        assertFalse(view.refreshStructureIfSizeChanged());
        assertArrayEquals(initialMapping, view.copySlotMapping());

        view.setSearchText("diamond");
        assertEquals(1, view.getTotalFilteredSlots());
        assertFalse(view.refreshStructureIfSizeChanged());
        assertEquals("diamond", view.getSearchText());
        assertEquals(1, view.getTotalFilteredSlots());
    }

    @Test
    void clickRefreshRoundTrip27To0To27StillForceSyncsWipedClientSlot0() {
        AtomicReference<IItemHandlerModifiable> serverBacking = new AtomicReference<>(new ItemStackHandler(27));
        serverBacking.get().setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        InventoryViewHandler serverView = new InventoryViewHandler(serverBacking::get, 48, 8);
        InventoryViewSyncHandler serverSync = new InventoryViewSyncHandler(serverView, 48, 8);

        AtomicReference<IItemHandlerModifiable> clientBacking = new AtomicReference<>(new ItemStackHandler(27));
        InventoryViewHandler clientView = new InventoryViewHandler(clientBacking::get, 48, 8);
        InventoryViewSyncHandler clientSync = new InventoryViewSyncHandler(
                clientView, 48, 8, size -> clientBacking.set(new ItemStackHandler(size)));

        AtomicInteger slot0ForceSyncs = new AtomicInteger();
        ModularSyncManager msm = setupServerSync(serverView, serverSync, slot0ForceSyncs);

        msm.detectAndSendChanges(true);
        deliverRawSyncView(serverSync, serverView, clientSync);
        clientView.setStackInSlot(0, serverView.getStackInSlot(0).copy());
        slot0ForceSyncs.set(0);

        serverBacking.set(new ItemStackHandler(0));
        assertTrue(serverView.refreshStructureIfSizeChanged());
        clientBacking.set(new ItemStackHandler(0));

        ItemStackHandler restored = new ItemStackHandler(27);
        restored.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        serverBacking.set(restored);
        assertTrue(serverView.refreshStructureIfSizeChanged());
        clientBacking.set(new ItemStackHandler(27));

        msm.detectAndSendChanges(false);
        assertTrue(slot0ForceSyncs.get() > 0);
        deliverRawSyncView(serverSync, serverView, clientSync);
        clientView.setStackInSlot(0, serverView.getStackInSlot(0).copy());
        assertEquals(Items.DIAMOND, clientView.getStackInSlot(0).getItem());
        assertEquals(8, clientView.getStackInSlot(0).getCount());
    }

    private static void deliverServerView(SyncFixture server, SyncFixture client) {
        int rows = (server.view.getTotalFilteredSlots() + 7) / 8;
        deliverSyncView(client.sync, server.view.getBackingSlotCount(), rows, server.view.getScrollRow(),
                server.view.copySlotMapping());
    }

    private static void deliverRawSyncView(InventoryViewSyncHandler serverSync, InventoryViewHandler serverView,
                                           InventoryViewSyncHandler clientSync) {
        int rows = (serverView.getTotalFilteredSlots() + 7) / 8;
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            serverSync.writeSyncView(buf, serverView.getBackingSlotCount(), rows, serverView.getScrollRow(),
                    serverView.copySlotMapping());
            clientSync.readOnClient(2, buf);
        } finally { buf.release(); }
    }

    private static ModularSyncManager setupServerSync(InventoryViewHandler view, InventoryViewSyncHandler sync,
                                                      AtomicInteger slot0ForceSyncs) {
        ModularSyncManager msm = new ModularSyncManager(false);
        PanelSyncManager psm = new PanelSyncManager(msm, true);
        SlotGroup group = new SlotGroup("connected_inventory", 8, true);
        psm.registerSlotGroup(group);
        psm.syncValue("inventory_view", sync);
        for (int i = 0; i < 48; i++) {
            int slotIndex = i;
            psm.syncValue("slot_" + i, new ItemSlotSH(new InventoryViewSlot(view, i).slotGroup(group)) {
                @Override public void forceSyncItem() {
                    if (slotIndex == 0) slot0ForceSyncs.incrementAndGet();
                    super.forceSyncItem();
                }
            });
        }
        new ModularContainer().construct(ItemHandlerTestSupport.createMinimalPlayer(), msm, new UISettings(), "main",
                null);
        return msm;
    }
}
