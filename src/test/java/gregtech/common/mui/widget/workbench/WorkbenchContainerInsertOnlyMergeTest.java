package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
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

class WorkbenchContainerInsertOnlyMergeTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void leftAndRightClickMergeIntoNonEmptyInsertOnlyFilterSlotWithoutWeakeningCanTake() {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        InventoryViewSlot slot = createViewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_INSERT, Items.DIAMOND));
        TestContainer container = new TestContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();

        assertFalse(slot.canTakeStack(player));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(10, chest.getStackInSlot(0).getCount());

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 12));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(22, chest.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 5));
        container.slotClick(0, 1, ClickType.PICKUP, player);
        assertEquals(23, chest.getStackInSlot(0).getCount());
        assertEquals(4, player.inventory.getItemStack().getCount());
    }

    @Test
    void insertOnlyMergeClampsToLimitRejectsCrossItemAndBlocksPickupAllDupe() {
        ItemStackHandler chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.DIAMOND, 60));
        TestContainer container = new TestContainer(createViewSlot(
                ItemHandlerTestSupport.wrapWithFilterCover(chest, ItemFilterMode.FILTER_INSERT, Items.DIAMOND)));
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 10));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(64, chest.getStackInSlot(0).getCount());
        assertEquals(6, player.inventory.getItemStack().getCount());

        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(64, chest.getStackInSlot(0).getCount());
        player.inventory.setItemStack(new ItemStack(Items.EMERALD, 5));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.DIAMOND, chest.getStackInSlot(0).getItem());
        assertEquals(Items.EMERALD, player.inventory.getItemStack().getItem());

        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 1));
        container.slotClick(0, 0, ClickType.PICKUP_ALL, player);
        assertEquals(64, chest.getStackInSlot(0).getCount());
        assertEquals(1, player.inventory.getItemStack().getCount());
    }

    @Test
    void insertOnlyOversizedSlotMergesWithoutWeakeningExtraction() {
        IItemHandler oversizedInsertOnly = new IItemHandler() {
            int count = 1000;
            @Override public int getSlots() { return 1; }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return new ItemStack(Items.IRON_INGOT, count); }
            @Override public int getSlotLimit(int s) { return Integer.MAX_VALUE; }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) { return ItemStack.EMPTY; }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (st.isEmpty() || st.getItem() != Items.IRON_INGOT) return st;
                int add = (int) Math.min(st.getCount(), (long) Integer.MAX_VALUE - count);
                if (!sim) count += add;
                int rem = st.getCount() - add;
                return rem > 0 ? new ItemStack(Items.IRON_INGOT, rem) : ItemStack.EMPTY;
            }
        };
        TestContainer container = new TestContainer(createViewSlot(oversizedInsertOnly));
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        player.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 20));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(1020, oversizedInsertOnly.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());
    }

    @Test
    void insertOnlyConveyorSlotMergesAndConservesItems() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 8));
        InventoryViewSlot slot = createViewSlot(ItemHandlerTestSupport.wrapWithConveyorCover(
                backing, CoverConveyor.ConveyorMode.IMPORT, ManualImportExportMode.DISABLED, null));
        TestContainer container = new TestContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();

        assertFalse(slot.canTakeStack(player));
        player.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 4));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(12, backing.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());
    }

    private static InventoryViewSlot createViewSlot(IItemHandler handler) {
        return new InventoryViewSlot(new InventoryViewHandler(() -> new ItemHandlerList(handler), 1, 1), 0);
    }

    private static final class TestContainer extends WorkbenchContainer implements ContainerAccessor {
        private final List<ModularSlot> shiftSlots;
        TestContainer(ModularSlot slot) {
            this.shiftSlots = Collections.singletonList(slot);
            addSlotToContainer(slot.slotGroup(new SlotGroup("connected_inventory", 1, 100, true)));
        }
        @Override public int getDragEvent() { return 0; }
        @Override public List<ModularSlot> getShiftClickSlots() { return shiftSlots; }
    }
}
