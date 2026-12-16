package gregtech.api.capability.impl;

import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.VanillaHopperItemHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class ItemHandlerListHopperDirtyMarkTest {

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

    private static final class CountingHopper extends TileEntityHopper {

        int dirty;

        CountingHopper() {
            super.setInventorySlotContents(0, new ItemStack(Items.APPLE, 64));
        }

        @Override
        public void markDirty() {
            dirty++;
        }
    }
}
