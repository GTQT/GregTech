package gregtech.common.pipelike.itempipe.net;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.GTTransferUtils;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverRoboticArm;
import gregtech.common.covers.DistributionMode;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.TransferMode;
import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestHarness;
import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestRoboticArm;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerContractPropagationTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    private static ItemStackHandler foreignDest() {
        return new ItemStackHandler(2) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                if (slot == 0) {
                    ItemStack part = ItemHandlerHelper.copyStackWithSize(stack, Math.min(2, stack.getCount()));
                    super.insertItem(0, part, false);
                    return ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - part.getCount());
                }
                return new ItemStack(Items.DIAMOND, 2);
            }
        };
    }

    private static TestHarness setupForeignPipeHarness(ItemStackHandler dest) {
        TestHarness h = new TestHarness(4, EnumFacing.NORTH);
        h.time[0] = 40L;
        h.arm.buffer(2);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Collections.singletonList(h.route(dest, EnumFacing.NORTH)));
        return h;
    }

    @Test
    void pipePreservesConfirmedInsertedAndDoesNotClearExactArmOnViolation() {
        ItemStackHandler dest = foreignDest();
        TestHarness h = setupForeignPipeHarness(dest);

        GTTransferUtils.ItemInsertResult res = h.handler.insertItemDetailed(new ItemStack(Items.STICK, 4), false);

        assertEquals(2, res.confirmedInserted);
        assertTrue(res.remainder.isEmpty());
        assertTrue(res.contractViolated);
        assertEquals(2, h.pipe.getTransferredItems());
        assertEquals(2, h.arm.getBuffer());
        assertEquals(0L, h.arm.getExactWindowTick());
        assertEquals(2, dest.getStackInSlot(0).getCount());
    }

    @Test
    void outerRoboticArmExportThroughPipeAccountsConfirmedTwoAndStops() {
        ItemStackHandler dest = foreignDest();
        TestHarness h = setupForeignPipeHarness(dest);
        OuterArm outerArm = new OuterArm(EnumFacing.EAST, 4, TransferMode.TRANSFER_EXACT);
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        source.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));

        int delivered = outerArm.transfer(h.handler, source, 64);

        assertEquals(2, delivered);
        assertEquals(2, h.pipe.getTransferredItems());
        assertEquals(2, h.arm.getBuffer());
        assertEquals(0L, h.arm.getExactWindowTick());
        assertEquals(4, source.getStackInSlot(0).getCount() + source.getStackInSlot(1).getCount());
    }

    @Test
    void filteredPipeWrapperPropagatesViolationAndEnforcesBlockingFilter() {
        ItemStackHandler dest = foreignDest();
        TestHarness h = setupForeignPipeHarness(dest);
        IItemHandler allowed = ItemHandlerTestSupport.wrapWithFilterCover(
                h.handler, ItemFilterMode.FILTER_INSERT, Items.STICK);
        OuterArm conveyor = new OuterArm(EnumFacing.EAST, 64, TransferMode.TRANSFER_ANY);
        ItemStackHandler src = new ItemStackHandler(2);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        src.setStackInSlot(1, new ItemStack(Items.STICK, 4));

        assertEquals(2, conveyor.transfer(allowed, src, 8));
        assertEquals(4, src.getStackInSlot(0).getCount() + src.getStackInSlot(1).getCount());
        assertEquals(2, dest.getStackInSlot(0).getCount());
        assertEquals(2, h.pipe.getTransferredItems());

        ItemStackHandler blockedDest = foreignDest();
        TestHarness h2 = setupForeignPipeHarness(blockedDest);
        IItemHandler blocked = ItemHandlerTestSupport.wrapWithFilterCover(
                h2.handler, ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        src.setStackInSlot(1, new ItemStack(Items.STICK, 4));

        assertEquals(0, conveyor.transfer(blocked, src, 8));
        assertEquals(8, src.getStackInSlot(0).getCount() + src.getStackInSlot(1).getCount());
        assertTrue(blockedDest.getStackInSlot(0).isEmpty());
    }

    @Test
    void globalRoundRobinAbortsWhenCapacityProbeHitsForeignRemainder() {
        TestHarness h = new TestHarness(4, EnumFacing.NORTH);
        TestRoboticArm srcConv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        srcConv.setDistributionMode(DistributionMode.ROUND_ROBIN_GLOBAL);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(srcConv);
        ItemStackHandler badSimTarget = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return new ItemStack(Items.DIAMOND, 2);
            }
        };
        ItemStackHandler validB = new ItemStackHandler(2);
        ItemRoutePath routeA = h.route(badSimTarget, EnumFacing.WEST);
        ItemRoutePath routeB = h.route(validB, EnumFacing.SOUTH);
        h.pipe.getTransferred().put(routeB.toFacingPos(), 5);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Arrays.asList(routeA, routeB));

        GTTransferUtils.ItemInsertResult res = h.handler.insertItemDetailed(new ItemStack(Items.STICK, 4), false);

        assertEquals(4, res.remainder.getCount());
        assertEquals(0, res.confirmedInserted);
        assertTrue(res.contractViolated);
        assertTrue(validB.getStackInSlot(0).isEmpty());
        assertEquals(0, h.pipe.getTransferredItems());
        assertEquals(5, h.pipe.getTransferred().getInt(routeB.toFacingPos()));
    }

    private static final class OuterArm extends CoverRoboticArm {

        OuterArm(EnumFacing side, int exactRate, TransferMode mode) {
            super(new CoverDefinition(new ResourceLocation("gregtech", "test_outer_arm"), (d, v, s) -> null,
                    ItemStack.EMPTY), Mockito.mock(CoverableView.class), side, 1, 64);
            this.conveyorMode = CoverConveyor.ConveyorMode.EXPORT;
            this.transferMode = mode;
            this.itemFilterContainer.setMaxTransferSize(mode.maxStackSize);
            this.itemFilterContainer.setTransferSize(exactRate);
        }

        int transfer(IItemHandler itemHandler, IItemHandler myItemHandler, int max) {
            return doTransferItems(itemHandler, myItemHandler, max);
        }
    }
}
