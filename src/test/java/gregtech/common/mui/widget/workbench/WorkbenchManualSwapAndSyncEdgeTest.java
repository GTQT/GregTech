package gregtech.common.mui.widget.workbench;

import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchManualSwapAndSyncEdgeTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void emptyHotbarSwapOnLiveReferenceInvWrapperConservesFullAndLimitedExtract() {
        EntityPlayer player = createPlayer(false);
        InventoryBasic backing = new InventoryBasic("chest", false, 1);
        backing.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        IItemHandler filtered = ItemHandlerTestSupport.wrapWithFilterCover(
                new InvWrapper(backing), ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        createContainer(player, viewSlot(filtered)).slotClick(0, 0, ClickType.SWAP, player);
        assertTrue(backing.getStackInSlot(0).isEmpty());
        assertEquals(40, player.inventory.getStackInSlot(0).getCount());

        player.inventory.setInventorySlotContents(0, ItemStack.EMPTY);
        IItemHandler liveLimited = new IItemHandler() {
            ItemStack live = new ItemStack(Items.STICK, 40);
            boolean taken;
            @Override public int getSlots() { return 1; }
            @Override public int getSlotLimit(int s) { return 64; }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return live; }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) {
                if (taken || live.isEmpty()) return ItemStack.EMPTY;
                int n = Math.min(6, Math.min(amt, live.getCount()));
                if (!sim) { taken = true; return live.splitStack(n); }
                return new ItemStack(Items.STICK, n);
            }
        };
        createContainer(player, viewSlot(liveLimited)).slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(34, liveLimited.getStackInSlot(0).getCount());
        assertEquals(6, player.inventory.getStackInSlot(0).getCount());
    }

    @Test
    void accurateSimulateLimitMixedDragResyncsDelayedDoubleClick() {
        EntityPlayer cp = createPlayer(true), sp = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ModularContainer client = clientMirror(cp, 0);
        WorkbenchContainer server = createContainer(sp, packets, viewSlot(accurateCapHandler(0, 8, false)));
        for (EntityPlayer p : new EntityPlayer[] { cp, sp }) {
            p.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 8));
            p.inventory.setInventorySlotContents(1, new ItemStack(Items.DIAMOND, 5));
            p.inventory.setItemStack(new ItemStack(Items.STICK, 32));
        }
        dragSlots(client, cp, 0, 3);
        dragSlots(server, sp, 0, 3);
        doubleClickSlot(client, cp, server, sp, 1);
        assertTrue(cp.inventory.getStackInSlot(1).isEmpty());
        applyPackets(client, cp.inventory, packets);
        assertEquals(5, cp.inventory.getStackInSlot(1).getCount());
        assertEquals(16, cp.inventory.getStackInSlot(2).getCount());
        assertEquals(8, cp.inventory.getItemStack().getCount());
    }

    @Test
    void accurateSimulateNonEmptyPickupLimitResyncsDelayedDoubleClick() {
        EntityPlayer cp = createPlayer(true), sp = createPlayer(false);
        List<Packet<?>> packets = new ArrayList<>();
        ItemStackHandler clientBacking = new ItemStackHandler(1);
        clientBacking.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        ModularContainer client = createContainer(cp, viewSlot(clientBacking));
        WorkbenchContainer server = createContainer(sp, packets, viewSlot(accurateCapHandler(10, 16, true)));
        for (EntityPlayer p : new EntityPlayer[] { cp, sp }) {
            p.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 8));
            p.inventory.setInventorySlotContents(1, new ItemStack(Items.DIAMOND, 5));
            p.inventory.setItemStack(new ItemStack(Items.STICK, 32));
        }
        client.slotClick(0, 0, ClickType.PICKUP, cp);
        server.slotClick(0, 0, ClickType.PICKUP, sp);
        doubleClickSlot(client, cp, server, sp, 1);
        assertTrue(cp.inventory.getStackInSlot(1).isEmpty());
        applyPackets(client, cp.inventory, packets);
        assertEquals(5, cp.inventory.getStackInSlot(1).getCount());
        assertEquals(16, client.getSlot(0).getStack().getCount());
        assertEquals(26, cp.inventory.getStackInSlot(0).getCount());
        assertEquals(8, cp.inventory.getItemStack().getCount());
    }

    @Test
    void quickMoveNonViewTargetThrowBeforeWritePreservesExactSource() {
        EntityPlayer player = createPlayer(false);
        IItemHandler pipe = accurateCapHandler(0, 16, false);
        ModularSlot throwingEmpty = new ModularSlot(new ItemStackHandler(1), 0) {
            @Override public void putStack(@NotNull ItemStack stack) { throw new IllegalStateException("boom-empty"); }
        };
        WorkbenchContainer c1 = createContainer(player, viewSlot(pipe), throwingEmpty);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        assertThrows(IllegalStateException.class, () -> c1.slotClick(2, 0, ClickType.QUICK_MOVE, player));
        assertEquals(24, player.inventory.getStackInSlot(0).getCount());
        assertTrue(throwingEmpty.getStack().isEmpty());

        ItemStackHandler existing = new ItemStackHandler(1);
        existing.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        ModularSlot throwingMerge = new ModularSlot(existing, 0) {
            @Override public void putStack(@NotNull ItemStack stack) { throw new IllegalStateException("boom-merge"); }
        };
        WorkbenchContainer c2 = createContainer(player, viewSlot(accurateCapHandler(0, 0, false)), throwingMerge);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
        assertThrows(IllegalStateException.class, () -> c2.slotClick(2, 0, ClickType.QUICK_MOVE, player));
        assertEquals(1, existing.getStackInSlot(0).getCount());
        assertEquals(40, player.inventory.getStackInSlot(0).getCount());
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

    private static IItemHandler accurateCapHandler(int initial, int cap, boolean expose) {
        return new IItemHandler() {
            int stored = initial;
            @Override public int getSlots() { return 1; }
            @Override public int getSlotLimit(int s) { return 64; }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return expose && stored > 0 ? new ItemStack(Items.STICK, stored) : ItemStack.EMPTY; }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) { return ItemStack.EMPTY; }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (st.isEmpty() || st.getItem() != Items.STICK) return st;
                int acc = Math.min(st.getCount(), Math.max(0, cap - stored));
                if (!sim) stored += acc;
                return st.getCount() > acc ? new ItemStack(Items.STICK, st.getCount() - acc) : ItemStack.EMPTY;
            }
        };
    }
}
