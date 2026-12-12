package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.VanillaHopperItemHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchHopperAndRotorSwapTest {

    @Test
    void occupiedHopperHoverAndCancelledDragDoNotWrite() {
        CountingHopper hopper = new CountingHopper();
        VanillaHopperItemHandler handler = new VanillaHopperItemHandler(hopper);
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        InventoryViewSlot slot = WorkbenchTestHarness.viewSlot(handler);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player, slot);
        ItemStack replacement = new ItemStack(Items.STICK, 4);

        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(handler, 0));
        assertEquals(1, ItemHandlerList.checkEmptiedSlotValidity(handler, 0, replacement));
        assertTrue(slot.isItemValid(replacement));
        assertEquals(64, slot.getItemStackLimit(replacement));
        player.inventory.setItemStack(replacement);
        container.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        container.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        container.slotClick(-999, 0, ClickType.PICKUP, player);
        assertEquals(0, hopper.writes);
        assertEquals(0, hopper.dirty);
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.APPLE, 64), handler.getStackInSlot(0)));
    }

    @ParameterizedTest
    @EnumSource(value = ClickType.class, names = { "PICKUP", "SWAP" })
    void fullHopperSwapOnlyWritesTheReplacement(ClickType click) {
        CountingHopper hopper = new CountingHopper();
        VanillaHopperItemHandler handler = new VanillaHopperItemHandler(hopper);
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player,
                WorkbenchTestHarness.viewSlot(handler));
        ItemStack replacement = new ItemStack(Items.STICK, 64);
        if (click == ClickType.PICKUP) player.inventory.setItemStack(replacement);
        else player.inventory.setInventorySlotContents(0, replacement);

        container.slotClick(0, 0, click, player);

        assertEquals(1, hopper.writes);
        assertEquals(1, hopper.dirty);
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 64), handler.getStackInSlot(0)));
        ItemStack returned = click == ClickType.PICKUP ? player.inventory.getItemStack() :
                player.inventory.getStackInSlot(0);
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.APPLE, 64), returned));
    }

    @Test
    void identicalHopperHotbarSwapDoesNotMarkDirty() {
        CountingHopper hopper = new CountingHopper();
        VanillaHopperItemHandler handler = new VanillaHopperItemHandler(hopper);
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer container = WorkbenchTestHarness.createContainer(player,
                WorkbenchTestHarness.viewSlot(handler));
        player.inventory.setInventorySlotContents(0, handler.getStackInSlot(0).copy());

        container.slotClick(0, 0, ClickType.SWAP, player);

        assertEquals(0, hopper.dirty);
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.APPLE, 64), handler.getStackInSlot(0)));
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.APPLE, 64), player.inventory.getStackInSlot(0)));
    }

    @Test
    void hopperOnlyMarksDirtyForAnEffectiveChangeAfterClamping() {
        CountingHopper hopper = new CountingHopper();
        ItemHandlerList connected = new ItemHandlerList(new VanillaHopperItemHandler(hopper));
        connected.setStackInSlot(0, new ItemStack(Items.APPLE, 65));
        assertEquals(64, hopper.getStackInSlot(0).getCount());
        assertEquals(0, hopper.dirty);

        ItemStack renamed = new ItemStack(Items.APPLE, 64).setStackDisplayName("Renamed");
        connected.setStackInSlot(0, renamed);
        assertEquals(1, hopper.dirty);
        assertTrue(ItemStack.areItemStacksEqual(renamed, hopper.getStackInSlot(0)));
    }

    @Test
    void writingBackAnOversizedStoredStackMarksOnlyTheClampDirty() {
        CountingHopper hopper = new CountingHopper();
        NBTTagCompound saved = new NBTTagCompound();
        ItemStackHelper.saveAllItems(saved, NonNullList.withSize(1, new ItemStack(Items.APPLE, 65)));
        hopper.readFromNBT(saved);
        ItemHandlerList connected = new ItemHandlerList(new VanillaHopperItemHandler(hopper));
        ItemStack stored = connected.getStackInSlot(0);
        assertEquals(65, stored.getCount());
        assertEquals(0, hopper.dirty);
        connected.setStackInSlot(0, stored);
        assertEquals(64, connected.getStackInSlot(0).getCount());
        assertEquals(1, hopper.dirty);
        connected.setStackInSlot(0, connected.getStackInSlot(0));
        assertEquals(1, hopper.dirty);
    }

    @Test
    void customHopperInsertRuleCannotBeBypassedByReadOnlyQueries() {
        CountingHopper hopper = new CountingHopper();
        VanillaHopperItemHandler custom = new VanillaHopperItemHandler(hopper) {
            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return stack;
            }
        };
        InventoryViewSlot slot = WorkbenchTestHarness.viewSlot(custom);
        ItemStack stick = new ItemStack(Items.STICK);
        assertFalse(ItemHandlerList.hasReadOnlyItemValidity(custom, 0));
        assertEquals(-1, ItemHandlerList.checkEmptiedSlotValidity(custom, 0, stick));
        assertFalse(slot.isItemValid(stick));
        assertEquals(0, slot.getItemStackLimit(stick));
        assertEquals(0, hopper.writes);
        assertEquals(0, hopper.dirty);
    }

    @Test
    void rotorHolderRejectsOrdinaryItemsWithoutNotifying() {
        var holder = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "rotor_test"), 0) {
            int dirty;
            @Override public void markDirty() { dirty++; }
        };
        IItemHandlerModifiable inventory = holder.getImportItems();
        ItemStack stick = new ItemStack(Items.STICK);
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(inventory, 0));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(inventory, 0, stick));
        assertFalse(WorkbenchTestHarness.viewSlot(inventory).isItemValid(stick));
        assertEquals(0, holder.dirty);
    }

    private static final class CountingHopper extends TileEntityHopper {
        int writes;
        int dirty;

        CountingHopper() {
            super.setInventorySlotContents(0, new ItemStack(Items.APPLE, 64));
        }

        @Override
        public void setInventorySlotContents(int index, @NotNull ItemStack stack) {
            writes++;
            super.setInventorySlotContents(index, stack);
        }

        @Override public void markDirty() { dirty++; }
    }
}
