package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryViewSlotConservationTest {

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
    void quickCraftDragOnInsertOnlyFilterConservesTotalItems() {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        InventoryViewSlot slot = createViewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_INSERT, Items.DIAMOND));
        TestContainer container = new TestContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();

        dragAcrossSlot(container, player, new ItemStack(Items.DIAMOND, 20));
        assertEquals(30, chest.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());

        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 40));
        dragAcrossSlot(container, player, new ItemStack(Items.DIAMOND, 30));
        assertEquals(64, chest.getStackInSlot(0).getCount());
        assertEquals(6, player.inventory.getItemStack().getCount());
    }

    @Test
    void extractOnlyFilterNeverDestroysOnDragOrQuickMoveAndExtractsCleanly() {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.EMERALD, 64));
        InventoryViewSlot slot = createViewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_EXTRACT, Items.EMERALD));
        TestContainer container = new TestContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();

        dragAcrossSlot(container, player, new ItemStack(Items.EMERALD, 16));
        assertEquals(64, chest.getStackInSlot(0).getCount());
        assertEquals(16, player.inventory.getItemStack().getCount());

        assertEquals(16, runQuickMoveInto(slot, new ItemStack(Items.EMERALD, 16)).getCount());
        assertEquals(64, chest.getStackInSlot(0).getCount());

        player.inventory.setItemStack(ItemStack.EMPTY);
        container.slotClick(0, 1, ClickType.PICKUP, player);
        assertEquals(32, chest.getStackInSlot(0).getCount());
        assertEquals(32, player.inventory.getItemStack().getCount());
    }

    @Test
    void conveyorAndProxyConserveItemsAndReturnDefensiveGetStackCopy() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        IItemHandler conv = ItemHandlerTestSupport.wrapWithConveyorCover(
                backing, CoverConveyor.ConveyorMode.IMPORT, ManualImportExportMode.DISABLED, null);

        InventoryViewSlot convSlot = createViewSlot(conv);
        ItemStack copy = convSlot.getStack();
        copy.grow(5);
        assertEquals(10, backing.getStackInSlot(0).getCount());
        convSlot.putStack(copy);
        assertEquals(15, backing.getStackInSlot(0).getCount());
        convSlot.putStack(new ItemStack(Items.GOLD_INGOT, 1));
        assertEquals(15, backing.getStackInSlot(0).getCount());

        ItemStackHandler out = new ItemStackHandler(1);
        out.setStackInSlot(0, new ItemStack(Items.COAL, 12));
        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemStackHandler(1), out);
        InventoryViewSlot outSlot = new InventoryViewSlot(
                new InventoryViewHandler(() -> new ItemHandlerList(proxy), 2, 2), 1);
        assertFalse(outSlot.isItemValid(new ItemStack(Items.COAL, 4)));
        outSlot.putStack(new ItemStack(Items.COAL, 7));
        assertEquals(7, out.getStackInSlot(0).getCount());
    }

    @Test
    void saturatedOversizedSlotRejectsOverflowAndPreventsQuickMoveWipe() {
        IItemHandler fullNonVoiding = new IItemHandler() {
            int count = Integer.MAX_VALUE;
            @Override public int getSlots() { return 1; }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return new ItemStack(Items.CLAY_BALL, count); }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) {
                int take = Math.min(amt, Math.min(64, count));
                if (!sim) count -= take;
                return new ItemStack(Items.CLAY_BALL, take);
            }
            @Override public int getSlotLimit(int s) { return Integer.MAX_VALUE; }
        };

        InventoryViewSlot slot = createViewSlot(fullNonVoiding);
        assertEquals(64, slot.getStack().getCount());
        assertFalse(slot.isItemValid(new ItemStack(Items.CLAY_BALL, 1)));
        assertEquals(64, slot.getItemStackLimit(new ItemStack(Items.CLAY_BALL, 64)));
        assertEquals(64, runQuickMoveInto(slot, new ItemStack(Items.CLAY_BALL, 64)).getCount());
        assertEquals(Integer.MAX_VALUE, fullNonVoiding.getStackInSlot(0).getCount());
    }

    private static void dragAcrossSlot(Container container, EntityPlayer player, ItemStack cursor) {
        player.inventory.setItemStack(cursor);
        container.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        container.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        container.slotClick(-999, 2, ClickType.QUICK_CRAFT, player);
    }

    private static InventoryViewSlot createViewSlot(IItemHandler handler) {
        return new InventoryViewSlot(new InventoryViewHandler(() -> new ItemHandlerList(handler), 1, 1), 0);
    }

    private static ItemStack runQuickMoveInto(InventoryViewSlot targetSlot, ItemStack moving) {
        targetSlot.slotGroup(new SlotGroup("connected_inventory", 1, 100, true));
        ModularSlot fromSlot = new ModularSlot(new ItemStackHandler(1), 0)
                .slotGroup(new SlotGroup("player", 1, 10, true));
        return new TestModularContainer(targetSlot).runTransfer(fromSlot, moving.copy());
    }

    private static final class TestContainer extends Container {
        TestContainer(Slot slot) { addSlotToContainer(slot); }
        @Override public boolean canInteractWith(@NotNull EntityPlayer player) { return true; }
    }

    private static final class TestModularContainer extends ModularContainer {
        private final List<ModularSlot> shiftSlots;
        TestModularContainer(ModularSlot slot) { this.shiftSlots = Collections.singletonList(slot); }
        @Override public List<ModularSlot> getShiftClickSlots() { return shiftSlots; }
        ItemStack runTransfer(ModularSlot fromSlot, ItemStack stack) { return transferItem(fromSlot, stack); }
    }
}
