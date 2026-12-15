package gregtech.common.covers;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;
import gregtech.testutil.ItemTransferTestDoubles.SharedBackingSource;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverRoboticArmExactSettlementTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static CoverRoboticArm createExactArm(int exactSize) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_arm_exact"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverRoboticArm arm = new CoverRoboticArm(def, Mockito.mock(CoverableView.class), EnumFacing.EAST, 1, 64);
        arm.setConveyorMode(ConveyorMode.EXPORT);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setTransferSize(exactSize);
        return arm;
    }

    @Test
    void sharedBackingSlotsShortfallNeverDuplicatesOrTouchesTarget() {
        CoverRoboticArm arm = createExactArm(12);
        SharedBackingSource sharedSource = ItemTransferTestDoubles.sharedBackingSource(Items.STICK, 6);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(2, 64, null);

        int transferred = arm.doTransferItems(target, sharedSource, 64);

        assertEquals(0, transferred);
        assertEquals(0, target.realInsertCalls);
        assertTrue(target.getStackInSlot(0).isEmpty());
        assertEquals(6, sharedSource.realCount);
    }

    @Test
    void partialTargetAcceptConservesItemsPreservesExistingAndStopsTickLoop() {
        CoverRoboticArm arm = createExactArm(8);
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        source.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(2, 3, null);
        target.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        target.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 10));

        int transferred = arm.doTransferItems(target, source, 64);

        assertEquals(3, transferred);
        assertEquals(1, target.realInsertCalls);
        int stickTarget = target.getStackInSlot(0).getCount();
        int ironTarget = target.getStackInSlot(1).getCount();
        int stickSource = source.getStackInSlot(0).getCount();
        int ironSource = source.getStackInSlot(1).getCount();
        assertEquals(18, stickTarget + stickSource);
        assertEquals(18, ironTarget + ironSource);
        assertTrue((stickTarget == 13 && stickSource == 5 && ironTarget == 10 && ironSource == 8) ||
                (ironTarget == 13 && ironSource == 5 && stickTarget == 10 && stickSource == 8));
    }

    @Test
    void partialTargetAcceptPassTwoRecoversRemainderWhenOneOutputSlotRefuses() {
        CoverRoboticArm arm = createExactArm(8);
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler acceptingOutputSlot = new ItemStackHandler(1);
        acceptingOutputSlot.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        ItemHandlerProxy outputOnlySlot = new ItemHandlerProxy(
                new ItemStackHandler(0), ItemTransferTestDoubles.opaqueOutputOnlySource(Items.STICK, 6));
        ItemHandlerList mixedOutput = new ItemHandlerList(acceptingOutputSlot, outputOnlySlot);
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, mixedOutput);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 3, Items.STICK);

        int transferred = arm.doTransferItems(target, proxy, 64);

        assertEquals(3, transferred);
        assertEquals(3, target.getStackInSlot(0).getCount());
        assertEquals(5, acceptingOutputSlot.getStackInSlot(0).getCount());
        assertTrue(outputOnlySlot.getStackInSlot(0).isEmpty());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void exactTransferExtractsOnlySimulationSelectedCapCompatibleSlots() {
        CoverRoboticArm arm = createExactArm(8);
        ItemStack capA1 = ItemTransferTestDoubles.capStack(1, 4);
        ItemStack capB = ItemTransferTestDoubles.capStack(2, 4);
        ItemStack capA2 = ItemTransferTestDoubles.capStack(1, 4);
        ItemStackHandler source = new ItemStackHandler(3);
        source.setStackInSlot(0, capA1);
        source.setStackInSlot(1, capB);
        source.setStackInSlot(2, capA2);
        ItemStackHandler target = new ItemStackHandler(2);

        int transferred = arm.doTransferItems(target, source, 64);

        assertEquals(8, transferred);
        assertEquals(8, target.getStackInSlot(0).getCount());
        assertTrue(capA1.areCapsCompatible(target.getStackInSlot(0)));
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertEquals(4, source.getStackInSlot(1).getCount());
        assertTrue(capB.areCapsCompatible(source.getStackInSlot(1)));
        assertTrue(source.getStackInSlot(2).isEmpty());
    }

    @Test
    void partialTargetAcceptReturnsMultiSlotRemainderToSplitProxyOutputOnly() {
        CoverRoboticArm arm = createExactArm(8);
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(2);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 5));
        exportItems.setStackInSlot(1, new ItemStack(Items.STICK, 3));
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, exportItems);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 3, Items.STICK);

        int transferred = arm.doTransferItems(target, proxy, 64);

        assertEquals(3, transferred);
        assertEquals(3, target.getStackInSlot(0).getCount());
        assertEquals(2, exportItems.getStackInSlot(0).getCount());
        assertEquals(3, exportItems.getStackInSlot(1).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void simulatedFullTargetSkipsFirstItemAndStillTransfersSecondItem() {
        CoverRoboticArm arm = createExactArm(8);
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        source.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 8));
        ItemStackHandler target = new ItemStackHandler(2);
        target.setStackInSlot(0, new ItemStack(Items.STICK, 60));
        target.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 10));

        int transferred = arm.doTransferItems(target, source, 64);

        assertEquals(8, transferred);
        assertEquals(60, target.getStackInSlot(0).getCount());
        assertEquals(18, target.getStackInSlot(1).getCount());
        assertEquals(8, source.getStackInSlot(0).getCount());
        assertTrue(source.getStackInSlot(1).isEmpty());
    }
}
