package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverMutantKillR4Test {

    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void init() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    private static CoverDefinition def(String name) {
        return new CoverDefinition(new ResourceLocation("gregtech", name), (d, v, s) -> null, ItemStack.EMPTY);
    }

    @Test
    void conveyorSettersMarkDirtyAndSyncAndHelperBooleansAreExact() {
        CoverableView view = mock(CoverableView.class);
        CoverConveyor conv = new CoverConveyor(def("test_mk_conv"), view, EnumFacing.NORTH, 1, 64);
        conv.setConveyorMode(ConveyorMode.IMPORT);
        verify(view, times(1)).writeCoverData(eq(conv), eq(GregtechDataCodes.UPDATE_COVER_MODE), any());
        conv.setDistributionMode(DistributionMode.ROUND_ROBIN_GLOBAL);
        conv.setManualImportExportMode(ManualImportExportMode.FILTERED);
        verify(view, times(3)).markDirty();

        ItemStackHandler neighbor = new ItemStackHandler(1);
        neighbor.setStackInSlot(0, new ItemStack(Items.STICK, 6));
        assertEquals(6, conv.doCountSourceInventoryItemsByType(neighbor, new ItemStackHandler(1))
                .values().iterator().next().totalCount);
        TypeItemInfo empty = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 8);
        assertFalse(conv.doTransferItemsExact(neighbor, new ItemStackHandler(1), empty));
        TypeItemInfo ok = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
        assertTrue(CoverConveyor.moveInventoryItemsExact(neighbor, new ItemStackHandler(1), ok));
    }

    @Test
    void conveyorExactMultiSlotTracksRemainingAndExcessReturned() {
        int[] returnedExcess = new int[1];
        ItemStackHandler src = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                if (slot == 0 && !sim) return new ItemStack(Items.STICK, 5);
                return super.extractItem(slot, amount, sim);
            }
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (slot == 0 && !sim) { returnedExcess[0] += stack.getCount(); return ItemStack.EMPTY; }
                return super.insertItem(slot, stack, sim);
            }
        };
        src.setStackInSlot(0, new ItemStack(Items.STICK, 3));
        src.setStackInSlot(1, new ItemStack(Items.STICK, 3));
        ItemStackHandler dst = new ItemStackHandler(1);
        TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0, 1 }), 4);
        assertEquals(4, CoverConveyor.moveInventoryItemsExactDetailed(src, dst, info).delivered);
        assertEquals(4, dst.getStackInSlot(0).getCount());
        assertEquals(1, returnedExcess[0]);
        assertEquals(3, src.getStackInSlot(1).getCount());
    }

    @Test
    void roboticArmQuotaKeepExactBoundariesAndSmartFilterMath() {
        assertEquals(0, CoverRoboticArm.smartFilterAmount(0, 20, 40, 4));
        assertEquals(20, CoverRoboticArm.smartFilterAmount(10, 20, 40, 4));
        assertEquals(11, CoverRoboticArm.smartFilterAmount(11, 21, 40, 4));

        CoverRoboticArm arm = new CoverRoboticArm(def("test_mk_arm"), mock(CoverableView.class),
                EnumFacing.NORTH, 1, 64);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setTransferSize(4);
        ItemStackHandler src = new ItemStackHandler(2);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        src.setStackInSlot(1, new ItemStack(Items.COAL, 4));
        ItemStackHandler dst = new ItemStackHandler(2);
        assertEquals(4, arm.doTransferExact(dst, src, 4));
        assertEquals(4, dst.getStackInSlot(0).getCount());
        assertEquals(4, src.getStackInSlot(0).getCount() + src.getStackInSlot(1).getCount());

        arm.setTransferMode(TransferMode.KEEP_EXACT);
        arm.getItemFilterContainer().setTransferSize(5);
        ItemStackHandler keepSrc = new ItemStackHandler(1);
        keepSrc.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        ItemStackHandler keepDst = new ItemStackHandler(1);
        keepDst.setStackInSlot(0, new ItemStack(Items.STICK, 3));
        assertEquals(2, arm.doKeepExact(keepDst, keepSrc, 10, true));
        assertEquals(0, arm.doKeepExact(keepDst, keepSrc, 10, true));
        keepSrc.setStackInSlot(0, new ItemStack(Items.STICK, 5));
        assertEquals(0, arm.doKeepExact(keepDst, keepSrc, 10, false));
    }

    private static TileEntity itemTile(IItemHandler handler) {
        return new TileEntity() {
            @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
                return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) handler : null;
            }
        };
    }

    @Test
    void roboticArmUpdateAndKeepExactPipeGuardsWork() {
        CoverableView view = mock(CoverableView.class);
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        ItemStackHandler myInv = new ItemStackHandler(1), nbInv = new ItemStackHandler(1);
        myInv.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        TileEntity nb = itemTile(nbInv);
        world.putTile(new BlockPos(1, 0, 0), nb);
        when(view.getWorld()).thenReturn(world);
        when(view.getOffsetTimer()).thenReturn(5L);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST)).thenReturn(myInv);
        when(view.getNeighbor(EnumFacing.EAST)).thenReturn(nb);
        CoverRoboticArm arm = new CoverRoboticArm(def("test_mk_arm2"), view, EnumFacing.EAST, 1, 64);
        arm.update();
        assertEquals(0L, arm.getExactWindowTick());
        assertEquals(4, nbInv.getStackInSlot(0).getCount());
        arm.setTransferMode(TransferMode.KEEP_EXACT);
        verify(view).writeCoverData(eq(arm), eq(GregtechDataCodes.UPDATE_TRANSFER_MODE), any());
        myInv.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemNetHandler pipe = mock(ItemNetHandler.class);
        when(pipe.getSlots()).thenReturn(1);
        when(pipe.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        when(pipe.insertItem(eq(0), any(), eq(false))).thenReturn(ItemStack.EMPTY);
        assertEquals(0, arm.doTransferItems(pipe, myInv, 8));
        arm.setConveyorMode(ConveyorMode.IMPORT);
        assertEquals(0, arm.doTransferItems(myInv, pipe, 8));
    }

    @Test
    void roboticArmSyncAndNbtShrinkMaxTransferSizeBackToTransferAny() {
        CoverableView view = mock(CoverableView.class);
        CoverRoboticArm any = new CoverRoboticArm(def("test_mk_any"), view, EnumFacing.NORTH, 1, 64);
        CoverRoboticArm dst = new CoverRoboticArm(def("test_mk_dst"), view, EnumFacing.NORTH, 1, 64);
        dst.setTransferMode(TransferMode.KEEP_EXACT);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            any.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(1, dst.getItemFilterContainer().getMaxTransferSize());
            dst.setTransferMode(TransferMode.KEEP_EXACT);
            buf.clear();
            buf.writeByte(TransferMode.TRANSFER_ANY.ordinal());
            dst.readCustomData(GregtechDataCodes.UPDATE_TRANSFER_MODE, buf);
            assertEquals(1, dst.getItemFilterContainer().getMaxTransferSize());
        } finally {
            buf.release();
        }
        NBTTagCompound tag = new NBTTagCompound();
        any.writeToNBT(tag);
        dst.setTransferMode(TransferMode.KEEP_EXACT);
        dst.readFromNBT(tag);
        assertEquals(1, dst.getItemFilterContainer().getMaxTransferSize());
    }
}
