package gregtech.common.covers;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverConveyor.ExactItemTransferResult;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverRoboticArmExactEdgeCasesTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    private static CoverRoboticArm createExactArm(int exactSize) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_arm_exact_edge"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverRoboticArm arm = new CoverRoboticArm(def, Mockito.mock(CoverableView.class), EnumFacing.EAST, 1, 64);
        arm.setConveyorMode(ConveyorMode.EXPORT);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setTransferSize(exactSize);
        return arm;
    }

    private static ItemStackHandler foreignRemainderTarget() {
        return new ItemStackHandler(3) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                if (slot == 0) {
                    ItemStack part = ItemHandlerHelper.copyStackWithSize(stack, Math.min(2, stack.getCount()));
                    super.insertItem(0, part, false);
                    return ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - part.getCount());
                }
                return slot == 1 ? new ItemStack(Items.DIAMOND, 2) : super.insertItem(slot, stack, false);
            }
        };
    }

    @Test
    void foreignRemainderReportsOnlyConfirmedDeliveredNotCompletedAndStopsArm() {
        ItemStackHandler directSource = new ItemStackHandler(1);
        directSource.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
        ExactItemTransferResult res = CoverConveyor.moveInventoryItemsExactDetailed(
                directSource, foreignRemainderTarget(), info);

        assertEquals(2, res.delivered);
        assertFalse(res.completed);
        assertTrue(res.aborted);
        assertTrue(directSource.getStackInSlot(0).isEmpty());

        CoverRoboticArm arm = createExactArm(4);
        ItemStackHandler armSource = new ItemStackHandler(2);
        armSource.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        armSource.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        ItemStackHandler armTarget = foreignRemainderTarget();

        assertEquals(2, arm.doTransferItems(armTarget, armSource, 64));
        assertEquals(2, armTarget.getStackInSlot(0).getCount());
        assertTrue(armTarget.getStackInSlot(2).isEmpty());
        assertEquals(4, armSource.getStackInSlot(0).getCount() + armSource.getStackInSlot(1).getCount());
    }

    private static IItemHandler sharedOutputOnly(int[] sharedPool) {
        return new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @NotNull @Override public ItemStack getStackInSlot(int slot) {
                return sharedPool[0] > 0 ? new ItemStack(Items.STICK, sharedPool[0]) : ItemStack.EMPTY;
            }
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                return stack;
            }
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                int take = Math.min(amount, sharedPool[0]);
                if (take <= 0) return ItemStack.EMPTY;
                if (!sim) sharedPool[0] -= take;
                return new ItemStack(Items.STICK, take);
            }
            @Override public int getSlotLimit(int slot) { return 64; }
        };
    }

    @Test
    void shortfallAbortPassTwoRecoversExtractedItemsIntoWritableSlot() {
        CoverRoboticArm arm = createExactArm(10);
        ItemStackHandler writableSlot = new ItemStackHandler(1);
        writableSlot.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        int[] sharedPool = { 4 };
        IItemHandler sharedBacking = sharedOutputOnly(sharedPool);
        ItemHandlerProxy proxyA = new ItemHandlerProxy(new ItemStackHandler(0), sharedBacking);
        ItemHandlerProxy proxyB = new ItemHandlerProxy(new ItemStackHandler(0), sharedBacking);
        ItemHandlerList composite = new ItemHandlerList(writableSlot, proxyA, proxyB);
        ItemStackHandler target = new ItemStackHandler(2);

        assertEquals(0, arm.doTransferItems(target, composite, 64));
        assertEquals(6, writableSlot.getStackInSlot(0).getCount());
        assertEquals(0, sharedPool[0]);
        assertTrue(target.getStackInSlot(0).isEmpty());
    }

    @Test
    void passTwoOverflowRespectsCoverItemFilterAndRoutesToWritableSlot() {
        CoverRoboticArm arm = createExactArm(11);
        ItemStackHandler slot0 = new ItemStackHandler(1);
        slot0.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        ItemStackHandler slot1Backing = new ItemStackHandler(1);
        slot1Backing.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        IItemHandler filteredSlot1 = ItemHandlerTestSupport.wrapWithFilterCover(
                slot1Backing, ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        int[] sharedPool = { 4 };
        IItemHandler sharedBacking = sharedOutputOnly(sharedPool);
        ItemHandlerProxy proxyA = new ItemHandlerProxy(new ItemStackHandler(0), sharedBacking);
        ItemHandlerProxy proxyB = new ItemHandlerProxy(new ItemStackHandler(0), sharedBacking);
        ItemHandlerList composite = new ItemHandlerList(slot0, filteredSlot1, proxyA, proxyB);
        ItemStackHandler target = new ItemStackHandler(2);

        assertEquals(0, arm.doTransferItems(target, composite, 64));
        assertEquals(5, slot0.getStackInSlot(0).getCount());
        assertEquals(2, slot1Backing.getStackInSlot(0).getCount());
        assertEquals(0, sharedPool[0]);
        assertTrue(target.getStackInSlot(0).isEmpty());
    }
}
