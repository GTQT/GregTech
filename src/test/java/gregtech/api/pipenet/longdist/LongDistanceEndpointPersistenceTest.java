package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LongDistanceEndpointPersistenceTest {

    private static final BlockPos INPUT_POS = new BlockPos(10, 64, 10);
    private static final BlockPos OUTPUT_POS = new BlockPos(200, 64, 10);

    @Test
    void worldUnloadClearsLiveEndpointReferencesWhilePreservingSavedCoordinates() {
        LongDistanceNetwork.WorldData worldData = new LongDistanceNetwork.WorldData("long_dist_pipe.7");
        LongDistanceNetwork network = LDItemPipeType.INSTANCE.createNetwork(worldData);
        ILDEndpoint epA = endpointStub(INPUT_POS, ILDEndpoint.IOType.INPUT);
        ILDEndpoint epB = endpointStub(OUTPUT_POS, ILDEndpoint.IOType.OUTPUT);
        network.setData(Arrays.asList(INPUT_POS, OUTPUT_POS), Arrays.asList(epA, epB));
        worldData.setDirty(false);
        assertEquals(epB, network.getOtherEndpoint(epA));
        assertEquals(epA, network.getActiveInputIndex());
        assertTrue(worldData.isDirty());

        worldData.setDirty(false);
        worldData.onWorldUnload();
        assertTrue(worldData.isDirty());
        assertNull(network.getActiveInputIndex());
        assertNull(network.getActiveOutputIndex());

        NBTTagCompound net = worldData.writeToNBT(new NBTTagCompound())
                .getTagList("nets", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0);
        NBTTagList positions = net.getTagList("endpoints", Constants.NBT.TAG_LONG);
        assertEquals(2, positions.tagCount());
        assertEquals(new NBTTagLong(INPUT_POS.toLong()), positions.get(net.getInteger("in")));
        assertEquals(new NBTTagLong(OUTPUT_POS.toLong()), positions.get(net.getInteger("out")));
    }

    @Test
    void savedPairIsInactiveWithFewerThanTwoResolvedEndpoints() {
        LongDistanceNetwork.WorldData worldData = new LongDistanceNetwork.WorldData("long_dist_pipe.7");
        worldData.readFromNBT(savedNetwork());
        LongDistanceNetwork network = worldData.getNetwork(INPUT_POS);
        assertFalse(worldData.isDirty());
        assertNull(network.getActiveInputIndex());
        assertNull(network.getActiveOutputIndex());

        network.addEndpoint(endpointStub(OUTPUT_POS, ILDEndpoint.IOType.OUTPUT));
        assertNull(network.getActiveInputIndex());
        assertNull(network.getActiveOutputIndex());
    }

    @Test
    void savedPairResolvesWhenEndpointsLoadInReverseOrder() {
        LongDistanceNetwork.WorldData worldData = new LongDistanceNetwork.WorldData("long_dist_pipe.7");
        worldData.readFromNBT(savedNetwork());
        LongDistanceNetwork network = worldData.getNetwork(INPUT_POS);

        ILDEndpoint output = endpointStub(OUTPUT_POS, ILDEndpoint.IOType.OUTPUT);
        ILDEndpoint input = endpointStub(INPUT_POS, ILDEndpoint.IOType.INPUT);
        network.addEndpoint(output);
        network.addEndpoint(input);
        assertEquals(input, network.getActiveInputIndex());
        assertEquals(output, network.getActiveOutputIndex());
    }

    @Test
    void endpointUnloadClearsBothCachesAndRestoresPairWithReplacement() {
        LongDistanceNetwork.WorldData worldData = new LongDistanceNetwork.WorldData("long_dist_pipe.7");
        worldData.readFromNBT(savedNetwork());
        LongDistanceNetwork network = worldData.getNetwork(INPUT_POS);
        ILDEndpoint input = endpointStub(INPUT_POS, ILDEndpoint.IOType.INPUT);
        ILDEndpoint output = endpointStub(OUTPUT_POS, ILDEndpoint.IOType.OUTPUT);
        network.addEndpoint(input);
        network.addEndpoint(output);
        assertEquals(output, network.getOtherEndpoint(input));

        worldData.onEndpointUnload(output);
        assertNull(network.getActiveOutputIndex());

        ILDEndpoint replacement = endpointStub(OUTPUT_POS, ILDEndpoint.IOType.OUTPUT);
        network.addEndpoint(replacement);
        worldData.onEndpointUnload(output);
        assertEquals(input, network.getActiveInputIndex());
        assertEquals(replacement, network.getActiveOutputIndex());
    }

    private static NBTTagCompound savedNetwork() {
        NBTTagList positions = new NBTTagList();
        positions.appendTag(new NBTTagLong(INPUT_POS.toLong()));
        positions.appendTag(new NBTTagLong(OUTPUT_POS.toLong()));
        NBTTagCompound net = new NBTTagCompound();
        net.setString("class", LDItemPipeType.INSTANCE.getName());
        net.setInteger("in", 0);
        net.setInteger("out", 1);
        net.setTag("endpoints", positions);
        net.setTag("pipes", positions.copy());
        NBTTagList networks = new NBTTagList();
        networks.appendTag(net);
        NBTTagCompound saved = new NBTTagCompound();
        saved.setTag("nets", networks);
        return saved;
    }

    private static ILDEndpoint endpointStub(BlockPos pos, ILDEndpoint.IOType type) {
        ILDEndpoint ep = mock(ILDEndpoint.class);
        when(ep.pos()).thenReturn(pos);
        when(ep.getPos()).thenReturn(pos);
        when(ep.getIoType()).thenReturn(type);
        when(ep.isInput()).thenReturn(type == ILDEndpoint.IOType.INPUT);
        when(ep.isOutput()).thenReturn(type == ILDEndpoint.IOType.OUTPUT);
        when(ep.isValid()).thenReturn(true);
        return ep;
    }
}
