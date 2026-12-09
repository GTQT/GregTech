package gregtech.api.pipenet.longdist;

import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceStrictPointToPointTest {

    private static final BlockPos START = new BlockPos(0, 64, 0);
    private static final BlockPos END = START.east(100);
    private final TestLevel level = new TestLevel();

    @AfterEach
    void unloadLevel() {
        this.level.unload();
    }

    @Test
    void endpointsTouchingTheSideOrAxialFaceOfAnotherEndpointStayDisconnected() {
        MetaTileEntityLDItemEndpoint input = level.endpoint(START, EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = level.endpoint(END, EnumFacing.WEST);
        level.rebuild(START);
        assertSame(output, input.getLink());
        MetaTileEntityLDItemEndpoint side = level.endpoint(START.north(), EnumFacing.SOUTH);
        side.onLoad();
        assertNull(side.getLink());
        side.setFrontFacing(EnumFacing.NORTH);
        assertNull(side.getLink());
        MetaTileEntityLDItemEndpoint axial = level.endpoint(START.west(), EnumFacing.EAST);
        axial.onLoad();
        assertNull(axial.getLink());
        assertSame(output, input.getLink());
    }

    @Test
    void rebuildingFromEndpointUsesItsAxialPipeAndRejectsSideAndConflictEndpoints() {
        MetaTileEntityLDItemEndpoint input = level.endpoint(START, EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = level.endpoint(END, EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint side = level.endpoint(START.east(5).south(), EnumFacing.UP);
        BlockPos conflictPos = START.east(10).north();
        MetaTileEntityLDItemEndpoint conflict = level.endpoint(conflictPos, EnumFacing.SOUTH);
        level.pipe(conflictPos.north());
        LongDistanceNetwork network = level.rebuild(START);
        assertTrue(network.isPipeAt(START.east()));
        assertNull(level.data.getNetwork(side.pos()));
        LongDistanceNetwork isolated = level.rebuild(conflictPos);
        assertEquals(0, isolated.getPipeAmount());
        assertSame(output, input.getLink());
    }

    @Test
    void thirdEndpointBlocksCachedLinksUntilItLeavesTheTopology() {
        MetaTileEntityLDItemEndpoint input = level.endpoint(START, EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = level.endpoint(END, EnumFacing.WEST);
        LongDistanceNetwork network = level.rebuild(START);
        assertSame(output, input.getLink());
        assertSame(input, output.getLink());
        MetaTileEntityLDItemEndpoint third = level.endpoint(START.east(10).south(), EnumFacing.SOUTH);
        third.onLoad();
        assertFalse(network.isValid());
        assertNull(network.getActiveInputPos());
        assertNull(input.getLink());
        third.setFrontFacing(EnumFacing.NORTH);
        assertNull(third.getLink());
        third.onUnload();
        assertFalse(network.isValid());
        assertNull(output.getLink());
        third.onRemoval();
        assertTrue(network.isValid());
        assertSame(output, input.getLink());
    }

    @Test
    void twoByTwoCornerKeepsHighDegreePipeAndPairsEndpoints() {
        BlockPos corner = START.east(99);
        BlockPos end = corner.south(2);
        MetaTileEntityLDItemEndpoint input = level.endpoint(START, EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = level.endpoint(end, EnumFacing.NORTH);
        level.pipe(corner.east());
        level.pipe(corner.south());
        level.pipe(corner.south().east());
        LongDistanceNetwork network = level.rebuild(corner.east());
        assertEquals(102, network.getPipeAmount());
        assertSame(output, input.getLink());
        assertSame(input, output.getLink());
    }

    static class TestLevel extends World implements NetworkBuilder.WorldAccess {
        private final Map<BlockPos, ILDNetworkPart> parts = new HashMap<>();
        private final LongDistanceNetwork.WorldData data;

        TestLevel() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            mapStorage = new MapStorage(null);
            data = LongDistanceNetwork.WorldData.get(this);
            for (int x = 1; x < 100; x++) {
                pipe(START.east(x));
            }
        }

        void unload() {
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(this));
        }

        private void pipe(BlockPos pos) {
            parts.put(pos, () -> LDItemPipeType.INSTANCE);
        }

        private MetaTileEntityLDItemEndpoint endpoint(BlockPos pos, EnumFacing front) {
            MetaTileEntityLDItemEndpoint endpoint = new MetaTileEntityLDItemEndpoint(
                    new ResourceLocation("gregtech", "unit_strict_endpoint"));
            endpoint.setFrontFacing(front);
            new EndpointHolder(this, pos, endpoint);
            parts.put(pos, endpoint);
            return endpoint;
        }

        private LongDistanceNetwork rebuild(BlockPos pos) {
            LongDistanceNetwork network = LDItemPipeType.INSTANCE.createNetwork(data);
            new NetworkBuilder(data, network, Collections.singleton(pos), this).run();
            return network;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return true;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return Blocks.AIR.getDefaultState();
        }
        @Override
        public void markChunkDirty(BlockPos pos, TileEntity tile) {}
        @Override
        public Object getLoadedChunk(int x, int z) {
            return this;
        }
        @Override
        public Object loadChunk(int x, int z) {
            throw new AssertionError("Unexpected chunk load");
        }
        @Override
        public ILDNetworkPart getNetworkPart(Object chunk, BlockPos pos) {
            return parts.get(pos);
        }

        @Override
        public void unloadChunks(Collection<Object> chunks) {}
    }

    static final class EndpointHolder extends MetaTileEntityHolder {
        EndpointHolder(World world, BlockPos pos, MetaTileEntityLongDistanceEndpoint endpoint) {
            setWorld(world);
            setPos(pos);
            setRawMetaTileEntity(endpoint);
        }
    }
}
