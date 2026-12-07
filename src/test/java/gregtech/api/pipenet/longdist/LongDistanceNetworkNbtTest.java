package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LongDistanceNetworkNbtTest {

    @Test
    void removingAllEndpointsFromLoadedNetworkDoesNotReserializeStalePositions() {
        BlockPos epPosA = new BlockPos(0, 64, 0);
        BlockPos pipePos = new BlockPos(1, 64, 0);
        BlockPos epPosB = new BlockPos(100, 64, 0);
        LongDistanceNetwork.WorldData worldData = loadSingleNetwork(buildNetTag(
                LDItemPipeType.INSTANCE.getName(),
                new BlockPos[] { epPosA, pipePos, epPosB }, new BlockPos[] { epPosA, epPosB }));
        assertFalse(worldData.isDirty());

        LongDistanceNetwork network = worldData.getNetwork(pipePos);
        assertNotNull(network);
        ILDEndpoint epA = endpoint(epPosA, ILDEndpoint.IOType.INPUT);
        ILDEndpoint epB = endpoint(epPosB, ILDEndpoint.IOType.OUTPUT);
        worldData.setDirty(false);
        network.setData(Arrays.asList(epPosA, pipePos, epPosB), Arrays.asList(epA, epB));
        assertTrue(worldData.isDirty());
        worldData.setDirty(false);
        network.onRemoveEndpoint(epA);
        network.onRemoveEndpoint(epB);
        assertTrue(worldData.isDirty());

        NBTTagCompound netTag = worldData.writeToNBT(new NBTTagCompound())
                .getTagList("nets", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0);
        assertEquals(0, netTag.getTagList("endpoints", Constants.NBT.TAG_LONG).tagCount());
        assertEquals(1, netTag.getTagList("pipes", Constants.NBT.TAG_LONG).tagCount());
    }

    @Test
    void setDataReplacesPriorEndpointsClearsLinksAndReadFromNbtClearsPriorNetworks() {
        BlockPos oldPos = new BlockPos(0, 64, 0);
        BlockPos pipePos = new BlockPos(1, 64, 0);
        BlockPos newPos = new BlockPos(100, 64, 0);
        LongDistanceNetwork.WorldData worldData = loadSingleNetwork(buildNetTag(
                LDItemPipeType.INSTANCE.getName(),
                new BlockPos[] { oldPos, pipePos, newPos }, new BlockPos[] { oldPos, newPos }));

        LongDistanceNetwork network = worldData.getNetwork(pipePos);
        ILDEndpoint epOld = endpoint(oldPos, ILDEndpoint.IOType.INPUT);
        ILDEndpoint epNew = endpoint(newPos, ILDEndpoint.IOType.OUTPUT);
        network.setData(Arrays.asList(oldPos, pipePos, newPos), Arrays.asList(epOld, epNew));
        assertSame(epNew, network.getOtherEndpoint(epOld));
        network.setData(Arrays.asList(pipePos, newPos), Arrays.asList(epNew, epNew));
        assertNull(worldData.getNetwork(oldPos));
        assertNull(network.getActiveInputPos());
        assertEquals(1, network.getEndpointAmount());

        worldData.readFromNBT(new NBTTagCompound());
        assertNull(worldData.getNetwork(pipePos));
        assertEquals(0, worldData.writeToNBT(new NBTTagCompound())
                .getTagList("nets", Constants.NBT.TAG_COMPOUND).tagCount());
    }

    @Test
    void coordinateBasedActivePairRoundTripsWithoutIndexShiftWhenLeadingEndpointUnloaded() {
        BlockPos posLeading = new BlockPos(0, 64, 0);
        BlockPos posPipe = new BlockPos(1, 64, 0);
        BlockPos posIn = new BlockPos(10, 64, 0);
        BlockPos posOut = new BlockPos(110, 64, 0);
        LongDistanceNetwork.WorldData writer = new LongDistanceNetwork.WorldData("writer");
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(writer);
        ILDEndpoint epLeading = endpoint(posLeading, ILDEndpoint.IOType.NONE);
        ILDEndpoint epIn = endpoint(posIn, ILDEndpoint.IOType.INPUT);
        ILDEndpoint epOut = endpoint(posOut, ILDEndpoint.IOType.OUTPUT);
        net.setData(Arrays.asList(posLeading, posPipe, posIn, posOut), Arrays.asList(epLeading, epIn, epOut));
        assertSame(epOut, net.getOtherEndpoint(epIn));
        net.onEndpointUnload(epLeading);
        net.onEndpointUnload(epOut);

        NBTTagCompound saved = writer.writeToNBT(new NBTTagCompound());
        LongDistanceNetwork.WorldData reader = new LongDistanceNetwork.WorldData("reader");
        reader.readFromNBT(saved);
        assertFalse(reader.isDirty());
        reader.bindLoadedEndpoints(pos -> true, pos -> pos.equals(posIn) ? epIn : (pos.equals(posOut) ? epOut : null));
        reader.bindLoadedEndpoints(pos -> !pos.equals(posLeading), pos -> pos.equals(posIn) ? epIn : epOut);

        LongDistanceNetwork loaded = reader.getNetwork(posPipe);
        assertEquals(3, loaded.getEndpointAmount());
        assertEquals(posIn, loaded.getActiveInputPos());
        assertEquals(posOut, loaded.getActiveOutputPos());
        assertSame(epOut, loaded.getOtherEndpoint(epIn));
    }

    @Test
    void legacyIndexBoundariesDuplicateEndpointsAndMalformedTagsAreValidatedCleanly() {
        BlockPos p0 = new BlockPos(0, 64, 0), p1 = new BlockPos(50, 64, 0), p2 = new BlockPos(100, 64, 0);
        NBTTagCompound legFwd = buildNetTag(LDItemPipeType.INSTANCE.getName(),
                new BlockPos[] { p0, p1, p2 }, new BlockPos[] { p0, p0, p1, p2 });
        legFwd.setInteger("in", 0);
        legFwd.setInteger("out", 2);
        BlockPos q0 = new BlockPos(200, 64, 0), q1 = new BlockPos(300, 64, 0);
        NBTTagCompound legRev = buildNetTag(LDItemPipeType.INSTANCE.getName(),
                new BlockPos[] { q0, q1 }, new BlockPos[] { q0, q1 });
        legRev.setInteger("in", 1);
        legRev.setInteger("out", 0);
        NBTTagList nets = new NBTTagList();
        Arrays.asList(legFwd, legRev, buildNetTag("unknown_ld", new BlockPos[] { p0 }, new BlockPos[] { p0 }))
                .forEach(nets::appendTag);
        appendCorruptLegacyAndCoordTags(nets);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("legacy_test");
        data.readFromNBT(root);
        assertEquals(p0, data.getNetwork(p0).getActiveInputPos());
        assertEquals(p2, data.getNetwork(p0).getActiveOutputPos());
        assertEquals(q1, data.getNetwork(q0).getActiveInputPos());
        assertEquals(q0, data.getNetwork(q0).getActiveOutputPos());
        for (int x : new int[] { 400, 500, 600, 700, 800, 900, 1000, 1100 }) {
            assertNull(data.getNetwork(new BlockPos(x, 64, 0)).getActiveInputPos());
        }
    }

    private static void appendCorruptLegacyAndCoordTags(NBTTagList nets) {
        int[][] badIdx = new int[][] { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 }, { 0, 0 } };
        for (int i = 0; i < badIdx.length; i++) {
            BlockPos pos = new BlockPos(400 + i * 100, 64, 0);
            NBTTagCompound t = buildNetTag(LDItemPipeType.INSTANCE.getName(), new BlockPos[] { pos }, new BlockPos[] { pos });
            t.setInteger("in", badIdx[i][0]);
            t.setInteger("out", badIdx[i][1]);
            nets.appendTag(t);
        }
        BlockPos c1 = new BlockPos(900, 64, 0), c2 = new BlockPos(1000, 64, 0), c3 = new BlockPos(1100, 64, 0);
        NBTTagCompound missIn = buildNetTag(LDItemPipeType.INSTANCE.getName(), new BlockPos[] { c1 }, new BlockPos[] { c1 });
        missIn.setLong("inPos", new BlockPos(999, 64, 0).toLong());
        missIn.setLong("outPos", c1.toLong());
        NBTTagCompound missOut = buildNetTag(LDItemPipeType.INSTANCE.getName(), new BlockPos[] { c3 }, new BlockPos[] { c3 });
        missOut.setLong("inPos", c3.toLong());
        missOut.setLong("outPos", new BlockPos(999, 64, 0).toLong());
        NBTTagCompound halfKey = buildNetTag(LDItemPipeType.INSTANCE.getName(), new BlockPos[] { c2 }, new BlockPos[] { c2 });
        halfKey.setLong("inPos", c2.toLong());
        halfKey.setInteger("in", 0);
        Arrays.asList(missIn, missOut, halfKey).forEach(nets::appendTag);
    }

    private static ILDEndpoint endpoint(BlockPos pos, ILDEndpoint.IOType ioType) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getIoType()).thenReturn(ioType);
        Mockito.when(ep.isInput()).thenReturn(ioType == ILDEndpoint.IOType.INPUT);
        Mockito.when(ep.isOutput()).thenReturn(ioType == ILDEndpoint.IOType.OUTPUT);
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        Mockito.when(ep.isValid()).thenReturn(true);
        AtomicBoolean dummy = new AtomicBoolean();
        Mockito.doAnswer(inv -> { dummy.set(true); return null; }).when(ep).invalidateLink();
        return ep;
    }

    private static NBTTagCompound buildNetTag(String typeName, BlockPos[] pipes, BlockPos[] endpoints) {
        NBTTagCompound netTag = new NBTTagCompound();
        netTag.setString("class", typeName);
        NBTTagList pipeList = new NBTTagList();
        for (BlockPos pos : pipes) pipeList.appendTag(new NBTTagLong(pos.toLong()));
        NBTTagList epList = new NBTTagList();
        for (BlockPos pos : endpoints) epList.appendTag(new NBTTagLong(pos.toLong()));
        netTag.setTag("pipes", pipeList);
        netTag.setTag("endpoints", epList);
        return netTag;
    }

    private static LongDistanceNetwork.WorldData loadSingleNetwork(NBTTagCompound netTag) {
        NBTTagList nets = new NBTTagList();
        nets.appendTag(netTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("long_dist_pipe_test");
        data.readFromNBT(root);
        return data;
    }
}
