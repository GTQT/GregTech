package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.filter.SmartItemFilter;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverRoboticArmModesAndSyncTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static CoverRoboticArm createArm(CoverableView view, int maxRate) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_arm_modes"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverRoboticArm(def, view, EnumFacing.EAST, 1, maxRate);
    }

    @Test
    void bufferIgnoresNegativeValuesAndSaturatesAtMaxInt() {
        CoverRoboticArm arm = createArm(mock(CoverableView.class), 64);
        arm.buffer(10);
        assertEquals(10, arm.getBuffer());
        arm.buffer(-6);
        assertEquals(10, arm.getBuffer());
        arm.buffer(Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, arm.getBuffer());
        arm.clearBuffer();
        assertEquals(0, arm.getBuffer());
    }

    @Test
    void doKeepExactDoesNotMultiplySmartFilterWhenBlacklisted() {
        CoverRoboticArm arm = createArm(mock(CoverableView.class), 64);
        arm.setConveyorMode(ConveyorMode.EXPORT);
        arm.setTransferMode(TransferMode.KEEP_EXACT);
        SmartItemFilter smart = new SmartItemFilter(new ItemStack(Items.PAPER));
        smart.setBlacklistFilter(true);
        arm.getItemFilterContainer().setFilter(smart);
        arm.getItemFilterContainer().setTransferSize(4);

        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 20));
        ItemStackHandler dst = new ItemStackHandler(1);

        int moved = arm.doTransferItems(dst, src, 64);
        assertEquals(4, moved);
        assertEquals(4, dst.getStackInSlot(0).getCount());
        assertEquals(16, src.getStackInSlot(0).getCount());
    }

    @Test
    void doTransferExactBuffersWhenQuotaTooSmallAndClearsOnSuccess() {
        CoverRoboticArm arm = createArm(mock(CoverableView.class), 64);
        arm.setConveyorMode(ConveyorMode.EXPORT);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setTransferSize(10);

        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 12));
        ItemStackHandler dst = new ItemStackHandler(1);

        assertEquals(0, arm.doTransferItems(dst, src, 6));
        assertEquals(6, arm.getBuffer());
        assertEquals(6, arm.doTransferItems(dst, src, 6));
        assertEquals(0, arm.getBuffer());
        assertEquals(10, dst.getStackInSlot(0).getCount());
        assertEquals(2, src.getStackInSlot(0).getCount());
    }

    @Test
    void doTransferItemsDispatchesTransferAnyAndRetainExact() {
        CoverRoboticArm arm = createArm(mock(CoverableView.class), 64);
        arm.setConveyorMode(ConveyorMode.EXPORT);
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        ItemStackHandler dst = new ItemStackHandler(1);

        assertEquals(3, arm.doTransferItems(dst, src, 3));
        assertEquals(3, dst.getStackInSlot(0).getCount());

        arm.setTransferMode(TransferMode.RETAIN_EXACT);
        arm.getItemFilterContainer().setTransferSize(4);
        assertEquals(3, arm.doTransferItems(dst, src, 10));
        assertEquals(4, src.getStackInSlot(0).getCount());
        assertEquals(6, dst.getStackInSlot(0).getCount());
    }

    @Test
    void setTransferModeResetsBufferWindowAndSyncsMaxTransferSize() {
        CoverableView view = mock(CoverableView.class);
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        when(view.getWorld()).thenReturn(world);
        CoverRoboticArm arm = createArm(view, 64);

        arm.onAttachment(view, EnumFacing.EAST, null, ItemStack.EMPTY);
        assertTrue(arm.getExactWindowTick() >= 0L);
        arm.setExactWindowTick(99L);
        arm.buffer(12);
        arm.setTransferMode(TransferMode.KEEP_EXACT);
        assertEquals(0, arm.getBuffer());
        assertEquals(0L, arm.getExactWindowTick());
        assertEquals(TransferMode.KEEP_EXACT.maxStackSize, arm.getMaxStackSize());
        assertEquals(TransferMode.KEEP_EXACT.maxStackSize, arm.getItemFilterContainer().getMaxTransferSize());
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void nbtInitialSyncAndCustomDataRoundTripTransferMode() {
        CoverableView view = mock(CoverableView.class);
        CoverRoboticArm src = createArm(view, 64);
        src.setTransferMode(TransferMode.TRANSFER_EXACT);
        src.getItemFilterContainer().setTransferSize(12);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverRoboticArm nbtDst = createArm(view, 64);
        nbtDst.readFromNBT(tag);
        assertEquals(TransferMode.TRANSFER_EXACT, nbtDst.getTransferMode());
        assertEquals(12, nbtDst.getItemFilterContainer().getTransferSize());

        CoverRoboticArm syncDst = createArm(view, 64);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            syncDst.readInitialSyncData(buf);
            assertEquals(TransferMode.TRANSFER_EXACT, syncDst.getTransferMode());
            assertEquals(TransferMode.TRANSFER_EXACT.maxStackSize,
                    syncDst.getItemFilterContainer().getMaxTransferSize());
            buf.clear();
            buf.writeByte(TransferMode.RETAIN_EXACT.ordinal());
            syncDst.readCustomData(GregtechDataCodes.UPDATE_TRANSFER_MODE, buf);
            assertEquals(TransferMode.RETAIN_EXACT, syncDst.getTransferMode());
        } finally {
            buf.release();
        }
    }
}
