package gregtech.common.pipelike.itempipe.net;

import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestHarness;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerQuotaAndLoadTest {

    @BeforeAll
    static void bootstrap() {
        ItemNetHandlerRoboticArmTest.bootstrap();
    }

    @Test
    void exactBufferingSimulateMatchesRealQuotaOnSecondaryRoute() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler secondary = new ItemStackHandler(2);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Arrays.asList(h.route(h.dest, EnumFacing.NORTH), h.route(secondary, EnumFacing.SOUTH)));
        ItemStack stack = new ItemStack(ItemNetHandlerRoboticArmTest.testItem, 64);

        assertEquals(64, h.handler.insertItem(0, stack.copy(), true).getCount());
        assertEquals(0, h.arm.getBuffer());
        assertEquals(0, h.pipe.getTransferredItems());

        assertEquals(64, h.handler.insertItem(0, stack.copy(), false).getCount());
        assertEquals(16, h.arm.getBuffer());
        assertEquals(16, h.pipe.getTransferredItems());
        assertTrue(secondary.getStackInSlot(0).isEmpty());
    }

    @Test
    void busyWindowsSpentOnOtherOutputAreNotCreditedToExactElapsedBuffer() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler otherOutput = new ItemStackHandler(2);
        ItemRoutePath otherRoute = h.route(otherOutput, EnumFacing.SOUTH);
        ItemStack stack = new ItemStack(ItemNetHandlerRoboticArmTest.testItem, 64);

        for (long tick : new long[] { 0L, 20L, 40L }) {
            h.time[0] = tick;
            assertEquals(48, h.handler.insert(otherRoute, stack.copy(), false).getCount());
        }
        h.time[0] = 60L;
        assertEquals(64, h.handler.insertItem(0, stack.copy(), true).getCount());
        assertEquals(64, h.handler.insertItem(0, stack.copy(), false).getCount());
        assertEquals(16, h.arm.getBuffer());
        assertTrue(h.dest.getStackInSlot(0).isEmpty());
    }

    @Test
    void unloadedOrInvalidEndpointReturnsRemainderUntouched() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemRoutePath route = h.route(h.dest, EnumFacing.SOUTH);
        ItemStack stack = new ItemStack(ItemNetHandlerRoboticArmTest.testItem, 16);

        Mockito.when(h.pipe.isNeighborLoaded(EnumFacing.SOUTH)).thenReturn(false);
        assertEquals(16, h.handler.insert(route, stack.copy(), false).getCount());
        assertEquals(0, h.pipe.getTransferredItems());
        assertTrue(h.dest.getStackInSlot(0).isEmpty());

        Mockito.when(h.pipe.isNeighborLoaded(EnumFacing.SOUTH)).thenReturn(true);
        Mockito.when(h.pipe.isValidTile()).thenReturn(false);
        assertEquals(16, h.handler.insert(route, stack.copy(), false).getCount());
        assertTrue(h.dest.getStackInSlot(0).isEmpty());
    }
}
