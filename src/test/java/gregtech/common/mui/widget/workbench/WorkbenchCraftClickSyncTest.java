package gregtech.common.mui.widget.workbench;

import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.assertTargetedSetSlots;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchCraftClickSyncTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void setUp() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @ParameterizedTest
    @CsvSource({ "2, 1", "3, 1", "4, 1", "3, 4", "3, 8" })
    void delayedEmptyCursorCorrectionsDoNotEraseLaterPickup(int elapsed, int emptyClicks) {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer mirror = createPlayer(true);
        WorkbenchContainer server = container(player, packets);
        WorkbenchContainer client = container(mirror, null);
        server.armCraftSync(player);
        for (int i = 0; i < elapsed; i++) server.detectAndSendChanges();
        for (int i = 0; i < emptyClicks; i++) {
            assertTrue(ItemStack.areItemStacksEqual(client.slotClick(1, 0, ClickType.PICKUP, mirror),
                    server.slotClick(1, 0, ClickType.PICKUP, player)));
            server.detectAndSendChanges();
        }
        assertTrue(ItemStack.areItemStacksEqual(client.slotClick(12, 0, ClickType.PICKUP, mirror),
                server.slotClick(12, 0, ClickType.PICKUP, player)));
        assertEquals(5, mirror.inventory.getItemStack().getCount());
        applyPackets(client, mirror.inventory, packets);
        assertEquals(5, player.inventory.getItemStack().getCount());
        assertTrue(ItemStack.areItemStacksEqual(player.inventory.getItemStack(), mirror.inventory.getItemStack()));
        assertTrue(player.inventory.getStackInSlot(10).isEmpty());
        assertTrue(mirror.inventory.getStackInSlot(10).isEmpty());
        assertEquals(elapsed == 4, packets.isEmpty());
    }

    @Test
    void latePickupCorrectionCannotLeaveOtherCollectedStacksMissing() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer mirror = createPlayer(true);
        WorkbenchContainer server = container(player, packets);
        WorkbenchContainer client = container(mirror, null);
        for (EntityPlayer side : new EntityPlayer[] { player, mirror }) {
            side.inventory.setInventorySlotContents(9, new ItemStack(Items.IRON_INGOT));
            side.inventory.setInventorySlotContents(12, new ItemStack(Items.IRON_INGOT, 5));
        }
        server.armCraftSync(player);
        for (int i = 0; i < 3; i++) server.detectAndSendChanges();
        client.slotClick(11, 0, ClickType.PICKUP, mirror);
        server.slotClick(11, 0, ClickType.PICKUP, player);
        List<Packet<?>> delayed = new ArrayList<>(packets);
        packets.clear();
        server.detectAndSendChanges();
        for (int slot : new int[] { 13, 12 }) {
            client.slotClick(slot, 0, ClickType.PICKUP, mirror);
            server.slotClick(slot, 0, ClickType.PICKUP, player);
        }
        applyPackets(client, mirror.inventory, delayed);
        client.slotClick(12, 0, ClickType.PICKUP_ALL, mirror);
        server.slotClick(12, 0, ClickType.PICKUP_ALL, player);
        assertTrue(mirror.inventory.getStackInSlot(12).isEmpty());
        applyPackets(client, mirror.inventory, packets);
        assertEquals(5, mirror.inventory.getStackInSlot(12).getCount());
        assertTrue(ItemStack.areItemStacksEqual(player.inventory.getItemStack(), mirror.inventory.getItemStack()));
    }

    @Test
    void followUpClicksOnlyRenewTargetedPacketsUntilIdle() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        WorkbenchContainer server = container(player, packets);
        server.armCraftSync(player);
        for (int i = 0; i < 3; i++) server.detectAndSendChanges();
        server.slotClick(12, 0, ClickType.PICKUP, player);
        server.detectAndSendChanges();
        packets.clear();
        server.slotClick(12, 0, ClickType.PICKUP_ALL, player);
        assertTargetedSetSlots(packets, 12, -1);

        packets.clear();
        for (int i = 0; i < 4; i++) server.detectAndSendChanges();
        server.slotClick(12, 0, ClickType.PICKUP, player);
        assertTrue(packets.isEmpty());
        assertEquals(5, player.inventory.getStackInSlot(10).getCount());
    }

    @Test
    void expiredCraftDoesNotMakeLaterViewSlotSyncRenewable() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        WorkbenchContainer server = container(player, packets);
        server.armCraftSync(player);
        for (int i = 0; i < 4; i++) server.detectAndSendChanges();
        server.slotClick(0, 0, ClickType.PICKUP, player);
        packets.clear();
        for (int i = 0; i < 3; i++) server.detectAndSendChanges();
        server.slotClick(12, 0, ClickType.PICKUP, player);
        assertTargetedSetSlots(packets, 12, -1);
        packets.clear();
        server.detectAndSendChanges();
        server.slotClick(12, 0, ClickType.PICKUP, player);
        assertTrue(packets.isEmpty());
    }

    private static WorkbenchContainer container(EntityPlayer player, List<Packet<?>> packets) {
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 64));
        player.inventory.setInventorySlotContents(10, new ItemStack(Items.GOLD_INGOT, 5));
        return createContainer(player, packets, viewSlot(new ItemStackHandler(1)),
                new ModularSlot(new ItemStackHandler(1), 0));
    }
}
