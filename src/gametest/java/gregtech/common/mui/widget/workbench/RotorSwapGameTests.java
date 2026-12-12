package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.MetaItems;
import gregtech.common.items.behaviors.AbstractMaterialPartBehavior;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.gametest.GTGameTest;
import gregtech.gametest.GTGameTestHelper;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

public final class RotorSwapGameTests {

    @GTGameTest(batch = "world")
    public static void workbenchSwapsRegisteredRotorsWithoutClearingTheSlot(GTGameTestHelper test) {
        var holder = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "rotor_swap"), 0) {
            int dirty;
            @Override public void markDirty() { dirty++; }
        };
        IItemHandlerModifiable inventory = holder.getImportItems();
        ItemStack steel = rotor(Materials.Steel);
        ItemStack titanium = rotor(Materials.Titanium);
        test.assertTrue(inventory.insertItem(0, steel.copy(), false).isEmpty(), "Steel rotor rejected");
        int before = holder.dirty;
        InventoryViewSlot slot = new InventoryViewSlot(new InventoryViewHandler(() -> inventory, 1, 1), 0);
        WorkbenchContainer bench = new WorkbenchContainer() {
            { addSlotToContainer(slot); }

            @Override
            protected Slot findPlayerSlot(EntityPlayer player, int index) {
                return player.inventoryContainer.getSlotFromInventory(player.inventory, index);
            }
        };
        EntityPlayer player = new FakePlayer(test.world(), new GameProfile(
                UUID.fromString("df684010-b701-41b2-87d5-3781b3d2371a"), "RotorSwap"));
        test.assertEquals(1, ItemHandlerList.checkEmptiedSlotValidity(inventory, 0, titanium), "Valid rotor refused");
        test.assertTrue(slot.isItemValid(titanium), "Workbench rejected a valid rotor");
        test.assertEquals(1, slot.getItemStackLimit(titanium), "Incorrect rotor slot limit");
        test.assertTrue(!slot.isItemValid(new ItemStack(Items.STICK)), "Invalid rotor accepted");
        player.inventory.setItemStack(titanium.copy());
        bench.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        bench.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        bench.slotClick(-999, 0, ClickType.PICKUP, player);
        test.assertEquals(before, holder.dirty, "Hover or cancelled drag wrote to the rotor holder");

        bench.slotClick(0, 0, ClickType.PICKUP, player);
        test.assertTrue(ItemStack.areItemStacksEqual(titanium, inventory.getStackInSlot(0)), "Wrong rotor after pickup");
        test.assertTrue(ItemStack.areItemStacksEqual(steel, player.inventory.getItemStack()), "Wrong cursor rotor");
        player.inventory.setInventorySlotContents(0, player.inventory.getItemStack());
        player.inventory.setItemStack(ItemStack.EMPTY);
        bench.slotClick(0, 0, ClickType.SWAP, player);
        test.assertTrue(ItemStack.areItemStacksEqual(steel, inventory.getStackInSlot(0)), "Wrong rotor after hotbar swap");
        test.assertTrue(ItemStack.areItemStacksEqual(titanium, player.inventory.getStackInSlot(0)), "Wrong hotbar rotor");
        test.assertEquals(before + 2, holder.dirty, "Swaps must only write the two replacements");
        test.succeedWhen(() -> true);
    }

    private static ItemStack rotor(Material material) {
        ItemStack stack = MetaItems.TURBINE_ROTOR.getStackForm();
        AbstractMaterialPartBehavior.setPartMaterial(stack, material);
        return stack;
    }
}
