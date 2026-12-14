package gregtech.common.mui.widget.workbench;

import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.assertTargetedSetSlots;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchTargetedSyncAndExpiryTest {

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
    void normalPlayerToInternalQuickMoveEmitsZeroWindowItemsAndZeroForcedPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler connected = new ItemStackHandler(1);
        connected.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        ItemStackHandler internal = new ItemStackHandler(1);
        InventoryViewSlot view = viewSlot(connected);
        view.setEnabled(false);
        WorkbenchContainer server = createContainer(player, packets, view, new ModularSlot(internal, 0));

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 8));
        server.slotClick(2, 0, ClickType.QUICK_MOVE, player);
        assertEquals(8, internal.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getStackInSlot(0).isEmpty());
        assertTrue(packets.isEmpty());

        view.setEnabled(true);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 4));
        server.slotClick(2, 0, ClickType.QUICK_MOVE, player);
        assertEquals(12, internal.getStackInSlot(0).getCount());
        assertFalse(packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertTrue(packets.isEmpty());
    }

    @Test
    void normalPickupAllWithoutMatchingEnabledViewSlotEmitsZeroWindowItems() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler connected = new ItemStackHandler(1);
        connected.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        ItemStackHandler internal = new ItemStackHandler(1);
        internal.setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
        InventoryViewSlot view = viewSlot(connected);
        view.setEnabled(false);
        WorkbenchContainer server = createContainer(player, packets, view, new ModularSlot(internal, 0));

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
        server.slotClick(3, 0, ClickType.PICKUP_ALL, player);
        assertEquals(6, player.inventory.getItemStack().getCount());
        assertTrue(internal.getStackInSlot(0).isEmpty());
        assertEquals(10, connected.getStackInSlot(0).getCount());
        assertTrue(packets.isEmpty());

        connected.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        view.setEnabled(true);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3));
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
        server.slotClick(3, 0, ClickType.PICKUP_ALL, player);
        assertEquals(4, player.inventory.getItemStack().getCount());
        assertTrue(packets.isEmpty());
    }

    @Test
    void armedNormalQuickMoveAndPickupAllEmitTargetedDiffsWithoutWindowItems() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler internal = new ItemStackHandler(1);
        InventoryViewSlot view = viewSlot(new OversizedChestStub(Items.DIAMOND, 100));
        WorkbenchContainer server = createContainer(player, packets, view, new ModularSlot(internal, 0));

        server.slotClick(0, 0, ClickType.PICKUP, player);
        packets.clear();
        view.setEnabled(false);
        player.inventory.setItemStack(ItemStack.EMPTY);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 5));
        server.slotClick(2, 0, ClickType.QUICK_MOVE, player);
        assertEquals(5, internal.getStackInSlot(0).getCount());
        assertTargetedSetSlots(packets, 1, 2);

        packets.clear();
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.GOLD_INGOT, 4));
        player.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 1));
        server.slotClick(4, 0, ClickType.PICKUP_ALL, player);
        assertEquals(5, player.inventory.getItemStack().getCount());
        assertTargetedSetSlots(packets, 3, 4, -1);
    }

    @Test
    void authoritativeSyncExpiresAfterBoundedTicksAndStopsForcingCursorPackets() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        ItemStackHandler internal = new ItemStackHandler(1);
        WorkbenchContainer server = createContainer(player, packets,
                viewSlot(new OversizedChestStub(Items.DIAMOND, 100)), new ModularSlot(internal, 0));

        server.slotClick(0, 0, ClickType.PICKUP, player);
        packets.clear();
        player.inventory.setItemStack(ItemStack.EMPTY);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 8));

        for (int i = 0; i < 3; i++) server.detectAndSendChanges();
        server.slotClick(2, 0, ClickType.PICKUP, player);
        assertTargetedSetSlots(packets, 2, -1);

        packets.clear();
        server.detectAndSendChanges();
        server.slotClick(2, 0, ClickType.PICKUP, player);
        server.slotClick(2, 0, ClickType.THROW, player);
        player.capabilities.isCreativeMode = true;
        server.slotClick(2, 0, ClickType.CLONE, player);
        server.slotClick(2, 1, ClickType.SWAP, player);
        player.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 4));
        server.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        server.slotClick(2, 1, ClickType.QUICK_CRAFT, player);
        server.slotClick(-999, 2, ClickType.QUICK_CRAFT, player);
        assertTrue(packets.isEmpty());
    }

    @Test
    void pickupAllAfterCraftRestoresTheFullStackTheClientPartiallyCollected() {
        EntityPlayer clientPlayer = createPlayer(true);
        EntityPlayer serverPlayer = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        WorkbenchContainer client = stickStacks(clientPlayer, new ArrayList<>(), 60);
        WorkbenchContainer server = stickStacks(serverPlayer, packets, 62);
        server.armCraftSync(serverPlayer);

        // Shift crafting has just added two sticks. The earlier client view still needs two from the full stack.
        client.slotClick(3, 0, ClickType.PICKUP_ALL, clientPlayer);
        server.slotClick(3, 0, ClickType.PICKUP_ALL, serverPlayer);
        assertEquals(64, clientPlayer.inventory.getItemStack().getCount());
        assertEquals(64, serverPlayer.inventory.getItemStack().getCount());
        assertEquals(62, client.getSlot(2).getStack().getCount());
        assertEquals(64, server.getSlot(2).getStack().getCount());
        WorkbenchTestHarness.applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(64, client.getSlot(2).getStack().getCount());
        assertTargetedSetSlots(packets, 1, 2, 3, -1);
    }

    @Test
    void pickupAllAfterPuttingCraftedSticksBackStillCorrectsTheClient() {
        EntityPlayer player = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        WorkbenchContainer server = stickStacks(player, packets, 60);
        server.armCraftSync(player);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 2));
        server.slotClick(3, 0, ClickType.PICKUP, player);
        assertTrue(player.inventory.getItemStack().isEmpty());
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());
        packets.clear();
        server.slotClick(3, 0, ClickType.PICKUP_ALL, player);
        assertTargetedSetSlots(packets, 1, 2, 3, -1);
    }

    private static WorkbenchContainer stickStacks(EntityPlayer player, List<Packet<?>> packets, int partial) {
        ItemStackHandler internal = new ItemStackHandler(2);
        internal.setStackInSlot(0, new ItemStack(Items.STICK, partial));
        internal.setStackInSlot(1, new ItemStack(Items.STICK, 64));
        player.inventory.setItemStack(new ItemStack(Items.STICK, 2));
        return createContainer(player, packets, viewSlot(new ItemStackHandler(1)),
                new ModularSlot(internal, 0), new ModularSlot(internal, 1));
    }
}
