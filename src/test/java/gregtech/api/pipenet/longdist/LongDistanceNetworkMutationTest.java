package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LongDistanceNetworkMutationTest {

    @Test
    void onRemoveEndpointHandlesActiveInputActiveOutputNonActiveLoadedAndUnregistered() {
        BlockPos pIn = new BlockPos(0, 64, 0), pOut1 = new BlockPos(100, 64, 0);
        BlockPos pOut2 = new BlockPos(200, 64, 0), pPipe = new BlockPos(50, 64, 0);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("remove_ep");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        AtomicBoolean inClr = new AtomicBoolean(), out1Clr = new AtomicBoolean(), out2Clr = new AtomicBoolean();
        ILDEndpoint epIn = tracked(pIn, ILDEndpoint.IOType.INPUT, inClr);
        ILDEndpoint epOut1 = tracked(pOut1, ILDEndpoint.IOType.OUTPUT, out1Clr);
        ILDEndpoint epOut2 = tracked(pOut2, ILDEndpoint.IOType.OUTPUT, out2Clr);
        net.setData(Arrays.asList(pIn, pPipe, pOut1, pOut2), Arrays.asList(epIn, epOut1, epOut2));
        assertSame(epOut1, net.getOtherEndpoint(epIn));
        inClr.set(false);
        out2Clr.set(false);
        data.setDirty(false);
        net.onRemoveEndpoint(epOut2);
        assertTrue(data.isDirty() && out2Clr.get() && inClr.get());
        assertEquals(pOut1, net.getActiveOutputPos());
        out1Clr.set(false);
        net.onRemoveEndpoint(epOut1);
        assertTrue(out1Clr.get());
        assertNull(net.getActiveOutputPos());
        net.onPlaceEndpoint(epOut1);
        assertSame(epOut1, net.getOtherEndpoint(epIn));
        net.onRemoveEndpoint(epIn);
        assertNull(net.getActiveInputPos());
        AtomicBoolean unregClr = new AtomicBoolean();
        net.onRemoveEndpoint(tracked(new BlockPos(999, 64, 0), ILDEndpoint.IOType.INPUT, unregClr));
        assertTrue(unregClr.get());
    }

    @Test
    void mergePipeNetCoversUnpairedAdoptKeepExistingDuplicatePosAndLinkClearing() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("merge_cases");
        LongDistanceNetwork unpA = LDItemPipeType.INSTANCE.createNetwork(data);
        LongDistanceNetwork unpB = LDItemPipeType.INSTANCE.createNetwork(data);
        unpA.onPlacePipe(new BlockPos(0, 64, 0));
        unpB.onPlacePipe(new BlockPos(1, 64, 0));
        unpA.mergePipeNet(unpA);
        unpA.mergePipeNet(unpB);
        assertTrue(unpA.getActiveInputPos() == null && unpB.getTotalSize() == 0);
        LongDistanceNetwork main = LDItemPipeType.INSTANCE.createNetwork(data);
        LongDistanceNetwork sub = LDItemPipeType.INSTANCE.createNetwork(data);
        AtomicBoolean mainClr = new AtomicBoolean();
        ILDEndpoint inMain = tracked(new BlockPos(10, 64, 0), ILDEndpoint.IOType.INPUT, mainClr);
        ILDEndpoint outMain = tracked(new BlockPos(110, 64, 0), ILDEndpoint.IOType.OUTPUT, new AtomicBoolean());
        ILDEndpoint inSub = tracked(new BlockPos(210, 64, 0), ILDEndpoint.IOType.INPUT, new AtomicBoolean());
        ILDEndpoint outSub = tracked(new BlockPos(310, 64, 0), ILDEndpoint.IOType.OUTPUT, new AtomicBoolean());
        main.setData(Arrays.asList(inMain.pos(), outMain.pos()), Arrays.asList(inMain, outMain));
        sub.setData(Arrays.asList(inSub.pos(), outSub.pos()), Arrays.asList(inSub, outSub));
        assertSame(outMain, main.getOtherEndpoint(inMain));
        assertSame(outSub, sub.getOtherEndpoint(inSub));
        mainClr.set(false);
        main.mergePipeNet(sub);
        assertTrue(mainClr.get() && sub.getEndpointAmount() == 0);
        assertEquals(inMain.pos(), main.getActiveInputPos());
        LongDistanceNetwork stub = LDItemPipeType.INSTANCE.createNetwork(data);
        stub.onPlaceEndpoint(inSub);
        stub.mergePipeNet(main);
        assertSame(outMain, stub.getOtherEndpoint(inMain));
    }

    @Test
    void isolatedDirtyAndLinkInvalidationOnEndpointLoadAndInvalidateEndpoints() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("dirty_links");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        BlockPos pIn = new BlockPos(0, 64, 0), pOut = new BlockPos(100, 64, 0);
        AtomicBoolean inClr = new AtomicBoolean();
        ILDEndpoint epIn = tracked(pIn, ILDEndpoint.IOType.INPUT, inClr);
        ILDEndpoint epOut = tracked(pOut, ILDEndpoint.IOType.OUTPUT, new AtomicBoolean());

        data.setDirty(false);
        net.onEndpointLoad(epIn);
        assertTrue(data.isDirty());
        net.onPlacePipe(pIn);
        net.onPlaceEndpoint(epOut);
        assertSame(epOut, net.getOtherEndpoint(epIn));

        inClr.set(false);
        data.setDirty(false);
        net.invalidateEndpoints();
        assertTrue(data.isDirty() && inClr.get());
        assertNull(net.getActiveOutputIndex());
    }

    @Test
    void movedInvalidPruneWorldUnloadAndInvalidateNetworkPreserveInvariants() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("prune_unload");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        BlockPos pIn = new BlockPos(0, 64, 0), pOut = new BlockPos(100, 64, 0);
        AtomicBoolean inClr = new AtomicBoolean();
        ILDEndpoint epIn = tracked(pIn, ILDEndpoint.IOType.INPUT, inClr);
        ILDEndpoint epOut = tracked(pOut, ILDEndpoint.IOType.OUTPUT, new AtomicBoolean());
        ILDEndpoint movedEp = tracked(new BlockPos(200, 64, 0), ILDEndpoint.IOType.NONE, new AtomicBoolean());
        net.setData(Arrays.asList(pIn, pOut, movedEp.pos()), Arrays.asList(epIn, epOut, movedEp));
        assertSame(epOut, net.getOtherEndpoint(epIn));

        Mockito.when(movedEp.pos()).thenReturn(new BlockPos(250, 64, 0));
        Mockito.when(movedEp.isValid()).thenReturn(false);
        data.setDirty(false);
        assertSame(epOut, net.getOtherEndpoint(epIn));
        assertFalse(data.isDirty());

        inClr.set(false);
        data.unloadWorld();
        assertTrue(inClr.get());
        net.onEndpointLoad(epIn);
        inClr.set(false);
        data.setDirty(false);
        net.invalidateNetwork(false);
        assertTrue(data.isDirty() && inClr.get());
        assertEquals(0, net.getTotalSize() + net.getEndpointAmount());
        assertNull(net.getActiveInputPos());
    }

    private static ILDEndpoint tracked(BlockPos pos, ILDEndpoint.IOType io, AtomicBoolean cleared) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getPos()).thenReturn(pos);
        Mockito.when(ep.getIoType()).thenReturn(io);
        Mockito.when(ep.isInput()).thenReturn(io == ILDEndpoint.IOType.INPUT);
        Mockito.when(ep.isOutput()).thenReturn(io == ILDEndpoint.IOType.OUTPUT);
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        Mockito.when(ep.isValid()).thenReturn(true);
        Mockito.doAnswer(inv -> { cleared.set(true); return null; }).when(ep).invalidateLink();
        return ep;
    }
}
