package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.SyncFixture;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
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
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.linearMapping;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.newClientHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.openUiFixture;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.placeServerHolder;
import static gregtech.common.mui.widget.workbench.WorkbenchClientSyncTestSupport.simpleWorld;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchClientResizeEdgeTest {

    @BeforeAll
    static void initCaps() { WorkbenchClientSyncTestSupport.initCaps(); }

    @AfterAll
    static void restoreCaps() { WorkbenchClientSyncTestSupport.restoreCaps(); }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void unobservedShrink27To0To27StillForceSyncsBystanderViewport(boolean useCover) {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        ItemStackHandler chest = new ItemStackHandler(27);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        tiles.put(BlockPos.ORIGIN.east(), chestTile(chest));
        World world = simpleWorld(tiles);
        IWorkbenchHolder holder = placeServerHolder(world, tiles, useCover);
        holder.refreshInventoryCache();

        AtomicInteger forceSyncs = new AtomicInteger();
        SyncFixture bystander = openUiFixture(holder, false, forceSyncs);
        try {
            bystander.msm.detectAndSendChanges(true);
            forceSyncs.set(0);

            // Unobserved intermediate 27 -> 0 -> 27 on holder without calling bystander.view.refreshStructureIfSizeChanged().
            tiles.remove(BlockPos.ORIGIN.east());
            assertTrue(holder.refreshConnectedInventoryForClick());
            assertEquals(0, holder.getConnectedInventory().getSlots());
            tiles.put(BlockPos.ORIGIN.east(), chestTile(chest));
            assertTrue(holder.refreshConnectedInventoryForClick());
            assertEquals(27, holder.getConnectedInventory().getSlots());

            bystander.msm.detectAndSendChanges(false);
            assertTrue(forceSyncs.get() > 0, "Unobserved 27->0->27 must still force-sync bystander slots");
        } finally {
            bystander.close();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void reverseOrderQueuedZeroAnd27PacketsAfterViewportSyncPreserveClientSlot0(boolean useCover) {
        IWorkbenchHolder clientHolder = newClientHolder(useCover);
        SyncFixture client = openUiFixture(clientHolder, true, new AtomicInteger());
        try {
            deliverSyncView(client.sync, 27, 4, 0, linearMapping(0, 27));
            client.view.setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));

            deliverTeResize(clientHolder, 0);
            deliverTeResize(clientHolder, 27);
            assertEquals(27, clientHolder.getConnectedInventory().getSlots());
            assertEquals(Items.DIAMOND, client.view.getStackInSlot(0).getItem());
            assertEquals(8, client.view.getStackInSlot(0).getCount());
        } finally {
            client.close();
        }
        deliverTeResize(clientHolder, 0);
        assertEquals(0, clientHolder.getConnectedInventory().getSlots());
    }

    @Test
    void sameSizeEpochBumpForceSyncsWithoutResortingAndUnchangedEpochSkipsSync() {
        AtomicInteger epoch = new AtomicInteger(0);
        AtomicReference<IItemHandlerModifiable> backing = new AtomicReference<>(new ItemStackHandler(4));
        backing.get().setStackInSlot(2, new ItemStack(Items.DIAMOND, 1));
        InventoryViewHandler view = new InventoryViewHandler(backing::get, 4, 2, epoch::get);
        view.forceRebuild();
        int[] initialMapping = view.copySlotMapping();
        assertEquals(2, initialMapping[0]);

        ItemStackHandler sameEpochCopy = new ItemStackHandler(4);
        sameEpochCopy.setStackInSlot(2, new ItemStack(Items.DIAMOND, 1));
        backing.set(sameEpochCopy);
        assertFalse(view.refreshFilterIfChanged());

        ItemStackHandler replacedAfterShrink = new ItemStackHandler(4);
        replacedAfterShrink.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        replacedAfterShrink.setStackInSlot(2, new ItemStack(Items.DIAMOND, 1));
        backing.set(replacedAfterShrink);
        epoch.addAndGet(2);

        assertTrue(view.refreshFilterIfChanged());
        assertArrayEquals(initialMapping, view.copySlotMapping());
        assertFalse(view.refreshFilterIfChanged());
    }

    @Test
    void unobservedEpochBumpTriggersServerSlotForceSync() {
        AtomicInteger epoch = new AtomicInteger(0);
        AtomicReference<IItemHandlerModifiable> backing = new AtomicReference<>(new ItemStackHandler(27));
        backing.get().setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        InventoryViewHandler view = new InventoryViewHandler(backing::get, 48, 8, epoch::get);
        InventoryViewSyncHandler sync = new InventoryViewSyncHandler(view, 48, 8);
        AtomicInteger slot0ForceSyncs = new AtomicInteger();
        ModularSyncManager msm = new ModularSyncManager(false);
        PanelSyncManager psm = new PanelSyncManager(msm, true);
        SlotGroup group = new SlotGroup("connected_inventory", 8, true);
        psm.registerSlotGroup(group);
        psm.syncValue("inventory_view", sync);
        psm.syncValue("slot_0", new ItemSlotSH(new InventoryViewSlot(view, 0).slotGroup(group)) {
            @Override public void forceSyncItem() { slot0ForceSyncs.incrementAndGet(); super.forceSyncItem(); }
        });
        new ModularContainer().construct(ItemHandlerTestSupport.createMinimalPlayer(), msm, new UISettings(), "main",
                null);
        msm.detectAndSendChanges(true);
        slot0ForceSyncs.set(0);

        epoch.addAndGet(2);
        msm.detectAndSendChanges(false);
        assertEquals(1, slot0ForceSyncs.get());
        slot0ForceSyncs.set(0);
        msm.detectAndSendChanges(false);
        assertEquals(0, slot0ForceSyncs.get());
    }
}
