package gregtech.common.mui.widget.workbench;

import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.clientMirror;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryViewSlotRemainderTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void pickupLeftAndRightClickRetainUninsertedRemainderOnCursor() {
        EntityPlayer player = createPlayer(false);
        OverReportingHandler partial = new OverReportingHandler(Items.STICK, 0, 16, false, false, false);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 40));
        createContainer(player, viewSlot(partial)).slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(16, partial.stored);
        assertEquals(24, player.inventory.getItemStack().getCount());

        OverReportingHandler rejectAll = new OverReportingHandler(Items.STICK, 0, 0, false, false, false);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
        createContainer(player, viewSlot(rejectAll)).slotClick(0, 1, ClickType.PICKUP, player);
        assertEquals(0, rejectAll.stored);
        assertEquals(10, player.inventory.getItemStack().getCount());

        for (boolean extractable : new boolean[] { false, true }) {
            OverReportingHandler nonEmpty = new OverReportingHandler(Items.STICK, 10, 16, true, extractable, false);
            player.inventory.setItemStack(new ItemStack(Items.STICK, 20));
            createContainer(player, viewSlot(nonEmpty)).slotClick(0, 0, ClickType.PICKUP, player);
            assertEquals(16, nonEmpty.stored);
            assertEquals(14, player.inventory.getItemStack().getCount());
        }
    }

    @Test
    void quickMoveSpillsUninsertedRemainderToNextSlotAndSource() {
        EntityPlayer player = createPlayer(false);
        OverReportingHandler partial = new OverReportingHandler(Items.STICK, 0, 16, false, false, false);
        ItemStackHandler fallback = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return 20; }
        };
        WorkbenchContainer container = createContainer(player, viewSlot(partial), new ModularSlot(fallback, 0));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 50));
        container.slotClick(2, 0, ClickType.QUICK_MOVE, player);
        assertEquals(16, partial.stored);
        assertEquals(20, fallback.getStackInSlot(0).getCount());
        assertEquals(14, player.inventory.getStackInSlot(0).getCount());

        OverReportingHandler nonEmpty = new OverReportingHandler(Items.STICK, 10, 16, true, false, false);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 20));
        createContainer(player, viewSlot(nonEmpty)).slotClick(1, 0, ClickType.QUICK_MOVE, player);
        assertEquals(16, nonEmpty.stored);
        assertEquals(14, player.inventory.getStackInSlot(0).getCount());
    }

    @Test
    void quickCraftDragRetainsUninsertedRemainderOnCursorAfterDistribution() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false);
        EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        OverReportingHandler partial = new OverReportingHandler(Items.STICK, 0, 16, false, false, false);
        WorkbenchContainer server = createContainer(player, packets, viewSlot(partial));
        ModularContainer client = clientMirror(clientPlayer, 0);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 64));
        dragSlots(server, player, 0, 0, 1);
        assertEquals(16, partial.stored);
        assertEquals(32, player.inventory.getStackInSlot(0).getCount());
        assertEquals(16, player.inventory.getItemStack().getCount());
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(16, clientPlayer.inventory.getItemStack().getCount());

        OverReportingHandler zero = new OverReportingHandler(Items.STICK, 0, 0, false, false, false);
        player.inventory.setInventorySlotContents(1, ItemStack.EMPTY);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
        dragSlots(createContainer(player, viewSlot(zero)), player, 1, 0, 2);
        assertEquals(0, zero.stored);
        assertEquals(1, player.inventory.getStackInSlot(1).getCount());
        assertEquals(9, player.inventory.getItemStack().getCount());
    }

    @Test
    void swapEmptyAndNonEmptyTargetsRetainUninsertedRemainderInHotbar() {
        EntityPlayer player = createPlayer(false);
        OverReportingHandler partialEmpty = new OverReportingHandler(Items.STICK, 0, 16, false, false, false);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        createContainer(player, viewSlot(partialEmpty)).slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(16, partialEmpty.stored);
        assertEquals(24, player.inventory.getStackInSlot(0).getCount());

        OverReportingHandler rejectEmpty = new OverReportingHandler(Items.STICK, 0, 0, false, false, false);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 12));
        createContainer(player, viewSlot(rejectEmpty)).slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(0, rejectEmpty.stored);
        assertEquals(12, player.inventory.getStackInSlot(0).getCount());

        OverReportingHandler nonEmpty = new OverReportingHandler(Items.STICK, 10, 16, true, true, false);
        WorkbenchContainer nonEmptyContainer = createContainer(player, viewSlot(nonEmpty));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        nonEmptyContainer.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(16, nonEmpty.stored);
        assertEquals(34, player.inventory.getStackInSlot(0).getCount());

        player.inventory.setInventorySlotContents(1, new ItemStack(Items.EMERALD, 12));
        nonEmptyContainer.slotClick(0, 1, ClickType.SWAP, player);
        assertEquals(16, nonEmpty.stored);
        assertEquals(Items.EMERALD, player.inventory.getStackInSlot(1).getItem());
        assertEquals(12, player.inventory.getStackInSlot(1).getCount());
    }

    @Test
    void normalFullAcceptAndVoidingControlsRemainIntact() {
        for (boolean voiding : new boolean[] { false, true }) {
            EntityPlayer player = createPlayer(false);
            OverReportingHandler handler = new OverReportingHandler(Items.STICK, 0, 64, false, false, voiding);
            WorkbenchContainer container = createContainer(player, viewSlot(handler));
            player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
            container.slotClick(0, 0, ClickType.PICKUP, player);
            assertTrue(player.inventory.getItemStack().isEmpty());
            player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 10));
            container.slotClick(1, 0, ClickType.QUICK_MOVE, player);
            assertTrue(player.inventory.getStackInSlot(0).isEmpty());
            player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
            dragSlots(container, player, 0, 0);
            assertTrue(player.inventory.getItemStack().isEmpty());
            player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 10));
            container.slotClick(0, 0, ClickType.SWAP, player);
            assertTrue(player.inventory.getStackInSlot(0).isEmpty());
            assertEquals(voiding ? 0 : 40, handler.stored);
        }
    }

    private static void dragSlots(WorkbenchContainer c, EntityPlayer p, int mode, int... ids) {
        c.slotClick(-999, mode << 2, ClickType.QUICK_CRAFT, p);
        for (int id : ids) c.slotClick(id, (mode << 2) | 1, ClickType.QUICK_CRAFT, p);
        c.slotClick(-999, (mode << 2) | 2, ClickType.QUICK_CRAFT, p);
    }

    private static final class OverReportingHandler implements IItemHandler {
        private final Item item;
        private final int realCap;
        private final boolean exposeStack, extractable, voiding;
        int stored;

        OverReportingHandler(Item item, int initial, int realCap, boolean expose, boolean extract, boolean voiding) {
            this.item = item; this.stored = initial; this.realCap = realCap;
            this.exposeStack = expose; this.extractable = extract; this.voiding = voiding;
        }
        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return exposeStack && stored > 0 ? new ItemStack(item, stored) : ItemStack.EMPTY; }
        @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
            if (stack.isEmpty() || stack.getItem() != item) return stack;
            if (voiding || sim) return ItemStack.EMPTY;
            int accepted = Math.min(stack.getCount(), Math.max(0, realCap - stored));
            stored += accepted;
            int rem = stack.getCount() - accepted;
            return rem > 0 ? new ItemStack(item, rem) : ItemStack.EMPTY;
        }
        @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
            if (!extractable || stored <= 0 || amount <= 0) return ItemStack.EMPTY;
            int taken = Math.min(amount, stored);
            if (!sim) stored -= taken;
            return new ItemStack(item, taken);
        }
    }
}
