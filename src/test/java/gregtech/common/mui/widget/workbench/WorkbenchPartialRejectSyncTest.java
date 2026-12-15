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

import com.cleanroommc.modularui.screen.ModularContainer;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.applyPackets;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.clientMirror;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createContainer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.createPlayer;
import static gregtech.common.mui.widget.workbench.WorkbenchTestHarness.viewSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchPartialRejectSyncTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void partialPickupRejectResyncsDelayedDoubleClickForSameAndDifferentItems(boolean sameItem) {
        Item bagItem = sameItem ? Items.STICK : Items.DIAMOND;
        EntityPlayer cp = createPlayer(true), sp = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ModularContainer client = clientMirror(cp, 0);
        WorkbenchContainer server = createContainer(sp, packets, viewSlot(partialPipe(16)));
        initDoubleClickBags(bagItem, 32, cp, sp);
        client.slotClick(0, 0, ClickType.PICKUP, cp);
        server.slotClick(0, 0, ClickType.PICKUP, sp);
        doubleClickSlot(client, cp, server, sp, 1);
        assertTrue(cp.inventory.getStackInSlot(1).isEmpty());
        applyPackets(client, cp.inventory, packets);
        assertEquals(5, cp.inventory.getStackInSlot(1).getCount());
        assertEquals(sameItem ? 24 : 16, cp.inventory.getStackInSlot(0).getCount());
        assertEquals(sameItem ? 0 : 8, cp.inventory.getItemStack().getCount());
    }

    @Test
    void partialQuickCraftRejectResyncsDelayedDoubleClick() {
        EntityPlayer cp = createPlayer(true), sp = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ModularContainer client = clientMirror(cp, 0);
        WorkbenchContainer server = createContainer(sp, packets, viewSlot(partialPipe(16)));
        initDoubleClickBags(Items.DIAMOND, 64, cp, sp);
        dragSlots(client, cp, 0, 3);
        dragSlots(server, sp, 0, 3);
        doubleClickSlot(client, cp, server, sp, 1);
        assertTrue(cp.inventory.getStackInSlot(1).isEmpty());
        applyPackets(client, cp.inventory, packets);
        assertEquals(5, cp.inventory.getStackInSlot(1).getCount());
        assertEquals(32, cp.inventory.getStackInSlot(2).getCount());
        assertEquals(8, cp.inventory.getItemStack().getCount());
    }

    @Test
    void exceptionAfterPartialInsertConservesItemsAcrossAllFourModes() {
        EntityPlayer player = createPlayer(false);
        ThrowOnSecondInsertHandler h1 = new ThrowOnSecondInsertHandler(16);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 40));
        assertThrows(IllegalStateException.class, () -> createContainer(player, viewSlot(h1)).slotClick(0, 0, ClickType.PICKUP, player));
        assertEquals(16, h1.stored);
        assertEquals(24, player.inventory.getItemStack().getCount());

        ThrowOnSecondInsertHandler h2 = new ThrowOnSecondInsertHandler(16);
        player.inventory.setItemStack(ItemStack.EMPTY);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        assertThrows(IllegalStateException.class, () -> createContainer(player, viewSlot(h2)).slotClick(0, 0, ClickType.SWAP, player));
        assertEquals(16, h2.stored);
        assertEquals(24, player.inventory.getStackInSlot(0).getCount());

        ThrowOnSecondInsertHandler h3 = new ThrowOnSecondInsertHandler(16);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        assertThrows(IllegalStateException.class, () -> createContainer(player, viewSlot(h3)).slotClick(1, 0, ClickType.QUICK_MOVE, player));
        assertEquals(16, h3.stored);
        assertEquals(24, player.inventory.getStackInSlot(0).getCount());

        ThrowOnSecondInsertHandler h4 = new ThrowOnSecondInsertHandler(16);
        player.inventory.setInventorySlotContents(0, ItemStack.EMPTY);
        player.inventory.setItemStack(new ItemStack(Items.STICK, 64));
        WorkbenchContainer drag = createContainer(player, viewSlot(h4));
        assertThrows(IllegalStateException.class, () -> dragSlots(drag, player, 0, 1));
        assertEquals(16, h4.stored);
        assertEquals(64, h4.stored + player.inventory.getStackInSlot(0).getCount() + player.inventory.getItemStack().getCount());
    }

    @Test
    void emptyHotbarSwapOnLimitedExtractSlotAndRejectedEmptyPickupPreserveConservation() {
        List<Packet<?>> packets = new ArrayList<>();
        EntityPlayer player = createPlayer(false), clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        IItemHandler limitedExtract = new SingleSlotStub() {
            int stored = 40;
            boolean taken;
            @NotNull @Override public ItemStack getStackInSlot(int s) { return new ItemStack(Items.STICK, stored); }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) {
                if (taken || stored <= 0) return ItemStack.EMPTY;
                int n = Math.min(6, Math.min(amt, stored));
                if (!sim) { stored -= n; taken = true; }
                return new ItemStack(Items.STICK, n);
            }
        };
        WorkbenchContainer server = createContainer(player, packets, viewSlot(limitedExtract));
        ModularContainer client = clientMirror(clientPlayer, 40);
        server.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(34, limitedExtract.getStackInSlot(0).getCount());
        assertEquals(6, player.inventory.getStackInSlot(0).getCount());
        applyPackets(client, clientPlayer.inventory, packets);
        assertEquals(6, clientPlayer.inventory.getStackInSlot(0).getCount());

        AtomicInteger simCalls = new AtomicInteger();
        IItemHandler rejectEmpty = new SingleSlotStub() {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { if (sim) simCalls.incrementAndGet(); return st; }
        };
        player.inventory.setItemStack(new ItemStack(Items.STICK, 8));
        createContainer(player, viewSlot(rejectEmpty)).slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(1, simCalls.get());
        assertEquals(8, player.inventory.getItemStack().getCount());
    }

    private static void initDoubleClickBags(Item bagItem, int cursorSticks, EntityPlayer... players) {
        for (EntityPlayer p : players) {
            p.inventory.setInventorySlotContents(0, new ItemStack(bagItem, 8));
            p.inventory.setInventorySlotContents(1, new ItemStack(bagItem, 5));
            p.inventory.setItemStack(new ItemStack(Items.STICK, cursorSticks));
        }
    }

    private static void doubleClickSlot(ModularContainer c, EntityPlayer cp, WorkbenchContainer s, EntityPlayer sp, int id) {
        for (ClickType t : new ClickType[] { ClickType.PICKUP, ClickType.PICKUP_ALL }) {
            c.slotClick(id, 0, t, cp);
            s.slotClick(id, 0, t, sp);
        }
    }

    private static void dragSlots(ModularContainer c, EntityPlayer p, int... ids) {
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, p);
        for (int id : ids) c.slotClick(id, 1, ClickType.QUICK_CRAFT, p);
        c.slotClick(-999, 2, ClickType.QUICK_CRAFT, p);
    }

    private static IItemHandler partialPipe(int realCap) {
        return new SingleSlotStub() {
            int stored;
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (st.isEmpty() || st.getItem() != Items.STICK) return st;
                if (sim) return ItemStack.EMPTY;
                int acc = Math.min(st.getCount(), Math.max(0, realCap - stored));
                stored += acc;
                return st.getCount() > acc ? new ItemStack(Items.STICK, st.getCount() - acc) : ItemStack.EMPTY;
            }
        };
    }

    private static final class ThrowOnSecondInsertHandler extends SingleSlotStub {
        final int firstAccept;
        int stored, realCalls;
        ThrowOnSecondInsertHandler(int firstAccept) { this.firstAccept = firstAccept; }
        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
            if (sim) return ItemStack.EMPTY;
            if (++realCalls == 1) { int acc = Math.min(st.getCount(), firstAccept); stored += acc; return st.getCount() > acc ? new ItemStack(Items.STICK, st.getCount() - acc) : ItemStack.EMPTY; }
            throw new IllegalStateException("boom");
        }
    }

    private abstract static class SingleSlotStub implements IItemHandler {
        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) { return ItemStack.EMPTY; }
    }
}
