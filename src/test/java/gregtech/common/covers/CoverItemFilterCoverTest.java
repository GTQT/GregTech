package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.filter.BaseFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverItemFilterCoverTest {

    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void init() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    private static CoverItemFilter createCover(CoverableView view, EnumFacing side) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_item_filter_cov"),
                (d, v, s) -> null, new ItemStack(Items.PAPER));
        return new CoverItemFilter(def, view, side, "cover.item_filter.title", null);
    }

    @Test
    void getPickItemReturnsDefensiveCopyAndCanAttachUsesParameterSide() {
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST))
                .thenReturn(new ItemStackHandler(1));
        CoverItemFilter cover = createCover(view, EnumFacing.NORTH);
        ItemStack attached = new ItemStack(Items.PAPER, 3);
        cover.onAttachment(view, EnumFacing.NORTH, null, attached);

        ItemStack picked = cover.getPickItem();
        assertNotSame(cover.getFilterContainer().getFilterStack(), picked);
        picked.setCount(64);
        assertEquals(1, cover.getFilterContainer().getFilterStack().getCount());
        assertFalse(cover.canAttach(view, EnumFacing.NORTH));
        assertTrue(cover.canAttach(view, EnumFacing.WEST));
        assertTrue(cover.canPipePassThrough());
        assertSame(BaseFilter.ERROR_FILTER, cover.getFilter());
    }

    @Test
    void initialSyncRoundTripsModeAndHandlesIoException() {
        CoverableView view = mock(CoverableView.class);
        when(view.getPos()).thenReturn(new BlockPos(1, 2, 3));
        CoverItemFilter src = createCover(view, EnumFacing.NORTH);
        src.setFilterMode(ItemFilterMode.FILTER_BOTH);
        src.allowFlow = true;
        CoverItemFilter dst = createCover(view, EnumFacing.NORTH);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        PacketBuffer corrupt = new PacketBuffer(Unpooled.buffer()) {
            @Override public ItemStack readItemStack() throws IOException { throw new IOException("corrupt"); }
        };
        try {
            src.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(ItemFilterMode.FILTER_BOTH, dst.getFilterMode());
            assertTrue(dst.allowFlow);
            corrupt.writeByte(ItemFilterMode.FILTER_EXTRACT.ordinal());
            corrupt.writeBoolean(false);
            corrupt.writeBoolean(true);
            dst.readInitialSyncData(corrupt);
            assertEquals(ItemFilterMode.FILTER_EXTRACT, dst.getFilterMode());
            assertFalse(dst.allowFlow);
        } finally {
            buf.release();
            corrupt.release();
        }
    }

    @Test
    void nbtRoundTripPreservesModeAllowFlowAndFilterTest() {
        CoverableView view = mock(CoverableView.class);
        CoverItemFilter src = createCover(view, EnumFacing.NORTH);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        src.getFilterContainer().setFilter(filter);
        src.setFilterMode(ItemFilterMode.FILTER_EXTRACT);
        src.allowFlow = true;

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverItemFilter dst = createCover(view, EnumFacing.NORTH);
        dst.readFromNBT(tag);
        assertEquals(ItemFilterMode.FILTER_EXTRACT, dst.getFilterMode());
        assertTrue(dst.allowFlow);
        assertTrue(dst.testItemStack(new ItemStack(Items.STICK)));
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void filteredWrapperRoutesInsertExtractAndValidByModeAndAllowFlow() {
        CoverItemFilter cover = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        ItemStackHandler backing = new ItemStackHandler(2);
        backing.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        backing.setStackInSlot(1, new ItemStack(Items.COAL, 4));
        IItemHandler wrap = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);

        assertFalse(wrap.isItemValid(0, new ItemStack(Items.STICK)));
        assertEquals(1, wrap.insertItem(0, new ItemStack(Items.STICK), false).getCount());
        assertTrue(wrap.extractItem(1, 4, false).isEmpty());
        assertEquals(2, wrap.extractItem(0, 2, false).getCount());

        cover.allowFlow = true;
        assertTrue(wrap.isItemValid(0, new ItemStack(Items.COAL)));
        assertEquals(1, wrap.insertItem(0, new ItemStack(Items.COAL, 1), true).getCount());
        backing.setStackInSlot(0, ItemStack.EMPTY);
        assertTrue(wrap.insertItem(0, new ItemStack(Items.COAL, 1), true).isEmpty());
        cover.setFilterMode(ItemFilterMode.FILTER_INSERT);
        assertEquals(4, wrap.extractItem(1, 4, false).getCount());
        cover.allowFlow = false;
        assertTrue(wrap.extractItem(0, 1, false).isEmpty());
    }

    @Test
    void getCapabilityHandlesNullCachesAndRebinds() {
        CoverItemFilter cover = createCover(mock(CoverableView.class), EnumFacing.NORTH);
        ItemStackHandler a = new ItemStackHandler(1);
        ItemStackHandler b = new ItemStackHandler(1);

        assertNull(cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        IItemHandler w1 = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, a);
        IItemHandler w2 = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, a);
        IItemHandler w3 = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, b);
        assertSame(w1, w2);
        assertNotSame(w1, w3);
        assertEquals("fallback", cover.getCapability(null, "fallback"));
    }
}
