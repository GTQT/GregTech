package gregtech.common.mui.widget.workbench;

import gregtech.common.covers.ItemFilterMode;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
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

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.assertTargetedSetSlots;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.clientMirror;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchContainerSyncTest {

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
    void doubleClickOnConsumedPlankCorrectsClientEvenAfterServerPutsSticksInItsPlace() {
        EntityPlayer clientPlayer = createPlayer(true);
        EntityPlayer serverPlayer = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ItemStackHandler old = new ItemStackHandler(1);
        old.setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        var client = createContainer(clientPlayer, viewSlot(new ItemStackHandler(1)), new ModularSlot(old, 0));
        var server = createContainer(serverPlayer, packets, viewSlot(new ItemStackHandler(1)),
                new ModularSlot(new ItemStackHandler(1), 0));
        clientPlayer.inventory.setInventorySlotContents(0, new ItemStack(Blocks.PLANKS, 5));
        serverPlayer.inventory.setInventorySlotContents(0, new ItemStack(Blocks.PLANKS, 5));
        serverPlayer.inventory.setItemStack(new ItemStack(Items.STICK, 2));
        server.armCraftSync(serverPlayer);

        for (ClickType click : new ClickType[] { ClickType.PICKUP, ClickType.PICKUP_ALL }) {
            assertTrue(client.slotClick(1, 0, click, clientPlayer).isEmpty());
            assertTrue(server.slotClick(1, 0, click, serverPlayer).isEmpty());
        }
        assertEquals(6, clientPlayer.inventory.getItemStack().getCount());
        assertTrue(clientPlayer.inventory.getStackInSlot(0).isEmpty());
        assertEquals(5, serverPlayer.inventory.getStackInSlot(0).getCount());
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(5, clientPlayer.inventory.getStackInSlot(0).getCount());
        assertTrue(clientPlayer.inventory.getItemStack().isEmpty());
        assertEquals(Items.STICK, old.getStackInSlot(0).getItem());
        assertTargetedSetSlots(packets, 1, -1, 1, 2, -1);
    }

    @Test
    void oversizedPickupAndThrowEmitAuthoritativeSlotAndCursorPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        OversizedChestStub chest = new OversizedChestStub(Items.DIAMOND, 1000);
        WorkbenchContainer server = createContainer(player, packets, viewSlot(chest));
        ModularContainer client = clientMirror(clientPlayer, 1000);

        server.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(936, chest.count);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(64, client.getSlot(0).getStack().getCount());
        packets.clear();
        player.inventory.setItemStack(new ItemStack(Items.EMERALD, 10));
        clientPlayer.inventory.setItemStack(new ItemStack(Items.EMERALD, 10));
        client.slotClick(0, 0, ClickType.PICKUP, clientPlayer);
        server.slotClick(0, 0, ClickType.PICKUP, player);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(Items.DIAMOND, client.getSlot(0).getStack().getItem());
        assertEquals(Items.EMERALD, clientPlayer.inventory.getItemStack().getItem());
        packets.clear();
        player.inventory.setItemStack(ItemStack.EMPTY);
        server.slotClick(0, 0, ClickType.THROW, player);
        assertEquals(935, chest.count);
        assertEquals(2, packets.size());
        assertEquals(64, ((SPacketSetSlot) packets.get(0)).getStack().getCount());
        assertTrue(((SPacketSetSlot) packets.get(1)).getStack().isEmpty());
    }

    @Test
    void insertOnlyMergeAndRejectedPickupSendAuthoritativeSlotAndCursorPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 6));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_INSERT, Items.DIAMOND)));
        ModularContainer client = clientMirror(clientPlayer, 6);

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 4));
        server.slotClick(0, 0, ClickType.PICKUP, player);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(10, chest.getStackInSlot(0).getCount());
        assertEquals(10, client.getSlot(0).getStack().getCount());
        assertTrue(clientPlayer.inventory.getItemStack().isEmpty());

        packets.clear();
        player.inventory.setItemStack(new ItemStack(Items.EMERALD, 3));
        clientPlayer.inventory.setItemStack(new ItemStack(Items.EMERALD, 3));
        client.slotClick(0, 0, ClickType.PICKUP, clientPlayer);
        server.slotClick(0, 0, ClickType.PICKUP, player);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(Items.DIAMOND, client.getSlot(0).getStack().getItem());
        assertEquals(Items.EMERALD, clientPlayer.inventory.getItemStack().getItem());
    }

    @Test
    void swapOnViewSlotEmitsTargetedSetSlotsAndReconcilesHotbarAndOverflow() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        OversizedChestStub chest = new OversizedChestStub(Items.DIAMOND, 1000);
        WorkbenchContainer server = createContainer(player, packets, viewSlot(chest));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 10));
        server.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(1000, chest.count);
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertEquals(3, packets.size());
        assertEquals(64, ((SPacketSetSlot) packets.get(0)).getStack().getCount());
        assertEquals(10, ((SPacketSetSlot) packets.get(1)).getStack().getCount());
        assertEquals(-1, ((SPacketSetSlot) packets.get(2)).getWindowId());

        packets.clear();
        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        WorkbenchContainer singleServer = createContainer(player, packets, viewSlot(single));
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        singleServer.slotClick(0, 1, ClickType.SWAP, player);
        assertTargetedSetSlots(packets, 0, 2, 3, -1);
        assertEquals(1, ((SPacketSetSlot) packets.get(0)).getStack().getCount());
        assertEquals(9, ((SPacketSetSlot) packets.get(1)).getStack().getCount());
        assertEquals(Items.GOLD_INGOT, ((SPacketSetSlot) packets.get(2)).getStack().getItem());
    }

    @Test
    void nullConnectionAndClientSidePlayersNeverThrowOrSendPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer owner = createPlayer(false);
        WorkbenchContainer server = createContainer(owner, packets,
                viewSlot(new OversizedChestStub(Items.DIAMOND, 100)));
        EntityPlayer nullConn = createPlayer(false);
        EntityPlayer remotePlayer = createPlayer(true);
        WorkbenchContainer remoteServer = createContainer(remotePlayer, packets,
                viewSlot(new OversizedChestStub(Items.DIAMOND, 100)));
        packets.clear();

        server.slotClick(0, 0, ClickType.PICKUP, nullConn);
        server.slotClick(0, 0, ClickType.SWAP, nullConn);
        server.slotClick(0, 0, ClickType.THROW, nullConn);
        server.slotClick(0, 0, ClickType.QUICK_MOVE, nullConn);
        server.slotClick(0, 0, ClickType.PICKUP_ALL, nullConn);
        remoteServer.slotClick(0, 0, ClickType.PICKUP, remotePlayer);
        remoteServer.slotClick(1, 0, ClickType.QUICK_MOVE, remotePlayer);
        assertTrue(packets.isEmpty());
    }
}
