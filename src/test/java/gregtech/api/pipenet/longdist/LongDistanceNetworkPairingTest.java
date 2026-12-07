package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.fluidpipe.longdistance.LDFluidPipeType;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LongDistanceNetworkPairingTest {

    private static final AtomicInteger DYNAMIC_MIN_LENGTH = new AtomicInteger(10);
    private static final LongDistancePipeType MIN_DISTANCE_TYPE = new LongDistancePipeType("unit_test_min_len_10") {
        @Override
        public int getMinLength() {
            return DYNAMIC_MIN_LENGTH.get();
        }
    };

    @Test
    void partialChunkLoadSkipsUnloadedLookupAndNeverCrossWiresThirdEndpoint() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut1 = new BlockPos(100, 64, 0), posOut2 = new BlockPos(200, 64, 0);
        LongDistanceNetwork.WorldData data = loadPairedNetwork(posIn, posOut1, posOut2);
        ILDEndpoint epIn = endpoint(posIn, ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, true);
        ILDEndpoint epOut1 = endpoint(posOut1, ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, true);
        ILDEndpoint epOut2 = endpoint(posOut2, ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, true);
        AtomicBoolean touchedUnloaded = new AtomicBoolean(false);
        data.bindLoadedEndpoints(pos -> !pos.equals(posOut1), pos -> {
            if (pos.equals(posOut1)) touchedUnloaded.set(true);
            return pos.equals(posIn) ? epIn : (pos.equals(posOut2) ? epOut2 : null);
        });
        LongDistanceNetwork net = data.getNetwork(posIn);
        assertFalse(touchedUnloaded.get());
        assertNull(net.getOtherEndpoint(epIn));
        assertNull(net.getOtherEndpoint(epOut2));
        assertEquals(posOut1, net.getActiveOutputPos());
        net.onEndpointLoad(epOut1);
        assertSame(epOut1, net.getOtherEndpoint(epIn));
        assertSame(epIn, net.getOtherEndpoint(epOut1));
        assertNull(net.getOtherEndpoint(epOut2));
    }

    @Test
    void endpointLoadUnloadReplacesStaleInstancesInvalidatesOldLinksAndPreservesCoordinates() {
        BlockPos posIn = new BlockPos(0, 64, 0), posPipe = new BlockPos(1, 64, 0), posOut = new BlockPos(100, 64, 0);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("unload_test");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        AtomicBoolean oldCleared = new AtomicBoolean(false), newCleared = new AtomicBoolean(false);
        ILDEndpoint epInOld = trackedEndpoint(posIn, ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, oldCleared);
        ILDEndpoint epInNew = trackedEndpoint(posIn, ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, newCleared);
        ILDEndpoint epOut = endpoint(posOut, ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, true);
        ILDEndpoint wrongType = endpoint(new BlockPos(9, 64, 0), ILDEndpoint.IOType.INPUT, LDFluidPipeType.INSTANCE, true);
        net.onPlacePipe(posPipe);
        net.onPlaceEndpoint(epInOld);
        net.onPlaceEndpoint(epOut);
        net.onEndpointLoad(epInNew);
        assertTrue(oldCleared.get());
        net.onEndpointLoad(wrongType);
        net.onEndpointLoad(endpoint(new BlockPos(8, 64, 0), ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, false));
        assertSame(epInNew, net.getOtherEndpoint(epOut));
        assertEquals(1, net.getPipeAmount());
        data.onEndpointUnload(epInNew);
        assertTrue(newCleared.get());
        data.onEndpointUnload(epInNew);
        data.onEndpointUnload(wrongType);
        assertNull(net.getOtherEndpoint(epOut));
        assertEquals(posIn, net.getActiveInputPos());
    }

    @Test
    void activePairInvalidatesOnLoadedMinLengthFailureDirectionFlipAndPrunedEndpoints() {
        DYNAMIC_MIN_LENGTH.set(10);
        try {
            BlockPos posIn = new BlockPos(0, 64, 0), posNear = new BlockPos(3, 64, 0);
            BlockPos posMid = new BlockPos(10, 64, 0), posExtra = new BlockPos(30, 64, 0);
            LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("min_len");
            LongDistanceNetwork net = MIN_DISTANCE_TYPE.createNetwork(data);
            AtomicBoolean inCleared = new AtomicBoolean(false);
            ILDEndpoint epIn = trackedEndpoint(posIn, ILDEndpoint.IOType.INPUT, MIN_DISTANCE_TYPE, inCleared);
            ILDEndpoint epNear = endpoint(posNear, ILDEndpoint.IOType.OUTPUT, MIN_DISTANCE_TYPE, true);
            ILDEndpoint epMid = endpoint(posMid, ILDEndpoint.IOType.OUTPUT, MIN_DISTANCE_TYPE, true);
            ILDEndpoint epExtra = endpoint(posExtra, ILDEndpoint.IOType.NONE, MIN_DISTANCE_TYPE, true);
            net.setData(Arrays.asList(posIn, posNear, posMid, posExtra), Arrays.asList(epIn, epNear, epMid, epExtra));
            assertSame(epMid, net.getOtherEndpoint(epIn));
            Mockito.when(epExtra.isValid()).thenReturn(false);
            data.setDirty(false);
            assertSame(epMid, net.getOtherEndpoint(epIn));
            assertTrue(data.isDirty());
            inCleared.set(false);
            DYNAMIC_MIN_LENGTH.set(20);
            assertNull(net.getOtherEndpoint(epIn));
            assertTrue(inCleared.get() && net.getActiveInputPos() == null);
            DYNAMIC_MIN_LENGTH.set(10);
            assertSame(epMid, net.getOtherEndpoint(epIn));
            Mockito.when(epIn.getIoType()).thenReturn(ILDEndpoint.IOType.OUTPUT);
            assertNull(net.getOtherEndpoint(epIn));
        } finally {
            DYNAMIC_MIN_LENGTH.set(10);
        }
    }

    @Test
    void invalidatingActiveOutputViaOutputIndexAndUnregisteredEndpointRecalculates() {
        BlockPos pIn = new BlockPos(0, 64, 0), pOut = new BlockPos(100, 64, 0);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("prune_out");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        AtomicBoolean inCleared = new AtomicBoolean(false), outCleared = new AtomicBoolean(false);
        ILDEndpoint epIn = trackedEndpoint(pIn, ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, inCleared);
        ILDEndpoint epOut = trackedEndpoint(pOut, ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, outCleared);
        net.setData(Arrays.asList(pIn, pOut), Arrays.asList(epIn, epOut));
        assertSame(epOut, net.getOtherEndpoint(epIn));

        inCleared.set(false);
        outCleared.set(false);
        Mockito.when(epOut.isValid()).thenReturn(false);
        assertNull(net.getActiveOutputIndex());
        assertTrue(inCleared.get());
        assertTrue(outCleared.get());
        assertEquals(1, net.getEndpointAmount());

        ILDEndpoint epOut2 = endpoint(new BlockPos(120, 64, 0), ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, true);
        net.onPlaceEndpoint(epOut2);
        ILDEndpoint epUnreg = endpoint(new BlockPos(200, 64, 0), ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, true);
        assertNull(net.getOtherEndpoint(epUnreg));
        assertNull(data.getNetwork(pIn));
    }

    @Test
    void guardClausesAndMergePipeNetHandleSelfTypeMismatchAndActivePairPrecedence() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("guards_merge");
        LongDistanceNetwork stub = LDItemPipeType.INSTANCE.createNetwork(data);
        assertFalse(stub.isValid());
        assertFalse(stub.isIOIndexInvalid());
        ILDEndpoint solo = endpoint(new BlockPos(0, 64, 0), ILDEndpoint.IOType.INPUT, LDItemPipeType.INSTANCE, true);
        stub.onPlaceEndpoint(solo);
        assertFalse(stub.isValid());
        assertNull(stub.getOtherEndpoint(null));
        assertNull(stub.getOtherEndpoint(solo));

        ILDEndpoint epNone = endpoint(new BlockPos(100, 64, 0), ILDEndpoint.IOType.NONE, LDItemPipeType.INSTANCE, true);
        ILDEndpoint epInvalid = endpoint(new BlockPos(200, 64, 0), ILDEndpoint.IOType.OUTPUT, LDItemPipeType.INSTANCE, false);
        stub.onPlaceEndpoint(epNone);
        assertTrue(stub.isValid());
        assertNull(stub.getOtherEndpoint(epNone));
        assertNull(stub.getOtherEndpoint(epInvalid));
        assertThrows(IllegalStateException.class, () -> stub.mergePipeNet(LDFluidPipeType.INSTANCE.createNetwork(data)));
    }

    private static ILDEndpoint trackedEndpoint(BlockPos pos, ILDEndpoint.IOType io, LongDistancePipeType type, AtomicBoolean clr) {
        ILDEndpoint ep = endpoint(pos, io, type, true);
        Mockito.doAnswer(inv -> { clr.set(true); return null; }).when(ep).invalidateLink();
        return ep;
    }

    private static ILDEndpoint endpoint(BlockPos pos, ILDEndpoint.IOType io, LongDistancePipeType type, boolean valid) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getPos()).thenReturn(pos);
        Mockito.when(ep.getIoType()).thenReturn(io);
        Mockito.when(ep.isInput()).thenAnswer(inv -> ep.getIoType() == ILDEndpoint.IOType.INPUT);
        Mockito.when(ep.isOutput()).thenAnswer(inv -> ep.getIoType() == ILDEndpoint.IOType.OUTPUT);
        Mockito.when(ep.getPipeType()).thenReturn(type);
        Mockito.when(ep.isValid()).thenReturn(valid);
        return ep;
    }

    private static LongDistanceNetwork.WorldData loadPairedNetwork(BlockPos in, BlockPos out1, BlockPos out2) {
        NBTTagCompound netTag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (BlockPos p : new BlockPos[] { in, out1, out2 }) list.appendTag(new NBTTagLong(p.toLong()));
        netTag.setString("class", LDItemPipeType.INSTANCE.getName());
        netTag.setTag("pipes", list);
        netTag.setTag("endpoints", list.copy());
        netTag.setLong("inPos", in.toLong());
        netTag.setLong("outPos", out1.toLong());
        NBTTagList nets = new NBTTagList();
        nets.appendTag(netTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("partial_load");
        data.readFromNBT(root);
        return data;
    }
}
