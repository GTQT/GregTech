package gregtech.common.mui.widget.workbench;

import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class WorkbenchSwapOffhandSyncTest {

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
    void delayedQuickMoveCorrectionsDoNotOverwriteTheNextHotbarSwapAtCraftExpiry() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer mirror = createPlayer(true);
        var client = createContainer(mirror, viewSlot(new SingleItemStackHandler(1)),
                new ModularSlot(new SingleItemStackHandler(new ItemStack(Items.APPLE)), 0));
        var server = createContainer(player, packets, viewSlot(new SingleItemStackHandler(1)),
                new ModularSlot(new SingleItemStackHandler(new ItemStack(Items.APPLE)), 0));
        for (EntityPlayer p : new EntityPlayer[] { player, mirror }) {
            p.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 64));
            p.inventory.setInventorySlotContents(10, new ItemStack(Items.GOLD_INGOT, 5));
        }
        server.armCraftSync(player);
        for (int i = 0; i < 3; i++) server.detectAndSendChanges();
        client.slotClick(1, 0, ClickType.QUICK_MOVE, mirror);
        server.slotClick(1, 0, ClickType.QUICK_MOVE, player);
        server.detectAndSendChanges();
        client.slotClick(12, 0, ClickType.SWAP, mirror);
        server.slotClick(12, 0, ClickType.SWAP, player);
        assertEquals(64, player.inventory.getStackInSlot(10).getCount());
        WorkbenchTestHarness.applyPackets(client, mirror.inventory, packets);
        assertEquals(64, mirror.inventory.getStackInSlot(10).getCount());
        assertEquals(5, mirror.inventory.getStackInSlot(0).getCount());
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
    }

    @Test
    void swapOverflowMergingIntoOffhandEmitsWindowMinus2Slot40AndUpdatesClient() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer serverPlayer = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        WorkbenchContainer server = createContainer(serverPlayer, packets, viewSlot(single));
        ModularContainer client = openClientContainer(clientPlayer, 5, 1);
        server.windowId = 5;
        setupSwapInventories(serverPlayer, clientPlayer, client);

        server.slotClick(0, 1, ClickType.SWAP, serverPlayer);
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        SPacketSetSlot offhandPkt = findOffhandPacket(packets);
        assertEquals(-2, offhandPkt.getWindowId());
        assertEquals(40, offhandPkt.getSlot());
        assertEquals(4, offhandPkt.getStack().getCount());

        applyViaHandleSetSlot(clientPlayer, packets);
        assertEquals(4, serverPlayer.inventory.offHandInventory.get(0).getCount());
        assertEquals(4, clientPlayer.inventory.offHandInventory.get(0).getCount());
        assertEquals(Items.IRON_INGOT, client.getSlot(0).getStack().getItem());
        assertEquals(9, clientPlayer.inventory.getStackInSlot(1).getCount());
    }

    @Test
    void swapOverflowOnLimitedNonViewSlotBeforeArmingAlsoSyncsOffhandSlot40() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer serverPlayer = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        SingleItemStackHandler toolSlot = new SingleItemStackHandler(1);
        toolSlot.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        WorkbenchContainer server = createContainer(serverPlayer, packets, viewSlot(new SingleItemStackHandler(1)),
                new ModularSlot(toolSlot, 0));
        ModularContainer client = WorkbenchTestHarness.clientMirror(clientPlayer, 0);
        server.windowId = 7;
        client.windowId = 7;
        clientPlayer.openContainer = client;
        clientPlayer.inventoryContainer = new ContainerPlayer(clientPlayer.inventory, true, clientPlayer);
        serverPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        serverPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.GOLD_INGOT, 3));
        clientPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.GOLD_INGOT, 3));

        server.slotClick(1, 1, ClickType.SWAP, serverPlayer);
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        SPacketSetSlot offhandPkt = findOffhandPacket(packets);
        assertEquals(-2, offhandPkt.getWindowId());
        assertEquals(40, offhandPkt.getSlot());
        assertEquals(4, offhandPkt.getStack().getCount());
        applyViaHandleSetSlot(clientPlayer, packets);
        assertEquals(4, clientPlayer.inventory.offHandInventory.get(0).getCount());
    }

    @Test
    void swapWithoutOffhandMutationEmitsZeroOffhandPacketsAndIgnoresSlot45OnWindow0() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer serverPlayer = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        WorkbenchContainer server = createContainer(serverPlayer, packets, viewSlot(single));
        ModularContainer client = openClientContainer(clientPlayer, 5, 1);
        server.windowId = 5;
        serverPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        serverPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.DIAMOND, 3));
        clientPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.DIAMOND, 3));

        server.slotClick(0, 1, ClickType.SWAP, serverPlayer);
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertFalse(packets.stream().anyMatch(p -> p instanceof SPacketSetSlot s && s.getWindowId() == -2));

        applyViaHandleSetSlot(clientPlayer, Collections.singletonList(new SPacketSetSlot(0, 45, new ItemStack(Items.DIAMOND, 4))));
        assertEquals(3, clientPlayer.inventory.offHandInventory.get(0).getCount());
        applyViaHandleSetSlot(clientPlayer, Collections.singletonList(new SPacketSetSlot(-2, 40, new ItemStack(Items.DIAMOND, 4))));
        assertEquals(4, clientPlayer.inventory.offHandInventory.get(0).getCount());
    }

    private static ModularContainer openClientContainer(EntityPlayer clientPlayer, int windowId, int viewCount) {
        ModularContainer client = WorkbenchTestHarness.clientMirror(clientPlayer, viewCount);
        client.windowId = windowId;
        clientPlayer.openContainer = client;
        clientPlayer.inventoryContainer = new ContainerPlayer(clientPlayer.inventory, true, clientPlayer);
        return client;
    }

    private static void setupSwapInventories(EntityPlayer serverPlayer, EntityPlayer clientPlayer,
                                             ModularContainer client) {
        client.putStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        serverPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        clientPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        serverPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.GOLD_INGOT, 3));
        clientPlayer.inventory.offHandInventory.set(0, new ItemStack(Items.GOLD_INGOT, 3));
    }

    private static SPacketSetSlot findOffhandPacket(List<Packet<?>> packets) {
        List<SPacketSetSlot> matches = new ArrayList<>();
        for (Packet<?> pkt : packets) {
            if (pkt instanceof SPacketSetSlot s && s.getWindowId() == -2) {
                matches.add(s);
            }
        }
        assertEquals(1, matches.size());
        return matches.get(0);
    }

    private static void applyViaHandleSetSlot(EntityPlayer clientPlayer, List<Packet<?>> packets) {
        for (Packet<?> pkt : packets) {
            SPacketSetSlot s = (SPacketSetSlot) pkt;
            int winId = s.getWindowId();
            int slot = s.getSlot();
            ItemStack stack = s.getStack().copy();
            if (winId == -1) {
                clientPlayer.inventory.setItemStack(stack);
            } else if (winId == -2) {
                clientPlayer.inventory.setInventorySlotContents(slot, stack);
            } else if (winId == 0 && slot >= 36 && slot < 45) {
                clientPlayer.inventoryContainer.putStackInSlot(slot, stack);
            } else if (winId == clientPlayer.openContainer.windowId && winId != 0) {
                clientPlayer.openContainer.putStackInSlot(slot, stack);
            }
        }
    }
}
