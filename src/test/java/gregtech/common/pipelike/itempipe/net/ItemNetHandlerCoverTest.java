package gregtech.common.pipelike.itempipe.net;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.cover.Cover;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.util.FacingPos;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverShutter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerCoverTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void setUpCap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDownCap() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void checkImportCoverEnforcesAllFilterModesAndSideOrientation() {
        ItemStack stick = new ItemStack(Items.STICK, 1);
        ItemStack diamond = new ItemStack(Items.DIAMOND, 1);
        CoverItemFilter both = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_BOTH, Items.STICK);
        CoverItemFilter insertOnly = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_INSERT, Items.STICK);
        CoverItemFilter extractOnly = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        CoverShutter nonFilter = Mockito.mock(CoverShutter.class);

        assertTrue(ItemNetHandler.checkImportCover(null, true, diamond));
        assertTrue(ItemNetHandler.checkImportCover(nonFilter, false, diamond));
        assertTrue(ItemNetHandler.checkImportCover(both, true, stick));
        assertFalse(ItemNetHandler.checkImportCover(both, false, diamond));
        assertTrue(ItemNetHandler.checkImportCover(insertOnly, true, stick));
        assertFalse(ItemNetHandler.checkImportCover(insertOnly, true, diamond));
        assertTrue(ItemNetHandler.checkImportCover(insertOnly, false, diamond));
        assertTrue(ItemNetHandler.checkImportCover(extractOnly, false, stick));
        assertFalse(ItemNetHandler.checkImportCover(extractOnly, false, diamond));
        assertTrue(ItemNetHandler.checkImportCover(extractOnly, true, diamond));
    }

    @Test
    void pipeCoverCanBlockFilterOrCapExtractedAllowance() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler dest = new ItemStackHandler(1);
        ItemRoutePath valid = h.route(dest, EnumFacing.SOUTH);
        CoverItemFilter diamondFilter = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND);
        Cover blocking = Mockito.mock(Cover.class);
        Mockito.when(blocking.getCapability(Mockito.eq(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY), Mockito.any()))
                .thenReturn(null);
        Cover capping = Mockito.mock(Cover.class);
        Mockito.when(capping.getCapability(Mockito.eq(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY), Mockito.any()))
                .thenAnswer(inv -> new ItemHandlerDelegate(inv.getArgument(1)) {
                    @Override public ItemStack extractItem(int s, int amt, boolean sim) {
                        return super.extractItem(s, Math.min(3, amt), sim);
                    }
                });

        Mockito.when(h.covers.getCoverAtSide(EnumFacing.SOUTH)).thenReturn(blocking);
        assertEquals(8, h.handler.insert(valid, new ItemStack(Items.STICK, 8), false, true).getCount());
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.SOUTH)).thenReturn(diamondFilter);
        assertEquals(8, h.handler.insert(valid, new ItemStack(Items.STICK, 8), false).getCount());
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.SOUTH)).thenReturn(capping);
        assertEquals(5, h.handler.insert(valid, new ItemStack(Items.STICK, 8), false).getCount());
        assertEquals(3, dest.getStackInSlot(0).getCount());
    }

    @Test
    void insertFirstSkipsFilteredAndNullHandlersAndChecksNeighborLoad() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler dest = new ItemStackHandler(1);
        ItemRoutePath filtered = new ItemRoutePath(h.pipe, EnumFacing.WEST, 1,
                new ItemPipeProperties(1, 1f), Collections.singletonList(s -> s.getItem() == Items.DIAMOND)) {
            @Override public IItemHandler getHandler() { return dest; }
            @Override public FacingPos toFacingPos() { return new FacingPos(BlockPos.ORIGIN, EnumFacing.WEST); }
        };
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Arrays.asList(filtered, h.route(null, EnumFacing.DOWN), h.route(dest, EnumFacing.SOUTH)));

        assertEquals(4, h.handler.insertFirst(new ItemStack(Items.STICK, 20), false).getCount());
        assertEquals(16, dest.getStackInSlot(0).getCount());
        Mockito.when(h.pipe.isNeighborLoaded(EnumFacing.UP)).thenReturn(false);
        assertNull(h.handler.getCoverOnNeighbour(h.pipe, EnumFacing.UP));
        Mockito.when(h.pipe.isNeighborLoaded(EnumFacing.UP)).thenReturn(true);
        Mockito.when(h.pipe.getNeighbor(EnumFacing.UP)).thenReturn(null);
        assertNull(h.handler.getCoverOnNeighbour(h.pipe, EnumFacing.UP));
    }
}
