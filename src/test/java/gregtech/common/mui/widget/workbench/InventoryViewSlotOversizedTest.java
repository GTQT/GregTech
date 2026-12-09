package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryViewSlotOversizedTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void nearMaxAndFullOversizedChestPickupAndQuickMovePreventOverflow() {
        OversizedChestStub chest = new OversizedChestStub(Items.CLAY_BALL, Integer.MAX_VALUE - 1);
        InventoryViewSlot slot = createViewSlot(chest);
        TestModularContainer container = new TestModularContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        assertEquals(64, slot.getStack().getCount());
        assertTrue(slot.isItemValid(new ItemStack(Items.CLAY_BALL, 2)));
        assertEquals(65, slot.getItemStackLimit(new ItemStack(Items.CLAY_BALL, 64)));
        player.inventory.setItemStack(new ItemStack(Items.CLAY_BALL, 2));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Integer.MAX_VALUE, chest.count);
        assertEquals(1, player.inventory.getItemStack().getCount());
        player.inventory.setItemStack(new ItemStack(Items.CLAY_BALL, 2));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Integer.MAX_VALUE, chest.count);
        assertEquals(2, player.inventory.getItemStack().getCount());
        chest.count = Integer.MAX_VALUE - 1;
        assertEquals(63, runQuickMoveInto(slot, new ItemStack(Items.CLAY_BALL, 64)).getCount());
        assertEquals(Integer.MAX_VALUE, chest.count);
    }

    @Test
    void oversizedNonModifiableSwapConservesEmptySameAndRejectsDifferent() {
        OversizedChestStub chest = new OversizedChestStub(Items.DIAMOND, 1000);
        TestModularContainer container = new TestModularContainer(createViewSlot(chest));
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(936, chest.count);
        assertEquals(64, player.inventory.getStackInSlot(0).getCount());
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 10));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(882, chest.count);
        assertEquals(64, player.inventory.getStackInSlot(0).getCount());
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 10));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(882, chest.count);
        assertEquals(Items.EMERALD, player.inventory.getStackInSlot(0).getItem());
        assertEquals(10, player.inventory.getStackInSlot(0).getCount());
    }

    @Test
    void oversizedThrowCapsDroppedStackToMaxStackSize() {
        OversizedChestStub chest = new OversizedChestStub(Items.DIAMOND, 1000);
        List<ItemStack> dropped = new ArrayList<>();
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer(dropped);
        TestModularContainer chestContainer = new TestModularContainer(createViewSlot(chest));
        chestContainer.slotClick(0, 0, ClickType.THROW, player);
        chestContainer.slotClick(0, 1, ClickType.THROW, player);
        assertEquals(935, chest.count);
        assertEquals(2, dropped.size());
        assertEquals(1, dropped.get(0).getCount());
        assertEquals(64, dropped.get(1).getCount());
        LargeSlotItemStackHandler hugeBus = new LargeSlotItemStackHandler(null, 1, null, false);
        hugeBus.setStackInSlot(0, new ItemStack(Items.DIAMOND, 1000));
        dropped.clear();
        new TestModularContainer(createViewSlot(hugeBus)).slotClick(0, 1, ClickType.THROW, player);
        assertEquals(936, hugeBus.getStackInSlot(0).getCount());
        assertEquals(1, dropped.size());
        assertEquals(64, dropped.get(0).getCount());
    }

    @Test
    void oversizedModifiableLargeSlotConservesPickupAndQuickMove() {
        LargeSlotItemStackHandler hugeBus = new LargeSlotItemStackHandler(null, 1, null, false);
        hugeBus.setStackInSlot(0, new ItemStack(Items.DIAMOND, 1000));
        InventoryViewSlot slot = createViewSlot(hugeBus);
        TestModularContainer container = new TestModularContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        assertEquals(64, slot.getStack().getCount());
        assertFalse(slot.isItemValid(new ItemStack(Items.EMERALD, 1)));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(936, hugeBus.getStackInSlot(0).getCount());
        assertEquals(64, player.inventory.getItemStack().getCount());
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND, 10));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(946, hugeBus.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());
        assertTrue(runQuickMoveInto(slot, new ItemStack(Items.DIAMOND, 20)).isEmpty());
        assertEquals(966, hugeBus.getStackInSlot(0).getCount());
    }

    @Test
    void oversizedModifiableLargeSlotSwapConservesAndRejectsCrossItem() {
        LargeSlotItemStackHandler hugeBus = new LargeSlotItemStackHandler(null, 1, null, false);
        hugeBus.setStackInSlot(0, new ItemStack(Items.DIAMOND, 1000));
        InventoryViewSlot slot = createViewSlot(hugeBus);
        TestModularContainer container = new TestModularContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(936, hugeBus.getStackInSlot(0).getCount());
        assertEquals(64, player.inventory.getStackInSlot(0).getCount());
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 10));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(882, hugeBus.getStackInSlot(0).getCount());
        assertEquals(64, player.inventory.getStackInSlot(0).getCount());
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 5));
        container.slotClick(0, 0, ClickType.SWAP, player);
        assertEquals(882, hugeBus.getStackInSlot(0).getCount());
        assertEquals(Items.EMERALD, player.inventory.getStackInSlot(0).getItem());
        slot.putStack(new ItemStack(Items.EMERALD, 3));
        assertEquals(882, hugeBus.getStackInSlot(0).getCount());
    }

    @Test
    void guardedISlotModifiableHandlerAvoidsSetStackInSlotOnClick() {
        OversizedChestStub chest = new OversizedChestStub(Items.IRON_INGOT, 500);
        IItemHandlerModifiable guarded = ItemHandlerTestSupport.wrapGuardedModifiable(new ItemHandlerList(chest), true);
        InventoryViewSlot slot = createViewSlot(guarded);
        TestModularContainer container = new TestModularContainer(slot);
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        assertFalse(ItemHandlerList.isSlotModifiable(guarded, 0));
        assertTrue(slot.isItemValid(new ItemStack(Items.IRON_INGOT, 4)));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(436, chest.count);
        assertEquals(64, player.inventory.getItemStack().getCount());
        player.inventory.setItemStack(new ItemStack(Items.IRON_INGOT, 20));
        container.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(456, chest.count);
        assertTrue(player.inventory.getItemStack().isEmpty());
    }

    private static InventoryViewSlot createViewSlot(IItemHandler handler) {
        return new InventoryViewSlot(new InventoryViewHandler(() -> new ItemHandlerList(handler), 1, 1), 0);
    }

    private static ItemStack runQuickMoveInto(InventoryViewSlot targetSlot, ItemStack moving) {
        targetSlot.slotGroup(new SlotGroup("connected_inventory", 1, 100, true));
        ModularSlot fromSlot = new ModularSlot(new ItemStackHandler(1), 0).slotGroup(new SlotGroup("player", 1, 10, true));
        return new TestModularContainer(targetSlot).runTransfer(fromSlot, moving.copy());
    }

    private static final class TestModularContainer extends ModularContainer implements ContainerAccessor {
        private final List<ModularSlot> shiftSlots;
        TestModularContainer(ModularSlot slot) {
            this.shiftSlots = Collections.singletonList(slot);
            addSlotToContainer(slot);
        }
        @Override public int getDragEvent() { return 0; }
        @Override protected Slot findPlayerSlot(EntityPlayer player, int index) { return null; }
        @Override public List<ModularSlot> getShiftClickSlots() { return shiftSlots; }
        ItemStack runTransfer(ModularSlot fromSlot, ItemStack stack) { return transferItem(fromSlot, stack); }
    }
}
