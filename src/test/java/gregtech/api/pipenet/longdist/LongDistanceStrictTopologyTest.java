package gregtech.api.pipenet.longdist;

import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceStrictTopologyTest {

    @Test
    void setWorldAndInitReadsChunkTileMapWithoutCallingWorldGetTileEntity() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(true);
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0);
        BlockPos posPending = new BlockPos(100, 64, 0), posUnloading = new BlockPos(32, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ro_in"));
        epIn.setIoType(ILDEndpoint.IOType.INPUT);
        world.placeMte(posIn, epIn, true);
        world.placeMte(posUnloading, new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ro_un")), false);
        world.loadedChunks.add(ChunkPos.asLong(posPending.getX() >> 4, posPending.getZ() >> 4));

        NBTTagList nets = new NBTTagList();
        nets.appendTag(netTag(new BlockPos[] { posIn, pipePos, posPending }, new BlockPos[] { posIn, posPending }, posIn, posPending));
        nets.appendTag(netTag(new BlockPos[] { posUnloading }, new BlockPos[] { posUnloading }, null, null));
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("readonly_init");
        data.readFromNBT(root);
        data.setWorldAndInit(world);

        LongDistanceNetwork net = data.getNetwork(pipePos);
        assertSame(epIn, net.getActiveInputIndex());
        assertNull(net.getActiveOutputIndex());
        ILDEndpoint epPending = mockEndpoint(posPending, ILDEndpoint.IOType.OUTPUT, EnumFacing.WEST);
        net.onEndpointLoad(epPending);
        assertSame(epPending, net.getOtherEndpoint(epIn));
        assertNull(data.getNetwork(posUnloading).getActiveInputIndex());
    }

    @Test
    void placePipeRejectsSideWallsDetachesConflictsAndMergesOfflinePipesOnly() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("place_strict");
        Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        Map<BlockPos, ILDEndpoint> endpoints = new HashMap<>();
        AtomicBoolean readOffline = new AtomicBoolean();
        BlockPos pipeWest = new BlockPos(4, 64, 5), epPos = new BlockPos(5, 64, 5);
        ILDEndpoint ep = mockEndpoint(epPos, ILDEndpoint.IOType.OUTPUT, EnumFacing.WEST);
        LongDistanceNetwork net1 = LDItemPipeType.INSTANCE.createNetwork(data);
        net1.onPlacePipe(pipeWest);
        net1.onPlaceEndpoint(ep);
        parts.put(pipeWest, () -> LDItemPipeType.INSTANCE);
        parts.put(epPos, ep);
        endpoints.put(epPos, ep);
        BlockLongDistancePipe.PlacementAccess access = placementAccess(data, p -> p.getX() < 16, readOffline, parts, endpoints);
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, new BlockPos(5, 64, 6), access);
        assertNotSame(net1, data.getNetwork(new BlockPos(5, 64, 6)));
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, new BlockPos(6, 64, 5), access);
        assertNotSame(net1, data.getNetwork(new BlockPos(6, 64, 5)));
        assertNull(data.getNetwork(epPos));
        assertEquals(ILDEndpoint.IOType.NONE, ep.getIoType());

        LongDistanceNetwork offNet = LDItemPipeType.INSTANCE.createNetwork(data);
        offNet.onPlacePipe(new BlockPos(16, 64, 0));
        LongDistanceNetwork offEpNet = LDItemPipeType.INSTANCE.createNetwork(data);
        offEpNet.onPlaceEndpoint(mockEndpoint(new BlockPos(16, 64, 2), ILDEndpoint.IOType.NONE, EnumFacing.WEST));
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, new BlockPos(15, 64, 0), access);
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, new BlockPos(15, 64, 2), access);
        assertFalse(readOffline.get());
        assertSame(offNet, data.getNetwork(new BlockPos(15, 64, 0)));
        assertNotSame(offEpNet, data.getNetwork(new BlockPos(15, 64, 2)));
    }

    @Test
    void networkBuilderEnforcesAxialEntryAndPreservesSideLoopDiscovery() {
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("builder_axial");
        BlockPos pSide = new BlockPos(15, 64, 1), pCorner = new BlockPos(14, 64, 1), pFront = new BlockPos(14, 64, 0);
        BlockPos epPos = new BlockPos(15, 64, 0), pBackOffline = new BlockPos(16, 64, 0);
        ILDEndpoint ep = mockEndpoint(epPos, ILDEndpoint.IOType.NONE, EnumFacing.WEST);
        Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        ILDNetworkPart pipe = () -> LDItemPipeType.INSTANCE;
        Arrays.asList(pSide, pCorner, pFront).forEach(p -> parts.put(p, pipe));
        parts.put(epPos, ep);
        LongDistanceNetwork net = LDItemPipeType.INSTANCE.createNetwork(data);
        new NetworkBuilder(data, net, Collections.singleton(pSide), gridAccess(parts, Collections.singleton(0L))).run();
        assertEquals(1, net.getEndpointAmount());
        assertSame(net, data.getNetwork(epPos));
        assertEquals(ILDEndpoint.IOType.OUTPUT, ep.getIoType());

        LongDistanceNetwork conflictNet = LDItemPipeType.INSTANCE.createNetwork(data);
        new NetworkBuilder(data, conflictNet, Collections.singleton(pFront),
                gridAccess(parts, Collections.singleton(0L)), Collections.singleton(pBackOffline)).run();
        assertEquals(0, conflictNet.getEndpointAmount());
    }

    @Test
    void detachEndpointSplitsSavedTopologyAndPreservesOfflinePipeSides() {
        LongDistanceNetwork.WorldData writer = new LongDistanceNetwork.WorldData("split_sides");
        BlockPos epOffPos = new BlockPos(0, 64, 0), pLeft = new BlockPos(1, 64, 0), epMidPos = new BlockPos(2, 64, 0);
        BlockPos pRight = new BlockPos(3, 64, 0), epRightPos = new BlockPos(4, 64, 0);
        ILDEndpoint epOff = mockEndpoint(epOffPos, ILDEndpoint.IOType.INPUT, EnumFacing.WEST);
        ILDEndpoint epMid = mockEndpoint(epMidPos, ILDEndpoint.IOType.NONE, EnumFacing.NORTH);
        ILDEndpoint epRight = mockEndpoint(epRightPos, ILDEndpoint.IOType.OUTPUT, EnumFacing.WEST);
        LDItemPipeType.INSTANCE.createNetwork(writer).setData(
                Arrays.asList(epOffPos, pLeft, epMidPos, pRight, epRightPos), Arrays.asList(epOff, epMid, epRight));
        LongDistanceNetwork.WorldData reader = new LongDistanceNetwork.WorldData("split_read");
        reader.readFromNBT(writer.writeToNBT(new NBTTagCompound()));
        reader.bindLoadedEndpoints(p -> !p.equals(epOffPos), p -> p.equals(epMidPos) ? epMid : epRight);
        reader.getNetwork(epMidPos).detachEndpointFromSavedTopology(epMid);
        LongDistanceNetwork leftNet = reader.getNetwork(pLeft), rightNet = reader.getNetwork(pRight);
        assertNotSame(leftNet, rightNet);
        assertSame(leftNet, reader.getNetwork(epOffPos));
        assertSame(rightNet, reader.getNetwork(epRightPos));
        assertNull(reader.getNetwork(epMidPos));
        assertTrue(reader.writeToNBT(new NBTTagCompound()).getTagList("nets", Constants.NBT.TAG_COMPOUND).tagCount() >= 2);
    }

    private static ILDEndpoint mockEndpoint(BlockPos pos, ILDEndpoint.IOType initialIo, EnumFacing front) {
        AtomicReference<ILDEndpoint.IOType> ioRef = new AtomicReference<>(initialIo);
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getPos()).thenReturn(pos);
        Mockito.when(ep.getIoType()).thenAnswer(inv -> ioRef.get());
        Mockito.doAnswer(inv -> { ioRef.set(inv.getArgument(0)); return null; }).when(ep).setIoType(Mockito.any());
        Mockito.when(ep.isInput()).thenAnswer(inv -> ioRef.get() == ILDEndpoint.IOType.INPUT);
        Mockito.when(ep.isOutput()).thenAnswer(inv -> ioRef.get() == ILDEndpoint.IOType.OUTPUT);
        Mockito.when(ep.getFrontFacing()).thenReturn(front);
        Mockito.when(ep.getOutputFacing()).thenReturn(front.getOpposite());
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        Mockito.when(ep.isValid()).thenReturn(true);
        return ep;
    }

    private static NBTTagCompound netTag(BlockPos[] pipes, BlockPos[] eps, @Nullable BlockPos in, @Nullable BlockPos out) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("class", LDItemPipeType.INSTANCE.getName());
        NBTTagList pList = new NBTTagList(), eList = new NBTTagList();
        for (BlockPos p : pipes) pList.appendTag(new NBTTagLong(p.toLong()));
        for (BlockPos e : eps) eList.appendTag(new NBTTagLong(e.toLong()));
        tag.setTag("pipes", pList);
        tag.setTag("endpoints", eList);
        if (in != null && out != null) { tag.setLong("inPos", in.toLong()); tag.setLong("outPos", out.toLong()); }
        return tag;
    }

    private static BlockLongDistancePipe.PlacementAccess placementAccess(LongDistanceNetwork.WorldData data,
            Predicate<BlockPos> loaded, AtomicBoolean badRead, Map<BlockPos, ILDNetworkPart> parts,
            Map<BlockPos, ILDEndpoint> endpoints) {
        return new BlockLongDistancePipe.PlacementAccess() {
            @Override public boolean isChunkAvailable(BlockPos pos) { return loaded.test(pos); }
            @Override public @Nullable ILDNetworkPart getNetworkPart(BlockPos pos) { if (!loaded.test(pos)) badRead.set(true); return parts.get(pos); }
            @Override public @Nullable ILDEndpoint getEndpoint(BlockPos pos) { return endpoints.get(pos); }
            @Override public @Nullable LongDistanceNetwork getNetwork(BlockPos pos) { return data.getNetwork(pos); }
            @Override public @NotNull LongDistanceNetwork createNetwork(LongDistancePipeType type) { return type.createNetwork(data); }
        };
    }

    private static NetworkBuilder.WorldAccess gridAccess(Map<BlockPos, ILDNetworkPart> parts, Set<Long> loaded) {
        return new NetworkBuilder.WorldAccess() {
            @Override public boolean isOutsideBuildHeight(BlockPos pos) { return pos.getY() < 0 || pos.getY() >= 256; }
            @Override public @Nullable Object getLoadedChunk(int cx, int cz) { return loaded.contains(ChunkPos.asLong(cx, cz)) ? "c" : null; }
            @Override public boolean isChunkGeneratedAt(int cx, int cz) { return false; }
            @Override public @Nullable Object loadChunk(int cx, int cz) { throw new AssertionError("Should not load chunk"); }
            @Override public @Nullable ILDNetworkPart getNetworkPart(Object chunk, BlockPos pos) { return parts.get(pos); }
            @Override public void unloadChunks(Collection<Object> chunks) {}
        };
    }
}
