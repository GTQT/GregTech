package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchSubclassValidityAndActiveSwapTest {

    private static Capability<IItemHandler> prevCap;

    @BeforeAll
    static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void itemStackGTAndInvWrapperSubclassesEvaluateReadOnlyWithoutMutation() {
        AtomicInteger mutations = new AtomicInteger();
        ItemStackHandler itemSub = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int s, @NotNull ItemStack st) { return st.getItem() != Items.COAL; }
            @Override protected void onContentsChanged(int s) { mutations.incrementAndGet(); }
        };
        GTItemStackHandler gtSub = new GTItemStackHandler(null, 2) {
            @Override public boolean isItemValid(int s, @NotNull ItemStack st) { return st.getItem() != Items.COAL; }
            @Override public void onContentsChanged(int s) { mutations.incrementAndGet(); }
        };
        InvWrapper invSub = new InvWrapper(new TileEntityDispenser() {
            @Override public void markDirty() { mutations.incrementAndGet(); }
        }) {
            @Override public int getSlotLimit(int s) { return 32; }
        };
        itemSub.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        gtSub.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        gtSub.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 8));
        gtSub.setAllowSameItemInsert(false);
        invSub.setStackInSlot(0, new ItemStack(Items.ARROW, 32));
        mutations.set(0);

        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(itemSub, 0) && ItemHandlerList.hasReadOnlyItemValidity(invSub, 0));
        assertEquals(1, ItemHandlerList.checkEmptiedSlotValidity(itemSub, 0, new ItemStack(Items.DIAMOND)));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(itemSub, 0, new ItemStack(Items.COAL)));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(gtSub, 0, new ItemStack(Items.GOLD_INGOT)));
        assertEquals(1, ItemHandlerList.checkEmptiedSlotValidity(gtSub, 0, new ItemStack(Items.DIAMOND)));
        assertEquals(32, WorkbenchTestHarness.viewSlot(invSub).getItemStackLimit(new ItemStack(Items.PAPER)));
        assertEquals(0, mutations.get());
    }

    @Test
    void customModifiableHandlerStaysPureOnHoverDragAndSwapsOnActiveClick() {
        CustomModifiableHandler custom = new CustomModifiableHandler(Items.GOLD_INGOT, 64);
        custom.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        custom.mutations.set(0);
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        InventoryViewSlot slot = WorkbenchTestHarness.viewSlot(custom);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, slot);

        assertEquals(-1, ItemHandlerList.checkEmptiedSlotValidity(custom, 0, new ItemStack(Items.DIAMOND)));
        assertFalse(slot.isItemValid(new ItemStack(Items.DIAMOND)));
        assertEquals(0, slot.getItemStackLimit(new ItemStack(Items.DIAMOND)));
        player.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 9));
        container.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        container.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        container.slotClick(-999, 0, ClickType.PICKUP, player);
        assertEquals(0, custom.mutations.get());

        player.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 2));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.IRON_INGOT, custom.getStackInSlot(0).getItem());
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 2));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.DIAMOND, custom.getStackInSlot(0).getItem());
        assertEquals(64, player.inventory.getItemStack().getCount());
        custom.mutations.set(0);
        assertFalse(slot.isItemValid(new ItemStack(Items.PAPER)));
        assertEquals(0, custom.mutations.get());
    }

    @Test
    void customModifiableHotbarSwapRespectsInsertItemCapAndConservesOverflow() {
        CustomModifiableHandler batteryLike = new CustomModifiableHandler(Items.GOLD_INGOT, 1);
        batteryLike.setStackInSlot(0, new ItemStack(Items.DIAMOND, 1));
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player,
                WorkbenchTestHarness.viewSlot(batteryLike));

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 3));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(Items.DIAMOND, batteryLike.getStackInSlot(0).getItem());
        assertEquals(3, player.inventory.getStackInSlot(0).getCount());

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT, 5));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(Items.IRON_INGOT, batteryLike.getStackInSlot(0).getItem());
        assertEquals(1, batteryLike.getStackInSlot(0).getCount());
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());
        assertEquals(Items.DIAMOND, player.inventory.getStackInSlot(1).getItem());
    }

    private static final class CustomModifiableHandler implements IItemHandlerModifiable {

        private final Item rejected;
        private final int limit;
        final AtomicInteger mutations = new AtomicInteger();
        private ItemStack stack = ItemStack.EMPTY;

        CustomModifiableHandler(Item rejected, int limit) {
            this.rejected = rejected;
            this.limit = limit;
        }

        @Override public int getSlots() { return 1; }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return stack; }
        @Override public int getSlotLimit(int slot) { return limit; }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack next) {
            mutations.incrementAndGet();
            this.stack = next;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack in, boolean simulate) {
            if (in.isEmpty() || in.getItem() == rejected) return in;
            int cap = Math.min(limit, in.getMaxStackSize());
            if (!stack.isEmpty() && !ItemHandlerHelper.canItemStacksStack(stack, in)) return in;
            int room = cap - stack.getCount();
            if (room <= 0) return in;
            int add = Math.min(room, in.getCount());
            if (!simulate) {
                mutations.incrementAndGet();
                stack = ItemHandlerHelper.copyStackWithSize(in, stack.getCount() + add);
            }
            return add == in.getCount() ? ItemStack.EMPTY : ItemHandlerHelper.copyStackWithSize(in, in.getCount() - add);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || stack.isEmpty()) return ItemStack.EMPTY;
            int take = Math.min(amount, stack.getCount());
            ItemStack out = ItemHandlerHelper.copyStackWithSize(stack, take);
            if (!simulate) {
                mutations.incrementAndGet();
                stack = take == stack.getCount() ? ItemStack.EMPTY : ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - take);
            }
            return out;
        }
    }
}
