package gregtech.common.mui.widget.workbench;

import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchSwapAndDragSyncParityTest {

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
    void predictedDragAfterServerEmptiedCraftCursorCorrectsBothDestinations() {
        EntityPlayer clientPlayer = createPlayer(true);
        EntityPlayer serverPlayer = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        var client = clientMirror(clientPlayer, 0);
        var server = createContainer(serverPlayer, packets, viewSlot(new SingleItemStackHandler(1)));
        server.armCraftSync(serverPlayer);
        clientPlayer.inventory.setItemStack(new ItemStack(Items.STICK, 2));
        dragSlots(client, clientPlayer, 3, 4);
        dragSlots(server, serverPlayer, 3, 4);
        assertEquals(1, client.getSlot(3).getStack().getCount());
        assertEquals(1, client.getSlot(4).getStack().getCount());
        applyPackets(client, clientPlayer.inventory, packets);
        assertTrue(client.getSlot(3).getStack().isEmpty());
        assertTrue(client.getSlot(4).getStack().isEmpty());
        assertTargetedSetSlots(packets, 3, 4, -1);
    }

    @Test
    void pipelinedQuickMoveThenSwapOnNormalSlotHealsDesyncWithoutWindowItems() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        fillSticks(player, clientPlayer, 3, 36);
        setBoth(player, clientPlayer, 0, new ItemStack(Items.EMERALD, 8));
        setBoth(player, clientPlayer, 2, new ItemStack(Items.GOLD_INGOT, 5));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(new OversizedChestStub(Items.DIAMOND, 100)));
        ModularContainer client = clientMirror(clientPlayer, 100);

        client.slotClick(0, 0, ClickType.QUICK_MOVE, clientPlayer);
        client.slotClick(1, 2, ClickType.SWAP, clientPlayer);
        server.slotClick(0, 0, ClickType.QUICK_MOVE, player);
        List<Packet<?>> delivered = new ArrayList<>(packets);
        packets.clear();
        server.slotClick(1, 2, ClickType.SWAP, player);
        assertTargetedSetSlots(packets, 1, 3, -1);
        delivered.addAll(packets);

        applyPackets(client, clientPlayer.inventory, delivered);
        assertEquals(36, client.getSlot(0).getStack().getCount());
        assertEquals(Items.GOLD_INGOT, clientPlayer.inventory.getStackInSlot(0).getItem());
        assertEquals(64, clientPlayer.inventory.getStackInSlot(1).getCount());
        assertEquals(8, clientPlayer.inventory.getStackInSlot(2).getCount());
        assertTrue(clientPlayer.inventory.getItemStack().isEmpty());
    }

    @Test
    void pipelinedQuickMoveThenQuickCraftOnNormalSlotsHealsWithoutWindowItems() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        fillSticks(player, clientPlayer, 0, 36);
        setBoth(player, clientPlayer, 1, ItemStack.EMPTY);
        setBoth(player, clientPlayer, 2, new ItemStack(Items.EMERALD, 1));
        setBoth(player, clientPlayer, 3, new ItemStack(Items.EMERALD, 1));
        player.inventory.setItemStack(new ItemStack(Items.EMERALD, 4));
        clientPlayer.inventory.setItemStack(new ItemStack(Items.EMERALD, 4));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(new OversizedChestStub(Items.DIAMOND, 100)));
        ModularContainer client = clientMirror(clientPlayer, 100);

        client.slotClick(0, 0, ClickType.QUICK_MOVE, clientPlayer);
        dragSlots(client, clientPlayer, 3, 4);
        server.slotClick(0, 0, ClickType.QUICK_MOVE, player);
        List<Packet<?>> delivered = new ArrayList<>(packets);
        packets.clear();
        dragSlots(server, player, 3, 4);
        assertTargetedSetSlots(packets, 3, 4, -1);
        delivered.addAll(packets);

        applyPackets(client, clientPlayer.inventory, delivered);
        assertEquals(36, client.getSlot(0).getStack().getCount());
        assertEquals(64, clientPlayer.inventory.getStackInSlot(1).getCount());
        assertEquals(3, clientPlayer.inventory.getStackInSlot(2).getCount());
        assertEquals(3, clientPlayer.inventory.getStackInSlot(3).getCount());
        assertTrue(clientPlayer.inventory.getItemStack().isEmpty());
    }

    @Test
    void postArmedSwapWithHotbarOverflowIntoExistingMainStackSyncsTargetedSlotsOnly() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        SingleItemStackHandler single = new SingleItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(single));
        ModularContainer client = clientMirror(clientPlayer, 0);
        client.putStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        player.inventory.setInventorySlotContents(20, new ItemStack(Items.GOLD_INGOT, 3));
        clientPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 10));
        clientPlayer.inventory.setInventorySlotContents(20, new ItemStack(Items.GOLD_INGOT, 3));

        server.slotClick(0, 1, ClickType.SWAP, player);
        assertTargetedSetSlots(packets, 0, 2, 21, -1);
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(Items.IRON_INGOT, client.getSlot(0).getStack().getItem());
        assertEquals(9, clientPlayer.inventory.getStackInSlot(1).getCount());
        assertEquals(4, clientPlayer.inventory.getStackInSlot(20).getCount());
    }

    @Test
    void quickCraftAbortAndInvalidSwapDragTypeEmitNoWindowItems() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        SingleItemStackHandler chest = new SingleItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 1));
        WorkbenchContainer server = createContainer(player, packets, viewSlot(chest));
        server.slotClick(0, 0, ClickType.PICKUP, player);
        server.slotClick(0, 0, ClickType.PICKUP, player);
        packets.clear();

        player.inventory.setItemStack(new ItemStack(Items.EMERALD, 4));
        server.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        server.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        server.slotClick(1, 0, ClickType.PICKUP, player);
        assertTargetedSetSlots(packets, 1, -1);
        packets.clear();

        server.slotClick(0, 9, ClickType.SWAP, player);
        assertTargetedSetSlots(packets, 0, -1);
        assertEquals(Items.DIAMOND, chest.getStackInSlot(0).getItem());
    }

    private static void fillSticks(EntityPlayer a, EntityPlayer b, int from, int to) {
        for (int i = from; i < to; i++) setBoth(a, b, i, new ItemStack(Items.STICK, 1));
    }

    private static void setBoth(EntityPlayer a, EntityPlayer b, int slot, ItemStack stack) {
        a.inventory.setInventorySlotContents(slot, stack.copy());
        b.inventory.setInventorySlotContents(slot, stack.copy());
    }

    private static void dragSlots(ModularContainer c, EntityPlayer p, int... slotIds) {
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, p);
        for (int id : slotIds) c.slotClick(id, 1, ClickType.QUICK_CRAFT, p);
        c.slotClick(-999, 2, ClickType.QUICK_CRAFT, p);
    }
}
