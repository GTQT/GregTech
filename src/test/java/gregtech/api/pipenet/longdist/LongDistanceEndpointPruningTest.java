package gregtech.api.pipenet.longdist;

import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.fluidpipe.longdistance.MetaTileEntityLDFluidEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.LongDistanceTestWorld.Holder;

import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceEndpointPruningTest {

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new LongDistanceTestWorld(false);
    }

    @AfterEach
    void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void unloadWorldPrunesInvalidLoadedEndpointBeforeClearingEndpoints() {
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0), posOut = new BlockPos(2, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = itemEndpoint("ul_in"), epOut = itemEndpoint("ul_out");
        Holder holderOut = world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        assertSame(epOut, epIn.getLink());

        LongDistanceNetwork.WorldData data = LongDistanceNetwork.WorldData.get(world);
        LongDistanceNetwork net = data.getNetwork(pipePos);
        holderOut.invalidate();
        data.setDirty(false);
        data.unloadWorld();

        assertTrue(data.isDirty() && data.getNetwork(posOut) == null && net.getEndpointAmount() == 1 && net.getActiveInputPos() == null);
        NBTTagCompound tag = data.writeToNBT(new NBTTagCompound())
                .getTagList("nets", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0);
        assertEquals(1, tag.getTagList("endpoints", Constants.NBT.TAG_LONG).tagCount());
        assertFalse(tag.hasKey("inPos"));
    }

    @Test
    void writeToNbtPrunesInvalidAndStaleEndpointsWithoutDirtyRecursion() {
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0);
        BlockPos posOut = new BlockPos(16, 64, 0), posSolo = new BlockPos(32, 64, 0);
        Holder holderIn = world.placeMte(posIn, itemEndpoint("wr_in"), true);
        MetaTileEntityLDItemEndpoint epOut = itemEndpoint("wr_out");
        world.placeMte(posOut, epOut, true);
        Holder holderSolo = world.placeMte(posSolo, itemEndpoint("wr_solo"), true);

        AtomicInteger dirtyCalls = new AtomicInteger();
        TrackingWorldData data = new TrackingWorldData("prune_write", dirtyCalls);
        loadTags(data, netTag(new BlockPos[] { posIn, pipePos, posOut }, new BlockPos[] { posIn, posOut }, posIn, posOut),
                netTag(new BlockPos[] { posSolo }, new BlockPos[] { posSolo }, null, null));
        data.setWorldAndInit(world);

        holderIn.invalidate();
        data.onEndpointUnload(epOut);
        world.chunkAt(posOut, false).getTileEntityMap().remove(posOut);
        holderSolo.invalidate();
        dirtyCalls.set(0);
        data.setDirty(false);

        NBTTagList written = data.writeToNBT(new NBTTagCompound()).getTagList("nets", Constants.NBT.TAG_COMPOUND);
        assertEquals(0, dirtyCalls.get());
        assertTrue(!data.isDirty() && written.tagCount() == 1);
        assertEquals(0, written.getCompoundTagAt(0).getTagList("endpoints", Constants.NBT.TAG_LONG).tagCount());
        assertTrue(data.getNetwork(posIn) == null && data.getNetwork(posOut) == null && data.getNetwork(posSolo) == null);
    }

    @Test
    void bindLoadedEndpointsPrunesNonMatchingInvalidAndNonTeBlocksReadOnly() {
        BlockPos pValid = new BlockPos(0, 64, 0), pWrongTe = new BlockPos(16, 64, 0);
        BlockPos pWrongType = new BlockPos(32, 64, 0), pInvTe = new BlockPos(48, 64, 0);
        BlockPos pAir = new BlockPos(64, 64, 0), pPendingTe = new BlockPos(80, 64, 0);
        BlockPos pUnloading = new BlockPos(96, 64, 0), pPendingChunk = new BlockPos(112, 64, 0);
        world.placeMte(pValid, itemEndpoint("bd_ok"), true);
        world.putTile(pWrongTe, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(1)), true);
        world.placeMte(pWrongType, new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", "bd_fl")), true);
        world.placeMte(pInvTe, itemEndpoint("bd_inv"), true).invalidate();
        world.chunkAt(pAir, true);
        world.chunkAt(pPendingTe, true).setBlockState(pPendingTe, Blocks.CHEST.getDefaultState());
        world.chunkAt(pPendingTe, false).getTileEntityMap().remove(pPendingTe);
        world.placeMte(pUnloading, itemEndpoint("bd_un"), false);
        world.loadedChunks.add(ChunkPos.asLong(pPendingChunk.getX() >> 4, pPendingChunk.getZ() >> 4));

        BlockPos[] all = { pValid, pWrongTe, pWrongType, pInvTe, pAir, pPendingTe, pUnloading, pPendingChunk };
        LongDistanceNetwork.WorldData data = new LongDistanceNetwork.WorldData("bind_prune");
        loadTags(data, netTag(all, all, null, null));
        world.forbidGetTileEntity = true;
        data.setWorldAndInit(world);

        LongDistanceNetwork net = data.getNetwork(pValid);
        assertEquals(4, net.getEndpointAmount());
        assertTrue(data.getNetwork(pWrongTe) == null && data.getNetwork(pWrongType) == null);
        assertTrue(data.getNetwork(pInvTe) == null && data.getNetwork(pAir) == null);
        assertTrue(data.getNetwork(pPendingTe) == net && data.getNetwork(pUnloading) == net && data.getNetwork(pPendingChunk) == net);
    }

    @Test
    void pruneInvalidEndpointsRemovesUnboundStaleLoadedEntryWithoutWorldGetTileEntity() {
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0), posOut = new BlockPos(2, 64, 0);
        BlockPos posStale = new BlockPos(16, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = itemEndpoint("pr_in"), epOut = itemEndpoint("pr_out");
        MetaTileEntityLDItemEndpoint epThird = itemEndpoint("pr_3");
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        world.placeMte(posStale, epThird, true);
        LongDistanceNetwork net = LongDistanceNetwork.get(world, pipePos);
        epThird.setFrontFacing(EnumFacing.WEST);
        net.onPlaceEndpoint(epThird);
        assertNull(net.getOtherEndpoint(epIn));

        net.onEndpointUnload(epThird);
        world.putTile(posStale, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(1)), true);
        world.forbidGetTileEntity = true;
        assertSame(epOut, net.getOtherEndpoint(epIn));
        assertEquals(2, net.getEndpointAmount());
        assertNull(LongDistanceNetwork.WorldData.getExisting(world).getNetwork(posStale));
    }

    private static MetaTileEntityLDItemEndpoint itemEndpoint(String name) {
        return new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", name));
    }

    private static void loadTags(LongDistanceNetwork.WorldData data, NBTTagCompound... tags) {
        NBTTagList nets = new NBTTagList();
        for (NBTTagCompound t : tags) nets.appendTag(t);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nets", nets);
        data.readFromNBT(root);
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

    private static final class TrackingWorldData extends LongDistanceNetwork.WorldData {
        private final AtomicInteger dirtyCalls;

        private TrackingWorldData(String name, AtomicInteger dirtyCalls) {
            super(name);
            this.dirtyCalls = dirtyCalls;
        }

        @Override
        public void markDirty() {
            this.dirtyCalls.incrementAndGet();
            super.markDirty();
        }
    }
}
