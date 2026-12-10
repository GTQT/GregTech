package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchShiftTransferConservationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void craftingOutputQuickTransferRespectsPartialNonModifiableLimit() {
        PartialAcceptHandler partialA = new PartialAcceptHandler(16);
        PartialAcceptHandler partialB = new PartialAcceptHandler(16);
        ItemHandlerList connected = new ItemHandlerList(partialA, partialB);
        InventoryViewHandler view = new InventoryViewHandler(() -> connected, 2, 2);

        SlotGroup group = new SlotGroup("connected_inventory", 2, 100, true);
        new InventoryViewSlot(view, 0).slotGroup(group);
        new InventoryViewSlot(view, 1).slotGroup(group);

        IWorkbenchHolder holder = Mockito.mock(IWorkbenchHolder.class);
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, connected, new ItemStackHandler(9));
        Mockito.when(holder.getCraftingRecipeLogic()).thenReturn(logic);

        PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        Mockito.when(syncManager.getSlotGroups()).thenReturn(Collections.singletonList(group));
        CraftingOutputSlot.CraftingSlotSH sh = new CraftingOutputSlot.CraftingSlotSH(
                new IntSyncValue(() -> 0, v -> {}), holder);
        sh.init("output", syncManager);

        assertFalse(sh.quickTransfer(new ItemStack(Items.IRON_INGOT, 40), true));
        assertTrue(sh.quickTransfer(new ItemStack(Items.IRON_INGOT, 32), true));
        ItemStack toMove = new ItemStack(Items.IRON_INGOT, 40);
        assertFalse(sh.quickTransfer(toMove, false));
        assertEquals(16, partialA.count);
        assertEquals(16, partialB.count);
        assertEquals(8, toMove.getCount());
    }

    @Test
    void transferToShiftSlotsCapsPartialNonModifiableInBothPassesAndSkipsZero() {
        PartialAcceptHandler stackingSlot = new PartialAcceptHandler(16);
        stackingSlot.count = 10;
        PartialAcceptHandler emptySlot = new PartialAcceptHandler(16);
        PartialAcceptHandler blockedSlot = new PartialAcceptHandler(0);
        ItemStackHandler overflow = new ItemStackHandler(1);

        ItemHandlerList combined = new ItemHandlerList(blockedSlot, stackingSlot, emptySlot, overflow);
        List<ShiftTransferSlot> slots = ShiftTransferSlot.fromHandler(combined);

        ItemStack moving = new ItemStack(Items.IRON_INGOT, 30);
        assertTrue(CraftingRecipeLogic.transferToShiftSlots(slots, moving));
        assertTrue(moving.isEmpty());
        assertEquals(0, blockedSlot.count);
        assertEquals(16, stackingSlot.count);
        assertEquals(16, emptySlot.count);
        assertEquals(8, overflow.getStackInSlot(0).getCount());
    }

    @Test
    void shiftTransferFromDualHandlerWrappingMixedListWritesExactDelta() {
        PartialAcceptHandler nonMod = new PartialAcceptHandler(12);
        ItemStackHandler mod = new ItemStackHandler(1);
        ItemHandlerList mixed = new ItemHandlerList(nonMod, mod);
        DualHandler dual = new DualHandler(mixed, new FluidTankList(false), false);

        List<ShiftTransferSlot> slots = ShiftTransferSlot.fromHandler(dual);
        ItemStack moving = new ItemStack(Items.IRON_INGOT, 20);
        assertTrue(CraftingRecipeLogic.transferToShiftSlots(slots, moving));
        assertTrue(moving.isEmpty());
        assertEquals(12, nonMod.count);
        assertEquals(8, mod.getStackInSlot(0).getCount());
    }

    private static final class PartialAcceptHandler implements IItemHandler {

        final int maxTotal;
        int count;

        PartialAcceptHandler(int maxTotal) {
            this.maxTotal = maxTotal;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return count <= 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, count);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || stack.getItem() != Items.IRON_INGOT) return stack;
            int accepted = Math.min(stack.getCount(), Math.max(0, maxTotal - count));
            if (accepted <= 0) return stack;
            if (!simulate) count += accepted;
            int rem = stack.getCount() - accepted;
            return rem <= 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, rem);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    }
}
