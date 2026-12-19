package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverConveyor.GroupItemInfo;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverConveyorWrapperAndCountTest {

    private static Capability<IItemHandler> prevItemCap;
    private static Capability<gregtech.api.capability.IControllable> prevControlCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void initCaps() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevControlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        if (GregtechTileCapabilities.CAPABILITY_CONTROLLABLE == null) {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void restoreCaps() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevControlCap;
    }

    private static CoverConveyor createConveyor(ConveyorMode mode, ManualImportExportMode manual) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_conveyor_wrap"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverConveyor conveyor = new CoverConveyor(def, mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        conveyor.setConveyorMode(mode);
        conveyor.setManualImportExportMode(manual);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        conveyor.getItemFilterContainer().setFilter(filter);
        return conveyor;
    }

    @Test
    void moveInventoryItemsReturnsZeroWhenMaxTransferAmountNonPositive() {
        CoverConveyor conveyor = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.UNFILTERED);
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemStackHandler dst = new ItemStackHandler(1);

        assertEquals(0, conveyor.moveInventoryItems(src, dst, 0));
        assertEquals(0, conveyor.moveInventoryItems(src, dst, -4));
        assertEquals(0, conveyor.moveInventoryItems(src, dst, Collections.emptyMap(), 0));
        assertEquals(0, conveyor.moveInventoryItems(src, dst, Collections.emptyMap(), -2));
        assertEquals(8, src.getStackInSlot(0).getCount());
    }

    @Test
    void countMethodsSaturateAtIntegerMaxValueAcrossLargeSlots() {
        CoverConveyor conveyor = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.UNFILTERED);
        ItemStackHandler large = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
        };
        large.setStackInSlot(0, new ItemStack(Items.STICK, Integer.MAX_VALUE - 5));
        large.setStackInSlot(1, new ItemStack(Items.STICK, 100));

        Map<ItemStack, TypeItemInfo> byType = conveyor.doCountSourceInventoryItemsByType(new ItemStackHandler(0), large);
        Map<Integer, GroupItemInfo> bySlot = conveyor.doCountDestinationInventoryItemsByMatchIndex(large,
                new ItemStackHandler(0));

        assertEquals(Integer.MAX_VALUE, byType.values().iterator().next().totalCount);
        assertEquals(Integer.MAX_VALUE, bySlot.get(0).totalCount);
    }

    @Test
    void getCapabilityCachesRebindsAndExposesControllable() {
        CoverConveyor conveyor = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.UNFILTERED);
        ItemStackHandler backingA = new ItemStackHandler(1);
        ItemStackHandler backingB = new ItemStackHandler(1);

        assertNull(conveyor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        IItemHandler wrapA1 = conveyor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backingA);
        IItemHandler wrapA2 = conveyor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backingA);
        IItemHandler wrapB = conveyor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backingB);
        assertSame(wrapA1, wrapA2);
        assertNotSame(wrapA1, wrapB);
        assertSame(conveyor, conveyor.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fallback", conveyor.getCapability(null, "fallback"));

        ItemHandlerDelegate.RebindableFilter rebindable = (ItemHandlerDelegate.RebindableFilter) wrapA1;
        IItemHandler rebound = rebindable.rebind(backingB);
        assertNotNull(rebound);
        assertNotSame(wrapA1, rebound);
    }

    @Test
    void wrapperInsertAndValidFollowManualModeAndFilter() {
        ItemStack stick = new ItemStack(Items.STICK, 4);
        ItemStack coal = new ItemStack(Items.COAL, 4);
        ItemStackHandler backing = new ItemStackHandler(1);

        IItemHandler blocked = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.DISABLED)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
        assertFalse(blocked.isItemValid(0, stick));
        assertSame(stick, blocked.insertItem(0, stick, false));

        IItemHandler filtered = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.FILTERED)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
        assertTrue(filtered.isItemValid(0, stick));
        assertFalse(filtered.isItemValid(0, coal));
        assertSame(coal, filtered.insertItem(0, coal, false));
        assertTrue(filtered.insertItem(0, stick, false).isEmpty());
        assertEquals(4, backing.getStackInSlot(0).getCount());
    }

    @Test
    void wrapperExtractHonorsDisabledFilteredAndSimulateFlag() {
        ItemStackHandler backing = new ItemStackHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        backing.setStackInSlot(1, new ItemStack(Items.COAL, 4));

        IItemHandler blocked = createConveyor(ConveyorMode.IMPORT, ManualImportExportMode.DISABLED)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
        assertTrue(blocked.extractItem(0, 4, false).isEmpty());

        IItemHandler filtered = createConveyor(ConveyorMode.IMPORT, ManualImportExportMode.FILTERED)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
        assertTrue(filtered.extractItem(1, 4, false).isEmpty());
        assertEquals(2, filtered.extractItem(0, 2, true).getCount());
        assertEquals(4, backing.getStackInSlot(0).getCount());
        assertEquals(2, filtered.extractItem(0, 2, false).getCount());
        assertEquals(2, backing.getStackInSlot(0).getCount());

        IItemHandler free = createConveyor(ConveyorMode.EXPORT, ManualImportExportMode.UNFILTERED)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
        assertEquals(4, free.extractItem(1, 4, false).getCount());
    }

    @Test
    void updateTransfersAndResetsQuotaAtNormalizedUpdateTime() {
        long[] timer = { 5L };
        ItemStackHandler myInv = new ItemStackHandler(1);
        myInv.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        ItemStackHandler neighborInv = new ItemStackHandler(1);
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenAnswer(inv -> timer[0]);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST)).thenReturn(myInv);
        TileEntity neighbor = new TileEntity() {
            @SuppressWarnings("unchecked")
            @Override public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
                return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) neighborInv : null;
            }
        };
        new QueuedUnloadTestWorld(false).putTile(new BlockPos(1, 0, 0), neighbor);
        when(view.getNeighbor(EnumFacing.EAST)).thenReturn(neighbor);
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_conv_upd"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverConveyor conveyor = new CoverConveyor(def, view, EnumFacing.EAST, 1, 4);
        conveyor.setUpdateTime(10);
        conveyor.update();
        assertEquals(4, neighborInv.getStackInSlot(0).getCount());
        assertEquals(0, conveyor.itemsLeftToTransferLastSecond);
        timer[0] = 10L;
        conveyor.update();
        assertEquals(4, conveyor.itemsLeftToTransferLastSecond);
    }
}
