package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.clientMirror;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchContainerDragAndTransferSyncTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void quickCraftEmitsTargetedSetSlotOnlyWhenDragTouchesViewSlot() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler chest = new ItemStackHandler(1);
        WorkbenchContainer server = createContainer(player, packets, viewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_EXTRACT, Items.EMERALD)));

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 16));
        dragSlots(server, player, 1);
        assertTrue(packets.isEmpty());

        server.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        server.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        server.slotClick(1, 0, ClickType.PICKUP, player);
        packets.clear();
        dragSlots(server, player, 1);
        assertTrue(packets.isEmpty());

        packets.clear();
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 16));
        dragSlots(server, player, 0);
        assertTrue(chest.getStackInSlot(0).isEmpty());
        assertEquals(16, player.inventory.getItemStack().getCount());
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertEquals(2, packets.size());
        assertEquals(0, ((SPacketSetSlot) packets.get(0)).getSlot());
        assertEquals(-1, ((SPacketSetSlot) packets.get(1)).getWindowId());
    }

    @Test
    void quickMoveEmitsFullSyncForPlayerToViewAndOversizedExtraction() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler extractBacking = new ItemStackHandler(1);
        WorkbenchContainer rejectServer = createContainer(player, packets, viewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(extractBacking, ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND)));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 5));
        rejectServer.slotClick(1, 0, ClickType.QUICK_MOVE, player);
        assertTrue(extractBacking.getStackInSlot(0).isEmpty());
        assertTrue(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));

        packets.clear();
        for (int i = 0; i < 34; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.STICK, 1));
        OversizedChestStub chest = new OversizedChestStub(Items.DIAMOND, 130);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        WorkbenchContainer oversizedServer = createContainer(player, packets, viewSlot(chest));
        ModularContainer client = clientMirror(clientPlayer, 130);
        oversizedServer.slotClick(0, 0, ClickType.QUICK_MOVE, player);
        assertEquals(2, chest.count);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(2, client.getSlot(0).getStack().getCount());
        assertEquals(64, clientPlayer.inventory.getStackInSlot(34).getCount());
        assertTrue(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
    }

    @ParameterizedTest
    @ValueSource(ints = { 1000, Integer.MAX_VALUE })
    void quickMoveStopsAfterOneBatchWhenOversizedStockNeverDecreases(int count) {
        var source = new ItemHandlerDelegate(new OversizedChestStub(Items.DIAMOND, count)) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return super.extractItem(slot, amount, true);
            }
        };
        EntityPlayer player = createPlayer(false);
        var container = createContainer(player, viewSlot(source));
        ItemStack moved = container.slotClick(0, 0, ClickType.QUICK_MOVE, player);
        assertEquals(64, moved.getCount());
        assertEquals(64, player.inventory.clearMatchingItems(Items.DIAMOND, -1, 0, null));
        assertEquals(count, source.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());
    }

    @Test
    void pickupAllEmitsFullSyncWhenDoubleClickingPlayerOrViewSlot() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(backing, ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND)));

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
        server.slotClick(2, 0, ClickType.PICKUP_ALL, player);
        assertEquals(11, player.inventory.getItemStack().getCount());
        assertTrue(backing.getStackInSlot(0).isEmpty());
        assertTrue(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertTrue(packets.stream().anyMatch(p -> p instanceof SPacketSetSlot s && s.getWindowId() == -1));

        packets.clear();
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 5));
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
        server.slotClick(0, 0, ClickType.PICKUP_ALL, player);
        assertEquals(6, player.inventory.getItemStack().getCount());
        assertTrue(player.inventory.getStackInSlot(0).isEmpty());
        assertTrue(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
    }

    @Test
    void shiftFromConsumedSlotCorrectsPartialClientMergeEvenWhenBothClicksReturnEmpty() {
        EntityPlayer clientPlayer = createPlayer(true);
        EntityPlayer serverPlayer = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ItemStackHandler old = new ItemStackHandler(1);
        old.setStackInSlot(0, new ItemStack(Blocks.PLANKS, 2));
        var client = createContainer(clientPlayer, viewSlot(new ItemStackHandler(1)), new ModularSlot(old, 0));
        var server = createContainer(serverPlayer, packets, viewSlot(new ItemStackHandler(1)),
                new ModularSlot(new ItemStackHandler(1), 0));
        for (int i = 0; i < 36; i++) {
            clientPlayer.inventory.setInventorySlotContents(i, new ItemStack(Blocks.PLANKS, i == 0 ? 63 : 64));
            serverPlayer.inventory.setInventorySlotContents(i, new ItemStack(Blocks.PLANKS, i == 0 ? 63 : 64));
        }
        server.armCraftSync(serverPlayer);
        assertTrue(client.slotClick(1, 0, ClickType.QUICK_MOVE, clientPlayer).isEmpty());
        assertTrue(server.slotClick(1, 0, ClickType.QUICK_MOVE, serverPlayer).isEmpty());
        assertEquals(64, clientPlayer.inventory.getStackInSlot(0).getCount());
        assertEquals(63, serverPlayer.inventory.getStackInSlot(0).getCount());
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(63, clientPlayer.inventory.getStackInSlot(0).getCount());
        assertTrue(old.getStackInSlot(0).isEmpty());
        WorkbenchTestHarness.assertTargetedSetSlots(packets, 1, 2);
    }

    private static void dragSlots(Container c, EntityPlayer p, int... slotIds) {
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, p);
        for (int id : slotIds) c.slotClick(id, 1, ClickType.QUICK_CRAFT, p);
        c.slotClick(-999, 2, ClickType.QUICK_CRAFT, p);
    }
}
