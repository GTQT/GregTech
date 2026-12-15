package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.SyncFixture;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.chestTile;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.deliverSyncView;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.deliverTeResize;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.linearMapping;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.newClientHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.openUiFixture;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.placeServerHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.simpleWorld;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchClientViewportAuthorityTest {

    @BeforeAll
    static void initCaps() {
        WorkbenchClientSyncTestSupport.initCaps();
    }

    @AfterAll
    static void restoreCaps() {
        WorkbenchClientSyncTestSupport.restoreCaps();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void replace54SlotChestViaZeroLeavesNoGhostDiamondsOnScrollOrSearch(boolean useCover) {
        IWorkbenchHolder clientHolder = newClientHolder(useCover);
        SyncFixture client = openUiFixture(clientHolder, true, new AtomicInteger());
        try {
            deliverSyncView(client.sync, 54, 7, 1, linearMapping(8, 54));
            clientHolder.getConnectedInventory().setStackInSlot(53, new ItemStack(Items.DIAMOND, 8));
            deliverSyncView(client.sync, 0, 0, 0, linearMapping(0, 0));
            deliverSyncView(client.sync, 54, 7, 0, linearMapping(0, 54));
            assertTrue(clientHolder.getConnectedInventory().getStackInSlot(53).isEmpty(),
                    "Slot 53 must stay empty after replacing chest A with empty chest B via 0");
        } finally {
            client.close();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void namedSearchAbcAbdStaysConsistentAfterReplaceViaZero(boolean useCover) {
        ItemStackHandler serverBacking = new ItemStackHandler(54);
        for (int i = 0; i < 48; i++) serverBacking.setStackInSlot(i, new ItemStack(Blocks.STONE, 1));
        serverBacking.setStackInSlot(48, new ItemStack(Items.PAPER).setStackDisplayName("abc"));
        serverBacking.setStackInSlot(53, new ItemStack(Items.PAPER).setStackDisplayName("abd"));
        IWorkbenchHolder clientHolder = newClientHolder(useCover);
        SyncFixture client = openUiFixture(clientHolder, true, new AtomicInteger());
        try {
            deliverSyncView(client.sync, 54, 7, 1, linearMapping(8, 54));
            clientHolder.getConnectedInventory().setStackInSlot(48, serverBacking.getStackInSlot(48).copy());
            clientHolder.getConnectedInventory().setStackInSlot(53, serverBacking.getStackInSlot(53).copy());

            deliverSyncView(client.sync, 0, 0, 0, linearMapping(0, 0));
            serverBacking.setStackInSlot(53, ItemStack.EMPTY);
            InventoryViewHandler serverView = new InventoryViewHandler(() -> serverBacking, 48, 8);
            serverView.setSearchText("ab");
            assertEquals(1, serverView.getTotalFilteredSlots());

            deliverSyncView(client.sync, 54, 1, 0, serverView.copySlotMapping());
            client.view.setStackInSlot(0, serverView.getStackInSlot(0).copy());
            assertEquals("abc", client.view.getStackInSlot(0).getDisplayName());
            assertTrue(client.view.getStackInSlot(1).isEmpty());
            assertTrue(clientHolder.getConnectedInventory().getStackInSlot(53).isEmpty(),
                    "Removed named item 'abd' must not reappear on client");
            serverView.setSearchText("abd");
            assertEquals(0, serverView.getTotalFilteredSlots());
        } finally {
            client.close();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void delayedSteppedTeResize0To27To54AfterSyncViewPreservesSlot40(boolean useCover) {
        IWorkbenchHolder clientHolder = newClientHolder(useCover);
        SyncFixture client = openUiFixture(clientHolder, true, new AtomicInteger());
        try {
            deliverSyncView(client.sync, 54, 7, 0, linearMapping(0, 54));
            clientHolder.getConnectedInventory().setStackInSlot(40, new ItemStack(Items.DIAMOND, 8));
            deliverTeResize(clientHolder, 0);
            deliverTeResize(clientHolder, 27);
            deliverTeResize(clientHolder, 54);
            assertEquals(54, clientHolder.getConnectedInventory().getSlots());
            assertEquals(Items.DIAMOND, clientHolder.getConnectedInventory().getStackInSlot(40).getItem());
            assertEquals(8, clientHolder.getConnectedInventory().getStackInSlot(40).getCount());
        } finally {
            client.close();
        }
        deliverTeResize(clientHolder, 27);
        assertEquals(27, clientHolder.getConnectedInventory().getSlots());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void sameSizePeriodicRescanEmitsZeroViewportForceSyncs(boolean useCover) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        ItemStackHandler chest = new ItemStackHandler(27);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        tiles.put(BlockPos.ORIGIN.east(), chestTile(chest));
        World world = simpleWorld(tiles);
        IWorkbenchHolder holder = placeServerHolder(world, tiles, useCover);
        holder.refreshInventoryCache();
        AtomicInteger forceSyncs = new AtomicInteger();
        SyncFixture server = openUiFixture(holder, false, forceSyncs);
        try {
            server.msm.detectAndSendChanges(true);
            forceSyncs.set(0);
            assertTrue(holder.refreshConnectedInventoryForClick());
            server.msm.detectAndSendChanges(false);
            assertEquals(0, forceSyncs.get(), "Unchanged same-size rescan must emit zero viewport force-syncs");
        } finally {
            server.close();
        }
    }
}
