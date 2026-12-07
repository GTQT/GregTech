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
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class LongDistanceNetworkNbtTest {

    @Test
    void removingAllEndpointsFromLoadedNetworkDoesNotReserializeStalePositions() {
        BlockPos epPosA = new BlockPos(0, 64, 0);
        BlockPos pipePos = new BlockPos(1, 64, 0);
        BlockPos epPosB = new BlockPos(2, 64, 0);
        LongDistanceNetwork.WorldData worldData = loadWorldDataWithNetwork(
                new BlockPos[] { epPosA, pipePos, epPosB }, new BlockPos[] { epPosA, epPosB });

        LongDistanceNetwork network = worldData.getNetwork(pipePos);
        assertNotNull(network);
        ILDEndpoint epA = mockEndpoint(epPosA);
        ILDEndpoint epB = mockEndpoint(epPosB);
        network.setData(Arrays.asList(epPosA, pipePos, epPosB), Arrays.asList(epA, epB));

        network.onRemoveEndpoint(epA);
        network.onRemoveEndpoint(epB);

        NBTTagCompound saved = worldData.writeToNBT(new NBTTagCompound());
        NBTTagList nets = saved.getTagList("nets", Constants.NBT.TAG_COMPOUND);
        assertEquals(1, nets.tagCount());
        NBTTagCompound netTag = nets.getCompoundTagAt(0);
        assertEquals(0, netTag.getTagList("endpoints", Constants.NBT.TAG_LONG).tagCount());
        assertEquals(1, netTag.getTagList("pipes", Constants.NBT.TAG_LONG).tagCount());
    }

    @Test
    void setDataAndInvalidateNetworkSyncAndClearEndpointPositions() {
        BlockPos oldPos = new BlockPos(0, 64, 0);
        BlockPos pipePos = new BlockPos(1, 64, 0);
        BlockPos newPos = new BlockPos(2, 64, 0);
        LongDistanceNetwork.WorldData worldData = loadWorldDataWithNetwork(
                new BlockPos[] { oldPos, pipePos }, new BlockPos[] { oldPos });

        LongDistanceNetwork network = worldData.getNetwork(pipePos);
        assertNotNull(network);
        ILDEndpoint epNew = mockEndpoint(newPos);
        network.setData(Arrays.asList(pipePos, newPos), Collections.singletonList(epNew));
        network.onRemoveEndpoint(epNew);

        NBTTagCompound afterRemove = worldData.writeToNBT(new NBTTagCompound());
        NBTTagCompound netTag = afterRemove.getTagList("nets", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0);
        assertEquals(0, netTag.getTagList("endpoints", Constants.NBT.TAG_LONG).tagCount());

        network.invalidateNetwork(true);
        assertNull(worldData.getNetwork(pipePos));
        NBTTagCompound afterInvalidate = worldData.writeToNBT(new NBTTagCompound());
        assertEquals(0, afterInvalidate.getTagList("nets", Constants.NBT.TAG_COMPOUND).tagCount());
    }

    private static LongDistanceNetwork.WorldData loadWorldDataWithNetwork(BlockPos[] pipes, BlockPos[] endpoints) {
        String pipeTypeName = LDItemPipeType.INSTANCE.getName();
        NBTTagCompound netTag = new NBTTagCompound();
        netTag.setString("class", pipeTypeName);
        netTag.setInteger("in", -1);
        netTag.setInteger("out", -1);

        NBTTagList pipeList = new NBTTagList();
        for (BlockPos pos : pipes) pipeList.appendTag(new NBTTagLong(pos.toLong()));
        netTag.setTag("pipes", pipeList);

        NBTTagList epList = new NBTTagList();
        for (BlockPos pos : endpoints) epList.appendTag(new NBTTagLong(pos.toLong()));
        netTag.setTag("endpoints", epList);

        NBTTagList nets = new NBTTagList();
        nets.appendTag(netTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);

        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("long_dist_pipe_test");
        data.readFromNBT(root);
        return data;
    }

    private static ILDEndpoint mockEndpoint(BlockPos pos) {
        ILDEndpoint endpoint = Mockito.mock(ILDEndpoint.class);
        Mockito.when(endpoint.pos()).thenReturn(pos);
        return endpoint;
    }
}
