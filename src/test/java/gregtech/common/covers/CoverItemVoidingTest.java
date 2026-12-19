package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverItemVoidingTest {

    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IControllable> prevControlCap;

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

    private static CoverItemVoiding createVoiding(CoverableView view) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_item_void"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverItemVoiding(def, view, EnumFacing.NORTH);
    }

    private static CoverItemVoidingAdvanced createAdvanced(CoverableView view) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_item_void_adv"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverItemVoidingAdvanced(def, view, EnumFacing.NORTH);
    }

    @Test
    void basicVoidingUpdatesOnTickTwentyAndRespectsFilter() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        inv.setStackInSlot(1, new ItemStack(Items.COAL, 5));
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(inv);
        CoverItemVoiding cover = createVoiding(view);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        cover.getItemFilterContainer().setFilter(filter);
        cover.update();
        assertEquals(8, inv.getStackInSlot(0).getCount());
        cover.setWorkingEnabled(true);
        cover.update();
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(5, inv.getStackInSlot(1).getCount());
        assertFalse(cover.createThroughputRow());
        assertFalse(cover.createConveyorModeRow());
        assertFalse(cover.createDistributionModeRow());
    }

    @Test
    void nullItemHandlerAndCapabilitiesRespectFilter() {
        CoverItemVoiding cover = createVoiding(mock(CoverableView.class));
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        cover.getItemFilterContainer().setFilter(filter);
        IItemHandler nullCap = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertEquals(9, nullCap.getSlots());
        assertTrue(nullCap.getStackInSlot(0).isEmpty());
        assertTrue(nullCap.insertItem(0, new ItemStack(Items.STICK), false).isEmpty());
        assertEquals(1, nullCap.insertItem(0, new ItemStack(Items.COAL), false).getCount());
        assertTrue(nullCap.extractItem(0, 1, false).isEmpty());
        assertEquals(64, nullCap.getSlotLimit(0));
        assertSame(cover, cover.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fb", cover.getCapability(null, "fb"));
    }

    @Test
    void voidOverflowUnfilteredKeepsGlobalLimitAcrossMultipleSlots() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 6));
        inv.setStackInSlot(1, new ItemStack(Items.STICK, 4));
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(inv);
        CoverItemVoidingAdvanced cover = createAdvanced(view);
        cover.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        cover.getItemFilterContainer().setTransferSize(4);

        cover.doTransferItems();
        assertEquals(4, inv.getStackInSlot(0).getCount() + inv.getStackInSlot(1).getCount());
    }

    @Test
    void voidOverflowWhitelistSubtractsKeepLimitInsteadOfVoidingFilterCount() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        inv.setStackInSlot(1, new ItemStack(Items.COAL, 10));
        CoverableView view = mock(CoverableView.class);
        CoverItemVoidingAdvanced cover = createAdvanced(view);
        cover.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        cover.getItemFilterContainer().setFilter(filter);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK, 4));

        cover.voidOverflow(inv);
        assertEquals(4, inv.getStackInSlot(0).getCount());
        assertEquals(10, inv.getStackInSlot(1).getCount());

        cover.voidOverflow(inv);
        assertEquals(4, inv.getStackInSlot(0).getCount());
    }

    @Test
    void voidOverflowBlacklistUsesGlobalTransferSizeAndSkipsBlacklistedItems() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        inv.setStackInSlot(1, new ItemStack(Items.DIAMOND, 10));
        CoverItemVoidingAdvanced cover = createAdvanced(mock(CoverableView.class));
        cover.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        cover.getItemFilterContainer().setFilter(filter);
        filter.setBlacklistFilter(true);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK, 1));
        cover.getItemFilterContainer().setTransferSize(3);

        cover.voidOverflow(inv);
        assertEquals(10, inv.getStackInSlot(0).getCount());
        assertEquals(3, inv.getStackInSlot(1).getCount());
    }

    @Test
    void advancedVoidingSyncsVoidModeAndUpdatesMaxTransferSize() {
        CoverableView view = mock(CoverableView.class);
        CoverItemVoidingAdvanced src = createAdvanced(view);
        src.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        assertEquals(VoidingMode.VOID_OVERFLOW.maxStackSize, src.getMaxStackSize());

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverItemVoidingAdvanced nbtDst = createAdvanced(view);
        nbtDst.readFromNBT(tag);
        assertEquals(VoidingMode.VOID_OVERFLOW, nbtDst.getVoidingMode());

        CoverItemVoidingAdvanced syncDst = createAdvanced(view);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            syncDst.readInitialSyncData(buf);
            assertEquals(VoidingMode.VOID_OVERFLOW, syncDst.getVoidingMode());
            assertEquals(VoidingMode.VOID_OVERFLOW.maxStackSize,
                    syncDst.getItemFilterContainer().getMaxTransferSize());
        } finally {
            buf.release();
        }
        verify(view, atLeastOnce()).markDirty();
    }
}
