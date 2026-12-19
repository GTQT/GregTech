package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Bootstrap;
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

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverConveyorConfigAndSyncTest {

    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void initCap() {
        Bootstrap.register();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void restoreCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    private static CoverConveyor createConveyor(CoverableView view, EnumFacing side, int maxRate) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_conveyor_cfg"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverConveyor(def, view, side, 1, maxRate);
    }

    private static TileEntityItemPipe countingPipe(AtomicInteger resets) {
        return new TileEntityItemPipe() {
            @Override public void resetTransferred() { resets.incrementAndGet(); }
        };
    }

    @Test
    void setTransferRateResetsPipeTransferredOnlyOnServer() {
        AtomicInteger resets = new AtomicInteger();
        BlockPos pos = new BlockPos(0, 0, 0);
        QueuedUnloadTestWorld serverWorld = new QueuedUnloadTestWorld(false);
        serverWorld.putTile(pos, countingPipe(resets));
        CoverableView serverView = mock(CoverableView.class);
        when(serverView.getWorld()).thenReturn(serverWorld);
        when(serverView.getPos()).thenReturn(pos);
        when(serverView.getNeighbor(EnumFacing.EAST)).thenReturn(countingPipe(resets));
        createConveyor(serverView, EnumFacing.EAST, 64).setTransferRate(32);
        assertEquals(2, resets.get());

        QueuedUnloadTestWorld clientWorld = new QueuedUnloadTestWorld(true);
        clientWorld.putTile(pos, countingPipe(resets));
        CoverableView clientView = mock(CoverableView.class);
        when(clientView.getWorld()).thenReturn(clientWorld);
        when(clientView.getPos()).thenReturn(pos);
        when(clientView.getNeighbor(EnumFacing.EAST)).thenReturn(countingPipe(resets));
        createConveyor(clientView, EnumFacing.EAST, 64).setTransferRate(32);
        assertEquals(2, resets.get());
    }

    @Test
    void adjustRateAndSetUpdateTimeClampWithoutOverflowAndMarkDirty() {
        CoverableView view = mock(CoverableView.class);
        CoverConveyor conveyor = createConveyor(view, EnumFacing.NORTH, Integer.MAX_VALUE);

        conveyor.setTransferRate(Integer.MAX_VALUE - 5);
        conveyor.adjustTransferRate(100);
        assertEquals(Integer.MAX_VALUE, conveyor.getTransferRate());
        conveyor.adjustTransferRate(Integer.MIN_VALUE);
        assertEquals(1, conveyor.getTransferRate());

        conveyor.setUpdateTime(0);
        assertEquals(1, conveyor.getUpdateTime());
        conveyor.setUpdateTime(500);
        assertEquals(100, conveyor.getUpdateTime());
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void canAttachChecksParameterSideAndBasicMetadataDefaultsMatch() {
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.SOUTH))
                .thenReturn(new ItemStackHandler(1));
        CoverConveyor conveyor = createConveyor(view, EnumFacing.NORTH, 64);

        assertFalse(conveyor.canAttach(view, EnumFacing.NORTH));
        assertTrue(conveyor.canAttach(view, EnumFacing.SOUTH));
        assertTrue(conveyor.canInteractWithOutputSide());
        assertEquals(1, conveyor.getMaxStackSize());
        assertTrue(conveyor.createThroughputRow());
        assertTrue(conveyor.createFilterRow());
        assertTrue(conveyor.createManualIOModeRow());
        assertTrue(conveyor.createUpdateTimeRow());
        assertTrue(conveyor.createConveyorModeRow());
        assertTrue(conveyor.createDistributionModeRow());
    }

    @Test
    void readFromNbtRestoresModesAndNormalizesUpdateTime() {
        CoverConveyor conveyor = createConveyor(mock(CoverableView.class), EnumFacing.EAST, 64);
        conveyor.setTransferRate(17);
        conveyor.setUpdateTime(25);
        conveyor.setConveyorMode(CoverConveyor.ConveyorMode.IMPORT);
        conveyor.setDistributionMode(DistributionMode.ROUND_ROBIN_PRIO);
        conveyor.setManualImportExportMode(ManualImportExportMode.FILTERED);
        conveyor.setWorkingEnabled(false);

        NBTTagCompound tag = new NBTTagCompound();
        conveyor.writeToNBT(tag);
        CoverConveyor loaded = createConveyor(mock(CoverableView.class), EnumFacing.EAST, 64);
        loaded.readFromNBT(tag);
        assertEquals(17, loaded.getTransferRate());
        assertEquals(25, loaded.getUpdateTime());
        assertEquals(CoverConveyor.ConveyorMode.IMPORT, loaded.getConveyorMode());
        assertEquals(DistributionMode.ROUND_ROBIN_PRIO, loaded.getDistributionMode());
        assertEquals(ManualImportExportMode.FILTERED, loaded.getManualImportExportMode());
        assertFalse(loaded.isWorkingEnabled());
    }

    @Test
    void readFromNbtNormalizesMissingZeroAndHugeUpdateTime() {
        CoverConveyor loaded = createConveyor(mock(CoverableView.class), EnumFacing.EAST, 64);
        NBTTagCompound tag = new NBTTagCompound();
        loaded.writeToNBT(tag);

        tag.removeTag("UpdateTime");
        loaded.readFromNBT(tag);
        assertEquals(5, loaded.getUpdateTime());
        tag.setInteger("UpdateTime", 0);
        loaded.readFromNBT(tag);
        assertEquals(5, loaded.getUpdateTime());
        tag.setInteger("UpdateTime", 999);
        loaded.readFromNBT(tag);
        assertEquals(100, loaded.getUpdateTime());
    }

    @Test
    void initialSyncAndCustomDataNormalizesUpdateTime() {
        CoverableView view = mock(CoverableView.class);
        CoverConveyor src = createConveyor(view, EnumFacing.EAST, 64);
        src.setTransferRate(22);
        src.setUpdateTime(12);
        CoverConveyor dst = createConveyor(view, EnumFacing.EAST, 64);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(22, dst.getTransferRate());
            assertEquals(12, dst.getUpdateTime());
            buf.clear();
            buf.writeInt(10);
            buf.writeInt(0);
            buf.writeByte(0);
            buf.writeByte(0);
            buf.writeByte(0);
            src.getItemFilterContainer().writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(5, dst.getUpdateTime());
            buf.clear();
            buf.writeEnumValue(CoverConveyor.ConveyorMode.EXPORT);
            dst.readCustomData(GregtechDataCodes.UPDATE_COVER_MODE, buf);
            verify(view, atLeastOnce()).scheduleRenderUpdate();
        } finally {
            buf.release();
        }
    }
}
